package com.mediaarchiver.ui.screens

import android.app.Activity
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mediaarchiver.BuildConfig
import com.mediaarchiver.R
import com.mediaarchiver.data.db.MediaType
import com.mediaarchiver.data.prefs.AppLanguage
import com.mediaarchiver.data.prefs.ThemeMode
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloEmptyState
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloMotion
import com.mediaarchiver.ui.designsystem.VeloSearchField
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.theme.LocalLocalizedContext
import com.mediaarchiver.ui.theme.str
import com.mediaarchiver.ui.viewmodel.SettingsSection
import com.mediaarchiver.ui.viewmodel.SettingsViewModel

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onShowMessage: (String) -> Unit,
    onOpenBrowser: (initialUrl: String, targetDomain: String) -> Unit = { _, _ -> },
    accountsRefreshTick: Int = 0,
    modifier: Modifier = Modifier
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val vaultHealth by viewModel.vaultHealth.collectAsStateWithLifecycle()
    val entitlement by viewModel.entitlementState.collectAsStateWithLifecycle()
    val proProducts by viewModel.proProducts.collectAsStateWithLifecycle()
    val localizedContext = LocalLocalizedContext.current
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion

    val requestedSection by viewModel.requestedSection.collectAsStateWithLifecycle()
    val siteRules by viewModel.siteRules.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val activity = context.findActivityOrNull()

    var showVaultStatsSheet by remember { mutableStateOf(false) }
    var showDriveBackupSheet by remember { mutableStateOf(false) }
    var showDoctorSheet by remember { mutableStateOf(false) }
    var showProPaywallSheet by remember { mutableStateOf(false) }
    var showPowerToolsSheet by remember { mutableStateOf(false) }
    var showPrivacySheet by remember { mutableStateOf(false) }
    var showLicensesSheet by remember { mutableStateOf(false) }
    var activeSectionName by rememberSaveable { mutableStateOf<String?>(null) }
    var advancedSettingsMode by rememberSaveable { mutableStateOf(true) }

    val driveConsentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (activity != null) {
            viewModel.onDriveConsentResult(activity, result.resultCode == Activity.RESULT_OK, result.data)
        }
    }

    LaunchedEffect(uiState.pendingDriveConsent) {
        val pending = uiState.pendingDriveConsent
        if (pending != null) {
            viewModel.consumePendingConsentIntent()
            runCatching {
                driveConsentLauncher.launch(IntentSenderRequest.Builder(pending).build())
            }
        }
    }

    LaunchedEffect(uiState.diagnosticsReportText) {
        val reportText = uiState.diagnosticsReportText
        if (!reportText.isNullOrBlank()) {
            clipboard.setText(AnnotatedString(reportText))
            onShowMessage(localizedContext.getString(R.string.doctor_diag_copied))
            viewModel.consumeDiagnosticsReport()
        }
    }

    LaunchedEffect(requestedSection) {
        val req = requestedSection
        if (req != null) {
            activeSectionName = req.name
            viewModel.consumeRequestedSection()
        }
    }

    val activeSection = activeSectionName?.let { name ->
        SettingsSection.entries.firstOrNull { it.name == name }
    }

    BackHandler(enabled = activeSection != null) {
        activeSectionName = null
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
    val profilesTitle = str(R.string.settings_profiles_section)
    val accountsTitle = str(R.string.settings_accounts_section)
    val engineTitle = str(R.string.settings_engine_section)
    val storageTitle = str(R.string.settings_storage_section)
    val networkTitle = str(R.string.settings_network_section)
    val privacyTitle = str(R.string.settings_privacy_section)
    val aboutTitle = str(R.string.settings_about_section)

    val showAppearance = matches(
        appearanceTitle, str(R.string.settings_language), str(R.string.settings_theme),
        str(R.string.settings_reduce_motion), "dark", "amoled", "light", "theme", "arabic", "english",
        "داكن", "فاتح", "مظهر", "لغة", "حركة"
    )
    val showDownloads = matches(
        downloadsTitle, str(R.string.settings_default_mode), str(R.string.settings_default_quality),
        str(R.string.settings_default_audio), str(R.string.settings_remember_choices),
        str(R.string.settings_video_container), str(R.string.settings_audio_bitrate),
        str(R.string.settings_embed_artwork), str(R.string.settings_smart_quality),
        "quality", "audio", "video", "mkv", "webm", "flac", "bitrate", "artwork", "smart",
        "جودة", "تحميل", "غلاف", "ذكية"
    )
    val showProfiles = matches(
        profilesTitle, str(R.string.profiles_category_title), str(R.string.profiles_network_tuning_title),
        str(R.string.profiles_ua_title), str(R.string.profiles_torrent_title),
        "profiles", "torrent", "user-agent", "timeout", "retries", "redirects", "subfolder",
        "بروفايلات", "أنواع", "تورنت", "شبكة", "مهلة"
    )
    val showAccounts = matches(
        accountsTitle, str(R.string.accounts_advisory_title), str(R.string.accounts_biometric_title),
        "accounts", "login", "sign in",
        *(if (com.mediaarchiver.BuildConfig.ENABLE_SOCIAL_RESOLVERS)
            arrayOf("instagram", "facebook", "reddit", "x", "twitter", "tiktok")
        else arrayOf("archive", "dropbox", "drive", "soundcloud")),
        "حسابات", "تسجيل", "دخول", "بصمة"
    )
    val showEngine = matches(
        engineTitle, str(R.string.settings_concurrent), str(R.string.settings_concurrent_fragments),
        str(R.string.settings_direct_segments), str(R.string.settings_chunk_size_label),
        *(if (com.mediaarchiver.BuildConfig.ENABLE_YTDLP)
            arrayOf(str(R.string.settings_engine_version), str(R.string.settings_update_engine), "yt-dlp", "ffmpeg")
        else arrayOf("hls", "dash", "stream")),
        "engine", "fragments", "segments", "direct", "concurrent", "chunk",
        "محرك", "أجزاء", "تزامن", "مباشر"
    )
    val showStorage = matches(
        storageTitle, str(R.string.settings_filename_template), str(R.string.settings_auto_subfolder),
        str(R.string.settings_vault_video_path), str(R.string.settings_vault_audio_path),
        str(R.string.settings_clear_cache), str(R.string.settings_storage_stats),
        str(R.string.settings_export_backup), str(R.string.settings_import_backup),
        "cache", "storage", "movies", "music", "stats", "analytics", "backup", "json", "restore",
        "template", "subfolder", "تخزين", "مؤقتة", "مسار", "إحصائيات", "نسخة", "احتياطية", "استعادة", "قالب", "مجلد"
    )
    val showNetwork = matches(
        networkTitle, str(R.string.settings_wifi_only), str(R.string.settings_confirm_size),
        str(R.string.settings_speed_limit), str(R.string.settings_charging_only),
        "wifi", "network", "data", "speed", "limit", "charging",
        "واي فاي", "شبكة", "حجم", "سرعة", "حد", "شحن"
    )
    val showPrivacy = matches(
        privacyTitle, str(R.string.settings_import_cookies),
        *(if (com.mediaarchiver.BuildConfig.ENABLE_YTDLP)
            arrayOf(str(R.string.settings_po_token), str(R.string.settings_visitor_data), "youtube", "token")
        else emptyArray()),
        "cookies", "privacy", "كوكيز", "خصوصية"
    )
    val showAbout = matches(
        aboutTitle, str(R.string.settings_app_version),
        *(if (com.mediaarchiver.BuildConfig.ENABLE_SELF_UPDATER)
            arrayOf(str(R.string.settings_check_app_update), "update", "github")
        else emptyArray()),
        "version", "abi", "تحديث", "إصدار", "حول"
    )

    val hasAnyMatch = showAppearance || showDownloads || showProfiles || showAccounts ||
        showEngine || showStorage || showNetwork || showPrivacy || showAbout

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
        AnimatedContent(
            targetState = activeSection,
            transitionSpec = {
                if (targetState != null) {
                    (fadeIn(VeloMotion.shortTween(reduceMotion)) +
                        slideInHorizontally(VeloMotion.shortTween(reduceMotion)) { it / 8 }) togetherWith
                        (fadeOut(VeloMotion.shortTween(reduceMotion)) +
                            slideOutHorizontally(VeloMotion.shortTween(reduceMotion)) { -it / 10 })
                } else {
                    (fadeIn(VeloMotion.shortTween(reduceMotion)) +
                        slideInHorizontally(VeloMotion.shortTween(reduceMotion)) { -it / 10 }) togetherWith
                        (fadeOut(VeloMotion.shortTween(reduceMotion)) +
                            slideOutHorizontally(VeloMotion.shortTween(reduceMotion)) { it / 8 })
                }
            },
            label = "settings_subpage_nav"
        ) { currentSection ->
            if (currentSection == null) {
                // Root Settings Index: All categories neatly organized as compact cards (closed by default)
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

                    GoogleAccountCompactChip(
                        prefs = prefs,
                        uiState = uiState,
                        onClick = { showDriveBackupSheet = true }
                    )

                    val isArabicLocale = localizedContext.resources.configuration.locales[0]?.language == "ar"
                    SettingsCategoryCard(
                        title = if (entitlement.isProActive) {
                            if (isArabicLocale) "Velo Pro مفعّل" else "Velo Pro Active"
                        } else {
                            if (isArabicLocale) "الترقية إلى Velo Pro" else "Upgrade to Velo Pro"
                        },
                        subtitle = if (entitlement.isProActive) {
                            if (entitlement.isLifetime) {
                                if (isArabicLocale) "عضوية مدى الحياة • جميع المزايا مفتوحة" else "Lifetime membership • All power tools unlocked"
                            } else {
                                if (isArabicLocale) "الاشتراك نشط • جميع المزايا مفتوحة" else "Subscription active • All power tools unlocked"
                            }
                        } else {
                            if (isArabicLocale) {
                                "من 19 جنيه/أسبوع • 49 جنيه/شهر (تجربة 3 أيام) • 599 جنيه مدى الحياة"
                            } else {
                                "From 19 EGP/wk • 49 EGP/mo (3-day trial) • 599 EGP Lifetime"
                            }
                        },
                        icon = VeloIcons.Bolt,
                        sectionTag = "section_velo_pro",
                        onClick = { showProPaywallSheet = true }
                    )

                    SettingsCategoryCard(
                        title = if (isArabicLocale) "أدوات الاستوديو و LAN والربط" else "Power Studio, LAN & Rules",
                        subtitle = if (isArabicLocale) {
                            "محول Media3 • إرسال من الكمبيوتر بـ QR • WebDAV • رمز مموه"
                        } else {
                            "Media3 Studio • PC LAN Upload & QR • Rules & WebDAV • Decoy PIN"
                        },
                        icon = VeloIcons.Smart,
                        sectionTag = "section_power_tools",
                        onClick = { showPowerToolsSheet = true }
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

                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                    ) {
                        com.mediaarchiver.ui.designsystem.VeloChip(
                            label = if (isArabicLocale) "بسيط (الأساسيات)" else "Simple (Essentials)",
                            selected = !advancedSettingsMode,
                            onClick = { advancedSettingsMode = false },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_mode_simple")
                        )
                        com.mediaarchiver.ui.designsystem.VeloChip(
                            label = if (isArabicLocale) "متقدم (كل الأدوات)" else "Advanced (All Tools)",
                            selected = advancedSettingsMode,
                            onClick = { advancedSettingsMode = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_mode_advanced")
                        )
                    }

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

                    if (showAppearance) {
                        SettingsCategoryCard(
                            title = appearanceTitle,
                            subtitle = "$currentThemeLabel • $currentLanguageLabel",
                            icon = VeloIcons.Palette,
                            sectionTag = "section_appearance",
                            onClick = { activeSectionName = SettingsSection.APPEARANCE.name }
                        )
                    }

                    if (showDownloads) {
                        val modeSummary = if (prefs.defaultMediaType == MediaType.VIDEO) {
                            "${str(R.string.mode_video)} • ${prefs.defaultMaxHeight}p • ${prefs.defaultVideoContainer.label}"
                        } else {
                            "${str(R.string.mode_audio)} • ${prefs.defaultAudioFormat.label}"
                        }
                        SettingsCategoryCard(
                            title = downloadsTitle,
                            subtitle = modeSummary,
                            icon = VeloIcons.Tune,
                            sectionTag = "section_downloads",
                            onClick = { activeSectionName = SettingsSection.DOWNLOADS.name }
                        )
                    }

                    if (showProfiles && (advancedSettingsMode || isSearching)) {
                        SettingsCategoryCard(
                            title = profilesTitle,
                            subtitle = "Video • Audio • Docs • APK • Torrent • HTTP",
                            icon = VeloIcons.Folder,
                            sectionTag = "section_profiles",
                            onClick = { activeSectionName = SettingsSection.PROFILES.name }
                        )
                    }

                    if (showEngine && (advancedSettingsMode || isSearching)) {
                        val verText = uiState.engineVersionText.ifBlank {
                            prefs.engineVersion.ifBlank { str(R.string.settings_engine_unknown) }
                        }
                        SettingsCategoryCard(
                            title = engineTitle,
                            subtitle = "×${prefs.maxConcurrentDownloads} • yt ${prefs.concurrentFragments} / dir ${prefs.directSegments} • $verText",
                            icon = VeloIcons.Engine,
                            sectionTag = "section_engine",
                            onClick = { activeSectionName = SettingsSection.ENGINE.name }
                        )
                    }

                    if (showStorage) {
                        SettingsCategoryCard(
                            title = storageTitle,
                            subtitle = "Movies/Velo • Music/Velo • Downloads/Velo",
                            icon = VeloIcons.Storage,
                            sectionTag = "section_storage",
                            onClick = { activeSectionName = SettingsSection.STORAGE.name }
                        )
                    }

                    if (showNetwork) {
                        val baseNet = if (prefs.wifiOnly) str(R.string.settings_wifi_only)
                        else str(R.string.settings_network_any)
                        val netSummary = if (prefs.globalSpeedLimitKbps > 0) {
                            "$baseNet • ${str(R.string.speed_limit_kbps_fmt, prefs.globalSpeedLimitKbps)}"
                        } else {
                            baseNet
                        }
                        SettingsCategoryCard(
                            title = networkTitle,
                            subtitle = netSummary,
                            icon = VeloIcons.Wifi,
                            sectionTag = "section_network",
                            onClick = { activeSectionName = SettingsSection.NETWORK.name }
                        )
                    }

                    if (showAccounts && (advancedSettingsMode || isSearching)) {
                        SettingsCategoryCard(
                            title = accountsTitle,
                            subtitle = str(R.string.settings_accounts_sub),
                            icon = VeloIcons.Public,
                            sectionTag = "section_accounts",
                            onClick = { activeSectionName = SettingsSection.ACCOUNTS.name }
                        )
                    }

                    if (showPrivacy && (advancedSettingsMode || isSearching)) {
                        val cookiesBadge = if (uiState.hasCookies) str(R.string.settings_cookies_loaded_short)
                        else str(R.string.settings_cookies_none_short)
                        SettingsCategoryCard(
                            title = privacyTitle,
                            subtitle = "${str(R.string.settings_advanced_sub)} • $cookiesBadge",
                            icon = VeloIcons.Privacy,
                            sectionTag = "section_privacy",
                            onClick = { activeSectionName = SettingsSection.PRIVACY.name }
                        )
                    }

                    if (showAbout) {
                        val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "arm64-v8a" }
                        SettingsCategoryCard(
                            title = aboutTitle,
                            subtitle = "v${BuildConfig.VERSION_NAME} • $primaryAbi",
                            icon = VeloIcons.Info,
                            sectionTag = "section_about",
                            onClick = { activeSectionName = SettingsSection.ABOUT.name }
                        )
                    }

                    Spacer(modifier = Modifier.height(VeloSpacing.lg))
                }
            } else {
                // Dedicated Standalone Sub-Page with ordered, one-after-another settings cards
                val sectionTitle = when (currentSection) {
                    SettingsSection.APPEARANCE -> appearanceTitle
                    SettingsSection.DOWNLOADS -> downloadsTitle
                    SettingsSection.PROFILES -> profilesTitle
                    SettingsSection.ACCOUNTS -> accountsTitle
                    SettingsSection.ENGINE -> engineTitle
                    SettingsSection.STORAGE -> storageTitle
                    SettingsSection.NETWORK -> networkTitle
                    SettingsSection.PRIVACY -> privacyTitle
                    SettingsSection.ABOUT -> aboutTitle
                }
                val canReset = currentSection != SettingsSection.STORAGE &&
                    currentSection != SettingsSection.ABOUT &&
                    currentSection != SettingsSection.ACCOUNTS

                Column(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
                ) {
                    SettingsSubPageHeader(
                        title = sectionTitle,
                        onBack = { activeSectionName = null },
                        onReset = if (canReset) {
                            {
                                viewModel.resetSection(
                                    currentSection,
                                    localizedContext.getString(R.string.settings_section_reset_done)
                                )
                            }
                        } else null,
                        resetTag = "reset_${currentSection.name.lowercase()}_button"
                    )

                    when (currentSection) {
                        SettingsSection.APPEARANCE -> AppearanceSettingsSubPage(
                            prefs = prefs,
                            themeLabel = currentThemeLabel,
                            languageLabel = currentLanguageLabel,
                            viewModel = viewModel
                        )
                        SettingsSection.DOWNLOADS -> DownloadsSettingsSubPage(
                            prefs = prefs,
                            viewModel = viewModel
                        )
                        SettingsSection.PROFILES -> FileProfilesSubPage(
                            prefs = prefs,
                            siteRules = siteRules,
                            viewModel = viewModel,
                            onShowMessage = onShowMessage
                        )
                        SettingsSection.ACCOUNTS -> AccountsSettingsSubPage(
                            onShowMessage = onShowMessage,
                            onOpenBrowser = onOpenBrowser,
                            accountsRefreshTick = accountsRefreshTick
                        )
                        SettingsSection.ENGINE -> EngineSettingsSubPage(
                            prefs = prefs,
                            uiState = uiState,
                            viewModel = viewModel
                        )
                        SettingsSection.STORAGE -> StorageSettingsSubPage(
                            prefs = prefs,
                            uiState = uiState,
                            viewModel = viewModel,
                            onOpenVaultStats = {
                                viewModel.refreshVaultHealth()
                                showVaultStatsSheet = true
                            },
                            onOpenDriveBackup = { showDriveBackupSheet = true },
                            onExportBackup = { exportBackupLauncher.launch("velo-backup.json") },
                            onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                            onShowMessage = onShowMessage
                        )
                        SettingsSection.NETWORK -> NetworkSettingsSubPage(
                            prefs = prefs,
                            viewModel = viewModel
                        )
                        SettingsSection.PRIVACY -> PrivacySettingsSubPage(
                            prefs = prefs,
                            uiState = uiState,
                            viewModel = viewModel,
                            onImportCookies = { cookiePicker.launch(arrayOf("*/*")) }
                        )
                        SettingsSection.ABOUT -> AboutSettingsSubPage(
                            uiState = uiState,
                            viewModel = viewModel,
                            onOpenDoctor = { showDoctorSheet = true },
                            onOpenPrivacyPolicy = { showPrivacySheet = true },
                            onOpenLicenses = { showLicensesSheet = true }
                        )
                    }

                    Spacer(modifier = Modifier.height(VeloSpacing.lg))
                }
            }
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

        GoogleDriveBackupSheet(
            visible = showDriveBackupSheet,
            prefs = prefs,
            uiState = uiState,
            viewModel = viewModel,
            onDismiss = { showDriveBackupSheet = false }
        )

        ProPaywallSheet(
            visible = showProPaywallSheet,
            entitlement = entitlement,
            products = proProducts,
            supportsPlayBilling = viewModel.supportsPlayBilling,
            onPurchasePlan = { plan -> activity?.let { viewModel.purchaseProPlan(it, plan) } },
            onRestorePurchases = viewModel::restoreProPurchases,
            onOpenPlayPromo = { activity?.let { viewModel.openPlayPromoRedemption(it) } },
            onRedeemSignedCode = viewModel::redeemEntitlementCode,
            onShowMessage = onShowMessage,
            onDismiss = { showProPaywallSheet = false }
        )

        VeloPowerToolsSheet(
            visible = showPowerToolsSheet,
            isProActive = entitlement.isProActive,
            onOpenPaywall = {
                showPowerToolsSheet = false
                showProPaywallSheet = true
            },
            onShowMessage = onShowMessage,
            onDismiss = { showPowerToolsSheet = false }
        )

        PrivacyPolicySheet(
            visible = showPrivacySheet,
            onDismiss = { showPrivacySheet = false }
        )

        OpenSourceLicensesSheet(
            visible = showLicensesSheet,
            onDismiss = { showLicensesSheet = false }
        )

        DownloadDoctorSheet(
            visible = showDoctorSheet,
            uiState = uiState,
            viewModel = viewModel,
            onNavigateToAccounts = { activeSectionName = SettingsSection.ACCOUNTS.name },
            onDismiss = { showDoctorSheet = false }
        )
    }
}
