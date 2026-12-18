package com.mediaarchiver.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mediaarchiver.BuildConfig
import com.mediaarchiver.R
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloBottomSheet
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.theme.LocalLocalizedContext
import com.mediaarchiver.ui.theme.str

@Composable
fun PrivacyPolicySheet(
    visible: Boolean,
    onAccept: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    val isArabic = LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"

    VeloBottomSheet(
        visible = visible,
        onDismiss = onDismiss
    ) {
        Text(
            text = if (isArabic) "سياسة الخصوصية وحماية البيانات" else "Privacy Policy & Data Safety",
            style = VeloDS.type.headline,
            color = colors.textPrimary
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 380.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            PrivacyPointCard(
                title = if (isArabic) "تخزين محلي بدون تتبع أو إعلانات" else "Local-First • Zero Ads & Tracking",
                body = if (isArabic) {
                    "تُحفظ قوائم التحميل والمكتبة محلياً على جهازك فقط. لا يجمع التطبيق أي إعلانات أو تحليلات خارجية ولا يبيع أي بيانات."
                } else {
                    "Download queues, file metadata, and vault settings stay locally on your device. Velo contains zero ads, zero ad-SDKs, and zero third-party analytics."
                }
            )
            PrivacyPointCard(
                title = if (isArabic) "تشفير Android Keystore & Tink" else "Android Keystore & Tink AES-256-GCM",
                body = if (isArabic) {
                    "رموز قفل الخزنة والكوكيز الاختيارية تُشفّر محلياً بمفاتيح العتاد باستخدام AES-256-GCM."
                } else {
                    "Optional site session cookies and Private Vault credentials are encrypted locally using Android Keystore and Google Tink AEAD."
                }
            )
            PrivacyPointCard(
                title = if (isArabic) "نسخ Drive اختياري مع حذف فوري" else "Optional Google Drive AppData Sync",
                body = if (isArabic) {
                    "عند تسجيل الدخول اختيارياً بجوجل، تُرفع النسخة الاحتياطية إلى مجلد appDataFolder الخاص بك فقط، ويمكنك حذف النسخة السحابية بالكامل بضغطة واحدة من الإعدادات."
                } else {
                    "Optional cloud backups live solely inside your private Google Drive appDataFolder. You can permanently delete your cloud backup anytime via Settings -> Google Drive Backup -> Delete Cloud Backup."
                }
            )
            PrivacyPointCard(
                title = if (isArabic) "الدعم وحذف البيانات" else "Support & Contact",
                body = if (isArabic) {
                    "للاستفسار عن الخصوصية أو حذف البيانات: amrovichkhaled@gmail.com"
                } else {
                    "Privacy inquiries or support: amrovichkhaled@gmail.com"
                }
            )
        }

        if (onAccept != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
            ) {
                VeloButton(
                    text = str(R.string.action_close),
                    variant = VeloButtonVariant.Ghost,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                VeloButton(
                    text = if (isArabic) "موافق ومتابعة" else "Accept & Continue",
                    variant = VeloButtonVariant.Primary,
                    onClick = onAccept,
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("privacy_policy_accept_button")
                )
            }
        } else {
            VeloButton(
                text = str(R.string.action_done),
                variant = VeloButtonVariant.Secondary,
                fillWidth = true,
                onClick = onDismiss
            )
        }
    }
}

@Composable
private fun PrivacyPointCard(title: String, body: String) {
    val colors = VeloDS.colors
    VeloBentoCard(
        tone = VeloCardTone.Low,
        contentPadding = PaddingValues(VeloSpacing.sm),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = title,
            style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
            color = colors.accent
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = body,
            style = VeloDS.type.caption,
            color = colors.textSecondary
        )
    }
}

private data class OssLicenseEntry(val name: String, val license: String)

@Composable
fun OpenSourceLicensesSheet(
    visible: Boolean,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    val isArabic = LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"
    val entries = buildList {
        add(OssLicenseEntry("AndroidX Jetpack Compose / Material 3 / Media3", "Apache License 2.0"))
        add(OssLicenseEntry("OkHttp & Okio (Square)", "Apache License 2.0"))
        add(OssLicenseEntry("Google Tink Crypto & ZXing", "Apache License 2.0"))
        add(OssLicenseEntry("libtorrent4j (FrostWire)", "MIT / BSD License"))
        add(OssLicenseEntry("Apache Commons Net & Commons Compress", "Apache License 2.0"))
        add(OssLicenseEntry("JSch (mwiede fork) & SMBJ", "BSD / Apache License 2.0"))
        add(OssLicenseEntry("Coil Image Loader & XZ for Java", "Apache 2.0 / Public Domain"))
        if (BuildConfig.IS_PLAY_EDITION) {
            add(OssLicenseEntry("Google Play Billing Library 8", "Android SDK License"))
        }
        if (BuildConfig.ENABLE_YTDLP) {
            add(OssLicenseEntry("youtubedl-android / yt-dlp / FFmpeg", "GPLv3 / Unlicense / LGPL"))
        }
    }

    VeloBottomSheet(
        visible = visible,
        onDismiss = onDismiss
    ) {
        Text(
            text = if (isArabic) "تراخيص المصادر المفتوحة" else "Open-Source Licenses",
            style = VeloDS.type.headline,
            color = colors.textPrimary
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 380.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            entries.forEach { entry ->
                VeloBentoCard(
                    tone = VeloCardTone.Low,
                    contentPadding = PaddingValues(VeloSpacing.sm),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = entry.name,
                        style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary
                    )
                    Text(
                        text = entry.license,
                        style = VeloDS.type.monoTabular,
                        color = colors.accent
                    )
                }
            }
        }
        VeloButton(
            text = str(R.string.action_done),
            variant = VeloButtonVariant.Secondary,
            fillWidth = true,
            onClick = onDismiss
        )
    }
}
