package com.mediaarchiver.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloProCrownBadge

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

    val sections = listOf(
        (if (ar) "إنشاء وتصفح" else "Create & browse") to listOf(
            Entry("tool_card_studio_full", "الاستوديو", "Studio", VeloIcons.Convert, Color(0xFF1CB0F6), !isPro, premium(onStudio)),
            Entry("tool_card_browser", "المتصفح", "Browser", VeloIcons.Public, Color(0xFF58A700), false, onBrowser)
        ),
        (if (ar) "مشاركة وتلقائية" else "Share & automate") to listOf(
            Entry("tool_card_lan_qr", "الكمبيوتر", "Computer", VeloIcons.Share, Color(0xFFE08600), !isPro, premium { onPage(ToolPage.LAN) }),
            Entry("tool_card_cloud_sync", "المزامنة", "Cloud sync", Icons.Rounded.CloudSync, Color(0xFFA560E8), !isPro, premium { onPage(ToolPage.SYNC) }),
            Entry("tool_card_automation", "الأتمتة", "Automation", VeloIcons.Speed, Color(0xFFE5484D), !isPro, premium { onPage(ToolPage.AUTOMATION) })
        ),
        (if (ar) "خصوصية" else "Private") to listOf(
            Entry("tool_card_vault_pin", "الخزنة السرية", "Secret Vault", VeloIcons.Privacy, Color(0xFF6B7FD7), false, onVault)
        )
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            VeloChip(if (ar) "مربعات" else "Grid", grid, { setGrid(true) }, Modifier.weight(1f))
            VeloChip(if (ar) "قائمة" else "List", !grid, { setGrid(false) }, Modifier.weight(1f))
        }
        sections.forEach { (title, entries) ->
            Text(title, style = VeloDS.type.title.copy(lineHeight = 1.5.em), color = VeloDS.colors.textPrimary)
            if (grid) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    entries.forEach { ToolSquare(it, ar, Modifier.weight(1f)) }
                }
            } else {
                entries.forEach { ToolRow(it, ar) }
            }
        }
    }
}

private fun Modifier.toolSurface(entry: Entry): Modifier {
    val shape = RoundedCornerShape(16.dp)
    return background(entry.color.copy(alpha = 0.12f), shape)
        .border(2.dp, entry.color.copy(alpha = 0.55f), shape)
        .clickable(onClick = entry.open)
        .testTag(entry.tag)
}

@Composable
private fun ToolSquare(entry: Entry, ar: Boolean, modifier: Modifier) {
    Box(modifier.toolSurface(entry).padding(6.dp)) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(entry.icon, contentDescription = null, tint = entry.color, modifier = Modifier.size(30.dp))
            Text(
                if (ar) entry.ar else entry.en,
                style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold, lineHeight = 1.5.em),
                color = VeloDS.colors.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }
        if (entry.locked) Box(Modifier.align(Alignment.TopEnd)) { VeloProCrownBadge(size = 16.dp) }
    }
}

@Composable
private fun ToolRow(entry: Entry, ar: Boolean) {
    Row(
        Modifier.fillMaxWidth().toolSurface(entry).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(entry.icon, contentDescription = null, tint = entry.color, modifier = Modifier.size(24.dp))
        Text(
            if (ar) entry.ar else entry.en,
            style = VeloDS.type.body.copy(fontWeight = FontWeight.Bold),
            color = VeloDS.colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
        if (entry.locked) VeloProCrownBadge(size = 16.dp)
    }
}
