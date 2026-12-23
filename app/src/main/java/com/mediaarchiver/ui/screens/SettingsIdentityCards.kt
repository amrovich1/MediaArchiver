package com.mediaarchiver.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mediaarchiver.data.prefs.MotionLevel
import com.mediaarchiver.monetization.EntitlementSource
import com.mediaarchiver.monetization.ProEntitlementState
import com.mediaarchiver.ui.components.VeloLogo
import com.mediaarchiver.ui.designsystem.VeloAssetSlots
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloInfoIconButton
import com.mediaarchiver.ui.designsystem.VeloMotion
import com.mediaarchiver.ui.designsystem.VeloProCrownBadge
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSectionIconBadge
import com.mediaarchiver.ui.designsystem.VeloSectionPalette
import com.mediaarchiver.ui.designsystem.VeloSegmentItem
import com.mediaarchiver.ui.designsystem.VeloSegmentedControl
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloToggle
import com.mediaarchiver.ui.designsystem.rememberVeloHaptics
import com.mediaarchiver.ui.designsystem.veloGoldSweep
import com.mediaarchiver.ui.designsystem.veloIdleFloat
import com.mediaarchiver.ui.designsystem.veloLipColor
import com.mediaarchiver.ui.designsystem.veloPressScale

/**
 * Top Settings card: Velo Premium in solid shiny pure-gold gradient (identical in Light & Dark).
 * NOT sticky (scrolls with list), CLOSED by default with a sleek small peek strip,
 * and strictly keeps "Velo Premium" on ONE single line (no "Premiu / m" wrapping!).
 */
@Composable
internal fun SettingsPremiumFoldableCard(
    entitlement: ProEntitlementState,
    expanded: Boolean,
    isArabic: Boolean,
    onToggleExpand: () -> Unit,
    onOpenPaywall: () -> Unit,
    onOpenRedeem: () -> Unit = onOpenPaywall,
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    val premiumPalette = VeloDS.sections.premium
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val interaction = remember { MutableInteractionSource() }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = VeloMotion.interactiveSpring(reduceMotion),
        label = "premium_chevron"
    )

    val statusText = when {
        entitlement.source == EntitlementSource.OWNER_LIFETIME ->
            if (isArabic) "المالك" else "Owner"
        entitlement.isProActive && entitlement.isLifetime ->
            if (isArabic) "مدى الحياة" else "Lifetime"
        entitlement.isProActive ->
            if (isArabic) "مشترك" else "Active"
        else ->
            if (isArabic) "غير مشترك" else "Free"
    }
    val premiumPressed by interaction.collectIsPressedAsState()
    val premiumLip = 4.dp
    val premiumOffsetY by animateDpAsState(
        targetValue = if (premiumPressed && !reduceMotion) premiumLip else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "premium_card_y"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(VeloRadii.lg))
            .background(Color(0xFF6B3F00))
            .padding(bottom = premiumLip)
            .testTag("section_velo_pro")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = premiumOffsetY)
                .clip(RoundedCornerShape(VeloRadii.lg))
                .veloGoldSweep(cornerRadius = VeloRadii.lg)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClick = {
                        haptics.tick()
                        onToggleExpand()
                    }
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 114.dp)
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .veloIdleFloat(amplitudeDp = 1.4f, periodMs = 2800)
                        .size(50.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF451A03)),
                    contentAlignment = Alignment.Center
                ) {
                    VeloAssetSlots.PremiumCrown(
                        size = 28.dp,
                        tint = Color(0xFFFDE68A)
                    )
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Velo Premium",
                        style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold, fontSize = 20.sp),
                        color = premiumPalette.onPrimary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(VeloRadii.pill))
                            .background(Color(0xFFFFF3C4))
                            .border(1.dp, Color(0xFFB97E10), RoundedCornerShape(VeloRadii.pill))
                            .padding(horizontal = 12.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = statusText,
                            style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold, fontSize = 12.sp),
                            color = premiumPalette.onPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Icon(
                    imageVector = VeloIcons.ExpandMore,
                    contentDescription = null,
                    tint = Color(0xFF6B3410),
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer { rotationZ = chevronRotation }
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = VeloMotion.accordionEnter(reduceMotion),
                exit = VeloMotion.accordionExit(reduceMotion)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    listOf(
                        if (isArabic) "حالة اشتراك Premium" else "Premium subscription status",
                        if (isArabic) "تفعيل كود الخصم" else "Redeem a discount code"
                    ).forEachIndexed { index, label ->
                        val rowInteraction = remember { MutableInteractionSource() }
                        val rowPressed by rowInteraction.collectIsPressedAsState()
                        val rowLip = 2.5.dp
                        val rowOffsetY by animateDpAsState(
                            targetValue = if (rowPressed && !reduceMotion) rowLip else 0.dp,
                            animationSpec = VeloMotion.bouncySpring(reduceMotion),
                            label = "premium_inner_row_y"
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .veloPressScale(rowInteraction, pressedScale = 0.98f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF9A6F05).copy(alpha = 0.55f))
                                .clickable(
                                    interactionSource = rowInteraction,
                                    indication = null,
                                    role = Role.Button,
                                    onClick = {
                                        haptics.tap()
                                        if (index == 0) onOpenPaywall() else onOpenRedeem()
                                    }
                                )
                                .padding(bottom = rowLip)
                                .testTag(
                                    if (index == 0) "settings_premium_status_row"
                                    else "settings_premium_redeem_row"
                                ),
                            propagateMinConstraints = true
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .offset(y = rowOffsetY)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFFFFF8DC))
                                    .border(1.2.dp, Color(0xFFB97E10), RoundedCornerShape(14.dp))
                                    .padding(horizontal = 13.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFFFDE68A)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (index == 0) VeloIcons.Premium else VeloIcons.Smart,
                                        contentDescription = null,
                                        tint = Color(0xFF6B3410),
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                Text(
                                    text = label,
                                    style = VeloDS.type.body.copy(fontWeight = FontWeight.Bold),
                                    color = Color(0xFF451A03),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = VeloIcons.ChevronRight,
                                    contentDescription = null,
                                    tint = Color(0xFF6B3410),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Clean color-coded folded Settings group card (collapsed by default, NO purpose subtitle,
 * only real live value if provided, zero blue ripple).
 */
@Composable
internal fun SettingsFoldableGroupCard(
    title: String,
    icon: ImageVector,
    palette: VeloSectionPalette,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    liveValue: String? = null,
    headerTag: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val interaction = remember { MutableInteractionSource() }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = VeloMotion.interactiveSpring(reduceMotion),
        label = "group_chevron"
    )

    val groupPressed by interaction.collectIsPressedAsState()
    val groupLip = 2.5.dp
    val groupOffsetY by animateDpAsState(
        targetValue = if (groupPressed && !reduceMotion) groupLip else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "group_card_y"
    )
    val rimColor = if (expanded) {
        palette.lipColor().copy(alpha = 0.65f)
    } else if (colors.isDark) {
        androidx.compose.ui.graphics.lerp(colors.hairline, Color.Black, 0.45f)
    } else {
        androidx.compose.ui.graphics.lerp(colors.hairline, Color(0xFF94A3B8), 0.32f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(VeloRadii.lg))
            .background(rimColor)
            .padding(bottom = groupLip)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = groupOffsetY)
                .clip(RoundedCornerShape(VeloRadii.lg))
                .background(colors.surface)
                .border(
                    width = 1.5.dp,
                    color = if (expanded) palette.primary.copy(alpha = 0.48f) else colors.hairline,
                    shape = RoundedCornerShape(VeloRadii.lg)
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 66.dp)
                    .veloPressScale(interaction, pressedScale = 0.985f)
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Button
                    ) {
                        haptics.tick()
                        onToggle()
                    }
                    .padding(horizontal = VeloSpacing.md, vertical = 12.dp)
                    .then(if (headerTag != null) Modifier.testTag(headerTag) else Modifier),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
            ) {
                VeloSectionIconBadge(
                    icon = icon,
                    color = palette.primary,
                    size = 46.dp,
                    iconSize = 22.dp,
                    cornerRadius = 14.dp,
                    idlePhaseSeed = title
                )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                if (!liveValue.isNullOrBlank()) {
                    Text(
                        text = liveValue,
                        style = VeloDS.type.caption.copy(color = palette.labelColor(colors.isDark)),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Icon(
                imageVector = VeloIcons.ExpandMore,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer { rotationZ = chevronRotation }
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = VeloMotion.accordionEnter(reduceMotion),
            exit = VeloMotion.accordionExit(reduceMotion)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = VeloSpacing.md, end = VeloSpacing.md, bottom = VeloSpacing.md),
                verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.75.dp)
                        .background(colors.hairline.copy(alpha = 0.65f))
                )
                Spacer(modifier = Modifier.height(2.dp))
                content()
            }
        }
        }
    }
}

/**
 * Simple setting row with optional circled (i) info button — NO purpose subtitle text.
 */
@Composable
internal fun SettingsSimpleToggleRow(
    title: String,
    checked: Boolean,
    isArabic: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    infoBenefit: String? = null,
    infoRisk: String? = null,
    infoUseCase: String? = null,
    liveValue: String? = null
) {
    val colors = VeloDS.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(VeloRadii.md))
            .background(colors.surfaceLow)
            .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = VeloDS.type.body.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            if (!liveValue.isNullOrBlank()) {
                Text(
                    text = liveValue,
                    style = VeloDS.type.caption,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (infoBenefit != null) {
            VeloInfoIconButton(
                title = title,
                benefit = infoBenefit,
                risk = infoRisk,
                useCase = infoUseCase,
                isArabic = isArabic
            )
        }
        VeloToggle(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

/**
 * Motion level selector (Full / Reduced / Off) + info button.
 */
@Composable
internal fun SettingsMotionLevelRow(
    motionLevel: MotionLevel,
    isArabic: Boolean,
    onSelect: (MotionLevel) -> Unit
) {
    val colors = VeloDS.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(VeloRadii.md))
            .background(colors.surfaceLow)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isArabic) "مستوى الحركة" else "Motion Level",
                style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary
            )
            VeloInfoIconButton(
                title = if (isArabic) "مستوى الحركة" else "Motion Level",
                benefit = if (isArabic) "يتحكم في سلاسة اللمعان والانتقالات داخل التطبيق."
                else "Controls shine sweeps and smooth UI transitions.",
                useCase = if (isArabic) "اختر (مخفضة) أو (بدون) لتوفير البطارية أو لراحة العين."
                else "Choose Reduced or Off to save battery or reduce visual motion.",
                isArabic = isArabic
            )
        }
        VeloSegmentedControl(
            items = listOf(
                VeloSegmentItem(MotionLevel.FULL, if (isArabic) "كاملة" else "Full", "motion_full"),
                VeloSegmentItem(MotionLevel.REDUCED, if (isArabic) "مخفضة" else "Reduced", "motion_reduced"),
                VeloSegmentItem(MotionLevel.OFF, if (isArabic) "بدون" else "Off", "motion_off")
            ),
            selected = motionLevel,
            onSelect = onSelect
        )
    }
}

/**
 * Live Logo Color choice (Free Turquoise / Premium Gold) with static launcher icon notice via (i).
 */
@Composable
internal fun SettingsLogoColorPickerRow(
    isGoldSelected: Boolean,
    isProActive: Boolean,
    isArabic: Boolean,
    onSelectColor: (Boolean) -> Unit,
    onLockedGoldClick: () -> Unit
) {
    val colors = VeloDS.colors
    val premiumPalette = VeloDS.sections.premium

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(VeloRadii.md))
            .background(colors.surfaceLow)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isArabic) "لون شعار Velo داخل التطبيق" else "In-App Velo Logo Color",
                style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary
            )
            VeloInfoIconButton(
                title = if (isArabic) "لون شعار Velo" else "Velo Logo Color",
                benefit = if (isArabic) {
                    "يغيّر لون شعار Velo المتحرك داخل التطبيق بين التركواز والذهبي فوراً."
                } else {
                    "Switches Velo's animated in-app logo live between Turquoise and Gold."
                },
                risk = if (isArabic) {
                    "تبقى أيقونة الشاشة الرئيسية بالتركواز لضمان ظهور التطبيق وثبات تشغيله على كل الأجهزة والمحاكيات."
                } else {
                    "The home-screen launcher icon stays Turquoise for reliable detection and launching across all devices and emulators."
                },
                isArabic = isArabic
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LogoOptionTile(
                label = if (isArabic) "تركواز" else "Turquoise",
                isGold = false,
                selected = !isGoldSelected,
                locked = false,
                accentColor = VeloDS.sections.homeCapture.primary,
                onClick = { onSelectColor(false) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("logo_color_turquoise")
            )
            LogoOptionTile(
                label = if (isArabic) "ذهبي" else "Gold",
                isGold = true,
                selected = isGoldSelected && isProActive,
                locked = !isProActive,
                accentColor = premiumPalette.primary,
                onClick = {
                    if (isProActive) onSelectColor(true) else onLockedGoldClick()
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("logo_color_gold")
            )
        }
    }
}

@Composable
private fun LogoOptionTile(
    label: String,
    isGold: Boolean,
    selected: Boolean,
    locked: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val lipHeight = 2.5.dp
    val offsetY by animateDpAsState(
        targetValue = if (pressed && !reduceMotion) lipHeight else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "logo_tile_y"
    )
    val tileShape = RoundedCornerShape(VeloRadii.md)
    val lipColor = if (selected) {
        veloLipColor(accentColor, isDark = colors.isDark).copy(alpha = 0.72f)
    } else if (colors.isDark) {
        androidx.compose.ui.graphics.lerp(colors.hairline, Color.Black, 0.40f)
    } else {
        androidx.compose.ui.graphics.lerp(colors.hairline, Color(0xFF94A3B8), 0.30f)
    }

    Box(
        modifier = modifier
            .veloPressScale(interaction)
            .clip(tileShape)
            .background(lipColor)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.RadioButton
            ) {
                haptics.tick()
                onClick()
            }
            .padding(bottom = lipHeight),
        propagateMinConstraints = true
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .offset(y = offsetY)
                .clip(tileShape)
                .background(if (selected) accentColor.copy(alpha = 0.16f) else colors.surface)
                .border(
                    width = 1.5.dp,
                    color = if (selected) accentColor else colors.hairline.copy(alpha = 0.75f),
                    shape = tileShape
                )
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            VeloLogo(size = 28.dp, isGold = isGold)
            Text(
                text = label,
                style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold, fontSize = 11.5.sp),
                color = if (selected) accentColor else colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (locked) {
                VeloProCrownBadge(size = 18.dp)
            } else if (selected) {
                Icon(
                    imageVector = VeloIcons.Check,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/**
 * Simple navigation row inside a folded group to open existing full Settings sub-pages
 * (preserving 100% of every existing Play & Full setting with zero deletions!).
 */
@Composable
internal fun SettingsDrillInRow(
    title: String,
    icon: ImageVector,
    tint: Color,
    isArabic: Boolean,
    onClick: () -> Unit,
    liveValue: String? = null,
    infoBenefit: String? = null,
    infoRisk: String? = null,
    infoUseCase: String? = null,
    testTag: String? = null
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val rowLip = 2.dp
    val rowOffsetY by animateDpAsState(
        targetValue = if (pressed && !reduceMotion) rowLip else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "drill_row_y"
    )
    val rimColor = if (colors.isDark) {
        androidx.compose.ui.graphics.lerp(colors.hairline, Color.Black, 0.4f)
    } else {
        androidx.compose.ui.graphics.lerp(colors.hairline, Color(0xFF94A3B8), 0.25f)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .veloPressScale(interaction, pressedScale = 0.985f)
            .clip(RoundedCornerShape(VeloRadii.md))
            .background(rimColor)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = {
                    haptics.tap()
                    onClick()
                }
            )
            .padding(bottom = rowLip)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        propagateMinConstraints = true
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .offset(y = rowOffsetY)
                .clip(RoundedCornerShape(VeloRadii.md))
                .background(colors.surfaceLow)
                .border(1.dp, colors.hairline.copy(alpha = 0.75f), RoundedCornerShape(VeloRadii.md))
                .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            VeloSectionIconBadge(
                icon = icon,
                color = tint,
                size = 36.dp,
                iconSize = 19.dp,
                cornerRadius = 10.dp,
                idlePhaseSeed = title
            )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = VeloDS.type.body.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            if (!liveValue.isNullOrBlank()) {
                Text(
                    text = liveValue,
                    style = VeloDS.type.caption,
                    color = colors.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (infoBenefit != null) {
            VeloInfoIconButton(
                title = title,
                benefit = infoBenefit,
                risk = infoRisk,
                useCase = infoUseCase,
                isArabic = isArabic
            )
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

/**
 * Nested folded "Advanced" section placed INSIDE its related basic group (not at top-level).
 */
@Composable
internal fun SettingsNestedAdvancedAccordion(
    expanded: Boolean,
    isArabic: Boolean,
    onToggle: () -> Unit,
    accentColor: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val interaction = remember { MutableInteractionSource() }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = VeloMotion.interactiveSpring(reduceMotion),
        label = "nested_adv_chevron"
    )
    val advColor = Color(0xFF7C3AED)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(veloLipColor(advColor, colors.isDark).copy(alpha = 0.45f))
            .padding(bottom = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(colors.surfaceLow)
                .border(1.5.dp, Color(0xFFA78BFA).copy(alpha = 0.65f), RoundedCornerShape(18.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .veloPressScale(interaction)
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            haptics.tick()
                            onToggle()
                        }
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(modifier = Modifier.clip(RoundedCornerShape(VeloRadii.pill)).background(advColor).padding(horizontal = 8.dp, vertical = 3.dp)) {
                        Text(text = if (isArabic) "متقدم" else "Advanced", style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp), color = Color.White, maxLines = 1)
                    }
                    Text(
                        text = if (isArabic) "إعدادات متقدمة" else "Advanced settings",
                        style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = VeloIcons.ExpandMore,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer { rotationZ = chevronRotation }
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = VeloMotion.accordionEnter(reduceMotion),
                exit = VeloMotion.accordionExit(reduceMotion)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    content = content
                )
            }
        }
    }
}
