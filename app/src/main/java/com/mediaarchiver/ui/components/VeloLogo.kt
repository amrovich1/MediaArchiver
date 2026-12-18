package com.mediaarchiver.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mediaarchiver.R
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloEnglishFamily
import com.mediaarchiver.ui.designsystem.VeloLinearProgress
import com.mediaarchiver.ui.designsystem.VeloMotion
import com.mediaarchiver.ui.theme.str

/**
 * Richer Velo brand mark from identity pack v4:
 * - V forms the download-arrow head (two distinct arms, two tones)
 * - Arrow shaft cleanly separated above the V
 * - Save tray/base cleanly separated below the V
 * - Zero element overlap, never mirrored in RTL, recolorable (Free Turquoise / Premium Gold)
 * - Slow clear light sweep (2.3s inside 4.8s cycle) visible in Light & Dark, Arabic & English
 */
@Composable
fun VeloLogo(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    isGold: Boolean = VeloDS.logoIsGold,
    isActiveDownloading: Boolean = false,
    @Suppress("UNUSED_PARAMETER") pulseTrigger: Int = 0
) {
    val reduceMotion = VeloDS.reduceMotion
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl

    val cycle = if (reduceMotion) {
        -1f
    } else {
        val infinite = rememberInfiniteTransition(label = "velo_logo_shine")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = VeloMotion.GOLD_SWEEP_CYCLE_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "logo_shine_phase"
        )
        p
    }

    val tileStart = if (isGold) Color(0xFFF6D365) else Color(0xFF00CDBE)
    val tileMid = if (isGold) Color(0xFFD4A017) else Color(0xFF00B8A9)
    val tileEnd = if (isGold) Color(0xFFB8860B) else Color(0xFF008F80)
    val shinePeak = if (isGold) Color(0xFFFFF4BD) else Color(0xFFCBFFF9)

    val primaryMark = if (isGold) Color(0xFF3A2A00) else Color(0xFFFFFFFF)
    val secondaryArm = if (isGold) Color(0xFF5D4300) else Color(0xFFD8FFF9)

    // Never mirror the logo itself in RTL
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(size * 0.27f))
                .semantics { contentDescription = "Velo Logo" },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = this.size.width
                val h = this.size.height
                val r = w * 0.27f

                // Rounded tile background gradient
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(tileStart, tileMid, tileEnd),
                        start = Offset.Zero,
                        end = Offset(w, h)
                    ),
                    cornerRadius = CornerRadius(r, r)
                )

                // Slow directional light sweep inside app (2.3s sweep inside 4.8s cycle)
                if (cycle in 0f..VeloMotion.GOLD_SWEEP_ACTIVE_FRACTION) {
                    val rawT = (cycle / VeloMotion.GOLD_SWEEP_ACTIVE_FRACTION).coerceIn(0f, 1f)
                    val t = rawT * rawT * (3f - 2f * rawT)
                    val span = w + h
                    val c = -0.35f * span + t * (1.70f * span)
                    val band = 0.26f * span
                    val sPt = if (isRtl) Offset(w - (c - band) * 0.6f, (c - band) * 0.6f)
                    else Offset((c - band) * 0.6f, (c - band) * 0.6f)
                    val ePt = if (isRtl) Offset(w - (c + band) * 0.6f, (c + band) * 0.6f)
                    else Offset((c + band) * 0.6f, (c + band) * 0.6f)
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.35f to shinePeak.copy(alpha = if (isActiveDownloading) 0.42f else 0.28f),
                                0.50f to shinePeak.copy(alpha = if (isActiveDownloading) 0.68f else 0.52f),
                                0.65f to shinePeak.copy(alpha = if (isActiveDownloading) 0.42f else 0.28f),
                                1.0f to Color.Transparent
                            ),
                            start = sPt,
                            end = ePt
                        ),
                        cornerRadius = CornerRadius(r, r)
                    )
                }

                // 1) Distinct arrow shaft above the V (clear vertical gap before V vertex)
                val sw = (w * 0.10f).coerceAtLeast(1.8f)
                drawLine(
                    color = primaryMark.copy(alpha = 0.94f),
                    start = Offset(w * 0.50f, h * 0.14f),
                    end = Offset(w * 0.50f, h * 0.30f),
                    strokeWidth = sw * 0.82f,
                    cap = StrokeCap.Round
                )

                // 2) Two-tone V forming the download-arrow head (separate left & right arms)
                val leftArm = Path().apply {
                    moveTo(w * 0.20f, h * 0.30f)
                    lineTo(w * 0.47f, h * 0.68f)
                }
                val rightArm = Path().apply {
                    moveTo(w * 0.80f, h * 0.30f)
                    lineTo(w * 0.53f, h * 0.68f)
                }
                drawPath(
                    path = leftArm,
                    color = primaryMark,
                    style = Stroke(width = sw * 1.28f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = rightArm,
                    color = secondaryArm,
                    style = Stroke(width = sw * 1.28f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // 3) Distinct save tray/base cleanly below the V (no overlap)
                val trayPath = Path().apply {
                    moveTo(w * 0.21f, h * 0.72f)
                    lineTo(w * 0.21f, h * 0.79f)
                    quadraticTo(w * 0.21f, h * 0.83f, w * 0.26f, h * 0.83f)
                    lineTo(w * 0.74f, h * 0.83f)
                    quadraticTo(w * 0.79f, h * 0.83f, w * 0.79f, h * 0.79f)
                    lineTo(w * 0.79f, h * 0.72f)
                }
                drawPath(
                    path = trayPath,
                    color = primaryMark.copy(alpha = 0.92f),
                    style = Stroke(width = sw * 0.88f, cap = StrokeCap.Round, join = StrokeJoin.Round)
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
    greetingText: String? = null,
    trailingContent: @Composable () -> Unit = {}
) {
    val colors = VeloDS.colors
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f, fill = false)
        ) {
            VeloLogo(
                size = 44.dp,
                isActiveDownloading = isActiveDownloading,
                pulseTrigger = activeCount
            )
            Column(verticalArrangement = Arrangement.Center) {
                Text(
                    text = str(R.string.app_name),
                    style = VeloDS.type.headline.copy(
                        fontFamily = VeloEnglishFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 21.sp,
                        lineHeight = 24.sp
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                if (!greetingText.isNullOrBlank()) {
                    Text(
                        text = greetingText,
                        style = VeloDS.type.caption,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        trailingContent()
    }
}

@Composable
fun VeloNeonProgressBar(
    progress: Float?,
    accentColor: Color = VeloDS.sections.downloads.primary,
    @Suppress("UNUSED_PARAMETER") secondaryAccent: Color = VeloDS.sections.downloads.gradientEnd,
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
