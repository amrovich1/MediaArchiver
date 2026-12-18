package com.mediaarchiver.ui.designsystem

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

/**
 * Reusable circled-(i) info affordance with a full 48dp touch target.
 * Tapping opens a short, non-technical bottom sheet explaining benefit, risk/harm, and use cases.
 */
@Composable
fun VeloInfoIconButton(
    title: String,
    benefit: String,
    risk: String? = null,
    useCase: String? = null,
    isArabic: Boolean = false,
    tint: Color = VeloDS.colors.textSecondary,
    modifier: Modifier = Modifier,
    testTag: String? = null
) {
    val colors = VeloDS.colors
    val haptics = rememberVeloHaptics()
    val interaction = remember { MutableInteractionSource() }
    var showSheet by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .veloPressScale(interaction)
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button
            ) {
                haptics.tap()
                showSheet = true
            }
            .semantics {
                contentDescription = if (isArabic) "معلومات عن $title" else "Info about $title"
            }
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Info,
            contentDescription = null,
            tint = tint.copy(alpha = 0.85f),
            modifier = Modifier.size(18.dp)
        )
    }

    if (showSheet) {
        VeloBottomSheet(
            visible = true,
            onDismiss = { showSheet = false }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
            ) {
                Text(
                    text = title,
                    style = VeloDS.type.title,
                    color = VeloDS.colors.textPrimary
                )
                InfoExplainRow(
                    label = if (isArabic) "الفائدة" else "Benefit",
                    body = benefit,
                    accent = VeloDS.states.success
                )
                if (!useCase.isNullOrBlank()) {
                    InfoExplainRow(
                        label = if (isArabic) "متى تستخدمه؟" else "When to use",
                        body = useCase,
                        accent = VeloDS.sections.homeCapture.primary
                    )
                }
                if (!risk.isNullOrBlank()) {
                    InfoExplainRow(
                        label = if (isArabic) "تنبيه" else "Caution",
                        body = risk,
                        accent = VeloDS.states.warning
                    )
                }
                Spacer(modifier = Modifier.height(VeloSpacing.xs))
                VeloButton(
                    text = if (isArabic) "فهمت" else "Got it",
                    fillWidth = true,
                    onClick = { showSheet = false }
                )
            }
        }
    }
}

@Composable
private fun InfoExplainRow(
    label: String,
    body: String,
    accent: Color
) {
    val colors = VeloDS.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(VeloRadii.md))
            .background(colors.surfaceHigh)
            .border(0.75.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(VeloRadii.md))
            .padding(VeloSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
            color = accent
        )
        Text(
            text = body,
            style = VeloDS.type.body,
            color = colors.textPrimary
        )
    }
}

/**
 * Instant Sun/Moon theme toggle button for top of Settings.
 * Shows Sun in light mode and Crescent Moon in dark mode; switches instantly with smooth transition.
 */
@Composable
fun VeloThemeToggleButton(
    isDark: Boolean,
    isArabic: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val interaction = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .veloPressScale(interaction)
            .clip(CircleShape)
            .background(colors.surface)
            .border(1.dp, colors.hairline.copy(alpha = 0.85f), CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button
            ) {
                haptics.tap()
                onToggle()
            }
            .semantics {
                contentDescription = if (isDark) {
                    if (isArabic) "التبديل إلى الوضع النهاري" else "Switch to Light Mode"
                } else {
                    if (isArabic) "التبديل إلى الوضع الليلي" else "Switch to Dark Mode"
                }
            }
            .testTag("settings_theme_toggle_button"),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = isDark,
            transitionSpec = {
                if (reduceMotion) {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                } else {
                    (fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.7f)) togetherWith
                        (fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.7f))
                }
            },
            label = "sun_moon_toggle"
        ) { dark ->
            Icon(
                imageVector = if (dark) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                contentDescription = null,
                tint = if (dark) VeloDS.sections.premium.gradientStart else VeloDS.sections.tools.primary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/**
 * Full circular rotating 4-color Google conic ring pill button (no edge clipping).
 * Rotation direction reverses between RTL (Arabic) and LTR (English).
 * Respects reduce-motion. Never forces sign-in.
 */
@Composable
fun VeloGoogleRingPill(
    isSignedIn: Boolean,
    displayLabel: String,
    avatarUrl: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "home_google_signin_pill"
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl
    val haptics = rememberVeloHaptics()
    val interaction = remember { MutableInteractionSource() }

    val angle = if (reduceMotion) {
        0f
    } else {
        val inf = rememberInfiniteTransition(label = "google_conic_ring")
        val a by inf.animateFloat(
            initialValue = 0f,
            targetValue = if (isRtl) -360f else 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "google_ring_angle"
        )
        a
    }

    val g = VeloDS.google
    val ringColors = remember {
        listOf(g.blue, g.red, g.yellow, g.green, g.blue)
    }

    // Outer padding prevents any clipping; pill clips a rotating full-coverage conic circle so corners stay crisp
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .veloPressScale(interaction)
            .padding(2.dp)
            .clip(RoundedCornerShape(VeloRadii.pill))
            .drawBehind {
                val center = Offset(size.width / 2f, size.height / 2f)
                val coverRadius = kotlin.math.hypot(size.width, size.height) * 0.6f
                val sweepBrush = Brush.sweepGradient(
                    colors = ringColors,
                    center = center
                )
                rotate(degrees = angle, pivot = center) {
                    drawCircle(
                        brush = sweepBrush,
                        radius = coverRadius,
                        center = center
                    )
                }
            }
            .padding(2.4.dp)
            .clip(RoundedCornerShape(VeloRadii.pill))
            .background(colors.surface)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button
            ) {
                haptics.tap()
                onClick()
            }
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Text(
                text = displayLabel,
                style = VeloDS.type.caption.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                ),
                color = colors.textPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            // Trailing side (opposite text start), mirrors automatically in RTL vs LTR
            RingedGoogleMark(
                avatarUrl = if (isSignedIn) avatarUrl else "",
                size = 24.dp
            )
        }
    }
}

/**
 * Circular Google "G" mark wrapped in a complete, unclipped 4-color ring (or signed-in avatar).
 */
@Composable
fun RingedGoogleMark(
    avatarUrl: String = "",
    size: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    val g = VeloDS.google
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (colors.isDark) Color(0xFF1D2330) else Color.White)
            .border(
                width = 1.6.dp,
                brush = Brush.sweepGradient(listOf(g.blue, g.red, g.yellow, g.green, g.blue)),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (avatarUrl.isNotBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = null,
                modifier = Modifier
                    .size(size - 3.dp)
                    .clip(CircleShape)
            )
        } else {
            Canvas(modifier = Modifier.size(size * 0.56f)) {
                val w = this.size.width
                val h = this.size.height
                val stroke = w * 0.24f
                val inset = stroke / 2f
                val arcSize = Size(w - stroke, h - stroke)
                drawArc(g.red, -145f, 100f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                drawArc(g.yellow, -215f, 70f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                drawArc(g.green, -310f, 95f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                drawArc(g.blue, -10f, 62f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                drawLine(g.blue, Offset(w * 0.50f, h * 0.50f), Offset(w * 0.90f, h * 0.50f), strokeWidth = stroke * 0.92f)
            }
        }
    }
}
