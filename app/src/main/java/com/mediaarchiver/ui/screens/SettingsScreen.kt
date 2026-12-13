package com.mediaarchiver.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mediaarchiver.BuildConfig
import com.mediaarchiver.R
import com.mediaarchiver.data.db.AudioFormat
import com.mediaarchiver.data.db.MediaType
import com.mediaarchiver.data.prefs.AppLanguage
import com.mediaarchiver.data.prefs.ThemeMode
import com.mediaarchiver.engine.UpdateCheckResult
import com.mediaarchiver.ui.theme.LocalLocalizedContext
import com.mediaarchiver.ui.theme.VeloNumericStyle
import com.mediaarchiver.ui.theme.str
import com.mediaarchiver.ui.viewmodel.SettingsViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val localizedContext = LocalLocalizedContext.current
    val activityContext = LocalContext.current

    var advancedExpanded by rememberSaveable { mutableStateOf(false) }

    val cookiePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            viewModel.importCookies(
                uri = uri,
                okMessage = localizedContext.getString(R.string.settings_cookies_imported),
                failMessage = localizedContext.getString(R.string.settings_cookies_failed)
            )
        }
    }

    LaunchedEffect(uiState.diagnosticMessage) {
        val msg = uiState.diagnosticMessage
        if (!msg.isNullOrBlank()) {
            onShowMessage(msg)
            viewModel.clearDiagnosticMessage()
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = str(R.string.nav_settings),
                style = MaterialTheme.typography.headlineSmall
            )

            // 1. App Updates (One-Tap GitHub Releases)
            SettingsSectionCard(
                title = str(R.string.settings_app_update_section),
                icon = Icons.Rounded.NewReleases
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = str(R.string.settings_app_version),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = VeloNumericStyle.copy(color = MaterialTheme.colorScheme.primary)
                    )
                }

                when (val update = uiState.appUpdateResult) {
                    is UpdateCheckResult.UpdateAvailable -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = str(R.string.settings_update_available, update.latestVersion),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (update.releaseNotes.isNotBlank()) {
                                    Text(
                                        text = update.releaseNotes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3
                                    )
                                }
                                Button(
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(update.downloadUrl))
                                        activityContext.startActivity(intent)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("app_update_now_button")
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(str(R.string.settings_update_now))
                                }
                            }
                        }
                    }
                    is UpdateCheckResult.UpToDate -> {
                        Text(
                            text = str(R.string.settings_up_to_date, update.currentVersion),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    is UpdateCheckResult.Error -> {
                        Text(
                            text = str(R.string.settings_update_check_failed, update.message),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    null -> Unit
                }

                OutlinedButton(
                    onClick = { viewModel.checkForAppUpdate(silent = false) },
                    enabled = !uiState.isCheckingAppUpdate,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("check_app_update_button")
                ) {
                    if (uiState.isCheckingAppUpdate) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        if (uiState.isCheckingAppUpdate) str(R.string.settings_checking_update)
                        else str(R.string.settings_check_app_update)
                    )
                }
            }

            // 2. Appearance & Language
            SettingsSectionCard(
                title = str(R.string.settings_appearance_section),
                icon = Icons.Rounded.Palette
            ) {
                Text(
                    text = str(R.string.settings_language),
                    style = MaterialTheme.typography.titleSmall
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val langs = listOf(
                        AppLanguage.ARABIC to str(R.string.lang_arabic),
                        AppLanguage.ENGLISH to str(R.string.lang_english),
                        AppLanguage.SYSTEM to str(R.string.lang_system)
                    )
                    langs.forEach { (lang, label) ->
                        FilterChip(
                            selected = prefs.language == lang,
                            onClick = { viewModel.setLanguage(lang) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("lang_${lang.name.lowercase()}")
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                Text(
                    text = str(R.string.settings_theme),
                    style = MaterialTheme.typography.titleSmall
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val themes = listOf(
                        ThemeMode.CALM_DARK to str(R.string.theme_calm_dark),
                        ThemeMode.LIGHT to str(R.string.theme_light),
                        ThemeMode.SYSTEM to str(R.string.theme_system)
                    )
                    themes.forEach { (mode, label) ->
                        FilterChip(
                            selected = prefs.themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("theme_${mode.name.lowercase()}")
                        )
                    }
                }
            }

            // 3. Download Behavior
            SettingsSectionCard(
                title = str(R.string.settings_download_section),
                icon = Icons.Rounded.Tune
            ) {
                Text(
                    text = str(R.string.settings_concurrent),
                    style = MaterialTheme.typography.titleSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2, 3).forEach { count ->
                        FilterChip(
                            selected = prefs.maxConcurrentDownloads == count,
                            onClick = { viewModel.setMaxConcurrent(count) },
                            label = { Text(count.toString(), style = VeloNumericStyle) },
                            modifier = Modifier.testTag("concurrent_$count")
                        )
                    }
                }

                Text(
                    text = str(R.string.settings_default_mode),
                    style = MaterialTheme.typography.titleSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = prefs.defaultMediaType == MediaType.VIDEO,
                        onClick = { viewModel.setDefaultMediaType(MediaType.VIDEO) },
                        label = { Text(str(R.string.mode_video)) },
                        modifier = Modifier.testTag("default_mode_video")
                    )
                    FilterChip(
                        selected = prefs.defaultMediaType == MediaType.AUDIO,
                        onClick = { viewModel.setDefaultMediaType(MediaType.AUDIO) },
                        label = { Text(str(R.string.mode_audio)) },
                        modifier = Modifier.testTag("default_mode_audio")
                    )
                }

                Text(
                    text = str(R.string.settings_default_quality),
                    style = MaterialTheme.typography.titleSmall
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(360, 480, 720, 1080, 1440, 2160).forEach { h ->
                        FilterChip(
                            selected = prefs.defaultMaxHeight == h,
                            onClick = { viewModel.setDefaultQuality(h) },
                            label = { Text("${h}p", style = VeloNumericStyle) }
                        )
                    }
                }

                Text(
                    text = str(R.string.settings_default_audio),
                    style = MaterialTheme.typography.titleSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AudioFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = prefs.defaultAudioFormat == fmt,
                            onClick = { viewModel.setDefaultAudioFormat(fmt) },
                            label = { Text(fmt.label, style = VeloNumericStyle) }
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                SettingsSwitchRow(
                    title = str(R.string.settings_remember_choices),
                    subtitle = str(R.string.settings_remember_choices_sub),
                    checked = prefs.rememberCaptureChoices,
                    onCheckedChange = viewModel::setRememberCaptureChoices,
                    testTag = "switch_remember_choices"
                )

                SettingsSwitchRow(
                    title = str(R.string.settings_wifi_only),
                    subtitle = str(R.string.settings_wifi_only_sub),
                    checked = prefs.wifiOnly,
                    onCheckedChange = viewModel::setWifiOnly,
                    testTag = "switch_wifi_only"
                )

                SettingsSwitchRow(
                    title = str(R.string.settings_confirm_size),
                    subtitle = str(R.string.settings_confirm_size_sub),
                    checked = prefs.confirmBeforeDownload,
                    onCheckedChange = viewModel::setConfirmBeforeDownload,
                    testTag = "switch_confirm_size"
                )
            }

            // 4. Engine & Diagnostics
            SettingsSectionCard(
                title = str(R.string.settings_engine_section),
                icon = Icons.Rounded.SystemUpdate
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = str(R.string.settings_engine_version),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = uiState.engineVersionText.ifBlank {
                            prefs.engineVersion.ifBlank { str(R.string.settings_engine_unknown) }
                        },
                        style = VeloNumericStyle.copy(color = MaterialTheme.colorScheme.primary)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = viewModel::updateEngine,
                        enabled = !uiState.isUpdatingEngine,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("update_engine_button")
                    ) {
                        if (uiState.isUpdatingEngine) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = if (uiState.isUpdatingEngine) str(R.string.settings_updating_engine)
                            else str(R.string.settings_update_engine),
                            maxLines = 1
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.clearTempCache { freed ->
                                localizedContext.getString(R.string.settings_cache_cleared, freed)
                            }
                        },
                        modifier = Modifier.testTag("clear_cache_button")
                    ) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(str(R.string.settings_clear_cache), maxLines = 1)
                    }
                }
            }

            // 5. Collapsible Advanced YouTube Access
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        RoundedCornerShape(18.dp)
                    )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { advancedExpanded = !advancedExpanded }
                            .padding(vertical = 4.dp)
                            .testTag("advanced_section_header"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Cookie,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Column {
                                Text(
                                    text = str(R.string.settings_advanced_section),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = str(R.string.settings_advanced_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            imageVector = if (advancedExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null
                        )
                    }

                    AnimatedVisibility(visible = advancedExpanded) {
                        Column(
                            modifier = Modifier.padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { cookiePicker.launch(arrayOf("*/*")) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("import_cookies_button")
                            ) {
                                Text(
                                    if (uiState.hasCookies) str(R.string.settings_replace_cookies)
                                    else str(R.string.settings_import_cookies)
                                )
                            }

                            if (uiState.hasCookies) {
                                OutlinedButton(
                                    onClick = {
                                        viewModel.deleteCookies(
                                            localizedContext.getString(R.string.settings_cookies_deleted)
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("delete_cookies_button")
                                ) {
                                    Text(str(R.string.settings_delete_cookies))
                                }
                            }

                            OutlinedTextField(
                                value = uiState.poToken,
                                onValueChange = viewModel::onPoTokenChange,
                                label = { Text(str(R.string.settings_po_token)) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("po_token_input")
                            )

                            OutlinedTextField(
                                value = uiState.visitorData,
                                onValueChange = viewModel::onVisitorDataChange,
                                label = { Text(str(R.string.settings_visitor_data)) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("visitor_data_input")
                            )

                            Button(
                                onClick = {
                                    viewModel.saveAdvancedTokens(
                                        localizedContext.getString(R.string.settings_advanced_saved)
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("save_advanced_tokens_button")
                            ) {
                                Text(str(R.string.settings_save_advanced))
                            }

                            Text(
                                text = str(R.string.settings_po_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                RoundedCornerShape(18.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(text = title, style = MaterialTheme.typography.titleMedium)
            }
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
