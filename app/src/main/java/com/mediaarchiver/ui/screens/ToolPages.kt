package com.mediaarchiver.ui.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.activity.compose.BackHandler
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.mediaarchiver.R
import com.mediaarchiver.domain.AutomationRule
import com.mediaarchiver.domain.WebDavSyncConfig
import com.mediaarchiver.domain.WebDavSyncWorker
import com.mediaarchiver.security.VeloSecurePrefs
import com.mediaarchiver.transfer.LanQrHelper
import com.mediaarchiver.transfer.LanTransferHttpServer
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloTextField
import com.mediaarchiver.ui.theme.LocalLocalizedContext
import com.mediaarchiver.ui.theme.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class ToolPage { LAN, AUTOMATION, SYNC }

@Composable
fun VeloToolPage(
    page: ToolPage,
    isProActive: Boolean,
    onOpenPaywall: () -> Unit,
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    val colors = VeloDS.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val isArabic = LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"

    // LAN & PC Server state
    val lanServer = remember(context) { LanTransferHttpServer(context.applicationContext) }
    var portalUrl by remember { mutableStateOf<String?>(null) }
    var portalQr by remember { mutableStateOf<Bitmap?>(null) }
    var shareUrl by remember { mutableStateOf<String?>(null) }
    var shareQr by remember { mutableStateOf<Bitmap?>(null) }
    var shareFileName by remember { mutableStateOf("") }
    var receivedFromPcCount by remember { mutableIntStateOf(0) }

    val lanSharePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = queryDisplayName(context, uri) ?: "shared_media"
            lanServer.shareUri = uri
            lanServer.shareFileName = name
            shareFileName = name
            if (portalUrl == null) {
                val url = lanServer.start { savedName ->
                    receivedFromPcCount++
                    scope.launch(Dispatchers.Main) {
                        onShowMessage(
                            if (isArabic) "تم استلام '$savedName' من الكمبيوتر"
                            else "Received '$savedName' from PC"
                        )
                    }
                }
                portalUrl = url
                portalQr = LanQrHelper.generateQrBitmap(url, 420)
            }
            val directShare = lanServer.shareDownloadUrl()
            shareUrl = directShare
            shareQr = directShare?.let { LanQrHelper.generateQrBitmap(it, 420) }
        }
    }

    DisposableEffect(page) {
        onDispose {
            lanServer.stop()
            portalUrl = null
            portalQr = null
            shareUrl = null
            shareQr = null
        }
    }

    var webDavConfig by remember(page) { mutableStateOf(VeloSecurePrefs.loadWebDavConfig(context)) }

    BackHandler { onBack() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
    ) {
            SettingsSubPageHeader(
                title = when (page) {
                    ToolPage.LAN -> if (isArabic) "المشاركة مع الحاسوب" else "Share with PC"
                    ToolPage.AUTOMATION -> if (isArabic) "قواعد الأتمتة" else "Automation rules"
                    ToolPage.SYNC -> if (isArabic) "المزامنة السحابية" else "Cloud sync"
                },
                onBack = onBack
            )

            when (page) {
                

                ToolPage.LAN -> {
                    VeloBentoCard(
                        tone = VeloCardTone.Default,
                        contentPadding = PaddingValues(VeloSpacing.sm),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isArabic) "إرسال من الكمبيوتر ومشاركة LAN بـ QR" else "Send from PC & Offline LAN Share",
                            style = VeloDS.type.title,
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (isArabic) {
                                "اربط كمبيوترك أو هاتفك على نفس شبكة الواي فاي لرفع الملفات إلى Downloads/Velo/FromPC أو مشاركة أي ملف بدون إنترنت."
                            } else {
                                "Use the same Wi-Fi network to upload files from a PC browser into Downloads/Velo/FromPC or beam a local file via QR."
                            },
                            style = VeloDS.type.caption,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(VeloSpacing.xs))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VeloButton(
                                text = if (portalUrl == null) {
                                    if (isArabic) "تشغيل البوابة" else "Start Portal"
                                } else {
                                    if (isArabic) "إيقاف البوابة" else "Stop Portal"
                                },
                                leadingIcon = VeloIcons.Wifi,
                                variant = if (portalUrl == null) VeloButtonVariant.Primary else VeloButtonVariant.Secondary,
                                onClick = {
                                    if (portalUrl == null) {
                                        val url = lanServer.start { savedName ->
                                            receivedFromPcCount++
                                            scope.launch(Dispatchers.Main) {
                                                onShowMessage(
                                                    if (isArabic) "تم استلام '$savedName' من الكمبيوتر"
                                                    else "Received '$savedName' from PC"
                                                )
                                            }
                                        }
                                        portalUrl = url
                                        portalQr = LanQrHelper.generateQrBitmap(url, 420)
                                    } else {
                                        lanServer.stop()
                                        portalUrl = null
                                        portalQr = null
                                        shareUrl = null
                                        shareQr = null
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("lan_toggle_portal_button")
                            )

                            VeloButton(
                                text = if (isArabic) "مشاركة ملف بـ QR" else "Share File QR",
                                leadingIcon = VeloIcons.Share,
                                variant = VeloButtonVariant.Secondary,
                                onClick = {
                                    if (!isProActive) {
                                        onOpenPaywall()
                                    } else {
                                        lanSharePicker.launch(arrayOf("*/*"))
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("lan_pick_share_button")
                            )
                        }

                        portalUrl?.let { url ->
                            Spacer(modifier = Modifier.height(VeloSpacing.sm))
                            Text(
                                text = if (isArabic) "افتح الرابط على الكمبيوتر ($receivedFromPcCount مستلم):"
                                else "Open on PC browser ($receivedFromPcCount received):",
                                style = VeloDS.type.caption,
                                color = colors.textSecondary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = url,
                                    style = VeloDS.type.monoTabular,
                                    color = colors.accent,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(url))
                                        onShowMessage(context.getString(R.string.copied_to_clipboard))
                                    }
                                ) {
                                    Icon(
                                        imageVector = VeloIcons.Copy,
                                        contentDescription = context.getString(R.string.action_copy_url),
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            portalQr?.let { bmp ->
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "LAN Upload Portal QR Code",
                                    modifier = Modifier
                                        .size(164.dp)
                                        .align(Alignment.CenterHorizontally)
                                        .clip(RoundedCornerShape(VeloRadii.sm))
                                        .background(colors.surfaceHigh)
                                        .padding(6.dp)
                                )
                            }
                        }

                        shareUrl?.let { sUrl ->
                            Spacer(modifier = Modifier.height(VeloSpacing.sm))
                            Text(
                                text = if (isArabic) "رابط تنزيل P2P لـ $shareFileName:" else "Direct P2P Download for $shareFileName:",
                                style = VeloDS.type.caption,
                                color = colors.success
                            )
                            Text(
                                text = sUrl,
                                style = VeloDS.type.monoTabular,
                                color = colors.textPrimary
                            )
                            shareQr?.let { bmp ->
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Offline P2P File Share QR Code",
                                    modifier = Modifier
                                        .size(156.dp)
                                        .align(Alignment.CenterHorizontally)
                                        .clip(RoundedCornerShape(VeloRadii.sm))
                                        .background(colors.surfaceHigh)
                                        .padding(6.dp)
                                )
                            }
                        }
                    }
                }

                ToolPage.AUTOMATION -> AutomationSection(isArabic, isProActive, onOpenPaywall, onShowMessage)

                ToolPage.SYNC -> {
                    VeloBentoCard(
                        tone = VeloCardTone.Default,
                        contentPadding = PaddingValues(VeloSpacing.sm),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isArabic) "مزامنة WebDAV / Nextcloud السحابية (Pro)" else "WebDAV / Nextcloud Auto-Sync (Pro)",
                            style = VeloDS.type.title,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isArabic) "تفعيل المزامنة التلقائية" else "Enable WebDAV Sync",
                                style = VeloDS.type.body,
                                color = colors.textPrimary
                            )
                            Switch(
                                checked = webDavConfig.enabled,
                                onCheckedChange = { webDavConfig = webDavConfig.copy(enabled = it) }
                            )
                        }
                        VeloTextField(
                            value = webDavConfig.serverBaseUrl,
                            onValueChange = { webDavConfig = webDavConfig.copy(serverBaseUrl = it) },
                            placeholder = "https://cloud.example.com/remote.php/dav/files/user/Velo",
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        VeloTextField(
                            value = webDavConfig.username,
                            onValueChange = { webDavConfig = webDavConfig.copy(username = it) },
                            placeholder = if (isArabic) "اسم المستخدم" else "Username",
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        VeloTextField(
                            value = webDavConfig.password,
                            onValueChange = { webDavConfig = webDavConfig.copy(password = it) },
                            placeholder = if (isArabic) "كلمة المرور أو App Password" else "Password or App Password",
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(VeloSpacing.xs))
                        VeloButton(
                            text = if (isArabic) "حفظ ومزامنة الآن" else "Save & Sync Now",
                            leadingIcon = VeloIcons.BackupExport,
                            variant = VeloButtonVariant.Primary,
                            accentColor = VeloDS.sections.tools.primary,
                            fillWidth = true,
                            onClick = {
                                if (!isProActive) {
                                    onOpenPaywall()
                                    return@VeloButton
                                }
                                VeloSecurePrefs.saveWebDavConfig(context, webDavConfig)
                                if (webDavConfig.enabled && webDavConfig.serverBaseUrl.isNotBlank()) {
                                    WebDavSyncWorker.triggerImmediateSync(context, webDavConfig.wifiOnly)
                                    onShowMessage(
                                        if (isArabic) "تم حفظ WebDAV وبدء المزامنة" else "WebDAV saved and sync queued"
                                    )
                                } else {
                                    onShowMessage(if (isArabic) "تم حفظ إعدادات WebDAV" else "WebDAV settings saved")
                                }
                            },
                            modifier = Modifier.testTag("webdav_save_sync_button")
                        )
                    }
                }

                
            }
    }
}

private fun queryDisplayName(ctx: android.content.Context, uri: Uri): String? {
    return runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment
}
