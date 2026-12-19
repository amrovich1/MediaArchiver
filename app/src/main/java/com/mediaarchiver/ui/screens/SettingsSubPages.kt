package com.mediaarchiver.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mediaarchiver.BuildConfig
import com.mediaarchiver.R
import com.mediaarchiver.data.db.AudioFormat
import com.mediaarchiver.data.db.MediaType
import com.mediaarchiver.data.db.VideoContainer
import com.mediaarchiver.data.prefs.AppLanguage
import com.mediaarchiver.data.prefs.ThemeMode
import com.mediaarchiver.data.prefs.UserPreferences
import com.mediaarchiver.domain.FilenameTemplateFormatter
import com.mediaarchiver.engine.UpdateCheckResult
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloConfirmSheet
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloIconAction
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSegmentItem
import com.mediaarchiver.ui.designsystem.VeloSegmentedControl
import com.mediaarchiver.ui.designsystem.VeloSlider
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloTextField
import com.mediaarchiver.ui.theme.LocalLocalizedContext
import com.mediaarchiver.ui.theme.str
import com.mediaarchiver.ui.viewmodel.SettingsUiState
import com.mediaarchiver.ui.viewmodel.SettingsViewModel
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppearanceSettingsSubPage(
    prefs: UserPreferences,
    themeLabel: String,
    languageLabel: String,
    viewModel: SettingsViewModel
) {
    val colors = VeloDS.colors

    SettingsItemCard(tone = VeloCardTone.Elevated) {
        SettingsLiveThemePreview(
            themeLabel = themeLabel,
            languageLabel = languageLabel,
            themeMode = prefs.themeMode
        )
    }

    SettingsItemCard {
        Text(
            text = str(R.string.settings_language),
            style = VeloDS.type.title,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VeloIconAction(label = str(R.string.lang_arabic), glyph = "ع", selected = prefs.language == AppLanguage.ARABIC, modifier = Modifier.weight(1f).testTag("lang_arabic")) { viewModel.setLanguage(AppLanguage.ARABIC) }
            VeloIconAction(label = str(R.string.lang_english), glyph = "A", selected = prefs.language == AppLanguage.ENGLISH, modifier = Modifier.weight(1f).testTag("lang_english")) { viewModel.setLanguage(AppLanguage.ENGLISH) }
            VeloIconAction(label = str(R.string.lang_system), icon = VeloIcons.Phone, selected = prefs.language == AppLanguage.SYSTEM, modifier = Modifier.weight(1f).testTag("lang_system")) { viewModel.setLanguage(AppLanguage.SYSTEM) }
        }
    }

    SettingsItemCard {
        Text(
            text = str(R.string.settings_theme),
            style = VeloDS.type.title,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VeloIconAction(label = str(R.string.theme_soft_dark), icon = VeloIcons.DarkMode, selected = prefs.themeMode == ThemeMode.SOFT_DARK, modifier = Modifier.weight(1f).testTag("theme_soft_dark")) { viewModel.setThemeMode(ThemeMode.SOFT_DARK) }
            VeloIconAction(label = str(R.string.theme_amoled), icon = VeloIcons.Contrast, selected = prefs.themeMode == ThemeMode.AMOLED, modifier = Modifier.weight(1f).testTag("theme_amoled")) { viewModel.setThemeMode(ThemeMode.AMOLED) }
            VeloIconAction(label = str(R.string.theme_light), icon = VeloIcons.LightMode, selected = prefs.themeMode == ThemeMode.LIGHT, modifier = Modifier.weight(1f).testTag("theme_light")) { viewModel.setThemeMode(ThemeMode.LIGHT) }
            VeloIconAction(label = str(R.string.theme_auto_time), icon = VeloIcons.Schedule, selected = prefs.themeMode == ThemeMode.AUTO_TIME, modifier = Modifier.weight(1f).testTag("theme_auto_time")) { viewModel.setThemeMode(ThemeMode.AUTO_TIME) }
            VeloIconAction(label = str(R.string.theme_system), icon = VeloIcons.Phone, selected = prefs.themeMode == ThemeMode.SYSTEM, modifier = Modifier.weight(1f).testTag("theme_system")) { viewModel.setThemeMode(ThemeMode.SYSTEM) }
        }
    }

    SettingsItemCard {
        SettingsSwitchRow(
            title = str(R.string.settings_reduce_motion),
            subtitle = str(R.string.settings_reduce_motion_sub),
            checked = prefs.reduceMotion,
            onCheckedChange = viewModel::setReduceMotion,
            testTag = "switch_reduce_motion"
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        SettingsSwitchRow(
            title = str(R.string.settings_performance_mode),
            subtitle = str(R.string.settings_performance_mode_sub),
            checked = prefs.performanceMode,
            onCheckedChange = viewModel::setPerformanceMode,
            testTag = "switch_performance_mode"
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DownloadsSettingsSubPage(
    prefs: UserPreferences,
    viewModel: SettingsViewModel
) {
    val colors = VeloDS.colors

    SettingsItemCard {
        Text(
            text = str(R.string.settings_default_mode),
            style = VeloDS.type.title,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VeloIconAction(label = str(R.string.mode_video), icon = VeloIcons.Video, selected = prefs.defaultMediaType == MediaType.VIDEO, modifier = Modifier.weight(1f).testTag("default_mode_video")) { viewModel.setDefaultMediaType(MediaType.VIDEO) }
            VeloIconAction(label = str(R.string.mode_audio), icon = VeloIcons.Audio, selected = prefs.defaultMediaType == MediaType.AUDIO, modifier = Modifier.weight(1f).testTag("default_mode_audio")) { viewModel.setDefaultMediaType(MediaType.AUDIO) }
        }
    }

    SettingsItemCard {
        Text(
            text = str(R.string.settings_default_quality),
            style = VeloDS.type.title,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VeloIconAction(label = "360p", glyph = "SD", selected = prefs.defaultMaxHeight == 360, modifier = Modifier.weight(1f)) { viewModel.setDefaultQuality(360) }
            VeloIconAction(label = "480p", glyph = "SD", selected = prefs.defaultMaxHeight == 480, modifier = Modifier.weight(1f)) { viewModel.setDefaultQuality(480) }
            VeloIconAction(label = "720p", glyph = "HD", selected = prefs.defaultMaxHeight == 720, modifier = Modifier.weight(1f)) { viewModel.setDefaultQuality(720) }
            VeloIconAction(label = "1080p", glyph = "FHD", selected = prefs.defaultMaxHeight == 1080, modifier = Modifier.weight(1f)) { viewModel.setDefaultQuality(1080) }
            VeloIconAction(label = "1440p", glyph = "2K", selected = prefs.defaultMaxHeight == 1440, modifier = Modifier.weight(1f)) { viewModel.setDefaultQuality(1440) }
            VeloIconAction(label = "2160p", glyph = "4K", selected = prefs.defaultMaxHeight == 2160, modifier = Modifier.weight(1f)) { viewModel.setDefaultQuality(2160) }
        }
        Spacer(modifier = Modifier.height(VeloSpacing.sm))
        SettingsSwitchRow(
            title = str(R.string.settings_smart_quality),
            subtitle = str(R.string.settings_smart_quality_sub),
            checked = prefs.smartQualityEnabled,
            onCheckedChange = viewModel::setSmartQualityEnabled,
            testTag = "switch_smart_quality"
        )
    }

    SettingsItemCard {
        Text(
            text = str(R.string.settings_video_container),
            style = VeloDS.type.title,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        VeloSegmentedControl(
            items = VideoContainer.entries.map { container ->
                VeloSegmentItem(
                    value = container,
                    label = container.label,
                    testTag = "video_container_${container.ext}"
                )
            },
            selected = prefs.defaultVideoContainer,
            onSelect = viewModel::setDefaultVideoContainer
        )
    }

    SettingsItemCard {
        Text(
            text = str(R.string.settings_default_audio),
            style = VeloDS.type.title,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            AudioFormat.entries.forEach { fmt ->
                VeloChip(
                    label = fmt.label,
                    selected = prefs.defaultAudioFormat == fmt,
                    onClick = { viewModel.setDefaultAudioFormat(fmt) },
                    numeric = true
                )
            }
        }
        Spacer(modifier = Modifier.height(VeloSpacing.sm))
        Text(
            text = str(R.string.settings_audio_bitrate),
            style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        VeloSegmentedControl(
            items = listOf(
                VeloSegmentItem(128, "128k", "bitrate_128"),
                VeloSegmentItem(192, "192k", "bitrate_192"),
                VeloSegmentItem(320, "320k", "bitrate_320")
            ),
            selected = prefs.defaultAudioBitrateKbps,
            onSelect = viewModel::setDefaultAudioBitrateKbps
        )
    }

    SettingsItemCard {
        SettingsSwitchRow(
            title = str(R.string.settings_embed_artwork),
            subtitle = str(R.string.settings_embed_artwork_sub),
            checked = prefs.embedArtwork,
            onCheckedChange = viewModel::setEmbedArtwork,
            testTag = "switch_embed_artwork"
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        SettingsSwitchRow(
            title = str(R.string.settings_remember_choices),
            subtitle = str(R.string.settings_remember_choices_sub),
            checked = prefs.rememberCaptureChoices,
            onCheckedChange = viewModel::setRememberCaptureChoices,
            testTag = "switch_remember_choices"
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EngineSettingsSubPage(
    prefs: UserPreferences,
    uiState: SettingsUiState,
    viewModel: SettingsViewModel
) {
    val colors = VeloDS.colors
    val verText = uiState.engineVersionText.ifBlank {
        prefs.engineVersion.ifBlank { str(R.string.settings_engine_unknown) }
    }

    SettingsItemCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = str(R.string.settings_concurrent),
                style = VeloDS.type.title,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(VeloRadii.pill))
                    .background(colors.accentSoft)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "${prefs.maxConcurrentDownloads} / 20",
                    style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.Bold),
                    color = colors.accent
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        VeloSlider(
            value = prefs.maxConcurrentDownloads.toFloat(),
            onValueChange = { viewModel.setMaxConcurrent(it.roundToInt().coerceIn(1, 20)) },
            valueRange = 1f..20f,
            steps = 18,
            modifier = Modifier.testTag("concurrent_downloads_slider")
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            listOf(1, 2, 3, 5, 8, 12, 16, 20).forEach { count ->
                VeloChip(
                    label = count.toString(),
                    selected = prefs.maxConcurrentDownloads == count,
                    numeric = true,
                    onClick = { viewModel.setMaxConcurrent(count) },
                    modifier = Modifier.testTag("concurrent_$count")
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = str(R.string.settings_concurrent_ram_note),
            style = VeloDS.type.caption,
            color = colors.textSecondary
        )
    }

    SettingsItemCard {
        Text(
            text = str(R.string.settings_concurrent_fragments),
            style = VeloDS.type.title,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = str(R.string.settings_concurrent_fragments_sub),
            style = VeloDS.type.caption,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            (1..8).forEach { count ->
                VeloChip(
                    label = count.toString(),
                    selected = prefs.concurrentFragments == count,
                    numeric = true,
                    onClick = { viewModel.setConcurrentFragments(count) },
                    modifier = Modifier.testTag("concurrent_fragments_$count")
                )
            }
        }
    }

    SettingsItemCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = str(R.string.settings_direct_segments),
                style = VeloDS.type.title,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(VeloRadii.pill))
                    .background(colors.accentSoft)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "${prefs.directSegments}",
                    style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.Bold),
                    color = colors.accent
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = str(R.string.settings_direct_segments_sub),
            style = VeloDS.type.caption,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(6.dp))
        VeloSlider(
            value = prefs.directSegments.toFloat(),
            onValueChange = { viewModel.setDirectSegments(it.roundToInt().coerceIn(1, 16)) },
            valueRange = 1f..16f,
            steps = 14,
            modifier = Modifier.testTag("direct_segments_slider")
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            listOf(1, 2, 4, 8, 12, 16).forEach { count ->
                VeloChip(
                    label = count.toString(),
                    selected = prefs.directSegments == count,
                    numeric = true,
                    onClick = { viewModel.setDirectSegments(count) },
                    modifier = Modifier.testTag("direct_segments_$count")
                )
            }
        }
    }

    SettingsItemCard {
        SettingsKeyValueRow(
            label = str(R.string.settings_chunk_size_label),
            value = str(R.string.settings_chunk_size_value),
            highlightValue = true
        )
    }

    if (BuildConfig.ENABLE_YTDLP) {
        SettingsItemCard {
            SettingsKeyValueRow(
                label = str(R.string.settings_engine_version),
                value = verText,
                highlightValue = true
            )
            Spacer(modifier = Modifier.height(VeloSpacing.sm))
            VeloButton(
                text = if (uiState.isUpdatingEngine) str(R.string.settings_updating_engine)
                else str(R.string.settings_update_engine),
                leadingIcon = VeloIcons.Refresh,
                loading = uiState.isUpdatingEngine,
                fillWidth = true,
                onClick = viewModel::updateEngine,
                modifier = Modifier.testTag("update_engine_button")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StorageSettingsSubPage(
    prefs: UserPreferences,
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    onOpenVaultStats: () -> Unit,
    onOpenDriveBackup: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val colors = VeloDS.colors
    val localizedContext = LocalLocalizedContext.current
    var templateDraft by remember(prefs.filenameTemplate) {
        mutableStateOf(prefs.filenameTemplate)
    }
    val isArabicLocale = localizedContext.resources.configuration.locales[0]?.language == "ar"
    val templateSavedMsg = str(R.string.settings_template_saved)

    SettingsItemCard {
        Text(
            text = str(R.string.settings_filename_template),
            style = VeloDS.type.title,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        VeloTextField(
            value = templateDraft,
            onValueChange = { templateDraft = it },
            placeholder = "{title}",
            numeric = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("filename_template_input")
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            FilenameTemplateFormatter.AVAILABLE_TOKENS.forEach { token ->
                VeloChip(
                    label = token,
                    selected = templateDraft.contains(token, ignoreCase = true),
                    numeric = true,
                    onClick = {
                        templateDraft = if (templateDraft.isBlank()) token
                        else "${templateDraft.trimEnd()}_$token"
                    }
                )
            }
        }
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        Text(
            text = str(
                R.string.settings_template_preview,
                FilenameTemplateFormatter.samplePreview(templateDraft, isArabicLocale)
            ),
            style = VeloDS.type.monoTabular,
            color = colors.accent
        )
        if (templateDraft.trim() != prefs.filenameTemplate.trim()) {
            Spacer(modifier = Modifier.height(VeloSpacing.xs))
            VeloButton(
                text = str(R.string.settings_template_save),
                leadingIcon = VeloIcons.Check,
                variant = VeloButtonVariant.Secondary,
                fillWidth = true,
                onClick = {
                    viewModel.setFilenameTemplate(templateDraft)
                    onShowMessage(templateSavedMsg)
                },
                modifier = Modifier.testTag("save_filename_template_button")
            )
        }
    }

    SettingsItemCard {
        SettingsSwitchRow(
            title = str(R.string.settings_auto_subfolder),
            subtitle = str(R.string.settings_auto_subfolder_sub),
            checked = prefs.autoSubfolderByPlatform,
            onCheckedChange = viewModel::setAutoSubfolderByPlatform,
            testTag = "switch_auto_subfolder"
        )
    }

    SettingsItemCard {
        SettingsKeyValueRow(
            label = str(R.string.settings_vault_video_path),
            value = "Movies/Velo"
        )
        Spacer(modifier = Modifier.height(4.dp))
        SettingsKeyValueRow(
            label = str(R.string.settings_vault_audio_path),
            value = "Music/Velo"
        )
        Spacer(modifier = Modifier.height(4.dp))
        SettingsKeyValueRow(
            label = str(R.string.settings_vault_direct_path),
            value = "Downloads/Velo"
        )
    }

    SettingsItemCard {
        VeloButton(
            text = str(R.string.drive_sheet_title),
            leadingIcon = VeloIcons.Public,
            variant = VeloButtonVariant.Primary,
            fillWidth = true,
            onClick = onOpenDriveBackup,
            modifier = Modifier.testTag("settings_drive_backup_button")
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        VeloButton(
            text = str(R.string.settings_storage_stats),
            leadingIcon = VeloIcons.BarChart,
            variant = VeloButtonVariant.Secondary,
            fillWidth = true,
            onClick = onOpenVaultStats,
            modifier = Modifier.testTag("settings_storage_stats_button")
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            VeloButton(
                text = str(R.string.settings_export_backup),
                leadingIcon = VeloIcons.BackupExport,
                variant = VeloButtonVariant.Secondary,
                loading = uiState.isBackingUp,
                onClick = onExportBackup,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_export_backup_button")
            )
            VeloButton(
                text = str(R.string.settings_import_backup),
                leadingIcon = VeloIcons.BackupImport,
                variant = VeloButtonVariant.Secondary,
                loading = uiState.isBackingUp,
                onClick = onImportBackup,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_import_backup_button")
            )
        }
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        Text(
            text = str(R.string.trash_retention_label),
            style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            listOf(7, 14, 30, 60).forEach { days ->
                VeloChip(
                    label = str(R.string.trash_retention_days_fmt, days),
                    selected = prefs.trashRetentionDays == days,
                    numeric = true,
                    onClick = { viewModel.setTrashRetentionDays(days) }
                )
            }
        }
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        var confirmClearCache by remember { mutableStateOf(false) }
        VeloConfirmSheet(
            visible = confirmClearCache,
            title = str(R.string.settings_clear_cache),
            message = if (LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar") "هيتم حذف الملفات المؤقتة بس، وملفاتك المكتملة مش هتتمس." else "Only temporary files will be deleted. Completed files stay untouched.",
            confirmLabel = str(R.string.action_delete),
            cancelLabel = str(R.string.action_cancel),
            onConfirm = {
                confirmClearCache = false
                viewModel.clearTempCache { freed -> localizedContext.getString(R.string.settings_cache_cleared, freed) }
            },
            onDismiss = { confirmClearCache = false }
        )
        VeloButton(
            text = str(R.string.settings_clear_cache),
            leadingIcon = VeloIcons.Clean,
            variant = VeloButtonVariant.Ghost,
            fillWidth = true,
            onClick = { confirmClearCache = true },
            modifier = Modifier.testTag("clear_cache_button")
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NetworkSettingsSubPage(
    prefs: UserPreferences,
    viewModel: SettingsViewModel
) {
    val colors = VeloDS.colors

    SettingsItemCard {
        SettingsSwitchRow(
            title = str(R.string.settings_wifi_only),
            subtitle = str(R.string.settings_wifi_only_sub),
            checked = prefs.wifiOnly,
            onCheckedChange = viewModel::setWifiOnly,
            testTag = "switch_wifi_only"
        )
    }

    SettingsItemCard {
        SettingsSwitchRow(
            title = str(R.string.settings_confirm_size),
            subtitle = str(R.string.settings_confirm_size_sub),
            checked = prefs.confirmBeforeDownload,
            onCheckedChange = viewModel::setConfirmBeforeDownload,
            testTag = "switch_confirm_size"
        )
    }

    SettingsItemCard {
        Text(
            text = str(R.string.settings_speed_limit),
            style = VeloDS.type.title,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            listOf(0, 512, 1024, 2048, 5120).forEach { limit ->
                val label = if (limit == 0) str(R.string.speed_limit_unlimited)
                else str(R.string.speed_limit_kbps_fmt, limit)
                VeloChip(
                    label = label,
                    selected = prefs.globalSpeedLimitKbps == limit,
                    numeric = limit > 0,
                    onClick = { viewModel.setGlobalSpeedLimitKbps(limit) },
                    modifier = Modifier.testTag("settings_speed_limit_$limit")
                )
            }
        }
    }

    SettingsItemCard {
        SettingsSwitchRow(
            title = str(R.string.settings_charging_only),
            subtitle = str(R.string.settings_charging_only_sub),
            checked = prefs.scheduleChargingOnly,
            onCheckedChange = viewModel::setScheduleChargingOnly,
            testTag = "switch_charging_only"
        )
    }

    val quotaResetMsg = str(R.string.network_quota_reset_done)
    SettingsItemCard {
        Text(
            text = str(R.string.network_mobile_quota_title),
            style = VeloDS.type.title,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = str(
                R.string.network_mobile_quota_used_fmt,
                com.mediaarchiver.engine.formatBytes(prefs.mobileDataUsedBytes)
            ),
            style = VeloDS.type.monoTabular,
            color = colors.accent
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            listOf(0L, 500L, 2048L, 5120L, 10240L).forEach { mb ->
                val label = when (mb) {
                    0L -> str(R.string.speed_limit_unlimited)
                    in 1024L..Long.MAX_VALUE -> "${mb / 1024} GB"
                    else -> "$mb MB"
                }
                VeloChip(
                    label = label,
                    selected = prefs.mobileDataQuotaMb == mb,
                    numeric = mb > 0L,
                    onClick = { viewModel.setMobileDataQuotaMb(mb) }
                )
            }
        }
        if (prefs.mobileDataUsedBytes > 0L) {
            Spacer(modifier = Modifier.height(VeloSpacing.xs))
            VeloButton(
                text = str(R.string.network_quota_reset_btn),
                variant = VeloButtonVariant.Ghost,
                fillWidth = true,
                onClick = { viewModel.resetMobileDataUsage(quotaResetMsg) }
            )
        }
    }
}

@Composable
internal fun PrivacySettingsSubPage(
    prefs: UserPreferences,
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    onImportCookies: () -> Unit
) {
    val colors = VeloDS.colors
    val localizedContext = LocalLocalizedContext.current

    SettingsItemCard {
        SettingsSwitchRow(
            title = str(R.string.privacy_vault_biometric_title),
            subtitle = str(R.string.privacy_vault_biometric_sub),
            checked = prefs.privateVaultBiometricLock,
            onCheckedChange = viewModel::setPrivateVaultBiometricLock,
            testTag = "switch_vault_biometric"
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        SettingsSwitchRow(
            title = str(R.string.privacy_hide_recents_title),
            subtitle = str(R.string.privacy_hide_recents_sub),
            checked = prefs.hideInRecents,
            onCheckedChange = viewModel::setHideInRecents,
            testTag = "switch_hide_recents"
        )
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        SettingsSwitchRow(
            title = str(R.string.privacy_incognito_default_title),
            subtitle = str(R.string.privacy_incognito_default_sub),
            checked = prefs.incognitoModeDefault,
            onCheckedChange = viewModel::setIncognitoModeDefault,
            testTag = "switch_incognito_default"
        )
    }

    SettingsItemCard {
        VeloButton(
            text = if (uiState.hasCookies) str(R.string.settings_replace_cookies)
            else str(R.string.settings_import_cookies),
            leadingIcon = VeloIcons.Cookie,
            variant = VeloButtonVariant.Secondary,
            fillWidth = true,
            onClick = onImportCookies,
            modifier = Modifier.testTag("import_cookies_button")
        )
        if (uiState.hasCookies) {
            Spacer(modifier = Modifier.height(VeloSpacing.xs))
            var confirmDeleteCookies by remember { mutableStateOf(false) }
            VeloConfirmSheet(
                visible = confirmDeleteCookies,
                title = str(R.string.settings_delete_cookies),
                message = if (localizedContext.resources.configuration.locales[0]?.language == "ar") "هتحتاج تسجل دخولك تاني في المواقع اللي كنت رابطها." else "You will need to sign in again on sites you had linked.",
                confirmLabel = str(R.string.action_delete),
                cancelLabel = str(R.string.action_cancel),
                onConfirm = {
                    confirmDeleteCookies = false
                    viewModel.deleteCookies(localizedContext.getString(R.string.settings_cookies_deleted))
                },
                onDismiss = { confirmDeleteCookies = false }
            )
            VeloButton(
                text = str(R.string.settings_delete_cookies),
                leadingIcon = VeloIcons.Delete,
                variant = VeloButtonVariant.Destructive,
                fillWidth = true,
                onClick = { confirmDeleteCookies = true },
                modifier = Modifier.testTag("delete_cookies_button")
            )
        }
    }

    if (BuildConfig.ENABLE_YTDLP) {
        SettingsItemCard {
            VeloTextField(
                value = uiState.poToken,
                onValueChange = viewModel::onPoTokenChange,
                label = str(R.string.settings_po_token),
                placeholder = "web.gvs+...",
                numeric = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("po_token_input")
            )
            Spacer(modifier = Modifier.height(VeloSpacing.sm))
            VeloTextField(
                value = uiState.visitorData,
                onValueChange = viewModel::onVisitorDataChange,
                label = str(R.string.settings_visitor_data),
                numeric = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("visitor_data_input")
            )
            Spacer(modifier = Modifier.height(VeloSpacing.sm))
            VeloButton(
                text = str(R.string.settings_save_advanced),
                leadingIcon = VeloIcons.Check,
                variant = VeloButtonVariant.Primary,
                fillWidth = true,
                onClick = {
                    viewModel.saveAdvancedTokens(
                        localizedContext.getString(R.string.settings_advanced_saved)
                    )
                },
                modifier = Modifier.testTag("save_advanced_tokens_button")
            )
            Spacer(modifier = Modifier.height(VeloSpacing.xs))
            Text(
                text = str(R.string.settings_po_hint),
                style = VeloDS.type.caption,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
internal fun AboutSettingsSubPage(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    onOpenDoctor: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit = {},
    onOpenLicenses: () -> Unit = {}
) {
    val colors = VeloDS.colors
    val activityContext = LocalContext.current
    val isArabicLocale = LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"
    val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "arm64-v8a" }

    SettingsItemCard {
        SettingsKeyValueRow(
            label = str(R.string.settings_app_version),
            value = "v${BuildConfig.VERSION_NAME}",
            highlightValue = true
        )
        Spacer(modifier = Modifier.height(4.dp))
        SettingsKeyValueRow(
            label = str(R.string.settings_device_abi),
            value = primaryAbi
        )
        Spacer(modifier = Modifier.height(VeloSpacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            VeloButton(
                text = str(R.string.doctor_title),
                leadingIcon = VeloIcons.Fix,
                variant = VeloButtonVariant.Primary,
                onClick = onOpenDoctor,
                modifier = Modifier
                    .weight(1f)
                    .testTag("download_doctor_button")
            )
            VeloButton(
                text = str(R.string.doctor_copy_diagnostics),
                leadingIcon = VeloIcons.Copy,
                variant = VeloButtonVariant.Secondary,
                onClick = viewModel::generateDiagnosticsReport,
                modifier = Modifier
                    .weight(1f)
                    .testTag("copy_zero_secret_diag_button")
            )
        }
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            VeloButton(
                text = if (isArabicLocale) "سياسة الخصوصية" else "Privacy Policy",
                leadingIcon = VeloIcons.Privacy,
                variant = VeloButtonVariant.Ghost,
                onClick = onOpenPrivacyPolicy,
                modifier = Modifier
                    .weight(1f)
                    .testTag("about_privacy_policy_button")
            )
            VeloButton(
                text = if (isArabicLocale) "التراخيص" else "Licenses",
                leadingIcon = VeloIcons.Info,
                variant = VeloButtonVariant.Ghost,
                onClick = onOpenLicenses,
                modifier = Modifier
                    .weight(1f)
                    .testTag("about_oss_licenses_button")
            )
        }
        Spacer(modifier = Modifier.height(VeloSpacing.xs))
        VeloButton(
            text = if (isArabicLocale) "تصدير تقرير أخطاء معقّم (ZIP)" else "Export Sanitized Bug Report (ZIP)",
            leadingIcon = VeloIcons.Share,
            variant = VeloButtonVariant.Secondary,
            fillWidth = true,
            onClick = {
                viewModel.exportSanitizedBugReportZip { zipFile ->
                    val uri = androidx.core.content.FileProvider.getUriForFile(
                        activityContext,
                        "${activityContext.packageName}.fileprovider",
                        zipFile
                    )
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/zip"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    runCatching {
                        activityContext.startActivity(
                            Intent.createChooser(shareIntent, "Bug Report")
                        )
                    }
                }
            },
            modifier = Modifier.testTag("about_export_bug_zip_button")
        )
    }

    if (BuildConfig.ENABLE_SELF_UPDATER) {
        SettingsItemCard {
            when (val update = uiState.appUpdateResult) {
                is UpdateCheckResult.UpdateAvailable -> {
                    VeloBentoCard(
                        tone = VeloCardTone.Elevated,
                        cornerRadius = VeloRadii.md,
                        contentPadding = PaddingValues(VeloSpacing.sm),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(VeloRadii.pill))
                                    .background(colors.accentSoft)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = str(R.string.settings_update_available, update.latestVersion),
                                    style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                                    color = colors.accent
                                )
                            }
                        }
                        if (update.releaseNotes.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = update.releaseNotes,
                                style = VeloDS.type.caption,
                                color = colors.textSecondary,
                                maxLines = 3
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        VeloButton(
                            text = str(R.string.settings_update_now),
                            leadingIcon = VeloIcons.Capture,
                            variant = VeloButtonVariant.Primary,
                            fillWidth = true,
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(update.downloadUrl))
                                activityContext.startActivity(intent)
                            },
                            modifier = Modifier.testTag("app_update_now_button")
                        )
                    }
                    Spacer(modifier = Modifier.height(VeloSpacing.sm))
                }
                is UpdateCheckResult.UpToDate -> {
                    Text(
                        text = str(R.string.settings_up_to_date, update.currentVersion),
                        style = VeloDS.type.caption,
                        color = colors.success
                    )
                    Spacer(modifier = Modifier.height(VeloSpacing.xs))
                }
                is UpdateCheckResult.Error -> {
                    Text(
                        text = str(R.string.settings_update_check_failed, update.message),
                        style = VeloDS.type.caption,
                        color = colors.danger
                    )
                    Spacer(modifier = Modifier.height(VeloSpacing.xs))
                }
                null -> Unit
            }

            VeloButton(
                text = if (uiState.isCheckingAppUpdate) str(R.string.settings_checking_update)
                else str(R.string.settings_check_app_update),
                leadingIcon = VeloIcons.Update,
                variant = VeloButtonVariant.Secondary,
                loading = uiState.isCheckingAppUpdate,
                fillWidth = true,
                onClick = { viewModel.checkForAppUpdate(silent = false) },
                modifier = Modifier.testTag("check_app_update_button")
            )
        }
    }
}
