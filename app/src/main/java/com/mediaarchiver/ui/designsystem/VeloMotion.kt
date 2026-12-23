package com.mediaarchiver.ui.designsystem

import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

object VeloMotion {
    const val DURATION_MICRO = 140
    const val DURATION_SHORT = 190
    const val DURATION_MEDIUM = 260
    const val DURATION_ACCORDION = 280
    const val DURATION_SCREEN = 320
    const val DURATION_SHARED = 360

    /** Explicit spring physics tokens shared by all buttons, tabs, accordions, sheets, and cards. */
    const val DAMPING_PRESS = 0.58f
    const val STIFFNESS_PRESS = Spring.StiffnessMediumLow
    const val DAMPING_POP = 0.52f
    const val STIFFNESS_POP = Spring.StiffnessMedium
    const val DAMPING_ACCORDION = Spring.DampingRatioNoBouncy
    const val STIFFNESS_ACCORDION = Spring.StiffnessMediumLow
    const val DAMPING_SCREEN = 0.82f
    const val STIFFNESS_SCREEN = Spring.StiffnessMediumLow

    /**
     * Approved Premium pure-gold shine timings:
     * ONE vivid 2.3s sweep crossing inside every 4.8s cycle (calm rest between sweeps).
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
            dampingRatio = DAMPING_ACCORDION,
            stiffness = STIFFNESS_ACCORDION
        )

    fun <T> interactiveSpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = STIFFNESS_PRESS
        )

    fun <T> bouncySpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else spring(
            dampingRatio = DAMPING_PRESS,
            stiffness = STIFFNESS_PRESS
        )

    fun <T> popSpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else spring(
            dampingRatio = DAMPING_POP,
            stiffness = STIFFNESS_POP
        )

    fun accordionEnter(reduceMotion: Boolean): EnterTransition =
        if (reduceMotion) fadeIn(snap())
        else fadeIn(tween(DURATION_SHORT, easing = Easing)) +
            expandVertically(
                animationSpec = spring(dampingRatio = DAMPING_SCREEN, stiffness = STIFFNESS_SCREEN)
            )

    fun accordionExit(reduceMotion: Boolean): ExitTransition =
        if (reduceMotion) fadeOut(snap())
        else fadeOut(tween(DURATION_MICRO, easing = Easing)) +
            shrinkVertically(
                animationSpec = tween(DURATION_SHORT, easing = Easing)
            )

    fun tabContentTransition(reduceMotion: Boolean, isRtl: Boolean = false): ContentTransform {
        if (reduceMotion) {
            return fadeIn(snap()) togetherWith fadeOut(snap())
        }
        val slideOffset = if (isRtl) -24 else 24
        return (fadeIn(tween(DURATION_SHORT, easing = Easing)) +
            slideInHorizontally(spring<IntOffset>(dampingRatio = DAMPING_SCREEN, stiffness = STIFFNESS_SCREEN)) { slideOffset } +
            scaleIn(spring(dampingRatio = 0.78f, stiffness = STIFFNESS_PRESS), initialScale = 0.985f)) togetherWith
            (fadeOut(tween(DURATION_MICRO, easing = Easing)) +
                slideOutHorizontally(tween(DURATION_MICRO, easing = Easing)) { -slideOffset / 2 } +
                scaleOut(tween(DURATION_MICRO, easing = Easing), targetScale = 0.985f))
    }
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
            val band = 0.34f * span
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
                        0.36f to goldPeak.copy(alpha = 0f),
                        0.50f to goldPeak.copy(alpha = 0.98f),
                        0.64f to goldPeak.copy(alpha = 0f),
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
    if (reduceMotion || index > 12) return@composed this
    val fullMotion = VeloDS.motionLevel == "full"
    if (!fullMotion) return@composed this
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay((index * 28L).coerceAtMost(240L))
        visible = true
    }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = VeloMotion.shortTween(false),
        label = "stagger_alpha"
    )
    val offsetY by animateFloatAsState(
        targetValue = if (visible) 0f else 22f,
        animationSpec = VeloMotion.bouncySpring(false),
        label = "stagger_y"
    )
    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.96f,
        animationSpec = VeloMotion.bouncySpring(false),
        label = "stagger_scale"
    )
    graphicsLayer {
        this.alpha = alpha
        translationY = offsetY
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Gentle permanent idle breathing animation for primary 3D actions and hero CTAs.
 * Automatically disables when reduceMotion is active or motionLevel != "full".
 */
fun Modifier.veloIdleBreath(
    enabled: Boolean = true,
    amplitude: Float = 0.015f,
    periodMs: Int = 2800,
    phaseMs: Int = 0
): Modifier = composed {
    val reduceMotion = VeloDS.reduceMotion
    if (!enabled || reduceMotion || VeloDS.motionLevel != "full") return@composed this
    val infinite = rememberInfiniteTransition(label = "velo_idle_breath")
    val scale by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1f + amplitude,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = periodMs / 2, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
            initialStartOffset = StartOffset(phaseMs)
        ),
        label = "idle_breath_scale"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Gentle permanent idle vertical micro-float for 3D icon badges, active tab icons, and crowns.
 * Automatically disables when reduceMotion is active or motionLevel != "full".
 */
fun Modifier.veloIdleFloat(
    enabled: Boolean = true,
    amplitudeDp: Float = 1.6f,
    periodMs: Int = 3000,
    phaseMs: Int = 0
): Modifier = composed {
    val reduceMotion = VeloDS.reduceMotion
    if (!enabled || reduceMotion || VeloDS.motionLevel != "full") return@composed this
    val infinite = rememberInfiniteTransition(label = "velo_idle_float")
    val offsetY by infinite.animateFloat(
        initialValue = -amplitudeDp,
        targetValue = amplitudeDp,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = periodMs / 2, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
            initialStartOffset = StartOffset(phaseMs)
        ),
        label = "idle_float_y"
    )
    graphicsLayer {
        translationY = offsetY * density
    }
}

class VeloHaptics(
    private val haptic: HapticFeedback,
    private val view: View?,
    private val enabled: Boolean
) {
    fun tap() {
        if (!enabled) return
        val performed = runCatching {
            view?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) == true
        }.getOrDefault(false)
        if (!performed) {
            runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        }
    }

    fun tick() {
        if (!enabled) return
        val performed = runCatching {
            view?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) == true
        }.getOrDefault(false)
        if (!performed) {
            runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        }
    }

    fun confirm() {
        if (!enabled) return
        val performed = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                view?.performHapticFeedback(HapticFeedbackConstants.CONFIRM) == true
            } else {
                false
            }
        }.getOrDefault(false)
        if (!performed) {
            runCatching { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
        }
    }

    fun success() = confirm()

    fun warning() {
        if (!enabled) return
        val performed = runCatching {
            view?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) == true
        }.getOrDefault(false)
        if (!performed) {
            runCatching { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
        }
    }

    fun destructive() {
        if (!enabled) return
        val performed = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                view?.performHapticFeedback(HapticFeedbackConstants.REJECT) == true
            } else {
                view?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) == true
            }
        }.getOrDefault(false)
        if (!performed) {
            runCatching { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
        }
    }
}

@Composable
fun rememberVeloHaptics(): VeloHaptics {
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current
    val enabled = VeloDS.hapticsEnabled
    return remember(haptic, view, enabled) { VeloHaptics(haptic, view, enabled) }
}

private data class CelebrationParticle(
    val angleRad: Float,
    val speed: Float,
    val sizeDp: Float,
    val color: Color,
    val isCircle: Boolean,
    val spinDeg: Float
)

/**
 * Lightweight, non-blocking Duolingo/Mimo-style celebration burst when a download completes.
 * Renders golden + section-tinted confetti particles and a bouncy checkmark pop,
 * then clears automatically. Skipped cleanly when reduce-motion or motionLevel != "full".
 */
@Composable
fun VeloCelebrationBurst(
    triggerKey: Int,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = VeloDS.states.success,
    isGoldPremium: Boolean = false
) {
    val reduceMotion = VeloDS.reduceMotion
    val fullMotion = !reduceMotion && VeloDS.motionLevel == "full"
    val progress = remember { Animatable(0f) }

    val particles = remember(accentColor, isGoldPremium) {
        val palette = if (isGoldPremium) {
            listOf(
                Color(0xFFFFF8D6),
                Color(0xFFF6C453),
                Color(0xFFE3A81C),
                Color(0xFFD99A16),
                Color(0xFFFFDF80),
                Color(0xFFB97E10)
            )
        } else {
            listOf(
                VeloDS.sections.premium.primary,
                Color(0xFFF6C453),
                VeloDS.states.success,
                VeloDS.sections.homeCapture.primary,
                accentColor,
                VeloDS.sections.library.primary,
                VeloDS.sections.tools.primary
            )
        }
        val count = if (isGoldPremium) 38 else 22
        List(count) { idx ->
            val angle = (idx * (360f / count) + (idx % 3) * 6f) * (Math.PI / 180.0)
            CelebrationParticle(
                angleRad = angle.toFloat(),
                speed = if (isGoldPremium) 0.50f + (idx % 6) * 0.16f else 0.62f + (idx % 5) * 0.14f,
                sizeDp = if (isGoldPremium) {
                    if (idx % 3 == 0) 11f else 7.5f
                } else {
                    if (idx % 3 == 0) 8f else 6f
                },
                color = palette[idx % palette.size],
                isCircle = idx % 2 == 0,
                spinDeg = if (idx % 2 == 0) 240f else -300f
            )
        }
    }

    LaunchedEffect(triggerKey) {
        if (triggerKey <= 0) return@LaunchedEffect
        if (!fullMotion) {
            onFinished()
            return@LaunchedEffect
        }
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = if (isGoldPremium) 1500 else 950,
                easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
            )
        )
        onFinished()
    }

    if (triggerKey <= 0 || !fullMotion || progress.value >= 1f) return

    val t = progress.value
    val badgeFill = if (isGoldPremium) Color(0xFFE3A81C) else VeloDS.states.success
    val badgeLip = if (isGoldPremium) Color(0xFF8A5A00) else veloLipColor(VeloDS.states.success)
    val badgeGlyph = if (isGoldPremium) Color(0xFF3E2200) else Color.White

    Canvas(modifier = modifier.fillMaxSize()) {
        val cx = size.width * 0.5f
        val cy = size.height * if (isGoldPremium) 0.36f else 0.24f
        val maxRadius = size.minDimension * if (isGoldPremium) 0.48f else 0.36f
        val fade = (1f - ((t - 0.55f) / 0.45f).coerceIn(0f, 1f))

        // Expanding celebratory ring + bouncy badge pop
        val badgeScale = when {
            t < 0.22f -> (t / 0.22f) * 1.24f
            t < 0.40f -> 1.24f - ((t - 0.22f) / 0.18f) * 0.24f
            else -> 1f
        }
        val badgeRadius = (if (isGoldPremium) 34.dp else 26.dp).toPx() * badgeScale
        if (isGoldPremium) {
            drawCircle(
                color = Color(0xFFFFF8D6).copy(alpha = 0.28f * fade),
                radius = badgeRadius * (1.4f + t * 1.4f),
                center = Offset(cx, cy)
            )
        }
        drawCircle(
            color = badgeFill.copy(alpha = (if (isGoldPremium) 0.32f else 0.22f) * fade),
            radius = badgeRadius * (1.2f + t * 0.7f),
            center = Offset(cx, cy)
        )
        drawCircle(
            color = badgeLip.copy(alpha = fade),
            radius = badgeRadius,
            center = Offset(cx, cy + 3.5.dp.toPx() * badgeScale)
        )
        drawCircle(
            color = badgeFill.copy(alpha = fade),
            radius = badgeRadius,
            center = Offset(cx, cy)
        )
        if (isGoldPremium) {
            // Golden crown glyph inside badge
            val crownW = badgeRadius * 1.05f
            val crownH = badgeRadius * 0.68f
            val crownPath = Path().apply {
                moveTo(cx - crownW * 0.5f, cy + crownH * 0.42f)
                lineTo(cx - crownW * 0.58f, cy - crownH * 0.28f)
                lineTo(cx - crownW * 0.22f, cy + crownH * 0.04f)
                lineTo(cx, cy - crownH * 0.52f)
                lineTo(cx + crownW * 0.22f, cy + crownH * 0.04f)
                lineTo(cx + crownW * 0.58f, cy - crownH * 0.28f)
                lineTo(cx + crownW * 0.5f, cy + crownH * 0.42f)
                close()
            }
            drawPath(path = crownPath, color = Color(0xFFFFF8D6).copy(alpha = fade))
        } else {
            val checkPath = Path().apply {
                moveTo(cx - badgeRadius * 0.38f, cy + badgeRadius * 0.02f)
                lineTo(cx - badgeRadius * 0.10f, cy + badgeRadius * 0.30f)
                lineTo(cx + badgeRadius * 0.42f, cy - badgeRadius * 0.26f)
            }
            drawPath(
                path = checkPath,
                color = badgeGlyph.copy(alpha = fade),
                style = Stroke(width = 4.5.dp.toPx() * badgeScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // Confetti burst radiating outward with gentle gravity
        particles.forEach { p ->
            val dist = maxRadius * p.speed * t
            val px = cx + cos(p.angleRad) * dist
            val py = cy + sin(p.angleRad) * dist + (t * t * (if (isGoldPremium) 58.dp else 44.dp).toPx())
            val pSize = p.sizeDp.dp.toPx() * (1f - t * 0.30f)
            val c = p.color.copy(alpha = fade)
            if (p.isCircle) {
                drawCircle(color = c, radius = pSize * 0.55f, center = Offset(px, py))
            } else {
                rotate(degrees = p.spinDeg * t, pivot = Offset(px, py)) {
                    drawRoundRect(
                        color = c,
                        topLeft = Offset(px - pSize * 0.65f, py - pSize * 0.35f),
                        size = Size(pSize * 1.3f, pSize * 0.7f),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                }
            }
        }
    }
}
