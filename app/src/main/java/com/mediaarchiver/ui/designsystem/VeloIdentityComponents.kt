package com.mediaarchiver.ui.designsystem

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.draw.shadow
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
        // Compact 30dp sky 3D circle strictly centered inside a full 48dp touch target.
        Box(
            modifier = Modifier
                .size(width = 28.dp, height = 30.dp)
                .clip(CircleShape)
                .background(if (colors.isDark) Color(0xFF075985) else Color(0xFF7DD3FC))
                .padding(bottom = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (colors.isDark) Color(0xFF0C4A6E) else Color(0xFFE0F2FE))
                    .border(1.5.dp, Color(0xFF38BDF8), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "i",
                    color = if (colors.isDark) Color(0xFFBAE6FD) else Color(0xFF0369A1),
                    fontFamily = FontFamily.Serif,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp
                )
            }
        }
    }

    if (showSheet) {
        // Elegant anchored explanation: floats ABOVE the (i), aligned to its
        // side (start side in RTL/LTR), gentle fade + rise, tap outside closes.
        val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val positionProvider = remember(isRtl) {
            object : PopupPositionProvider {
                override fun calculatePosition(
                    anchorBounds: IntRect,
                    windowSize: IntSize,
                    layoutDirection: LayoutDirection,
                    popupContentSize: IntSize
                ): IntOffset {
                    val margin = 24
                    val gap = 18
                    // Align popup edge with the (i) side: in RTL the i sits on
                    // the left in settings rows, popup grows from that side.
                    var x = if (isRtl) anchorBounds.left
                        else anchorBounds.right - popupContentSize.width
                    x = x.coerceIn(margin, (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin))
                    var y = anchorBounds.top - popupContentSize.height - gap
                    if (y < margin) y = anchorBounds.bottom + gap
                    y = y.coerceIn(margin, (windowSize.height - popupContentSize.height - margin).coerceAtLeast(margin))
                    return IntOffset(x, y)
                }
            }
        }
        Popup(
            popupPositionProvider = positionProvider,
            onDismissRequest = { showSheet = false },
            properties = PopupProperties(focusable = true)
        ) {
            AnimatedVisibility(
                visible = true,
                enter = fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 10 } +
                    scaleIn(tween(260), initialScale = 0.96f),
                exit = fadeOut(tween(160)) + slideOutVertically(tween(160)) { it / 12 }
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(min = 250.dp, max = 320.dp)
                        .shadow(18.dp, RoundedCornerShape(20.dp))
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.surface)
                        .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(if (colors.isDark) Color(0xFF0C4A6E) else Color(0xFFE0F2FE))
                                .border(1.5.dp, Color(0xFF38BDF8), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "i",
                                color = if (colors.isDark) Color(0xFFBAE6FD) else Color(0xFF0369A1),
                                fontFamily = FontFamily.Serif,
                                fontStyle = FontStyle.Italic,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp
                            )
                        }
                        Text(
                            text = title,
                            style = VeloDS.type.title,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    InfoExplainRow(
                        label = if (isArabic) "الفائدة" else "Benefit",
                        body = benefit,
                        accent = VeloDS.states.success
                    )
                    if (!risk.isNullOrBlank()) {
                        InfoExplainRow(
                            label = if (isArabic) "التنبيه" else "Notice",
                            body = risk,
                            accent = VeloDS.states.warning
                        )
                    }
                    if (!useCase.isNullOrBlank()) {
                        InfoExplainRow(
                            label = if (isArabic) "متى يُستخدم؟" else "Use it when",
                            body = useCase,
                            accent = VeloDS.sections.homeCapture.primary
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        VeloButton(
                            text = if (isArabic) "حسناً" else "Got it",
                            compact = true,
                            onClick = { showSheet = false },
                            modifier = Modifier.widthIn(min = 104.dp)
                        )
                    }
                }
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceLow)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(38.dp)
                .clip(RoundedCornerShape(VeloRadii.pill))
                .background(accent)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = VeloDS.type.caption.copy(fontWeight = FontWeight.ExtraBold),
                color = accent
            )
            Text(
                text = body,
                style = VeloDS.type.body.copy(fontSize = 13.sp, lineHeight = 21.sp),
                color = colors.textPrimary
            )
        }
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
            .veloPressScale(interaction, pressedScale = 0.94f)
            .clip(RoundedCornerShape(VeloRadii.pill))
            .background(if (isDark) Color(0xFF0F172A) else Color(0xFFCBD5E1))
            .padding(bottom = 2.5.dp)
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
        Box(
            modifier = Modifier
                .size(width = 56.dp, height = 42.dp)
                .clip(RoundedCornerShape(VeloRadii.pill))
                .background(if (isDark) Color(0xFF1C2A47) else colors.surface)
                .border(
                    1.5.dp,
                    if (isDark) Color(0xFF2B3D61) else colors.hairline,
                    RoundedCornerShape(VeloRadii.pill)
                ),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = isDark,
                transitionSpec = {
                    if (reduceMotion) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        (fadeIn(tween(200)) + scaleIn(VeloMotion.popSpring(false), initialScale = 0.55f)) togetherWith
                            (fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.65f))
                    }
                },
                label = "sun_moon_toggle"
            ) { dark ->
                Icon(
                    imageVector = if (dark) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                    contentDescription = null,
                    tint = if (dark) Color(0xFFFDE68A) else Color(0xFFD97706),
                    modifier = Modifier.size(23.dp)
                )
            }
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
                animation = tween(durationMillis = 4500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "google_ring_angle"
        )
        a
    }

    val g = VeloDS.google
    val ringColors = remember {
        listOf(g.red, g.yellow, g.green, g.blue, g.red)
    }

    // Outer padding prevents any clipping; pill clips a rotating full-coverage conic circle so corners stay crisp
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .veloPressScale(interaction)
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
            .padding(2.5.dp)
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
            .padding(horizontal = 13.dp, vertical = 8.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Identity: G first (inline-start), label after it; mirrors in RTL.
            RingedGoogleMark(
                avatarUrl = if (isSignedIn) avatarUrl else "",
                size = 24.dp
            )
            Text(
                text = displayLabel,
                style = VeloDS.type.caption.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.5.sp
                ),
                color = colors.textPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 96.dp)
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
            .border(1.dp, Color(0xFFE2E8F0), CircleShape),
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
