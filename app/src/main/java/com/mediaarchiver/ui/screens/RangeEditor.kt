package com.mediaarchiver.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.mediaarchiver.studio.MediaConversionStudio
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloSlider
import kotlinx.coroutines.delay
import java.util.Locale

internal data class RangeChoice(val start: Float, val end: Float, val fps: Int, val width: Int, val colors: Int)

private fun clock(sec: Float): String {
    val tenths = (sec * 10).toInt()
    return String.format(Locale.US, "%d:%02d.%d", tenths / 600, tenths / 10 % 60, tenths % 10)
}

@Composable
internal fun RangeSummary(ar: Boolean, start: Float, end: Float, enabled: Boolean, onEdit: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (enabled) {
            Text(
                "${clock(start)}  →  ${clock(end)}",
                style = VeloDS.type.title,
                color = VeloDS.colors.textPrimary
            )
        }
        VeloButton(
            text = if (ar) "تحديد المقطع ومعاينته" else "Choose and preview",
            variant = VeloButtonVariant.Secondary,
            enabled = enabled,
            onClick = onEdit
        )
    }
}

@Composable
internal fun RangeEditorDialog(
    uri: Uri,
    durationSec: Float,
    isGif: Boolean,
    initial: RangeChoice,
    isArabic: Boolean,
    onClose: () -> Unit,
    onDone: (RangeChoice) -> Unit
) {
    val context = LocalContext.current
    val total = durationSec.coerceAtLeast(1f)
    val longest = if (isGif) MediaConversionStudio.GIF_MAX_MS / 1000f else total
    val gap = 0.5f
    var choice by remember {
        val start = initial.start.coerceIn(0f, total - gap)
        mutableStateOf(initial.copy(start = start, end = initial.end.coerceIn(start + gap, minOf(total, start + longest))))
    }
    var playing by remember { mutableStateOf(false) }
    val player = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            prepare()
            seekTo((choice.start * 1000).toLong())
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    LaunchedEffect(playing) {
        if (!playing) {
            player.pause()
            return@LaunchedEffect
        }
        player.seekTo((choice.start * 1000).toLong())
        player.play()
        do delay(50) while (player.currentPosition < choice.end * 1000 && player.playbackState != ExoPlayer.STATE_ENDED)
        playing = false
    }

    fun preview(sec: Float) {
        playing = false
        player.seekTo((sec * 1000).toLong())
    }

    val primary = VeloDS.colors.textPrimary

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().background(VeloDS.colors.background).safeDrawingPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                if (isGif) {
                    if (isArabic) "صورة متحركة GIF" else "Make a GIF"
                } else {
                    if (isArabic) "قص الفيديو" else "Trim video"
                },
                style = VeloDS.type.title,
                color = primary,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                textAlign = TextAlign.Center
            )
            AndroidView(
                factory = { PlayerView(it).apply { useController = false; this.player = player } },
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
            Text((if (isArabic) "البداية " else "Start ") + clock(choice.start), color = primary)
            VeloSlider(
                value = choice.start,
                valueRange = 0f..(total - gap),
                onValueChange = {
                    val end = choice.end.coerceIn(it + gap, minOf(total, it + longest))
                    choice = choice.copy(start = it, end = end)
                    preview(it)
                }
            )
            Text((if (isArabic) "النهاية " else "End ") + clock(choice.end), color = primary)
            VeloSlider(
                value = choice.end,
                valueRange = gap..total,
                onValueChange = {
                    val end = it.coerceAtLeast(gap)
                    val start = choice.start.coerceIn((end - longest).coerceAtLeast(0f), end - gap)
                    choice = choice.copy(start = start, end = end)
                    preview(end)
                }
            )
            if (isGif) {
                val length = choice.end - choice.start
                val fps = minOf(choice.fps, (MediaConversionStudio.GIF_MAX_FRAMES / length).toInt()).coerceAtLeast(1)
                Text(
                    (if (isArabic) "الحركة: ${choice.fps} إطار/ث" else "Smoothness: ${choice.fps} fps") +
                        if (fps < choice.fps) (if (isArabic) " (سيُستخدم $fps)" else " ($fps will be used)") else "",
                    color = primary
                )
                VeloSlider(
                    value = choice.fps.toFloat(),
                    valueRange = 1f..30f,
                    onValueChange = { choice = choice.copy(fps = it.toInt()) }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(240, 360, 480, 720).forEach { w ->
                        VeloChip("${w}px", choice.width == w, { choice = choice.copy(width = w) }, Modifier.weight(1f))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        64 to if (isArabic) "أصغر حجم" else "Smallest",
                        128 to if (isArabic) "متوازن" else "Balanced",
                        256 to if (isArabic) "أفضل جودة" else "Best"
                    ).forEach { (n, label) ->
                        VeloChip(label, choice.colors == n, { choice = choice.copy(colors = n) }, Modifier.weight(1f))
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VeloButton(
                    text = if (playing) {
                        if (isArabic) "إيقاف" else "Stop"
                    } else {
                        if (isArabic) "معاينة" else "Preview"
                    },
                    variant = VeloButtonVariant.Secondary,
                    onClick = { playing = !playing },
                    modifier = Modifier.weight(1f)
                )
                VeloButton(
                    text = if (isArabic) "تم" else "Done",
                    onClick = { onDone(choice) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
