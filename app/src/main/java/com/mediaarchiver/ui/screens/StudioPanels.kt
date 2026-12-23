package com.mediaarchiver.ui.screens

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.mediaarchiver.studio.MediaConversionStudio
import com.mediaarchiver.studio.StudioConversionPreset
import com.mediaarchiver.studio.StudioExtras
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloLinearProgress
import com.mediaarchiver.ui.designsystem.rememberVeloHaptics
import com.mediaarchiver.ui.designsystem.veloLipColor
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudioPanel(
    audio: Boolean,
    files: List<StudioPickedFile>,
    ar: Boolean,
    gate: (() -> Unit) -> Unit,
    onMessage: (String) -> Unit,
    compressFocus: StudioCompressFocus = StudioCompressFocus.FILES
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = VeloDS.colors
    val haptics = rememberVeloHaptics()
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var progress by remember { mutableStateOf(0f) }
    var result by remember(files, audio, compressFocus) { mutableStateOf("") }
    var kbps by remember { mutableIntStateOf(192) }
    var imageQuality by remember { mutableIntStateOf(70) }

    val audioAccent = Color(0xFFA560E8)
    val imageAccent = Color(0xFF58CC02)
    val videoAccent = Color(0xFF1CB0F6)
    val fileAccent = Color(0xFFE08600)
    val pdfAccent = Color(0xFFE5484D)

    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)

    fun run(block: suspend () -> String) = gate {
        if (!busy) {
            busy = true
            status = ""
            progress = 0f
            result = ""
            scope.launch {
                runCatching { block() }
                    .onSuccess {
                        haptics.success()
                        result = it
                        progress = 1f
                    }
                    .onFailure { err ->
                        haptics.warning()
                        onMessage(
                            if (ar) "تعذّرت العملية: ${err.localizedMessage ?: "صيغة غير مدعومة"}"
                            else "Couldn't process: ${err.localizedMessage ?: "Unsupported file"}"
                        )
                    }
                busy = false
                status = ""
            }
        }
    }

    fun formatBatchSummary(
        okCount: Int,
        failCount: Int,
        beforeTotal: Long,
        afterTotal: Long,
        folder: String,
        singleName: String = ""
    ): String {
        val line1 = if (okCount == 1 && singleName.isNotBlank()) singleName
        else if (ar) "تمت معالجة $okCount ملف" + (if (failCount > 0) " (فشل $failCount)" else "")
        else "Processed $okCount file(s)" + (if (failCount > 0) " ($failCount failed)" else "")
        val change = if (beforeTotal > 0L && afterTotal > 0L) {
            "${size(beforeTotal)} → ${size(afterTotal)}"
        } else if (afterTotal > 0L) {
            size(afterTotal)
        } else ""
        return listOf(line1, change, "Download/Velo/$folder").filter { it.isNotBlank() }.joinToString("\n")
    }

    val manyZipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            run {
                status = if (ar) "جارٍ ضغط ${uris.size} ملف..." else "Zipping ${uris.size} file(s)..."
                val before = uris.sumOf { StudioExtras.fileSize(context, it) }
                val done = StudioExtras.zip(context, uris)
                formatBatchSummary(1, 0, before, done.bytes, "Compressed", done.name)
            }
        }
    }

    val videos = remember(files) { files.filter { StudioExtras.isVideoFile(it.name, it.mime) } }
    val audios = remember(files) { files.filter { StudioExtras.isAudioFile(it.name, it.mime) } }
    val images = remember(files) { files.filter { StudioExtras.isImageFile(it.name, it.mime) } }
    val pdfs = remember(files) { files.filter { StudioExtras.isPdfFile(it.name, it.mime) } }
    val archives = remember(files) { files.filter { StudioExtras.isArchiveFile(it.name, it.mime) } }
    val audioSources = remember(videos, audios) { videos + audios }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (audio) {
            Text(
                text = if (ar) "جودة الصوت الناتج" else "Output audio quality",
                style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold, lineHeight = 1.45.em),
                color = colors.textPrimary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(64, 128, 192, 320, 0).forEach { value ->
                    VeloChip(
                        label = if (value == 0) "WAV" else "$value",
                        selected = kbps == value,
                        numeric = value != 0,
                        accentColor = audioAccent,
                        onClick = { kbps = value }
                    )
                }
            }
            Text(
                text = if (kbps == 0) {
                    if (ar) "WAV بدون فقد وحجمه كبير. لا يضيف جودة غير موجودة أصلاً."
                    else "WAV is lossless and large. It can't add quality that isn't there."
                } else {
                    if (ar) "M4A بمعدل $kbps كيلوبت. الرقم الأقل أصغر حجماً."
                    else "M4A at $kbps kbps. Lower is smaller; higher can't improve the original."
                },
                style = VeloDS.type.caption.copy(lineHeight = 1.45.em),
                color = colors.textSecondary
            )
            if (files.isNotEmpty() && audioSources.isEmpty()) {
                Text(
                    text = if (ar) "اختر ملف صوت أو فيديو لاستخراجه أو تحويله" else "Select an audio or video file to extract or convert",
                    style = VeloDS.type.caption.copy(lineHeight = 1.45.em),
                    color = colors.danger
                )
            }
            VeloButton(
                text = when {
                    audioSources.size > 1 -> if (ar) "حوّل ${audioSources.size} ملفات صوت" else "Convert ${audioSources.size} audio files"
                    else -> if (ar) "استخرج / حوّل الصوت" else "Extract / Convert audio"
                },
                leadingIcon = VeloIcons.Music,
                accentColor = audioAccent,
                fillWidth = true,
                enabled = audioSources.isNotEmpty() && !busy,
                onClick = {
                    run {
                        var ok = 0
                        var fail = 0
                        var beforeTotal = 0L
                        var afterTotal = 0L
                        var lastName = ""
                        audioSources.forEachIndexed { i, item ->
                            status = "${i + 1}/${audioSources.size} · ${item.name}"
                            progress = i.toFloat() / audioSources.size.coerceAtLeast(1)
                            beforeTotal += item.sizeBytes
                            runCatching { StudioExtras.convertAudio(context, item.uri, kbps) }
                                .onSuccess { done ->
                                    ok++
                                    afterTotal += done.bytes
                                    lastName = done.name
                                }
                                .onFailure { fail++ }
                        }
                        check(ok > 0) { "audio conversion failed" }
                        formatBatchSummary(ok, fail, beforeTotal, afterTotal, "Converted", lastName)
                    }
                },
                modifier = Modifier.testTag("studio_audio_convert_button")
            )
        } else {
            // Video compression
            if (videos.isNotEmpty()) {
                Text(
                    text = if (ar) "ضغط الفيديو (${videos.size})" else "Compress video (${videos.size})",
                    style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold, lineHeight = 1.45.em),
                    color = colors.textPrimary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        StudioConversionPreset.COMPRESS_720P to "720p",
                        StudioConversionPreset.COMPRESS_480P to "480p"
                    ).forEach { (preset, label) ->
                        VeloButton(
                            text = if (videos.size > 1) "$label (${videos.size})" else label,
                            leadingIcon = VeloIcons.Video,
                            accentColor = videoAccent,
                            enabled = !busy,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                run {
                                    var ok = 0
                                    var fail = 0
                                    videos.forEachIndexed { i, item ->
                                        status = "${i + 1}/${videos.size} · ${item.name}"
                                        runCatching {
                                            MediaConversionStudio.convertUri(
                                                ctx = context,
                                                inputUri = item.uri,
                                                baseName = item.name,
                                                preset = preset,
                                                onProgress = { p -> progress = (i + p) / videos.size.toFloat() }
                                            )
                                        }.onSuccess { ok++ }.onFailure { fail++ }
                                    }
                                    check(ok > 0) { "video compression failed" }
                                    formatBatchSummary(ok, fail, 0L, 0L, "Converted")
                                }
                            }
                        )
                    }
                }
            }

            // Image shrinking
            if (images.isNotEmpty() || compressFocus == StudioCompressFocus.IMAGE) {
                Text(
                    text = if (images.isNotEmpty()) {
                        if (ar) "تصغير الصور (${images.size})" else "Shrink images (${images.size})"
                    } else {
                        if (ar) "اختر صورة أو عدة صور لتصغيرها" else "Choose one or more images to shrink"
                    },
                    style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold, lineHeight = 1.45.em),
                    color = colors.textPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        50 to (if (ar) "أصغر (50%)" else "Smallest (50%)"),
                        70 to (if (ar) "متوازن (70%)" else "Balanced (70%)"),
                        85 to (if (ar) "عالية (85%)" else "High (85%)")
                    ).forEach { (q, label) ->
                        VeloChip(
                            label = label,
                            selected = imageQuality == q,
                            accentColor = imageAccent,
                            onClick = { imageQuality = q }
                        )
                    }
                }
                VeloButton(
                    text = if (images.size > 1) {
                        if (ar) "صغّر ${images.size} صور" else "Shrink ${images.size} images"
                    } else {
                        if (ar) "صغّر الصورة" else "Shrink image"
                    },
                    leadingIcon = VeloIcons.ShrinkImage,
                    accentColor = imageAccent,
                    fillWidth = true,
                    enabled = images.isNotEmpty() && !busy,
                    onClick = {
                        run {
                            var ok = 0
                            var fail = 0
                            var beforeTotal = 0L
                            var afterTotal = 0L
                            var lastName = ""
                            images.forEachIndexed { i, item ->
                                status = "${i + 1}/${images.size} · ${item.name}"
                                progress = i.toFloat() / images.size.coerceAtLeast(1)
                                beforeTotal += item.sizeBytes
                                runCatching { StudioExtras.compressImage(context, item.uri, imageQuality) }
                                    .onSuccess { done ->
                                        ok++
                                        afterTotal += done.bytes
                                        lastName = done.name
                                    }
                                    .onFailure { fail++ }
                            }
                            check(ok > 0) { "image compression failed" }
                            formatBatchSummary(ok, fail, beforeTotal, afterTotal, "Compressed", lastName)
                        }
                    },
                    modifier = Modifier.testTag("studio_shrink_image_button")
                )
            }

            // PDF compression
            if (pdfs.isNotEmpty()) {
                Text(
                    text = if (ar) "ضغط PDF (${pdfs.size}) — مناسب للمستندات المصوّرة؛ النص لن يبقى قابلاً للتحديد."
                    else "Compress PDF (${pdfs.size}) — best for scans; text will no longer be selectable.",
                    style = VeloDS.type.caption.copy(lineHeight = 1.45.em),
                    color = colors.textSecondary
                )
                VeloButton(
                    text = if (pdfs.size > 1) {
                        if (ar) "اضغط ${pdfs.size} ملفات PDF" else "Compress ${pdfs.size} PDFs"
                    } else {
                        if (ar) "اضغط PDF" else "Compress PDF"
                    },
                    leadingIcon = VeloIcons.Notes,
                    accentColor = pdfAccent,
                    fillWidth = true,
                    enabled = !busy,
                    onClick = {
                        run {
                            var ok = 0
                            var fail = 0
                            var beforeTotal = 0L
                            var afterTotal = 0L
                            var lastName = ""
                            pdfs.forEachIndexed { i, item ->
                                status = "${i + 1}/${pdfs.size} · ${item.name}"
                                progress = i.toFloat() / pdfs.size.coerceAtLeast(1)
                                beforeTotal += item.sizeBytes
                                runCatching { StudioExtras.compressPdf(context, item.uri) }
                                    .onSuccess { done ->
                                        ok++
                                        afterTotal += done.bytes
                                        lastName = done.name
                                    }
                                    .onFailure { fail++ }
                            }
                            check(ok > 0) { "pdf compression failed" }
                            formatBatchSummary(ok, fail, beforeTotal, afterTotal, "Compressed", lastName)
                        }
                    },
                    modifier = Modifier.testTag("studio_compress_pdf_button")
                )
            }

            // Archive extraction (Unzip / 7z / TAR / GZ / XZ)
            if (archives.isNotEmpty()) {
                Text(
                    text = if (ar) "الأرشيفات (${archives.size}) — يدعم ZIP و 7Z و TAR"
                    else "Archives (${archives.size}) — supports ZIP, 7Z & TAR",
                    style = VeloDS.type.caption.copy(lineHeight = 1.45.em),
                    color = colors.textSecondary
                )
                VeloButton(
                    text = if (archives.size > 1) {
                        if (ar) "فك ضغط ${archives.size} أرشيفات" else "Extract ${archives.size} archives"
                    } else {
                        if (ar) "فك الضغط (Unzip)" else "Extract / Unzip"
                    },
                    leadingIcon = VeloIcons.ArchiveZip,
                    accentColor = fileAccent,
                    fillWidth = true,
                    enabled = !busy,
                    onClick = {
                        run {
                            var totalFilesExtracted = 0
                            var ok = 0
                            var fail = 0
                            archives.forEachIndexed { i, item ->
                                status = "${i + 1}/${archives.size} · ${item.name}"
                                progress = i.toFloat() / archives.size.coerceAtLeast(1)
                                runCatching { StudioExtras.unzip(context, item.uri) }
                                    .onSuccess { done ->
                                        ok++
                                        totalFilesExtracted += done.name.toIntOrNull() ?: 1
                                    }
                                    .onFailure { fail++ }
                            }
                            check(ok > 0) { "extract failed" }
                            if (ar) {
                                "تم فك $totalFilesExtracted ملف في Download/Velo/Extracted" +
                                    if (fail > 0) " (فشل $fail أرشيف)" else ""
                            } else {
                                "Extracted $totalFilesExtracted file(s) to Download/Velo/Extracted" +
                                    if (fail > 0) " ($fail archive(s) failed)" else ""
                            }
                        }
                    },
                    modifier = Modifier.testTag("studio_unzip_button")
                )
            }

            // ZIP creation (hides redundant ZIP buttons in pure Image focus unless user picks files)
            if (compressFocus != StudioCompressFocus.IMAGE || files.isEmpty()) {
                val zippable = remember(files) { files.filterNot { StudioExtras.isArchiveFile(it.name, it.mime) } }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (zippable.isNotEmpty()) {
                        VeloButton(
                            text = if (zippable.size > 1) {
                                if (ar) "ZIP لـ ${zippable.size} ملفات" else "ZIP ${zippable.size} files"
                            } else {
                                if (ar) "ZIP للملف" else "ZIP this file"
                            },
                            leadingIcon = VeloIcons.ArchiveZip,
                            variant = VeloButtonVariant.Primary,
                            accentColor = fileAccent,
                            enabled = !busy,
                            modifier = Modifier.weight(1f).testTag("studio_zip_selected_button"),
                            onClick = {
                                run {
                                    status = if (ar) "جارٍ إنشاء ZIP..." else "Creating ZIP..."
                                    val before = zippable.sumOf { it.sizeBytes }
                                    val done = StudioExtras.zip(context, zippable.map { it.uri })
                                    formatBatchSummary(1, 0, before, done.bytes, "Compressed", done.name)
                                }
                            }
                        )
                    }
                    VeloButton(
                        text = if (ar) "اختر ملفات لـ ZIP" else "Pick files to ZIP",
                        leadingIcon = VeloIcons.Folder,
                        variant = VeloButtonVariant.Secondary,
                        accentColor = fileAccent,
                        enabled = !busy,
                        modifier = Modifier.weight(1f).testTag("studio_zip_pick_button"),
                        onClick = { manyZipPicker.launch(arrayOf("*/*")) }
                    )
                }
            }
        }

        if (busy) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                VeloLinearProgress(progress = progress, height = 7.dp)
                Text(
                    text = status.ifBlank { if (ar) "جارٍ العمل… لا تغادر الصفحة" else "Working… stay on this page" },
                    style = VeloDS.type.caption.copy(lineHeight = 1.4.em),
                    color = colors.textSecondary,
                    maxLines = 2
                )
            }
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
                        idlePhaseSeed = "panel_ok"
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
