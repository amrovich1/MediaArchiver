package com.mediaarchiver.ui.designsystem

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun VeloIconAction(
    label: String,
    icon: ImageVector? = null,
    glyph: String? = null,
    selected: Boolean = false,
    accentColor: Color? = null,
    badgeCount: Int = 0,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val accent = accentColor ?: colors.accent
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val lip = 3.dp
    val pressOffsetY by animateDpAsState(
        targetValue = if (pressed && !reduceMotion) lip else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "icon_action_press_y"
    )
    val lipColor = if (selected) {
        veloLipColor(accent, colors.isDark)
    } else if (colors.isDark) {
        lerp(colors.hairline, Color.Black, 0.38f)
    } else {
        lerp(colors.hairline, Color(0xFF94A3B8), 0.35f)
    }
    val tileShape = RoundedCornerShape(15.dp)

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 68.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button
            ) {
                haptics.tap()
                onClick()
            }
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                modifier = Modifier
                    .size(width = 46.dp, height = 46.dp + lip)
                    .clip(tileShape)
                    .background(lipColor)
                    .padding(bottom = lip)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .offset(y = pressOffsetY)
                        .clip(tileShape)
                        .background(if (selected) accent else colors.surfaceHigh)
                        .border(
                            width = 1.5.dp,
                            color = if (selected) accent else colors.hairline,
                            shape = tileShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (icon != null) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = if (selected) Color.White else accent,
                            modifier = Modifier.size(22.dp)
                        )
                    } else {
                        Text(
                            text = glyph ?: "",
                            style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold),
                            color = if (selected) Color.White else accent,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                    }
                }
            }
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.danger)
                        .border(1.5.dp, colors.surface, CircleShape)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = badgeCount.toString(),
                        style = VeloDS.type.monoTabular.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = label,
            style = VeloDS.type.caption.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
            color = if (selected) accent else colors.textSecondary,
            maxLines = 2,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Compact 3D Mimo/Duolingo squircle icon button with 48.dp touch target, tactile press lip,
 * top highlight when filled, and optional gentle idle float.
 */
@Composable
fun VeloIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
    tintedFilled: Boolean = false,
    enabled: Boolean = true,
    idleFloat: Boolean = false,
    visualSize: Dp = 38.dp,
    iconSize: Dp = 20.dp
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val lipHeight = if (enabled) 2.5.dp else 0.dp
    val offsetY by animateDpAsState(
        targetValue = if (pressed && enabled && !reduceMotion) lipHeight else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "velo_icon_btn_y"
    )
    val baseAccent = accentColor ?: colors.textSecondary
    val faceColor = when {
        !enabled -> colors.surfaceLow
        tintedFilled -> baseAccent
        else -> colors.surfaceHigh
    }
    val lipColor = when {
        !enabled -> Color.Transparent
        tintedFilled -> veloLipColor(baseAccent, isDark = false)
        colors.isDark -> lerp(colors.hairline, Color.Black, 0.38f)
        else -> lerp(colors.hairline, Color(0xFF94A3B8), 0.35f)
    }
    val borderColor = when {
        !enabled -> colors.hairline.copy(alpha = 0.5f)
        tintedFilled -> veloLipColor(baseAccent, isDark = false).copy(alpha = 0.25f)
        accentColor != null -> accentColor.copy(alpha = if (colors.isDark) 0.52f else 0.38f)
        else -> colors.hairline
    }
    val iconTint = when {
        !enabled -> colors.textMuted
        tintedFilled -> Color.White
        accentColor != null -> accentColor
        else -> colors.textPrimary
    }
    val shape = RoundedCornerShape(12.dp)

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .veloPressScale(source, enabled = enabled, pressedScale = 0.93f)
            .clickable(
                enabled = enabled,
                interactionSource = source,
                indication = null,
                role = Role.Button
            ) {
                haptics.tap()
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = visualSize, height = visualSize + lipHeight)
                .clip(shape)
                .background(lipColor)
                .padding(bottom = lipHeight),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset(y = offsetY)
                    .clip(shape)
                    .background(faceColor)
                    .then(
                        if (enabled) {
                            Modifier.drawWithContent {
                                drawContent()
                                drawRoundRect(
                                    color = Color.White.copy(
                                        alpha = when {
                                            tintedFilled -> 0.24f
                                            colors.isDark -> 0.08f
                                            else -> 0.42f
                                        }
                                    ),
                                    topLeft = Offset(size.width * 0.12f, 2.dp.toPx()),
                                    size = Size(size.width * 0.76f, 2.2.dp.toPx()),
                                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                                )
                            }
                        } else Modifier
                    )
                    .border(1.3.dp, borderColor, shape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = iconTint,
                    modifier = Modifier
                        .size(iconSize)
                        .then(
                            if (idleFloat && enabled && !pressed) {
                                Modifier.veloIdleFloat(amplitudeDp = 1.2f, periodMs = 2800)
                            } else Modifier
                        )
                )
            }
        }
    }
}

/**
 * Shared 3D Grid/List layout toggle button used identically in Library and Tools.
 * Uses the same Grid/List icons, 3D squircle surface, bottom lip, bouncy press,
 * gentle idle motion, and accessible state description indicating the active mode.
 */
@Composable
fun VeloLayoutToggleButton(
    isGrid: Boolean,
    onToggle: () -> Unit,
    accentColor: Color,
    isArabic: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val lipHeight = 3.dp
    val offsetY by animateDpAsState(
        targetValue = if (pressed && !reduceMotion) lipHeight else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "velo_layout_toggle_y"
    )
    val shape = RoundedCornerShape(13.dp)
    val filled = isGrid
    val faceColor = if (filled) accentColor else colors.surface
    val lipColor = if (filled) {
        veloLipColor(accentColor, isDark = false)
    } else if (colors.isDark) {
        lerp(colors.hairline, Color.Black, 0.38f)
    } else {
        lerp(colors.hairline, Color(0xFF94A3B8), 0.36f)
    }
    val borderColor = if (filled) {
        veloLipColor(accentColor, isDark = false).copy(alpha = 0.25f)
    } else {
        accentColor.copy(alpha = if (colors.isDark) 0.56f else 0.44f)
    }
    val iconTint = if (filled) Color.White else accentColor
    val currentStateText = if (isGrid) {
        if (isArabic) "العرض الحالي: مربعات" else "Current view: Grid"
    } else {
        if (isArabic) "العرض الحالي: قائمة" else "Current view: List"
    }
    val switchActionText = if (isGrid) {
        if (isArabic) "التبديل إلى عرض القائمة" else "Switch to list view"
    } else {
        if (isArabic) "التبديل إلى عرض المربعات" else "Switch to grid view"
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .semantics {
                contentDescription = switchActionText
                stateDescription = currentStateText
            }
            .veloPressScale(source, pressedScale = 0.93f)
            .clickable(
                interactionSource = source,
                indication = null,
                role = Role.Switch
            ) {
                haptics.tap()
                onToggle()
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 42.dp, height = 42.dp + lipHeight)
                .clip(shape)
                .background(lipColor)
                .padding(bottom = lipHeight),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset(y = offsetY)
                    .clip(shape)
                    .background(faceColor)
                    .then(
                        if (filled) {
                            Modifier.drawWithContent {
                                drawContent()
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.22f),
                                    topLeft = Offset(size.width * 0.14f, 2.2.dp.toPx()),
                                    size = Size(size.width * 0.72f, 2.4.dp.toPx()),
                                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                                )
                            }
                        } else Modifier
                    )
                    .border(1.5.dp, borderColor, shape),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = isGrid,
                    transitionSpec = {
                        if (reduceMotion) {
                            fadeIn(VeloMotion.shortTween(true)) togetherWith fadeOut(VeloMotion.shortTween(true))
                        } else {
                            (fadeIn(VeloMotion.shortTween(false)) + scaleIn(
                                initialScale = 0.78f,
                                animationSpec = VeloMotion.bouncySpring(false)
                            )) togetherWith (fadeOut(VeloMotion.shortTween(false)) + scaleOut(targetScale = 0.78f))
                        }
                    },
                    label = "layout_toggle_icon"
                ) { gridMode ->
                    Icon(
                        imageVector = if (gridMode) VeloIcons.ListView else VeloIcons.GridView,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier
                            .size(21.dp)
                            .then(
                                if (!pressed) {
                                    Modifier.veloIdleFloat(amplitudeDp = 1.1f, periodMs = 2900)
                                } else Modifier
                            )
                    )
                }
            }
        }
    }
}

/**
 * Shared 3D Mimo/Duolingo colorful gradient icon badge with darker bottom lip,
 * subtle top specular highlight, and gentle permanent idle float.
 */
@Composable
fun VeloSectionIconBadge(
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    iconSize: Dp = 22.dp,
    cornerRadius: Dp = 13.dp,
    idleFloat: Boolean = true,
    idlePhaseSeed: String = ""
) {
    val gradStart = remember(color) { lerp(color, Color.Black, 0.12f) }
    val gradEnd = remember(color) { lerp(color, Color.White, 0.16f) }
    val lipHeight = 3.dp
    val phaseMs = remember(idlePhaseSeed) { (idlePhaseSeed.hashCode() and 0x7fffffff) % 1800 }
    val faceShape = RoundedCornerShape(cornerRadius)
    val outerShape = RoundedCornerShape(cornerRadius + 1.dp)

    Box(
        modifier = modifier
            .then(
                if (idleFloat) {
                    Modifier.veloIdleFloat(amplitudeDp = 1.3f, periodMs = 3200, phaseMs = phaseMs)
                } else Modifier
            )
            .size(width = size, height = size + lipHeight)
            .clip(outerShape)
            .background(veloLipColor(color, isDark = false))
            .padding(bottom = lipHeight),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(faceShape)
                .background(Brush.linearGradient(listOf(gradStart, gradEnd)))
                .drawWithContent {
                    drawContent()
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.24f),
                        topLeft = Offset(this.size.width * 0.14f, 2.dp.toPx()),
                        size = Size(this.size.width * 0.72f, 2.2.dp.toPx()),
                        cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                    )
                }
                .border(1.dp, Color.White.copy(alpha = 0.22f), faceShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}


