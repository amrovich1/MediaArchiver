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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mediaarchiver.R
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloJakartaFamily
import com.mediaarchiver.ui.designsystem.VeloLinearProgress
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.theme.str

/**
 * Calm geometric "V" monogram logo for Velo with single Soft Teal accent,
 * subtle breathing aura, and reduce-motion support.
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
        initialValue = 0.25f,
        targetValue = if (isActiveDownloading) 0.78f else 0.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isActiveDownloading) 1200 else 2600,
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
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_phase"
    )

    val effectiveBreath = if (reduceMotion) 0.35f else breathAlpha
    val effectiveShimmer = if (reduceMotion) 0.4f else shimmerPhase
    val primaryAccent = colors.accent
    val secondaryStroke = colors.textPrimary.copy(alpha = 0.88f)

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
            val strokeW = w * 0.16f

            // Restrained single-accent aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryAccent.copy(alpha = effectiveBreath * 0.26f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.5f, h * 0.56f),
                    radius = w * 0.68f
                ),
                radius = w * 0.68f,
                center = Offset(w * 0.5f, h * 0.56f)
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
            drawPath(
                path = leftPartial,
                brush = Brush.linearGradient(
                    colors = listOf(
                        primaryAccent,
                        primaryAccent.copy(alpha = 0.85f),
                        Color.White.copy(alpha = 0.45f + effectiveBreath * 0.2f),
                        primaryAccent
                    ),
                    start = Offset(0f, h * highlightOffset),
                    end = Offset(w * 0.5f, h * (highlightOffset + 0.6f))
                ),
                style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            if (rightProgress > 0f) {
                drawPath(
                    path = rightPartial,
                    color = secondaryStroke,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            if (drawProgress.value > 0.72f) {
                val dotFraction = ((drawProgress.value - 0.72f) / 0.28f).coerceIn(0f, 1f)
                val dotCenter = Offset(w * 0.50f, h * 0.86f)
                drawCircle(
                    color = primaryAccent.copy(alpha = effectiveBreath * 0.32f * dotFraction),
                    radius = w * 0.11f * dotFraction,
                    center = dotCenter
                )
                drawCircle(
                    color = primaryAccent.copy(alpha = (0.75f + effectiveBreath * 0.25f) * dotFraction),
                    radius = w * 0.06f * dotFraction,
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
                    modifier = Modifier.border(
                        0.75.dp,
                        colors.hairline.copy(alpha = 0.7f),
                        RoundedCornerShape(VeloRadii.md)
                    )
                ) {
                    VeloLogo(
                        size = 40.dp,
                        isActiveDownloading = isActiveDownloading,
                        pulseTrigger = activeCount,
                        modifier = Modifier.padding(4.dp)
                    )
                }
                Text(
                    text = str(R.string.app_name),
                    style = VeloDS.type.headline.copy(
                        fontFamily = VeloJakartaFamily,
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
