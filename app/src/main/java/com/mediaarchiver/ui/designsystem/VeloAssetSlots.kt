package com.mediaarchiver.ui.designsystem

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Named Rive / Lottie asset slots matching asset_contract in velo-design-tokens.json.
 * Every slot renders a clean Compose fallback animation with zero external files and
 * freezes cleanly on a static frame when motion is disabled.
 */
object VeloAssetSlots {

    @Composable
    fun DownloadProgress(
        modifier: Modifier = Modifier,
        size: Dp = 28.dp,
        tint: Color = VeloDS.sections.downloads.primary
    ) {
        val reduceMotion = VeloDS.reduceMotion
        val phase = if (reduceMotion) 0.5f else {
            val inf = rememberInfiniteTransition(label = "anim_download_progress")
            val v by inf.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
                label = "dl_phase"
            )
            v
        }
        Canvas(modifier = modifier.size(size)) {
            val w = this.size.width
            val h = this.size.height
            val sw = w * 0.11f
            val dy = (phase - 0.5f) * h * 0.16f
            drawLine(tint, Offset(w * 0.5f, h * 0.16f + dy), Offset(w * 0.5f, h * 0.62f + dy), sw, StrokeCap.Round)
            val arrow = Path().apply {
                moveTo(w * 0.30f, h * 0.44f + dy)
                lineTo(w * 0.50f, h * 0.64f + dy)
                lineTo(w * 0.70f, h * 0.44f + dy)
            }
            drawPath(arrow, tint, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawLine(tint, Offset(w * 0.20f, h * 0.82f), Offset(w * 0.80f, h * 0.82f), sw, StrokeCap.Round)
        }
    }

    @Composable
    fun SuccessCheck(
        modifier: Modifier = Modifier,
        size: Dp = 32.dp,
        tint: Color = VeloDS.states.success
    ) {
        val reduceMotion = VeloDS.reduceMotion
        val pulse = if (reduceMotion) 1f else {
            val inf = rememberInfiniteTransition(label = "anim_success_check")
            val v by inf.animateFloat(
                initialValue = 0.92f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "ok_pulse"
            )
            v
        }
        Canvas(modifier = modifier.size(size)) {
            val cx = this.size.width * 0.5f
            val cy = this.size.height * 0.5f
            drawCircle(tint.copy(alpha = 0.18f), radius = this.size.minDimension * 0.46f * pulse, center = Offset(cx, cy))
            drawCircle(tint, radius = this.size.minDimension * 0.36f, center = Offset(cx, cy), style = Stroke(this.size.minDimension * 0.08f))
            val check = Path().apply {
                moveTo(cx - this@Canvas.size.width * 0.15f, cy + this@Canvas.size.height * 0.01f)
                lineTo(cx - this@Canvas.size.width * 0.03f, cy + this@Canvas.size.height * 0.13f)
                lineTo(cx + this@Canvas.size.width * 0.17f, cy - this@Canvas.size.height * 0.11f)
            }
            drawPath(check, tint, style = Stroke(this.size.minDimension * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }

    @Composable
    fun EmptyLibrary(
        modifier: Modifier = Modifier,
        size: Dp = 56.dp,
        tint: Color = VeloDS.sections.library.primary
    ) {
        val reduceMotion = VeloDS.reduceMotion
        val bob = if (reduceMotion) 0f else {
            val inf = rememberInfiniteTransition(label = "anim_empty_library")
            val v by inf.animateFloat(
                initialValue = -3f,
                targetValue = 3f,
                animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "lib_bob"
            )
            v
        }
        Canvas(modifier = modifier.size(size)) {
            val w = this.size.width
            val h = this.size.height
            drawRoundRect(tint.copy(alpha = 0.14f), Offset(w * 0.14f, h * 0.24f + bob), Size(w * 0.72f, h * 0.56f), androidx.compose.ui.geometry.CornerRadius(w * 0.12f))
            drawRoundRect(tint, Offset(w * 0.18f, h * 0.28f + bob), Size(w * 0.64f, h * 0.48f), androidx.compose.ui.geometry.CornerRadius(w * 0.10f), style = Stroke(w * 0.055f))
            drawLine(tint, Offset(w * 0.30f, h * 0.45f + bob), Offset(w * 0.70f, h * 0.45f + bob), w * 0.045f, StrokeCap.Round)
            drawLine(tint.copy(alpha = 0.6f), Offset(w * 0.30f, h * 0.59f + bob), Offset(w * 0.56f, h * 0.59f + bob), w * 0.045f, StrokeCap.Round)
        }
    }

    @Composable
    fun EmptyDownloads(
        modifier: Modifier = Modifier,
        size: Dp = 56.dp,
        tint: Color = VeloDS.sections.downloads.primary
    ) {
        val reduceMotion = VeloDS.reduceMotion
        val bob = if (reduceMotion) 0f else {
            val inf = rememberInfiniteTransition(label = "anim_empty_downloads")
            val v by inf.animateFloat(
                initialValue = -3.5f,
                targetValue = 3.5f,
                animationSpec = infiniteRepeatable(tween(2000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "dl_empty_bob"
            )
            v
        }
        Canvas(modifier = modifier.size(size)) {
            val w = this.size.width
            val h = this.size.height
            drawCircle(tint.copy(alpha = 0.14f), radius = w * 0.44f, center = Offset(w * 0.5f, h * 0.5f))
            drawLine(tint, Offset(w * 0.5f, h * 0.24f + bob), Offset(w * 0.5f, h * 0.58f + bob), w * 0.065f, StrokeCap.Round)
            val arrow = Path().apply {
                moveTo(w * 0.35f, h * 0.44f + bob)
                lineTo(w * 0.50f, h * 0.60f + bob)
                lineTo(w * 0.65f, h * 0.44f + bob)
            }
            drawPath(arrow, tint, style = Stroke(w * 0.065f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawLine(tint, Offset(w * 0.28f, h * 0.72f), Offset(w * 0.72f, h * 0.72f), w * 0.065f, StrokeCap.Round)
        }
    }

    @Composable
    fun PremiumCrown(
        modifier: Modifier = Modifier,
        size: Dp = 28.dp,
        tint: Color = VeloDS.sections.premium.onPrimary
    ) {
        val reduceMotion = VeloDS.reduceMotion
        val glow = if (reduceMotion) 1f else {
            val inf = rememberInfiniteTransition(label = "anim_premium_crown")
            val v by inf.animateFloat(
                initialValue = 0.85f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "crown_glow"
            )
            v
        }
        Canvas(modifier = modifier.size(size)) {
            val w = this.size.width
            val h = this.size.height
            val crown = Path().apply {
                moveTo(w * 0.16f, h * 0.72f)
                lineTo(w * 0.12f, h * 0.34f)
                lineTo(w * 0.34f, h * 0.52f)
                lineTo(w * 0.50f, h * 0.24f)
                lineTo(w * 0.66f, h * 0.52f)
                lineTo(w * 0.88f, h * 0.34f)
                lineTo(w * 0.84f, h * 0.72f)
                close()
            }
            drawPath(crown, tint.copy(alpha = glow), style = Stroke(w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawLine(tint.copy(alpha = glow), Offset(w * 0.22f, h * 0.82f), Offset(w * 0.78f, h * 0.82f), w * 0.085f, StrokeCap.Round)
        }
    }

    @Composable
    fun ErrorRetry(
        modifier: Modifier = Modifier,
        size: Dp = 44.dp,
        tint: Color = VeloDS.states.error
    ) {
        val reduceMotion = VeloDS.reduceMotion
        val alpha = if (reduceMotion) 1f else {
            val inf = rememberInfiniteTransition(label = "anim_error_retry")
            val v by inf.animateFloat(
                initialValue = 0.75f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "err_pulse"
            )
            v
        }
        Canvas(modifier = modifier.size(size)) {
            val w = this.size.width
            val h = this.size.height
            drawCircle(tint.copy(alpha = 0.14f * alpha), w * 0.44f, Offset(w * 0.5f, h * 0.5f))
            drawCircle(tint.copy(alpha = alpha), w * 0.34f, Offset(w * 0.5f, h * 0.5f), style = Stroke(w * 0.065f))
            drawLine(tint, Offset(w * 0.5f, h * 0.32f), Offset(w * 0.5f, h * 0.54f), w * 0.075f, StrokeCap.Round)
            drawCircle(tint, w * 0.045f, Offset(w * 0.5f, h * 0.65f))
        }
    }
}
