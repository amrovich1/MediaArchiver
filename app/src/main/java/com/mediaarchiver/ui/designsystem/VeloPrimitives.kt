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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
    val shape = RoundedCornerShape(cornerRadius)
    val bg = when (tone) {
        VeloCardTone.Low -> colors.surfaceLow
        VeloCardTone.Default -> colors.surface
        VeloCardTone.Elevated -> colors.surfaceHigh
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (onClick != null && pressed && !reduceMotion) 0.97f else 1f,
        animationSpec = VeloMotion.interactiveSpring(reduceMotion),
        label = "bento_press"
    )
    val lightElevation = 0.dp // identity cards are flat: 1dp hairline, no shadow
    val resolvedGlow = glowIntensity ?: when (tone) {
        VeloCardTone.Low -> 0.65f
        VeloCardTone.Default -> 0.90f
        VeloCardTone.Elevated -> 1.10f
    }

    val cardModifier = modifier
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .then(
            if (lightElevation > 0.dp) {
                Modifier.shadow(
                    elevation = lightElevation,
                    shape = shape,
                    ambientColor = colors.shadowColor,
                    spotColor = colors.shadowColor
                )
            } else Modifier
        )
        .clip(shape)
        .background(bg)
        .then(
            if (neonBorder) {
                Modifier.veloNeonBorder(
                    cornerRadius = cornerRadius,
                    glowColor = neonColor,
                    borderWidth = borderWidth,
                    glowIntensity = resolvedGlow
                )
            } else {
                Modifier.border(1.dp, colors.hairline, shape)
            }
        )
        .then(
            if (onClick != null) {
                Modifier.clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick
                )
            } else Modifier
        )

    Column(
        modifier = cardModifier.padding(contentPadding),
        content = content
    )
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
    var internalExpanded by rememberSaveable { mutableStateOf(defaultExpanded) }
    val isExpanded = expandedState ?: internalExpanded
    val toggle: () -> Unit = {
        val next = !isExpanded
        if (onExpandedChange != null) onExpandedChange(next)
        else internalExpanded = next
    }
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = VeloMotion.shortTween(reduceMotion),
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
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(VeloRadii.sm))
                        .background(colors.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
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
            enter = fadeIn(VeloMotion.shortTween(reduceMotion)) +
                expandVertically(VeloMotion.shortTween(reduceMotion)),
            exit = fadeOut(VeloMotion.shortTween(reduceMotion)) +
                shrinkVertically(VeloMotion.shortTween(reduceMotion))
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

    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduceMotion) 0.97f else 1f,
        animationSpec = VeloMotion.interactiveSpring(reduceMotion),
        label = "velo_btn_scale"
    )

    val containerColor = when (variant) {
        VeloButtonVariant.Primary -> if (enabled) (accentColor ?: colors.accent) else colors.surfaceHigh.copy(alpha = 0.55f)
        VeloButtonVariant.Secondary -> if (enabled) colors.surfaceHigh else colors.surfaceLow
        VeloButtonVariant.Ghost -> Color.Transparent
        VeloButtonVariant.Destructive -> if (enabled) colors.dangerSoft else colors.surfaceLow
    }
    val contentColor = when (variant) {
        VeloButtonVariant.Primary -> if (enabled) colors.onAccent else colors.textMuted
        VeloButtonVariant.Secondary -> if (enabled) colors.textPrimary else colors.textMuted
        VeloButtonVariant.Ghost -> if (enabled) colors.accent else colors.textMuted
        VeloButtonVariant.Destructive -> if (enabled) colors.danger else colors.textMuted
    }
    val borderModifier = when (variant) {
        VeloButtonVariant.Ghost -> Modifier.border(1.dp, colors.hairline, RoundedCornerShape(16.dp))
        VeloButtonVariant.Destructive -> Modifier.border(1.dp, colors.danger.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
        else -> Modifier
    }

    Row(
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .defaultMinSize(minHeight = if (compact) 42.dp else 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(16.dp))
            .background(containerColor)
            .then(borderModifier)
            .clickable(
                enabled = enabled && !loading,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptics.tap()
                    onClick()
                }
            )
            .padding(horizontal = if (compact) 18.dp else VeloSpacing.md, vertical = if (compact) 8.dp else VeloSpacing.sm),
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
            style = VeloDS.type.body.copy(fontWeight = FontWeight.Bold, fontSize = if (compact) 14.sp else VeloDS.type.body.fontSize),
            color = contentColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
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
    val bg by animateColorAsState(
        targetValue = if (selected) chipAccent else colors.surfaceHigh,
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "chip_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) chipAccent else colors.hairline,
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "chip_border"
    )
    val textColor = if (selected) Color.White else colors.textSecondary

    Box(
        modifier = modifier.minimumInteractiveComponentSize(),
        contentAlignment = Alignment.Center
    ) {
        val chipInteraction = remember { MutableInteractionSource() }
        Row(
            modifier = Modifier
                .veloPressScale(chipInteraction)
                .clip(RoundedCornerShape(VeloRadii.pill))
                .background(bg)
                .border(1.dp, borderColor, RoundedCornerShape(VeloRadii.pill))
                .semantics { this.selected = selected }
                .clickable(
                    interactionSource = chipInteraction,
                    indication = null,
                    role = Role.RadioButton
                ) {
                    haptics.tap()
                    onClick()
                }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                style = if (numeric) VeloDS.type.monoTabular.copy(fontWeight = FontWeight.SemiBold)
                else VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                color = textColor,
                maxLines = 2,
                softWrap = true
            )
        }
    }
}

/**
 * Fixed expressive icon action/choice: icon in a soft tile + tiny label under it.
 * For simple actions/settings that do not need a widget/chip. Always used in
 * equal-weight rows/grids — never in a scrolling strip.
 */
@Composable
fun VeloIconChoice(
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
    val accent = accentColor ?: colors.accent
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .heightIn(min = 64.dp)
            .veloPressScale(interaction, pressedScale = 0.95f)
            .clip(RoundedCornerShape(16.dp))
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .semantics { contentDescription = label; this.selected = selected },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (selected) accent else colors.surfaceHigh)
                    .border(1.dp, if (selected) accent else colors.hairline, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (icon != null) {
                    Icon(imageVector = icon, contentDescription = null, tint = if (selected) Color.White else accent, modifier = Modifier.size(22.dp))
                } else if (!glyph.isNullOrBlank()) {
                    Text(text = glyph, style = VeloDS.type.title.copy(fontWeight = FontWeight.ExtraBold, fontSize = 17.sp), color = if (selected) Color.White else accent, maxLines = 1)
                }
            }
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier.clip(CircleShape).background(colors.danger).padding(horizontal = 5.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = if (badgeCount > 99) "99+" else badgeCount.toString(), style = VeloDS.type.monoTabular.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold), color = Color.White)
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = VeloDS.type.caption.copy(fontSize = 10.5.sp, lineHeight = 14.sp, fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium),
            color = if (selected) accent else colors.textSecondary,
            maxLines = 2,
            textAlign = TextAlign.Center
        )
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
            else -> if (colors.isDark) Color(0xFF475569) else Color(0xFFCBD5E1)
        },
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "toggle_track"
    )
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val thumbOffset by animateDpAsState(
        // CenterStart + offset are both RTL-aware; negative RTL values pushed
        // the thumb outside the track (invisible when on, inset when off).
        targetValue = if (checked) 25.dp else 3.dp,
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "toggle_thumb"
    )
    val thumbColor = Color.White

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .semantics {
                if (contentDesc != null) contentDescription = contentDesc
            }
            .clickable(
                enabled = enabled,
                role = Role.Switch,
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                haptics.tap()
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 52.dp, height = 30.dp)
                .clip(RoundedCornerShape(VeloRadii.pill))
                .background(trackColor)
                .border(
                    1.dp,
                    if (checked) Color(0xFF0F766E) else colors.hairline,
                    RoundedCornerShape(VeloRadii.pill)
                ),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(thumbColor)
            )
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
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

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
                    onValueChange(mapOffsetToValue(pos.x, size.width.toFloat()))
                }
            }
            .pointerInput(enabled, valueRange, steps, isRtl) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    onValueChange(mapOffsetToValue(change.position.x, size.width.toFloat()))
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
        ) {
            val trackH = 4.dp.toPx()
            val cy = size.height / 2f
            val pad = 10.dp.toPx()
            val usableW = (size.width - pad * 2).coerceAtLeast(1f)
            val thumbX = if (isRtl) pad + usableW * (1f - fraction) else pad + usableW * fraction

            drawRoundRect(
                color = colors.surfaceHighest,
                topLeft = Offset(pad, cy - trackH / 2f),
                size = Size(usableW, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
            )
            val activeLeft = if (isRtl) thumbX else pad
            val activeWidth = if (isRtl) (pad + usableW - thumbX) else (thumbX - pad)
            if (activeWidth > 0f) {
                drawRoundRect(
                    color = if (enabled) colors.accent else colors.textMuted,
                    topLeft = Offset(activeLeft, cy - trackH / 2f),
                    size = Size(activeWidth, trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                )
            }
            drawCircle(
                color = if (enabled) colors.accent else colors.textMuted,
                radius = 9.dp.toPx(),
                center = Offset(thumbX, cy)
            )
            drawCircle(
                color = colors.onAccent,
                radius = 3.5.dp.toPx(),
                center = Offset(thumbX, cy)
            )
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
            .border(0.75.dp, colors.hairline.copy(alpha = 0.7f), RoundedCornerShape(VeloRadii.md))
            .padding(4.dp)
    ) {
        val segmentW = maxWidth / items.size
        val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val indicatorOffset by animateDpAsState(
            targetValue = segmentW * selectedIdx, // offset is RTL-aware; do not double-mirror
            animationSpec = VeloMotion.interactiveSpring(reduceMotion),
            label = "segment_indicator"
        )

        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segmentW)
                .height(40.dp)
                .clip(RoundedCornerShape(VeloRadii.sm))
                .background(colors.surfaceHigh)
                .border(0.75.dp, colors.accent.copy(alpha = 0.45f), RoundedCornerShape(VeloRadii.sm))
        )

        Row(modifier = Modifier.fillMaxWidth()) {
            items.forEach { item ->
                val isSelected = item.value == selected
                val segInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .veloPressScale(segInteraction, pressedScale = 0.96f)
                        .clip(RoundedCornerShape(VeloRadii.sm))
                        .clickable(
                            interactionSource = segInteraction,
                            indication = null,
                            role = Role.Tab
                        ) {
                            haptics.tap()
                            onSelect(item.value)
                        }
                        .then(if (item.testTag.isNotEmpty()) Modifier.testTag(item.testTag) else Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = item.label,
                        style = VeloDS.type.caption.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) colors.accent else colors.textSecondary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun VeloLinearProgress(
    progress: Float?,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp,
    color: Color = VeloDS.colors.accent
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val animatedProgress by animateFloatAsState(
        targetValue = (progress ?: 0f).coerceIn(0f, 1f),
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "linear_progress"
    )
    val phase = if (reduceMotion || progress != null) {
        0.5f
    } else {
        val infinite = rememberInfiniteTransition(label = "progress_anim")
        val sweep by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1250, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "progress_sweep"
        )
        sweep
    }
    val track = if (colors.isDark) Color(0xFF2B3D61) else Color(0xFFE2E8F0)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(VeloRadii.pill))
            .background(track)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = CornerRadius(size.height / 2f, size.height / 2f)
            if (progress != null) {
                val w = (size.width * animatedProgress).coerceIn(0f, size.width)
                if (w > 0f) {
                    // Identity: flat section colour, fills from inline-start
                    // (right in RTL, left in LTR). No neon bloom or tip orb.
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(if (isRtl) size.width - w else 0f, 0f),
                        size = Size(w, size.height),
                        cornerRadius = radius
                    )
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
                .size(52.dp)
                .clip(RoundedCornerShape(VeloRadii.lg))
                .background(colors.surfaceHigh)
                .border(0.75.dp, colors.hairline, RoundedCornerShape(VeloRadii.lg)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(24.dp)
            )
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
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(VeloRadii.md))
                .background(colors.surfaceLow)
                .border(1.dp, colors.hairline, RoundedCornerShape(VeloRadii.md))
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
