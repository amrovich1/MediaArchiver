package com.mediaarchiver.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mediaarchiver.transfer.LanQrHelper
import com.mediaarchiver.transfer.LanTransferHttpServer
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloMotion
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSectionIconBadge
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloToggle
import com.mediaarchiver.ui.designsystem.rememberVeloHaptics
import com.mediaarchiver.ui.designsystem.veloLipColor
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
    val haptics = rememberVeloHaptics()
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val lanAccent = VeloDS.sections.browser.primary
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
        haptics.tick()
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
            haptics.warning()
            onMessage(if (ar) "اتصل بشبكة واي فاي أو شغّل نقطة الاتصال أولاً" else "Join Wi-Fi or turn on your hotspot first")
        } else {
            haptics.success()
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
        haptics.confirm()
    }

    val primary = colors.textPrimary
    val secondary = colors.textSecondary
    val on = receiveUrl != null

    VeloBentoCard(
        tone = if (on) VeloCardTone.Elevated else VeloCardTone.Default,
        neonBorder = on,
        neonColor = lanAccent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            VeloSectionIconBadge(
                icon = VeloIcons.Share,
                color = if (on) VeloDS.states.success else lanAccent,
                size = 40.dp,
                iconSize = 21.dp,
                idlePhaseSeed = "lan_header"
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    if (on) {
                        if (ar) "المشاركة شغّالة" else "Sharing is on"
                    } else {
                        if (ar) "المشاركة متوقفة" else "Sharing is off"
                    },
                    style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold),
                    color = primary
                )
                Text(
                    if (ar) "الموبايل والكمبيوتر على نفس الشبكة" else "Phone and computer on the same network",
                    style = VeloDS.type.caption,
                    color = secondary
                )
            }
            VeloToggle(
                checked = on,
                onCheckedChange = { if (it) turnOn() else turnOff() }
            )
        }
    }

    AnimatedContent(
        targetState = on,
        transitionSpec = { VeloMotion.tabContentTransition(reduceMotion, isRtl) },
        label = "lan_sharing_state"
    ) { isSharing ->
        if (!isSharing) {
            val steps = if (ar) {
                listOf("شغّل المشاركة", "امسح الكود أو اكتب الرابط في المتصفح", "أرسل ملفك")
            } else {
                listOf("Turn sharing on", "Scan the code or type the link in a browser", "Send your file")
            }
            VeloBentoCard(
                tone = VeloCardTone.Low,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    steps.forEachIndexed { idx, label ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 28.dp, height = 30.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(veloLipColor(lanAccent, colors.isDark))
                                    .padding(bottom = 2.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 28.dp, height = 28.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(lanAccent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.ExtraBold),
                                        color = androidx.compose.ui.graphics.Color.White
                                    )
                                }
                            }
                            Text(
                                text = label,
                                style = VeloDS.type.body,
                                color = primary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(VeloRadii.md))
                            .background(colors.surface)
                            .border(1.dp, colors.hairline, RoundedCornerShape(VeloRadii.md))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            if (ar) "لا يمكن للطرف الآخر تصفح ملفاتك. الخزنة السرية لا تُشارك أبداً. استخدم شبكة تثق بها."
                            else "The other device can’t browse your files. The Secret Vault is never shared. Use a network you trust.",
                            style = VeloDS.type.caption,
                            color = secondary
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VeloChip(
                        label = if (ar) "استقبال" else "Receive",
                        selected = !sending,
                        accentColor = lanAccent,
                        onClick = { sending = false },
                        modifier = Modifier.weight(1f)
                    )
                    VeloChip(
                        label = if (ar) "إرسال" else "Send",
                        selected = sending,
                        accentColor = lanAccent,
                        onClick = { sending = true },
                        modifier = Modifier.weight(1f)
                    )
                }

                val url = if (sending) sendUrl else receiveUrl
                val qr: Bitmap? = remember(url) { url?.let { LanQrHelper.generateQrBitmap(it, 360) } }

                VeloBentoCard(
                    tone = VeloCardTone.Default,
                    contentPadding = PaddingValues(VeloSpacing.md),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (qr != null && url != null) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(VeloRadii.md))
                                    .background(androidx.compose.ui.graphics.Color.White)
                                    .border(1.5.dp, lanAccent.copy(alpha = 0.45f), RoundedCornerShape(VeloRadii.md))
                                    .padding(10.dp)
                            ) {
                                Image(qr.asImageBitmap(), contentDescription = "QR", modifier = Modifier.size(164.dp))
                            }
                            Text(url, style = VeloDS.type.monoTabular, color = secondary, maxLines = 3)
                            VeloButton(
                                text = if (ar) "نسخ الرابط" else "Copy link",
                                leadingIcon = VeloIcons.Copy,
                                variant = VeloButtonVariant.Secondary,
                                accentColor = lanAccent,
                                onClick = {
                                    haptics.confirm()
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
                                style = VeloDS.type.body.copy(fontWeight = FontWeight.Medium),
                                color = primary,
                                maxLines = 2
                            )
                            VeloButton(
                                text = if (ar) "اختيار ملف" else "Choose file",
                                leadingIcon = VeloIcons.Folder,
                                accentColor = lanAccent,
                                onClick = { picker.launch(arrayOf("*/*")) }
                            )
                        } else {
                            Text(
                                if (received == 0) {
                                    if (ar) "في انتظار ملفات من الكمبيوتر…" else "Waiting for files…"
                                } else {
                                    if (ar) "وصل $received · آخرها $lastName\nفي Download/Velo/FromPC" else "$received received · last: $lastName\nin Download/Velo/FromPC"
                                },
                                style = VeloDS.type.body.copy(fontWeight = FontWeight.Medium),
                                color = primary,
                                maxLines = 3
                            )
                        }
                    }
                }
            }
        }
    }
}

