package com.mediaarchiver.ui.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.activity.compose.BackHandler
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.mediaarchiver.R
import com.mediaarchiver.domain.AutomationRule
import com.mediaarchiver.domain.WebDavSyncConfig
import com.mediaarchiver.domain.WebDavSyncWorker
import com.mediaarchiver.security.VeloSecurePrefs
import com.mediaarchiver.transfer.LanQrHelper
import com.mediaarchiver.transfer.LanTransferHttpServer
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloTextField
import com.mediaarchiver.ui.theme.LocalLocalizedContext
import com.mediaarchiver.ui.theme.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class ToolPage { LAN, AUTOMATION, SYNC }

@Composable
fun VeloToolPage(
    page: ToolPage,
    isProActive: Boolean,
    onOpenPaywall: () -> Unit,
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    val colors = VeloDS.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val isArabic = LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"

    // LAN & PC Server state
    var webDavConfig by remember(page) { mutableStateOf(VeloSecurePrefs.loadWebDavConfig(context)) }

    BackHandler { onBack() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
    ) {
            SettingsSubPageHeader(
                title = when (page) {
                    ToolPage.LAN -> if (isArabic) "المشاركة مع الحاسوب" else "Share with PC"
                    ToolPage.AUTOMATION -> if (isArabic) "قواعد الأتمتة" else "Automation rules"
                    ToolPage.SYNC -> if (isArabic) "المزامنة السحابية" else "Cloud sync"
                },
                onBack = onBack
            )

            when (page) {
                

                ToolPage.LAN -> LanSection(isArabic, isProActive, onOpenPaywall, onShowMessage)

                ToolPage.AUTOMATION -> AutomationSection(isArabic, isProActive, onOpenPaywall, onShowMessage)

                ToolPage.SYNC -> SyncSection(isArabic, isProActive, onOpenPaywall, onShowMessage)

                
            }
    }
}
