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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
            val slotWidth = maxWidth / items.size
            val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            val pillOffset by animateDpAsState(
                // Modifier.offset is layout-direction aware: in RTL it already measures
                // from the right edge, so reversing here double-mirrored the pill onto
                // the opposite tab in Arabic.
                targetValue = slotWidth * selectedIdx,
                animationSpec = VeloMotion.bouncySpring(reduceMotion),
                label = "dock_pill_offset"
            )
            val pillLipColor = veloLipColor(selectedItem.gradientStart ?: activeAccent, isDark = false)

            // Raised tactile 3D active capsule with crisp darker bottom lip
            Box(
                modifier = Modifier
                    .offset(x = pillOffset)
                    .width(slotWidth)
                    .height(itemMinHeight)
                    .padding(horizontal = 2.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(pillLipColor)
                    .padding(bottom = 3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(13.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    selectedItem.gradientStart ?: activeAccent,
                                    selectedItem.gradientEnd ?: activeAccent
                                )
                            )
                        )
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

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .veloPressScale(interactionSource, pressedScale = 0.95f)
                    .clip(RoundedCornerShape(VeloRadii.md))
                    .then(
                        if (selected && item.gradientStart != null && item.gradientEnd != null) {
                            Modifier.background(
                                androidx.compose.ui.graphics.Brush.linearGradient(
                                    listOf(item.gradientStart, item.gradientEnd)
                                )
                            )
                        } else Modifier.background(bg)
                    )
                    .then(
                        if (selected) Modifier.border(
                            0.75.dp,
                            itemAccent.copy(alpha = 0.4f),
                            RoundedCornerShape(VeloRadii.md)
                        ) else Modifier
                    )
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Tab
                    ) {
                        haptics.tap()
                        onSelect(item.id)
                    }
                    .padding(vertical = 8.dp, horizontal = 4.dp)
                    .testTag(item.testTag),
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
                    )
                    if (item.badgeCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(itemAccent)
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = item.badgeCount.toString(),
                                style = VeloDS.type.monoTabular.copy(
                                    fontSize = 10.sp, lineHeight = 13.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color.White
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
