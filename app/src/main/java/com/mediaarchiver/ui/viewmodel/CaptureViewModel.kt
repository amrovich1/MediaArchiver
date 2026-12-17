package com.mediaarchiver.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mediaarchiver.data.db.AudioFormat
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.MediaType
import com.mediaarchiver.data.db.VideoContainer
import com.mediaarchiver.data.prefs.DownloadFileCategory
import com.mediaarchiver.data.prefs.DownloadPresetProfile
import com.mediaarchiver.data.prefs.RecentCaptureLink
import com.mediaarchiver.data.prefs.UserPreferences
import com.mediaarchiver.data.prefs.defaultDownloadPresetProfiles
import com.mediaarchiver.di.VeloAppContainer
import com.mediaarchiver.domain.ClipValidation
import com.mediaarchiver.domain.EnqueueOutcome
import com.mediaarchiver.domain.EnqueueRequest
import com.mediaarchiver.domain.SmartRecommendation
import com.mediaarchiver.engine.AuthRequiredException
import com.mediaarchiver.engine.ChapterOption
import com.mediaarchiver.engine.DirectDownloader
import com.mediaarchiver.engine.DirectFileInfo
import com.mediaarchiver.engine.DownloadCancelledException
import com.mediaarchiver.engine.DownloadFailedException
import com.mediaarchiver.engine.EarlyInspectMeta
import com.mediaarchiver.engine.InspectOutcome
import com.mediaarchiver.engine.MediaInfo
import com.mediaarchiver.engine.QualityOption
import com.mediaarchiver.engine.ScrapedPageResult
import com.mediaarchiver.engine.SniffedMediaItem
import com.mediaarchiver.engine.SnifferRecommendedException
import com.mediaarchiver.engine.TorrentInspectInfo
import com.mediaarchiver.engine.cleanUrl
import com.mediaarchiver.engine.extractAllUrls
import com.mediaarchiver.engine.formatTime
import com.mediaarchiver.engine.isPlausibleUrl
import com.mediaarchiver.security.AccountStatus
import com.mediaarchiver.security.VeloSecurePrefs
import com.mediaarchiver.security.VeloUrlSecurity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

sealed interface InspectUi {
    data object Idle : InspectUi
    data object Loading : InspectUi
    data class Ready(val info: MediaInfo) : InspectUi
    data class DirectReady(val file: DirectFileInfo) : InspectUi
    data class PageMediaReady(
        val page: ScrapedPageResult,
        val selectedUrls: Set<String>,
        val showSmallIcons: Boolean = false
    ) : InspectUi
    data class TorrentReady(
        val torrent: TorrentInspectInfo,
        val selectedIndices: Set<Int>,
        val sequential: Boolean = false
    ) : InspectUi
    data class Failed(val reason: String, val traceReport: String = "") : InspectUi
}

data class PendingConfirmation(
    val tasks: List<DownloadTaskEntity>,
    val prioritize: Boolean,
    val estimatedBytes: Long,
    val summaryType: String,
    val clipStart: Int,
    val clipEnd: Int
)

sealed interface CaptureEffect {
    data class ShowFeedback(val key: String, val isError: Boolean = false) : CaptureEffect
    data class DownloadEnqueued(val count: Int, val goToQueue: Boolean) : CaptureEffect
}

data class CaptureUiState(
    val urlInput: String = "",
    val clipboardCandidate: String? = null,
    val dismissedClipboardUrl: String? = null,
    val audioOnly: Boolean = false,
    val audioFormat: AudioFormat = AudioFormat.M4A,
    val selectedHeight: Int = 720,
    val selectedQualityUrl: String = "",
    val selectedSubtitleLang: String? = null,
    val selectedPlaylistIds: Set<String> = emptySet(),
    val playlistPerVideoMode: Boolean = false,
    val playlistItemQualities: Map<String, Int> = emptyMap(),
    val clipEnabled: Boolean = false,
    val fromText: String = "",
    val toText: String = "",
    val extraClips: List<Pair<Int, Int>> = emptyList(),
    val videoContainer: VideoContainer = VideoContainer.MP4,
    val audioBitrateKbps: Int = 192,
    val embedArtwork: Boolean = true,
    val taskFilenameTemplate: String = "",
    val taskSpeedLimitKbps: Int = 0,
    val scheduledDelayMinutes: Int = 0,
    val requireCharging: Boolean = false,
    val smartAdvice: SmartRecommendation? = null,
    val inspect: InspectUi = InspectUi.Idle,
    val recentLinks: List<RecentCaptureLink> = emptyList(),
    val pendingConfirm: PendingConfirmation? = null,
    // Universal Downloader fields
    val currentTraceReport: String = "",
    val detectedCategory: DownloadFileCategory = DownloadFileCategory.OTHER,
    val manualCategoryOverride: DownloadFileCategory? = null,
    val refererInput: String = "",
    val customHeadersInput: String = "",
    val basicAuthUser: String = "",
    val basicAuthPass: String = "",
    val mirrorsInput: String = "",
    val expectedChecksumInput: String = "",
    val selectedAccountDomain: String = "",
    val signedInDomains: List<String> = emptyList(),
    val pendingHttpWarningPrioritize: Boolean? = null,
    val pendingApkWarningPrioritize: Boolean? = null,
    val httpWarnAcknowledged: Boolean = false,
    val apkWarnAcknowledged: Boolean = false,
    val pendingDuplicateTask: DownloadTaskEntity? = null,
    val pendingDuplicatePrioritize: Boolean? = null,
    val pendingAuthPrompt: AuthRequiredException? = null,
    val pendingSnifferPrompt: SnifferRecommendedException? = null,
    val earlyMeta: EarlyInspectMeta? = null,
    val batchUrls: List<String> = emptyList(),
    val selectedProfileId: String = "fast",
    val presetProfiles: List<DownloadPresetProfile> = defaultDownloadPresetProfiles(),
    val homeStatsActive: Int = 0,
    val homeStatsLibraryCount: Int = 0,
    val homeStatsTotalBytes: Long = 0L
)

class CaptureViewModel(application: Application) : AndroidViewModel(application) {

    private val container = VeloAppContainer.from(application)
    private val settingsStore = container.settingsStore
    private val inspectUseCase = container.inspectLinkUseCase
    private val enqueueUseCase = container.enqueueDownloadUseCase
    private val smartFormatUseCase = container.smartFormatUseCase
    private val archiveRepo = container.archiveRepository

    val preferences: StateFlow<UserPreferences> = settingsStore.preferences.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        settingsStore.getCachedOrDefault()
    )

    private val _uiState = MutableStateFlow(CaptureUiState())
    val uiState: StateFlow<CaptureUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<CaptureEffect>(extraBufferCapacity = 8)
    val effects: SharedFlow<CaptureEffect> = _effects.asSharedFlow()

    private var inspectJob: Job? = null
    private var lastInspectedUrl: String? = null

    init {
        viewModelScope.launch {
            settingsStore.preferences.collect { prefs ->
                _uiState.update { state ->
                    val base = state.copy(
                        recentLinks = prefs.recentLinks,
                        selectedProfileId = prefs.selectedProfileId,
                        presetProfiles = prefs.downloadPresetProfiles
                    )
                    if (state.inspect is InspectUi.Idle && state.urlInput.isBlank()) {
                        base.copy(
                            audioOnly = prefs.defaultMediaType == MediaType.AUDIO,
                            selectedHeight = prefs.defaultMaxHeight,
                            audioFormat = prefs.defaultAudioFormat,
                            selectedSubtitleLang = if (prefs.rememberCaptureChoices) prefs.preferredSubtitleLang else null,
                            videoContainer = prefs.defaultVideoContainer,
                            audioBitrateKbps = prefs.defaultAudioBitrateKbps,
                            embedArtwork = prefs.embedArtwork,
                            requireCharging = prefs.scheduleChargingOnly,
                            taskSpeedLimitKbps = prefs.globalSpeedLimitKbps
                        )
                    } else base
                }
            }
        }
        viewModelScope.launch {
            container.downloadRepository.activeQueueCount.collect { active ->
                _uiState.update { it.copy(homeStatsActive = active) }
            }
        }
        viewModelScope.launch {
            container.downloadRepository.libraryTasks.collect { lib ->
                val completed = lib.filter { !it.isPrivateVault && it.status == com.mediaarchiver.data.db.TaskStatus.COMPLETED }
                val totalBytes = completed.sumOf { it.fileSizeBytes.coerceAtLeast(0L) }
                _uiState.update {
                    it.copy(
                        homeStatsLibraryCount = completed.size,
                        homeStatsTotalBytes = totalBytes
                    )
                }
            }
        }
        refreshSignedInAccounts()
    }

    fun refreshSignedInAccounts() {
        viewModelScope.launch(Dispatchers.IO) {
            val domains = VeloSecurePrefs.listPlatformAccounts(getApplication())
                .filter { it.status == AccountStatus.SIGNED_IN || it.status == AccountStatus.UNVERIFIED }
                .map { it.domain }
            _uiState.update { it.copy(signedInDomains = domains) }
        }
    }

    fun selectPresetProfile(profileId: String) {
        val chosen = _uiState.value.presetProfiles.firstOrNull { it.id == profileId } ?: return
        _uiState.update {
            it.copy(
                selectedProfileId = chosen.id,
                audioOnly = chosen.mediaType == MediaType.AUDIO,
                selectedHeight = chosen.maxHeight,
                videoContainer = chosen.videoContainer,
                audioFormat = chosen.audioFormat,
                audioBitrateKbps = chosen.audioBitrateKbps,
                taskSpeedLimitKbps = chosen.speedLimitKbps
            )
        }
        viewModelScope.launch {
            settingsStore.selectDownloadPresetProfile(profileId)
        }
    }

    fun onUrlChanged(raw: String) {
        val allUrls = extractAllUrls(raw).distinct()
        val cat = DownloadFileCategory.classify(url = allUrls.firstOrNull() ?: raw)
        _uiState.update {
            it.copy(
                urlInput = raw,
                batchUrls = if (allUrls.size > 1) allUrls else emptyList(),
                detectedCategory = cat,
                httpWarnAcknowledged = false,
                apkWarnAcknowledged = false,
                pendingAuthPrompt = null,
                pendingSnifferPrompt = null
            )
        }
        scheduleInspect(raw)
    }

    fun selectRecentLink(url: String) {
        _uiState.update {
            it.copy(
                urlInput = url,
                batchUrls = emptyList(),
                clipboardCandidate = null,
                detectedCategory = DownloadFileCategory.classify(url = url)
            )
        }
        scheduleInspect(url, immediate = true)
    }

    fun clearRecentLinks() {
        viewModelScope.launch {
            settingsStore.clearRecentLinks()
        }
    }

    fun onSharedUrlReceived(url: String) {
        val allUrls = extractAllUrls(url).distinct()
        _uiState.update {
            it.copy(
                urlInput = url,
                batchUrls = if (allUrls.size > 1) allUrls else emptyList(),
                clipboardCandidate = null,
                detectedCategory = DownloadFileCategory.classify(url = allUrls.firstOrNull() ?: url)
            )
        }
        _effects.tryEmit(CaptureEffect.ShowFeedback("shared"))
        scheduleInspect(url, immediate = true)
    }

    fun checkClipboardCandidate(rawClipboard: String?) {
        val candidate = cleanUrl(rawClipboard) ?: return
        if (!isPlausibleUrl(candidate)) return
        val current = _uiState.value
        val currentClean = cleanUrl(current.urlInput)
        if (candidate == currentClean || candidate == current.dismissedClipboardUrl) return
        _uiState.update { it.copy(clipboardCandidate = candidate) }
    }

    fun acceptClipboardCandidate() {
        val candidate = _uiState.value.clipboardCandidate ?: return
        _uiState.update {
            it.copy(
                urlInput = candidate,
                batchUrls = emptyList(),
                clipboardCandidate = null,
                detectedCategory = DownloadFileCategory.classify(url = candidate)
            )
        }
        scheduleInspect(candidate, immediate = true)
    }

    fun dismissClipboardCandidate() {
        val candidate = _uiState.value.clipboardCandidate
        _uiState.update {
            it.copy(
                clipboardCandidate = null,
                dismissedClipboardUrl = candidate
            )
        }
    }

    fun clearUrl() {
        inspectJob?.cancel()
        inspectUseCase.cancelOngoing()
        lastInspectedUrl = null
        val prefs = preferences.value
        _uiState.update {
            it.copy(
                urlInput = "",
                batchUrls = emptyList(),
                earlyMeta = null,
                inspect = InspectUi.Idle,
                clipEnabled = false,
                fromText = "",
                toText = "",
                extraClips = emptyList(),
                smartAdvice = null,
                scheduledDelayMinutes = 0,
                selectedPlaylistIds = emptySet(),
                playlistPerVideoMode = false,
                playlistItemQualities = emptyMap(),
                currentTraceReport = "",
                selectedQualityUrl = "",
                manualCategoryOverride = null,
                detectedCategory = DownloadFileCategory.OTHER,
                httpWarnAcknowledged = false,
                apkWarnAcknowledged = false,
                pendingAuthPrompt = null,
                pendingSnifferPrompt = null,
                selectedSubtitleLang = if (prefs.rememberCaptureChoices) prefs.preferredSubtitleLang else null
            )
        }
    }

    fun enqueueBatchLinks(prioritize: Boolean = false) {
        val state = _uiState.value
        val targets = state.batchUrls.ifEmpty { extractAllUrls(state.urlInput).distinct() }
        if (targets.isEmpty()) return
        viewModelScope.launch {
            val unique = withContext(Dispatchers.IO) {
                targets.filter { link ->
                    enqueueUseCase.findDuplicate(link, "") == null
                }
            }
            if (unique.isEmpty()) {
                _effects.emit(CaptureEffect.ShowFeedback("batch_all_duplicates", isError = true))
                return@launch
            }
            val count = enqueueUseCase.enqueueMultipleLinks(
                urls = unique,
                audioOnly = state.audioOnly,
                audioFormat = state.audioFormat,
                maxHeight = state.selectedHeight,
                videoContainer = state.videoContainer,
                audioBitrateKbps = state.audioBitrateKbps,
                embedArtwork = state.embedArtwork,
                filenameTemplate = state.taskFilenameTemplate,
                speedLimitKbps = state.taskSpeedLimitKbps,
                requireCharging = state.requireCharging,
                isPrivateVault = false,
                incognitoMode = preferences.value.incognitoModeDefault
            )
            if (count > 0) {
                _uiState.update { it.copy(urlInput = "", batchUrls = emptyList()) }
                _effects.emit(CaptureEffect.ShowFeedback("queued_batch:$count", isError = false))
                _effects.emit(CaptureEffect.DownloadEnqueued(count, goToQueue = prioritize || count > 1))
            }
        }
    }

    // ---- Universal Downloader Actions ----
    fun setCategoryOverride(cat: DownloadFileCategory?) {
        _uiState.update { it.copy(manualCategoryOverride = cat) }
    }

    fun updateAdvancedOptions(
        referer: String = _uiState.value.refererInput,
        customHeaders: String = _uiState.value.customHeadersInput,
        basicAuthUser: String = _uiState.value.basicAuthUser,
        basicAuthPass: String = _uiState.value.basicAuthPass,
        mirrors: String = _uiState.value.mirrorsInput,
        expectedChecksum: String = _uiState.value.expectedChecksumInput,
        selectedAccountDomain: String = _uiState.value.selectedAccountDomain
    ) {
        _uiState.update {
            it.copy(
                refererInput = referer,
                customHeadersInput = customHeaders,
                basicAuthUser = basicAuthUser,
                basicAuthPass = basicAuthPass,
                mirrorsInput = mirrors,
                expectedChecksumInput = expectedChecksum,
                selectedAccountDomain = selectedAccountDomain
            )
        }
    }

    fun enqueueSniffedItems(items: List<SniffedMediaItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val count = enqueueUseCase.enqueueSniffedItems(
                items = items,
                prioritize = true,
                speedLimitKbps = _uiState.value.taskSpeedLimitKbps
            )
            if (count > 0) {
                val key = if (count > 1) "queued_batch:$count" else "queued_one"
                _effects.emit(CaptureEffect.ShowFeedback(key, isError = false))
                _effects.emit(CaptureEffect.DownloadEnqueued(count, goToQueue = true))
            }
        }
    }

    fun enqueueBrowserPageWithYtDlp(
        pageUrl: String,
        pageTitle: String,
        userAgent: String,
        cookieHeader: String
    ) {
        viewModelScope.launch {
            val count = enqueueUseCase.enqueueBrowserPageForYtDlp(
                pageUrl = pageUrl,
                pageTitle = pageTitle,
                userAgent = userAgent,
                cookieHeader = cookieHeader,
                speedLimitKbps = _uiState.value.taskSpeedLimitKbps
            )
            if (count > 0) {
                _effects.emit(CaptureEffect.ShowFeedback("queued_one", isError = false))
                _effects.emit(CaptureEffect.DownloadEnqueued(count, goToQueue = true))
            } else {
                _effects.emit(CaptureEffect.ShowFeedback("invalid_url", isError = true))
            }
        }
    }

    fun toggleTorrentFile(index: Int) {
        _uiState.update { state ->
            val curr = state.inspect as? InspectUi.TorrentReady ?: return@update state
            val next = if (index in curr.selectedIndices) curr.selectedIndices - index else curr.selectedIndices + index
            state.copy(inspect = curr.copy(selectedIndices = next))
        }
    }

    fun selectAllTorrentFiles(selectAll: Boolean) {
        _uiState.update { state ->
            val curr = state.inspect as? InspectUi.TorrentReady ?: return@update state
            val next = if (selectAll) curr.torrent.files.map { it.index }.toSet() else emptySet()
            state.copy(inspect = curr.copy(selectedIndices = next))
        }
    }

    fun setTorrentSequential(seq: Boolean) {
        _uiState.update { state ->
            val curr = state.inspect as? InspectUi.TorrentReady ?: return@update state
            state.copy(inspect = curr.copy(sequential = seq))
        }
    }

    fun forceDirectDownload() {
        val target = cleanUrl(_uiState.value.urlInput) ?: return
        inspectJob?.cancel()
        inspectUseCase.cancelOngoing()
        viewModelScope.launch {
            _uiState.update { it.copy(inspect = InspectUi.Loading, pendingSnifferPrompt = null, pendingAuthPrompt = null) }
            val probe = withContext(Dispatchers.IO) {
                DirectDownloader.probeUrlOptional(
                    ctx = getApplication(),
                    url = target,
                    referer = _uiState.value.refererInput.trim(),
                    customHeaders = parseCustomHeadersMap(),
                    userAgent = preferences.value.effectiveUserAgent(),
                    basicAuthHeader = buildBasicAuthHeader(),
                    accountDomain = _uiState.value.selectedAccountDomain
                )
            }
            if (probe != null) {
                lastInspectedUrl = target
                _uiState.update {
                    it.copy(
                        inspect = InspectUi.DirectReady(probe),
                        detectedCategory = probe.detectedCategory,
                        currentTraceReport = "• [ManualDirect] OK: ${probe.mimeType} • ${probe.fileName}"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(inspect = InspectUi.Failed("تعذر فحص الرابط كملف مباشر"))
                }
            }
        }
    }

    fun dismissAuthPrompt() {
        _uiState.update { it.copy(pendingAuthPrompt = null) }
    }

    fun dismissSnifferPrompt() {
        _uiState.update { it.copy(pendingSnifferPrompt = null) }
    }

    fun confirmHttpWarning() {
        val prioritize = _uiState.value.pendingHttpWarningPrioritize ?: return
        _uiState.update { it.copy(pendingHttpWarningPrioritize = null, httpWarnAcknowledged = true) }
        submitDownload(prioritize)
    }

    fun dismissHttpWarning() {
        _uiState.update { it.copy(pendingHttpWarningPrioritize = null) }
    }

    fun confirmApkWarning() {
        val prioritize = _uiState.value.pendingApkWarningPrioritize ?: return
        _uiState.update { it.copy(pendingApkWarningPrioritize = null, apkWarnAcknowledged = true) }
        submitDownload(prioritize)
    }

    fun dismissApkWarning() {
        _uiState.update { it.copy(pendingApkWarningPrioritize = null) }
    }

    fun confirmDuplicateDownload() {
        val prioritize = _uiState.value.pendingDuplicatePrioritize ?: return
        _uiState.update { it.copy(pendingDuplicateTask = null, pendingDuplicatePrioritize = null) }
        executeValidatedDownload(prioritize, skipDuplicateCheck = true)
    }

    fun dismissDuplicateDownload() {
        _uiState.update { it.copy(pendingDuplicateTask = null, pendingDuplicatePrioritize = null) }
    }

    fun setAudioOnly(audioOnly: Boolean) {
        _uiState.update { it.copy(audioOnly = audioOnly) }
        if (preferences.value.rememberCaptureChoices) {
            viewModelScope.launch {
                settingsStore.setDefaultMediaType(if (audioOnly) MediaType.AUDIO else MediaType.VIDEO)
            }
        }
    }

    fun setAudioFormat(format: AudioFormat) {
        _uiState.update { it.copy(audioFormat = format) }
        if (preferences.value.rememberCaptureChoices) {
            viewModelScope.launch {
                settingsStore.setDefaultAudioFormat(format)
            }
        }
    }

    fun setSelectedHeight(height: Int) {
        _uiState.update { it.copy(selectedHeight = height, selectedQualityUrl = "") }
        if (preferences.value.rememberCaptureChoices) {
            viewModelScope.launch {
                settingsStore.setDefaultMaxHeight(height)
            }
        }
    }

    fun selectQuality(option: QualityOption) {
        _uiState.update {
            it.copy(
                selectedHeight = option.height,
                selectedQualityUrl = option.streamUrl
            )
        }
        if (preferences.value.rememberCaptureChoices) {
            viewModelScope.launch {
                settingsStore.setDefaultMaxHeight(option.height)
            }
        }
    }

    fun setSelectedSubtitle(langCode: String?) {
        _uiState.update { it.copy(selectedSubtitleLang = langCode) }
        if (preferences.value.rememberCaptureChoices) {
            viewModelScope.launch {
                settingsStore.setPreferredSubtitleLang(langCode)
            }
        }
    }

    fun setPlaylistPerVideoMode(perVideo: Boolean) {
        _uiState.update { it.copy(playlistPerVideoMode = perVideo) }
    }

    fun setPlaylistItemQuality(entryId: String, heightOrZero: Int) {
        _uiState.update { state ->
            state.copy(
                playlistPerVideoMode = true,
                playlistItemQualities = state.playlistItemQualities + (entryId to heightOrZero)
            )
        }
    }

    fun togglePlaylistItem(id: String) {
        _uiState.update { state ->
            val next = if (id in state.selectedPlaylistIds) {
                state.selectedPlaylistIds - id
            } else {
                state.selectedPlaylistIds + id
            }
            state.copy(selectedPlaylistIds = next)
        }
    }

    fun selectAllPlaylist(selectAll: Boolean) {
        val entries = (_uiState.value.inspect as? InspectUi.Ready)?.info?.playlistEntries ?: return
        _uiState.update {
            it.copy(selectedPlaylistIds = if (selectAll) entries.map { e -> e.id }.toSet() else emptySet())
        }
    }

    fun toggleScrapedItem(url: String) {
        _uiState.update { state ->
            val current = state.inspect as? InspectUi.PageMediaReady ?: return@update state
            val next = if (url in current.selectedUrls) {
                current.selectedUrls - url
            } else {
                current.selectedUrls + url
            }
            state.copy(inspect = current.copy(selectedUrls = next))
        }
    }

    fun toggleShowSmallIcons() {
        _uiState.update { state ->
            val current = state.inspect as? InspectUi.PageMediaReady ?: return@update state
            state.copy(inspect = current.copy(showSmallIcons = !current.showSmallIcons))
        }
    }

    fun selectAllScraped(selectAll: Boolean) {
        _uiState.update { state ->
            val current = state.inspect as? InspectUi.PageMediaReady ?: return@update state
            val visibleItems = if (current.showSmallIcons) {
                current.page.items
            } else {
                current.page.items.filterNot { it.isSmallIcon }
            }
            val next = if (selectAll) {
                visibleItems.map { it.url }.toSet()
            } else {
                emptySet()
            }
            state.copy(inspect = current.copy(selectedUrls = next))
        }
    }

    fun setClipEnabled(enabled: Boolean) {
        val duration = (_uiState.value.inspect as? InspectUi.Ready)?.info?.durationSec ?: 0
        _uiState.update { state ->
            if (enabled && state.fromText.isBlank() && state.toText.isBlank() && duration > 0) {
                state.copy(
                    clipEnabled = true,
                    fromText = "0:00",
                    toText = formatTime(duration)
                )
            } else {
                state.copy(clipEnabled = enabled)
            }
        }
    }

    fun onClipRangeSliderChange(startSec: Int, endSec: Int) {
        _uiState.update {
            it.copy(
                fromText = formatTime(startSec),
                toText = formatTime(endSec)
            )
        }
    }

    fun onFromTextChanged(v: String) {
        if (v.all { it.isDigit() || it == ':' }) {
            _uiState.update { it.copy(fromText = v) }
        }
    }

    fun onToTextChanged(v: String) {
        if (v.all { it.isDigit() || it == ':' }) {
            _uiState.update { it.copy(toText = v) }
        }
    }

    fun validateClip(durationSec: Int): ClipValidation? {
        val state = _uiState.value
        return enqueueUseCase.validateClip(state.clipEnabled, state.fromText, state.toText, durationSec)
    }

    fun setVideoContainer(container: VideoContainer) {
        _uiState.update { it.copy(videoContainer = container) }
    }

    fun setAudioBitrateKbps(kbps: Int) {
        _uiState.update { it.copy(audioBitrateKbps = kbps) }
    }

    fun setEmbedArtwork(enabled: Boolean) {
        _uiState.update { it.copy(embedArtwork = enabled) }
    }

    fun onTaskFilenameTemplateChange(template: String) {
        _uiState.update { it.copy(taskFilenameTemplate = template) }
    }

    fun setTaskSpeedLimitKbps(kbps: Int) {
        _uiState.update { it.copy(taskSpeedLimitKbps = kbps.coerceAtLeast(0)) }
    }

    fun setScheduledDelayMinutes(minutes: Int) {
        _uiState.update { it.copy(scheduledDelayMinutes = minutes.coerceAtLeast(0)) }
    }

    fun setRequireCharging(enabled: Boolean) {
        _uiState.update { it.copy(requireCharging = enabled) }
    }

    fun applySmartRecommendation() {
        val advice = _uiState.value.smartAdvice ?: return
        _uiState.update {
            it.copy(
                audioOnly = false,
                selectedHeight = advice.recommendedMaxHeight
            )
        }
    }

    fun addCurrentRangeAsExtraClip(durationSec: Int) {
        val state = _uiState.value
        val valid = enqueueUseCase.validateClip(true, state.fromText, state.toText, durationSec)
        if (valid == null || valid.errorType != null) {
            _effects.tryEmit(CaptureEffect.ShowFeedback("check_clip", isError = true))
            return
        }
        val pair = valid.startSec to valid.endSec
        _uiState.update {
            if (pair in it.extraClips) it
            else it.copy(clipEnabled = true, extraClips = it.extraClips + pair)
        }
    }

    fun removeExtraClip(index: Int) {
        _uiState.update { state ->
            val list = state.extraClips.toMutableList()
            if (index in list.indices) list.removeAt(index)
            state.copy(extraClips = list)
        }
    }

    fun selectChapterForClip(chapter: ChapterOption) {
        _uiState.update {
            it.copy(
                clipEnabled = true,
                fromText = formatTime(chapter.startSec),
                toText = formatTime(chapter.endSec)
            )
        }
    }

    fun subscribeToCurrentFeed(
        autoDownload: Boolean,
        keywordFilter: String,
        audioOnly: Boolean
    ) {
        val info = (_uiState.value.inspect as? InspectUi.Ready)?.info ?: return
        val feedUrl = cleanUrl(_uiState.value.urlInput) ?: info.url
        val lastItemUrl = info.playlistEntries.firstOrNull()?.url.orEmpty()
        viewModelScope.launch {
            archiveRepo.createSubscription(
                title = info.title,
                feedUrl = feedUrl,
                platform = info.platform,
                autoDownload = autoDownload,
                maxHeight = _uiState.value.selectedHeight,
                keywordFilter = keywordFilter,
                audioOnly = audioOnly,
                lastItemUrl = lastItemUrl
            )
            _effects.emit(CaptureEffect.ShowFeedback("subscribed", isError = false))
        }
    }

    private fun parseCustomHeadersMap(): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        val ref = _uiState.value.refererInput.trim()
        if (ref.isNotBlank()) map["Referer"] = ref
        _uiState.value.customHeadersInput.lines().forEach { line ->
            val idx = line.indexOf(':')
            if (idx > 0) {
                val k = line.substring(0, idx).trim()
                val v = line.substring(idx + 1).trim()
                if (k.isNotBlank() && v.isNotBlank()) map[k] = v
            }
        }
        return map
    }

    private fun encodeCustomHeadersJson(): String {
        val map = parseCustomHeadersMap()
        if (map.isEmpty()) return ""
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        return obj.toString()
    }

    private fun buildBasicAuthHeader(): String {
        val u = _uiState.value.basicAuthUser.trim()
        val p = _uiState.value.basicAuthPass
        if (u.isBlank() && p.isBlank()) return ""
        val token = android.util.Base64.encodeToString("$u:$p".toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
        return "Basic $token"
    }

    private fun encodeMirrorsJson(): String {
        val mirrors = _uiState.value.mirrorsInput.lines().mapNotNull { cleanUrl(it) }.distinct()
        if (mirrors.isEmpty()) return ""
        return JSONArray(mirrors).toString()
    }

    fun submitDownload(prioritize: Boolean) {
        val state = _uiState.value
        val activeUrl = when (val cur = state.inspect) {
            is InspectUi.DirectReady -> cur.file.finalUrl.ifBlank { cur.file.url }
            is InspectUi.Ready -> cur.info.url
            is InspectUi.PageMediaReady -> cur.page.pageUrl
            is InspectUi.TorrentReady -> cur.torrent.sourceUri
            else -> cleanUrl(state.urlInput) ?: state.urlInput
        }
        val activeMime = (state.inspect as? InspectUi.DirectReady)?.file?.mimeType.orEmpty()
        val activeTitle = (state.inspect as? InspectUi.DirectReady)?.file?.fileName
            ?: (state.inspect as? InspectUi.Ready)?.info?.title
            ?: activeUrl

        if (!state.httpWarnAcknowledged && VeloUrlSecurity.isInsecureHttpUrl(activeUrl)) {
            _uiState.update { it.copy(pendingHttpWarningPrioritize = prioritize) }
            return
        }
        if (!state.apkWarnAcknowledged && VeloUrlSecurity.isExecutableOrPackage(activeTitle, activeMime, activeUrl)) {
            _uiState.update { it.copy(pendingApkWarningPrioritize = prioritize) }
            return
        }
        executeValidatedDownload(prioritize, skipDuplicateCheck = false)
    }

    private fun executeValidatedDownload(prioritize: Boolean, skipDuplicateCheck: Boolean) {
        val state = _uiState.value
        if (state.inspect is InspectUi.Loading) {
            inspectJob?.cancel()
            inspectUseCase.cancelOngoing()
            _uiState.update { it.copy(inspect = InspectUi.Idle) }
        }

        val targetUrl = when (val cur = state.inspect) {
            is InspectUi.DirectReady -> cur.file.finalUrl.ifBlank { cur.file.url }
            is InspectUi.Ready -> cur.info.url
            is InspectUi.PageMediaReady -> cur.page.pageUrl
            is InspectUi.TorrentReady -> cur.torrent.sourceUri
            else -> cleanUrl(state.urlInput) ?: state.urlInput
        }
        val targetTitle = when (val cur = state.inspect) {
            is InspectUi.DirectReady -> cur.file.fileName
            is InspectUi.Ready -> cur.info.title
            is InspectUi.TorrentReady -> cur.torrent.name
            else -> ""
        }

        viewModelScope.launch {
            if (!skipDuplicateCheck && targetUrl.isNotBlank()) {
                val dup = enqueueUseCase.findDuplicate(targetUrl, targetTitle)
                if (dup != null) {
                    _uiState.update {
                        it.copy(
                            pendingDuplicateTask = dup,
                            pendingDuplicatePrioritize = prioritize
                        )
                    }
                    return@launch
                }
            }

            val scheduledAt = if (state.scheduledDelayMinutes > 0) {
                System.currentTimeMillis() + state.scheduledDelayMinutes * 60_000L
            } else 0L
            val headersJson = encodeCustomHeadersJson()
            val basicAuth = buildBasicAuthHeader()
            val mirrorsJson = encodeMirrorsJson()
            val expectedHash = state.expectedChecksumInput.trim()
            val hashAlg = VeloUrlSecurity.detectChecksumAlgorithm(expectedHash).orEmpty()
            val chosenCategory = state.manualCategoryOverride ?: state.detectedCategory

            when (val currentInspect = state.inspect) {
                is InspectUi.DirectReady -> {
                    val outcome = enqueueUseCase.prepareOrEnqueueDirect(
                        file = currentInspect.file,
                        prioritize = prioritize,
                        confirmBeforeDownload = preferences.value.confirmBeforeDownload,
                        filenameTemplate = state.taskFilenameTemplate,
                        speedLimitKbps = state.taskSpeedLimitKbps,
                        scheduledAtMs = scheduledAt,
                        requireCharging = state.requireCharging,
                        profileCategory = state.manualCategoryOverride ?: currentInspect.file.detectedCategory,
                        resolutionTrace = state.currentTraceReport,
                        customHeadersJson = headersJson,
                        basicAuthHeader = basicAuth,
                        mirrorsJson = mirrorsJson,
                        expectedChecksum = expectedHash,
                        checksumAlgorithm = hashAlg,
                        useAccountDomain = state.selectedAccountDomain,
                        pageSourceUrl = state.refererInput.trim().ifBlank { currentInspect.file.refererUrl },
                        httpInsecureWarned = state.httpWarnAcknowledged,
                        apkWarned = state.apkWarnAcknowledged
                    )
                    handleEnqueueOutcome(outcome, prioritize)
                    return@launch
                }

                is InspectUi.PageMediaReady -> {
                    val chosen = currentInspect.page.items.filter { it.url in currentInspect.selectedUrls }
                    if (chosen.isEmpty()) return@launch
                    val count = enqueueUseCase.enqueueScrapedItems(
                        page = currentInspect.page,
                        items = chosen,
                        prioritize = prioritize,
                        filenameTemplate = state.taskFilenameTemplate,
                        speedLimitKbps = state.taskSpeedLimitKbps,
                        scheduledAtMs = scheduledAt,
                        requireCharging = state.requireCharging,
                        resolutionTrace = state.currentTraceReport,
                        customHeadersJson = headersJson,
                        basicAuthHeader = basicAuth,
                        useAccountDomain = state.selectedAccountDomain,
                        httpInsecureWarned = state.httpWarnAcknowledged,
                        apkWarned = state.apkWarnAcknowledged
                    )
                    if (count > 0) {
                        val key = if (count > 1) "queued_batch:$count" else "queued_one"
                        _effects.emit(CaptureEffect.ShowFeedback(key, isError = false))
                        _effects.emit(CaptureEffect.DownloadEnqueued(count, goToQueue = prioritize || count > 1))
                    }
                    return@launch
                }

                is InspectUi.TorrentReady -> {
                    val count = enqueueUseCase.enqueueTorrent(
                        torrent = currentInspect.torrent,
                        selectedFileIndices = currentInspect.selectedIndices,
                        sequential = currentInspect.sequential,
                        prioritize = prioritize,
                        speedLimitKbps = state.taskSpeedLimitKbps,
                        scheduledAtMs = scheduledAt,
                        requireCharging = state.requireCharging,
                        resolutionTrace = state.currentTraceReport
                    )
                    if (count > 0) {
                        _effects.emit(CaptureEffect.ShowFeedback("queued_one", isError = false))
                        _effects.emit(CaptureEffect.DownloadEnqueued(count, goToQueue = true))
                    }
                    return@launch
                }

                else -> Unit
            }

            val info = (state.inspect as? InspectUi.Ready)?.info
            val outcome = enqueueUseCase.prepareOrEnqueue(
                EnqueueRequest(
                    rawUrl = state.urlInput,
                    audioOnly = state.audioOnly,
                    audioFormat = state.audioFormat,
                    selectedHeight = state.selectedHeight,
                    selectedSubtitleLang = state.selectedSubtitleLang,
                    selectedPlaylistIds = state.selectedPlaylistIds,
                    playlistPerVideoMode = state.playlistPerVideoMode,
                    playlistItemQualities = state.playlistItemQualities,
                    clipEnabled = state.clipEnabled,
                    fromText = state.fromText,
                    toText = state.toText,
                    mediaInfo = info,
                    prioritize = prioritize,
                    confirmBeforeDownload = preferences.value.confirmBeforeDownload,
                    videoContainer = state.videoContainer,
                    audioBitrateKbps = state.audioBitrateKbps,
                    embedArtwork = state.embedArtwork,
                    extraClips = state.extraClips,
                    filenameTemplate = state.taskFilenameTemplate,
                    speedLimitKbps = state.taskSpeedLimitKbps,
                    scheduledAtMs = scheduledAt,
                    requireCharging = state.requireCharging,
                    profileCategory = if (state.audioOnly) DownloadFileCategory.AUDIO else chosenCategory,
                    resolutionTrace = state.currentTraceReport,
                    customHeadersJson = headersJson,
                    basicAuthHeader = basicAuth,
                    mirrorsJson = mirrorsJson,
                    expectedChecksum = expectedHash,
                    checksumAlgorithm = hashAlg,
                    useAccountDomain = state.selectedAccountDomain,
                    pageSourceUrl = state.refererInput.trim(),
                    httpInsecureWarned = state.httpWarnAcknowledged,
                    apkWarned = state.apkWarnAcknowledged,
                    selectedQualityUrl = state.selectedQualityUrl
                )
            )
            handleEnqueueOutcome(outcome, prioritize)
        }
    }

    private suspend fun handleEnqueueOutcome(outcome: EnqueueOutcome, prioritize: Boolean) {
        when (outcome) {
            is EnqueueOutcome.ValidationError -> {
                _effects.emit(CaptureEffect.ShowFeedback(outcome.feedbackKey, isError = true))
            }
            is EnqueueOutcome.NeedsConfirmation -> {
                _uiState.update {
                    it.copy(
                        pendingConfirm = PendingConfirmation(
                            tasks = outcome.tasks,
                            prioritize = outcome.prioritize,
                            estimatedBytes = outcome.estimatedBytes,
                            summaryType = outcome.summaryType,
                            clipStart = outcome.clipStart,
                            clipEnd = outcome.clipEnd
                        )
                    )
                }
            }
            is EnqueueOutcome.Enqueued -> {
                val key = if (outcome.count > 1) "queued_batch:${outcome.count}" else "queued_one"
                _effects.emit(CaptureEffect.ShowFeedback(key, isError = false))
                _effects.emit(CaptureEffect.DownloadEnqueued(outcome.count, goToQueue = prioritize || outcome.count > 1))
            }
        }
    }

    fun confirmPendingDownload() {
        val pending = _uiState.value.pendingConfirm ?: return
        _uiState.update { it.copy(pendingConfirm = null) }
        val info = (_uiState.value.inspect as? InspectUi.Ready)?.info
        val url = cleanUrl(_uiState.value.urlInput) ?: _uiState.value.urlInput
        viewModelScope.launch {
            val count = enqueueUseCase.commitTasks(pending.tasks, pending.prioritize, info, url)
            if (count > 0) {
                val key = if (count > 1) "queued_batch:$count" else "queued_one"
                _effects.emit(CaptureEffect.ShowFeedback(key, isError = false))
                _effects.emit(CaptureEffect.DownloadEnqueued(count, goToQueue = pending.prioritize))
            }
        }
    }

    fun dismissPendingDownload() {
        _uiState.update { it.copy(pendingConfirm = null) }
    }

    private fun scheduleInspect(raw: String, immediate: Boolean = false) {
        val allUrls = extractAllUrls(raw).distinct()
        if (allUrls.size > 1) {
            inspectJob?.cancel()
            inspectUseCase.cancelOngoing()
            lastInspectedUrl = null
            _uiState.update { it.copy(inspect = InspectUi.Idle, earlyMeta = null, batchUrls = allUrls) }
            return
        }
        val link = allUrls.firstOrNull() ?: cleanUrl(raw)
        if (link == null || !isPlausibleUrl(link)) {
            inspectJob?.cancel()
            inspectUseCase.cancelOngoing()
            lastInspectedUrl = null
            _uiState.update { it.copy(inspect = InspectUi.Idle, earlyMeta = null) }
            return
        }
        val currentInspect = _uiState.value.inspect
        val alreadyInspected = currentInspect is InspectUi.Ready ||
            currentInspect is InspectUi.DirectReady ||
            currentInspect is InspectUi.PageMediaReady ||
            currentInspect is InspectUi.TorrentReady
        if (link == lastInspectedUrl && alreadyInspected) {
            return
        }

        inspectJob?.cancel()
        inspectUseCase.cancelOngoing()

        inspectJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    inspect = InspectUi.Idle,
                    earlyMeta = null,
                    smartAdvice = null,
                    pendingAuthPrompt = null,
                    pendingSnifferPrompt = null
                )
            }
            if (!immediate) delay(350)
            _uiState.update { it.copy(inspect = InspectUi.Loading) }

            val result = inspectUseCase(
                url = link,
                customHeaders = parseCustomHeadersMap(),
                skipCookies = false,
                onEarlyMeta = { meta ->
                    _uiState.update { it.copy(earlyMeta = meta) }
                }
            )
            _uiState.update { it.copy(earlyMeta = null) }
            when (val outcome = result.getOrNull()) {
                is InspectOutcome.YtDlpMedia -> {
                    val found = outcome.info
                    lastInspectedUrl = link
                    val prefs = preferences.value
                    val preferredCap = prefs.defaultMaxHeight
                    val hasDirectVariants = found.qualities.any { it.streamUrl.isNotBlank() }
                    val pickedOption = if (hasDirectVariants) {
                        found.qualities.filter { it.isMp4 && !it.isHls }.maxByOrNull { it.height }
                            ?: found.qualities.maxByOrNull { it.height }
                    } else {
                        found.qualities.firstOrNull { it.height == preferredCap }
                            ?: found.qualities.filter { it.height <= preferredCap }.maxByOrNull { it.height }
                            ?: found.qualities.lastOrNull()
                    }
                    val defaultHeight = pickedOption?.height ?: preferredCap
                    val defaultQualityUrl = pickedOption?.streamUrl.orEmpty()
                    val matchedSub = if (prefs.rememberCaptureChoices) {
                        prefs.preferredSubtitleLang?.takeIf { lang ->
                            found.subtitles.any { it.langCode.equals(lang, ignoreCase = true) }
                        }
                    } else null
                    val advice = if (prefs.smartQualityEnabled && !found.isPlaylist) {
                        smartFormatUseCase.evaluate(found.qualities, preferredCap)
                    } else null
                    _uiState.update {
                        it.copy(
                            inspect = InspectUi.Ready(found),
                            currentTraceReport = outcome.traceReport,
                            detectedCategory = DownloadFileCategory.VIDEO,
                            selectedHeight = defaultHeight,
                            selectedQualityUrl = defaultQualityUrl,
                            selectedSubtitleLang = matchedSub,
                            smartAdvice = advice,
                            playlistPerVideoMode = false,
                            playlistItemQualities = emptyMap(),
                            selectedPlaylistIds = if (found.isPlaylist) {
                                found.playlistEntries.map { e -> e.id }.toSet()
                            } else emptySet(),
                            fromText = if (it.clipEnabled && found.durationSec > 0) "0:00" else it.fromText,
                            toText = if (it.clipEnabled && found.durationSec > 0) formatTime(found.durationSec) else it.toText
                        )
                    }
                }

                is InspectOutcome.DirectFile -> {
                    lastInspectedUrl = link
                    _uiState.update {
                        it.copy(
                            inspect = InspectUi.DirectReady(outcome.file),
                            currentTraceReport = outcome.traceReport,
                            detectedCategory = outcome.file.detectedCategory,
                            smartAdvice = null,
                            selectedPlaylistIds = emptySet(),
                            playlistPerVideoMode = false,
                            playlistItemQualities = emptyMap()
                        )
                    }
                }

                is InspectOutcome.PageMedia -> {
                    lastInspectedUrl = link
                    val defaultSelected = outcome.page.items
                        .filterNot { it.isSmallIcon }
                        .map { it.url }
                        .toSet()
                        .ifEmpty { outcome.page.items.map { it.url }.toSet() }
                    _uiState.update {
                        it.copy(
                            inspect = InspectUi.PageMediaReady(
                                page = outcome.page,
                                selectedUrls = defaultSelected,
                                showSmallIcons = false
                            ),
                            currentTraceReport = outcome.traceReport,
                            detectedCategory = DownloadFileCategory.IMAGE,
                            smartAdvice = null,
                            selectedPlaylistIds = emptySet(),
                            playlistPerVideoMode = false,
                            playlistItemQualities = emptyMap()
                        )
                    }
                }

                is InspectOutcome.TorrentMedia -> {
                    lastInspectedUrl = link
                    _uiState.update {
                        it.copy(
                            inspect = InspectUi.TorrentReady(
                                torrent = outcome.torrent,
                                selectedIndices = outcome.torrent.files.map { f -> f.index }.toSet(),
                                sequential = false
                            ),
                            currentTraceReport = outcome.traceReport,
                            detectedCategory = DownloadFileCategory.TORRENT,
                            smartAdvice = null,
                            selectedPlaylistIds = emptySet(),
                            playlistPerVideoMode = false,
                            playlistItemQualities = emptyMap()
                        )
                    }
                }

                null -> {
                    val err = result.exceptionOrNull()
                    if (err is DownloadCancelledException) return@launch
                    lastInspectedUrl = null
                    when (err) {
                        is AuthRequiredException -> {
                            _uiState.update {
                                it.copy(
                                    inspect = InspectUi.Failed(err.message ?: "يتطلب تسجيل دخول", err.traceReport),
                                    currentTraceReport = err.traceReport,
                                    pendingAuthPrompt = err
                                )
                            }
                        }
                        is SnifferRecommendedException -> {
                            _uiState.update {
                                it.copy(
                                    inspect = InspectUi.Failed(err.message ?: "تعذر التحليل التلقائي", err.traceReport),
                                    currentTraceReport = err.traceReport,
                                    pendingSnifferPrompt = err
                                )
                            }
                        }
                        else -> {
                            val reason = err?.message?.trim()?.take(240) ?: ""
                            val trace = (err as? DownloadFailedException)?.traceReport.orEmpty()
                            _uiState.update {
                                it.copy(
                                    inspect = InspectUi.Failed(reason, trace),
                                    currentTraceReport = trace
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onCleared() {
        inspectUseCase.cancelOngoing()
        super.onCleared()
    }
}
