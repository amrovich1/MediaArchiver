package com.mediaarchiver.ui.screens

import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mediaarchiver.studio.MediaConversionStudio
import com.mediaarchiver.studio.StudioConversionPreset
import com.mediaarchiver.studio.StudioExtras
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import kotlinx.coroutines.launch

@Composable
internal fun StudioPanel(
    audio: Boolean,
    uri: Uri?,
    ar: Boolean,
    gate: (() -> Unit) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var result by remember(uri, audio) { mutableStateOf("") }
    var kbps by remember { mutableStateOf(192) }

    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)

    fun run(block: suspend () -> String) = gate {
        if (!busy) {
            busy = true
            result = ""
            scope.launch {
                runCatching { block() }
                    .onSuccess { result = it }
                    .onFailure { onMessage(if (ar) "تعذّرت العملية على هذا الملف" else "Couldn’t process this file") }
                busy = false
            }
        }
    }

    fun saved(done: StudioExtras.Done, folder: String): String {
        val before = uri?.let {
            runCatching { context.contentResolver.openAssetFileDescriptor(it, "r")?.use { f -> f.length } }.getOrNull()
        } ?: 0L
        val change = if (before > 0) "${size(before)} → ${size(done.bytes)}" else size(done.bytes)
        return "${done.name}\n$change\nDownload/Velo/$folder"
    }

    val many = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) run { saved(StudioExtras.zip(context, uris), "Compressed") }
    }

    val mime = uri?.let { context.contentResolver.getType(it) }.orEmpty()
    val isZip = uri != null && StudioExtras.displayName(context, uri).endsWith(".zip", ignoreCase = true)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (audio) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(64, 128, 192, 320, 0).forEach { value ->
                    VeloChip(if (value == 0) "WAV" else "$value", kbps == value, { kbps = value }, Modifier.weight(1f))
                }
            }
            Text(
                if (kbps == 0) {
                    if (ar) "WAV بدون فقد، وحجمه كبير. لا يضيف جودة غير موجودة." else "WAV is lossless and large. It can’t add quality that isn’t there."
                } else {
                    if (ar) "M4A بمعدل $kbps كيلوبت. الرقم الأقل أصغر حجماً، ورفعه لا يحسّن الأصل." else "M4A at $kbps kbps. Lower is smaller; higher can’t improve the original."
                },
                style = VeloDS.type.caption,
                color = VeloDS.colors.textSecondary
            )
            VeloButton(
                text = if (ar) "حوّل الصوت" else "Convert audio",
                enabled = uri != null && !busy,
                onClick = { run { saved(StudioExtras.convertAudio(context, uri!!, kbps), "Converted") } }
            )
        } else {
            if (mime.startsWith("video/")) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(StudioConversionPreset.COMPRESS_720P to "720p", StudioConversionPreset.COMPRESS_480P to "480p")
                        .forEach { (preset, label) ->
                            VeloButton(
                                text = label,
                                enabled = !busy,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    run {
                                        MediaConversionStudio.convertUri(context, uri!!, StudioExtras.displayName(context, uri), preset)
                                        if (ar) "تم الحفظ في Download/Velo/Converted" else "Saved in Download/Velo/Converted"
                                    }
                                }
                            )
                        }
                }
            }
            if (mime.startsWith("image/")) {
                VeloButton(
                    text = if (ar) "صغّر الصورة" else "Shrink image",
                    enabled = !busy,
                    onClick = { run { saved(StudioExtras.compressImage(context, uri!!, 70), "Compressed") } }
                )
            }
            if (mime == "application/pdf") {
                Text(
                    if (ar) "مناسب للمستندات المصوّرة. النص لن يبقى قابلاً للتحديد." else "Best for scans. Text will no longer be selectable.",
                    style = VeloDS.type.caption,
                    color = VeloDS.colors.textSecondary
                )
                VeloButton(
                    text = if (ar) "اضغط PDF" else "Compress PDF",
                    enabled = !busy,
                    onClick = { run { saved(StudioExtras.compressPdf(context, uri!!), "Compressed") } }
                )
            }
            if (isZip) {
                VeloButton(
                    text = if (ar) "فك الضغط" else "Extract",
                    enabled = !busy,
                    onClick = {
                        run {
                            val done = StudioExtras.unzip(context, uri!!)
                            if (ar) "تم فك ${done.name} ملف في Download/Velo/Extracted" else "${done.name} files in Download/Velo/Extracted"
                        }
                    }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (uri != null && !isZip) {
                    VeloButton(
                        text = if (ar) "ZIP للملف" else "ZIP this file",
                        variant = VeloButtonVariant.Secondary,
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        onClick = { run { saved(StudioExtras.zip(context, listOf(uri)), "Compressed") } }
                    )
                }
                VeloButton(
                    text = if (ar) "ZIP لعدة ملفات" else "ZIP several",
                    variant = VeloButtonVariant.Secondary,
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                    onClick = { many.launch(arrayOf("*/*")) }
                )
            }
        }
        if (busy) Text(if (ar) "جارٍ العمل… لا تغادر الصفحة" else "Working… stay on this page", color = VeloDS.colors.textSecondary)
        if (result.isNotBlank()) Text(result, color = VeloDS.states.success)
    }
}
