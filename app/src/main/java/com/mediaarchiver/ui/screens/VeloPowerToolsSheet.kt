package com.mediaarchiver.ui.screens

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
import com.mediaarchiver.studio.MediaConversionStudio
import com.mediaarchiver.studio.StudioConversionPreset
import com.mediaarchiver.transfer.LanQrHelper
import com.mediaarchiver.transfer.LanTransferHttpServer
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloBottomSheet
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

enum class PowerToolsTab {
    STUDIO,
    LAN_QR,
    AUTOMATION_WEBDAV,
    DECOY_PIN
}

@Composable
fun VeloPowerToolsSheet(
    visible: Boolean,
    initialTab: PowerToolsTab = PowerToolsTab.STUDIO,
    initialStudioPreset: StudioConversionPreset = StudioConversionPreset.AUDIO_AAC,
    isProActive: Boolean,
    onOpenPaywall: () -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val isArabic = LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"

    var selectedTab by remember(visible, initialTab) { mutableStateOf(initialTab) }

    // Studio state
    var pickedStudioUri by remember { mutableStateOf<Uri?>(null) }
    var pickedStudioName by remember { mutableStateOf("") }
    var studioPreset by remember(visible, initialStudioPreset) { mutableStateOf(initialStudioPreset) }
    var studioRunning by remember { mutableStateOf(false) }
    var studioProgress by remember { mutableFloatStateOf(0f) }

    val studioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pickedStudioUri = uri
            pickedStudioName = queryDisplayName(context, uri) ?: "velo_media.mp4"
        }
    }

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

    DisposableEffect(visible) {
        onDispose {
            lanServer.stop()
            portalUrl = null
            portalQr = null
            shareUrl = null
            shareQr = null
        }
    }

    // Automation & WebDAV state
    var rules by remember(visible) { mutableStateOf(VeloSecurePrefs.loadAutomationRules(context)) }
    var newRuleName by remember { mutableStateOf("") }
    var newRuleDomain by remember { mutableStateOf("") }
    var newRuleSubfolder by remember { mutableStateOf("") }
    var newRuleWifiOnly by remember { mutableStateOf(false) }

    var webDavConfig by remember(visible) { mutableStateOf(VeloSecurePrefs.loadWebDavConfig(context)) }

    // Decoy PIN state
    var pinConfigured by remember(visible) { mutableStateOf(VeloSecurePrefs.hasVaultPinConfigured(context)) }
    var realPinDraft by remember(visible) { mutableStateOf("") }
    var decoyPinDraft by remember(visible) { mutableStateOf("") }

    VeloBottomSheet(
        visible = visible,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 580.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = VeloIcons.Smart,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = if (isArabic) "أدوات الاستوديو والربط السريع" else "Power Studio, LAN & Vault Tools",
                    style = VeloDS.type.headline,
                    color = colors.textPrimary
                )
            }

            // Tab selector chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VeloChip(
                    label = if (isArabic) "تحويل" else "Studio",
                    selected = selectedTab == PowerToolsTab.STUDIO,
                    onClick = { selectedTab = PowerToolsTab.STUDIO },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("power_tab_studio")
                )
                VeloChip(
                    label = if (isArabic) "شبكة LAN" else "LAN/QR",
                    selected = selectedTab == PowerToolsTab.LAN_QR,
                    onClick = { selectedTab = PowerToolsTab.LAN_QR },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("power_tab_lan")
                )
                VeloChip(
                    label = if (isArabic) "أتمتة" else "Rules",
                    selected = selectedTab == PowerToolsTab.AUTOMATION_WEBDAV,
                    onClick = { selectedTab = PowerToolsTab.AUTOMATION_WEBDAV },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("power_tab_rules")
                )
                VeloChip(
                    label = if (isArabic) "الخزنة" else "PIN",
                    selected = selectedTab == PowerToolsTab.DECOY_PIN,
                    onClick = { selectedTab = PowerToolsTab.DECOY_PIN },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("power_tab_pin")
                )
            }

            when (selectedTab) {
                PowerToolsTab.STUDIO -> {
                    VeloBentoCard(
                        tone = VeloCardTone.Default,
                        contentPadding = PaddingValues(VeloSpacing.sm),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isArabic) "محول الوسائط المحلي (Media3)" else "On-Device Media3 Converter",
                            style = VeloDS.type.title,
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (isArabic) {
                                "استخرج صوت M4A أو اضغط الفيديو إلى 720p/480p محلياً وتُحفظ النتيجة في Downloads/Velo/Converted."
                            } else {
                                "Extract M4A audio or compress video to 720p/480p offline; saved to Downloads/Velo/Converted."
                            },
                            style = VeloDS.type.caption,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(VeloSpacing.xs))
                        VeloButton(
                            text = if (pickedStudioName.isNotBlank()) pickedStudioName
                            else if (isArabic) "اختر فيديو أو ملف صوتي" else "Select Video or Audio File",
                            leadingIcon = VeloIcons.Video,
                            variant = VeloButtonVariant.Secondary,
                            fillWidth = true,
                            onClick = { studioPicker.launch(arrayOf("video/*", "audio/*")) },
                            modifier = Modifier.testTag("studio_pick_file_button")
                        )
                        Spacer(modifier = Modifier.height(VeloSpacing.xs))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            StudioConversionPreset.entries.forEach { preset ->
                                VeloChip(
                                    label = if (isArabic) preset.labelAr else preset.labelEn,
                                    selected = studioPreset == preset,
                                    onClick = { studioPreset = preset },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        if (studioRunning) {
                            Spacer(modifier = Modifier.height(VeloSpacing.xs))
                            LinearProgressIndicator(
                                progress = { studioProgress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (pickedStudioUri == null) {
                            Spacer(modifier = Modifier.height(VeloSpacing.xs))
                            Text(
                                text = if (isArabic) "اختر ملف الأول عشان زر التحويل يشتغل."
                                    else "Pick a file first to enable Convert.",
                                style = VeloDS.type.caption,
                                color = colors.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.height(VeloSpacing.xs))
                        VeloButton(
                            text = if (studioRunning) {
                                if (isArabic) "جاري التحويل..." else "Converting..."
                            } else {
                                if (isArabic) "ابدأ التحويل الآن" else "Convert & Save"
                            },
                            leadingIcon = VeloIcons.Convert,
                            variant = VeloButtonVariant.Primary,
                            accentColor = VeloDS.sections.tools.primary,
                            fillWidth = true,
                            enabled = !studioRunning && pickedStudioUri != null,
                            onClick = {
                                val targetUri = pickedStudioUri ?: return@VeloButton
                                studioRunning = true
                                studioProgress = 0.05f
                                scope.launch {
                                    val result = runCatching {
                                        MediaConversionStudio.convertUri(
                                            ctx = context,
                                            inputUri = targetUri,
                                            baseName = pickedStudioName.ifBlank { "velo_media" },
                                            preset = studioPreset,
                                            onProgress = { pct -> studioProgress = pct }
                                        )
                                    }
                                    studioRunning = false
                                    result.onSuccess { saved ->
                                        onShowMessage(
                                            if (isArabic) "تم الحفظ: ${saved.displayPath}"
                                            else "Saved: ${saved.displayPath}"
                                        )
                                    }.onFailure { err ->
                                        onShowMessage(
                                            if (isArabic) "فشل التحويل: ${err.message}"
                                            else "Conversion failed: ${err.message}"
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.testTag("studio_start_convert_button")
                        )
                    }
                }

                PowerToolsTab.LAN_QR -> {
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

                PowerToolsTab.AUTOMATION_WEBDAV -> {
                    VeloBentoCard(
                        tone = VeloCardTone.Default,
                        contentPadding = PaddingValues(VeloSpacing.sm),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isArabic) "قواعد الأتمتة التلقائية" else "Automation Recipes",
                            style = VeloDS.type.title,
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (isArabic) {
                                "وجّه روابط نطاق معين تلقائياً لمجلد مخصص أو أفرض الواي فاي. القاعدة الأولى مجانية، والقواعد الإضافية لـ Pro."
                            } else {
                                "Auto-route matching domains to custom subfolders or enforce Wi-Fi only. First rule is free; extra rules require Pro."
                            },
                            style = VeloDS.type.caption,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(VeloSpacing.xs))

                        VeloTextField(
                            value = newRuleName,
                            onValueChange = { newRuleName = it },
                            placeholder = if (isArabic) "اسم القاعدة (مثلاً: محاضرات)" else "Rule name (e.g. Lectures)",
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        VeloTextField(
                            value = newRuleDomain,
                            onValueChange = { newRuleDomain = it },
                            placeholder = if (isArabic) "النطاق يحتوي على (مثل github.com)" else "Domain contains (e.g. github.com)",
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        VeloTextField(
                            value = newRuleSubfolder,
                            onValueChange = { newRuleSubfolder = it },
                            placeholder = if (isArabic) "المجلد الفرعي (مثل Work)" else "Target subfolder (e.g. Work)",
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isArabic) "تحميل على الواي فاي فقط" else "Enforce Wi-Fi Only",
                                style = VeloDS.type.body,
                                color = colors.textPrimary
                            )
                            Switch(
                                checked = newRuleWifiOnly,
                                onCheckedChange = { newRuleWifiOnly = it }
                            )
                        }
                        VeloButton(
                            text = if (isArabic) "إضافة قاعدة" else "Add Automation Rule",
                            leadingIcon = VeloIcons.Add,
                            variant = VeloButtonVariant.Primary,
                            accentColor = VeloDS.sections.tools.primary,
                            fillWidth = true,
                            onClick = {
                                if (!isProActive && rules.size >= 1) {
                                    onOpenPaywall()
                                    return@VeloButton
                                }
                                if (newRuleDomain.isBlank() || newRuleSubfolder.isBlank()) {
                                    onShowMessage(
                                        if (isArabic) "أدخل النطاق والمجلد الفرعي" else "Enter domain and subfolder"
                                    )
                                    return@VeloButton
                                }
                                val added = AutomationRule(
                                    id = UUID.randomUUID().toString(),
                                    name = newRuleName.trim().ifBlank { newRuleDomain.trim() },
                                    domainContains = newRuleDomain.trim(),
                                    targetSubfolder = newRuleSubfolder.trim(),
                                    wifiOnly = newRuleWifiOnly
                                )
                                val updated = rules + added
                                rules = updated
                                VeloSecurePrefs.saveAutomationRules(context, updated)
                                newRuleName = ""
                                newRuleDomain = ""
                                newRuleSubfolder = ""
                                newRuleWifiOnly = false
                                onShowMessage(if (isArabic) "تم حفظ القاعدة" else "Automation rule saved")
                            },
                            modifier = Modifier.testTag("automation_add_rule_button")
                        )

                        rules.forEach { rule ->
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(VeloRadii.sm))
                                    .background(colors.surfaceHigh)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${rule.name} (${rule.domainContains})",
                                        style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "Velo/${rule.targetSubfolder}" + if (rule.wifiOnly) " • Wi-Fi Only" else "",
                                        style = VeloDS.type.caption,
                                        color = colors.textSecondary
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val updated = rules.filterNot { it.id == rule.id }
                                        rules = updated
                                        VeloSecurePrefs.saveAutomationRules(context, updated)
                                    }
                                ) {
                                    Icon(
                                        imageVector = VeloIcons.Delete,
                                        contentDescription = context.getString(R.string.action_delete),
                                        tint = colors.danger,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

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

                PowerToolsTab.DECOY_PIN -> {
                    VeloBentoCard(
                        tone = VeloCardTone.Default,
                        contentPadding = PaddingValues(VeloSpacing.sm),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isArabic) "رمز الخزنة الخاصة والرمز المموه (Decoy PIN)" else "Private Vault PIN & Decoy Mode",
                            style = VeloDS.type.title,
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (isArabic) {
                                "ضع رمزاً أساسياً لفتح ملفاتك الحقيقية، ورمزاً مموهاً اختيارياً يُظهر الخزنة فارغة تماماً للخصوصية."
                            } else {
                                "Set a Primary PIN to unlock your real vault, and an optional Decoy PIN that opens an empty vault view."
                            },
                            style = VeloDS.type.caption,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(VeloSpacing.xs))
                        Text(
                            text = if (pinConfigured) {
                                if (isArabic) "الحالة: قفل PIN مفعّل ومشفّر" else "Status: Salted PIN protection active"
                            } else {
                                if (isArabic) "الحالة: غير مفعّل (يعتمد على البصمة فقط)" else "Status: Not configured (biometric only)"
                            },
                            style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                            color = if (pinConfigured) colors.success else colors.textMuted
                        )
                        Spacer(modifier = Modifier.height(VeloSpacing.xs))
                        VeloTextField(
                            value = realPinDraft,
                            onValueChange = { realPinDraft = it.filter(Char::isDigit).take(8) },
                            placeholder = if (isArabic) "الرمز الأساسي (4 إلى 8 أرقام)" else "Primary PIN (4-8 digits)",
                            numeric = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vault_real_pin_input")
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        VeloTextField(
                            value = decoyPinDraft,
                            onValueChange = { decoyPinDraft = it.filter(Char::isDigit).take(8) },
                            placeholder = if (isArabic) "الرمز المموه الاختياري (يفتح خزنة فارغة)" else "Optional Decoy PIN (shows empty vault)",
                            numeric = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vault_decoy_pin_input")
                        )
                        Spacer(modifier = Modifier.height(VeloSpacing.xs))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VeloButton(
                                text = if (isArabic) "حفظ الرمز" else "Save PINs",
                                leadingIcon = VeloIcons.Privacy,
                                variant = VeloButtonVariant.Primary,
                                accentColor = VeloDS.sections.tools.primary,
                                onClick = {
                                    if (!isProActive) {
                                        onOpenPaywall()
                                        return@VeloButton
                                    }
                                    if (realPinDraft.length < 4) {
                                        onShowMessage(
                                            if (isArabic) "الرمز الأساسي 4 أرقام على الأقل"
                                            else "Primary PIN must be at least 4 digits"
                                        )
                                        return@VeloButton
                                    }
                                    if (decoyPinDraft.isNotBlank() && decoyPinDraft == realPinDraft) {
                                        onShowMessage(
                                            if (isArabic) "الرمز المموه يجب أن يختلف عن الأساسي"
                                            else "Decoy PIN must differ from Primary PIN"
                                        )
                                        return@VeloButton
                                    }
                                    VeloSecurePrefs.setVaultPins(context, realPinDraft, decoyPinDraft)
                                    pinConfigured = true
                                    realPinDraft = ""
                                    decoyPinDraft = ""
                                    onShowMessage(
                                        if (isArabic) "تم حفظ رموز حماية الخزنة" else "Vault PIN protection saved"
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("vault_save_pins_button")
                            )
                            if (pinConfigured) {
                                VeloButton(
                                    text = if (isArabic) "إزالة PIN" else "Clear PIN",
                                    variant = VeloButtonVariant.Ghost,
                                    onClick = {
                                        VeloSecurePrefs.setVaultPins(context, "", "")
                                        pinConfigured = false
                                        onShowMessage(
                                            if (isArabic) "تمت إزالة رمز PIN" else "Vault PIN cleared"
                                        )
                                    },
                                    modifier = Modifier.weight(0.8f)
                                )
                            }
                        }
                    }
                }
            }

            VeloButton(
                text = str(R.string.action_close),
                variant = VeloButtonVariant.Ghost,
                fillWidth = true,
                onClick = onDismiss
            )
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
