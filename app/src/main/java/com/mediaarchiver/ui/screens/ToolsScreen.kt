package com.mediaarchiver.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.mediaarchiver.monetization.ProEntitlementState
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloLayoutToggleButton
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.theme.LocalLocalizedContext

@Composable
fun ToolsScreen(
    entitlement: ProEntitlementState,
    onOpenBrowser: (String) -> Unit,
    onOpenStudio: (StudioToolTab) -> Unit = {},
    onOpenVault: () -> Unit = {},
    onOpenPaywall: () -> Unit,
    onOpenEngineSettings: () -> Unit,
    onOpenProfilesSettings: () -> Unit,
    onOpenAccounts: () -> Unit = {},
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    val toolsPalette = VeloDS.sections.tools
    val context = LocalContext.current
    val isArabic = LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"
    val isProActive = entitlement.isProActive
    val viewPrefs = remember { context.getSharedPreferences("velo_tools_view", Context.MODE_PRIVATE) }
    var isGrid by remember { mutableStateOf(viewPrefs.getBoolean("grid", true)) }

    var toolPage by remember { mutableStateOf<ToolPage?>(null) }
    toolPage?.let { page ->
        VeloToolPage(
            page = page,
            isProActive = isProActive,
            onOpenPaywall = onOpenPaywall,
            onShowMessage = onShowMessage,
            onBack = { toolPage = null }
        )
        return
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
        ) {
            // Section header tinted in Tools Orange (#F97316) with 3D floating icon badge + matching 3D layout toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StudioIconBadge(
                    icon = VeloIcons.Tools,
                    color = toolsPalette.primary,
                    size = 44.dp,
                    iconSize = 23.dp,
                    cornerRadius = 14.dp,
                    idlePhaseSeed = "tools_header"
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = if (isArabic) "الأدوات" else "Tools",
                        style = VeloDS.type.headline.copy(fontWeight = FontWeight.Bold, lineHeight = 1.5.em),
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isArabic) "خدمات إضافية على ملفاتك" else "Extra services for your files",
                        style = VeloDS.type.caption.copy(lineHeight = 1.45.em),
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                VeloLayoutToggleButton(
                    isGrid = isGrid,
                    onToggle = {
                        val next = !isGrid
                        isGrid = next
                        viewPrefs.edit().putBoolean("grid", next).apply()
                    },
                    accentColor = toolsPalette.primary,
                    isArabic = isArabic,
                    modifier = Modifier.testTag("tools_layout_toggle")
                )
            }

            // Tool cards: Home-matching 3D gradient bento cards in both Grid & List
            ToolsMenu(
                ar = isArabic,
                isPro = isProActive,
                grid = isGrid,
                onPaywall = onOpenPaywall,
                onStudio = { onOpenStudio(StudioToolTab.CONVERT) },
                onPage = { toolPage = it },
                onBrowser = { onOpenBrowser("https://google.com") },
                onVault = onOpenVault
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
