package com.mediaarchiver.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Lock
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
import com.mediaarchiver.monetization.EntitlementSource
import com.mediaarchiver.monetization.ProEntitlementState
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.veloGoldSweep
import com.mediaarchiver.ui.designsystem.veloPressScale
import com.mediaarchiver.ui.theme.LocalLocalizedContext

@Composable
fun ToolsScreen(
    entitlement: ProEntitlementState,
    onOpenBrowser: (String) -> Unit,
    onOpenPaywall: () -> Unit,
    onOpenEngineSettings: () -> Unit,
    onOpenProfilesSettings: () -> Unit,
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

    var showPowerSheet by rememberSaveable { mutableStateOf(false) }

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
                            .size(44.dp)
                            .clip(RoundedCornerShape(VeloRadii.md))
                            .background(toolsPalette.gradient()),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Build,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = if (isArabic) "الأدوات" else "Tools",
                            style = VeloDS.type.headline.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (entitlement.source == EntitlementSource.OWNER_LIFETIME) {
                            Text(
                                text = if (isArabic) "نسخة المالك — كل الأدوات مفتوحة" else "Owner Edition — All unlocked",
                                style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                                color = premiumPalette.labelColor(colors.isDark),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (!isProActive) {
                val promoInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .veloPressScale(promoInteraction)
                        .clip(RoundedCornerShape(VeloRadii.lg))
                        .veloGoldSweep(cornerRadius = VeloRadii.lg)
                        .clickable(
                            interactionSource = promoInteraction,
                            indication = null,
                            role = Role.Button,
                            onClick = onOpenPaywall
                        )
                        .padding(VeloSpacing.md)
                        .testTag("tools_unlock_premium_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Velo Premium",
                        style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold),
                        color = premiumPalette.onPrimary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = if (isArabic) "عرض الخطط" else "View plans",
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                        color = premiumPalette.onPrimary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Tool cards: every single card launches a real working feature
            ToolActionCard(
                title = if (isArabic) "استوديو تحويل الوسائط (Media3)" else "Media3 Conversion Studio",
                badgeText = if (isArabic) "مجاني" else "FREE",
                badgeColor = VeloDS.states.success,
                accentColor = toolsPalette.primary,
                softColor = toolsPalette.soft(colors.isDark),
                icon = Icons.Rounded.Transform,
                testTag = "tool_card_studio",
                onClick = { showPowerSheet = true }
            )

            ToolActionCard(
                title = if (isArabic) "إرسال من الكمبيوتر ومشاركة QR" else "Send from PC & LAN QR Share",
                badgeText = if (isProActive) {
                    if (isArabic) "مفتوح" else "UNLOCKED"
                } else "PRO",
                badgeColor = if (isProActive) VeloDS.states.success else premiumPalette.labelColor(colors.isDark),
                accentColor = toolsPalette.primary,
                softColor = toolsPalette.soft(colors.isDark),
                icon = Icons.Rounded.QrCode2,
                testTag = "tool_card_lan_qr",
                onClick = { showPowerSheet = true }
            )

            ToolActionCard(
                title = if (isArabic) "الأتمتة الذكية ومزامنة WebDAV" else "Automation Rules & WebDAV Sync",
                badgeText = if (isProActive) {
                    if (isArabic) "مفتوح" else "UNLOCKED"
                } else "PRO",
                badgeColor = if (isProActive) VeloDS.states.success else premiumPalette.labelColor(colors.isDark),
                accentColor = toolsPalette.primary,
                softColor = toolsPalette.soft(colors.isDark),
                icon = Icons.Rounded.AutoAwesome,
                testTag = "tool_card_automation",
                onClick = { showPowerSheet = true }
            )

            ToolActionCard(
                title = if (isArabic) "المتصفح الذكي وكاشف الفيديو" else "In-App Browser & Sniffer",
                badgeText = if (isArabic) "مجاني" else "FREE",
                badgeColor = VeloDS.states.success,
                accentColor = browserPalette.primary,
                softColor = browserPalette.soft(colors.isDark),
                icon = Icons.Rounded.Public,
                testTag = "tool_card_browser",
                onClick = { onOpenBrowser("https://google.com") }
            )

            ToolActionCard(
                title = if (isArabic) "قفل الخزنة والرمز المموه (PIN)" else "Private Vault & Decoy PIN",
                badgeText = if (isProActive) {
                    if (isArabic) "مفتوح" else "UNLOCKED"
                } else "PRO",
                badgeColor = if (isProActive) VeloDS.states.success else premiumPalette.labelColor(colors.isDark),
                accentColor = accountsPalette.primary,
                softColor = accountsPalette.soft(colors.isDark),
                icon = Icons.Rounded.Lock,
                testTag = "tool_card_vault_pin",
                onClick = { showPowerSheet = true }
            )

            ToolActionCard(
                title = if (isArabic) "بروتوكولات FTP / SFTP / SMB / WebDAV" else "Engine & Protocols (SFTP / SMB)",
                badgeText = if (isArabic) "إعدادات" else "CONFIG",
                badgeColor = VeloDS.sections.downloads.labelColor(colors.isDark),
                accentColor = VeloDS.sections.downloads.primary,
                softColor = VeloDS.sections.downloads.soft(colors.isDark),
                icon = Icons.Rounded.Tune,
                testTag = "tool_card_protocols",
                onClick = onOpenEngineSettings
            )

            ToolActionCard(
                title = if (isArabic) "ملفات التحميل التلقائية حسب النوع" else "File-Type Routing Profiles",
                badgeText = if (isArabic) "مجاني" else "FREE",
                badgeColor = VeloDS.states.success,
                accentColor = VeloDS.sections.library.primary,
                softColor = VeloDS.sections.library.soft(colors.isDark),
                icon = VeloIcons.Folder,
                testTag = "tool_card_profiles",
                onClick = onOpenProfilesSettings
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    VeloPowerToolsSheet(
        visible = showPowerSheet,
        isProActive = isProActive,
        onOpenPaywall = onOpenPaywall,
        onShowMessage = onShowMessage,
        onDismiss = { showPowerSheet = false }
    )
}

@Composable
private fun ToolActionCard(
    title: String,
    badgeText: String,
    badgeColor: Color,
    accentColor: Color,
    softColor: Color,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    val colors = VeloDS.colors
    val interaction = remember { MutableInteractionSource() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .veloPressScale(interaction, pressedScale = 0.98f)
            .clip(RoundedCornerShape(VeloRadii.lg))
            .background(colors.surface)
            .border(1.dp, colors.hairline.copy(alpha = 0.72f), RoundedCornerShape(VeloRadii.lg))
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(VeloRadii.md))
                .background(softColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            text = title,
            style = VeloDS.type.title,
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(VeloRadii.pill))
                .background(badgeColor.copy(alpha = 0.14f))
                .padding(horizontal = 9.dp, vertical = 4.dp)
        ) {
            Text(
                text = badgeText,
                style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                color = badgeColor,
                maxLines = 1,
                softWrap = false
            )
        }
        Icon(
            imageVector = VeloIcons.ChevronRight,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}
