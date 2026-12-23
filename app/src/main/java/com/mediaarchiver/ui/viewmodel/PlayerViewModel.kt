package com.mediaarchiver.ui.viewmodel

import android.app.Application
import android.content.ComponentName
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.google.common.util.concurrent.ListenableFuture
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.EngineKind
import com.mediaarchiver.data.db.MediaType
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.di.VeloAppContainer
import com.mediaarchiver.playback.VeloPlaybackService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

data class PlayerUiState(
    val currentTask: DownloadTaskEntity? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isExpanded: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val loopPointAMs: Long? = null,
    val loopPointBMs: Long? = null,
    val sleepRemainingMs: Long? = null,
    val hasTextTracks: Boolean = false,
    val subtitlesEnabled: Boolean = true,
    val audioOnlyPlayback: Boolean = false,
    val paletteAccent: Color? = null,
    val paletteBackdrop: Color? = null
)

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val archiveRepository = VeloAppContainer.from(application).archiveRepository
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null

    val activeExoPlayer: StateFlow<ExoPlayer?> = VeloPlaybackService.activePlayer

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val rememberedPositions = mutableMapOf<Long, Long>()
    private var lastSavedTickMs = 0L
    private var sleepJob: Job? = null
    private var paletteJob: Job? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val ctrl = controller ?: return
            val dur = ctrl.duration.coerceAtLeast(0L)
            _uiState.update { it.copy(durationMs = dur) }
            if (playbackState == Player.STATE_ENDED) {
                _uiState.value.currentTask?.let { rememberedPositions.remove(it.id) }
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            val hasText = tracks.groups.any { it.type == C.TRACK_TYPE_TEXT }
            _uiState.update { it.copy(hasTextTracks = hasText) }
        }
    }

    init {
        viewModelScope.launch {
            ensureController()
        }

        viewModelScope.launch {
            while (isActive) {
                val ctrl = controller
                val state = _uiState.value
                if (ctrl != null && state.currentTask != null) {
                    val pos = ctrl.currentPosition.coerceAtLeast(0L)
                    val dur = ctrl.duration.coerceAtLeast(0L)

                    val loopA = state.loopPointAMs
                    val loopB = state.loopPointBMs
                    if (ctrl.isPlaying && loopA != null && loopB != null && loopB > loopA && pos >= loopB) {
                        ctrl.seekTo(loopA)
                    }

                    if (ctrl.isPlaying && pos > 0L) {
                        rememberedPositions[state.currentTask.id] = pos
                        val now = System.currentTimeMillis()
                        if (state.currentTask.id > 0L && now - lastSavedTickMs >= 3_000L) {
                            lastSavedTickMs = now
                            viewModelScope.launch {
                                archiveRepository.recordWatchPosition(state.currentTask.id, pos, dur)
                            }
                        }
                    }

                    if (ctrl.isPlaying || pos != state.positionMs || dur != state.durationMs) {
                        _uiState.update {
                            it.copy(
                                positionMs = pos,
                                durationMs = dur,
                                isPlaying = ctrl.isPlaying
                            )
                        }
                    }
                }
                delay(280)
            }
        }
    }

    private suspend fun ensureController(): MediaController? {
        controller?.let { return it }
        val existingFuture = controllerFuture ?: MediaController.Builder(
            appContext,
            SessionToken(appContext, ComponentName(appContext, VeloPlaybackService::class.java))
        ).buildAsync().also { controllerFuture = it }

        return suspendCancellableCoroutine { cont ->
            existingFuture.addListener(
                {
                    val resolved = runCatching { existingFuture.get() }.getOrNull()
                    if (resolved != null && controller == null) {
                        resolved.addListener(playerListener)
                        controller = resolved
                    }
                    if (cont.isActive) cont.resume(resolved)
                },
                ContextCompat.getMainExecutor(appContext)
            )
        }
    }

    fun playTask(
        task: DownloadTaskEntity,
        expand: Boolean = true,
        forceAudioOnly: Boolean = task.isAudioOnly
    ) {
        val uriStr = task.outputUri ?: return
        if (com.mediaarchiver.security.VaultStore.isEncrypted(task)) {
            viewModelScope.launch {
                val plain = com.mediaarchiver.security.VaultStore.openForPlayback(appContext, task)
                    ?: return@launch
                playTask(task.copy(outputUri = plain.toString()), expand, forceAudioOnly)
            }
            return
        }
        val uri = Uri.parse(uriStr)

        _uiState.update {
            PlayerUiState(
                currentTask = task,
                isPlaying = true,
                positionMs = rememberedPositions[task.id] ?: 0L,
                durationMs = (task.durationSec * 1000L).coerceAtLeast(0L),
                isExpanded = expand,
                playbackSpeed = it.playbackSpeed,
                subtitlesEnabled = it.subtitlesEnabled,
                audioOnlyPlayback = forceAudioOnly || task.isAudioOnly
            )
        }

        extractThumbnailPalette(task.thumbnailUrl)

        viewModelScope.launch {
            val ctrl = ensureController() ?: return@launch
            val metadata = MediaMetadata.Builder()
                .setTitle(task.title)
                .setArtist(task.channelName.ifBlank { task.platform })
                .apply {
                    if (task.thumbnailUrl.isNotBlank()) {
                        setArtworkUri(Uri.parse(task.thumbnailUrl))
                    }
                }
                .build()

            val mediaItem = MediaItem.Builder()
                .setMediaId(task.id.toString())
                .setUri(uri)
                .setMediaMetadata(metadata)
                .build()

            ctrl.setMediaItem(mediaItem)
            ctrl.playbackParameters = PlaybackParameters(_uiState.value.playbackSpeed)
            ctrl.trackSelectionParameters = ctrl.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !_uiState.value.subtitlesEnabled)
                .build()
            ctrl.prepare()

            val persistedPos = if (task.id > 0L) archiveRepository.getSavedWatchPosition(task.id) else 0L
            val resumeAt = rememberedPositions[task.id] ?: persistedPos
            if (resumeAt > 2_000L) {
                ctrl.seekTo(resumeAt)
            }
            ctrl.playWhenReady = true
            ctrl.play()
        }
    }

    /** Plays any video or audio document URI picked from the user's device. */
    fun playLocalUri(uri: Uri, expand: Boolean = true) {
        viewModelScope.launch {
            val task = withContext(Dispatchers.IO) {
                val cr = appContext.contentResolver
                val displayName = runCatching {
                    cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
                    }
                }.getOrNull()?.takeIf { it.isNotBlank() }
                    ?: uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null }
                    ?: "Device Media"

                val mime = runCatching { cr.getType(uri) }.getOrNull().orEmpty()
                val ext = displayName.substringAfterLast('.', "").lowercase()
                val retriever = MediaMetadataRetriever()
                var durationSec = 0
                var hasVideoTrack = false
                var artist = ""
                var embeddedTitle = ""
                runCatching {
                    retriever.setDataSource(appContext, uri)
                    durationSec = ((retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000L).toInt()
                    hasVideoTrack = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)?.equals("yes", ignoreCase = true) == true
                    artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty()
                    embeddedTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE).orEmpty()
                }
                runCatching { retriever.release() }

                val audioExts = setOf("mp3", "m4a", "opus", "ogg", "flac", "wav", "aac", "wma", "amr", "aiff", "alac", "ape")
                val isAudio = when {
                    mime.startsWith("audio/") && !hasVideoTrack -> true
                    mime.startsWith("video/") || hasVideoTrack -> false
                    else -> ext in audioExts
                }

                DownloadTaskEntity(
                    id = -System.currentTimeMillis().coerceAtLeast(1L),
                    url = uri.toString(),
                    title = embeddedTitle.ifBlank { displayName.substringBeforeLast('.').ifBlank { displayName } },
                    channelName = artist,
                    platform = "Device",
                    engineKind = EngineKind.DIRECT,
                    status = TaskStatus.COMPLETED,
                    mediaType = if (isAudio) MediaType.AUDIO else MediaType.VIDEO,
                    targetFormat = ext.ifBlank { if (isAudio) "mp3" else "mp4" },
                    mimeType = mime,
                    durationSec = durationSec,
                    outputUri = uri.toString()
                )
            }
            playTask(task = task, expand = expand && !task.isAudioOnly, forceAudioOnly = task.isAudioOnly)
        }
    }

    fun togglePlayPause() {
        val ctrl = controller ?: return
        if (ctrl.isPlaying) {
            ctrl.pause()
        } else {
            if (ctrl.playbackState == Player.STATE_ENDED) {
                ctrl.seekTo(0L)
            }
            ctrl.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val target = positionMs.coerceAtLeast(0L)
        controller?.seekTo(target)
        _uiState.update { it.copy(positionMs = target) }
    }

    fun seekBy(deltaMs: Long) {
        val dur = _uiState.value.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
        val target = (_uiState.value.positionMs + deltaMs).coerceIn(0L, dur)
        seekTo(target)
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 3.0f)
        controller?.setPlaybackSpeed(clamped)
        _uiState.update { it.copy(playbackSpeed = clamped) }
    }

    fun cycleABLoop() {
        val state = _uiState.value
        val currentPos = state.positionMs
        when {
            state.loopPointAMs == null -> {
                _uiState.update { it.copy(loopPointAMs = currentPos, loopPointBMs = null) }
            }
            state.loopPointBMs == null -> {
                val a = state.loopPointAMs
                if (currentPos > a + 500L) {
                    _uiState.update { it.copy(loopPointBMs = currentPos) }
                    seekTo(a)
                } else {
                    _uiState.update { it.copy(loopPointAMs = null, loopPointBMs = null) }
                }
            }
            else -> {
                _uiState.update { it.copy(loopPointAMs = null, loopPointBMs = null) }
            }
        }
    }

    fun setSleepTimerMinutes(minutes: Int) {
        sleepJob?.cancel()
        if (minutes <= 0) {
            _uiState.update { it.copy(sleepRemainingMs = null) }
            return
        }
        val totalMs = minutes * 60_000L
        _uiState.update { it.copy(sleepRemainingMs = totalMs) }
        sleepJob = viewModelScope.launch {
            var remaining = totalMs
            while (remaining > 0L && isActive) {
                delay(1000L)
                remaining = (remaining - 1000L).coerceAtLeast(0L)
                _uiState.update { it.copy(sleepRemainingMs = remaining) }
            }
            if (isActive) {
                controller?.pause()
                _uiState.update { it.copy(sleepRemainingMs = null, isPlaying = false) }
            }
        }
    }

    fun toggleSubtitles() {
        val newEnabled = !_uiState.value.subtitlesEnabled
        _uiState.update { it.copy(subtitlesEnabled = newEnabled) }
        controller?.let { ctrl ->
            ctrl.trackSelectionParameters = ctrl.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !newEnabled)
                .build()
        }
    }

    fun toggleAudioOnlyMode() {
        val task = _uiState.value.currentTask ?: return
        if (task.isAudioOnly) return
        _uiState.update { it.copy(audioOnlyPlayback = !it.audioOnlyPlayback) }
    }

    fun setExpanded(expanded: Boolean) {
        _uiState.update { it.copy(isExpanded = expanded) }
    }

    fun close() {
        sleepJob?.cancel()
        controller?.run {
            stop()
            clearMediaItems()
        }
        _uiState.value = PlayerUiState()
    }

    private fun extractThumbnailPalette(url: String) {
        paletteJob?.cancel()
        if (url.isBlank()) {
            _uiState.update { it.copy(paletteAccent = null, paletteBackdrop = null) }
            return
        }
        paletteJob = viewModelScope.launch {
            val colors = withContext(Dispatchers.IO) {
                runCatching {
                    val loader = ImageLoader(appContext)
                    val request = ImageRequest.Builder(appContext)
                        .data(url)
                        .allowHardware(false)
                        .size(256)
                        .build()
                    val result = loader.execute(request)
                    val bitmap = ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
                        ?: return@runCatching null
                    val palette = Palette.from(bitmap).generate()
                    val vibrant = palette.getVibrantColor(0).takeIf { it != 0 }
                        ?: palette.getLightVibrantColor(0).takeIf { it != 0 }
                    val muted = palette.getDarkMutedColor(0).takeIf { it != 0 }
                        ?: palette.getMutedColor(0).takeIf { it != 0 }
                    vibrant to muted
                }.getOrNull()
            }
            if (colors != null) {
                _uiState.update {
                    it.copy(
                        paletteAccent = colors.first?.let { c -> Color(c) },
                        paletteBackdrop = colors.second?.let { c -> Color(c) }
                    )
                }
            }
        }
    }

    override fun onCleared() {
        sleepJob?.cancel()
        paletteJob?.cancel()
        controller?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        controllerFuture = null
        super.onCleared()
    }
}
