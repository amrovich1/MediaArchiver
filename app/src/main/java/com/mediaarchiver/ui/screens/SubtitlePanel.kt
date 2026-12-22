package com.mediaarchiver.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.mediaarchiver.studio.Parsed
import com.mediaarchiver.studio.SoftSubtitles
import com.mediaarchiver.studio.StudioExtras
import com.mediaarchiver.studio.SubtitleKit
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloSlider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
internal fun SubtitlePanel(uri: Uri?, ar: Boolean, gate: (() -> Unit) -> Unit, onMessage: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(0) }
    var subs by remember { mutableStateOf<Parsed?>(null) }
    var subsName by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember(uri, mode) { mutableStateOf("") }

    val mime = uri?.let { context.contentResolver.getType(it) }.orEmpty()
    val isVideo = mime.startsWith("video/")
    val base = uri?.let { StudioExtras.displayName(context, it).substringBeforeLast('.') } ?: "media"
    val fail = if (ar) "تعذّرت العملية على هذا الملف" else "Couldn’t process this file"

    fun run(block: suspend () -> String) = gate {
        if (!busy) {
            busy = true
            result = ""
            scope.launch {
                runCatching { block() }.onSuccess { result = it }.onFailure { onMessage(fail) }
                busy = false
            }
        }
    }

    fun saved(name: String) = (if (ar) "تم الحفظ: " else "Saved: ") + "Download/Velo/Subtitles/$name"

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked: Uri? ->
        if (picked != null) scope.launch {
            val parsed = runCatching { withContext(Dispatchers.IO) { SubtitleKit.read(context, picked) } }.getOrNull()
            if (parsed == null || parsed.cues.isEmpty()) {
                onMessage(if (ar) "ليس ملف ترجمة نصياً مدعوماً" else "Not a supported text subtitle file")
            } else {
                subs = parsed
                subsName = StudioExtras.displayName(context, picked).substringBeforeLast('.')
            }
        }
    }

    val secondary = VeloDS.colors.textSecondary

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            listOf(0 to if (ar) "أضف لفيديو" else "Add to video", 1 to if (ar) "استخرج" else "Extract"),
            listOf(2 to if (ar) "حوّل الملف" else "Convert file", 3 to if (ar) "مع صوت" else "With audio")
        ).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { (value, label) -> VeloChip(label, mode == value, { mode = value }, Modifier.weight(1f)) }
            }
        }
        if (mode != 1) {
            VeloButton(
                text = if (ar) "اختر ملف الترجمة" else "Choose subtitle file",
                variant = VeloButtonVariant.Secondary,
                enabled = !busy,
                onClick = { picker.launch(arrayOf("*/*")) }
            )
            subs?.let {
                Text(
                    (if (ar) "$subsName · ${it.cues.size} سطر" else "$subsName · ${it.cues.size} lines") +
                        if (it.dropped > 0) (if (ar) " · سيُحذف ${it.dropped} تنسيق" else " · ${it.dropped} style tags removed") else "",
                    color = secondary,
                    style = VeloDS.type.caption
                )
            }
        }
        val current = subs
        when (mode) {
            0 -> {
                Text(
                    if (ar) "«داخل الصورة» تظهر دائماً وتعيد ضغط الفيديو." else "“Into the picture” is always visible and re-encodes the video.",
                    color = secondary,
                    style = VeloDS.type.caption
                )
                VeloButton(
                    text = if (ar) "اطبعها داخل الصورة" else "Into the picture",
                    enabled = isVideo && current != null && !busy,
                    onClick = { run { saved(SubtitleKit.burnIn(context, uri!!, current!!.cues, base)) } }
                )
                if (SoftSubtitles.AVAILABLE) {
                    VeloButton(
                        text = if (ar) "ترجمة يمكن إخفاؤها" else "Can be turned off",
                        variant = VeloButtonVariant.Secondary,
                        enabled = isVideo && current != null && !busy,
                        onClick = { run { saved(SoftSubtitles.mux(context, uri!!, current!!.cues, base)) } }
                    )
                }
            }
            1 -> VeloButton(
                text = if (ar) "استخرج الترجمة من الفيديو" else "Get subtitles from video",
                enabled = isVideo && !busy,
                onClick = {
                    run {
                        val names = SubtitleKit.extract(context, uri!!, base)
                        if (names.isEmpty()) {
                            if (ar) "لا توجد ترجمة نصية يمكن لهذا الجهاز قراءتها" else "No text subtitles this device can read"
                        } else {
                            saved(names.joinToString())
                        }
                    }
                }
            )
            2 -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("srt", "vtt", "ass").forEach { format ->
                    VeloButton(
                        text = format.uppercase(),
                        enabled = current != null && !busy,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            run { withContext(Dispatchers.IO) { saved(SubtitleKit.save(context, current!!.cues, subsName, format)) } }
                        }
                    )
                }
            }
            else -> if (uri != null && mime.startsWith("audio/") && current != null) {
                AudioSync(uri, current, ar) { offset ->
                    run {
                        withContext(Dispatchers.IO) {
                            saved(SubtitleKit.save(context, SubtitleKit.shift(current.cues, offset), base, "srt"))
                        }
                    }
                }
            } else {
                Text(if (ar) "اختر ملفاً صوتياً وملف ترجمة" else "Pick an audio file and a subtitle file", color = secondary)
            }
        }
        if (busy) Text(if (ar) "جارٍ العمل… لا تغادر الصفحة" else "Working… stay on this page", color = secondary)
        if (result.isNotBlank()) Text(result, color = VeloDS.states.success)
    }
}

@Composable
private fun AudioSync(uri: Uri, subs: Parsed, ar: Boolean, onSave: (Long) -> Unit) {
    val context = LocalContext.current
    val player = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            prepare()
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    var offset by remember { mutableStateOf(0f) }
    var position by remember { mutableStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition
            playing = player.isPlaying
            delay(80)
        }
    }

    val shift = (offset * 1000).toLong()
    val at = position - shift
    val cue = subs.cues.lastOrNull { at >= it.start && at < it.end }
    val waiting = VeloDS.colors.textSecondary
    val line = buildAnnotatedString {
        if (cue == null) {
            append("…")
        } else if (cue.words.isEmpty()) {
            append(cue.text)
        } else {
            cue.words.forEach { (start, word) ->
                withStyle(SpanStyle(color = if (at >= start) Color(0xFF58A700) else waiting)) { append(word) }
            }
        }
    }
    Text(line, style = VeloDS.type.title, color = VeloDS.colors.textPrimary, textAlign = TextAlign.Center, maxLines = 3, modifier = Modifier.fillMaxWidth())
    val tenths = (offset * 10).roundToInt() / 10f
    Text((if (ar) "تأخير الترجمة (ثانية): " else "Subtitle delay (seconds): ") + tenths, color = VeloDS.colors.textSecondary)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        VeloSlider(value = offset, valueRange = -10f..10f, onValueChange = { offset = it })
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VeloButton(
            text = if (playing) (if (ar) "إيقاف" else "Pause") else (if (ar) "تشغيل" else "Play"),
            variant = VeloButtonVariant.Secondary,
            modifier = Modifier.weight(1f),
            onClick = {
                if (playing) {
                    player.pause()
                } else {
                    if (player.playbackState == ExoPlayer.STATE_ENDED) player.seekTo(0)
                    player.play()
                }
            }
        )
        VeloButton(text = if (ar) "حفظ الترجمة" else "Save subtitles", modifier = Modifier.weight(1f), onClick = { onSave(shift) })
    }
}
