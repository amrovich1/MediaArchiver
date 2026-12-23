package com.mediaarchiver.ui.screens

import android.content.Context
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloMotion
import com.mediaarchiver.ui.designsystem.VeloProCrownBadge
import com.mediaarchiver.ui.designsystem.rememberVeloHaptics
import com.mediaarchiver.ui.designsystem.veloIdleFloat
import com.mediaarchiver.ui.designsystem.veloLipColor
import com.mediaarchiver.ui.designsystem.veloPressScale

private data class Entry(
    val tag: String,
    val ar: String,
    val en: String,
    val icon: ImageVector,
    val color: Color,
    val locked: Boolean,
    val open: () -> Unit
)

@Composable
internal fun ToolsMenu(
    ar: Boolean,
    isPro: Boolean,
    onPaywall: () -> Unit,
    onStudio: () -> Unit,
    onPage: (ToolPage) -> Unit,
    onBrowser: () -> Unit,
    onVault: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("velo_tools_view", Context.MODE_PRIVATE) }
    var grid by remember { mutableStateOf(prefs.getBoolean("grid", true)) }

    fun setGrid(value: Boolean) {
        grid = value
        prefs.edit().putBoolean("grid", value).apply()
    }

    fun premium(action: () -> Unit): () -> Unit = { if (isPro) action() else onPaywall() }

    val toolsAccent = VeloDS.sections.tools.primary
    val sections = listOf(
        (if (ar) "إنشاء وتصفح" else "Create & browse") to listOf(
            Entry("tool_card_studio_full", "الاستوديو", "Studio", VeloIcons.Convert, Color(0xFF1CB0F6), !isPro, premium(onStudio)),
            Entry("tool_card_browser", "المتصفح", "Browser", VeloIcons.Public, Color(0xFF58A700), false, onBrowser)
        ),
        (if (ar) "مشاركة وتلقائية" else "Share & automate") to listOf(
            Entry("tool_card_lan_qr", "الكمبيوتر", "Computer", VeloIcons.Share, Color(0xFFE08600), !isPro, premium { onPage(ToolPage.LAN) }),
            Entry("tool_card_cloud_sync", "المزامنة", "Cloud sync", VeloIcons.CloudSync, Color(0xFFA560E8), !isPro, premium { onPage(ToolPage.SYNC) }),
            Entry("tool_card_automation", "الأتمتة", "Automation", VeloIcons.Speed, Color(0xFFE5484D), !isPro, premium { onPage(ToolPage.AUTOMATION) })
        ),
        (if (ar) "خصوصية" else "Private") to listOf(
            Entry("tool_card_vault_pin", "الخزنة السرية", "Secret Vault", VeloIcons.Privacy, Color(0xFF6B7FD7), false, onVault)
        )
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VeloChip(
                label = if (ar) "مربعات" else "Grid",
                selected = grid,
                onClick = { setGrid(true) },
                leadingIcon = VeloIcons.GridView,
                accentColor = toolsAccent,
                modifier = Modifier.weight(1f)
            )
            VeloChip(
                label = if (ar) "قائمة" else "List",
                selected = !grid,
                onClick = { setGrid(false) },
                leadingIcon = VeloIcons.ListView,
                accentColor = toolsAccent,
                modifier = Modifier.weight(1f)
            )
        }
        sections.forEach { (title, entries) ->
            Text(
                text = title,
                style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold, lineHeight = 1.5.em),
                color = VeloDS.colors.textPrimary
            )
            if (grid) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    entries.forEach { ToolSquare(it, ar, Modifier.weight(1f)) }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    entries.forEach { ToolRow(it, ar) }
                }
            }
        }
    }
}

@Composable
private fun ToolIconBadge(entry: Entry, badgeSize: Int = 44, iconSize: Int = 24) {
    val gradStart = lerp(entry.color, Color.Black, 0.14f)
    val gradEnd = lerp(entry.color, Color.White, 0.12f)
    val phaseMs = remember(entry.tag) { (entry.tag.hashCode() and 0x7fffffff) % 1800 }
    Box(
        modifier = Modifier
            .veloIdleFloat(amplitudeDp = 1.5f, periodMs = 3200, phaseMs = phaseMs)
            .size(width = badgeSize.dp, height = (badgeSize + 3).dp)
            .clip(RoundedCornerShape(14.dp))
            .background(veloLipColor(entry.color, isDark = false))
            .padding(bottom = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(badgeSize.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(Brush.linearGradient(listOf(gradStart, gradEnd))),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = entry.icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(iconSize.dp)
            )
        }
    }
}

@Composable
private fun ToolSquare(entry: Entry, ar: Boolean, modifier: Modifier) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val lipHeight = 3.5.dp
    val offsetY by animateDpAsState(
        targetValue = if (pressed && !reduceMotion) lipHeight else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "tool_sq_y"
    )
    val shape = RoundedCornerShape(18.dp)
    val lipColor = veloLipColor(entry.color, isDark = colors.isDark).copy(alpha = if (colors.isDark) 0.72f else 0.45f)

    Box(
        modifier = modifier
            .veloPressScale(interaction, pressedScale = 0.96f)
            .clip(shape)
            .background(lipColor)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button
            ) {
                haptics.tap()
                entry.open()
            }
            .padding(bottom = lipHeight)
            .testTag(entry.tag),
        propagateMinConstraints = true
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = offsetY)
                .clip(shape)
                .background(colors.surface)
                .border(1.5.dp, entry.color.copy(alpha = if (colors.isDark) 0.55f else 0.42f), shape)
                .padding(horizontal = 8.dp, vertical = 12.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ToolIconBadge(entry = entry, badgeSize = 44, iconSize = 23)
                Text(
                    text = if (ar) entry.ar else entry.en,
                    style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold, lineHeight = 1.5.em),
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (entry.locked) {
                Box(modifier = Modifier.align(Alignment.TopEnd)) {
                    VeloProCrownBadge(size = 18.dp)
                }
            }
        }
    }
}

@Composable
private fun ToolRow(entry: Entry, ar: Boolean) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val lipHeight = 3.dp
    val offsetY by animateDpAsState(
        targetValue = if (pressed && !reduceMotion) lipHeight else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "tool_row_y"
    )
    val shape = RoundedCornerShape(18.dp)
    val lipColor = veloLipColor(entry.color, isDark = colors.isDark).copy(alpha = if (colors.isDark) 0.72f else 0.45f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .veloPressScale(interaction, pressedScale = 0.98f)
            .clip(shape)
            .background(lipColor)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button
            ) {
                haptics.tap()
                entry.open()
            }
            .padding(bottom = lipHeight)
            .testTag(entry.tag),
        propagateMinConstraints = true
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .offset(y = offsetY)
                .clip(shape)
                .background(colors.surface)
                .border(1.5.dp, entry.color.copy(alpha = if (colors.isDark) 0.55f else 0.42f), shape)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ToolIconBadge(entry = entry, badgeSize = 40, iconSize = 21)
            Text(
                text = if (ar) entry.ar else entry.en,
                style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold, lineHeight = 1.45.em),
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (entry.locked) {
                VeloProCrownBadge(size = 18.dp)
            }
            Icon(
                imageVector = VeloIcons.ChevronRight,
                contentDescription = null,
                tint = entry.color,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
