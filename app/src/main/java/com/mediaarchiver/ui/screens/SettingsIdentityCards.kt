package com.mediaarchiver.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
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
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSectionPalette
import com.mediaarchiver.ui.designsystem.VeloSegmentItem
import com.mediaarchiver.ui.designsystem.VeloSegmentedControl
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloToggle
import com.mediaarchiver.ui.designsystem.veloGoldSweep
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
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    val premiumPalette = VeloDS.sections.premium
    val reduceMotion = VeloDS.reduceMotion
    val interaction = remember { MutableInteractionSource() }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = VeloMotion.shortTween(reduceMotion),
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
            if (isArabic) "مش مشترك" else "Free"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("section_velo_pro")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .veloPressScale(interaction, pressedScale = 0.985f)
                .clip(RoundedCornerShape(VeloRadii.lg))
                .veloGoldSweep(cornerRadius = VeloRadii.lg)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClick = onToggleExpand
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 68.dp)
                    .padding(horizontal = VeloSpacing.md, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(premiumPalette.onPrimary.copy(alpha = 0.88f)),
                    contentAlignment = Alignment.Center
                ) {
                    VeloAssetSlots.PremiumCrown(
                        size = 24.dp,
                        tint = premiumPalette.gradientStart
                    )
                }

                // Strictly single-line "Velo Premium"
                Text(
                    text = "Velo Premium",
                    style = VeloDS.type.title.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    ),
                    color = premiumPalette.onPrimary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(VeloRadii.pill))
                        .background(Color(0xFFFFF4C7).copy(alpha = 0.88f))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = statusText,
                        style = VeloDS.type.caption.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp
                        ),
                        color = premiumPalette.onPrimary,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Icon(
                    imageVector = VeloIcons.ExpandMore,
                    contentDescription = null,
                    tint = premiumPalette.onPrimary,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = chevronRotation }
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(VeloMotion.shortTween(reduceMotion)) + expandVertically(VeloMotion.shortTween(reduceMotion)),
                exit = fadeOut(VeloMotion.shortTween(reduceMotion)) + shrinkVertically(VeloMotion.shortTween(reduceMotion))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(premiumPalette.onPrimary.copy(alpha = 0.10f))
                        .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                ) {
                    Text(
                        text = if (isArabic) {
                            "أسبوعي 19 • شهري 49 • سنوي 299 • مدى الحياة 599 جنيه"
                        } else {
                            "Weekly 19 • Monthly 49 • Yearly 299 • Lifetime 599 EGP"
                        },
                        style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.SemiBold),
                        color = premiumPalette.onPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(VeloRadii.md))
                                .background(premiumPalette.onPrimary)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    role = Role.Button,
                                    onClick = onOpenPaywall
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("settings_premium_open_paywall_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (entitlement.isProActive) {
                                    if (isArabic) "إدارة المميزات / الكود" else "Manage / Redeem Code"
                                } else {
                                    if (isArabic) "عرض الخطط وتفعيل" else "View Plans & Unlock"
                                },
                                style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                                color = premiumPalette.gradientStart,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Subtle small peek strip when closed (matches reference screenshot 1000254479)
        if (!expanded) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .height(10.dp)
                    .clip(RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp))
                    .background(premiumPalette.soft(colors.isDark).copy(alpha = 0.72f))
                    .border(
                        width = 0.5.dp,
                        color = premiumPalette.primary.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp)
                    )
            )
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
    val interaction = remember { MutableInteractionSource() }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "group_chevron"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(VeloRadii.lg))
            .background(colors.surface)
            .border(
                width = 1.dp,
                color = if (expanded) palette.primary.copy(alpha = 0.40f) else colors.hairline.copy(alpha = 0.72f),
                shape = RoundedCornerShape(VeloRadii.lg)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .veloPressScale(interaction, pressedScale = 0.985f)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClick = onToggle
                )
                .padding(horizontal = VeloSpacing.md, vertical = 12.dp)
                .then(if (headerTag != null) Modifier.testTag(headerTag) else Modifier),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.gradient()),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!liveValue.isNullOrBlank()) {
                    Text(
                        text = liveValue,
                        style = VeloDS.type.caption,
                        color = palette.labelColor(colors.isDark),
                        maxLines = 1,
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
            enter = fadeIn(VeloMotion.shortTween(reduceMotion)) + expandVertically(VeloMotion.shortTween(reduceMotion)),
            exit = fadeOut(VeloMotion.shortTween(reduceMotion)) + shrinkVertically(VeloMotion.shortTween(reduceMotion))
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
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = VeloDS.type.body.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!liveValue.isNullOrBlank()) {
                Text(
                    text = liveValue,
                    style = VeloDS.type.caption,
                    color = colors.textSecondary,
                    maxLines = 1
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
                text = if (isArabic) "لون شعار وأيقونة Velo" else "Velo Logo & Icon Color",
                style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary
            )
            VeloInfoIconButton(
                title = if (isArabic) "لون الشعار والأيقونة" else "Logo & Icon Color",
                benefit = if (isArabic) {
                    "يغيّر لون الشعار داخل التطبيق وأيقونة Velo على الشاشة الرئيسية بين التركواز والذهبي."
                } else {
                    "Switches Velo's in-app logo and home screen launcher icon between Turquoise and Gold."
                },
                risk = if (isArabic) {
                    "الأيقونة على الشاشة الرئيسية تكون ذهبية ثابتة (أنظمة Android لا تدعم اللمعان المتحرك خارج التطبيق). قد تتحدث خلال ثوانٍ."
                } else {
                    "On Android home screens, the Gold icon is rich static gold (animated shine runs in-app only). Launcher refresh may take a moment."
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
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .heightIn(min = 56.dp)
            .veloPressScale(interaction)
            .clip(RoundedCornerShape(VeloRadii.md))
            .background(if (selected) accentColor.copy(alpha = 0.14f) else colors.surface)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) accentColor else colors.hairline.copy(alpha = 0.7f),
                shape = RoundedCornerShape(VeloRadii.md)
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VeloLogo(size = 34.dp, isGold = isGold)
        Text(
            text = label,
            style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
            color = if (selected) accentColor else colors.textPrimary,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        if (locked) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = VeloDS.sections.premium.labelColor(colors.isDark),
                modifier = Modifier.size(16.dp)
            )
        } else if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp)
            )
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
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .veloPressScale(interaction)
            .clip(RoundedCornerShape(VeloRadii.md))
            .background(colors.surfaceLow)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(19.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = VeloDS.type.body.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!liveValue.isNullOrBlank()) {
                Text(
                    text = liveValue,
                    style = VeloDS.type.caption,
                    color = colors.textSecondary,
                    maxLines = 1,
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
    val interaction = remember { MutableInteractionSource() }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "nested_adv_chevron"
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(VeloRadii.md))
            .background(colors.surfaceHigh.copy(alpha = 0.55f))
            .border(0.75.dp, accentColor.copy(alpha = 0.25f), RoundedCornerShape(VeloRadii.md))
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
                    onClick = onToggle
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isArabic) "خيارات متقدمة" else "Advanced",
                style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                color = accentColor
            )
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
            enter = fadeIn(VeloMotion.shortTween(reduceMotion)) + expandVertically(VeloMotion.shortTween(reduceMotion)),
            exit = fadeOut(VeloMotion.shortTween(reduceMotion)) + shrinkVertically(VeloMotion.shortTween(reduceMotion))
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
