package com.mediaarchiver.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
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
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloSlider
import kotlinx.coroutines.delay
import java.util.Locale

internal data class RangeChoice(val start: Float, val end: Float, val fps: Int, val width: Int, val colors: Int)

private fun clock(sec: Float): String {
    val tenths = (sec * 10).toInt().coerceAtLeast(0)
    return String.format(Locale.US, "%d:%02d.%d", tenths / 600, tenths / 10 % 60, tenths % 10)
}

@Composable
internal fun RangeSummary(
    ar: Boolean,
    start: Float,
    end: Float,
    enabled: Boolean,
    accentColor: Color = Color(0xFFF97316),
    onEdit: () -> Unit
) {
    val colors = VeloDS.colors
    val length = (end - start).coerceAtLeast(0f)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (enabled) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(accentColor.copy(alpha = 0.10f))
                    .border(1.dp, accentColor.copy(alpha = 0.38f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StudioIconBadge(
                    icon = if (accentColor == Color(0xFF58CC02)) VeloIcons.Gif else VeloIcons.Clip,
                    color = accentColor,
                    size = 34.dp,
                    iconSize = 18.dp,
                    cornerRadius = 10.dp,
                    idlePhaseSeed = "range_summary"
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "${clock(start)}  →  ${clock(end)}",
                        style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold, lineHeight = 1.4.em),
                        color = colors.textPrimary
                    )
                    Text(
                        text = (if (ar) "المدة: " else "Length: ") + clock(length),
                        style = VeloDS.type.caption.copy(lineHeight = 1.35.em),
                        color = colors.textSecondary
                    )
                }
            }
        }
        VeloButton(
            text = if (ar) "تحديد المقطع ومعاينته" else "Choose and preview",
            leadingIcon = VeloIcons.Play,
            variant = VeloButtonVariant.Secondary,
            accentColor = accentColor,
            fillWidth = true,
            enabled = enabled,
            onClick = onEdit,
            modifier = Modifier.testTag("studio_open_range_editor_button")
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
    val accent = if (isGif) Color(0xFF58CC02) else Color(0xFFF97316)
    val total = durationSec.coerceAtLeast(1f)
    val longest = if (isGif) MediaConversionStudio.GIF_MAX_MS / 1000f else total
    val gap = 0.5f
    var choice by remember {
        val start = initial.start.coerceIn(0f, (total - gap).coerceAtLeast(0f))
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
        BackHandler { onClose() }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(VeloDS.colors.background)
                .safeDrawingPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StudioIconBadge(
                    icon = if (isGif) VeloIcons.Gif else VeloIcons.Clip,
                    color = accent,
                    size = 36.dp,
                    iconSize = 19.dp,
                    cornerRadius = 11.dp,
                    idlePhaseSeed = "range_hdr"
                )
                Text(
                    text = if (isGif) {
                        if (isArabic) "صورة متحركة GIF" else "Make a GIF"
                    } else {
                        if (isArabic) "قص الفيديو" else "Trim video"
                    },
                    style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold, lineHeight = 1.5.em),
                    color = primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                StudioIconButton(
                    icon = VeloIcons.Close,
                    contentDescription = if (isArabic) "إغلاق" else "Close",
                    accentColor = VeloDS.colors.danger,
                    onClick = onClose,
                    modifier = Modifier.testTag("range_editor_close_button")
                )
            }

            AndroidView(
                factory = { PlayerView(it).apply { useController = false; this.player = player } },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
            )

            Text(
                text = (if (isArabic) "البداية " else "Start ") + clock(choice.start),
                style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold, lineHeight = 1.4.em),
                color = primary
            )
            VeloSlider(
                value = choice.start,
                valueRange = 0f..(total - gap).coerceAtLeast(0.1f),
                onValueChange = {
                    val end = choice.end.coerceIn(it + gap, minOf(total, it + longest))
                    choice = choice.copy(start = it, end = end)
                    preview(it)
                }
            )
            Text(
                text = (if (isArabic) "النهاية " else "End ") + clock(choice.end),
                style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold, lineHeight = 1.4.em),
                color = primary
            )
            VeloSlider(
                value = choice.end,
                valueRange = gap..total.coerceAtLeast(gap + 0.1f),
                onValueChange = {
                    val end = it.coerceAtLeast(gap)
                    val start = choice.start.coerceIn((end - longest).coerceAtLeast(0f), end - gap)
                    choice = choice.copy(start = start, end = end)
                    preview(end)
                }
            )
            if (isGif) {
                val length = (choice.end - choice.start).coerceAtLeast(0.5f)
                val fps = minOf(choice.fps, (MediaConversionStudio.GIF_MAX_FRAMES / length).toInt()).coerceAtLeast(1)
                Text(
                    text = (if (isArabic) "الحركة: ${choice.fps} إطار/ث" else "Smoothness: ${choice.fps} fps") +
                        if (fps < choice.fps) (if (isArabic) " (سيُستخدم $fps)" else " ($fps will be used)") else "",
                    style = VeloDS.type.caption.copy(lineHeight = 1.4.em),
                    color = primary
                )
                VeloSlider(
                    value = choice.fps.toFloat(),
                    valueRange = 1f..30f,
                    onValueChange = { choice = choice.copy(fps = it.toInt()) }
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(240, 360, 480, 720).forEach { w ->
                        VeloChip(
                            label = "${w}px",
                            selected = choice.width == w,
                            numeric = true,
                            accentColor = accent,
                            onClick = { choice = choice.copy(width = w) }
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        64 to if (isArabic) "أصغر حجم" else "Smallest",
                        128 to if (isArabic) "متوازن" else "Balanced",
                        256 to if (isArabic) "أفضل جودة" else "Best"
                    ).forEach { (n, label) ->
                        VeloChip(
                            label = label,
                            selected = choice.colors == n,
                            accentColor = accent,
                            onClick = { choice = choice.copy(colors = n) }
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VeloButton(
                    text = if (playing) {
                        if (isArabic) "إيقاف" else "Stop"
                    } else {
                        if (isArabic) "معاينة" else "Preview"
                    },
                    leadingIcon = if (playing) VeloIcons.Pause else VeloIcons.Play,
                    variant = VeloButtonVariant.Secondary,
                    accentColor = accent,
                    onClick = { playing = !playing },
                    modifier = Modifier.weight(1f)
                )
                VeloButton(
                    text = if (isArabic) "تم" else "Done",
                    leadingIcon = VeloIcons.Check,
                    accentColor = accent,
                    onClick = { onDone(choice) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
