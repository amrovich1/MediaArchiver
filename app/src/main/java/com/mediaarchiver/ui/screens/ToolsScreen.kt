package com.mediaarchiver.ui.screens

import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.Icons
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mediaarchiver.monetization.EntitlementSource
import com.mediaarchiver.monetization.ProEntitlementState
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloMotion
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.veloGoldSweep
import com.mediaarchiver.ui.designsystem.veloLipColor
import com.mediaarchiver.ui.designsystem.veloPressScale
import com.mediaarchiver.ui.theme.LocalLocalizedContext

@Composable
fun ToolsScreen(
    entitlement: ProEntitlementState,
    onOpenBrowser: (String) -> Unit,
    onOpenStudio: (StudioToolTab) -> Unit = {},
    onOpenVault: () -> Unit = {},
    onOpenPaywall: () -> Unit,
    onOpenEngineSettings: () -> Unit,
    onOpenProfilesSettings: () -> Unit,
    onOpenAccounts: () -> Unit = {},
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    val toolsPalette = VeloDS.sections.tools
    val browserPalette = VeloDS.sections.browser
    val accountsPalette = VeloDS.sections.accounts
    val premiumPalette = VeloDS.sections.premium
    val isArabic = LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"
    val isProActive = entitlement.isProActive

    var toolPage by remember { mutableStateOf<ToolPage?>(null) }
    toolPage?.let { page ->
        VeloToolPage(
            page = page,
            isProActive = isProActive,
            onOpenPaywall = onOpenPaywall,
            onShowMessage = onShowMessage,
            onBack = { toolPage = null }
        )
        return
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
        ) {
            // Section header tinted in Tools Orange (#F97316)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(toolsPalette.gradient()),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = VeloIcons.Tools,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = if (isArabic) "الأدوات" else "Tools",
                            style = VeloDS.type.headline.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isArabic) "خدمات إضافية على ملفاتك" else "Extra services for your files",
                            style = VeloDS.type.caption,
                            color = colors.textSecondary,
                            maxLines = 2
                        )
                    }
                }
            }

            // Tool cards: every card launches a real working feature with unified Modern Standard Arabic copy
            ToolActionCard(
                title = if (isArabic) "استوديو Velo الشامل" else "Velo Studio",
                subtitle = if (isArabic) "تحويل، قص، ضغط، صوت، ترجمة و GIF في صفحة مستقلة" else "Convert, trim, compress, audio, subs & GIF",
                badgeText = if (isProActive) (if (isArabic) "مفتوح" else "UNLOCKED") else "PRO",
                badgeColor = if (isProActive) VeloDS.states.success else premiumPalette.labelColor(colors.isDark),
                accentColor = toolsPalette.primary,
                softColor = toolsPalette.soft(colors.isDark),
                icon = VeloIcons.Convert,
                isLockedPro = !isProActive,
                testTag = "tool_card_studio_full",
                onClick = { if (!isProActive) onOpenPaywall() else onOpenStudio(StudioToolTab.CONVERT) }
            )

            ToolActionCard(
                title = if (isArabic) "تحويل الفيديو إلى صوت" else "Convert video to audio",
                subtitle = if (isArabic) "استخراج صوت M4A بجودة عالية" else "High-quality M4A audio",
                badgeText = if (isProActive) (if (isArabic) "مفتوح" else "UNLOCKED") else "PRO",
                badgeColor = if (isProActive) VeloDS.states.success else premiumPalette.labelColor(colors.isDark),
                accentColor = toolsPalette.primary,
                softColor = toolsPalette.soft(colors.isDark),
                icon = VeloIcons.Music,
                isLockedPro = !isProActive,
                testTag = "tool_card_studio",
                onClick = { if (!isProActive) onOpenPaywall() else onOpenStudio(StudioToolTab.AUDIO) }
            )

            ToolActionCard(
                title = if (isArabic) "ضغط حجم الفيديو" else "Compress a video",
                subtitle = if (isArabic) "جودة عالية بحجم أصغر" else "High quality, smaller size",
                badgeText = if (isProActive) (if (isArabic) "مفتوح" else "UNLOCKED") else "PRO",
                badgeColor = if (isProActive) VeloDS.states.success else premiumPalette.labelColor(colors.isDark),
                accentColor = toolsPalette.primary,
                softColor = toolsPalette.soft(colors.isDark),
                icon = VeloIcons.Speed,
                isLockedPro = !isProActive,
                testTag = "tool_card_compress",
                onClick = { if (!isProActive) onOpenPaywall() else onOpenStudio(StudioToolTab.COMPRESS) }
            )

            ToolActionCard(
                title = if (isArabic) "الإرسال من الحاسوب" else "Send from PC",
                subtitle = if (isArabic) "امسح الرمز وأرسل ملفاتك" else "Scan the code and send your files",
                badgeText = if (isProActive) (if (isArabic) "مفتوح" else "UNLOCKED") else "PRO",
                badgeColor = if (isProActive) VeloDS.states.success else premiumPalette.labelColor(colors.isDark),
                accentColor = toolsPalette.primary,
                softColor = toolsPalette.soft(colors.isDark),
                icon = VeloIcons.QrCode,
                isLockedPro = !isProActive,
                testTag = "tool_card_lan_qr",
                onClick = { if (!isProActive) onOpenPaywall() else toolPage = ToolPage.LAN }
            )

            ToolActionCard(
                title = if (isArabic) "تنظيم التحميلات تلقائياً" else "Organize downloads automatically",
                subtitle = if (isArabic) "قواعد تنقل ملفاتك تلقائياً" else "Rules that file downloads for you",
                badgeText = if (isProActive) (if (isArabic) "مفتوح" else "UNLOCKED") else "PRO",
                badgeColor = if (isProActive) VeloDS.states.success else premiumPalette.labelColor(colors.isDark),
                accentColor = toolsPalette.primary,
                softColor = toolsPalette.soft(colors.isDark),
                icon = VeloIcons.Smart,
                isLockedPro = !isProActive,
                testTag = "tool_card_automation",
                onClick = { if (!isProActive) onOpenPaywall() else toolPage = ToolPage.AUTOMATION }
            )

            ToolActionCard(
                title = if (isArabic) "المزامنة السحابية" else "Cloud sync",
                subtitle = if (isArabic) "ارفع تحميلاتك إلى خادمك" else "Upload downloads to your server",
                badgeText = if (isProActive) (if (isArabic) "مفتوح" else "UNLOCKED") else "PRO",
                badgeColor = if (isProActive) VeloDS.states.success else premiumPalette.labelColor(colors.isDark),
                accentColor = toolsPalette.primary,
                softColor = toolsPalette.soft(colors.isDark),
                icon = Icons.Rounded.CloudSync,
                isLockedPro = !isProActive,
                testTag = "tool_card_cloud_sync",
                onClick = { if (!isProActive) onOpenPaywall() else toolPage = ToolPage.SYNC }
            )

            ToolActionCard(
                title = if (isArabic) "متصفح Velo" else "Velo Browser",
                subtitle = if (isArabic) "افتح أي موقع وحمّل منه مباشرة" else "Open any site and download from it",
                badgeText = if (isArabic) "مجاني" else "FREE",
                badgeColor = VeloDS.states.success,
                accentColor = browserPalette.primary,
                softColor = browserPalette.soft(colors.isDark),
                icon = VeloIcons.Public,
                testTag = "tool_card_browser",
                onClick = { onOpenBrowser("https://google.com") }
            )

            ToolActionCard(
                title = if (isArabic) "الخزنة الخاصة" else "Private Vault",
                subtitle = if (isArabic) "صفحة مستقلة محمية برمز PIN والبصمة" else "Dedicated page locked with PIN & Passkey",
                badgeText = if (isArabic) "مجاني" else "FREE",
                badgeColor = VeloDS.states.success,
                accentColor = accountsPalette.primary,
                softColor = accountsPalette.soft(colors.isDark),
                icon = VeloIcons.Vault,
                testTag = "tool_card_vault_pin",
                onClick = onOpenVault
            )

            ToolActionCard(
                title = if (isArabic) "إعدادات التحميل من المواقع" else "Site download settings",
                subtitle = if (isArabic) "خيارات للمستخدمين المتقدمين" else "For advanced users",
                badgeText = if (isArabic) "إعدادات" else "CONFIG",
                badgeColor = VeloDS.sections.downloads.labelColor(colors.isDark),
                accentColor = VeloDS.sections.downloads.primary,
                softColor = VeloDS.sections.downloads.soft(colors.isDark),
                icon = VeloIcons.Tune,
                testTag = "tool_card_protocols",
                onClick = onOpenEngineSettings
            )

            ToolActionCard(
                title = if (isArabic) "حفظ كل نوع في مجلده" else "Save each type in its folder",
                subtitle = if (isArabic) "فيديو وصوت وصور، كل نوع في مكانه" else "Video, audio and images, each in place",
                badgeText = if (isArabic) "مجاني" else "FREE",
                badgeColor = VeloDS.states.success,
                accentColor = VeloDS.sections.library.primary,
                softColor = VeloDS.sections.library.soft(colors.isDark),
                icon = VeloIcons.Folder,
                testTag = "tool_card_profiles",
                onClick = onOpenProfilesSettings
            )

            ToolActionCard(
                title = if (isArabic) "حساباتي" else "My accounts",
                subtitle = if (isArabic) "اربط حساباتك لتحميل المحتوى الخاص بك" else "Link accounts for your private content",
                badgeText = if (isArabic) "مجاني" else "FREE",
                badgeColor = VeloDS.states.success,
                accentColor = accountsPalette.primary,
                softColor = accountsPalette.soft(colors.isDark),
                icon = VeloIcons.Person,
                testTag = "tool_card_accounts",
                onClick = onOpenAccounts
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

}

@Composable
private fun ToolActionCard(
    title: String,
    subtitle: String? = null,
    badgeText: String,
    badgeColor: Color,
    accentColor: Color,
    softColor: Color,
    icon: ImageVector,
    isLockedPro: Boolean = false,
    testTag: String,
    onClick: () -> Unit
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val lipHeight = 3.dp
    val pressOffsetY by animateDpAsState(
        targetValue = if (pressed && !reduceMotion) lipHeight else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "tool_card_y"
    )
    val rimColor = if (colors.isDark) {
        androidx.compose.ui.graphics.lerp(colors.hairline, Color.Black, 0.45f)
    } else {
        androidx.compose.ui.graphics.lerp(colors.hairline, Color(0xFF94A3B8), 0.35f)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(rimColor)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(bottom = lipHeight)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 84.dp)
                .offset(y = pressOffsetY)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.surface)
                .border(1.5.dp, colors.hairline, RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 46.dp, height = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(veloLipColor(accentColor, isDark = false))
                    .padding(bottom = 2.5.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 46.dp, height = 45.5.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            androidx.compose.ui.graphics.Brush.linearGradient(
                                listOf(accentColor, veloLipColor(accentColor, isDark = false))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        style = VeloDS.type.title,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isLockedPro) {
                        com.mediaarchiver.ui.designsystem.VeloProCrownBadge(size = 18.dp)
                    }
                }
                if (!subtitle.isNullOrBlank()) {
                    Text(text = subtitle, style = VeloDS.type.caption, color = colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (badgeText.isNotBlank()) {
                val isProBadge = badgeText == "PRO"
                val isSuccessBadge = badgeText == "UNLOCKED" || badgeText == "FREE" || badgeText == "مفتوح" || badgeText == "مجاني"
                val successLabel = VeloDS.sections.accounts.labelColor(colors.isDark)
                val successSoft = VeloDS.sections.accounts.soft(colors.isDark)
                val badgeTextColor = when {
                    isProBadge -> VeloDS.sections.premium.onPrimary
                    isSuccessBadge -> successLabel
                    else -> badgeColor
                }
                Box(
                    modifier = Modifier
                        .widthIn(min = 64.dp)
                        .clip(RoundedCornerShape(VeloRadii.pill))
                        .then(
                            if (isProBadge) Modifier.veloGoldSweep(cornerRadius = VeloRadii.pill)
                            else Modifier
                                .background(if (isSuccessBadge) successSoft else badgeColor.copy(alpha = 0.16f))
                                .border(1.dp, badgeTextColor.copy(alpha = 0.35f), RoundedCornerShape(VeloRadii.pill))
                        )
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = badgeText,
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.ExtraBold, fontSize = 10.5.sp),
                        color = badgeTextColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            Icon(
                imageVector = VeloIcons.ChevronRight,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
