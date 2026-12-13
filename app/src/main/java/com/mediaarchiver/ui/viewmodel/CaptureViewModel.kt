package com.mediaarchiver.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mediaarchiver.data.db.AudioFormat
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.MediaType
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.data.prefs.SettingsDataStore
import com.mediaarchiver.data.prefs.UserPreferences
import com.mediaarchiver.data.repository.DownloadRepository
import com.mediaarchiver.engine.DownloadCancelledException
import com.mediaarchiver.engine.Downloader
import com.mediaarchiver.engine.MediaInfo
import com.mediaarchiver.engine.cleanUrl
import com.mediaarchiver.engine.detectPlatform
import com.mediaarchiver.engine.formatTime
import com.mediaarchiver.engine.isPlausibleUrl
import com.mediaarchiver.engine.parseClockText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface InspectUi {
    data object Idle : InspectUi
    data object Loading : InspectUi
    data class Ready(val info: MediaInfo) : InspectUi
    data class Failed(val reason: String) : InspectUi
}

data class ClipValidation(
    val startSec: Int,
    val endSec: Int,
    val errorType: ClipError? = null
)

enum class ClipError {
    FORMAT,
    NEED_END,
    ORDER,
    START_BOUNDS,
    END_BOUNDS
}

data class PendingConfirmation(
    val tasks: List<DownloadTaskEntity>,
    val prioritize: Boolean,
    val estimatedBytes: Long,
    val summaryType: String,
    val clipStart: Int,
    val clipEnd: Int
)

data class CaptureUiState(
    val urlInput: String = "",
    val clipboardCandidate: String? = null,
    val dismissedClipboardUrl: String? = null,
    val audioOnly: Boolean = false,
    val audioFormat: AudioFormat = AudioFormat.M4A,
    val selectedHeight: Int = 720,
    val selectedSubtitleLang: String? = null,
    val selectedPlaylistIds: Set<String> = emptySet(),
    val playlistPerVideoMode: Boolean = false,
    val playlistItemQualities: Map<String, Int> = emptyMap(),
    val clipEnabled: Boolean = false,
    val fromText: String = "",
    val toText: String = "",
    val inspect: InspectUi = InspectUi.Idle,
    val feedbackKey: String? = null,
    val pendingConfirm: PendingConfirmation? = null
)

class CaptureViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = DownloadRepository(application)
    private val settingsStore = SettingsDataStore(application)

    val preferences: StateFlow<UserPreferences> = settingsStore.preferences.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        UserPreferences()
    )

    private val _uiState = MutableStateFlow(CaptureUiState())
    val uiState: StateFlow<CaptureUiState> = _uiState.asStateFlow()

    private var inspectJob: Job? = null
    private var lastInspectedUrl: String? = null

    init {
        viewModelScope.launch {
            settingsStore.preferences.collect { prefs ->
                _uiState.update { state ->
                    if (state.inspect is InspectUi.Idle) {
                        state.copy(
                            audioOnly = prefs.defaultMediaType == MediaType.AUDIO,
                            selectedHeight = prefs.defaultMaxHeight,
                            audioFormat = prefs.defaultAudioFormat,
                            selectedSubtitleLang = if (prefs.rememberCaptureChoices) prefs.preferredSubtitleLang else null
                        )
                    } else state
                }
            }
        }
    }

    fun onUrlChanged(raw: String) {
        _uiState.update { it.copy(urlInput = raw, feedbackKey = null) }
        scheduleInspect(raw)
    }

    fun onSharedUrlReceived(url: String) {
        _uiState.update {
            it.copy(
                urlInput = url,
                clipboardCandidate = null,
                feedbackKey = "shared"
            )
        }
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
                clipboardCandidate = null,
                feedbackKey = null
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
        Downloader.cancelInspect()
        lastInspectedUrl = null
        val prefs = preferences.value
        _uiState.update {
            it.copy(
                urlInput = "",
                inspect = InspectUi.Idle,
                clipEnabled = false,
                fromText = "",
                toText = "",
                selectedPlaylistIds = emptySet(),
                playlistPerVideoMode = false,
                playlistItemQualities = emptyMap(),
                selectedSubtitleLang = if (prefs.rememberCaptureChoices) prefs.preferredSubtitleLang else null,
                feedbackKey = null
            )
        }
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
        _uiState.update { it.copy(selectedHeight = height) }
        if (preferences.value.rememberCaptureChoices) {
            viewModelScope.launch {
                settingsStore.setDefaultMaxHeight(height)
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
        if (!state.clipEnabled) return null
        val fromEmpty = state.fromText.isBlank()
        val toEmpty = state.toText.isBlank()
        val start = if (fromEmpty) 0 else parseClockText(state.fromText)
        val end = if (toEmpty) {
            if (durationSec > 0) durationSec else null
        } else {
            parseClockText(state.toText)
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

    fun estimateBytes(): Long {
        val state = _uiState.value
        val info = (state.inspect as? InspectUi.Ready)?.info ?: return 0L
        if (info.isPlaylist) return 0L
        var base = if (state.audioOnly) {
            info.audioBytes
        } else {
            info.qualities.firstOrNull { it.height == state.selectedHeight }?.bytes ?: 0L
        }
        val clip = validateClip(info.durationSec)
        if (clip != null && clip.errorType == null && info.durationSec > 0 && base > 0) {
            base = base * (clip.endSec - clip.startSec) / info.durationSec
        }
        return base
    }

    fun submitDownload(prioritize: Boolean, onEnqueued: (Int) -> Unit) {
        val state = _uiState.value
        val target = cleanUrl(state.urlInput)
        if (target == null || !isPlausibleUrl(target)) {
            _uiState.update { it.copy(feedbackKey = "invalid_url") }
            return
        }

        val info = (state.inspect as? InspectUi.Ready)?.info
        val duration = info?.durationSec ?: 0
        val clip = validateClip(duration)
        if (clip != null && clip.errorType != null) {
            _uiState.update { it.copy(feedbackKey = "check_clip") }
            return
        }

        if (state.inspect is InspectUi.Loading) {
            inspectJob?.cancel()
            Downloader.cancelInspect()
            _uiState.update { it.copy(inspect = InspectUi.Idle) }
        }

        val tasks = buildTasks(target, info, clip)
        if (tasks.isEmpty()) return

        val est = estimateBytes()
        if (preferences.value.confirmBeforeDownload && !info?.isPlaylist.orFalse()) {
            val typeLabel = if (state.audioOnly) {
                state.audioFormat.label
            } else {
                "${state.selectedHeight}p"
            }
            _uiState.update {
                it.copy(
                    pendingConfirm = PendingConfirmation(
                        tasks = tasks,
                        prioritize = prioritize,
                        estimatedBytes = est,
                        summaryType = typeLabel,
                        clipStart = clip?.startSec ?: -1,
                        clipEnd = clip?.endSec ?: -1
                    )
                )
            }
        } else {
            enqueueTasksNow(tasks, prioritize, onEnqueued)
        }
    }

    fun confirmPendingDownload(onEnqueued: (Int) -> Unit) {
        val pending = _uiState.value.pendingConfirm ?: return
        _uiState.update { it.copy(pendingConfirm = null) }
        enqueueTasksNow(pending.tasks, pending.prioritize, onEnqueued)
    }

    fun dismissPendingDownload() {
        _uiState.update { it.copy(pendingConfirm = null) }
    }

    private fun enqueueTasksNow(
        tasks: List<DownloadTaskEntity>,
        prioritize: Boolean,
        onEnqueued: (Int) -> Unit
    ) {
        viewModelScope.launch {
            if (tasks.size == 1) {
                repository.enqueue(tasks.first(), prioritize = prioritize)
            } else {
                repository.enqueueBatch(tasks)
            }
            _uiState.update {
                it.copy(feedbackKey = if (tasks.size > 1) "queued_batch:${tasks.size}" else "queued_one")
            }
            onEnqueued(tasks.size)
        }
    }

    private fun buildTasks(
        targetUrl: String,
        info: MediaInfo?,
        clip: ClipValidation?
    ): List<DownloadTaskEntity> {
        val state = _uiState.value
        val now = System.currentTimeMillis()
        val mediaType = if (state.audioOnly) MediaType.AUDIO else MediaType.VIDEO
        val formatStr = if (state.audioOnly) state.audioFormat.ext else "mp4"
        val maxH = if (state.audioOnly) 0 else state.selectedHeight
        val detectedPlatform = info?.platform ?: detectPlatform(targetUrl)

        if (info != null && info.isPlaylist && info.playlistEntries.isNotEmpty()) {
            val chosen = info.playlistEntries.filter { it.id in state.selectedPlaylistIds }
            val list = chosen.ifEmpty { info.playlistEntries }
            return list.mapIndexed { idx, entry ->
                val itemOverride = if (state.playlistPerVideoMode) {
                    state.playlistItemQualities[entry.id] ?: if (state.audioOnly) 0 else state.selectedHeight
                } else null
                val itemAudio = if (itemOverride != null) itemOverride <= 0 else state.audioOnly
                val itemMediaType = if (itemAudio) MediaType.AUDIO else MediaType.VIDEO
                val itemFormat = if (itemAudio) state.audioFormat.ext else "mp4"
                val itemMaxH = if (itemAudio) 0 else (itemOverride ?: state.selectedHeight)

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
                    subtitleLang = if (itemAudio) null else state.selectedSubtitleLang,
                    preferredClient = info.bestClient,
                    preferredCookies = info.bestUsedCookies,
                    hasPreferred = true,
                    status = TaskStatus.QUEUED,
                    priorityOrder = now + idx
                )
            }
        }

        val clipOk = clip != null && clip.errorType == null
        val est = estimateBytes()
        return listOf(
            DownloadTaskEntity(
                url = targetUrl,
                title = info?.title ?: targetUrl,
                channelName = info?.uploader ?: "",
                platform = detectedPlatform,
                thumbnailUrl = info?.thumbnailUrl ?: "",
                durationSec = info?.durationSec ?: 0,
                mediaType = mediaType,
                targetFormat = formatStr,
                maxHeight = maxH,
                subtitleLang = if (state.audioOnly) null else state.selectedSubtitleLang,
                clipStartSec = if (clipOk && clip != null) clip.startSec else -1,
                clipEndSec = if (clipOk && clip != null) clip.endSec else -1,
                estimatedBytes = est,
                preferredClient = info?.bestClient,
                preferredCookies = info?.bestUsedCookies ?: false,
                hasPreferred = info != null,
                status = TaskStatus.QUEUED,
                priorityOrder = now
            )
        )
    }

    private fun scheduleInspect(raw: String, immediate: Boolean = false) {
        val link = cleanUrl(raw)
        if (link == null || !isPlausibleUrl(link)) {
            inspectJob?.cancel()
            Downloader.cancelInspect()
            lastInspectedUrl = null
            _uiState.update { it.copy(inspect = InspectUi.Idle) }
            return
        }
        if (link == lastInspectedUrl && _uiState.value.inspect is InspectUi.Ready) {
            return
        }

        inspectJob?.cancel()
        Downloader.cancelInspect()

        inspectJob = viewModelScope.launch {
            _uiState.update { it.copy(inspect = InspectUi.Idle) }
            if (!immediate) delay(750)
            _uiState.update { it.copy(inspect = InspectUi.Loading) }

            val result = withContext(Dispatchers.IO) {
                runCatching { Downloader.inspect(getApplication(), link) }
            }
            val found = result.getOrNull()
            if (found != null) {
                lastInspectedUrl = link
                val prefs = preferences.value
                val preferredCap = prefs.defaultMaxHeight
                val defaultHeight = found.qualities.firstOrNull { it.height == preferredCap }?.height
                    ?: found.qualities.firstOrNull { it.height <= preferredCap }?.height
                    ?: found.qualities.lastOrNull()?.height
                    ?: preferredCap
                val matchedSub = if (prefs.rememberCaptureChoices) {
                    prefs.preferredSubtitleLang?.takeIf { lang ->
                        found.subtitles.any { it.langCode.equals(lang, ignoreCase = true) }
                    }
                } else null
                _uiState.update {
                    it.copy(
                        inspect = InspectUi.Ready(found),
                        selectedHeight = defaultHeight,
                        selectedSubtitleLang = matchedSub,
                        playlistPerVideoMode = false,
                        playlistItemQualities = emptyMap(),
                        selectedPlaylistIds = if (found.isPlaylist) {
                            found.playlistEntries.map { e -> e.id }.toSet()
                        } else emptySet(),
                        fromText = if (it.clipEnabled && found.durationSec > 0) "0:00" else it.fromText,
                        toText = if (it.clipEnabled && found.durationSec > 0) formatTime(found.durationSec) else it.toText
                    )
                }
            } else {
                val err = result.exceptionOrNull()
                if (err is DownloadCancelledException) return@launch
                lastInspectedUrl = null
                val reason = err?.message?.lines()?.firstOrNull { it.isNotBlank() }?.take(140) ?: ""
                _uiState.update { it.copy(inspect = InspectUi.Failed(reason)) }
            }
        }
    }

    private fun Boolean?.orFalse(): Boolean = this == true

    override fun onCleared() {
        Downloader.cancelInspect()
        super.onCleared()
    }
}
