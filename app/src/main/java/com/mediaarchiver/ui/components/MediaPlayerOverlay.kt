package com.mediaarchiver.ui.components

import android.content.Context
import android.media.AudioManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.mediaarchiver.R
import com.mediaarchiver.engine.formatTime
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloLinearProgress
import com.mediaarchiver.ui.designsystem.VeloMotion
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSlider
import com.mediaarchiver.ui.theme.str
import com.mediaarchiver.ui.viewmodel.PlayerUiState
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun MiniPlayerBar(
    state: PlayerUiState,
    onTogglePlay: () -> Unit,
    onExpand: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val task = state.currentTask ?: return
    val colors = VeloDS.colors
    val accentColor = state.paletteAccent ?: colors.accent
    val fraction = if (state.durationMs > 0L) {
        (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .border(
                width = 0.75.dp,
                color = colors.hairline.copy(alpha = 0.7f),
                shape = RoundedCornerShape(VeloRadii.lg)
            )
            .clickable { onExpand() }
            .testTag("mini_player_bar"),
        shape = RoundedCornerShape(VeloRadii.lg),
        color = colors.surfaceHigh,
        tonalElevation = 4.dp
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(VeloRadii.sm))
                        .background(colors.surfaceHighest)
                        .border(1.dp, accentColor.copy(alpha = 0.4f), RoundedCornerShape(VeloRadii.sm)),
                    contentAlignment = Alignment.Center
                ) {
                    if (task.thumbnailUrl.isNotBlank()) {
                        AsyncImage(
                            model = task.thumbnailUrl,
                            contentDescription = task.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = if (state.audioOnlyPlayback) VeloIcons.Audio else VeloIcons.Video,
                            contentDescription = null,
                            tint = accentColor
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = VeloDS.type.body,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${formatTime((state.positionMs / 1000).toInt())} / ${formatTime((state.durationMs / 1000).toInt())}",
                        style = VeloDS.type.monoTabular,
                        color = colors.textSecondary,
                        maxLines = 1
                    )
                }

                IconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier.testTag("mini_player_play_pause")
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) VeloIcons.Pause else VeloIcons.Play,
                        contentDescription = if (state.isPlaying) str(R.string.action_pause) else str(R.string.action_play),
                        tint = colors.accent
                    )
                }

                IconButton(
                    onClick = onExpand,
                    modifier = Modifier.testTag("mini_player_expand")
                ) {
                    Icon(
                        imageVector = VeloIcons.ExpandLess,
                        contentDescription = str(R.string.player_expand),
                        tint = colors.textSecondary
                    )
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("mini_player_close")
                ) {
                    Icon(
                        imageVector = VeloIcons.Close,
                        contentDescription = str(R.string.player_close),
                        tint = colors.textSecondary
                    )
                }
            }

            VeloLinearProgress(
                progress = fraction,
                height = 3.dp
            )
        }
    }
}

@Composable
fun FullPlayerOverlay(
    state: PlayerUiState,
    exoPlayer: ExoPlayer?,
    isInPipMode: Boolean,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onCycleABLoop: () -> Unit,
    onSelectSleepMinutes: (Int) -> Unit,
    onToggleSubtitles: () -> Unit,
    onToggleAudioMode: () -> Unit,
    onCollapse: () -> Unit,
    onClose: () -> Unit
) {
    val task = state.currentTask
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val context = LocalContext.current
    val isArabicLocale = context.resources.configuration.locales[0]?.language == "ar"

    var showSpeedSheet by remember { mutableStateOf(false) }
    var showSleepSheet by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var showCastSheet by remember { mutableStateOf(false) }
    var gestureHudLabel by remember { mutableStateOf<String?>(null) }
    var hudSeq by remember { mutableStateOf(0) }

    LaunchedEffect(hudSeq) {
        if (gestureHudLabel != null) {
            delay(1100L)
            gestureHudLabel = null
        }
    }

    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    var brightnessFraction by remember {
        mutableFloatStateOf(
            context.findComponentActivity()?.window?.attributes?.screenBrightness
                ?.takeIf { it in 0.05f..1f } ?: 0.5f
        )
    }

    // Update PiP eligibility dynamically when video is expanded & active
    val canAutoPip = task != null && state.isExpanded && !state.audioOnlyPlayback && !task.isAudioOnly
    DisposableEffect(canAutoPip, exoPlayer) {
        val activity = context.findComponentActivity()
        if (activity != null && canAutoPip) {
            runCatching {
                activity.setPictureInPictureParams(buildSafePipParams(exoPlayer, autoEnter = true))
            }
        }
        onDispose {
            if (activity != null && !canAutoPip) {
                runCatching {
                    activity.setPictureInPictureParams(buildSafePipParams(exoPlayer, autoEnter = false))
                }
            }
        }
    }

    AnimatedVisibility(
        visible = task != null && state.isExpanded,
        enter = slideInVertically(VeloMotion.screenTween(reduceMotion)) { it / 3 } +
            fadeIn(VeloMotion.shortTween(reduceMotion)),
        exit = slideOutVertically(VeloMotion.shortTween(reduceMotion)) { it / 3 } +
            fadeOut(VeloMotion.shortTween(reduceMotion))
    ) {
        if (task != null) {
            // PiP mode renders full-bleed clean video with zero overlay chrome
            if (isInPipMode && !state.audioOnlyPlayback && !task.isAudioOnly) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = exoPlayer
                                useController = false
                            }
                        },
                        update = { view ->
                            if (view.player !== exoPlayer) view.player = exoPlayer
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                return@AnimatedVisibility
            }

            BackHandler(enabled = true) { onCollapse() }

            val ambientColor = (state.paletteBackdrop ?: state.paletteAccent ?: colors.accent)
                .copy(alpha = if (colors.isDark) 0.24f else 0.14f)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(ambientColor, Color.Transparent, colors.background)
                        )
                    )
                    .testTag("full_player_overlay")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .systemBarsPadding()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Top bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = onCollapse,
                            modifier = Modifier.testTag("full_player_collapse")
                        ) {
                            Icon(
                                imageVector = VeloIcons.ExpandMore,
                                contentDescription = str(R.string.player_collapse),
                                tint = colors.textPrimary
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = str(R.string.player_now_playing),
                                style = VeloDS.type.caption,
                                color = colors.textSecondary
                            )
                            if (state.audioOnlyPlayback && !task.isAudioOnly) {
                                Text(
                                    text = str(R.string.player_audio_mode),
                                    style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.accent
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!task.isAudioOnly && !state.audioOnlyPlayback) {
                                IconButton(
                                    onClick = {
                                        val act = context.findComponentActivity()
                                        if (act != null) {
                                            runCatching {
                                                act.enterPictureInPictureMode(
                                                    buildSafePipParams(exoPlayer, autoEnter = true)
                                                )
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("full_player_pip")
                                ) {
                                    Icon(
                                        imageVector = VeloIcons.PiP,
                                        contentDescription = str(R.string.player_pip),
                                        tint = colors.textPrimary
                                    )
                                }
                            }
                            IconButton(
                                onClick = onClose,
                                modifier = Modifier.testTag("full_player_close")
                            ) {
                                Icon(
                                    imageVector = VeloIcons.Close,
                                    contentDescription = str(R.string.player_close),
                                    tint = colors.textPrimary
                                )
                            }
                        }
                    }

                    // Center Media Viewport (Video with Gestures OR Audio Artwork)
                    if (!task.isAudioOnly && !state.audioOnlyPlayback) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(VeloRadii.lg))
                                .background(Color.Black)
                                .onGloballyPositioned {
                                    context.findComponentActivity()?.let { act ->
                                        runCatching {
                                            act.setPictureInPictureParams(
                                                buildSafePipParams(exoPlayer, autoEnter = true)
                                            )
                                        }
                                    }
                                }
                                .pointerInput(task.id) {
                                    detectTapGestures(
                                        onDoubleTap = { offset ->
                                            if (offset.x < size.width / 2f) {
                                                onSeekBy(-10_000L)
                                                gestureHudLabel = "-10s"
                                                hudSeq++
                                            } else {
                                                onSeekBy(10_000L)
                                                gestureHudLabel = "+10s"
                                                hudSeq++
                                            }
                                        },
                                        onTap = { onTogglePlay() }
                                    )
                                }
                                .pointerInput(task.id) {
                                    var totalDragY = 0f
                                    detectVerticalDragGestures(
                                        onDragStart = { totalDragY = 0f },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            totalDragY += dragAmount
                                            val delta = -dragAmount / (size.height.coerceAtLeast(200) * 0.9f)
                                            val isLeftSide = change.position.x < size.width / 2f
                                            if (isLeftSide) {
                                                brightnessFraction = (brightnessFraction + delta).coerceIn(0.05f, 1.0f)
                                                context.findComponentActivity()?.window?.let { win ->
                                                    val lp = win.attributes
                                                    lp.screenBrightness = brightnessFraction
                                                    win.attributes = lp
                                                }
                                                gestureHudLabel = context.getString(
                                                    R.string.player_brightness_hud,
                                                    (brightnessFraction * 100).roundToInt()
                                                )
                                                hudSeq++
                                            } else {
                                                val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                                val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                                val step = if (delta > 0.03f) 1 else if (delta < -0.03f) -1 else 0
                                                if (step != 0) {
                                                    val targetVol = (curVol + step).coerceIn(0, maxVol)
                                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                                    val pct = ((targetVol.toFloat() / maxVol) * 100f).roundToInt()
                                                    gestureHudLabel = context.getString(R.string.player_volume_hud, pct)
                                                    hudSeq++
                                                }
                                            }
                                        }
                                    )
                                }
                                .pointerInput(task.id) {
                                    var accumX = 0f
                                    detectHorizontalDragGestures(
                                        onDragStart = { accumX = 0f },
                                        onHorizontalDrag = { change, dragAmount ->
                                            change.consume()
                                            accumX += dragAmount
                                            val deltaSec = (accumX / 24f).roundToInt()
                                            if (deltaSec != 0) {
                                                gestureHudLabel = if (deltaSec > 0) "+${deltaSec}s" else "${deltaSec}s"
                                                hudSeq++
                                            }
                                        },
                                        onDragEnd = {
                                            val deltaMs = ((accumX / 24f).roundToInt()) * 1000L
                                            if (deltaMs != 0L) onSeekBy(deltaMs)
                                            accumX = 0f
                                        }
                                    )
                                }
                        ) {
                            AndroidView(
                                factory = { ctx ->
                                    PlayerView(ctx).apply {
                                        player = exoPlayer
                                        useController = false
                                    }
                                },
                                update = { view ->
                                    if (view.player !== exoPlayer) view.player = exoPlayer
                                },
                                modifier = Modifier.fillMaxSize()
                            )

                            if (gestureHudLabel != null) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .clip(RoundedCornerShape(VeloRadii.pill))
                                        .background(Color.Black.copy(alpha = 0.68f))
                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = gestureHudLabel!!,
                                        style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(VeloRadii.xl))
                                .background(colors.surfaceHigh)
                                .border(1.dp, (state.paletteAccent ?: colors.hairline).copy(alpha = 0.55f), RoundedCornerShape(VeloRadii.xl)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (task.thumbnailUrl.isNotBlank()) {
                                AsyncImage(
                                    model = task.thumbnailUrl,
                                    contentDescription = task.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                VeloLogo(size = 96.dp, isActiveDownloading = state.isPlaying)
                            }
                        }
                    }

                    // Bottom Control Deck
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = task.title,
                                style = VeloDS.type.headline,
                                color = colors.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subMeta = listOfNotNull(
                                task.channelName.takeIf { it.isNotBlank() },
                                task.platform.takeIf { it.isNotBlank() }
                            ).joinToString(" • ")
                            if (subMeta.isNotBlank()) {
                                Text(
                                    text = subMeta,
                                    style = VeloDS.type.body,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        val total = state.durationMs.coerceAtLeast(1L).toFloat()
                        VeloSlider(
                            value = state.positionMs.toFloat().coerceIn(0f, total),
                            onValueChange = { onSeek(it.toLong()) },
                            valueRange = 0f..total
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = formatTime((state.positionMs / 1000).toInt()),
                                style = VeloDS.type.monoTabular,
                                color = colors.textSecondary
                            )

                            if (state.loopPointAMs != null) {
                                val aText = formatTime((state.loopPointAMs / 1000).toInt())
                                val bText = state.loopPointBMs?.let { formatTime((it / 1000).toInt()) } ?: "?"
                                Text(
                                    text = "A $aText ↔ B $bText",
                                    style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.Bold),
                                    color = colors.accent
                                )
                            }

                            Text(
                                text = formatTime((state.durationMs / 1000).toInt()),
                                style = VeloDS.type.monoTabular,
                                color = colors.textSecondary
                            )
                        }

                        // Transport Buttons (-10s, Play/Pause, +10s)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { onSeekBy(-10_000L) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("full_player_replay_10")
                            ) {
                                Icon(
                                    imageVector = VeloIcons.Replay10,
                                    contentDescription = if (isArabicLocale) "رجوع 10 ثواني" else "Back 10 seconds",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(30.dp)
                                )
                            }

                            FilledIconButton(
                                onClick = onTogglePlay,
                                shape = CircleShape,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = colors.accent,
                                    contentColor = colors.onAccent
                                ),
                                modifier = Modifier
                                    .size(64.dp)
                                    .testTag("full_player_play_pause")
                            ) {
                                Icon(
                                    imageVector = if (state.isPlaying) VeloIcons.Pause else VeloIcons.Play,
                                    contentDescription = if (state.isPlaying) str(R.string.action_pause) else str(R.string.action_play),
                                    modifier = Modifier.size(34.dp)
                                )
                            }

                            IconButton(
                                onClick = { onSeekBy(10_000L) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("full_player_forward_10")
                            ) {
                                Icon(
                                    imageVector = VeloIcons.Forward10,
                                    contentDescription = if (isArabicLocale) "تقديم 10 ثواني" else "Forward 10 seconds",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }

                        // Quick Feature Strip (Speed, A-B Loop, Sleep Timer, Subtitles, Audio Mode)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            VeloChip(
                                label = "${state.playbackSpeed}x",
                                selected = state.playbackSpeed != 1.0f,
                                leadingIcon = VeloIcons.Speed,
                                numeric = true,
                                onClick = { showSpeedSheet = true },
                                modifier = Modifier.testTag("player_chip_speed")
                            )

                            VeloChip(
                                label = when {
                                    state.loopPointAMs == null -> str(R.string.player_ab_loop)
                                    state.loopPointBMs == null -> str(R.string.player_ab_set_b)
                                    else -> str(R.string.player_ab_clear)
                                },
                                selected = state.loopPointAMs != null,
                                leadingIcon = VeloIcons.RepeatLoop,
                                onClick = onCycleABLoop,
                                modifier = Modifier.testTag("player_chip_ab")
                            )

                            val sleepLabel = state.sleepRemainingMs?.let { rem ->
                                val mins = ((rem / 1000L) / 60L).toInt() + 1
                                "${mins}m"
                            } ?: str(R.string.player_sleep_title)
                            VeloChip(
                                label = sleepLabel,
                                selected = state.sleepRemainingMs != null,
                                leadingIcon = VeloIcons.SleepTimer,
                                onClick = { showSleepSheet = true },
                                modifier = Modifier.testTag("player_chip_sleep")
                            )

                            if (!task.isAudioOnly) {
                                VeloChip(
                                    label = str(R.string.player_audio_mode),
                                    selected = state.audioOnlyPlayback,
                                    leadingIcon = VeloIcons.Headphones,
                                    onClick = onToggleAudioMode,
                                    modifier = Modifier.testTag("player_chip_audio_mode")
                                )

                                if (state.hasTextTracks || !state.audioOnlyPlayback) {
                                    VeloChip(
                                        label = str(R.string.subtitles_title),
                                        selected = state.subtitlesEnabled && state.hasTextTracks,
                                        leadingIcon = VeloIcons.Subtitles,
                                        onClick = onToggleSubtitles,
                                        modifier = Modifier.testTag("player_chip_subtitles")
                                    )
                                }
                            }

                            VeloChip(
                                label = if (isArabicLocale) "الصوت" else "EQ",
                                selected = showEqualizerSheet,
                                leadingIcon = VeloIcons.Tune,
                                onClick = { showEqualizerSheet = true },
                                modifier = Modifier.testTag("player_chip_eq")
                            )

                            if (!task.outputUri.isNullOrBlank()) {
                                VeloChip(
                                    label = if (isArabicLocale) "عرض على التلفزيون" else "Cast TV",
                                    selected = showCastSheet,
                                    leadingIcon = VeloIcons.Public,
                                    onClick = { showCastSheet = true },
                                    modifier = Modifier.testTag("player_chip_cast")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }

                PlaybackSpeedSheet(
                    visible = showSpeedSheet,
                    currentSpeed = state.playbackSpeed,
                    onSelectSpeed = onSelectSpeed,
                    onDismiss = { showSpeedSheet = false }
                )

                SleepTimerSheet(
                    visible = showSleepSheet,
                    activeRemainingMs = state.sleepRemainingMs,
                    onSelectMinutes = onSelectSleepMinutes,
                    onDismiss = { showSleepSheet = false }
                )

                EqualizerSheet(
                    visible = showEqualizerSheet,
                    exoPlayer = exoPlayer,
                    onDismiss = { showEqualizerSheet = false }
                )

                CastDevicesSheet(
                    visible = showCastSheet,
                    mediaTitle = task.title,
                    mediaUrl = task.outputUri.orEmpty(),
                    onStatusMessage = { msg ->
                        gestureHudLabel = msg
                        hudSeq++
                    },
                    onDismiss = { showCastSheet = false }
                )
            }
        }
    }
}
