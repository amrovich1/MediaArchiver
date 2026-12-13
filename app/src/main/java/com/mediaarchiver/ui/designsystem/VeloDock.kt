package com.mediaarchiver.ui.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class VeloDockItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val badgeCount: Int = 0,
    val hasDot: Boolean = false,
    val testTag: String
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
 * Custom Floating Capsule Dock with animated Soft Teal active pill, badges,
 * safe navigationBar insets, and scroll-aware collapsed mode.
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

    val capsuleVerticalPadding by animateDpAsState(
        targetValue = if (collapsed) 4.dp else 6.dp,
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "dock_vpad"
    )
    val itemMinHeight by animateDpAsState(
        targetValue = if (collapsed) 48.dp else 56.dp,
        animationSpec = VeloMotion.shortTween(reduceMotion),
        label = "dock_item_height"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.xs),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .shadow(
                    elevation = if (colors.isDark) 10.dp else 12.dp,
                    shape = RoundedCornerShape(VeloRadii.pill),
                    ambientColor = colors.shadowColor,
                    spotColor = colors.shadowColor
                )
                .clip(RoundedCornerShape(VeloRadii.pill))
                .background(colors.surfaceHigh.copy(alpha = 0.96f))
                .border(
                    width = 0.75.dp,
                    color = colors.hairline.copy(alpha = 0.8f),
                    shape = RoundedCornerShape(VeloRadii.pill)
                )
                .padding(horizontal = 6.dp, vertical = capsuleVerticalPadding)
        ) {
            val slotWidth = maxWidth / items.size
            val pillOffset by animateDpAsState(
                targetValue = slotWidth * selectedIdx,
                animationSpec = VeloMotion.interactiveSpring(reduceMotion),
                label = "dock_pill_offset"
            )

            Box(
                modifier = Modifier
                    .offset(x = pillOffset)
                    .width(slotWidth)
                    .height(itemMinHeight)
                    .padding(horizontal = 2.dp)
                    .clip(RoundedCornerShape(VeloRadii.pill))
                    .background(colors.accentSoft)
                    .border(
                        width = 0.75.dp,
                        color = colors.accent.copy(alpha = 0.42f),
                        shape = RoundedCornerShape(VeloRadii.pill)
                    )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val selected = item.id == selectedId
                    val tint by animateColorAsState(
                        targetValue = if (selected) colors.accent else colors.textSecondary,
                        animationSpec = VeloMotion.shortTween(reduceMotion),
                        label = "dock_tint"
                    )
                    val interactionSource = remember { MutableInteractionSource() }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = itemMinHeight)
                            .clip(RoundedCornerShape(VeloRadii.pill))
                            .clickable(
                                interactionSource = interactionSource,
                                indication = ripple(bounded = true, color = colors.accent),
                                role = Role.Tab
                            ) {
                                haptics.tap()
                                onSelect(item.id)
                            }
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
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                    .size(22.dp)
                            )
                            if (item.badgeCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(colors.accent)
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (item.badgeCount > 99) "99+" else item.badgeCount.toString(),
                                        style = VeloDS.type.monoTabular.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = colors.onAccent
                                    )
                                }
                            } else if (item.hasDot) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(colors.accent)
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = !collapsed,
                            enter = fadeIn(VeloMotion.shortTween(reduceMotion)) +
                                expandVertically(VeloMotion.shortTween(reduceMotion)),
                            exit = fadeOut(VeloMotion.shortTween(reduceMotion)) +
                                shrinkVertically(VeloMotion.shortTween(reduceMotion))
                        ) {
                            Text(
                                text = item.label,
                                style = VeloDS.type.caption.copy(
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = tint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 1.dp, start = 4.dp, end = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Adaptive NavigationRail for Medium / Expanded screens following VeloDS tokens.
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
            val bg by animateColorAsState(
                targetValue = if (selected) colors.accentSoft else colors.surfaceLow,
                animationSpec = VeloMotion.shortTween(reduceMotion),
                label = "rail_bg"
            )
            val tint by animateColorAsState(
                targetValue = if (selected) colors.accent else colors.textSecondary,
                animationSpec = VeloMotion.shortTween(reduceMotion),
                label = "rail_tint"
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(VeloRadii.md))
                    .background(bg)
                    .then(
                        if (selected) Modifier.border(
                            0.75.dp,
                            colors.accent.copy(alpha = 0.4f),
                            RoundedCornerShape(VeloRadii.md)
                        ) else Modifier
                    )
                    .clickable(role = Role.Tab) {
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
                                .background(colors.accent)
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = item.badgeCount.toString(),
                                style = VeloDS.type.monoTabular.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.onAccent
                            )
                        }
                    } else if (item.hasDot) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(colors.accent)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = item.label,
                    style = VeloDS.type.caption.copy(
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = tint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
