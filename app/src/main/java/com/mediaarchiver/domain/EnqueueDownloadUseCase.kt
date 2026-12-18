package com.mediaarchiver.domain

import com.mediaarchiver.data.db.AudioFormat
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.EngineKind
import com.mediaarchiver.data.db.MediaType
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.data.db.VideoContainer
import com.mediaarchiver.data.prefs.DownloadFileCategory
import com.mediaarchiver.data.prefs.RecentCaptureLink
import com.mediaarchiver.data.prefs.SettingsDataStore
import com.mediaarchiver.data.repository.DownloadRepository
import com.mediaarchiver.engine.DirectFileInfo
import com.mediaarchiver.engine.MediaInfo
import com.mediaarchiver.engine.ScrapedMediaItem
import com.mediaarchiver.engine.ScrapedPageResult
import com.mediaarchiver.engine.SniffedMediaItem
import com.mediaarchiver.engine.TorrentInspectInfo
import com.mediaarchiver.engine.cleanUrl
import com.mediaarchiver.engine.detectPlatform
import com.mediaarchiver.engine.encodeExtraClipsSpec
import com.mediaarchiver.engine.isPlausibleUrl
import com.mediaarchiver.engine.parseClockText
import java.util.Locale

enum class ClipError {
    FORMAT,
    NEED_END,
    ORDER,
    START_BOUNDS,
    END_BOUNDS
}

data class ClipValidation(
    val startSec: Int,
    val endSec: Int,
    val errorType: ClipError? = null
)

data class EnqueueRequest(
    val rawUrl: String,
    val audioOnly: Boolean,
    val audioFormat: AudioFormat,
    val selectedHeight: Int,
    val selectedSubtitleLang: String?,
    val selectedPlaylistIds: Set<String>,
    val playlistPerVideoMode: Boolean,
    val playlistItemQualities: Map<String, Int>,
    val clipEnabled: Boolean,
    val fromText: String,
    val toText: String,
    val mediaInfo: MediaInfo?,
    val prioritize: Boolean,
    val confirmBeforeDownload: Boolean,
    val videoContainer: VideoContainer = VideoContainer.MP4,
    val audioBitrateKbps: Int = 192,
    val embedArtwork: Boolean = true,
    val extraClips: List<Pair<Int, Int>> = emptyList(),
    val filenameTemplate: String = "",
    val speedLimitKbps: Int = 0,
    val scheduledAtMs: Long = 0L,
    val requireCharging: Boolean = false,
    val isPrivateVault: Boolean = false,
    val incognitoMode: Boolean = false,
    val profileCategory: DownloadFileCategory = DownloadFileCategory.VIDEO,
    val resolutionTrace: String = "",
    val customHeadersJson: String = "",
    val basicAuthHeader: String = "",
    val mirrorsJson: String = "",
    val expectedChecksum: String = "",
    val checksumAlgorithm: String = "",
    val useAccountDomain: String = "",
    val pageSourceUrl: String = "",
    val httpInsecureWarned: Boolean = false,
    val apkWarned: Boolean = false,
    val selectedQualityUrl: String = ""
)

sealed interface EnqueueOutcome {
    data class ValidationError(val feedbackKey: String) : EnqueueOutcome
    data class NeedsConfirmation(
        val tasks: List<DownloadTaskEntity>,
        val prioritize: Boolean,
        val estimatedBytes: Long,
        val summaryType: String,
        val clipStart: Int,
        val clipEnd: Int
    ) : EnqueueOutcome
    data class Enqueued(val count: Int) : EnqueueOutcome
}

class EnqueueDownloadUseCase(
    private val repository: DownloadRepository,
    private val settingsStore: SettingsDataStore
) {
    suspend fun findDuplicate(url: String, title: String): DownloadTaskEntity? =
        repository.findDuplicate(url, title)
    fun validateClip(
        clipEnabled: Boolean,
        fromText: String,
        toText: String,
        durationSec: Int
    ): ClipValidation? {
        if (!clipEnabled) return null
        val fromEmpty = fromText.isBlank()
        val toEmpty = toText.isBlank()
        val start = if (fromEmpty) 0 else parseClockText(fromText)
        val end = if (toEmpty) {
            if (durationSec > 0) durationSec else null
        } else {
            parseClockText(toText)
        }

        if (start == null || (!toEmpty && end == null)) {
            return ClipValidation(0, 0, ClipError.FORMAT)
        }
        if (end == null) {
            return ClipValidation(start, 0, ClipError.NEED_END)
        }
        if (end <= start) {
            return ClipValidation(start, end, ClipError.ORDER)
        }
        if (durationSec > 0 && start >= durationSec) {
            return ClipValidation(start, end, ClipError.START_BOUNDS)
        }
        if (durationSec > 0 && end > durationSec) {
            return ClipValidation(start, end, ClipError.END_BOUNDS)
        }
        return ClipValidation(start, end, null)
    }

    fun estimateBytes(
        info: MediaInfo?,
        audioOnly: Boolean,
        selectedHeight: Int,
        clipEnabled: Boolean,
        fromText: String,
        toText: String
    ): Long {
        if (info == null || info.isPlaylist) return 0L
        var base = if (audioOnly) {
            info.audioBytes
        } else {
            info.qualities.firstOrNull { it.height == selectedHeight }?.bytes ?: 0L
        }
        val clip = validateClip(clipEnabled, fromText, toText, info.durationSec)
        if (clip != null && clip.errorType == null && info.durationSec > 0 && base > 0) {
            base = base * (clip.endSec - clip.startSec) / info.durationSec
        }
        return base
    }

    suspend fun prepareOrEnqueue(request: EnqueueRequest): EnqueueOutcome {
        val target = cleanUrl(request.rawUrl)
        if (target == null || !isPlausibleUrl(target)) {
            return EnqueueOutcome.ValidationError("invalid_url")
        }

        val info = request.mediaInfo
        val duration = info?.durationSec ?: 0
        val clip = validateClip(request.clipEnabled, request.fromText, request.toText, duration)
        if (clip != null && clip.errorType != null) {
            return EnqueueOutcome.ValidationError("check_clip")
        }

        val est = estimateBytes(
            info = info,
            audioOnly = request.audioOnly,
            selectedHeight = request.selectedHeight,
            clipEnabled = request.clipEnabled,
            fromText = request.fromText,
            toText = request.toText
        )
        val tasks = buildTasks(target, request, clip, est)
        if (tasks.isEmpty()) {
            return EnqueueOutcome.ValidationError("invalid_url")
        }

        if (request.confirmBeforeDownload && info?.isPlaylist != true) {
            val summaryType = if (request.audioOnly) {
                request.audioFormat.label
            } else {
                "${request.selectedHeight}p"
            }
            return EnqueueOutcome.NeedsConfirmation(
                tasks = tasks,
                prioritize = request.prioritize,
                estimatedBytes = est,
                summaryType = summaryType,
                clipStart = clip?.startSec ?: -1,
                clipEnd = clip?.endSec ?: -1
            )
        }

        val count = commitTasks(tasks, request.prioritize, info, target, skipRecent = request.incognitoMode)
        return EnqueueOutcome.Enqueued(count)
    }

    suspend fun commitTasks(
        tasks: List<DownloadTaskEntity>,
        prioritize: Boolean,
        info: MediaInfo?,
        targetUrl: String,
        skipRecent: Boolean = false
    ): Int {
        if (tasks.isEmpty()) return 0
        if (tasks.size == 1) {
            repository.enqueue(tasks.first(), prioritize = prioritize)
        } else {
            repository.enqueueBatch(tasks)
        }
        if (!skipRecent) {
            val first = tasks.first()
            settingsStore.addRecentLink(
                RecentCaptureLink(
                    url = targetUrl,
                    title = info?.title?.ifBlank { first.title } ?: first.title,
                    platform = info?.platform?.ifBlank { first.platform } ?: first.platform,
                    thumbnailUrl = info?.thumbnailUrl ?: first.thumbnailUrl,
                    durationSec = info?.durationSec ?: first.durationSec
                )
            )
        }
        return tasks.size
    }

    suspend fun enqueueMultipleLinks(
        urls: List<String>,
        audioOnly: Boolean,
        audioFormat: AudioFormat,
        maxHeight: Int,
        videoContainer: VideoContainer,
        audioBitrateKbps: Int,
        embedArtwork: Boolean,
        filenameTemplate: String,
        speedLimitKbps: Int,
        requireCharging: Boolean,
        isPrivateVault: Boolean,
        incognitoMode: Boolean
    ): Int {
        val cleanList = urls.mapNotNull { cleanUrl(it) }.filter { isPlausibleUrl(it) }.distinct()
        if (cleanList.isEmpty()) return 0
        val now = System.currentTimeMillis()
        val mediaType = if (audioOnly) MediaType.AUDIO else MediaType.VIDEO
        val formatStr = if (audioOnly) audioFormat.ext else videoContainer.ext
        val tasks = cleanList.mapIndexed { idx, link ->
            DownloadTaskEntity(
                url = link,
                title = link,
                platform = detectPlatform(link),
                mediaType = mediaType,
                targetFormat = formatStr,
                maxHeight = if (audioOnly) 0 else maxHeight,
                status = TaskStatus.QUEUED,
                priorityOrder = now + idx,
                audioBitrateKbps = audioBitrateKbps,
                embedArtwork = embedArtwork,
                filenameTemplate = filenameTemplate.trim(),
                speedLimitKbps = speedLimitKbps.coerceAtLeast(0),
                requireCharging = requireCharging,
                isPrivateVault = isPrivateVault,
                skipCookies = incognitoMode
            )
        }
        repository.enqueueBatch(tasks)
        return tasks.size
    }

    suspend fun prepareOrEnqueueDirect(
        file: DirectFileInfo,
        prioritize: Boolean,
        confirmBeforeDownload: Boolean,
        filenameTemplate: String = "",
        speedLimitKbps: Int = 0,
        scheduledAtMs: Long = 0L,
        requireCharging: Boolean = false,
        isPrivateVault: Boolean = false,
        incognitoMode: Boolean = false,
        profileCategory: DownloadFileCategory = file.detectedCategory,
        resolutionTrace: String = "",
        customHeadersJson: String = "",
        basicAuthHeader: String = "",
        mirrorsJson: String = "",
        expectedChecksum: String = "",
        checksumAlgorithm: String = "",
        useAccountDomain: String = "",
        pageSourceUrl: String = "",
        httpInsecureWarned: Boolean = false,
        apkWarned: Boolean = false
    ): EnqueueOutcome {
        val targetUrl = file.finalUrl.ifBlank { file.url }
        if (!isPlausibleUrl(targetUrl)) {
            return EnqueueOutcome.ValidationError("invalid_url")
        }
        val engineKind = if (targetUrl.startsWith("ftp://", ignoreCase = true)) {
            EngineKind.FTP
        } else {
            EngineKind.DIRECT
        }
        val ext = file.fileName.substringAfterLast('.', "").lowercase(Locale.US).ifBlank { "bin" }
        val isAudio = file.mimeType.startsWith("audio/", ignoreCase = true)
        val isImage = file.mimeType.startsWith("image/", ignoreCase = true)
        val task = DownloadTaskEntity(
            url = targetUrl,
            title = file.fileName.ifBlank { targetUrl },
            platform = file.platform.ifBlank { detectPlatform(targetUrl) },
            thumbnailUrl = if (isImage) targetUrl else "",
            mediaType = if (isAudio) MediaType.AUDIO else MediaType.VIDEO,
            targetFormat = ext,
            maxHeight = 0,
            estimatedBytes = file.contentLength.coerceAtLeast(0L),
            totalBytes = file.contentLength.coerceAtLeast(0L),
            status = TaskStatus.QUEUED,
            priorityOrder = if (prioritize) -System.currentTimeMillis() else System.currentTimeMillis(),
            filenameTemplate = filenameTemplate.trim(),
            speedLimitKbps = speedLimitKbps.coerceAtLeast(0),
            scheduledAtMs = scheduledAtMs.coerceAtLeast(0L),
            requireCharging = requireCharging,
            isPrivateVault = isPrivateVault,
            skipCookies = incognitoMode,
            engineKind = engineKind,
            etag = file.etag,
            lastModified = file.lastModified,
            mimeType = file.mimeType,
            refererUrl = file.refererUrl,
            supportsRange = file.supportsRange,
            profileCategory = profileCategory.name,
            resolutionTrace = appendAutomationTrace(targetUrl, resolutionTrace),
            customHeadersJson = customHeadersJson,
            basicAuthHeader = basicAuthHeader,
            mirrorsJson = mirrorsJson,
            expectedChecksum = expectedChecksum,
            checksumAlgorithm = checksumAlgorithm,
            useAccountDomain = useAccountDomain,
            pageSourceUrl = pageSourceUrl.ifBlank { file.refererUrl },
            httpInsecureWarned = httpInsecureWarned,
            apkWarned = apkWarned
        )
        if (confirmBeforeDownload) {
            return EnqueueOutcome.NeedsConfirmation(
                tasks = listOf(task),
                prioritize = prioritize,
                estimatedBytes = file.contentLength.coerceAtLeast(0L),
                summaryType = ext.uppercase(Locale.US),
                clipStart = -1,
                clipEnd = -1
            )
        }
        repository.enqueue(task, prioritize = prioritize)
        if (!incognitoMode) {
            settingsStore.addRecentLink(
                RecentCaptureLink(
                    url = file.url,
                    title = task.title,
                    platform = task.platform,
                    thumbnailUrl = task.thumbnailUrl,
                    durationSec = 0
                )
            )
        }
        return EnqueueOutcome.Enqueued(1)
    }

    suspend fun enqueueScrapedItems(
        page: ScrapedPageResult,
        items: List<ScrapedMediaItem>,
        prioritize: Boolean = false,
        filenameTemplate: String = "",
        speedLimitKbps: Int = 0,
        scheduledAtMs: Long = 0L,
        requireCharging: Boolean = false,
        isPrivateVault: Boolean = false,
        incognitoMode: Boolean = false,
        resolutionTrace: String = "",
        customHeadersJson: String = "",
        basicAuthHeader: String = "",
        useAccountDomain: String = "",
        httpInsecureWarned: Boolean = false,
        apkWarned: Boolean = false
    ): Int {
        if (items.isEmpty()) return 0
        val now = System.currentTimeMillis()
        val tasks = items.mapIndexed { idx, item ->
            val ext = item.fileName.substringAfterLast('.', "").lowercase(Locale.US).ifBlank { "bin" }
            val isAudio = item.mimeType.startsWith("audio/", ignoreCase = true)
            val cat = DownloadFileCategory.classify(
                url = item.url,
                mimeType = item.mimeType,
                fileName = item.fileName,
                engineKind = EngineKind.DIRECT
            )
            DownloadTaskEntity(
                url = item.url,
                title = item.fileName.ifBlank { page.pageTitle },
                platform = page.platform.ifBlank { detectPlatform(page.pageUrl) },
                thumbnailUrl = item.previewUrl,
                mediaType = if (isAudio) MediaType.AUDIO else MediaType.VIDEO,
                targetFormat = ext,
                maxHeight = 0,
                estimatedBytes = item.sizeBytes.coerceAtLeast(0L),
                totalBytes = item.sizeBytes.coerceAtLeast(0L),
                status = TaskStatus.QUEUED,
                priorityOrder = if (prioritize && idx == 0) -now else (now + idx),
                filenameTemplate = filenameTemplate.trim(),
                speedLimitKbps = speedLimitKbps.coerceAtLeast(0),
                scheduledAtMs = scheduledAtMs.coerceAtLeast(0L),
                requireCharging = requireCharging,
                isPrivateVault = isPrivateVault,
                skipCookies = incognitoMode,
                engineKind = EngineKind.DIRECT,
                mimeType = item.mimeType,
                refererUrl = item.refererUrl.ifBlank { page.pageUrl },
                supportsRange = item.sizeBytes > 0L,
                profileCategory = cat.name,
                resolutionTrace = resolutionTrace,
                customHeadersJson = customHeadersJson,
                basicAuthHeader = basicAuthHeader,
                useAccountDomain = useAccountDomain,
                pageSourceUrl = page.pageUrl,
                httpInsecureWarned = httpInsecureWarned,
                apkWarned = apkWarned
            )
        }
        if (tasks.size == 1) {
            repository.enqueue(tasks.first(), prioritize = prioritize)
        } else {
            repository.enqueueBatch(tasks)
        }
        if (!incognitoMode) {
            settingsStore.addRecentLink(
                RecentCaptureLink(
                    url = page.pageUrl,
                    title = page.pageTitle.ifBlank { tasks.first().title },
                    platform = page.platform,
                    thumbnailUrl = items.firstOrNull { it.isImage }?.previewUrl.orEmpty(),
                    durationSec = 0
                )
            )
        }
        return tasks.size
    }

    suspend fun enqueueTorrent(
        torrent: TorrentInspectInfo,
        selectedFileIndices: Set<Int>,
        sequential: Boolean,
        prioritize: Boolean,
        speedLimitKbps: Int = 0,
        scheduledAtMs: Long = 0L,
        requireCharging: Boolean = false,
        resolutionTrace: String = ""
    ): Int {
        val selectedBytes = if (selectedFileIndices.isEmpty()) {
            torrent.totalBytes
        } else {
            torrent.files.filter { it.index in selectedFileIndices }.sumOf { it.sizeBytes }
        }
        val task = DownloadTaskEntity(
            url = torrent.sourceUri,
            title = torrent.name,
            platform = "Torrent",
            mediaType = MediaType.VIDEO,
            targetFormat = "torrent",
            maxHeight = 0,
            estimatedBytes = selectedBytes.coerceAtLeast(0L),
            totalBytes = selectedBytes.coerceAtLeast(0L),
            status = TaskStatus.QUEUED,
            priorityOrder = if (prioritize) -System.currentTimeMillis() else System.currentTimeMillis(),
            speedLimitKbps = speedLimitKbps.coerceAtLeast(0),
            scheduledAtMs = scheduledAtMs.coerceAtLeast(0L),
            requireCharging = requireCharging,
            engineKind = EngineKind.TORRENT,
            profileCategory = DownloadFileCategory.TORRENT.name,
            resolutionTrace = resolutionTrace,
            torrentInfoHash = torrent.infoHash,
            torrentSelectedIndices = selectedFileIndices.sorted().joinToString(","),
            torrentSequential = sequential
        )
        repository.enqueue(task, prioritize = prioritize)
        return 1
    }

    suspend fun enqueueSniffedItems(
        items: List<SniffedMediaItem>,
        prioritize: Boolean = true,
        speedLimitKbps: Int = 0
    ): Int {
        if (items.isEmpty()) return 0
        val now = System.currentTimeMillis()
        val tasks = items.mapIndexed { idx, item ->
            val cat = DownloadFileCategory.classify(
                url = item.url,
                mimeType = item.mimeType,
                fileName = item.fileName,
                engineKind = EngineKind.DIRECT
            )
            val hdrJson = org.json.JSONObject().apply {
                if (item.userAgent.isNotBlank()) put("User-Agent", item.userAgent)
                if (item.cookieHeader.isNotBlank()) put("Cookie", item.cookieHeader)
            }.toString()
            val ext = item.fileName.substringAfterLast('.', "").lowercase(Locale.US).ifBlank { "bin" }
            val isAudio = item.mimeType.startsWith("audio/", ignoreCase = true)
            val lowerUrl = item.url.lowercase(Locale.US)
            val lowerMime = item.mimeType.lowercase(Locale.US)
            val isAdaptiveStream = lowerUrl.contains(".m3u8") ||
                lowerUrl.contains(".mpd") ||
                lowerMime.contains("mpegurl") ||
                lowerMime.contains("dash+xml")
            DownloadTaskEntity(
                url = item.url,
                title = item.fileName.ifBlank { item.url },
                platform = detectPlatform(item.url),
                mediaType = if (isAudio) MediaType.AUDIO else MediaType.VIDEO,
                targetFormat = if (isAdaptiveStream) "mp4" else ext,
                maxHeight = if (isAdaptiveStream) 1080 else 0,
                estimatedBytes = item.sizeBytes.coerceAtLeast(0L),
                totalBytes = item.sizeBytes.coerceAtLeast(0L),
                status = TaskStatus.QUEUED,
                priorityOrder = if (prioritize && idx == 0) -now else (now + idx),
                speedLimitKbps = speedLimitKbps.coerceAtLeast(0),
                engineKind = if (isAdaptiveStream) EngineKind.YTDLP else EngineKind.DIRECT,
                mimeType = item.mimeType,
                refererUrl = item.referer,
                profileCategory = cat.name,
                customHeadersJson = hdrJson,
                pageSourceUrl = item.referer,
                resolutionTrace = "• [VeloBrowser] OK: Captured from in-app browser"
            )
        }
        if (tasks.size == 1) {
            repository.enqueue(tasks.first(), prioritize = prioritize)
        } else {
            repository.enqueueBatch(tasks)
        }
        return tasks.size
    }

    suspend fun enqueueBrowserPageForYtDlp(
        pageUrl: String,
        pageTitle: String,
        userAgent: String,
        cookieHeader: String,
        speedLimitKbps: Int = 0
    ): Int {
        val cleanPageUrl = cleanUrl(pageUrl) ?: return 0
        val now = System.currentTimeMillis()
        val hdrJson = org.json.JSONObject().apply {
            if (userAgent.isNotBlank()) put("User-Agent", userAgent)
            if (cookieHeader.isNotBlank()) put("Cookie", cookieHeader)
        }.toString()
        val task = DownloadTaskEntity(
            url = cleanPageUrl,
            title = pageTitle.trim().ifBlank { cleanPageUrl },
            platform = detectPlatform(cleanPageUrl),
            mediaType = MediaType.VIDEO,
            targetFormat = "mp4",
            maxHeight = 1080,
            status = TaskStatus.QUEUED,
            priorityOrder = -now,
            speedLimitKbps = speedLimitKbps.coerceAtLeast(0),
            engineKind = EngineKind.YTDLP,
            refererUrl = cleanPageUrl,
            profileCategory = DownloadFileCategory.VIDEO.name,
            customHeadersJson = hdrJson,
            pageSourceUrl = cleanPageUrl,
            resolutionTrace = if (com.mediaarchiver.BuildConfig.ENABLE_YTDLP) {
                "• [VeloBrowser] yt-dlp page fallback with live browser context"
            } else {
                "• [VeloBrowser] Open stream extractor with live browser context"
            }
        )
        repository.enqueue(task, prioritize = true)
        return 1
    }

    private fun buildTasks(
        targetUrl: String,
        req: EnqueueRequest,
        clip: ClipValidation?,
        estimatedBytes: Long
    ): List<DownloadTaskEntity> {
        val now = System.currentTimeMillis()
        val info = req.mediaInfo
        val mediaType = if (req.audioOnly) MediaType.AUDIO else MediaType.VIDEO
        val formatStr = if (req.audioOnly) req.audioFormat.ext else req.videoContainer.ext
        val maxH = if (req.audioOnly) 0 else req.selectedHeight
        val detectedPlatform = info?.platform ?: detectPlatform(targetUrl)
        val encodedExtraClips = encodeExtraClipsSpec(req.extraClips)

        if (info != null && info.isPlaylist && info.playlistEntries.isNotEmpty()) {
            val chosen = info.playlistEntries.filter { it.id in req.selectedPlaylistIds }
            val list = chosen.ifEmpty { info.playlistEntries }
            return list.mapIndexed { idx, entry ->
                val itemOverride = if (req.playlistPerVideoMode) {
                    req.playlistItemQualities[entry.id] ?: if (req.audioOnly) 0 else req.selectedHeight
                } else null
                val itemAudio = if (itemOverride != null) itemOverride <= 0 else req.audioOnly
                val itemMediaType = if (itemAudio) MediaType.AUDIO else MediaType.VIDEO
                val itemFormat = if (itemAudio) req.audioFormat.ext else req.videoContainer.ext
                val itemMaxH = if (itemAudio) 0 else (itemOverride ?: req.selectedHeight)

                DownloadTaskEntity(
                    url = entry.url,
                    title = entry.title,
                    channelName = info.uploader,
                    playlistTitle = info.title,
                    platform = info.platform,
                    thumbnailUrl = entry.thumbnailUrl.ifBlank { info.thumbnailUrl },
                    durationSec = entry.durationSec,
                    mediaType = itemMediaType,
                    targetFormat = itemFormat,
                    maxHeight = itemMaxH,
                    subtitleLang = if (itemAudio) null else req.selectedSubtitleLang,
                    preferredClient = info.bestClient,
                    preferredCookies = info.bestUsedCookies,
                    hasPreferred = true,
                    status = TaskStatus.QUEUED,
                    priorityOrder = now + idx,
                    audioBitrateKbps = req.audioBitrateKbps,
                    embedArtwork = req.embedArtwork,
                    filenameTemplate = req.filenameTemplate.trim(),
                    speedLimitKbps = req.speedLimitKbps.coerceAtLeast(0),
                    scheduledAtMs = req.scheduledAtMs.coerceAtLeast(0L),
                    requireCharging = req.requireCharging,
                    isPrivateVault = req.isPrivateVault,
                    skipCookies = req.incognitoMode,
                    profileCategory = if (itemAudio) DownloadFileCategory.AUDIO.name else DownloadFileCategory.VIDEO.name,
                    resolutionTrace = req.resolutionTrace,
                    customHeadersJson = req.customHeadersJson,
                    basicAuthHeader = req.basicAuthHeader,
                    useAccountDomain = req.useAccountDomain,
                    pageSourceUrl = req.pageSourceUrl,
                    httpInsecureWarned = req.httpInsecureWarned,
                    apkWarned = req.apkWarned
                )
            }
        }

        val clipOk = clip != null && clip.errorType == null
        val matchedQuality = if (!req.audioOnly && info != null) {
            (if (req.selectedQualityUrl.isNotBlank()) {
                info.qualities.firstOrNull { it.streamUrl == req.selectedQualityUrl }
            } else null)
                ?: info.qualities.firstOrNull { it.height == maxH && it.isMp4 && !it.isHls && it.streamUrl.isNotBlank() }
                ?: info.qualities.firstOrNull { it.height == maxH && it.streamUrl.isNotBlank() }
                ?: info.qualities.firstOrNull { it.height == maxH }
                ?: info.qualities.firstOrNull { it.streamUrl.isNotBlank() }
        } else null
        val candidateStream = matchedQuality?.streamUrl?.takeIf { it.isNotBlank() }
            ?: info?.directMediaUrl?.takeIf { it.isNotBlank() }
        val lowerStreamNoQuery = candidateStream?.substringBefore('?')?.lowercase(Locale.US).orEmpty()
        val isManifestStream = matchedQuality?.isHls == true ||
            lowerStreamNoQuery.endsWith(".m3u8") ||
            lowerStreamNoQuery.endsWith(".mpd")
        val useResolvedStream = candidateStream != null && !req.audioOnly
        val finalUrl = when {
            useResolvedStream -> candidateStream!!
            req.audioOnly && !info?.directMediaUrl.isNullOrBlank() -> info!!.directMediaUrl!!
            else -> targetUrl
        }
        val finalEngine = when {
            useResolvedStream && !isManifestStream && !clipOk &&
                req.videoContainer == VideoContainer.MP4 && req.selectedSubtitleLang == null -> EngineKind.DIRECT
            else -> EngineKind.YTDLP
        }
        val mergedHeadersMap = LinkedHashMap<String, String>()
        info?.streamHeaders?.forEach { (k, v) -> if (k.isNotBlank() && v.isNotBlank()) mergedHeadersMap[k] = v }
        matchedQuality?.headers?.forEach { (k, v) -> if (k.isNotBlank() && v.isNotBlank()) mergedHeadersMap[k] = v }
        if (req.customHeadersJson.isNotBlank()) {
            runCatching {
                val obj = org.json.JSONObject(req.customHeadersJson)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = obj.optString(k, "")
                    if (k.isNotBlank() && v.isNotBlank()) mergedHeadersMap[k] = v
                }
            }
        }
        val finalHeadersJson = if (mergedHeadersMap.isEmpty()) "" else {
            org.json.JSONObject().apply { mergedHeadersMap.forEach { (k, v) -> put(k, v) } }.toString()
        }
        val resolvedReferer = matchedQuality?.refererUrl?.ifBlank { info?.refererUrl.orEmpty() }
            ?.ifBlank { req.pageSourceUrl }
            ?.ifBlank { info?.url.orEmpty() }
            ?.ifBlank { targetUrl }
            ?: info?.refererUrl?.ifBlank { req.pageSourceUrl }
                ?.ifBlank { info?.url.orEmpty() }
                ?.ifBlank { targetUrl }
            ?: req.pageSourceUrl.ifBlank { targetUrl }
        val resolvedPageSource = req.pageSourceUrl.ifBlank { info?.url?.ifBlank { targetUrl } ?: targetUrl }
        val resolvedMime = when {
            isManifestStream -> "application/x-mpegURL"
            finalEngine == EngineKind.DIRECT -> "video/mp4"
            else -> ""
        }

        return listOf(
            DownloadTaskEntity(
                url = finalUrl,
                title = info?.title ?: targetUrl,
                channelName = info?.uploader ?: "",
                platform = detectedPlatform,
                thumbnailUrl = info?.thumbnailUrl ?: "",
                durationSec = info?.durationSec ?: 0,
                mediaType = mediaType,
                targetFormat = formatStr,
                maxHeight = maxH,
                subtitleLang = if (req.audioOnly) null else req.selectedSubtitleLang,
                clipStartSec = if (clipOk && clip != null) clip.startSec else -1,
                clipEndSec = if (clipOk && clip != null) clip.endSec else -1,
                estimatedBytes = estimatedBytes,
                preferredClient = info?.bestClient,
                preferredCookies = if (req.incognitoMode) false else (info?.bestUsedCookies ?: false),
                hasPreferred = info != null,
                status = TaskStatus.QUEUED,
                priorityOrder = now,
                audioBitrateKbps = req.audioBitrateKbps,
                embedArtwork = req.embedArtwork,
                extraClipsSpec = encodedExtraClips,
                filenameTemplate = req.filenameTemplate.trim(),
                speedLimitKbps = req.speedLimitKbps.coerceAtLeast(0),
                scheduledAtMs = req.scheduledAtMs.coerceAtLeast(0L),
                requireCharging = req.requireCharging,
                isPrivateVault = req.isPrivateVault,
                skipCookies = req.incognitoMode,
                engineKind = finalEngine,
                mimeType = resolvedMime,
                refererUrl = resolvedReferer,
                profileCategory = req.profileCategory.name,
                resolutionTrace = appendAutomationTrace(resolvedPageSource, req.resolutionTrace),
                customHeadersJson = finalHeadersJson,
                basicAuthHeader = req.basicAuthHeader,
                mirrorsJson = req.mirrorsJson,
                expectedChecksum = req.expectedChecksum,
                checksumAlgorithm = req.checksumAlgorithm,
                useAccountDomain = req.useAccountDomain,
                pageSourceUrl = resolvedPageSource,
                httpInsecureWarned = req.httpInsecureWarned,
                apkWarned = req.apkWarned,
                infoJsonPath = if (finalEngine == EngineKind.DIRECT || useResolvedStream) "" else info?.infoJsonPath.orEmpty()
            )
        )
    }

    private fun appendAutomationTrace(url: String, existingTrace: String): String {
        val rules = com.mediaarchiver.security.VeloSecurePrefs.loadAutomationRules(repository.appContext)
        val match = AutomationRecipesEngine.evaluate(url, rules) ?: return existingTrace
        val note = "• [Automation] ${match.ruleName} -> Velo/${match.targetSubfolder}" +
            if (match.forceWifiOnly) " (Wi-Fi Only)" else ""
        return if (existingTrace.isBlank()) note else "$existingTrace\n$note"
    }
}
