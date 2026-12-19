package com.mediaarchiver.ui.designsystem

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

object VeloMotion {
    const val DURATION_MICRO = 150
    const val DURATION_SHORT = 180
    const val DURATION_MEDIUM = 250
    const val DURATION_SCREEN = 300
    const val DURATION_SHARED = 350

    /**
     * Approved Premium pure-gold shine timings:
     * ONE sweep crossing ~2.3s inside a 4.8s cycle (no ping-pong, rest between sweeps).
     */
    const val GOLD_SWEEP_CYCLE_MS = 4800
    const val GOLD_SWEEP_ACTIVE_FRACTION = 2300f / 4800f

    /** Logo shine: ONE 2s sweep inside a 5s cycle (approved logo timing). */
    const val LOGO_SHINE_CYCLE_MS = 5000
    const val LOGO_SHINE_ACTIVE_FRACTION = 2000f / 5000f

    val Easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    fun <T> screenTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else tween(durationMillis = DURATION_SCREEN, easing = Easing)

    fun <T> shortTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else tween(durationMillis = DURATION_MICRO, easing = Easing)

    fun <T> gentleSpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        )

    fun <T> interactiveSpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        // Elegant, no bounce: critically damped settle.
        if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        )
}

@Composable
fun rememberSystemReduceMotion(userPrefReduceMotion: Boolean): Boolean {
    val context = LocalContext.current
    val systemScale = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
        }.getOrDefault(1f)
    }
    return userPrefReduceMotion || systemScale <= 0f
}

/**
 * Mandatory NO-BLUE press feedback modifier:
 * subtle scale (~0.97) on press with soft return; static when reduce-motion is active.
 */
fun Modifier.veloPressScale(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = 0.97f
): Modifier = composed {
    val reduceMotion = VeloDS.reduceMotion
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduceMotion) pressedScale else 1f,
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "velo_press_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Pure gold sheen sweep modifier — NO grey edge at any point in the cycle.
 * Direction follows reading direction: LTR NW -> SE, RTL NE -> SW.
 * Sweeps over ~2.3s then rests inside the 4.8s cycle; freezes when reduce-motion is enabled.
 */
fun Modifier.veloGoldSweep(
    cornerRadius: Dp = VeloRadii.lg,
    enabled: Boolean = true
): Modifier = composed {
    val reduceMotion = VeloDS.reduceMotion
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl

    val cycleProgress = if (!enabled || reduceMotion) {
        -1f
    } else {
        val infinite = rememberInfiniteTransition(label = "velo_gold_sweep")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = VeloMotion.GOLD_SWEEP_CYCLE_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "gold_cycle"
        )
        p
    }

    // Identity five-stop gold base: fixed dark -> light in both languages;
    // only the shine travel direction follows reading direction.
    val goldBase = listOf(
        Color(0xFF8A5A00), Color(0xFFB97E10), Color(0xFFE3A81C),
        Color(0xFFF6C453), Color(0xFFD99A16)
    )
    val goldBaseMid = Color(0xFFE3A81C)
    val goldPeak = Color(0xFFFFF8D6)

    this.drawWithContent {
        val rPx = cornerRadius.toPx()
        // Always paint solid pure gold background first so edges never show grey/transparent gaps
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = goldBase,
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            ),
            cornerRadius = CornerRadius(rPx, rPx)
        )

        if (cycleProgress in 0f..VeloMotion.GOLD_SWEEP_ACTIVE_FRACTION) {
            val rawT = (cycleProgress / VeloMotion.GOLD_SWEEP_ACTIVE_FRACTION).coerceIn(0f, 1f)
            // Ease-in-out curve for realistic metallic sheen
            val t = rawT * rawT * (3f - 2f * rawT)
            val span = size.width + size.height
            val centerOffset = -0.35f * span + t * (1.70f * span)
            val band = 0.28f * span
            val startPos = if (isRtl) {
                Offset(size.width - (centerOffset - band) * 0.6f, (centerOffset - band) * 0.6f)
            } else {
                Offset((centerOffset - band) * 0.6f, (centerOffset - band) * 0.6f)
            }
            val endPos = if (isRtl) {
                Offset(size.width - (centerOffset + band) * 0.6f, (centerOffset + band) * 0.6f)
            } else {
                Offset((centerOffset + band) * 0.6f, (centerOffset + band) * 0.6f)
            }
            drawRoundRect(
                brush = Brush.linearGradient(
                    colorStops = arrayOf(
                        0.00f to goldBaseMid.copy(alpha = 0f),
                        0.39f to goldPeak.copy(alpha = 0f),
                        0.50f to goldPeak.copy(alpha = 0.95f),
                        0.61f to goldPeak.copy(alpha = 0f),
                        1.00f to goldBaseMid.copy(alpha = 0f)
                    ),
                    start = startPos,
                    end = endPos
                ),
                cornerRadius = CornerRadius(rPx, rPx)
            )
        }

        drawContent()
    }
}

/**
 * Staggered list item reveal that respects Reduce Motion.
 */
fun Modifier.veloStaggeredAppear(
    index: Int,
    reduceMotion: Boolean
): Modifier = composed {
    if (reduceMotion || index > 10) return@composed this
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay((index * 24L).coerceAtMost(200L))
        visible = true
    }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = VeloMotion.shortTween(false),
        label = "stagger_alpha"
    )
    val offsetY by animateFloatAsState(
        targetValue = if (visible) 0f else 16f,
        animationSpec = VeloMotion.gentleSpring(false),
        label = "stagger_y"
    )
    graphicsLayer {
        this.alpha = alpha
        translationY = offsetY
    }
}

class VeloHaptics(
    private val haptic: HapticFeedback,
    private val enabled: Boolean
) {
    fun tap() {
        if (!enabled) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun confirm() {
        if (!enabled) return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
}

@Composable
fun rememberVeloHaptics(): VeloHaptics {
    val haptic = LocalHapticFeedback.current
    val enabled = VeloDS.hapticsEnabled
    return remember(haptic, enabled) { VeloHaptics(haptic, enabled) }
}
