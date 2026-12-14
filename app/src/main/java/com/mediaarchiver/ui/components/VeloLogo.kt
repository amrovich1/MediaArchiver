package com.mediaarchiver.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mediaarchiver.R
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloEnglishFamily
import com.mediaarchiver.ui.designsystem.VeloLinearProgress
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.veloNeonBorder
import com.mediaarchiver.ui.theme.str

/**
 * Geometric "V" monogram logo for Velo with vivid neon glow aura, dual-arm bloom,
 * traveling shimmer highlight, and reduce-motion support.
 */
@Composable
fun VeloLogo(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    isActiveDownloading: Boolean = false,
    pulseTrigger: Int = 0
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion

    val drawProgress = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val bounceScale = remember { Animatable(1f) }

    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            drawProgress.snapTo(1f)
        } else {
            drawProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing)
            )
        }
    }

    LaunchedEffect(pulseTrigger, reduceMotion) {
        if (pulseTrigger > 0 && !reduceMotion) {
            bounceScale.animateTo(1.08f, tween(120))
            bounceScale.animateTo(
                1f,
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
            )
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "velo_logo_cycle")
    val breathAlpha by infiniteTransition.animateFloat(
        initialValue = if (isActiveDownloading) 0.52f else 0.42f,
        targetValue = if (isActiveDownloading) 1.0f else 0.84f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isActiveDownloading) 1100 else 2200,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath_alpha"
    )
    val shimmerPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_phase"
    )

    val effectiveBreath = if (reduceMotion) 0.62f else breathAlpha
    val effectiveShimmer = if (reduceMotion) 0.45f else shimmerPhase
    val primaryAccent = colors.accent
    val neonCore = remember(primaryAccent, colors.isDark) {
        lerp(primaryAccent, Color.White, if (colors.isDark) 0.62f else 0.30f)
    }
    val secondaryStroke = if (colors.isDark) {
        lerp(colors.textPrimary, primaryAccent, 0.25f)
    } else {
        colors.textPrimary.copy(alpha = 0.90f)
    }
    val darkGlowMultiplier = if (colors.isDark) 1.25f else 0.78f

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = bounceScale.value
                scaleY = bounceScale.value
            }
            .semantics { contentDescription = "Velo Logo" },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = this.size.width
            val h = this.size.height
            val strokeW = w * 0.155f

            // Multi-stop neon bloom behind the V emblem (vivid in Soft Dark & AMOLED)
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.00f to neonCore.copy(alpha = (0.28f * effectiveBreath * darkGlowMultiplier).coerceAtMost(0.58f)),
                        0.42f to primaryAccent.copy(alpha = (0.34f * effectiveBreath * darkGlowMultiplier).coerceAtMost(0.56f)),
                        0.76f to primaryAccent.copy(alpha = (0.14f * effectiveBreath * darkGlowMultiplier).coerceAtMost(0.28f)),
                        1.00f to Color.Transparent
                    ),
                    center = Offset(w * 0.5f, h * 0.54f),
                    radius = w * 0.72f
                ),
                radius = w * 0.72f,
                center = Offset(w * 0.5f, h * 0.54f)
            )

            val leftPath = Path().apply {
                moveTo(w * 0.20f, h * 0.22f)
                quadraticTo(w * 0.29f, h * 0.34f, w * 0.50f, h * 0.72f)
            }

            val rightPath = Path().apply {
                moveTo(w * 0.80f, h * 0.22f)
                quadraticTo(w * 0.71f, h * 0.34f, w * 0.56f, h * 0.60f)
            }

            val leftMeasure = PathMeasure().apply { setPath(leftPath, false) }
            val rightMeasure = PathMeasure().apply { setPath(rightPath, false) }

            val leftPartial = Path()
            leftMeasure.getSegment(0f, leftMeasure.length * drawProgress.value, leftPartial, true)

            val rightProgress = ((drawProgress.value - 0.14f) / 0.86f).coerceIn(0f, 1f)
            val rightPartial = Path()
            rightMeasure.getSegment(0f, rightMeasure.length * rightProgress, rightPartial, true)

            val highlightOffset = (effectiveShimmer * 1.4f - 0.2f)

            // Outer + mid neon glow halo for left V arm
            drawPath(
                path = leftPartial,
                color = primaryAccent.copy(alpha = (0.24f * effectiveBreath * darkGlowMultiplier).coerceAtMost(0.45f)),
                style = Stroke(width = strokeW * 2.25f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = leftPartial,
                color = primaryAccent.copy(alpha = (0.42f * effectiveBreath * darkGlowMultiplier).coerceAtMost(0.70f)),
                style = Stroke(width = strokeW * 1.50f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = leftPartial,
                brush = Brush.linearGradient(
                    colors = listOf(
                        primaryAccent,
                        neonCore.copy(alpha = 0.82f + effectiveBreath * 0.18f),
                        Color.White.copy(alpha = 0.55f + effectiveBreath * 0.35f),
                        primaryAccent
                    ),
                    start = Offset(0f, h * highlightOffset),
                    end = Offset(w * 0.5f, h * (highlightOffset + 0.6f))
                ),
                style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            if (rightProgress > 0f) {
                // Soft neon glow halo for right V arm
                drawPath(
                    path = rightPartial,
                    color = primaryAccent.copy(alpha = (0.18f * effectiveBreath * darkGlowMultiplier).coerceAtMost(0.35f)),
                    style = Stroke(width = strokeW * 2.0f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = rightPartial,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            secondaryStroke,
                            neonCore.copy(alpha = 0.70f + effectiveBreath * 0.25f),
                            secondaryStroke
                        ),
                        start = Offset(w, h * (1f - highlightOffset)),
                        end = Offset(w * 0.5f, h * (0.4f - highlightOffset))
                    ),
                    style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            if (drawProgress.value > 0.72f) {
                val dotFraction = ((drawProgress.value - 0.72f) / 0.28f).coerceIn(0f, 1f)
                val dotCenter = Offset(w * 0.50f, h * 0.86f)
                drawCircle(
                    color = primaryAccent.copy(alpha = (0.45f * effectiveBreath * darkGlowMultiplier).coerceAtMost(0.75f) * dotFraction),
                    radius = w * (0.12f + 0.03f * effectiveBreath) * dotFraction,
                    center = dotCenter
                )
                drawCircle(
                    color = primaryAccent.copy(alpha = (0.85f + effectiveBreath * 0.15f) * dotFraction),
                    radius = w * 0.065f * dotFraction,
                    center = dotCenter
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.85f * effectiveBreath * dotFraction),
                    radius = w * 0.028f * dotFraction,
                    center = dotCenter
                )
            }
        }
    }
}

@Composable
fun VeloBrandHeader(
    isActiveDownloading: Boolean,
    activeCount: Int,
    modifier: Modifier = Modifier,
    trailingContent: @Composable () -> Unit = {}
) {
    val colors = VeloDS.colors
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(VeloRadii.md),
                    color = colors.surfaceHigh,
                    modifier = Modifier.veloNeonBorder(
                        cornerRadius = VeloRadii.md,
                        borderWidth = 1.15.dp,
                        glowIntensity = if (isActiveDownloading) 1.35f else 1.05f
                    )
                ) {
                    VeloLogo(
                        size = 42.dp,
                        isActiveDownloading = isActiveDownloading,
                        pulseTrigger = activeCount,
                        modifier = Modifier.padding(4.dp)
                    )
                }
                Text(
                    text = str(R.string.app_name),
                    style = VeloDS.type.headline.copy(
                        fontFamily = VeloEnglishFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary
                )
            }
        }
        trailingContent()
    }
}

@Composable
fun VeloNeonProgressBar(
    progress: Float?,
    accentColor: Color = VeloDS.colors.accent,
    @Suppress("UNUSED_PARAMETER") secondaryAccent: Color = VeloDS.colors.accent,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp
) {
    VeloLinearProgress(
        progress = progress,
        modifier = modifier,
        height = height,
        color = accentColor
    )
}
