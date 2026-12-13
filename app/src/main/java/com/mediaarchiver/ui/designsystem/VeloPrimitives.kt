package com.mediaarchiver.ui.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

enum class VeloCardTone {
    Low,
    Default,
    Elevated
}

/**
 * Bento surface container built around tonal elevation + hairline framing without heavy lines.
 */
@Composable
fun VeloBentoCard(
    modifier: Modifier = Modifier,
    tone: VeloCardTone = VeloCardTone.Default,
    cornerRadius: Dp = VeloRadii.lg,
    contentPadding: PaddingValues = PaddingValues(VeloSpacing.md),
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
        targetValue = if (onClick != null && pressed && !reduceMotion) 0.985f else 1f,
        animationSpec = VeloMotion.interactiveSpring(reduceMotion),
        label = "bento_press"
    )
    val lightElevation = if (!colors.isDark) 3.dp else 0.dp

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
            if (colors.isAmoled || !colors.isDark) {
                Modifier.border(0.75.dp, colors.hairline.copy(alpha = 0.65f), shape)
            } else Modifier
        )
        .then(
            if (onClick != null) {
                Modifier.clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = colors.accent),
                    onClick = onClick
                )
            } else Modifier
        )

    Column(
        modifier = cardModifier.padding(contentPadding),
        content = content
    )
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
    fillWidth: Boolean = false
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
        VeloButtonVariant.Primary -> if (enabled) colors.accent else colors.surfaceHigh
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
        VeloButtonVariant.Ghost -> Modifier.border(1.dp, colors.hairline, RoundedCornerShape(VeloRadii.md))
        VeloButtonVariant.Destructive -> Modifier.border(1.dp, colors.danger.copy(alpha = 0.3f), RoundedCornerShape(VeloRadii.md))
        else -> Modifier
    }

    Row(
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .defaultMinSize(minHeight = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(VeloRadii.md))
            .background(containerColor)
            .then(borderModifier)
            .clickable(
                enabled = enabled && !loading,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = contentColor),
                onClick = {
                    haptics.tap()
                    onClick()
                }
            )
            .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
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
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(VeloSpacing.xs))
        }
        Text(
            text = text,
            style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
            color = contentColor,
            maxLines = 1,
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
    numeric: Boolean = false
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val bg by animateColorAsState(
        targetValue = if (selected) colors.accentSoft else colors.surfaceHigh,
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "chip_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) colors.accent.copy(alpha = 0.7f) else colors.hairline.copy(alpha = 0.7f),
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "chip_border"
    )
    val textColor = if (selected) colors.accent else colors.textSecondary

    Box(
        modifier = modifier.minimumInteractiveComponentSize(),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(VeloRadii.pill))
                .background(bg)
                .border(1.dp, borderColor, RoundedCornerShape(VeloRadii.pill))
                .clickable(role = Role.Checkbox) {
                    haptics.tap()
                    onClick()
                }
                .padding(horizontal = 14.dp, vertical = 9.dp),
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
                maxLines = 1
            )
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
            checked -> colors.accent
            else -> colors.surfaceHighest
        },
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "toggle_track"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 4.dp,
        animationSpec = VeloMotion.interactiveSpring(reduceMotion),
        label = "toggle_thumb"
    )
    val thumbColor = if (checked) colors.onAccent else colors.textSecondary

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
                .size(width = 48.dp, height = 28.dp)
                .clip(RoundedCornerShape(VeloRadii.pill))
                .background(trackColor)
                .border(
                    1.dp,
                    if (checked) colors.accent else colors.hairline,
                    RoundedCornerShape(VeloRadii.pill)
                ),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(20.dp)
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
        val indicatorOffset by animateDpAsState(
            targetValue = segmentW * selectedIdx,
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
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(VeloRadii.sm))
                        .clickable(role = Role.Tab) {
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
                        maxLines = 1,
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
    height: Dp = 3.dp,
    color: Color = VeloDS.colors.accent
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val animatedProgress by animateFloatAsState(
        targetValue = (progress ?: 0f).coerceIn(0f, 1f),
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "linear_progress"
    )
    val infinite = rememberInfiniteTransition(label = "indeterminate_bar")
    val sweep by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(durationMillis = 1300, easing = LinearEasing),
            RepeatMode.Restart
        ),
        label = "sweep_pos"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(VeloRadii.pill))
            .background(colors.surfaceHighest)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (progress != null) {
                val w = size.width * animatedProgress
                if (w > 0f) {
                    drawRoundRect(
                        color = color,
                        size = Size(w, size.height),
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                    )
                }
            } else {
                val barW = size.width * 0.34f
                val startX = if (reduceMotion) size.width * 0.33f else (size.width + barW) * sweep - barW
                drawRoundRect(
                    color = color,
                    topLeft = Offset(startX.coerceAtLeast(0f), 0f),
                    size = Size(barW.coerceAtMost(size.width), size.height),
                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                )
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
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = VeloDS.colors
    Column(
        modifier = modifier.padding(VeloSpacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(RoundedCornerShape(VeloRadii.lg))
                .background(colors.surfaceHigh)
                .border(0.75.dp, colors.hairline, RoundedCornerShape(VeloRadii.lg)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(30.dp)
            )
        }
        Text(
            text = title,
            style = VeloDS.type.title,
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
        Text(
            text = subtitle,
            style = VeloDS.type.body,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )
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
    numeric: Boolean = false,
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
                        style = if (numeric) VeloDS.type.monoTabular else VeloDS.type.body,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = singleLine,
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
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable { onQueryChange("") },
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
