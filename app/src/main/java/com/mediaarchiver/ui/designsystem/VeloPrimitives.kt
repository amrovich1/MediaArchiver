package com.mediaarchiver.ui.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class VeloCardTone {
    Low,
    Default,
    Elevated
}

/**
 * Calm rotating glowing neon border that glides smoothly around rounded cards.
 */
fun Modifier.veloNeonBorder(
    cornerRadius: Dp = VeloRadii.lg,
    glowColor: Color? = null,
    borderWidth: Dp = 1.15.dp,
    glowIntensity: Float = 1f
): Modifier = composed {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val primary = glowColor ?: colors.accent
    val secondary = remember(primary, colors.isDark) {
        lerp(primary, Color.White, if (colors.isDark) 0.48f else 0.25f)
    }

    val angle = if (reduceMotion) {
        35f
    } else {
        val infinite = rememberInfiniteTransition(label = "velo_neon_border")
        val animated by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 8200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "neon_angle"
        )
        animated
    }

    val darkBoost = if (colors.isDark) 1.15f else 0.85f
    val alphaScale = glowIntensity.coerceIn(0.25f, 1.8f) * darkBoost

    this.drawWithContent {
        drawContent()
        val radiusPx = cornerRadius.toPx()
        val crispStrokePx = borderWidth.toPx()
        val haloStrokePx = (borderWidth * 3.1f).toPx()
        val rad = Math.toRadians(angle.toDouble())
        val radiusLen = maxOf(size.width, size.height) * 0.65f
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val dx = (cos(rad) * radiusLen).toFloat()
        val dy = (sin(rad) * radiusLen).toFloat()
        val start = Offset(cx - dx, cy - dy)
        val end = Offset(cx + dx, cy + dy)

        val baseRim = lerp(
            colors.hairline.copy(alpha = if (colors.isDark) 0.40f else 0.45f),
            primary.copy(alpha = 0.34f * alphaScale.coerceAtMost(1.2f)),
            0.45f
        )

        val haloBrush = Brush.linearGradient(
            colorStops = arrayOf(
                0.00f to primary.copy(alpha = (0.06f * alphaScale).coerceAtMost(0.25f)),
                0.24f to primary.copy(alpha = (0.16f * alphaScale).coerceAtMost(0.45f)),
                0.45f to primary.copy(alpha = (0.36f * alphaScale).coerceAtMost(0.65f)),
                0.50f to secondary.copy(alpha = (0.48f * alphaScale).coerceAtMost(0.75f)),
                0.55f to primary.copy(alpha = (0.36f * alphaScale).coerceAtMost(0.65f)),
                0.76f to primary.copy(alpha = (0.16f * alphaScale).coerceAtMost(0.45f)),
                1.00f to primary.copy(alpha = (0.06f * alphaScale).coerceAtMost(0.25f))
            ),
            start = start,
            end = end
        )
        drawRoundRect(
            brush = haloBrush,
            cornerRadius = CornerRadius(radiusPx, radiusPx),
            style = Stroke(width = haloStrokePx)
        )

        val crispBrush = Brush.linearGradient(
            colorStops = arrayOf(
                0.00f to baseRim,
                0.22f to primary.copy(alpha = (0.36f * alphaScale).coerceAtMost(0.85f)),
                0.43f to primary.copy(alpha = (0.85f * alphaScale).coerceAtMost(1f)),
                0.50f to secondary.copy(alpha = (0.98f * alphaScale).coerceAtMost(1f)),
                0.57f to primary.copy(alpha = (0.85f * alphaScale).coerceAtMost(1f)),
                0.78f to primary.copy(alpha = (0.36f * alphaScale).coerceAtMost(0.85f)),
                1.00f to baseRim
            ),
            start = start,
            end = end
        )
        drawRoundRect(
            brush = crispBrush,
            cornerRadius = CornerRadius(radiusPx, radiusPx),
            style = Stroke(width = crispStrokePx)
        )
    }
}

/**
 * Bento surface container with tonal elevation and calm rotating glowing neon edge.
 */
@Composable
fun VeloBentoCard(
    modifier: Modifier = Modifier,
    tone: VeloCardTone = VeloCardTone.Default,
    cornerRadius: Dp = VeloRadii.lg,
    contentPadding: PaddingValues = PaddingValues(VeloSpacing.md),
    neonBorder: Boolean = false,
    neonColor: Color? = null,
    borderWidth: Dp = 1.15.dp,
    glowIntensity: Float? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val shape = RoundedCornerShape(cornerRadius)
    val bg = when (tone) {
        VeloCardTone.Low -> colors.surfaceLow
        VeloCardTone.Default -> colors.surface
        VeloCardTone.Elevated -> colors.surfaceHigh
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val lipHeight = if (onClick != null || tone == VeloCardTone.Elevated) 3.dp else 2.dp
    val pressOffsetY by animateDpAsState(
        targetValue = if (onClick != null && pressed && !reduceMotion) lipHeight else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "bento_press_y"
    )
    val rimColor = if (neonColor != null) {
        veloLipColor(neonColor, colors.isDark).copy(alpha = 0.7f)
    } else if (colors.isDark) {
        lerp(colors.hairline, Color.Black, 0.45f)
    } else {
        lerp(colors.hairline, Color(0xFF94A3B8), 0.35f)
    }
    val borderColor = if (neonColor != null) neonColor.copy(alpha = 0.45f) else colors.hairline
    val resolvedGlow = glowIntensity ?: when (tone) {
        VeloCardTone.Low -> 0.65f
        VeloCardTone.Default -> 0.90f
        VeloCardTone.Elevated -> 1.10f
    }

    // Zero-negative-offset tactile 3D lip container: face stays flush at y=0 and drops inside bounds on press
    Box(
        modifier = modifier
            .then(
                if (onClick != null) {
                    Modifier.veloPressScale(interactionSource, pressedScale = 0.985f)
                } else Modifier
            )
            .clip(shape)
            .background(rimColor)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            haptics.tap()
                            onClick()
                        }
                    )
                } else Modifier
            )
            .padding(bottom = lipHeight)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = pressOffsetY)
                .clip(shape)
                .background(bg)
                .then(
                    if (onClick != null || tone == VeloCardTone.Elevated) {
                        Modifier.drawWithContent {
                            drawContent()
                            drawRoundRect(
                                color = Color.White.copy(alpha = if (colors.isDark) 0.06f else 0.35f),
                                topLeft = Offset(size.width * 0.05f, 2.dp.toPx()),
                                size = Size(size.width * 0.90f, 2.dp.toPx()),
                                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                            )
                        }
                    } else Modifier
                )
                .then(
                    if (neonBorder) {
                        Modifier.veloNeonBorder(
                            cornerRadius = cornerRadius,
                            glowColor = neonColor,
                            borderWidth = borderWidth,
                            glowIntensity = resolvedGlow
                        )
                    } else {
                        Modifier.border(1.5.dp, borderColor, shape)
                    }
                )
                .padding(contentPadding),
            content = content
        )
    }
}

/**
 * Collapsible Bento widget that defaults to collapsed (false) with a calm rotating neon border.
 */
@Composable
fun VeloCollapsibleCard(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    defaultExpanded: Boolean = false,
    expandedState: Boolean? = null,
    onExpandedChange: ((Boolean) -> Unit)? = null,
    tone: VeloCardTone = VeloCardTone.Default,
    headerTag: String? = null,
    trailingHeaderContent: @Composable (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    var internalExpanded by rememberSaveable { mutableStateOf(defaultExpanded) }
    val isExpanded = expandedState ?: internalExpanded
    val toggle: () -> Unit = {
        haptics.tick()
        val next = !isExpanded
        if (onExpandedChange != null) onExpandedChange(next)
        else internalExpanded = next
    }
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = VeloMotion.interactiveSpring(reduceMotion),
        label = "collapsible_chevron"
    )

    VeloBentoCard(
        tone = tone,
        contentPadding = PaddingValues(0.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        val headerInteraction = remember { MutableInteractionSource() }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .veloPressScale(headerInteraction, pressedScale = 0.985f)
                .clickable(
                    interactionSource = headerInteraction,
                    indication = null,
                    onClick = toggle
                )
                .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm)
                .then(if (!headerTag.isNullOrBlank()) Modifier.testTag(headerTag) else Modifier),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
        ) {
            if (leadingIcon != null) {
                VeloSectionIconBadge(
                    icon = leadingIcon,
                    color = colors.accent,
                    size = 38.dp,
                    iconSize = 19.dp,
                    cornerRadius = 11.dp
                )
            }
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
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = VeloDS.type.caption,
                        color = if (isExpanded) colors.accent else colors.textSecondary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (trailingHeaderContent != null) {
                trailingHeaderContent()
            }
            Icon(
                imageVector = VeloIcons.ExpandMore,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.graphicsLayer { rotationZ = chevronRotation }
            )
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = VeloMotion.accordionEnter(reduceMotion),
            exit = VeloMotion.accordionExit(reduceMotion)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = VeloSpacing.md,
                        end = VeloSpacing.md,
                        bottom = VeloSpacing.md
                    ),
                verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.75.dp)
                        .background(colors.hairline.copy(alpha = 0.65f))
                )
                content()
            }
        }
    }
}

enum class VeloButtonVariant {
    Primary,
    Secondary,
    Ghost,
    Destructive
}

@Composable
fun VeloButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: VeloButtonVariant = VeloButtonVariant.Primary,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    fillWidth: Boolean = false,
    compact: Boolean = false,
    accentColor: Color? = null
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val btnShape = RoundedCornerShape(16.dp)
    val lipHeight = if (!enabled || variant == VeloButtonVariant.Ghost) 0.dp else if (compact) 3.dp else 4.dp
    val pressOffsetY by animateDpAsState(
        targetValue = if (pressed && enabled && !loading && !reduceMotion) lipHeight else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "velo_btn_y"
    )

    val containerColor = when (variant) {
        VeloButtonVariant.Primary -> if (enabled) (accentColor ?: colors.accent) else colors.surfaceHigh.copy(alpha = 0.65f)
        VeloButtonVariant.Secondary -> if (enabled) colors.surface else colors.surfaceLow
        VeloButtonVariant.Ghost -> Color.Transparent
        VeloButtonVariant.Destructive -> if (enabled) colors.dangerSoft else colors.surfaceLow
    }
    val lipColor = when (variant) {
        VeloButtonVariant.Primary -> veloLipColor(accentColor ?: colors.accent, isDark = false)
        VeloButtonVariant.Secondary -> if (colors.isDark) lerp(colors.hairline, Color.Black, 0.35f) else lerp(colors.hairline, Color(0xFF94A3B8), 0.38f)
        VeloButtonVariant.Ghost -> Color.Transparent
        VeloButtonVariant.Destructive -> colors.danger.copy(alpha = 0.55f)
    }
    val resolvedPrimaryAccent = accentColor ?: colors.accent
    val primaryContentColor = if (resolvedPrimaryAccent.luminance() > 0.36f && resolvedPrimaryAccent.red > 0.7f && resolvedPrimaryAccent.green > 0.48f) {
        VeloDS.sections.premium.onPrimary
    } else if (resolvedPrimaryAccent.luminance() > 0.6f) {
        Color(0xFF0F172A)
    } else {
        colors.onAccent
    }
    val contentColor = when (variant) {
        VeloButtonVariant.Primary -> if (enabled) primaryContentColor else colors.textMuted
        VeloButtonVariant.Secondary -> if (enabled) colors.textPrimary else colors.textMuted
        VeloButtonVariant.Ghost -> if (enabled) (accentColor ?: colors.accent) else colors.textMuted
        VeloButtonVariant.Destructive -> if (enabled) colors.danger else colors.textMuted
    }
    val borderModifier = when (variant) {
        VeloButtonVariant.Primary -> Modifier
        VeloButtonVariant.Secondary -> Modifier.border(1.5.dp, colors.hairline, btnShape)
        VeloButtonVariant.Ghost -> Modifier.border(1.5.dp, colors.hairline, btnShape)
        VeloButtonVariant.Destructive -> Modifier.border(1.5.dp, colors.danger.copy(alpha = 0.38f), btnShape)
    }

    // Single unified 3D surface: propagateMinConstraints = true guarantees lip and glossy face
    // ALWAYS share the exact same width & height (fixes double-background bug across rows & dialogs).
    Box(
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .minimumInteractiveComponentSize()
            .veloIdleBreath(
                enabled = variant == VeloButtonVariant.Primary && enabled && !loading && !pressed,
                amplitude = 0.012f,
                periodMs = 3000
            )
            .clip(btnShape)
            .background(if (lipHeight > 0.dp) lipColor else Color.Transparent)
            .clickable(
                enabled = enabled && !loading,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    if (variant == VeloButtonVariant.Destructive) haptics.destructive() else haptics.tap()
                    onClick()
                }
            )
            .padding(bottom = lipHeight),
        contentAlignment = Alignment.Center,
        propagateMinConstraints = true
    ) {
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = if (compact) 42.dp else 48.dp)
                .offset(y = pressOffsetY)
                .clip(btnShape)
                .background(containerColor)
                .then(
                    if (enabled && variant != VeloButtonVariant.Ghost) {
                        val sheenAlpha = when (variant) {
                            VeloButtonVariant.Primary -> 0.22f
                            VeloButtonVariant.Destructive -> if (colors.isDark) 0.10f else 0.35f
                            VeloButtonVariant.Secondary -> if (colors.isDark) 0.07f else 0.45f
                            VeloButtonVariant.Ghost -> 0f
                        }
                        Modifier.drawWithContent {
                            drawContent()
                            // Crisp Duolingo-like top specular sheen matching exact button width
                            drawRoundRect(
                                color = Color.White.copy(alpha = sheenAlpha),
                                topLeft = Offset(size.width * 0.05f, 2.5.dp.toPx()),
                                size = Size(size.width * 0.90f, 3.dp.toPx()),
                                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                            )
                        }
                    } else Modifier
                )
                .then(borderModifier)
                .padding(horizontal = if (compact) 16.dp else VeloSpacing.md, vertical = if (compact) 8.dp else VeloSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (loading) {
                VeloCircularProgress(size = 18.dp, color = contentColor)
                Spacer(modifier = Modifier.width(VeloSpacing.xs))
            } else if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(VeloSpacing.xs))
            }
            Text(
                text = text,
                style = VeloDS.type.body.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compact) 13.5.sp else VeloDS.type.body.fontSize,
                    lineHeight = if (compact) 19.sp else VeloDS.type.body.lineHeight
                ),
                color = contentColor,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun VeloChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    numeric: Boolean = false,
    accentColor: Color? = null
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val chipAccent = accentColor ?: colors.accent
    val chipShape = RoundedCornerShape(VeloRadii.pill)
    val bg by animateColorAsState(
        targetValue = if (selected) chipAccent else colors.surface,
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "chip_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) veloLipColor(chipAccent, false).copy(alpha = 0.35f) else colors.hairline,
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "chip_border"
    )
    val lipColor by animateColorAsState(
        targetValue = if (selected) veloLipColor(chipAccent, false)
        else if (colors.isDark) lerp(colors.hairline, Color.Black, 0.35f)
        else lerp(colors.hairline, Color(0xFF94A3B8), 0.32f),
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "chip_lip"
    )
    val selectedTextColor = if (chipAccent.luminance() > 0.36f && chipAccent.red > 0.7f && chipAccent.green > 0.48f) {
        VeloDS.sections.premium.onPrimary
    } else if (chipAccent.luminance() > 0.6f) {
        Color(0xFF0F172A)
    } else {
        Color.White
    }
    val textColor = if (selected) selectedTextColor else colors.textSecondary
    val chipInteraction = remember { MutableInteractionSource() }
    val pressed by chipInteraction.collectIsPressedAsState()
    val lipHeight = 2.5.dp
    val pressOffsetY by animateDpAsState(
        targetValue = if (pressed && !reduceMotion) lipHeight else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "chip_press_y"
    )

    Box(
        modifier = modifier.minimumInteractiveComponentSize(),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .clip(chipShape)
                .background(lipColor)
                .semantics { this.selected = selected }
                .clickable(
                    interactionSource = chipInteraction,
                    indication = null,
                    role = Role.RadioButton
                ) {
                    haptics.tick()
                    onClick()
                }
                .padding(bottom = lipHeight),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .offset(y = pressOffsetY)
                    .clip(chipShape)
                    .background(bg)
                    .then(
                        if (selected) {
                            Modifier.drawWithContent {
                                drawContent()
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.22f),
                                    topLeft = Offset(size.width * 0.08f, 2.dp.toPx()),
                                    size = Size(size.width * 0.84f, 2.dp.toPx()),
                                    cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                                )
                            }
                        } else Modifier
                    )
                    .border(1.5.dp, borderColor, chipShape)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = textColor,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Text(
                    text = label,
                    style = if (numeric) VeloDS.type.monoTabular.copy(fontWeight = FontWeight.Bold)
                    else VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                    color = textColor,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    softWrap = true
                )
            }
        }
    }
}

@Composable
fun VeloToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDesc: String? = null
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()

    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled -> colors.surfaceLow
            checked -> Color(0xFF0F766E)
            else -> if (colors.isDark) Color(0xFF334155) else Color(0xFFCBD5E1)
        },
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "toggle_track"
    )
    val trackLip by animateColorAsState(
        targetValue = when {
            !enabled -> colors.hairline
            checked -> Color(0xFF094E49)
            else -> if (colors.isDark) Color(0xFF1E293B) else Color(0xFF94A3B8)
        },
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "toggle_lip"
    )
    val thumbOffset by animateDpAsState(
        // CenterStart + offset are both RTL-aware; bouncy spring for tactile Duolingo snap
        targetValue = if (checked) 23.dp else 3.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "toggle_thumb"
    )
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val thumbWidth by animateDpAsState(
        targetValue = if (pressed && !reduceMotion) 27.dp else 24.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "toggle_thumb_stretch"
    )
    val thumbScale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) 0.94f else 1f,
        animationSpec = VeloMotion.popSpring(reduceMotion),
        label = "toggle_thumb_scale"
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .semantics {
                if (contentDesc != null) contentDescription = contentDesc
            }
            .clickable(
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interaction,
                indication = null
            ) {
                if (!checked) haptics.confirm() else haptics.tick()
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 54.dp, height = 32.dp)
                .clip(RoundedCornerShape(VeloRadii.pill))
                .background(trackLip)
                .padding(bottom = 2.5.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(VeloRadii.pill))
                    .background(trackColor),
                contentAlignment = Alignment.CenterStart
            ) {
                // Glossy top track highlight
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 2.dp, start = 8.dp, end = 8.dp)
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(VeloRadii.pill))
                        .background(Color.White.copy(alpha = if (checked) 0.22f else 0.14f))
                )
                Box(
                    modifier = Modifier
                        .offset(x = if (pressed && checked && !reduceMotion) thumbOffset - 3.dp else thumbOffset)
                        .graphicsLayer {
                            scaleX = thumbScale
                            scaleY = thumbScale
                        }
                        .size(width = thumbWidth, height = 24.dp)
                        .clip(RoundedCornerShape(VeloRadii.pill))
                        .background(if (checked) Color(0xFF99F6E4) else Color(0xFFCBD5E1))
                        .padding(bottom = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(VeloRadii.pill))
                            .background(Color.White),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = if (checked) 8.dp else 6.dp, height = 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (!enabled) colors.hairline
                                    else if (checked) Color(0xFF0F766E)
                                    else Color(0xFF94A3B8).copy(alpha = 0.55f)
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun VeloSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    enabled: Boolean = true
) {
    val colors = VeloDS.colors
    val haptics = rememberVeloHaptics()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    var lastHapticBucket by remember { mutableStateOf(-1) }

    fun mapOffsetToValue(xPx: Float, widthPx: Float): Float {
        if (widthPx <= 0f) return value
        val rawFrac = (xPx / widthPx).coerceIn(0f, 1f)
        val norm = if (isRtl) 1f - rawFrac else rawFrac
        val rawVal = valueRange.start + norm * span
        return if (steps > 0) {
            val stepSize = span / (steps + 1)
            val idx = ((rawVal - valueRange.start) / stepSize).roundToInt()
            (valueRange.start + idx * stepSize).coerceIn(valueRange.start, valueRange.endInclusive)
        } else {
            rawVal.coerceIn(valueRange.start, valueRange.endInclusive)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .pointerInput(enabled, valueRange, steps, isRtl) {
                if (!enabled) return@pointerInput
                detectTapGestures { pos ->
                    haptics.tick()
                    onValueChange(mapOffsetToValue(pos.x, size.width.toFloat()))
                }
            }
            .pointerInput(enabled, valueRange, steps, isRtl) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val mapped = mapOffsetToValue(change.position.x, size.width.toFloat())
                    val buckets = if (steps > 0) steps + 1 else 20
                    val bucket = (((mapped - valueRange.start) / span) * buckets).roundToInt()
                    if (bucket != lastHapticBucket) {
                        lastHapticBucket = bucket
                        haptics.tick()
                    }
                    onValueChange(mapped)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
        ) {
            val trackH = 10.dp.toPx()
            val cy = size.height / 2f
            val pad = 12.dp.toPx()
            val usableW = (size.width - pad * 2).coerceAtLeast(1f)
            val thumbX = if (isRtl) pad + usableW * (1f - fraction) else pad + usableW * fraction

            val trackLipColor = if (colors.isDark) Color(0xFF172236) else Color(0xFFCBD5E1)
            val trackBg = if (colors.isDark) Color(0xFF24344F) else Color(0xFFE5EAF2)
            drawRoundRect(
                color = trackLipColor,
                topLeft = Offset(pad, cy - trackH / 2f + 1.5.dp.toPx()),
                size = Size(usableW, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
            )
            drawRoundRect(
                color = trackBg,
                topLeft = Offset(pad, cy - trackH / 2f),
                size = Size(usableW, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
            )
            val activeLeft = if (isRtl) thumbX else pad
            val activeWidth = if (isRtl) (pad + usableW - thumbX) else (thumbX - pad)
            if (activeWidth > 0f) {
                val activeColor = if (enabled) colors.accent else colors.textMuted
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(activeLeft, cy - trackH / 2f),
                    size = Size(activeWidth, trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                )
                if (activeWidth > trackH) {
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.25f),
                        topLeft = Offset(activeLeft + trackH * 0.28f, cy - trackH / 2f + trackH * 0.16f),
                        size = Size((activeWidth - trackH * 0.56f).coerceAtLeast(0f), trackH * 0.24f),
                        cornerRadius = CornerRadius(trackH * 0.2f, trackH * 0.2f)
                    )
                }
            }
            val thumbBase = if (enabled) colors.accent else colors.textMuted
            val thumbLip = veloLipColor(thumbBase, colors.isDark)
            val r = 11.dp.toPx()
            drawCircle(
                color = thumbLip,
                radius = r,
                center = Offset(thumbX, cy + 2.dp.toPx())
            )
            drawCircle(
                color = thumbBase,
                radius = r,
                center = Offset(thumbX, cy)
            )
            drawCircle(
                color = Color.White,
                radius = 4.5.dp.toPx(),
                center = Offset(thumbX, cy)
            )
        }
    }
}

/**
 * 3D Mimo/Duolingo dual-thumb range slider replacing raw Material RangeSlider.
 * Supports RTL reading direction, 48.dp minimum interactive height, and tick haptics.
 */
@Composable
fun VeloRangeSlider(
    value: ClosedFloatingPointRange<Float>,
    onValueChange: (ClosedFloatingPointRange<Float>) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    enabled: Boolean = true,
    accentColor: Color? = null
) {
    val colors = VeloDS.colors
    val haptics = rememberVeloHaptics()
    val accent = accentColor ?: colors.accent
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val startFrac = ((value.start - valueRange.start) / span).coerceIn(0f, 1f)
    val endFrac = ((value.endInclusive - valueRange.start) / span).coerceIn(startFrac, 1f)
    val latestValue by rememberUpdatedState(value)
    var activeThumb by remember { mutableStateOf<Int?>(null) } // 0 = start, 1 = end
    var lastHapticBucket by remember { mutableStateOf(-1) }

    fun mapOffsetToValue(xPx: Float, widthPx: Float): Float {
        if (widthPx <= 0f) return latestValue.start
        val padPx = 32f
        val usable = (widthPx - padPx * 2f).coerceAtLeast(1f)
        val rawFrac = ((xPx - padPx) / usable).coerceIn(0f, 1f)
        val norm = if (isRtl) 1f - rawFrac else rawFrac
        return (valueRange.start + norm * span).coerceIn(valueRange.start, valueRange.endInclusive)
    }

    val minGap = (span * 0.02f).coerceAtMost(1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .pointerInput(enabled, valueRange, isRtl) {
                if (!enabled) return@pointerInput
                detectTapGestures { pos ->
                    val mapped = mapOffsetToValue(pos.x, size.width.toFloat())
                    val current = latestValue
                    val dStart = abs(mapped - current.start)
                    val dEnd = abs(mapped - current.endInclusive)
                    haptics.tick()
                    if (dStart <= dEnd) {
                        val nextStart = mapped.coerceAtMost((current.endInclusive - minGap).coerceAtLeast(valueRange.start))
                        onValueChange(nextStart..current.endInclusive)
                    } else {
                        val nextEnd = mapped.coerceAtLeast((current.start + minGap).coerceAtMost(valueRange.endInclusive))
                        onValueChange(current.start..nextEnd)
                    }
                }
            }
            .pointerInput(enabled, valueRange, isRtl) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val mapped = mapOffsetToValue(offset.x, size.width.toFloat())
                        val current = latestValue
                        activeThumb = if (abs(mapped - current.start) <= abs(mapped - current.endInclusive)) 0 else 1
                        lastHapticBucket = -1
                    },
                    onDragEnd = { activeThumb = null },
                    onDragCancel = { activeThumb = null }
                ) { change, _ ->
                    change.consume()
                    val current = latestValue
                    val mapped = mapOffsetToValue(change.position.x, size.width.toFloat())
                    val bucket = (((mapped - valueRange.start) / span) * 24f).roundToInt()
                    if (bucket != lastHapticBucket) {
                        lastHapticBucket = bucket
                        haptics.tick()
                    }
                    when (activeThumb) {
                        0 -> {
                            val nextStart = mapped.coerceAtMost((current.endInclusive - minGap).coerceAtLeast(valueRange.start))
                            onValueChange(nextStart..current.endInclusive)
                        }
                        1 -> {
                            val nextEnd = mapped.coerceAtLeast((current.start + minGap).coerceAtMost(valueRange.endInclusive))
                            onValueChange(current.start..nextEnd)
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
        ) {
            val trackH = 10.dp.toPx()
            val cy = size.height / 2f
            val pad = 12.dp.toPx()
            val usableW = (size.width - pad * 2).coerceAtLeast(1f)
            val startX = if (isRtl) pad + usableW * (1f - startFrac) else pad + usableW * startFrac
            val endX = if (isRtl) pad + usableW * (1f - endFrac) else pad + usableW * endFrac

            val trackLipColor = if (colors.isDark) Color(0xFF172236) else Color(0xFFCBD5E1)
            val trackBg = if (colors.isDark) Color(0xFF24344F) else Color(0xFFE5EAF2)
            drawRoundRect(
                color = trackLipColor,
                topLeft = Offset(pad, cy - trackH / 2f + 1.5.dp.toPx()),
                size = Size(usableW, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
            )
            drawRoundRect(
                color = trackBg,
                topLeft = Offset(pad, cy - trackH / 2f),
                size = Size(usableW, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
            )

            val activeLeft = minOf(startX, endX)
            val activeWidth = abs(endX - startX)
            if (activeWidth > 0f) {
                val activeColor = if (enabled) accent else colors.textMuted
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(activeLeft, cy - trackH / 2f),
                    size = Size(activeWidth, trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                )
                if (activeWidth > trackH) {
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.25f),
                        topLeft = Offset(activeLeft + trackH * 0.28f, cy - trackH / 2f + trackH * 0.16f),
                        size = Size((activeWidth - trackH * 0.56f).coerceAtLeast(0f), trackH * 0.24f),
                        cornerRadius = CornerRadius(trackH * 0.2f, trackH * 0.2f)
                    )
                }
            }

            val thumbBase = if (enabled) accent else colors.textMuted
            val thumbLip = veloLipColor(thumbBase, colors.isDark)
            val r = 11.dp.toPx()
            listOf(startX, endX).forEach { tx ->
                drawCircle(
                    color = thumbLip,
                    radius = r,
                    center = Offset(tx, cy + 2.dp.toPx())
                )
                drawCircle(
                    color = thumbBase,
                    radius = r,
                    center = Offset(tx, cy)
                )
                drawCircle(
                    color = Color.White,
                    radius = 4.5.dp.toPx(),
                    center = Offset(tx, cy)
                )
            }
        }
    }
}

data class VeloSegmentItem<T>(
    val value: T,
    val label: String,
    val testTag: String = ""
)

@Composable
fun <T> VeloSegmentedControl(
    items: List<VeloSegmentItem<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val selectedIdx = items.indexOfFirst { it.value == selected }.coerceAtLeast(0)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(VeloRadii.md))
            .background(colors.surfaceLow)
            .border(1.5.dp, colors.hairline.copy(alpha = 0.85f), RoundedCornerShape(VeloRadii.md))
            .padding(4.dp)
    ) {
        val segmentW = maxWidth / items.size
        val indicatorOffset by animateDpAsState(
            targetValue = segmentW * selectedIdx, // offset is RTL-aware; do not double-mirror
            animationSpec = VeloMotion.bouncySpring(reduceMotion),
            label = "segment_indicator"
        )

        Box(modifier = Modifier.fillMaxWidth()) {
            // Raised 3D indicator exactly matching row height & optically centered
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = 0.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .width(segmentW)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(VeloRadii.sm))
                        .background(veloLipColor(colors.accent, colors.isDark).copy(alpha = 0.35f))
                        .padding(bottom = 2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(VeloRadii.sm))
                            .background(colors.surfaceHigh)
                            .border(1.5.dp, colors.accent.copy(alpha = 0.65f), RoundedCornerShape(VeloRadii.sm))
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val isSelected = item.value == selected
                    val segInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .veloPressScale(segInteraction, pressedScale = 0.95f)
                            .clip(RoundedCornerShape(VeloRadii.sm))
                            .clickable(
                                interactionSource = segInteraction,
                                indication = null,
                                role = Role.Tab
                            ) {
                                haptics.tick()
                                onSelect(item.value)
                            }
                            .then(if (item.testTag.isNotEmpty()) Modifier.testTag(item.testTag) else Modifier),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = item.label,
                            style = VeloDS.type.caption.copy(
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold
                            ),
                            color = if (isSelected) colors.accent else colors.textSecondary,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun VeloLinearProgress(
    progress: Float?,
    modifier: Modifier = Modifier,
    height: Dp = 11.dp,
    color: Color = VeloDS.colors.accent
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val fullMotion = !reduceMotion && VeloDS.motionLevel == "full"
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val animatedProgress by animateFloatAsState(
        targetValue = (progress ?: 0f).coerceIn(0f, 1f),
        animationSpec = VeloMotion.gentleSpring(reduceMotion),
        label = "linear_progress"
    )
    val shouldAnimateSweep = fullMotion && (progress == null || progress in 0.01f..0.99f)
    val phase = if (!shouldAnimateSweep) {
        0.5f
    } else {
        val infinite = rememberInfiniteTransition(label = "progress_anim")
        val sweep by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (progress == null) 1250 else 1800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "progress_sweep"
        )
        sweep
    }
    val track = if (colors.isDark) Color(0xFF24344F) else Color(0xFFE5EAF2)
    val trackLip = if (colors.isDark) Color(0xFF172236) else Color(0xFFCBD5E1)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(VeloRadii.pill))
            .background(track)
            .border(1.dp, trackLip.copy(alpha = 0.65f), RoundedCornerShape(VeloRadii.pill))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = CornerRadius(size.height / 2f, size.height / 2f)
            if (progress != null) {
                val w = (size.width * animatedProgress).coerceIn(0f, size.width)
                if (w > 0f) {
                    val left = if (isRtl) size.width - w else 0f
                    // Base chunky Duolingo-style capsule fill
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(left, 0f),
                        size = Size(w, size.height),
                        cornerRadius = radius
                    )
                    // Glossy top specular highlight band inside the capsule
                    if (w > size.height) {
                        val sheenInset = size.height * 0.28f
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.28f),
                            topLeft = Offset(left + sheenInset, size.height * 0.16f),
                            size = Size((w - sheenInset * 2f).coerceAtLeast(0f), size.height * 0.24f),
                            cornerRadius = CornerRadius(size.height * 0.2f, size.height * 0.2f)
                        )
                    }
                    // Moving candy-shine highlight during active transfers
                    if (shouldAnimateSweep && w > size.height * 1.4f) {
                        val sheenW = (w * 0.34f).coerceAtLeast(24.dp.toPx())
                        val sheenX = left + (-sheenW + (w + sheenW) * phase)
                        drawRoundRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0f),
                                    Color.White.copy(alpha = 0.34f),
                                    Color.White.copy(alpha = 0f)
                                ),
                                start = Offset(sheenX, 0f),
                                end = Offset(sheenX + sheenW, size.height)
                            ),
                            topLeft = Offset(left, 0f),
                            size = Size(w, size.height),
                            cornerRadius = radius
                        )
                    }
                }
            } else {
                val barW = size.width * 0.38f
                val startX = if (reduceMotion) size.width * 0.31f
                else -barW + (size.width + barW) * phase
                drawRoundRect(
                    color = color,
                    topLeft = Offset(startX, 0f),
                    size = Size(barW, size.height),
                    cornerRadius = radius
                )
            }
        }
    }
}

@Composable
fun VeloSegmentProgressBar(
    segmentFractions: List<Float>,
    fallbackProgress: Float?,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
    color: Color = VeloDS.colors.accent
) {
    if (segmentFractions.size <= 1) {
        VeloLinearProgress(
            progress = fallbackProgress,
            modifier = modifier,
            height = height,
            color = color
        )
        return
    }
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val neonHighlight = lerp(color, Color.White, 0.52f)
    val count = segmentFractions.size.coerceAtMost(16)
    val clamped = segmentFractions.take(count).map { it.coerceIn(0f, 1f) }
    val pulseTransition = rememberInfiniteTransition(label = "seg_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "seg_pulse_alpha"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(VeloRadii.pill))
            .background(colors.surfaceHighest)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = CornerRadius(size.height / 2f, size.height / 2f)
            val gapPx = 2.dp.toPx()
            val totalGaps = gapPx * (count - 1).coerceAtLeast(0)
            val segWidth = ((size.width - totalGaps) / count.toFloat()).coerceAtLeast(2f)
            clamped.forEachIndexed { idx, frac ->
                val x = idx * (segWidth + gapPx)
                drawRoundRect(
                    color = colors.surfaceHigh,
                    topLeft = Offset(x, 0f),
                    size = Size(segWidth, size.height),
                    cornerRadius = radius
                )
                if (frac > 0.005f) {
                    val fillW = (segWidth * frac).coerceAtLeast(size.height * 0.6f).coerceAtMost(segWidth)
                    val activeAlpha = if (!reduceMotion && frac < 0.999f) pulseAlpha else 1f
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                color.copy(alpha = 0.85f * activeAlpha),
                                neonHighlight.copy(alpha = activeAlpha)
                            ),
                            startX = x,
                            endX = x + fillW
                        ),
                        topLeft = Offset(x, 0f),
                        size = Size(fillW, size.height),
                        cornerRadius = radius
                    )
                }
            }
        }
    }
}

@Composable
fun VeloCircularProgress(
    modifier: Modifier = Modifier,
    progress: Float? = null,
    size: Dp = 22.dp,
    strokeWidth: Dp = 2.5.dp,
    color: Color = VeloDS.colors.accent
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val infinite = rememberInfiniteTransition(label = "circ_spin")
    val angle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(950, easing = LinearEasing)),
        label = "circ_angle"
    )

    Canvas(modifier = modifier.size(size)) {
        val stroke = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
        drawArc(
            color = colors.surfaceHighest,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            style = stroke
        )
        if (progress != null) {
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * progress.coerceIn(0f, 1f),
                useCenter = false,
                style = stroke
            )
        } else {
            drawArc(
                color = color,
                startAngle = if (reduceMotion) -90f else angle,
                sweepAngle = 100f,
                useCenter = false,
                style = stroke
            )
        }
    }
}

@Composable
fun VeloSkeleton(
    modifier: Modifier = Modifier,
    height: Dp = 16.dp,
    cornerRadius: Dp = VeloRadii.sm
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val infinite = rememberInfiniteTransition(label = "velo_skeleton")
    val alpha by infinite.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(850, easing = LinearEasing), RepeatMode.Reverse),
        label = "skeleton_alpha"
    )
    Box(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                if (reduceMotion) SolidColor(colors.surfaceHigh)
                else Brush.horizontalGradient(
                    listOf(
                        colors.surfaceHigh.copy(alpha = alpha),
                        colors.surfaceHighest.copy(alpha = alpha)
                    )
                )
            )
    )
}

@Composable
fun VeloEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = VeloDS.colors
    Column(
        modifier = modifier.padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(VeloRadii.lg))
                .background(veloLipColor(colors.accent, colors.isDark).copy(alpha = 0.25f))
                .padding(bottom = 3.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(VeloRadii.lg))
                    .background(colors.surfaceHigh)
                    .border(1.5.dp, colors.hairline, RoundedCornerShape(VeloRadii.lg)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
        Text(
            text = title,
            style = VeloDS.type.title.copy(fontSize = 15.sp),
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = VeloDS.type.caption.copy(fontSize = 13.sp, lineHeight = 19.sp),
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(VeloSpacing.xxs))
            VeloButton(
                text = actionLabel,
                onClick = onAction,
                variant = VeloButtonVariant.Secondary
            )
        }
    }
}

@Composable
fun VeloTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = "",
    leadingIcon: ImageVector? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 6,
    numeric: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default
) {
    val colors = VeloDS.colors
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                style = VeloDS.type.caption,
                color = colors.textSecondary
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .clip(RoundedCornerShape(VeloRadii.md))
                .background(colors.surfaceLow)
                .border(1.5.dp, colors.hairline, RoundedCornerShape(VeloRadii.md))
                .padding(horizontal = VeloSpacing.sm, vertical = VeloSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(
                        text = placeholder,
                        style = (if (numeric) VeloDS.type.monoTabular else VeloDS.type.body).copy(fontSize = 13.5.sp, lineHeight = 19.sp),
                        color = colors.textMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = singleLine,
                    maxLines = maxLines,
                    visualTransformation = visualTransformation,
                    textStyle = (if (numeric) VeloDS.type.monoTabular else VeloDS.type.body)
                        .copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.accent),
                    keyboardOptions = keyboardOptions,
                    keyboardActions = keyboardActions,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (trailingContent != null) {
                trailingContent()
            }
        }
    }
}

@Composable
fun VeloSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    clearContentDescription: String,
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    VeloTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = placeholder,
        leadingIcon = VeloIcons.Search,
        trailingContent = {
            if (query.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onQueryChange("") },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = VeloIcons.Close,
                        contentDescription = clearContentDescription,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        },
        modifier = modifier
    )
}

data class VeloDropdownOption<T>(
    val value: T,
    val label: String,
    val subtitle: String? = null,
    val icon: ImageVector? = null,
    val isProLocked: Boolean = false
)

/**
 * Tactile 3D dropdown selector replacing scattered chip walls for compact choices.
 */
@Composable
fun <T> VeloDropdownField(
    label: String,
    options: List<VeloDropdownOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    accentColor: Color? = null,
    onLockedClick: (() -> Unit)? = null,
    testTag: String? = null
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val accent = accentColor ?: colors.accent
    var expanded by remember { mutableStateOf(false) }
    val selectedOption = options.firstOrNull { it.value == selected } ?: options.firstOrNull()
    val fieldShape = RoundedCornerShape(VeloRadii.md)
    val chevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = VeloMotion.interactiveSpring(reduceMotion),
        label = "dropdown_chevron"
    )
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val lipHeight = 3.dp
    val pressOffsetY by animateDpAsState(
        targetValue = if (pressed && !reduceMotion) lipHeight else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "dropdown_press_y"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (label.isNotBlank()) {
            Text(
                text = label,
                style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textSecondary
            )
        }
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(fieldShape)
                    .background(
                        if (colors.isDark) lerp(colors.hairline, Color.Black, 0.35f)
                        else lerp(colors.hairline, Color(0xFF94A3B8), 0.32f)
                    )
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.DropdownList
                    ) {
                        haptics.tap()
                        expanded = true
                    }
                    .then(if (!testTag.isNullOrBlank()) Modifier.testTag(testTag) else Modifier)
                    .padding(bottom = lipHeight),
                propagateMinConstraints = true
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 51.dp)
                        .offset(y = pressOffsetY)
                        .clip(fieldShape)
                        .background(colors.surfaceLow)
                        .border(1.5.dp, if (expanded) accent else colors.hairline, fieldShape)
                        .padding(horizontal = VeloSpacing.sm, vertical = VeloSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
                ) {
                    val rowIcon = selectedOption?.icon ?: leadingIcon
                    if (rowIcon != null) {
                        VeloSectionIconBadge(
                            icon = rowIcon,
                            color = accent,
                            size = 36.dp,
                            iconSize = 18.dp,
                            cornerRadius = 10.dp
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = selectedOption?.label ?: "",
                            style = VeloDS.type.body.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!selectedOption?.subtitle.isNullOrBlank()) {
                            Text(
                                text = selectedOption?.subtitle.orEmpty(),
                                style = VeloDS.type.caption,
                                color = colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Icon(
                        imageVector = VeloIcons.ExpandMore,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer { rotationZ = chevronRot }
                    )
                }
            }

            VeloDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                accentColor = accent
            ) {
                options.forEach { option ->
                    val isSelected = option.value == selected
                    VeloDropdownMenuItem(
                        text = option.label,
                        subtitle = option.subtitle,
                        leadingIcon = option.icon,
                        selected = isSelected,
                        accentColor = accent,
                        trailingContent = if (option.isProLocked) {
                            { VeloProCrownBadge(size = 20.dp) }
                        } else null,
                        onClick = {
                            haptics.tap()
                            expanded = false
                            if (option.isProLocked && onLockedClick != null) {
                                onLockedClick()
                            } else {
                                onSelect(option.value)
                            }
                        }
                    )
                }
            }
        }
    }
}

/**
 * Shared 3D Mimo/Duolingo gradient bento card matching the exact Home quick-card identity.
 * Used across both Home and Tools (Grid & Row) so they share one cohesive 3D visual language.
 */
@Composable
fun VeloGradientTileCard(
    title: String,
    icon: ImageVector,
    gradientStart: Color,
    gradientEnd: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    horizontal: Boolean = false,
    locked: Boolean = false,
    idlePhaseMs: Int = 0
) {
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val lipHeight = 4.dp
    val pressOffsetY by animateDpAsState(
        targetValue = if (pressed && !reduceMotion) lipHeight else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "gradient_tile_y"
    )
    val shape = RoundedCornerShape(20.dp)
    val lipColor = veloLipColor(gradientStart, isDark = false)
    val faceBrush = remember(gradientStart, gradientEnd) {
        Brush.linearGradient(listOf(gradientStart, gradientEnd))
    }

    Box(
        modifier = modifier
            .veloPressScale(interaction, pressedScale = if (horizontal) 0.98f else 0.965f)
            .veloIdleBreath(
                enabled = !pressed,
                amplitude = 0.008f,
                periodMs = 3400,
                phaseMs = idlePhaseMs
            )
            .clip(shape)
            .background(lipColor)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button
            ) {
                haptics.tap()
                onClick()
            }
            .padding(bottom = lipHeight),
        propagateMinConstraints = true
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = pressOffsetY)
                .clip(shape)
                .background(faceBrush)
                .drawWithContent {
                    drawContent()
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.22f),
                        topLeft = Offset(size.width * 0.06f, 2.5.dp.toPx()),
                        size = Size(size.width * 0.88f, 3.dp.toPx()),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                }
                .border(1.dp, Color.White.copy(alpha = 0.22f), shape)
                .padding(if (horizontal) 14.dp else 14.dp)
        ) {
            if (horizontal) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .veloIdleFloat(amplitudeDp = 1.4f, periodMs = 3200, phaseMs = idlePhaseMs)
                            .size(42.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(Color.White.copy(alpha = 0.22f))
                            .border(1.dp, Color.White.copy(alpha = 0.26f), RoundedCornerShape(13.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = title,
                            style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = VeloDS.type.caption.copy(fontWeight = FontWeight.Medium),
                                color = Color.White.copy(alpha = 0.90f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (locked) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(Color(0xFF1F1200).copy(alpha = 0.36f))
                                .padding(3.dp)
                        ) {
                            VeloProCrownBadge(size = 18.dp)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = VeloIcons.ChevronRight,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 88.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .veloIdleFloat(amplitudeDp = 1.4f, periodMs = 3200, phaseMs = idlePhaseMs)
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.22f))
                                .border(1.dp, Color.White.copy(alpha = 0.26f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        if (locked) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(Color(0xFF1F1200).copy(alpha = 0.36f))
                                    .padding(3.dp)
                            ) {
                                VeloProCrownBadge(size = 17.dp)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = title,
                            style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = VeloDS.type.caption.copy(fontWeight = FontWeight.Medium),
                                color = Color.White.copy(alpha = 0.90f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 3D Mimo/Duolingo checkbox with thick bottom lip, bouncy press & check pop,
 * and minimum 48.dp touch target.
 */
@Composable
fun VeloCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color? = null,
    contentDescription: String? = null
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val accent = accentColor ?: colors.accent
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val lipHeight = if (enabled) 2.5.dp else 0.dp
    val pressOffsetY by animateDpAsState(
        targetValue = if (pressed && enabled && !reduceMotion) lipHeight else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "velo_chk_y"
    )
    val checkScale by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = VeloMotion.popSpring(reduceMotion),
        label = "velo_chk_scale"
    )
    val faceBg by animateColorAsState(
        targetValue = when {
            !enabled -> colors.surfaceLow
            checked -> accent
            else -> colors.surface
        },
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "velo_chk_bg"
    )
    val lipBg = when {
        !enabled -> Color.Transparent
        checked -> veloLipColor(accent, isDark = false)
        colors.isDark -> lerp(colors.hairline, Color.Black, 0.38f)
        else -> lerp(colors.hairline, Color(0xFF94A3B8), 0.36f)
    }
    val borderColor = when {
        !enabled -> colors.hairline.copy(alpha = 0.5f)
        checked -> veloLipColor(accent, isDark = false).copy(alpha = 0.35f)
        else -> colors.hairline
    }
    val boxShape = RoundedCornerShape(8.dp)

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .then(
                if (!contentDescription.isNullOrBlank()) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else Modifier
            )
            .clickable(
                enabled = enabled,
                interactionSource = source,
                indication = null,
                role = Role.Checkbox
            ) {
                if (!checked) haptics.confirm() else haptics.tick()
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 24.dp, height = 24.dp + lipHeight)
                .clip(boxShape)
                .background(lipBg)
                .padding(bottom = lipHeight),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset(y = pressOffsetY)
                    .clip(boxShape)
                    .background(faceBg)
                    .border(1.5.dp, borderColor, boxShape),
                contentAlignment = Alignment.Center
            ) {
                if (checked || checkScale > 0.02f) {
                    Icon(
                        imageVector = VeloIcons.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .size(16.dp)
                            .graphicsLayer {
                                scaleX = checkScale
                                scaleY = checkScale
                            }
                    )
                }
            }
        }
    }
}

/**
 * Styled 3D Velo popup menu container replacing unstyled Material DropdownMenu.
 */
@Composable
fun VeloDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = VeloDS.colors
    val accent = accentColor ?: colors.accent
    val shape = RoundedCornerShape(18.dp)
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        shape = shape,
        containerColor = colors.surfaceHigh,
        tonalElevation = 0.dp,
        shadowElevation = 8.dp,
        modifier = modifier
            .background(colors.surfaceHigh, shape)
            .border(1.5.dp, accent.copy(alpha = if (colors.isDark) 0.42f else 0.28f), shape)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        content = content
    )
}

@Composable
fun VeloDropdownMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    selected: Boolean = false,
    accentColor: Color? = null,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val accent = accentColor ?: colors.accent
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val itemLip = if (selected) 2.5.dp else 1.5.dp
    val offsetY by animateDpAsState(
        targetValue = if (pressed && !reduceMotion) itemLip else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "dropdown_item_y"
    )
    val itemShape = RoundedCornerShape(13.dp)
    val rimColor = if (selected) {
        veloLipColor(accent, colors.isDark).copy(alpha = 0.72f)
    } else if (colors.isDark) {
        lerp(colors.hairline, Color.Black, 0.35f)
    } else {
        lerp(colors.hairline, Color(0xFF94A3B8), 0.28f)
    }
    val faceBg = if (selected) accent.copy(alpha = if (colors.isDark) 0.22f else 0.14f) else colors.surface

    DropdownMenuItem(
        onClick = {
            haptics.tap()
            onClick()
        },
        interactionSource = source,
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 3.dp),
        text = {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(itemShape)
                    .background(rimColor)
                    .padding(bottom = itemLip)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 42.dp)
                        .offset(y = offsetY)
                        .clip(itemShape)
                        .background(faceBg)
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) accent.copy(alpha = 0.6f) else colors.hairline.copy(alpha = 0.75f),
                            shape = itemShape
                        )
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (leadingIcon != null) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (selected) accent.copy(alpha = 0.18f) else colors.surfaceLow),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = leadingIcon,
                                contentDescription = null,
                                tint = if (selected) accent else colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = text,
                            style = VeloDS.type.body.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                            ),
                            color = if (selected) accent else colors.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = VeloDS.type.caption,
                                color = colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (trailingContent != null) {
                        trailingContent()
                    } else if (selected) {
                        Icon(
                            imageVector = VeloIcons.Check,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    )
}

@Composable
fun VeloDropdownDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .height(1.dp)
            .background(VeloDS.colors.hairline.copy(alpha = 0.65f))
    )
}

/**
 * Clean tactile 3D navigation row for drill-in sub-pages and grouped settings.
 */
@Composable
fun VeloNavRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    valueBadge: String? = null,
    leadingIcon: ImageVector? = null,
    accentColor: Color? = null,
    showProCrown: Boolean = false,
    testTag: String? = null
) {
    val colors = VeloDS.colors
    val accent = accentColor ?: colors.accent
    VeloBentoCard(
        onClick = onClick,
        cornerRadius = VeloRadii.lg,
        contentPadding = PaddingValues(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
        modifier = modifier
            .fillMaxWidth()
            .then(if (!testTag.isNullOrBlank()) Modifier.testTag(testTag) else Modifier)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
        ) {
            if (leadingIcon != null) {
                VeloSectionIconBadge(
                    icon = leadingIcon,
                    color = accent,
                    size = 40.dp,
                    iconSize = 21.dp,
                    cornerRadius = 12.dp
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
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
                    if (showProCrown) {
                        VeloProCrownBadge(size = 20.dp)
                    }
                }
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = VeloDS.type.caption,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!valueBadge.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(VeloRadii.pill))
                        .background(accent.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = valueBadge,
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                        color = accent,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            Icon(
                imageVector = VeloIcons.ChevronRight,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Small shining golden crown badge marking locked Premium features.
 * Performs a vivid 2.0-second metallic sheen sweep inside every 4.0-second cycle.
 */
@Composable
fun VeloProCrownBadge(
    modifier: Modifier = Modifier,
    size: Dp = 22.dp
) {
    val reduceMotion = VeloDS.reduceMotion
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val cycleProgress = if (reduceMotion) {
        -1f
    } else {
        val infinite = rememberInfiniteTransition(label = "pro_crown_shine")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = VeloMotion.GOLD_SWEEP_CYCLE_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "pro_crown_cycle"
        )
        p
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.32f))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF8A5A00), Color(0xFFE3A81C), Color(0xFFF6C453))
                )
            )
            .border(1.dp, Color(0xFFFFF0A8).copy(alpha = 0.72f), RoundedCornerShape(size * 0.32f))
            .drawWithContent {
                drawContent()
                if (cycleProgress in 0f..VeloMotion.GOLD_SWEEP_ACTIVE_FRACTION) {
                    val rawT = (cycleProgress / VeloMotion.GOLD_SWEEP_ACTIVE_FRACTION).coerceIn(0f, 1f)
                    val t = rawT * rawT * (3f - 2f * rawT)
                    val span = this.size.width + this.size.height
                    val center = -0.35f * span + t * (1.7f * span)
                    val band = 0.38f * span
                    val start = if (isRtl) {
                        Offset(this.size.width - (center - band) * 0.6f, (center - band) * 0.6f)
                    } else {
                        Offset((center - band) * 0.6f, (center - band) * 0.6f)
                    }
                    val end = if (isRtl) {
                        Offset(this.size.width - (center + band) * 0.6f, (center + band) * 0.6f)
                    } else {
                        Offset((center + band) * 0.6f, (center + band) * 0.6f)
                    }
                    drawRect(
                        brush = Brush.linearGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.35f to Color(0xFFFFF8D6).copy(alpha = 0f),
                                0.50f to Color(0xFFFFFFFF).copy(alpha = 0.92f),
                                0.65f to Color(0xFFFFF8D6).copy(alpha = 0f),
                                1.0f to Color.Transparent
                            ),
                            start = start,
                            end = end
                        )
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(size * 0.2f)) {
            val w = this.size.width
            val h = this.size.height
            val path = Path().apply {
                moveTo(w * 0.08f, h * 0.86f)
                lineTo(0f, h * 0.26f)
                lineTo(w * 0.28f, h * 0.52f)
                lineTo(w * 0.50f, h * 0.06f)
                lineTo(w * 0.72f, h * 0.52f)
                lineTo(w, h * 0.26f)
                lineTo(w * 0.92f, h * 0.86f)
                close()
            }
            drawPath(path = path, color = Color(0xFF3A1E00))
        }
    }
}

