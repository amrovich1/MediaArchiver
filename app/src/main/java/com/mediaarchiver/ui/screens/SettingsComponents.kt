package com.mediaarchiver.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mediaarchiver.R
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIconButton
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloInfoIconButton
import com.mediaarchiver.ui.designsystem.VeloMotion
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSectionIconBadge
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloToggle
import com.mediaarchiver.ui.designsystem.rememberVeloHaptics
import com.mediaarchiver.ui.designsystem.veloPressScale
import com.mediaarchiver.ui.theme.str

@Composable
internal fun SettingsCategoryCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    sectionTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    VeloBentoCard(
        tone = VeloCardTone.Default,
        contentPadding = PaddingValues(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
        borderWidth = 1.65.dp,
        glowIntensity = 1.25f,
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag(sectionTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
        ) {
            VeloSectionIconBadge(
                icon = icon,
                color = colors.accent,
                size = 42.dp,
                iconSize = 21.dp,
                cornerRadius = VeloRadii.md,
                idlePhaseSeed = title
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    style = VeloDS.type.title,
                    color = colors.textPrimary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = VeloDS.type.caption,
                    color = colors.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = VeloIcons.ChevronRight,
                contentDescription = str(R.string.settings_subpage_tap_hint),
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
internal fun SettingsSubPageHeader(
    title: String,
    onBack: () -> Unit,
    onReset: (() -> Unit)? = null,
    resetTag: String? = null
) {
    val colors = VeloDS.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.sm),
            modifier = Modifier.weight(1f)
        ) {
            VeloIconButton(
                icon = VeloIcons.Back,
                contentDescription = str(R.string.onboarding_back),
                onClick = onBack,
                visualSize = 42.dp,
                iconSize = 20.dp,
                modifier = Modifier.testTag("settings_subpage_back")
            )
            Text(
                text = title,
                style = VeloDS.type.headline,
                color = colors.textPrimary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onReset != null) {
            VeloIconButton(
                icon = VeloIcons.Reset,
                contentDescription = str(R.string.settings_reset_section),
                onClick = onReset,
                visualSize = 42.dp,
                iconSize = 18.dp,
                modifier = if (resetTag != null) Modifier.testTag(resetTag) else Modifier
            )
        }
    }
}

@Composable
internal fun SettingsItemCard(
    modifier: Modifier = Modifier,
    tone: VeloCardTone = VeloCardTone.Default,
    content: @Composable ColumnScope.() -> Unit
) {
    VeloBentoCard(
        tone = tone,
        borderWidth = 1.65.dp,
        glowIntensity = 1.25f,
        modifier = modifier.fillMaxWidth(),
        content = content
    )
}

@Composable
internal fun SettingsBentoSection(
    title: String,
    subtitle: String,
    icon: ImageVector,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    sectionTag: String,
    onReset: (() -> Unit)? = null,
    resetTag: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val headerInteraction = remember { MutableInteractionSource() }
    val chevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = VeloMotion.interactiveSpring(reduceMotion),
        label = "bento_section_chevron"
    )

    VeloBentoCard(
        tone = VeloCardTone.Default,
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .veloPressScale(headerInteraction, pressedScale = 0.985f)
                .clickable(
                    interactionSource = headerInteraction,
                    indication = null,
                    role = androidx.compose.ui.semantics.Role.Button
                ) {
                    haptics.tick()
                    onToggleExpand()
                }
                .padding(horizontal = VeloSpacing.md, vertical = 10.dp)
                .testTag(sectionTag),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
        ) {
            VeloSectionIconBadge(
                icon = icon,
                color = colors.accent,
                size = 40.dp,
                iconSize = 20.dp,
                cornerRadius = VeloRadii.md,
                idlePhaseSeed = title
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    style = VeloDS.type.title,
                    color = colors.textPrimary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = VeloDS.type.caption,
                    color = colors.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (expanded && onReset != null) {
                VeloIconButton(
                    icon = VeloIcons.Reset,
                    contentDescription = str(R.string.settings_reset_section),
                    onClick = onReset,
                    visualSize = 36.dp,
                    iconSize = 18.dp,
                    modifier = if (resetTag != null) Modifier.testTag(resetTag) else Modifier
                )
            }

            Icon(
                imageVector = VeloIcons.ExpandMore,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.graphicsLayer { rotationZ = chevronRot }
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
                    .padding(
                        start = VeloSpacing.md,
                        end = VeloSpacing.md,
                        bottom = VeloSpacing.sm
                    ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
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

@Composable
internal fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    enabled: Boolean = true
) {
    val colors = VeloDS.colors
    val haptics = rememberVeloHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(VeloRadii.md))
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = androidx.compose.ui.semantics.Role.Switch
            ) {
                if (!checked) haptics.confirm() else haptics.tick()
                onCheckedChange(!checked)
            }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = VeloDS.type.body.copy(fontWeight = FontWeight.Medium),
            color = if (enabled) colors.textPrimary else colors.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        if (subtitle.isNotBlank()) {
            VeloInfoIconButton(
                title = title,
                benefit = subtitle,
                isArabic = title.any { it in '\u0600'..'\u06FF' }
            )
        }
        VeloToggle(
            checked = checked,
            onCheckedChange = onCheckedChange,
            contentDesc = title,
            enabled = enabled,
            modifier = Modifier.testTag(testTag)
        )
    }
}

/**
 * Live miniature preview card showcasing the active Velo theme, Soft Teal accent,
 * tabular numbers, and card depth directly inside Appearance settings.
 */
@Composable
internal fun SettingsLiveThemePreview(
    themeLabel: String,
    languageLabel: String,
    themeMode: com.mediaarchiver.data.prefs.ThemeMode? = null
) {
    val colors = when (themeMode) {
        com.mediaarchiver.data.prefs.ThemeMode.LIGHT -> com.mediaarchiver.ui.designsystem.VeloWarmLightTokens
        com.mediaarchiver.data.prefs.ThemeMode.AMOLED -> com.mediaarchiver.ui.designsystem.VeloAmoledTokens
        com.mediaarchiver.data.prefs.ThemeMode.SOFT_DARK -> com.mediaarchiver.ui.designsystem.VeloSoftDarkTokens
        else -> VeloDS.colors
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(VeloRadii.md))
            .background(colors.background)
            .border(0.75.dp, colors.hairline.copy(alpha = 0.8f), RoundedCornerShape(VeloRadii.md))
            .padding(VeloSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = str(R.string.settings_live_preview),
                style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(VeloRadii.pill))
                        .background(colors.surfaceHigh)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = languageLabel,
                        style = VeloDS.type.caption,
                        color = colors.textSecondary
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(VeloRadii.pill))
                        .background(colors.accentSoft)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = themeLabel,
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.accent
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(VeloRadii.sm))
                .background(colors.surface)
                .border(0.5.dp, colors.hairline.copy(alpha = 0.5f), RoundedCornerShape(VeloRadii.sm))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = VeloIcons.Video,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Column {
                        Text(
                            text = str(R.string.settings_preview_sample_title),
                            style = VeloDS.type.title.copy(fontSize = 14.5.sp, lineHeight = 20.sp),
                            color = colors.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "1080p • 42.6 MB",
                            style = VeloDS.type.monoTabular,
                            color = colors.textSecondary
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(VeloRadii.pill))
                        .background(colors.accent)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "72%",
                        style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.Bold),
                        color = colors.onAccent
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(VeloRadii.pill))
                    .background(colors.surfaceHighest)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(VeloRadii.pill))
                        .background(colors.accent)
                )
            }
        }
    }
}

@Composable
internal fun SettingsKeyValueRow(
    label: String,
    value: String,
    highlightValue: Boolean = false
) {
    val colors = VeloDS.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = VeloDS.type.body,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.width(VeloSpacing.sm))
        Text(
            text = value,
            style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.SemiBold),
            color = if (highlightValue) colors.accent else colors.textPrimary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}
