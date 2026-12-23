package com.mediaarchiver.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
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
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSlider
import com.mediaarchiver.ui.designsystem.rememberVeloHaptics
import com.mediaarchiver.ui.designsystem.veloLipColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
internal fun SubtitlePanel(
    file: StudioPickedFile?,
    ar: Boolean,
    gate: (() -> Unit) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = VeloDS.colors
    val haptics = rememberVeloHaptics()
    val subAccent = Color(0xFF06B6D4)
    val greenAccent = Color(0xFF58CC02)

    var mode by remember { mutableIntStateOf(0) }
    var subs by remember { mutableStateOf<Parsed?>(null) }
    var subsName by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember(file?.uri, mode) { mutableStateOf("") }

    val uri = file?.uri
    val isVideo = file != null && StudioExtras.isVideoFile(file.name, file.mime)
    val isAudio = file != null && StudioExtras.isAudioFile(file.name, file.mime)
    val base = file?.name?.substringBeforeLast('.')?.ifBlank { "media" } ?: "media"
    val fail = if (ar) "تعذّرت العملية على هذا الملف" else "Couldn't process this file"

    fun run(block: suspend () -> String) = gate {
        if (!busy) {
            busy = true
            result = ""
            scope.launch {
                runCatching { block() }
                    .onSuccess {
                        haptics.success()
                        result = it
                    }
                    .onFailure {
                        haptics.warning()
                        onMessage(fail)
                    }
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
                result = ""
            }
        }
    }

    val secondary = colors.textSecondary

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Non-scrolling 2x2 mode grid in unified cyan 3D identity
        listOf(
            listOf(
                Triple(0, if (ar) "أضف لفيديو" else "Add to video", VeloIcons.Video),
                Triple(1, if (ar) "استخرج" else "Extract", VeloIcons.BackupImport)
            ),
            listOf(
                Triple(2, if (ar) "حوّل الملف" else "Convert file", VeloIcons.Convert),
                Triple(3, if (ar) "مع صوت" else "With audio", VeloIcons.Music)
            )
        ).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                row.forEach { (value, label, icon) ->
                    VeloChip(
                        label = label,
                        selected = mode == value,
                        leadingIcon = icon,
                        accentColor = subAccent,
                        onClick = { mode = value },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (mode != 1) {
            VeloButton(
                text = if (subs == null) {
                    if (ar) "اختر ملف الترجمة (SRT/VTT/ASS)" else "Choose subtitle file (SRT/VTT/ASS)"
                } else {
                    if (ar) "تغيير ملف الترجمة" else "Change subtitle file"
                },
                leadingIcon = VeloIcons.Subtitles,
                variant = VeloButtonVariant.Secondary,
                accentColor = subAccent,
                fillWidth = true,
                enabled = !busy,
                onClick = { picker.launch(arrayOf("*/*")) },
                modifier = Modifier.testTag("studio_pick_subtitle_button")
            )
            subs?.let { parsed ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(VeloRadii.md))
                        .background(veloLipColor(subAccent, colors.isDark).copy(alpha = 0.65f))
                        .padding(bottom = 2.5.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(VeloRadii.md))
                            .background(subAccent.copy(alpha = 0.14f))
                            .border(1.5.dp, subAccent.copy(alpha = 0.45f), RoundedCornerShape(VeloRadii.md))
                            .padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StudioIconBadge(
                            icon = VeloIcons.Subtitles,
                            color = subAccent,
                            size = 32.dp,
                            iconSize = 17.dp,
                            cornerRadius = 9.dp,
                            idlePhaseSeed = subsName
                        )
                        Text(
                            text = (if (ar) "$subsName · ${parsed.cues.size} سطر" else "$subsName · ${parsed.cues.size} lines") +
                                if (parsed.dropped > 0) (if (ar) " · حُذف ${parsed.dropped} تنسيق" else " · ${parsed.dropped} style tags removed") else "",
                            color = colors.textPrimary,
                            style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold, lineHeight = 1.45.em),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        StudioIconButton(
                            icon = VeloIcons.Close,
                            contentDescription = if (ar) "إزالة ملف الترجمة" else "Clear subtitle file",
                            enabled = !busy,
                            accentColor = colors.danger,
                            visualSize = 32.dp,
                            iconSize = 17.dp,
                            onClick = {
                                haptics.destructive()
                                subs = null
                                subsName = ""
                                result = ""
                            },
                            modifier = Modifier.testTag("studio_clear_subtitle_button")
                        )
                    }
                }
            }
        }

        val current = subs
        when (mode) {
            0 -> {
                Text(
                    text = if (ar) "«داخل الصورة» تظهر دائماً وتعيد ضغط الفيديو." else "“Into the picture” is always visible and re-encodes the video.",
                    color = secondary,
                    style = VeloDS.type.caption.copy(lineHeight = 1.45.em)
                )
                VeloButton(
                    text = if (ar) "اطبعها داخل الصورة" else "Into the picture",
                    leadingIcon = VeloIcons.Subtitles,
                    accentColor = subAccent,
                    fillWidth = true,
                    enabled = isVideo && current != null && !busy,
                    onClick = { run { saved(SubtitleKit.burnIn(context, uri!!, current!!.cues, base)) } },
                    modifier = Modifier.testTag("studio_subtitle_burn_button")
                )
                if (SoftSubtitles.AVAILABLE) {
                    VeloButton(
                        text = if (ar) "ترجمة يمكن إخفاؤها" else "Can be turned off",
                        leadingIcon = VeloIcons.Check,
                        variant = VeloButtonVariant.Secondary,
                        accentColor = subAccent,
                        fillWidth = true,
                        enabled = isVideo && current != null && !busy,
                        onClick = { run { saved(SoftSubtitles.mux(context, uri!!, current!!.cues, base)) } },
                        modifier = Modifier.testTag("studio_subtitle_soft_button")
                    )
                }
            }
            1 -> VeloButton(
                text = if (ar) "استخرج الترجمة من الفيديو" else "Get subtitles from video",
                leadingIcon = VeloIcons.BackupImport,
                accentColor = subAccent,
                fillWidth = true,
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
                },
                modifier = Modifier.testTag("studio_subtitle_extract_button")
            )
            2 -> Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("srt", "vtt", "ass").forEach { format ->
                    VeloButton(
                        text = format.uppercase(),
                        accentColor = subAccent,
                        enabled = current != null && !busy,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            run { withContext(Dispatchers.IO) { saved(SubtitleKit.save(context, current!!.cues, subsName, format)) } }
                        }
                    )
                }
            }
            else -> if (uri != null && isAudio && current != null) {
                AudioSync(
                    uri = uri,
                    subs = current,
                    ar = ar,
                    accentColor = subAccent,
                    saveAccent = greenAccent
                ) { offset ->
                    run {
                        withContext(Dispatchers.IO) {
                            saved(SubtitleKit.save(context, SubtitleKit.shift(current.cues, offset), base, "srt"))
                        }
                    }
                }
            } else {
                Text(
                    text = if (ar) "اختر ملفاً صوتياً (بالأعلى) وملف ترجمة" else "Pick an audio file (above) and a subtitle file",
                    style = VeloDS.type.caption.copy(lineHeight = 1.45.em),
                    color = secondary
                )
            }
        }

        if (busy) {
            Text(
                text = if (ar) "جارٍ العمل… لا تغادر الصفحة" else "Working… stay on this page",
                style = VeloDS.type.caption.copy(lineHeight = 1.45.em),
                color = secondary
            )
        }
        if (result.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(veloLipColor(VeloDS.states.success, colors.isDark).copy(alpha = 0.65f))
                    .padding(bottom = 2.5.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(VeloDS.states.success.copy(alpha = 0.14f))
                        .border(1.5.dp, VeloDS.states.success.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StudioIconBadge(
                        icon = VeloIcons.Check,
                        color = VeloDS.states.success,
                        size = 30.dp,
                        iconSize = 16.dp,
                        cornerRadius = 9.dp,
                        idlePhaseSeed = "sub_ok"
                    )
                    Text(
                        text = result,
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold, lineHeight = 1.45.em),
                        color = VeloDS.states.success,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioSync(
    uri: Uri,
    subs: Parsed,
    ar: Boolean,
    accentColor: Color,
    saveAccent: Color,
    onSave: (Long) -> Unit
) {
    val context = LocalContext.current
    val player = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            prepare()
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    var offset by remember { mutableFloatStateOf(0f) }
    var position by remember { mutableLongStateOf(0L) }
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
                withStyle(SpanStyle(color = if (at >= start) saveAccent else waiting)) { append(word) }
            }
        }
    }
    Text(
        text = line,
        style = VeloDS.type.title.copy(lineHeight = 1.5.em),
        color = VeloDS.colors.textPrimary,
        textAlign = TextAlign.Center,
        maxLines = 3,
        modifier = Modifier.fillMaxWidth()
    )
    val tenths = (offset * 10).roundToInt() / 10f
    Text(
        text = (if (ar) "تأخير الترجمة (ثانية): " else "Subtitle delay (seconds): ") + tenths,
        style = VeloDS.type.caption.copy(lineHeight = 1.45.em),
        color = VeloDS.colors.textSecondary
    )
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        VeloSlider(value = offset, valueRange = -10f..10f, onValueChange = { offset = it })
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VeloButton(
            text = if (playing) (if (ar) "إيقاف" else "Pause") else (if (ar) "تشغيل" else "Play"),
            leadingIcon = if (playing) VeloIcons.Pause else VeloIcons.Play,
            variant = VeloButtonVariant.Secondary,
            accentColor = accentColor,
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
        VeloButton(
            text = if (ar) "حفظ الترجمة" else "Save subtitles",
            leadingIcon = VeloIcons.Check,
            accentColor = saveAccent,
            modifier = Modifier.weight(1f),
            onClick = { onSave(shift) }
        )
    }
}
