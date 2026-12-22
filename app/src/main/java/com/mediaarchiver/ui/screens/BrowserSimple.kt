package com.mediaarchiver.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloDialog
import com.mediaarchiver.ui.theme.LocalLocalizedContext
import kotlinx.coroutines.delay
import java.net.HttpURLConnection
import java.net.URL

@Composable
internal fun isArabicUi(): Boolean =
    LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"

private val quality = Regex("(?<![0-9])(2160|1440|1080|720|480|360|240|144)p", RegexOption.IGNORE_CASE)

/** The words a person would use for an item. Never a URL or a streaming term. */
internal fun simpleName(entry: CapturedBrowserMedia, ar: Boolean): String {
    val path = entry.item.url.substringBefore('?').substringBefore('#').lowercase()
    val ext = path.substringAfterLast('/').substringAfterLast('.', "")
    val type = when {
        ext in setOf("jpg", "jpeg", "png", "gif", "webp") -> if (ar) "صورة" else "Image"
        ext in setOf("zip", "rar", "7z") -> if (ar) "ملف مضغوط" else "ZIP file"
        ext == "pdf" -> if (ar) "ملف PDF" else "PDF file"
        ext == "apk" -> if (ar) "تطبيق" else "App"
        entry.kind == SniffMediaKind.AUDIO -> if (ar) "صوت" else "Audio"
        entry.kind == SniffMediaKind.ARCHIVE_OR_DOC -> if (ar) "ملف" else "File"
        else -> if (ar) "فيديو" else "Video"
    }
    val height = quality.find(entry.item.url)?.groupValues?.get(1)
    val bytes = entry.probedSizeBytes ?: entry.item.sizeBytes
    val size = (bytes as? Long)?.takeIf { it > 0 }?.let { String.format(java.util.Locale.US, "%.1f MB", it / 1_048_576.0) }
    return listOfNotNull(type, height?.let { "${it}p" }, size).joinToString(" · ")
}

/** Reads the first bytes before queuing. Returns null when the link really is the file, else why not. */
internal fun preflight(url: String, referer: String, userAgent: String, cookie: String, ar: Boolean): String? {
    if (!url.startsWith("http")) {
        return if (ar) "هذا المحتوى يعمل داخل الصفحة فقط ولا يمكن حفظه" else "This plays only inside the page and can’t be saved"
    }
    val query = url.substringAfter('?', "")
    if (query.split('&').any { it.startsWith("range=") || it.startsWith("bytestart=") }) {
        return if (ar) "هذه قطعة من الفيديو فقط. جرّب زر تحميل الصفحة إن وُجد" else "This is only a piece of the video. Try the page download button if shown"
    }
    var connection: HttpURLConnection? = null
    return try {
        val c = URL(url).openConnection() as HttpURLConnection
        connection = c
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.setRequestProperty("Range", "bytes=0-1023")
        if (referer.isNotBlank()) c.setRequestProperty("Referer", referer)
        if (userAgent.isNotBlank()) c.setRequestProperty("User-Agent", userAgent)
        if (cookie.isNotBlank()) c.setRequestProperty("Cookie", cookie)
        when {
            c.responseCode !in 200..299 ->
                if (ar) "الموقع رفض الرابط أو انتهت صلاحيته. أعد تحميل الصفحة" else "The site refused or the link expired. Reload the page"
            c.contentType.orEmpty().startsWith("text/html") ->
                if (ar) "هذا الرابط صفحة وليس الملف" else "This link is a web page, not the file"
            else -> null
        }
    } catch (e: java.io.IOException) {
        if (ar) "تعذّر الوصول للملف. تحقق من الإنترنت" else "Couldn’t reach the file. Check your internet"
    } finally {
        connection?.disconnect()
    }
}

@Composable
internal fun ConfirmCaptureDialog(entries: List<CapturedBrowserMedia>, onConfirm: () -> Unit, onClose: () -> Unit) {
    val ar = isArabicUi()
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        VeloDialog(
            visible = true,
            onDismiss = onClose,
            title = if (ar) "تحميل؟" else "Download?",
            confirmLabel = if (ar) "تحميل" else "Download",
            dismissLabel = if (ar) "إلغاء" else "Cancel",
            onConfirm = onConfirm
        ) {
            entries.take(4).forEach { Text(simpleName(it, ar), color = VeloDS.colors.textPrimary) }
            if (entries.size > 4) Text("+${entries.size - 4}", color = VeloDS.colors.textSecondary)
        }
    }
}

/** Address bar that selects the whole link when tapped. */
@Composable
internal fun UrlField(value: String, onValueChange: (String) -> Unit, onGo: () -> Unit, modifier: Modifier = Modifier) {
    var field by remember { mutableStateOf(TextFieldValue(value)) }
    var focused by remember { mutableStateOf(false) }
    if (field.text != value) field = TextFieldValue(value)
    // Selecting after a short wait stops the tap from moving the cursor and clearing it.
    LaunchedEffect(focused) {
        if (focused) {
            delay(80)
            field = field.copy(selection = TextRange(0, field.text.length))
        }
    }
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier.background(VeloDS.colors.surfaceLow, shape).border(2.dp, VeloDS.colors.hairline, shape).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicTextField(
            value = field,
            onValueChange = {
                field = it
                onValueChange(it.text)
            },
            singleLine = true,
            textStyle = VeloDS.type.body.copy(color = VeloDS.colors.textPrimary, textDirection = TextDirection.Ltr),
            cursorBrush = SolidColor(VeloDS.colors.textPrimary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, keyboardType = KeyboardType.Uri),
            keyboardActions = KeyboardActions(onGo = { onGo() }),
            modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused }
        )
        IconButton(onClick = onGo, modifier = Modifier.size(40.dp)) {
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = VeloDS.colors.textPrimary)
        }
    }
}
