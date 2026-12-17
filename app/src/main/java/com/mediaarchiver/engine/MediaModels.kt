package com.mediaarchiver.engine

import android.net.Uri
import com.mediaarchiver.data.db.AudioFormat
import com.mediaarchiver.data.db.EngineKind
import com.mediaarchiver.data.db.VideoContainer
import com.mediaarchiver.data.prefs.DownloadFileCategory
import com.mediaarchiver.data.prefs.FileExistsPolicy
import com.mediaarchiver.security.VeloUrlSecurity
import java.util.Locale

class DownloadFailedException(
    message: String,
    val traceReport: String = ""
) : Exception(message)

class DownloadCancelledException : Exception("cancelled")

class DownloadWaitingNetworkException(message: String = "waiting_network") : Exception(message)

interface ActiveDownloadSession {
    fun isPaused(): Boolean
    fun pause(waitingForNetwork: Boolean = false): Boolean
    fun resume()
    fun cancel(): Boolean
    fun run(): SavedMediaResult
}

data class QualityOption(
    val height: Int,
    val fps: Int = 0,
    val bytes: Long = 0L,
    val isHdr: Boolean = false,
    val streamUrl: String = "",
    val isHls: Boolean = false,
    val isMp4: Boolean = true,
    val label: String = "",
    val formatId: String = "",
    val refererUrl: String = "",
    val headers: Map<String, String> = emptyMap()
)

data class SubtitleOption(
    val langCode: String,
    val label: String,
    val isAuto: Boolean = false
)

data class PlaylistEntry(
    val id: String,
    val title: String,
    val url: String,
    val durationSec: Int = 0,
    val thumbnailUrl: String = ""
)

data class ChapterOption(
    val title: String,
    val startSec: Int,
    val endSec: Int
)

data class MediaInfo(
    val url: String,
    val title: String,
    val uploader: String,
    val platform: String,
    val thumbnailUrl: String,
    val durationSec: Int,
    val qualities: List<QualityOption>,
    val audioBytes: Long,
    val subtitles: List<SubtitleOption>,
    val isPlaylist: Boolean = false,
    val playlistEntries: List<PlaylistEntry> = emptyList(),
    val bestClient: String?,
    val bestUsedCookies: Boolean,
    val directMediaUrl: String? = null,
    val chapters: List<ChapterOption> = emptyList(),
    val mediaId: String = "",
    val infoJsonPath: String = "",
    val refererUrl: String = "",
    val streamHeaders: Map<String, String> = emptyMap()
)

data class DirectFileInfo(
    val url: String,
    val finalUrl: String,
    val fileName: String,
    val mimeType: String,
    val contentLength: Long,
    val supportsRange: Boolean,
    val etag: String,
    val lastModified: String,
    val platform: String,
    val refererUrl: String = "",
    val customHeaders: Map<String, String> = emptyMap(),
    val detectedCategory: DownloadFileCategory = DownloadFileCategory.classify(
        url = finalUrl.ifBlank { url },
        mimeType = mimeType,
        fileName = fileName,
        engineKind = EngineKind.DIRECT
    )
)

data class ScrapedMediaItem(
    val url: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val isImage: Boolean,
    val isVideoOrAudio: Boolean,
    val isSmallIcon: Boolean,
    val previewUrl: String = "",
    val refererUrl: String = ""
)

data class ScrapedPageResult(
    val pageUrl: String,
    val pageTitle: String,
    val platform: String,
    val items: List<ScrapedMediaItem>
)

data class TorrentFileEntry(
    val index: Int,
    val path: String,
    val sizeBytes: Long,
    val selected: Boolean = true
)

data class TorrentInspectInfo(
    val sourceUri: String,
    val name: String,
    val infoHash: String,
    val totalBytes: Long,
    val files: List<TorrentFileEntry>
)

data class SniffedMediaItem(
    val url: String,
    val fileName: String,
    val mimeType: String,
    val referer: String = "",
    val userAgent: String = "",
    val cookieHeader: String = "",
    val sizeBytes: Long = 0L
)

data class ResolutionTraceEntry(
    val stage: String,
    val status: String,
    val detail: String,
    val elapsedMs: Long
)

sealed interface InspectOutcome {
    val traceReport: String

    data class YtDlpMedia(
        val info: MediaInfo,
        override val traceReport: String = ""
    ) : InspectOutcome

    data class DirectFile(
        val file: DirectFileInfo,
        override val traceReport: String = ""
    ) : InspectOutcome

    data class PageMedia(
        val page: ScrapedPageResult,
        override val traceReport: String = ""
    ) : InspectOutcome

    data class TorrentMedia(
        val torrent: TorrentInspectInfo,
        override val traceReport: String = ""
    ) : InspectOutcome
}

data class DownloadSpec(
    val taskId: Long,
    val url: String,
    val audioOnly: Boolean,
    val audioFormat: AudioFormat = AudioFormat.M4A,
    val maxHeight: Int,
    val subtitleLang: String? = null,
    val clipStart: Int = -1,
    val clipEnd: Int = -1,
    val estimatedBytes: Long = 0L,
    val hasPreferred: Boolean = false,
    val preferredClient: String? = null,
    val preferredCookies: Boolean = false,
    val title: String = "",
    val channelName: String = "",
    val platform: String = "",
    val videoContainer: VideoContainer = VideoContainer.MP4,
    val audioBitrateKbps: Int = 192,
    val embedArtwork: Boolean = true,
    val extraClips: List<Pair<Int, Int>> = emptyList(),
    val filenameTemplate: String = "{title}",
    val autoSubfolder: Boolean = false,
    val speedLimitKbps: Int = 0,
    val skipCookies: Boolean = false,
    val concurrentFragments: Int = 4,
    val engineKind: EngineKind = EngineKind.YTDLP,
    val refererUrl: String = "",
    val mimeType: String = "",
    val etag: String = "",
    val lastModified: String = "",
    val supportsRange: Boolean = false,
    val directSegments: Int = 8,
    val profileCategory: DownloadFileCategory = DownloadFileCategory.OTHER,
    val profileSubfolder: String = "",
    val existsPolicy: FileExistsPolicy = FileExistsPolicy.AUTO_RENAME,
    val openAfterDownload: Boolean = false,
    val customHeaders: Map<String, String> = emptyMap(),
    val basicAuthHeader: String = "",
    val mirrors: List<String> = emptyList(),
    val expectedChecksum: String = "",
    val checksumAlgorithm: String = "",
    val useAccountDomain: String = "",
    val pageSourceUrl: String = "",
    val maxConnectionsPerHost: Int = 8,
    val connectTimeoutSec: Int = 20,
    val readTimeoutSec: Int = 35,
    val maxRetries: Int = 10,
    val maxRedirects: Int = 10,
    val customUserAgent: String = "",
    val torrentSelectedIndices: List<Int> = emptyList(),
    val torrentSequential: Boolean = false,
    val torrentSeedAfterFinish: Boolean = false,
    val torrentWifiOnly: Boolean = true,
    val infoJsonPath: String = ""
) {
    val hasPrimaryClip: Boolean get() = clipStart >= 0 && clipEnd > clipStart
    val hasClip: Boolean get() = hasPrimaryClip || extraClips.isNotEmpty()
}

fun parseExtraClipsSpec(raw: String): List<Pair<Int, Int>> {
    if (raw.isBlank()) return emptyList()
    return raw.split(",")
        .mapNotNull { segment ->
            val parts = segment.trim().split("-")
            if (parts.size != 2) return@mapNotNull null
            val start = parts[0].trim().toIntOrNull() ?: return@mapNotNull null
            val end = parts[1].trim().toIntOrNull() ?: return@mapNotNull null
            if (start >= 0 && end > start) start to end else null
        }
}

fun encodeExtraClipsSpec(clips: List<Pair<Int, Int>>): String {
    return clips
        .filter { (s, e) -> s >= 0 && e > s }
        .joinToString(",") { (s, e) -> "$s-$e" }
}

data class SavedMediaResult(
    val displayPath: String,
    val contentUri: String,
    val fileSizeBytes: Long,
    val checksumStatus: String = ""
)

data class ProgressUpdate(
    val fraction: Float,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedText: String,
    val etaText: String,
    val activeConnections: Int = 0,
    val segmentFractions: List<Float> = emptyList()
)

val SUPPORTED_PLATFORMS = listOf(
    "YouTube",
    "Telegram",
    "TikTok",
    "Instagram",
    "X / Twitter",
    "Facebook",
    "Threads",
    "Reddit",
    "Snapchat",
    "Pinterest",
    "Twitch",
    "SoundCloud",
    "Vimeo",
    "Bilibili",
    "Google Drive",
    "Dropbox",
    "Imgur",
    "MediaFire",
    "GitHub"
)

fun detectPlatform(url: String, extractorHint: String? = null): String {
    val lower = url.trim().lowercase(Locale.US)
    if (lower.startsWith("magnet:") || lower.substringBefore('?').endsWith(".torrent")) {
        return "Torrent"
    }
    if (lower.startsWith("ftp://")) {
        return "FTP"
    }
    val host = (Uri.parse(url).host ?: "").lowercase(Locale.US).removePrefix("www.").removePrefix("m.")
    return when {
        host.endsWith("youtube.com") || host.endsWith("youtu.be") || host.endsWith("youtube-nocookie.com") -> "YouTube"
        host == "t.me" || host.endsWith("telegram.me") || host.endsWith("telegram.dog") -> "Telegram"
        host.endsWith("tiktok.com") -> "TikTok"
        host.endsWith("instagram.com") || host == "instagr.am" -> "Instagram"
        host == "x.com" || host.endsWith(".x.com") || host.endsWith("twitter.com") ||
            host.endsWith("fxtwitter.com") || host.endsWith("vxtwitter.com") ||
            host.endsWith("twimg.com") || host == "t.co" -> "X / Twitter"
        host.endsWith("facebook.com") || host == "fb.watch" || host == "fb.com" -> "Facebook"
        host.endsWith("threads.net") -> "Threads"
        host.endsWith("reddit.com") || host == "redd.it" || host == "v.redd.it" -> "Reddit"
        host.endsWith("snapchat.com") -> "Snapchat"
        host.endsWith("pinterest.com") || host == "pin.it" -> "Pinterest"
        host.endsWith("twitch.tv") -> "Twitch"
        host.endsWith("soundcloud.com") -> "SoundCloud"
        host.endsWith("vimeo.com") -> "Vimeo"
        host.endsWith("dailymotion.com") || host == "dai.ly" -> "Dailymotion"
        host.endsWith("vk.com") || host.endsWith("vkvideo.ru") -> "VK"
        host.endsWith("bilibili.com") -> "Bilibili"
        host.endsWith("kick.com") -> "Kick"
        host.endsWith("rumble.com") -> "Rumble"
        host.endsWith("linkedin.com") -> "LinkedIn"
        host.endsWith("drive.google.com") || host.endsWith("docs.google.com") -> "Google Drive"
        host.endsWith("dropbox.com") || host.endsWith("dropboxusercontent.com") -> "Dropbox"
        host.endsWith("imgur.com") -> "Imgur"
        host.endsWith("mediafire.com") -> "MediaFire"
        host.endsWith("github.com") || host.endsWith("githubusercontent.com") -> "GitHub"
        !extractorHint.isNullOrBlank() && extractorHint != "generic" -> extractorHint
        host.isNotBlank() -> host.substringBefore('.').replaceFirstChar { it.uppercase(Locale.US) }
        else -> "Web"
    }
}

private val URL_REGEX = Regex("""(?:https?|ftp)://\S+|magnet:\?\S+""", RegexOption.IGNORE_CASE)

fun cleanUrl(raw: String?): String? {
    if (raw == null) return null
    val match = URL_REGEX.find(raw) ?: run {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("content://", true) || trimmed.startsWith("file://", true)) trimmed else null
    }
    val junk = "-–—.,;!?\"'()[]{}<>،؛"
    val cleaned = match.value.trim { ch ->
        ch.isWhitespace() || ch.category == CharCategory.FORMAT || junk.indexOf(ch) >= 0
    }
    return if (cleaned.length > 8) cleaned else null
}

fun extractAllUrls(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    val junk = "-–—.,;!?\"'()[]{}<>،؛"
    val results = LinkedHashSet<String>()
    for (line in raw.lines()) {
        val expanded = VeloUrlSecurity.expandPatternRanges(line)
        for (candidateLine in expanded) {
            URL_REGEX.findAll(candidateLine).forEach { match ->
                val cleaned = match.value.trim { ch ->
                    ch.isWhitespace() || ch.category == CharCategory.FORMAT || junk.indexOf(ch) >= 0
                }
                if (cleaned.length > 8 && isPlausibleUrl(cleaned)) {
                    results.add(cleaned)
                }
            }
        }
    }
    return results.toList()
}

fun isPlausibleUrl(url: String): Boolean {
    val trimmed = url.trim()
    val lower = trimmed.lowercase(Locale.US)
    if (lower.startsWith("magnet:?")) {
        return lower.contains("xt=urn:btih:") || lower.contains("xt=urn:btmh:")
    }
    if (lower.startsWith("content://") || lower.startsWith("file://")) {
        return true
    }
    val host = Uri.parse(trimmed).host ?: return false
    return host.contains(".") && host.length >= 4
}

fun parseClockText(text: String): Int? {
    val t = text.trim()
    if (t.isEmpty()) return null
    val parts = t.split(":")
    if (parts.size > 3) return null
    val nums = ArrayList<Int>()
    for (part in parts) {
        val n = part.trim().toIntOrNull() ?: return null
        if (n < 0) return null
        nums.add(n)
    }
    return when (nums.size) {
        1 -> nums[0]
        2 -> {
            if (nums[1] > 59) return null
            nums[0] * 60 + nums[1]
        }
        else -> {
            if (nums[1] > 59 || nums[2] > 59) return null
            nums[0] * 3600 + nums[1] * 60 + nums[2]
        }
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / 1048576.0
    return if (mb >= 1024.0) {
        String.format(Locale.US, "%.2f GB", mb / 1024.0)
    } else if (mb >= 0.1) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    }
}

fun formatTime(totalSec: Int): String {
    val safe = totalSec.coerceAtLeast(0)
    val h = safe / 3600
    val m = (safe % 3600) / 60
    val s = safe % 60
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%d:%02d", m, s)
    }
}

fun clockString(totalSec: Int): String {
    val safe = totalSec.coerceAtLeast(0)
    return String.format(
        Locale.US, "%d:%02d:%02d",
        safe / 3600, (safe % 3600) / 60, safe % 60
    )
}

fun qualityLabel(option: QualityOption): String {
    if (option.label.isNotBlank()) return option.label
    val base = qualityLabel(option.height)
    val fpsSuffix = if (option.fps >= 50) "${option.fps}" else ""
    val hdrSuffix = if (option.isHdr) " HDR" else ""
    return if (fpsSuffix.isNotEmpty()) "$base$fpsSuffix$hdrSuffix" else "$base$hdrSuffix"
}

fun qualityLabel(height: Int): String {
    return when {
        height >= 4320 -> "${height}p (8K)"
        height >= 2160 -> "${height}p (4K)"
        height >= 1440 -> "${height}p (2K)"
        else -> "${height}p"
    }
}
