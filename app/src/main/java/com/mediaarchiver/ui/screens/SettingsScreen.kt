package com.mediaarchiver.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mediaarchiver.BuildConfig
import com.mediaarchiver.R
import com.mediaarchiver.data.db.AudioFormat
import com.mediaarchiver.data.db.MediaType
import com.mediaarchiver.data.db.VideoContainer
import com.mediaarchiver.data.prefs.AppLanguage
import com.mediaarchiver.data.prefs.ThemeMode
import com.mediaarchiver.domain.FilenameTemplateFormatter
import com.mediaarchiver.engine.UpdateCheckResult
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloEmptyState
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSearchField
import com.mediaarchiver.ui.designsystem.VeloSegmentItem
import com.mediaarchiver.ui.designsystem.VeloSegmentedControl
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloTextField
import com.mediaarchiver.ui.theme.LocalLocalizedContext
import com.mediaarchiver.ui.theme.str
import com.mediaarchiver.ui.viewmodel.SettingsSection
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
    val vaultHealth by viewModel.vaultHealth.collectAsStateWithLifecycle()
    val localizedContext = LocalLocalizedContext.current
    val activityContext = LocalContext.current
    val colors = VeloDS.colors
    var showVaultStatsSheet by remember { mutableStateOf(false) }

    val expandedMap = remember {
        mutableStateMapOf(
            SettingsSection.APPEARANCE to true,
            SettingsSection.DOWNLOADS to true,
            SettingsSection.NETWORK to false,
            SettingsSection.STORAGE to false,
            SettingsSection.ENGINE to false,
            SettingsSection.PRIVACY to false,
            SettingsSection.ABOUT to true
        )
    }

    val cookiePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            viewModel.importCookies(
                uri = uri,
                okMessage = localizedContext.getString(R.string.settings_cookies_imported),
                failMessage = localizedContext.getString(R.string.settings_cookies_failed)
            )
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackup(
                uri = uri,
                okFormatter = { tasks, cols, tagsCount ->
                    localizedContext.getString(R.string.settings_backup_exported, tasks, cols, tagsCount)
                },
                failMessage = localizedContext.getString(R.string.settings_backup_failed)
            )
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importBackup(
                uri = uri,
                okFormatter = { tasks, cols, tagsCount ->
                    localizedContext.getString(R.string.settings_backup_imported, tasks, cols, tagsCount)
                },
                failMessage = localizedContext.getString(R.string.settings_backup_failed)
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

    val query = uiState.searchQuery.trim().lowercase()
    val isSearching = query.isNotEmpty()

    fun matches(vararg terms: String): Boolean {
        if (!isSearching) return true
        return terms.any { it.lowercase().contains(query) }
    }

    val appearanceTitle = str(R.string.settings_appearance_section)
    val downloadsTitle = str(R.string.settings_download_section)
    val networkTitle = str(R.string.settings_network_section)
    val storageTitle = str(R.string.settings_storage_section)
    val engineTitle = str(R.string.settings_engine_section)
    val privacyTitle = str(R.string.settings_privacy_section)
    val aboutTitle = str(R.string.settings_about_section)

    val showAppearance = matches(
        appearanceTitle, str(R.string.settings_language), str(R.string.settings_theme),
        str(R.string.settings_reduce_motion), "dark", "amoled", "light", "theme", "arabic", "english",
        "داكن", "فاتح", "مظهر", "لغة", "حركة"
    )
    val showDownloads = matches(
        downloadsTitle, str(R.string.settings_concurrent), str(R.string.settings_default_mode),
        str(R.string.settings_default_quality), str(R.string.settings_default_audio),
        str(R.string.settings_remember_choices), str(R.string.settings_video_container),
        str(R.string.settings_audio_bitrate), str(R.string.settings_embed_artwork),
        str(R.string.settings_filename_template), str(R.string.settings_auto_subfolder),
        str(R.string.settings_smart_quality),
        "quality", "audio", "video", "mkv", "webm", "flac", "bitrate", "template", "artwork",
        "smart", "subfolder", "جودة", "تحميل", "تزامن", "قالب", "غلاف", "ذكية", "مجلد"
    )
    val showNetwork = matches(
        networkTitle, str(R.string.settings_wifi_only), str(R.string.settings_confirm_size),
        str(R.string.settings_speed_limit), str(R.string.settings_charging_only),
        "wifi", "network", "data", "speed", "limit", "charging",
        "واي فاي", "شبكة", "حجم", "سرعة", "حد", "شحن"
    )
    val showStorage = matches(
        storageTitle, str(R.string.settings_vault_video_path), str(R.string.settings_vault_audio_path),
        str(R.string.settings_clear_cache), str(R.string.settings_storage_stats),
        str(R.string.settings_export_backup), str(R.string.settings_import_backup),
        "cache", "storage", "movies", "music", "stats", "analytics", "backup", "json", "restore",
        "تخزين", "مؤقتة", "مسار", "إحصائيات", "نسخة", "احتياطية", "استعادة"
    )
    val showEngine = matches(
        engineTitle, str(R.string.settings_engine_version), str(R.string.settings_update_engine),
        "yt-dlp", "ffmpeg", "engine", "محرك"
    )
    val showPrivacy = matches(
        privacyTitle, str(R.string.settings_import_cookies), str(R.string.settings_po_token),
        str(R.string.settings_visitor_data), "cookies", "youtube", "token", "privacy", "كوكيز", "خصوصية"
    )
    val showAbout = matches(
        aboutTitle, str(R.string.settings_app_version), str(R.string.settings_check_app_update),
        "update", "version", "github", "abi", "تحديث", "إصدار", "حول"
    )

    val hasAnyMatch = showAppearance || showDownloads || showNetwork ||
        showStorage || showEngine || showPrivacy || showAbout

    val currentThemeLabel = when (prefs.themeMode) {
        ThemeMode.SOFT_DARK -> str(R.string.theme_soft_dark)
        ThemeMode.AMOLED -> str(R.string.theme_amoled)
        ThemeMode.LIGHT -> str(R.string.theme_light)
        ThemeMode.AUTO_TIME -> str(R.string.theme_auto_time)
        ThemeMode.SYSTEM -> str(R.string.theme_system)
    }
    val currentLanguageLabel = when (prefs.language) {
        AppLanguage.ARABIC -> str(R.string.lang_arabic)
        AppLanguage.ENGLISH -> str(R.string.lang_english)
        AppLanguage.SYSTEM -> str(R.string.lang_system)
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
                .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
        ) {
            Text(
                text = str(R.string.nav_settings),
                style = VeloDS.type.display,
                color = colors.textPrimary
            )

            VeloSearchField(
                query = uiState.searchQuery,
                onQueryChange = viewModel::onSearchQueryChange,
                placeholder = str(R.string.settings_search_hint),
                clearContentDescription = str(R.string.action_clear),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_search_input")
            )

            if (!hasAnyMatch) {
                VeloEmptyState(
                    icon = VeloIcons.Search,
                    title = str(R.string.settings_search_empty_title),
                    subtitle = str(R.string.settings_search_empty_subtitle),
                    actionLabel = str(R.string.action_clear),
                    onAction = { viewModel.onSearchQueryChange("") },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // 1. Appearance & Motion (with Live Miniature Preview)
            if (showAppearance) {
                SettingsBentoSection(
                    title = appearanceTitle,
                    subtitle = "$currentThemeLabel • $currentLanguageLabel",
                    icon = VeloIcons.Palette,
                    expanded = isSearching || (expandedMap[SettingsSection.APPEARANCE] == true),
                    onToggleExpand = {
                        expandedMap[SettingsSection.APPEARANCE] = !(expandedMap[SettingsSection.APPEARANCE] ?: true)
                    },
                    sectionTag = "section_appearance",
                    onReset = {
                        viewModel.resetSection(
                            SettingsSection.APPEARANCE,
                            localizedContext.getString(R.string.settings_section_reset_done)
                        )
                    },
                    resetTag = "reset_appearance_button"
                ) {
                    SettingsLiveThemePreview(
                        themeLabel = currentThemeLabel,
                        languageLabel = currentLanguageLabel
                    )

                    Text(
                        text = str(R.string.settings_language),
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary
                    )
                    VeloSegmentedControl(
                        items = listOf(
                            VeloSegmentItem(AppLanguage.ARABIC, str(R.string.lang_arabic), "lang_arabic"),
                            VeloSegmentItem(AppLanguage.ENGLISH, str(R.string.lang_english), "lang_english"),
                            VeloSegmentItem(AppLanguage.SYSTEM, str(R.string.lang_system), "lang_system")
                        ),
                        selected = prefs.language,
                        onSelect = viewModel::setLanguage
                    )

                    Text(
                        text = str(R.string.settings_theme),
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                    ) {
                        val themes = listOf(
                            ThemeMode.SOFT_DARK to str(R.string.theme_soft_dark),
                            ThemeMode.AMOLED to str(R.string.theme_amoled),
                            ThemeMode.LIGHT to str(R.string.theme_light),
                            ThemeMode.AUTO_TIME to str(R.string.theme_auto_time),
                            ThemeMode.SYSTEM to str(R.string.theme_system)
                        )
                        themes.forEach { (mode, label) ->
                            VeloChip(
                                label = label,
                                selected = prefs.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                modifier = Modifier.testTag("theme_${mode.name.lowercase()}")
                            )
                        }
                    }

                    SettingsSwitchRow(
                        title = str(R.string.settings_reduce_motion),
                        subtitle = str(R.string.settings_reduce_motion_sub),
                        checked = prefs.reduceMotion,
                        onCheckedChange = viewModel::setReduceMotion,
                        testTag = "switch_reduce_motion"
                    )
                }
            }

            // 2. Downloads
            if (showDownloads) {
                val modeSummary = if (prefs.defaultMediaType == MediaType.VIDEO) {
                    "${str(R.string.mode_video)} • ${prefs.defaultMaxHeight}p"
                } else {
                    "${str(R.string.mode_audio)} • ${prefs.defaultAudioFormat.label}"
                }
                SettingsBentoSection(
                    title = downloadsTitle,
                    subtitle = "$modeSummary • ×${prefs.maxConcurrentDownloads}",
                    icon = VeloIcons.Tune,
                    expanded = isSearching || (expandedMap[SettingsSection.DOWNLOADS] == true),
                    onToggleExpand = {
                        expandedMap[SettingsSection.DOWNLOADS] = !(expandedMap[SettingsSection.DOWNLOADS] ?: true)
                    },
                    sectionTag = "section_downloads",
                    onReset = {
                        viewModel.resetSection(
                            SettingsSection.DOWNLOADS,
                            localizedContext.getString(R.string.settings_section_reset_done)
                        )
                    },
                    resetTag = "reset_downloads_button"
                ) {
                    Text(
                        text = str(R.string.settings_concurrent),
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary
                    )
                    VeloSegmentedControl(
                        items = listOf(
                            VeloSegmentItem(1, "1", "concurrent_1"),
                            VeloSegmentItem(2, "2", "concurrent_2"),
                            VeloSegmentItem(3, "3", "concurrent_3")
                        ),
                        selected = prefs.maxConcurrentDownloads,
                        onSelect = viewModel::setMaxConcurrent
                    )

                    Text(
                        text = str(R.string.settings_default_mode),
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary
                    )
                    VeloSegmentedControl(
                        items = listOf(
                            VeloSegmentItem(MediaType.VIDEO, str(R.string.mode_video), "default_mode_video"),
                            VeloSegmentItem(MediaType.AUDIO, str(R.string.mode_audio), "default_mode_audio")
                        ),
                        selected = prefs.defaultMediaType,
                        onSelect = viewModel::setDefaultMediaType
                    )

                    Text(
                        text = str(R.string.settings_default_quality),
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                    ) {
                        listOf(360, 480, 720, 1080, 1440, 2160).forEach { h ->
                            VeloChip(
                                label = "${h}p",
                                selected = prefs.defaultMaxHeight == h,
                                onClick = { viewModel.setDefaultQuality(h) },
                                numeric = true
                            )
                        }
                    }

                    Text(
                        text = str(R.string.settings_default_audio),
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary
                    )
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

                    SettingsSwitchRow(
                        title = str(R.string.settings_smart_quality),
                        subtitle = str(R.string.settings_smart_quality_sub),
                        checked = prefs.smartQualityEnabled,
                        onCheckedChange = viewModel::setSmartQualityEnabled,
                        testTag = "switch_smart_quality"
                    )

                    Text(
                        text = str(R.string.settings_video_container),
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary
                    )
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

                    Text(
                        text = str(R.string.settings_audio_bitrate),
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary
                    )
                    VeloSegmentedControl(
                        items = listOf(
                            VeloSegmentItem(128, "128k", "bitrate_128"),
                            VeloSegmentItem(192, "192k", "bitrate_192"),
                            VeloSegmentItem(320, "320k", "bitrate_320")
                        ),
                        selected = prefs.defaultAudioBitrateKbps,
                        onSelect = viewModel::setDefaultAudioBitrateKbps
                    )

                    SettingsSwitchRow(
                        title = str(R.string.settings_embed_artwork),
                        subtitle = str(R.string.settings_embed_artwork_sub),
                        checked = prefs.embedArtwork,
                        onCheckedChange = viewModel::setEmbedArtwork,
                        testTag = "switch_embed_artwork"
                    )

                    var templateDraft by remember(prefs.filenameTemplate) {
                        mutableStateOf(prefs.filenameTemplate)
                    }
                    val isArabicLocale = localizedContext.resources.configuration.locales[0]?.language == "ar"
                    val templateSavedMsg = str(R.string.settings_template_saved)

                    Text(
                        text = str(R.string.settings_filename_template),
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary
                    )
                    VeloTextField(
                        value = templateDraft,
                        onValueChange = { templateDraft = it },
                        placeholder = "{title}",
                        numeric = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("filename_template_input")
                    )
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
                    Text(
                        text = str(
                            R.string.settings_template_preview,
                            FilenameTemplateFormatter.samplePreview(templateDraft, isArabicLocale)
                        ),
                        style = VeloDS.type.monoTabular,
                        color = colors.accent
                    )
                    if (templateDraft.trim() != prefs.filenameTemplate.trim()) {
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

                    SettingsSwitchRow(
                        title = str(R.string.settings_auto_subfolder),
                        subtitle = str(R.string.settings_auto_subfolder_sub),
                        checked = prefs.autoSubfolderByPlatform,
                        onCheckedChange = viewModel::setAutoSubfolderByPlatform,
                        testTag = "switch_auto_subfolder"
                    )

                    SettingsSwitchRow(
                        title = str(R.string.settings_remember_choices),
                        subtitle = str(R.string.settings_remember_choices_sub),
                        checked = prefs.rememberCaptureChoices,
                        onCheckedChange = viewModel::setRememberCaptureChoices,
                        testTag = "switch_remember_choices"
                    )
                }
            }

            // 3. Network
            if (showNetwork) {
                val baseNet = if (prefs.wifiOnly) str(R.string.settings_wifi_only) else str(R.string.settings_network_any)
                val netSummary = if (prefs.globalSpeedLimitKbps > 0) {
                    "$baseNet • ${str(R.string.speed_limit_kbps_fmt, prefs.globalSpeedLimitKbps)}"
                } else {
                    baseNet
                }
                SettingsBentoSection(
                    title = networkTitle,
                    subtitle = netSummary,
                    icon = VeloIcons.Wifi,
                    expanded = isSearching || (expandedMap[SettingsSection.NETWORK] == true),
                    onToggleExpand = {
                        expandedMap[SettingsSection.NETWORK] = !(expandedMap[SettingsSection.NETWORK] ?: false)
                    },
                    sectionTag = "section_network",
                    onReset = {
                        viewModel.resetSection(
                            SettingsSection.NETWORK,
                            localizedContext.getString(R.string.settings_section_reset_done)
                        )
                    },
                    resetTag = "reset_network_button"
                ) {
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

                    Text(
                        text = str(R.string.settings_speed_limit),
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary
                    )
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

                    SettingsSwitchRow(
                        title = str(R.string.settings_charging_only),
                        subtitle = str(R.string.settings_charging_only_sub),
                        checked = prefs.scheduleChargingOnly,
                        onCheckedChange = viewModel::setScheduleChargingOnly,
                        testTag = "switch_charging_only"
                    )
                }
            }

            // 4. Storage
            if (showStorage) {
                SettingsBentoSection(
                    title = storageTitle,
                    subtitle = "Movies/Velo • Music/Velo",
                    icon = VeloIcons.Storage,
                    expanded = isSearching || (expandedMap[SettingsSection.STORAGE] == true),
                    onToggleExpand = {
                        expandedMap[SettingsSection.STORAGE] = !(expandedMap[SettingsSection.STORAGE] ?: false)
                    },
                    sectionTag = "section_storage"
                ) {
                    SettingsKeyValueRow(
                        label = str(R.string.settings_vault_video_path),
                        value = "Movies/Velo"
                    )
                    SettingsKeyValueRow(
                        label = str(R.string.settings_vault_audio_path),
                        value = "Music/Velo"
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    VeloButton(
                        text = str(R.string.settings_storage_stats),
                        leadingIcon = VeloIcons.BarChart,
                        variant = VeloButtonVariant.Primary,
                        fillWidth = true,
                        onClick = {
                            viewModel.refreshVaultHealth()
                            showVaultStatsSheet = true
                        },
                        modifier = Modifier.testTag("settings_storage_stats_button")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                    ) {
                        VeloButton(
                            text = str(R.string.settings_export_backup),
                            leadingIcon = VeloIcons.BackupExport,
                            variant = VeloButtonVariant.Secondary,
                            loading = uiState.isBackingUp,
                            onClick = { exportBackupLauncher.launch("velo-backup.json") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_export_backup_button")
                        )
                        VeloButton(
                            text = str(R.string.settings_import_backup),
                            leadingIcon = VeloIcons.BackupImport,
                            variant = VeloButtonVariant.Secondary,
                            loading = uiState.isBackingUp,
                            onClick = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_import_backup_button")
                        )
                    }
                    VeloButton(
                        text = str(R.string.settings_clear_cache),
                        leadingIcon = VeloIcons.Clean,
                        variant = VeloButtonVariant.Ghost,
                        fillWidth = true,
                        onClick = {
                            viewModel.clearTempCache { freed ->
                                localizedContext.getString(R.string.settings_cache_cleared, freed)
                            }
                        },
                        modifier = Modifier.testTag("clear_cache_button")
                    )
                }
            }

            // 5. Engine
            if (showEngine) {
                val verText = uiState.engineVersionText.ifBlank {
                    prefs.engineVersion.ifBlank { str(R.string.settings_engine_unknown) }
                }
                SettingsBentoSection(
                    title = engineTitle,
                    subtitle = verText,
                    icon = VeloIcons.Engine,
                    expanded = isSearching || (expandedMap[SettingsSection.ENGINE] == true),
                    onToggleExpand = {
                        expandedMap[SettingsSection.ENGINE] = !(expandedMap[SettingsSection.ENGINE] ?: false)
                    },
                    sectionTag = "section_engine"
                ) {
                    SettingsKeyValueRow(
                        label = str(R.string.settings_engine_version),
                        value = verText,
                        highlightValue = true
                    )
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

            // 6. Privacy & Platform Access
            if (showPrivacy) {
                val cookiesBadge = if (uiState.hasCookies) str(R.string.settings_cookies_loaded_short)
                else str(R.string.settings_cookies_none_short)
                SettingsBentoSection(
                    title = privacyTitle,
                    subtitle = "${str(R.string.settings_advanced_sub)} • $cookiesBadge",
                    icon = VeloIcons.Privacy,
                    expanded = isSearching || (expandedMap[SettingsSection.PRIVACY] == true),
                    onToggleExpand = {
                        expandedMap[SettingsSection.PRIVACY] = !(expandedMap[SettingsSection.PRIVACY] ?: false)
                    },
                    sectionTag = "section_privacy",
                    onReset = {
                        viewModel.resetSection(
                            SettingsSection.PRIVACY,
                            localizedContext.getString(R.string.settings_section_reset_done)
                        )
                    },
                    resetTag = "reset_privacy_button"
                ) {
                    VeloButton(
                        text = if (uiState.hasCookies) str(R.string.settings_replace_cookies)
                        else str(R.string.settings_import_cookies),
                        leadingIcon = VeloIcons.Cookie,
                        variant = VeloButtonVariant.Secondary,
                        fillWidth = true,
                        onClick = { cookiePicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.testTag("import_cookies_button")
                    )

                    if (uiState.hasCookies) {
                        VeloButton(
                            text = str(R.string.settings_delete_cookies),
                            leadingIcon = VeloIcons.Delete,
                            variant = VeloButtonVariant.Destructive,
                            fillWidth = true,
                            onClick = {
                                viewModel.deleteCookies(
                                    localizedContext.getString(R.string.settings_cookies_deleted)
                                )
                            },
                            modifier = Modifier.testTag("delete_cookies_button")
                        )
                    }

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

                    VeloTextField(
                        value = uiState.visitorData,
                        onValueChange = viewModel::onVisitorDataChange,
                        label = str(R.string.settings_visitor_data),
                        numeric = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("visitor_data_input")
                    )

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

                    Text(
                        text = str(R.string.settings_po_hint),
                        style = VeloDS.type.caption,
                        color = colors.textSecondary
                    )
                }
            }

            // 7. About & In-App Updates
            if (showAbout) {
                val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "arm64-v8a" }
                SettingsBentoSection(
                    title = aboutTitle,
                    subtitle = "v${BuildConfig.VERSION_NAME} • $primaryAbi",
                    icon = VeloIcons.Info,
                    expanded = isSearching || (expandedMap[SettingsSection.ABOUT] == true),
                    onToggleExpand = {
                        expandedMap[SettingsSection.ABOUT] = !(expandedMap[SettingsSection.ABOUT] ?: true)
                    },
                    sectionTag = "section_about"
                ) {
                    SettingsKeyValueRow(
                        label = str(R.string.settings_app_version),
                        value = "v${BuildConfig.VERSION_NAME}",
                        highlightValue = true
                    )
                    SettingsKeyValueRow(
                        label = str(R.string.settings_device_abi),
                        value = primaryAbi
                    )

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
                        }
                        is UpdateCheckResult.UpToDate -> {
                            Text(
                                text = str(R.string.settings_up_to_date, update.currentVersion),
                                style = VeloDS.type.caption,
                                color = colors.success
                            )
                        }
                        is UpdateCheckResult.Error -> {
                            Text(
                                text = str(R.string.settings_update_check_failed, update.message),
                                style = VeloDS.type.caption,
                                color = colors.danger
                            )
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

            Spacer(modifier = Modifier.height(VeloSpacing.lg))
        }

        VaultStorageStatsSheet(
            visible = showVaultStatsSheet,
            report = vaultHealth,
            isScanning = uiState.isScanningHealth,
            onRefresh = viewModel::refreshVaultHealth,
            onCleanMissing = {
                viewModel.cleanMissingFiles { count ->
                    localizedContext.getString(R.string.stats_cleaned_toast, count)
                }
            },
            onCleanDuplicates = {
                viewModel.cleanDuplicateRecords { count ->
                    localizedContext.getString(R.string.stats_cleaned_toast, count)
                }
            },
            onClearTempCache = {
                viewModel.clearTempCache { freed ->
                    localizedContext.getString(R.string.settings_cache_cleared, freed)
                }
            },
            onDismiss = { showVaultStatsSheet = false }
        )
    }
}
