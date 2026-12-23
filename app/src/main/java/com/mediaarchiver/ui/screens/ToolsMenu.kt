package com.mediaarchiver.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloGradientTileCard
import com.mediaarchiver.ui.designsystem.VeloIcons

private data class Entry(
    val tag: String,
    val ar: String,
    val en: String,
    val subtitleAr: String,
    val subtitleEn: String,
    val icon: ImageVector,
    val gradientStart: Color,
    val gradientEnd: Color,
    val locked: Boolean,
    val open: () -> Unit
)

@Composable
internal fun ToolsMenu(
    ar: Boolean,
    isPro: Boolean,
    grid: Boolean,
    onPaywall: () -> Unit,
    onStudio: () -> Unit,
    onPage: (ToolPage) -> Unit,
    onBrowser: () -> Unit,
    onVault: () -> Unit
) {
    fun premium(action: () -> Unit): () -> Unit = { if (isPro) action() else onPaywall() }

    val sections = listOf(
        (if (ar) "إنشاء وتصفح" else "Create & browse") to listOf(
            Entry(
                tag = "tool_card_studio_full",
                ar = "الاستوديو",
                en = "Studio",
                subtitleAr = "تحويل وضغط وقص وصوتيات",
                subtitleEn = "Convert, compress, trim & audio",
                icon = VeloIcons.Convert,
                gradientStart = Color(0xFF0284C7),
                gradientEnd = Color(0xFF38BDF8),
                locked = !isPro,
                open = premium(onStudio)
            ),
            Entry(
                tag = "tool_card_browser",
                ar = "المتصفح",
                en = "Browser",
                subtitleAr = "تصفح والتقط الروابط تلقائياً",
                subtitleEn = "Browse & capture links cleanly",
                icon = VeloIcons.Public,
                gradientStart = Color(0xFF15803D),
                gradientEnd = Color(0xFF22C55E),
                locked = false,
                open = onBrowser
            )
        ),
        (if (ar) "مشاركة وتلقائية" else "Share & automate") to listOf(
            Entry(
                tag = "tool_card_lan_qr",
                ar = "الكمبيوتر",
                en = "Computer",
                subtitleAr = "إرسال واستقبال عبر الشبكة",
                subtitleEn = "Send & receive over Wi-Fi",
                icon = VeloIcons.Share,
                gradientStart = Color(0xFFEA580C),
                gradientEnd = Color(0xFFF97316),
                locked = !isPro,
                open = premium { onPage(ToolPage.LAN) }
            ),
            Entry(
                tag = "tool_card_cloud_sync",
                ar = "المزامنة",
                en = "Cloud sync",
                subtitleAr = "نسخ احتياطي وحفظ سحابي",
                subtitleEn = "Backup & restore across devices",
                icon = VeloIcons.CloudSync,
                gradientStart = Color(0xFF7C3AED),
                gradientEnd = Color(0xFFA855F7),
                locked = !isPro,
                open = premium { onPage(ToolPage.SYNC) }
            ),
            Entry(
                tag = "tool_card_automation",
                ar = "الأتمتة",
                en = "Automation",
                subtitleAr = "قواعد ذكية للتصنيف والحفظ",
                subtitleEn = "Smart rules & auto-routing",
                icon = VeloIcons.Speed,
                gradientStart = Color(0xFFDC2626),
                gradientEnd = Color(0xFFF43F5E),
                locked = !isPro,
                open = premium { onPage(ToolPage.AUTOMATION) }
            )
        ),
        (if (ar) "خصوصية" else "Private") to listOf(
            Entry(
                tag = "tool_card_vault_pin",
                ar = "الخزنة السرية",
                en = "Secret Vault",
                subtitleAr = "حماية برمز سري مشفّر",
                subtitleEn = "Encrypted PIN-locked space",
                icon = VeloIcons.Privacy,
                gradientStart = Color(0xFF4338CA),
                gradientEnd = Color(0xFF6366F1),
                locked = false,
                open = onVault
            )
        )
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        sections.forEach { (title, entries) ->
            Text(
                text = title,
                style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold, lineHeight = 1.5.em),
                color = VeloDS.colors.textPrimary
            )
            if (grid) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    entries.chunked(2).forEach { rowEntries ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowEntries.forEach { entry ->
                                ToolCard(entry = entry, ar = ar, horizontal = false, modifier = Modifier.weight(1f))
                            }
                            if (rowEntries.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    entries.forEach { entry ->
                        ToolCard(entry = entry, ar = ar, horizontal = true, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolCard(
    entry: Entry,
    ar: Boolean,
    horizontal: Boolean,
    modifier: Modifier = Modifier
) {
    VeloGradientTileCard(
        title = if (ar) entry.ar else entry.en,
        subtitle = if (horizontal) (if (ar) entry.subtitleAr else entry.subtitleEn) else null,
        icon = entry.icon,
        gradientStart = entry.gradientStart,
        gradientEnd = entry.gradientEnd,
        horizontal = horizontal,
        locked = entry.locked,
        idlePhaseMs = (entry.tag.hashCode() and 0x7fffffff) % 1800,
        onClick = entry.open,
        modifier = modifier.testTag(entry.tag)
    )
}
