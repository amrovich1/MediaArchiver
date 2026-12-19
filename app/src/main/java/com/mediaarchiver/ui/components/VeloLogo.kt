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
 * - Slow clear light sweep (2s sweep inside 5s cycle) visible in Light & Dark, Arabic & English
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
                animation = tween(durationMillis = VeloMotion.LOGO_SHINE_CYCLE_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "logo_shine_phase"
        )
        p
    }

    val shinePeak = if (isGold) Color(0xFFFFF4BD) else Color(0xFFCBFFF9)

    val primaryMark = if (isGold) Color(0xFF3B1D02) else Color(0xFFFFFFFF)
    val secondaryArm = if (isGold) Color(0xFF6B3A08) else Color(0xFFB8F3E8)

    // Never mirror the logo itself in RTL
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(size * (17f / 64f)))
                .semantics { contentDescription = "Velo Logo" },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = this.size.width
                val h = this.size.height
                val r = w * (17f / 64f)

                // Rounded tile background gradient (identity hue, slightly darker for contrast)
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colorStops = if (isGold) arrayOf(
                            0f to Color(0xFF794F00), 0.45f to Color(0xFFBF8813),
                            0.78f to Color(0xFFD8AC49), 1f to Color(0xFFA36F0E)
                        ) else arrayOf(
                            0f to Color(0xFF00B8A3), 0.55f to Color(0xFF00867A), 1f to Color(0xFF0265A1)
                        ),
                        start = Offset.Zero,
                        end = Offset(w, h)
                    ),
                    cornerRadius = CornerRadius(r, r)
                )

                // Slow directional light sweep inside app (2s sweep inside 5s cycle)
                if (cycle in 0f..VeloMotion.LOGO_SHINE_ACTIVE_FRACTION) {
                    val rawT = (cycle / VeloMotion.LOGO_SHINE_ACTIVE_FRACTION).coerceIn(0f, 1f)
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

                // Identity 64-grid filled faceted V (arms meet at one vertex), shaft above, tray below
                fun gx(v: Float) = w * v / 64f
                fun gy(v: Float) = h * v / 64f
                drawRoundRect(
                    color = primaryMark,
                    topLeft = Offset(gx(29.2f), gy(9.5f)),
                    size = Size(gx(5.6f), gy(14.5f)),
                    cornerRadius = CornerRadius(gx(2.8f), gy(2.8f))
                )
                val leftArm = Path().apply {
                    moveTo(gx(12f), gy(14f)); lineTo(gx(21f), gy(14f))
                    lineTo(gx(32f), gy(34f)); lineTo(gx(32f), gy(47f)); close()
                }
                val rightArm = Path().apply {
                    moveTo(gx(52f), gy(14f)); lineTo(gx(43f), gy(14f))
                    lineTo(gx(32f), gy(34f)); lineTo(gx(32f), gy(47f)); close()
                }
                drawPath(leftArm, primaryMark)
                drawPath(rightArm, secondaryArm)
                val trayPath = Path().apply {
                    moveTo(gx(15f), gy(49.5f)); lineTo(gx(15f), gy(53f))
                    quadraticTo(gx(15f), gy(55.5f), gx(17.5f), gy(55.5f))
                    lineTo(gx(46.5f), gy(55.5f))
                    quadraticTo(gx(49f), gy(55.5f), gx(49f), gy(53f))
                    lineTo(gx(49f), gy(49.5f))
                }
                drawPath(
                    trayPath, primaryMark,
                    style = Stroke(width = gx(4f), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.28f),
                    topLeft = Offset(gx(1.2f), gy(1.2f)),
                    size = Size(w - gx(2.4f), h - gy(2.4f)),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = gx(1.4f))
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
                        maxLines = 3,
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
