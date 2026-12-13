package com.mediaarchiver.ui.designsystem

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.delay

object VeloMotion {
    const val DURATION_SHORT = 200
    const val DURATION_MEDIUM = 250
    const val DURATION_SCREEN = 280

    val Easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    fun <T> screenTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else tween(durationMillis = DURATION_SCREEN, easing = Easing)

    fun <T> shortTween(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else tween(durationMillis = DURATION_SHORT, easing = Easing)

    fun <T> gentleSpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        )

    fun <T> interactiveSpring(reduceMotion: Boolean): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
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
 * Staggered list item reveal that respects Reduce Motion.
 */
fun Modifier.veloStaggeredAppear(
    index: Int,
    reduceMotion: Boolean
): Modifier = composed {
    if (reduceMotion || index > 10) return@composed this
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
        targetValue = if (visible) 0f else 18f,
        animationSpec = VeloMotion.gentleSpring(false),
        label = "stagger_y"
    )
    graphicsLayer {
        this.alpha = alpha
        translationY = offsetY
    }
}

class VeloHaptics(private val haptic: HapticFeedback) {
    fun tap() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun confirm() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
}

@Composable
fun rememberVeloHaptics(): VeloHaptics {
    val haptic = LocalHapticFeedback.current
    return remember(haptic) { VeloHaptics(haptic) }
}
