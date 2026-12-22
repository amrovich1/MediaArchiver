package com.mediaarchiver.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.mediaarchiver.transfer.LanQrHelper
import com.mediaarchiver.transfer.LanTransferHttpServer
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloToggle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
internal fun LanSection(
    ar: Boolean,
    isProActive: Boolean,
    onOpenPaywall: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val server = remember { LanTransferHttpServer(context.applicationContext) }
    var receiveUrl by remember { mutableStateOf<String?>(null) }
    var sendUrl by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    var received by remember { mutableStateOf(0) }
    var lastName by remember { mutableStateOf("") }

    DisposableEffect(Unit) { onDispose { server.stop() } }

    fun turnOff() {
        server.stop()
        receiveUrl = null
        sendUrl = null
    }

    fun turnOn() {
        if (!isProActive) {
            onOpenPaywall()
            return
        }
        val url = runCatching {
            server.start { name ->
                scope.launch(Dispatchers.Main) {
                    received++
                    lastName = name
                }
            }
        }.getOrNull()
        if (url == null || "//127.0.0.1" in url) {
            server.stop()
            onMessage(if (ar) "اتصل بشبكة واي فاي أو شغّل نقطة الاتصال أولاً" else "Join Wi-Fi or turn on your hotspot first")
        } else {
            receiveUrl = url
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null || receiveUrl == null) return@rememberLauncherForActivityResult
        // Velo's own private files, including the Secret Vault, are never shared.
        if (uri.authority?.startsWith(context.packageName) == true) return@rememberLauncherForActivityResult
        server.shareFileName = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull() ?: "shared_file"
        server.shareUri = uri
        sendUrl = server.shareDownloadUrl()
    }

    val primary = VeloDS.colors.textPrimary
    val secondary = VeloDS.colors.textSecondary
    val on = receiveUrl != null

    VeloBentoCard(modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (on) {
                        if (ar) "المشاركة شغّالة" else "Sharing is on"
                    } else {
                        if (ar) "المشاركة متوقفة" else "Sharing is off"
                    },
                    style = VeloDS.type.title,
                    color = primary
                )
                Text(
                    if (ar) "الموبايل والكمبيوتر على نفس الشبكة" else "Phone and computer on the same network",
                    style = VeloDS.type.caption,
                    color = secondary
                )
            }
            VeloToggle(checked = on, onCheckedChange = { if (it) turnOn() else turnOff() })
        }
    }

    if (!on) {
        VeloBentoCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (ar) "١. شغّل المشاركة" else "1. Turn sharing on", color = primary)
                Text(if (ar) "٢. امسح الكود أو اكتب الرابط في المتصفح" else "2. Scan the code or type the link in a browser", color = primary)
                Text(if (ar) "٣. أرسل ملفك" else "3. Send your file", color = primary)
                Text(
                    if (ar) "لا يمكن للطرف الآخر تصفح ملفاتك. الخزنة السرية لا تُشارك أبداً. استخدم شبكة تثق بها."
                    else "The other device can’t browse your files. The Secret Vault is never shared. Use a network you trust.",
                    style = VeloDS.type.caption,
                    color = secondary
                )
            }
        }
        return
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VeloChip(if (ar) "استقبال" else "Receive", !sending, { sending = false }, Modifier.weight(1f))
        VeloChip(if (ar) "إرسال" else "Send", sending, { sending = true }, Modifier.weight(1f))
    }

    val url = if (sending) sendUrl else receiveUrl
    val qr: Bitmap? = remember(url) { url?.let { LanQrHelper.generateQrBitmap(it, 360) } }

    VeloBentoCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (qr != null && url != null) {
                Image(qr.asImageBitmap(), contentDescription = "QR", modifier = Modifier.size(170.dp))
                Text(url, style = VeloDS.type.caption, color = secondary, maxLines = 3)
                VeloButton(
                    text = if (ar) "نسخ الرابط" else "Copy link",
                    variant = VeloButtonVariant.Secondary,
                    onClick = {
                        clipboard.setText(AnnotatedString(url))
                        onMessage(if (ar) "تم النسخ" else "Copied")
                    }
                )
            }
            if (sending) {
                Text(
                    if (sendUrl == null) {
                        if (ar) "اختر ملفاً ليظهر كود تحميله" else "Pick a file to get its download code"
                    } else {
                        server.shareFileName
                    },
                    color = primary,
                    maxLines = 2
                )
                VeloButton(
                    text = if (ar) "اختيار ملف" else "Choose file",
                    onClick = { picker.launch(arrayOf("*/*")) }
                )
            } else {
                Text(
                    if (received == 0) {
                        if (ar) "في انتظار ملفات من الكمبيوتر…" else "Waiting for files…"
                    } else {
                        if (ar) "وصل $received · آخرها $lastName\nفي Download/Velo/FromPC" else "$received received · last: $lastName\nin Download/Velo/FromPC"
                    },
                    color = primary,
                    maxLines = 3
                )
            }
        }
    }
}
