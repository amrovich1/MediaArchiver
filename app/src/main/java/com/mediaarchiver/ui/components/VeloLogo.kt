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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import com.mediaarchiver.ui.theme.CalmNeonMint
import com.mediaarchiver.ui.theme.CalmNeonViolet
import com.mediaarchiver.ui.theme.JakartaFontFamily
import com.mediaarchiver.ui.theme.str

/**
 * Animated geometric "V" monogram logo for Velo.
 * - Draws in smoothly on launch using PathMeasure.
 * - Gently breathes with a calm mint/violet aura when downloads are active.
 * - Bounces gently when a new download completes.
 */
@Composable
fun VeloLogo(
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    isActiveDownloading: Boolean = false,
    pulseTrigger: Int = 0
) {
    val drawProgress = remember { Animatable(0f) }
    val bounceScale = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        drawProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
        )
    }

    LaunchedEffect(pulseTrigger) {
        if (pulseTrigger > 0) {
            bounceScale.animateTo(1.14f, tween(140))
            bounceScale.animateTo(
                1f,
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
            )
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "velo_logo_glow")
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_alpha"
    )
    val activeAura = if (isActiveDownloading) glowPulse else 0.22f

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
            val strokeW = w * 0.17f

            // Subtle ambient glow halo behind the V vertex
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        CalmNeonMint.copy(alpha = activeAura * 0.42f),
                        CalmNeonViolet.copy(alpha = activeAura * 0.16f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.5f, h * 0.58f),
                    radius = w * 0.65f
                ),
                radius = w * 0.65f,
                center = Offset(w * 0.5f, h * 0.58f)
            )

            // Left converging stroke (mint cyan)
            val leftPath = Path().apply {
                moveTo(w * 0.20f, h * 0.22f)
                quadraticTo(w * 0.29f, h * 0.34f, w * 0.50f, h * 0.72f)
            }

            // Right converging stroke (soft violet)
            val rightPath = Path().apply {
                moveTo(w * 0.80f, h * 0.22f)
                quadraticTo(w * 0.71f, h * 0.34f, w * 0.56f, h * 0.60f)
            }

            val leftMeasure = PathMeasure().apply { setPath(leftPath, false) }
            val rightMeasure = PathMeasure().apply { setPath(rightPath, false) }

            val leftPartial = Path()
            leftMeasure.getSegment(0f, leftMeasure.length * drawProgress.value, leftPartial, true)

            val rightProgress = ((drawProgress.value - 0.15f) / 0.85f).coerceIn(0f, 1f)
            val rightPartial = Path()
            rightMeasure.getSegment(0f, rightMeasure.length * rightProgress, rightPartial, true)

            drawPath(
                path = leftPartial,
                brush = Brush.linearGradient(
                    colors = listOf(primaryColor, CalmNeonMint),
                    start = Offset(0f, 0f),
                    end = Offset(w * 0.5f, h * 0.75f)
                ),
                style = Stroke(
                    width = strokeW,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            if (rightProgress > 0f) {
                drawPath(
                    path = rightPartial,
                    brush = Brush.linearGradient(
                        colors = listOf(secondaryColor, CalmNeonViolet),
                        start = Offset(w, 0f),
                        end = Offset(w * 0.5f, h * 0.65f)
                    ),
                    style = Stroke(
                        width = strokeW,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            // Glowing drop point below the V vertex
            if (drawProgress.value > 0.75f) {
                val dotFraction = ((drawProgress.value - 0.75f) / 0.25f).coerceIn(0f, 1f)
                val dotCenter = Offset(w * 0.50f, h * 0.86f)
                drawCircle(
                    color = primaryColor.copy(alpha = dotFraction * (0.6f + activeAura * 0.4f)),
                    radius = (w * 0.065f) * dotFraction,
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
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    VeloLogo(
                        size = 40.dp,
                        isActiveDownloading = isActiveDownloading,
                        pulseTrigger = activeCount,
                        modifier = Modifier.padding(4.dp)
                    )
                }
                Column {
                    Text(
                        text = str(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = JakartaFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = str(R.string.app_tagline),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        trailingContent()
    }
}
