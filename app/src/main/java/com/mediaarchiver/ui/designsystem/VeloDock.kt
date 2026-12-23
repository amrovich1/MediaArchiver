package com.mediaarchiver.ui.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class VeloDockItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val badgeCount: Int = 0,
    val hasDot: Boolean = false,
    val testTag: String,
    val accentColor: Color? = null,
    val softColor: Color? = null,
    val labelColor: Color? = null,
    val gradientStart: Color? = null,
    val gradientEnd: Color? = null,
    val onGradient: Color = Color.White
)

/**
 * Remembers a NestedScrollConnection that shrinks the floating dock while scrolling down
 * and expands it back when scrolling up.
 */
@Composable
fun rememberVeloDockScrollConnection(
    onCollapseChange: (Boolean) -> Unit
): NestedScrollConnection {
    return remember(onCollapseChange) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -14f) {
                    onCollapseChange(true)
                } else if (available.y > 14f) {
                    onCollapseChange(false)
                }
                return Offset.Zero
            }
        }
    }
}

/**
 * Custom Floating Capsule Dock — 5-tab section-colored navigation with ZERO blue ripple.
 * Uses calm scale press feedback + same-section soft pill tint.
 */
@Composable
fun VeloFloatingDock(
    items: List<VeloDockItem>,
    selectedId: String,
    collapsed: Boolean,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val selectedIdx = items.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
    val selectedItem = items[selectedIdx]
    val activeAccent = selectedItem.accentColor ?: colors.accent
    val activeSoft = selectedItem.softColor ?: colors.accentSoft

    val capsuleVerticalPadding by animateDpAsState(
        targetValue = 6.dp,
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "dock_vpad"
    )
    val itemMinHeight by animateDpAsState(
        targetValue = 56.dp,
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "dock_item_height"
    )
    val animatedPillBg by animateColorAsState(
        targetValue = activeSoft,
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "dock_pill_bg"
    )
    val animatedPillBorder by animateColorAsState(
        targetValue = activeAccent.copy(alpha = 0.42f),
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "dock_pill_border"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.hairline))
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = capsuleVerticalPadding)
                .clip(RoundedCornerShape(16.dp))
        ) {
            val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            val visualTargetIdx = if (isRtl) (items.lastIndex - selectedIdx).coerceAtLeast(0) else selectedIdx
            // Canvas coordinates are always physical left-to-right, so use visualTargetIdx directly.
            val animatedSlot by animateFloatAsState(
                targetValue = visualTargetIdx.toFloat(),
                animationSpec = VeloMotion.bouncySpring(reduceMotion),
                label = "dock_droplet_slot"
            )
            val gradStart = selectedItem.gradientStart ?: activeAccent
            val gradEnd = selectedItem.gradientEnd ?: activeAccent
            val pillLipColor = veloLipColor(gradStart, isDark = false)

            // Liquid droplet 3D indicator: stretches subtly when sliding across tabs and settles with a teardrop crown
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(itemMinHeight)
            ) {
                val slotPx = size.width / items.size.toFloat()
                val padX = 2.dp.toPx()
                val padY = 2.dp.toPx()
                val lipPx = 3.dp.toPx()
                val travel = kotlin.math.abs(animatedSlot - visualTargetIdx).coerceIn(0f, 1.5f)
                val baseW = (slotPx - padX * 2f).coerceAtLeast(24f)
                val pillW = (baseW + travel * slotPx * 0.20f).coerceAtMost(size.width - padX * 2f)
                val centerX = (animatedSlot + 0.5f) * slotPx
                val left = (centerX - pillW / 2f).coerceIn(padX, (size.width - padX - pillW).coerceAtLeast(padX))
                val right = left + pillW
                val top = padY
                val bottom = size.height - padY - lipPx
                val h = (bottom - top).coerceAtLeast(12f)
                val r = 14.dp.toPx().coerceAtMost(h * 0.45f)
                val crownDip = 3.dp.toPx() * (1f - (travel * 0.55f).coerceAtMost(0.8f))

                fun dropletPath(yShift: Float): Path = Path().apply {
                    val t = top + yShift
                    val b = bottom + yShift
                    val midX = (left + right) * 0.5f
                    moveTo(left + r, t + crownDip * 0.35f)
                    // Liquid teardrop top crown arching gently in the middle
                    cubicTo(
                        left + pillW * 0.32f, t + crownDip * 0.25f,
                        midX - pillW * 0.14f, t - crownDip,
                        midX, t - crownDip
                    )
                    cubicTo(
                        midX + pillW * 0.14f, t - crownDip,
                        right - pillW * 0.32f, t + crownDip * 0.25f,
                        right - r, t + crownDip * 0.35f
                    )
                    quadraticTo(right, t + crownDip * 0.35f, right, t + r)
                    lineTo(right, b - r)
                    quadraticTo(right, b, right - r, b)
                    lineTo(left + r, b)
                    quadraticTo(left, b, left, b - r)
                    lineTo(left, t + r)
                    quadraticTo(left, t + crownDip * 0.35f, left + r, t + crownDip * 0.35f)
                    close()
                }

                // 3D bottom lip
                drawPath(path = dropletPath(lipPx), color = pillLipColor)
                // Glossy droplet face
                drawPath(
                    path = dropletPath(0f),
                    brush = Brush.linearGradient(
                        colors = listOf(gradStart, gradEnd),
                        start = Offset(left, top),
                        end = Offset(right, bottom)
                    )
                )
                // Crisp liquid specular highlight along the droplet crest
                val glossW = (pillW * 0.56f).coerceAtLeast(14.dp.toPx())
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.28f),
                    topLeft = Offset(centerX - glossW / 2f, top + 1.5.dp.toPx()),
                    size = androidx.compose.ui.geometry.Size(glossW, 2.5.dp.toPx()),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val selected = item.id == selectedId
                    val itemAccent = item.accentColor ?: colors.accent
                    val itemLabelColor = item.onGradient
                    val tint by animateColorAsState(
                        targetValue = if (selected) itemLabelColor else colors.textPrimary.copy(alpha = 0.72f),
                        animationSpec = VeloMotion.shortTween(reduceMotion),
                        label = "dock_tint"
                    )
                    val interactionSource = remember { MutableInteractionSource() }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(itemMinHeight)
                            .veloPressScale(interactionSource, pressedScale = 0.94f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.Tab
                            ) {
                                haptics.tap()
                                onSelect(item.id)
                            }
                            .padding(bottom = if (selected) 3.dp else 0.dp)
                            .testTag(item.testTag),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            val iconScale by animateFloatAsState(
                                targetValue = if (selected && !reduceMotion) 1.16f else 1f,
                                animationSpec = VeloMotion.popSpring(reduceMotion),
                                label = "dock_icon_scale"
                            )
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.label,
                                tint = tint,
                                modifier = Modifier
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                    .size(21.dp)
                                    .veloIdleFloat(enabled = selected, amplitudeDp = 1.4f, periodMs = 2600)
                                    .graphicsLayer { scaleX = iconScale; scaleY = iconScale }
                            )
                            if (item.badgeCount > 0) {
                                val badgeScale = remember { androidx.compose.animation.core.Animatable(1f) }
                                val fullMotion = !reduceMotion && VeloDS.motionLevel == "full"
                                LaunchedEffect(item.badgeCount, fullMotion) {
                                    if (fullMotion) {
                                        badgeScale.snapTo(1.32f)
                                        badgeScale.animateTo(1f, VeloMotion.popSpring(false))
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .graphicsLayer {
                                            scaleX = badgeScale.value
                                            scaleY = badgeScale.value
                                        }
                                        .clip(CircleShape)
                                        .background(if (selected) Color.White else itemAccent)
                                        .border(1.dp, if (selected) itemAccent else Color.Transparent, CircleShape)
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (item.badgeCount > 99) "99+" else item.badgeCount.toString(),
                                        style = VeloDS.type.monoTabular.copy(
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        color = if (selected) itemAccent else Color.White
                                    )
                                }
                            } else if (item.hasDot) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(VeloDS.sections.premium.primary)
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = true,
                            enter = fadeIn(VeloMotion.shortTween(reduceMotion)) +
                                expandVertically(VeloMotion.shortTween(reduceMotion)),
                            exit = fadeOut(VeloMotion.shortTween(reduceMotion)) +
                                shrinkVertically(VeloMotion.shortTween(reduceMotion))
                        ) {
                            Text(
                                text = item.label,
                                style = VeloDS.type.caption.copy(
                                    fontSize = 10.sp, lineHeight = 13.sp, letterSpacing = (-0.2).sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = tint,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip,
                                modifier = Modifier.padding(top = 1.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Adaptive NavigationRail for Medium / Expanded screens following VeloDS section colors.
 */
@Composable
fun VeloAdaptiveRail(
    items: List<VeloDockItem>,
    selectedId: String,
    onSelect: (String) -> Unit,
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()

    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(88.dp)
            .background(colors.surfaceLow)
            .border(0.75.dp, colors.hairline.copy(alpha = 0.5f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(vertical = VeloSpacing.md, horizontal = VeloSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
    ) {
        header()
        Spacer(modifier = Modifier.height(VeloSpacing.xs))

        items.forEach { item ->
            val selected = item.id == selectedId
            val itemAccent = item.accentColor ?: colors.accent
            val itemSoft = item.softColor ?: colors.accentSoft
            val itemLabelColor = item.onGradient
            val bg by animateColorAsState(
                targetValue = if (selected) itemSoft else colors.surfaceLow,
                animationSpec = VeloMotion.shortTween(reduceMotion),
                label = "rail_bg"
            )
            val tint by animateColorAsState(
                targetValue = if (selected) itemLabelColor else colors.textPrimary.copy(alpha = 0.72f),
                animationSpec = VeloMotion.shortTween(reduceMotion),
                label = "rail_tint"
            )
            val interactionSource = remember { MutableInteractionSource() }
            val pressed by interactionSource.collectIsPressedAsState()
            val railLip = if (selected) 3.dp else 0.dp
            val railOffsetY by animateDpAsState(
                targetValue = if (pressed && selected && !reduceMotion) railLip else 0.dp,
                animationSpec = VeloMotion.bouncySpring(reduceMotion),
                label = "rail_press_y"
            )
            val iconScale by animateFloatAsState(
                targetValue = if (selected && !reduceMotion) 1.14f else 1f,
                animationSpec = VeloMotion.popSpring(reduceMotion),
                label = "rail_icon_scale"
            )
            val lipColor = if (selected) veloLipColor(item.gradientStart ?: itemAccent, isDark = false) else Color.Transparent

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .veloPressScale(interactionSource, pressedScale = 0.94f)
                    .clip(RoundedCornerShape(VeloRadii.md))
                    .background(lipColor)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Tab
                    ) {
                        haptics.tap()
                        onSelect(item.id)
                    }
                    .padding(bottom = railLip)
                    .testTag(item.testTag),
                propagateMinConstraints = true
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .offset(y = railOffsetY)
                        .clip(RoundedCornerShape(VeloRadii.md))
                        .then(
                            if (selected && item.gradientStart != null && item.gradientEnd != null) {
                                Modifier.background(
                                    Brush.linearGradient(
                                        listOf(item.gradientStart, item.gradientEnd)
                                    )
                                )
                            } else Modifier.background(bg)
                        )
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = tint,
                            modifier = Modifier
                                .padding(horizontal = 6.dp)
                                .size(22.dp)
                                .veloIdleFloat(enabled = selected, amplitudeDp = 1.4f, periodMs = 2600)
                                .graphicsLayer { scaleX = iconScale; scaleY = iconScale }
                        )
                        if (item.badgeCount > 0) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (selected) Color.White else itemAccent)
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = item.badgeCount.toString(),
                                    style = VeloDS.type.monoTabular.copy(
                                        fontSize = 10.sp, lineHeight = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (selected) itemAccent else Color.White
                                )
                            }
                        } else if (item.hasDot) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(VeloDS.sections.premium.primary)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = item.label,
                        style = VeloDS.type.caption.copy(
                            fontSize = 10.sp, lineHeight = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = tint,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
