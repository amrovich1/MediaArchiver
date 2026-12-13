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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import com.mediaarchiver.ui.theme.CalmNeonMint
import com.mediaarchiver.ui.theme.CalmNeonViolet
import com.mediaarchiver.ui.theme.JakartaFontFamily
import com.mediaarchiver.ui.theme.str

/**
 * Animated geometric "V" monogram logo for Velo with continuous calm-neon breathing glow
 * and flowing shimmer sweep across the dual ribbon strokes.
 */
@Composable
fun VeloLogo(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    isActiveDownloading: Boolean = false,
    pulseTrigger: Int = 0
) {
    val drawProgress = remember { Animatable(0f) }
    val bounceScale = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        drawProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
        )
    }

    LaunchedEffect(pulseTrigger) {
        if (pulseTrigger > 0) {
            bounceScale.animateTo(1.12f, tween(130))
            bounceScale.animateTo(
                1f,
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
            )
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "velo_neon_cycle")
    val breathAlpha by infiniteTransition.animateFloat(
        initialValue = 0.28f,
        targetValue = if (isActiveDownloading) 0.92f else 0.58f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isActiveDownloading) 1200 else 2400,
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
            animation = tween(durationMillis = 3000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_phase"
    )

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary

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
            val strokeW = w * 0.165f

            // Calm neon ambient aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        CalmNeonMint.copy(alpha = breathAlpha * 0.36f),
                        CalmNeonViolet.copy(alpha = breathAlpha * 0.18f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.5f, h * 0.56f),
                    radius = w * 0.72f
                ),
                radius = w * 0.72f,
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

            // Subtle outer neon bloom stroke behind the main V
            drawPath(
                path = leftPartial,
                color = CalmNeonMint.copy(alpha = breathAlpha * 0.28f),
                style = Stroke(width = strokeW * 1.65f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            if (rightProgress > 0f) {
                drawPath(
                    path = rightPartial,
                    color = CalmNeonViolet.copy(alpha = breathAlpha * 0.26f),
                    style = Stroke(width = strokeW * 1.65f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // Main converging V strokes with soft traveling highlight
            val highlightOffset = (shimmerPhase * 1.4f - 0.2f)
            drawPath(
                path = leftPartial,
                brush = Brush.linearGradient(
                    colors = listOf(
                        primaryColor,
                        CalmNeonMint,
                        Color.White.copy(alpha = 0.55f + breathAlpha * 0.25f),
                        CalmNeonMint
                    ),
                    start = Offset(0f, h * highlightOffset),
                    end = Offset(w * 0.5f, h * (highlightOffset + 0.6f))
                ),
                style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            if (rightProgress > 0f) {
                drawPath(
                    path = rightPartial,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            secondaryColor,
                            CalmNeonViolet,
                            Color.White.copy(alpha = 0.45f + breathAlpha * 0.2f),
                            CalmNeonViolet
                        ),
                        start = Offset(w, h * highlightOffset),
                        end = Offset(w * 0.5f, h * (highlightOffset + 0.6f))
                    ),
                    style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // Glowing neon drop point below the vertex
            if (drawProgress.value > 0.72f) {
                val dotFraction = ((drawProgress.value - 0.72f) / 0.28f).coerceIn(0f, 1f)
                val dotCenter = Offset(w * 0.50f, h * 0.86f)
                drawCircle(
                    color = CalmNeonMint.copy(alpha = breathAlpha * 0.42f * dotFraction),
                    radius = w * 0.12f * dotFraction,
                    center = dotCenter
                )
                drawCircle(
                    color = primaryColor.copy(alpha = (0.7f + breathAlpha * 0.3f) * dotFraction),
                    radius = w * 0.062f * dotFraction,
                    center = dotCenter
                )
            }
        }
    }
}

/**
 * Clean brand header without tagline below the logo, per user preference.
 */
@Composable
fun VeloBrandHeader(
    isActiveDownloading: Boolean,
    activeCount: Int,
    modifier: Modifier = Modifier,
    trailingContent: @Composable () -> Unit = {}
) {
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
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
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
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = JakartaFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }
        trailingContent()
    }
}

/**
 * Calm-neon integrated progress bar with gentle gradient glow and smooth indeterminate pulse.
 */
@Composable
fun VeloNeonProgressBar(
    progress: Float?,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    secondaryAccent: Color = MaterialTheme.colorScheme.secondary,
    modifier: Modifier = Modifier,
    height: Dp = 7.dp
) {
    val infinite = rememberInfiniteTransition(label = "neon_progress")
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_pos"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
    ) {
        if (progress != null) {
            val clamped = progress.coerceIn(0f, 1f)
            Canvas(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                val fillW = size.width * clamped
                if (fillW > 0f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(accentColor, secondaryAccent)
                        ),
                        size = Size(fillW, size.height),
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                    )
                }
            }
        } else {
            Canvas(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                val barW = size.width * 0.38f
                val startX = (size.width + barW) * pulse - barW
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            accentColor.copy(alpha = 0.85f),
                            secondaryAccent.copy(alpha = 0.9f),
                            Color.Transparent
                        ),
                        startX = startX,
                        endX = startX + barW
                    ),
                    topLeft = Offset(startX.coerceAtLeast(0f), 0f),
                    size = Size(barW.coerceAtMost(size.width), size.height),
                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                )
            }
        }
    }
}
