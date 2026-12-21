package com.mediaarchiver.ui.screens

import android.app.Activity
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mediaarchiver.BuildConfig
import com.mediaarchiver.R
import com.mediaarchiver.data.db.MediaType
import com.mediaarchiver.data.prefs.AppLanguage
import com.mediaarchiver.data.prefs.ThemeMode
import com.mediaarchiver.ui.designsystem.VeloConfirmSheet
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloEmptyState
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloMotion
import com.mediaarchiver.ui.designsystem.VeloSearchField
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloThemeToggleButton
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
    val isArabic = localizedContext.resources.configuration.locales[0]?.language == "ar"

    val requestedSection by viewModel.requestedSection.collectAsStateWithLifecycle()
    val siteRules by viewModel.siteRules.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val activity = context.findActivityOrNull()

    var showVaultStatsSheet by remember { mutableStateOf(false) }
    var showDriveBackupSheet by remember { mutableStateOf(false) }
    var showDoctorSheet by remember { mutableStateOf(false) }
    var showProPaywallSheet by remember { mutableStateOf(false) }
    var paywallFocusRedeem by remember { mutableStateOf(false) }
    var confirmClearCache by remember { mutableStateOf(false) }
    var confirmResetSection by remember { mutableStateOf<SettingsSection?>(null) }
    var powerToolsTab by remember { mutableStateOf<PowerToolsTab?>(null) }
    var showPrivacySheet by remember { mutableStateOf(false) }
    var showLicensesSheet by remember { mutableStateOf(false) }
    var activeSectionName by remember { mutableStateOf<String?>(null) } // closed per entry, identity rule

    // ALL Settings groups & Premium card start CLOSED/COLLAPSED by default
    var premiumExpanded by remember { mutableStateOf(false) }
    var accountsExpanded by remember { mutableStateOf(false) }
    var appearanceExpanded by remember { mutableStateOf(false) }
    var downloadsExpanded by remember { mutableStateOf(false) }
    var downloadsAdvExpanded by remember { mutableStateOf(false) }
    var appearanceAdvExpanded by remember { mutableStateOf(false) }
    var notificationsExpanded by remember { mutableStateOf(false) }
    var storageExpanded by remember { mutableStateOf(false) }
    var privacyExpanded by remember { mutableStateOf(false) }
    var privacyAdvExpanded by remember { mutableStateOf(false) }
    var aboutExpanded by remember { mutableStateOf(false) }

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

    val matchAccounts = matches(
        accountsTitle, str(R.string.accounts_advisory_title), str(R.string.accounts_biometric_title),
        "google", "drive", "account", "login", "sign in", "حساب", "جوجل", "دخول", "تسجيل"
    )
    val matchAppearance = matches(
        appearanceTitle, str(R.string.settings_language), str(R.string.settings_theme),
        str(R.string.settings_reduce_motion), "dark", "amoled", "light", "theme", "logo", "icon", "gold",
        "turquoise", "motion", "haptic", "arabic", "english",
        "داكن", "فاتح", "مظهر", "لغة", "حركة", "لوجو", "شعار", "أيقونة", "ذهبي", "تركواز", "اهتزاز"
    )
    val matchDownloads = matches(
        downloadsTitle, profilesTitle, engineTitle, networkTitle,
        str(R.string.settings_wifi_only), str(R.string.settings_speed_limit), str(R.string.settings_default_quality),
        str(R.string.settings_concurrent), str(R.string.settings_direct_segments),
        "download", "quality", "wifi", "speed", "engine", "parts", "segments", "torrent", "profiles",
        "sftp", "smb", "webdav", "user-agent", "timeout", "retries", "charging",
        "تحميل", "جودة", "واي فاي", "سرعة", "محرك", "أجزاء", "تورنت", "متقدم", "بروفايلات"
    )
    val matchNotifications = matches(
        "notifications", "finished", "failed", "vibration", "haptics", "alerts",
        "إشعارات", "اشعارات", "اكتمال", "فشل", "اهتزاز", "تنبيه"
    )
    val matchStorage = matches(
        storageTitle, str(R.string.settings_clear_cache), str(R.string.settings_storage_stats),
        str(R.string.settings_export_backup), str(R.string.settings_import_backup),
        "storage", "cache", "backup", "restore", "drive", "folder", "clean", "space",
        "تخزين", "مساحة", "مؤقتة", "نسخة", "احتياطية", "استعادة", "تنظيف", "مجلد"
    )
    val matchPrivacy = matches(
        privacyTitle, str(R.string.settings_import_cookies),
        "privacy", "cookies", "biometric", "incognito", "browser", "pin", "decoy", "recents", "vault", "token",
        "خصوصية", "كوكيز", "بصمة", "متصفح", "خزنة", "رمز", "تمويه", "مخفي"
    )
    val matchAbout = matches(
        aboutTitle, str(R.string.settings_app_version),
        "about", "version", "update", "license", "policy", "doctor", "bug", "support", "rate",
        "حول", "إصدار", "تحديث", "تراخيص", "خصوصية", "دعم", "تقييم"
    )

    val matchPremium = matches("premium", "pro", "code", "discount", "redeem", "اشتراك", "كود", "خصم", "بريميوم")
    val hasAnyMatch = matchPremium || matchAccounts || matchAppearance || matchDownloads || matchNotifications ||
        matchStorage || matchPrivacy || matchAbout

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
    val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "arm64-v8a" }

    val slideSign = if (isArabic) -1 else 1
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        AnimatedContent(
            targetState = activeSection,
            transitionSpec = {
                if (targetState != null) {
                    (fadeIn(VeloMotion.shortTween(reduceMotion)) +
                        slideInHorizontally(VeloMotion.screenTween(reduceMotion)) { slideSign * it / 24 }) togetherWith
                        (fadeOut(VeloMotion.shortTween(reduceMotion)) +
                            slideOutHorizontally(VeloMotion.screenTween(reduceMotion)) { -slideSign * it / 32 })
                } else {
                    (fadeIn(VeloMotion.shortTween(reduceMotion)) +
                        slideInHorizontally(VeloMotion.screenTween(reduceMotion)) { -slideSign * it / 24 }) togetherWith
                        (fadeOut(VeloMotion.shortTween(reduceMotion)) +
                            slideOutHorizontally(VeloMotion.screenTween(reduceMotion)) { slideSign * it / 32 })
                }
            },
            label = "settings_subpage_nav"
        ) { currentSection ->
            if (currentSection == null) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Header row: Settings title + instant Sun/Moon toggle button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = str(R.string.nav_settings),
                            style = VeloDS.type.display,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        VeloThemeToggleButton(
                            isDark = colors.isDark,
                            isArabic = isArabic,
                            onToggle = { viewModel.toggleLightDarkInstant(colors.isDark) }
                        )
                    }

                    // FIRST Card (scrolls normally — NOT sticky): Solid pure-gold Premium tab, closed by default + peek strip
                    if (matchPremium) SettingsPremiumFoldableCard(
                        entitlement = entitlement,
                        expanded = premiumExpanded || isSearching,
                        isArabic = isArabic,
                        onToggleExpand = { premiumExpanded = !premiumExpanded },
                        onOpenPaywall = { paywallFocusRedeem = false; showProPaywallSheet = true },
                        onOpenRedeem = { paywallFocusRedeem = true; showProPaywallSheet = true }
                    )

                    // Search (matches Arabic & English; auto-expands matching groups)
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

                    // 1. Accounts (Green)
                    if (matchAccounts) {
                        SettingsFoldableGroupCard(
                            title = if (isArabic) "حسابي والحسابات" else "Accounts",
                            icon = VeloIcons.Public,
                            palette = VeloDS.sections.accounts,
                            expanded = accountsExpanded || isSearching,
                            onToggle = { accountsExpanded = !accountsExpanded },
                            liveValue = prefs.driveAccountEmail.takeIf { it.isNotBlank() },
                            headerTag = "section_accounts"
                        ) {
                            GoogleAccountCompactChip(
                                prefs = prefs,
                                uiState = uiState,
                                onClick = { showDriveBackupSheet = true }
                            )
                            SettingsDrillInRow(
                                title = accountsTitle,
                                icon = VeloIcons.Public,
                                tint = VeloDS.sections.accounts.primary,
                                isArabic = isArabic,
                                onClick = { activeSectionName = SettingsSection.ACCOUNTS.name }
                            )
                        }
                    }

                    // 2. Appearance & Language (Slate) — includes Logo Color (Turquoise/Gold), Motion, Haptics
                    if (matchAppearance) {
                        SettingsFoldableGroupCard(
                            title = appearanceTitle,
                            icon = VeloIcons.Palette,
                            palette = VeloDS.sections.settings,
                            expanded = appearanceExpanded || isSearching,
                            onToggle = { appearanceExpanded = !appearanceExpanded },
                            liveValue = "$currentThemeLabel • $currentLanguageLabel",
                            headerTag = "section_appearance"
                        ) {
                            SettingsDrillInRow(
                                title = if (isArabic) "اللغة والمظهر التفصيلي" else "Language & Theme Modes",
                                icon = VeloIcons.Language,
                                tint = VeloDS.sections.settings.primary,
                                liveValue = "$currentThemeLabel • $currentLanguageLabel",
                                isArabic = isArabic,
                                onClick = { activeSectionName = SettingsSection.APPEARANCE.name }
                            )
                            SettingsLogoColorPickerRow(
                                isGoldSelected = prefs.logoColorGold && entitlement.isProActive,
                                isProActive = entitlement.isProActive,
                                isArabic = isArabic,
                                onSelectColor = { useGold ->
                                    viewModel.setLogoColorGold(useGold)
                                    onShowMessage(
                                        if (useGold) {
                                            if (isArabic) "تم تفعيل الشعار الذهبي" else "Gold logo & icon enabled"
                                        } else {
                                            if (isArabic) "تم تفعيل الشعار التركواز" else "Turquoise logo & icon enabled"
                                        }
                                    )
                                },
                                onLockedGoldClick = { showProPaywallSheet = true }
                            )
                            // Advanced nested inside Appearance (closed by default)
                            SettingsNestedAdvancedAccordion(
                                expanded = appearanceAdvExpanded,
                                isArabic = isArabic,
                                onToggle = { appearanceAdvExpanded = !appearanceAdvExpanded },
                                accentColor = VeloDS.sections.settings.labelColor(colors.isDark)
                            ) {
                            SettingsMotionLevelRow(
                                motionLevel = prefs.motionLevel,
                                isArabic = isArabic,
                                onSelect = viewModel::setMotionLevel
                            )
                            SettingsSimpleToggleRow(
                                title = if (isArabic) "اهتزاز اللمس (Haptics)" else "Touch Haptics",
                                checked = prefs.hapticsEnabled,
                                isArabic = isArabic,
                                onCheckedChange = viewModel::setHapticsEnabled,
                                infoBenefit = if (isArabic) "اهتزاز خفيف يؤكد كل لمسة." else "A light vibration confirms each tap.",
                                infoUseCase = if (isArabic) "أوقفه إذا كان الاهتزاز يزعجك أو لتوفير طاقة البطارية." else "Turn it off if vibration bothers you or to save battery."
                            )
                            }
                        }
                    }

                    // 3. Downloads (Blue) — with nested collapsed Advanced inside
                    if (matchDownloads) {
                        val modeSummary = if (prefs.defaultMediaType == MediaType.VIDEO) {
                            "${prefs.defaultMaxHeight}p • ${prefs.defaultVideoContainer.label}"
                        } else {
                            prefs.defaultAudioFormat.label
                        }
                        SettingsFoldableGroupCard(
                            title = downloadsTitle,
                            icon = VeloIcons.Capture,
                            palette = VeloDS.sections.downloads,
                            expanded = downloadsExpanded || isSearching,
                            onToggle = { downloadsExpanded = !downloadsExpanded },
                            liveValue = modeSummary,
                            headerTag = "section_downloads"
                        ) {
                            SettingsDrillInRow(
                                title = if (isArabic) "الجودة والملفات الافتراضية" else "Default Quality & Formats",
                                icon = VeloIcons.Tune,
                                tint = VeloDS.sections.downloads.primary,
                                liveValue = modeSummary,
                                isArabic = isArabic,
                                onClick = { activeSectionName = SettingsSection.DOWNLOADS.name }
                            )
                            SettingsSimpleToggleRow(
                                title = str(R.string.settings_wifi_only),
                                checked = prefs.wifiOnly,
                                isArabic = isArabic,
                                onCheckedChange = viewModel::setWifiOnly,
                                infoBenefit = if (isArabic) "يحمي باقة الهاتف ويحمّل عبر الواي فاي فقط."
                                else "Protects your mobile data by downloading on Wi-Fi only.",
                                infoUseCase = if (isArabic) "مفيد للملفات الكبيرة والفيديوهات عالية الجودة."
                                else "Helpful for large files and high-resolution videos."
                            )
                            SettingsSimpleToggleRow(
                                title = str(R.string.settings_confirm_size),
                                checked = prefs.confirmBeforeDownload,
                                isArabic = isArabic,
                                onCheckedChange = viewModel::setConfirmBeforeDownload,
                                infoBenefit = if (isArabic) "يعرض حجم الملف قبل بدء التحميل."
                                else "Shows estimated file size before starting a download."
                            )
                            SettingsSimpleToggleRow(
                                title = str(R.string.settings_smart_quality),
                                checked = prefs.smartQualityEnabled,
                                isArabic = isArabic,
                                onCheckedChange = viewModel::setSmartQualityEnabled,
                                infoBenefit = if (isArabic) "يقترح أنسب جودة حسب سرعة الإنترنت الحالية."
                                else "Recommends the best quality for your current connection."
                            )
                            SettingsDrillInRow(
                                title = networkTitle,
                                icon = VeloIcons.Wifi,
                                tint = VeloDS.sections.downloads.primary,
                                liveValue = if (prefs.globalSpeedLimitKbps > 0) "${prefs.globalSpeedLimitKbps} KB/s" else null,
                                isArabic = isArabic,
                                onClick = { activeSectionName = SettingsSection.NETWORK.name }
                            )

                            // Nested Advanced settings inside Downloads (closed by default)
                            SettingsNestedAdvancedAccordion(
                                expanded = downloadsAdvExpanded,
                                isArabic = isArabic,
                                onToggle = { downloadsAdvExpanded = !downloadsAdvExpanded },
                                accentColor = VeloDS.sections.downloads.labelColor(colors.isDark)
                            ) {
                                SettingsDrillInRow(
                                    title = engineTitle,
                                    icon = VeloIcons.Engine,
                                    tint = VeloDS.sections.downloads.primary,
                                    liveValue = "×${prefs.maxConcurrentDownloads} • ${prefs.directSegments} seg",
                                    isArabic = isArabic,
                                    infoBenefit = if (isArabic) "يزيد سرعة التحميل بتقسيم الملف إلى عدة أجزاء متوازية."
                                    else "Accelerates downloads by splitting files into parallel parts.",
                                    infoRisk = if (isArabic) "رفع عدد الأجزاء كثيراً قد يسبب بطئاً أو حظراً مؤقتاً من بعض السيرفرات."
                                    else "Too many parallel parts can overload some servers or trigger rate limits.",
                                    onClick = { activeSectionName = SettingsSection.ENGINE.name },
                                    testTag = "section_engine"
                                )
                                SettingsDrillInRow(
                                    title = profilesTitle,
                                    icon = VeloIcons.Folder,
                                    tint = VeloDS.sections.downloads.primary,
                                    isArabic = isArabic,
                                    infoBenefit = if (isArabic) "يحدد قواعد حفظ وتقسيم مخصصة لكل نوع ملف (فيديو، صوت، مستندات، تورنت)."
                                    else "Custom routing, subfolder, and speed rules per file type.",
                                    onClick = { activeSectionName = SettingsSection.PROFILES.name },
                                    testTag = "section_profiles"
                                )
                            }
                        }
                    }

                    // 4. Notifications (Orange)
                    if (matchNotifications) {
                        SettingsFoldableGroupCard(
                            title = if (isArabic) "الإشعارات" else "Notifications",
                            icon = VeloIcons.Notifications,
                            palette = VeloDS.sections.tools,
                            expanded = notificationsExpanded || isSearching,
                            onToggle = { notificationsExpanded = !notificationsExpanded },
                            headerTag = "section_notifications"
                        ) {
                            SettingsSimpleToggleRow(
                                title = if (isArabic) "إشعار اكتمال التحميل" else "Download finished alert",
                                checked = prefs.notifyFinished,
                                isArabic = isArabic,
                                onCheckedChange = viewModel::setNotifyFinished,
                                infoBenefit = if (isArabic) "ينبهك أول ما التحميل يخلص." else "Alerts you as soon as a download finishes."
                            )
                            SettingsSimpleToggleRow(
                                title = if (isArabic) "إشعار فشل أو تعثر التحميل" else "Download failed alert",
                                checked = prefs.notifyFailed,
                                isArabic = isArabic,
                                onCheckedChange = viewModel::setNotifyFailed,
                                infoBenefit = if (isArabic) "ينبّهك عند فشل أي تحميل لإعادة المحاولة بسرعة." else "Alerts you if a download fails so you can retry quickly."
                            )
                        }
                    }

                    // 5. Storage (Purple)
                    if (matchStorage) {
                        SettingsFoldableGroupCard(
                            title = storageTitle,
                            icon = VeloIcons.Storage,
                            palette = VeloDS.sections.library,
                            expanded = storageExpanded || isSearching,
                            onToggle = { storageExpanded = !storageExpanded },
                            liveValue = if (prefs.driveLastBackupMs > 0L) "Drive OK" else "Local",
                            headerTag = "section_storage"
                        ) {
                            SettingsDrillInRow(
                                title = str(R.string.settings_storage_stats),
                                icon = VeloIcons.BarChart,
                                tint = VeloDS.sections.library.primary,
                                isArabic = isArabic,
                                onClick = {
                                    viewModel.refreshVaultHealth()
                                    showVaultStatsSheet = true
                                }
                            )
                            SettingsDrillInRow(
                                title = if (isArabic) "النسخ الاحتياطي والمجلدات" else "Paths & Backup / Restore",
                                icon = VeloIcons.Folder,
                                tint = VeloDS.sections.library.primary,
                                isArabic = isArabic,
                                onClick = { activeSectionName = SettingsSection.STORAGE.name }
                            )
                            SettingsDrillInRow(
                                title = str(R.string.settings_clear_cache),
                                icon = VeloIcons.Clean,
                                tint = VeloDS.sections.library.primary,
                                isArabic = isArabic,
                                infoBenefit = if (isArabic) "يحذف الملفات المؤقتة التالفة فقط لتوفير مساحة على الهاتف."
                                else "Removes unused temp files to free device storage safely.",
                                infoRisk = if (isArabic) "الملفات المكتملة والتحميلات المتوقفة القابلة للاستئناف لا تُمس."
                                else "Completed files and resumable downloads are kept safe.",
                                onClick = { confirmClearCache = true }
                            )
                        }
                    }

                    // 6. Browser & Privacy (Cyan) — with nested collapsed Advanced inside
                    if (matchPrivacy) {
                        SettingsFoldableGroupCard(
                            title = if (isArabic) "المتصفح والخصوصية" else "Browser & Privacy",
                            icon = VeloIcons.Privacy,
                            palette = VeloDS.sections.browser,
                            expanded = privacyExpanded || isSearching,
                            onToggle = { privacyExpanded = !privacyExpanded },
                            liveValue = if (uiState.hasCookies) str(R.string.settings_cookies_loaded_short) else null,
                            headerTag = "section_privacy"
                        ) {
                            SettingsSimpleToggleRow(
                                title = if (isArabic) "إخفاء التطبيق من التطبيقات الحديثة" else "Hide in Recents",
                                checked = prefs.hideInRecents,
                                isArabic = isArabic,
                                onCheckedChange = viewModel::setHideInRecents,
                                infoBenefit = if (isArabic) "يخفي معاينة Velo من شاشة التطبيقات الحديثة." else "Hides Velo preview in the recents screen.",
                                infoRisk = if (isArabic) "ممكن يصعّب الرجوع السريع للتطبيق من التطبيقات الحديثة." else "Returning from recents may be less convenient."
                            )
                            SettingsSimpleToggleRow(
                                title = str(R.string.accounts_biometric_title),
                                checked = prefs.privateVaultBiometricLock,
                                isArabic = isArabic,
                                onCheckedChange = viewModel::setPrivateVaultBiometricLock,
                                infoBenefit = if (isArabic) "يحمي الخزنة الخاصة ببصمتك." else "Protects the private vault with your fingerprint.",
                                infoRisk = if (isArabic) "إذا لم تتوفر البصمة فستحتاج إلى رمز الخزنة." else "If fingerprint is unavailable you will need the vault PIN."
                            )
                            SettingsSimpleToggleRow(
                                title = if (isArabic) "وضع التصفح الخفي افتراضياً" else "Incognito by default",
                                checked = prefs.incognitoModeDefault,
                                isArabic = isArabic,
                                onCheckedChange = viewModel::setIncognitoModeDefault,
                                infoBenefit = if (isArabic) "يفتح متصفح Velo من غير حفظ سجل التصفح." else "Opens Velo browser without saving browsing history.",
                                infoRisk = if (isArabic) "ممكن تحتاج تسجل دخولك في المواقع كل مرة." else "You may need to sign in to sites again."
                            )

                            SettingsNestedAdvancedAccordion(
                                expanded = privacyAdvExpanded,
                                isArabic = isArabic,
                                onToggle = { privacyAdvExpanded = !privacyAdvExpanded },
                                accentColor = VeloDS.sections.browser.labelColor(colors.isDark)
                            ) {
                                SettingsDrillInRow(
                                    title = privacyTitle,
                                    icon = VeloIcons.Cookie,
                                    tint = VeloDS.sections.browser.primary,
                                    liveValue = if (uiState.hasCookies) str(R.string.settings_cookies_loaded_short) else str(R.string.settings_cookies_none_short),
                                    isArabic = isArabic,
                                    infoBenefit = if (isArabic) "يتيح استيراد ملفات تعريف الارتباط للتحميل من حساباتك الموثقة."
                                    else "Lets you import session cookies for authenticated downloads.",
                                    infoRisk = if (isArabic) "لا تشارك ملف الكوكيز مع أي شخص؛ يُخزن مشفراً محلياً فقط."
                                    else "Never share cookie files; Velo stores them encrypted locally only.",
                                    onClick = { activeSectionName = SettingsSection.PRIVACY.name }
                                )
                                SettingsDrillInRow(
                                    title = if (isArabic) "رمز الخزنة والرمز المموه (PIN)" else "Vault PIN & Decoy Mode",
                                    icon = VeloIcons.Privacy,
                                    tint = VeloDS.sections.browser.primary,
                                    isArabic = isArabic,
                                    infoBenefit = if (isArabic) "رمز سري للخزنة ورمز مموه يفتح مكتبة عادية." else "A vault PIN plus a decoy PIN that opens a normal library.",
                                    infoRisk = if (isArabic) "لو نسيت الرمز ممكن تفقد الوصول للخزنة." else "Forgetting the PIN can lock you out of the vault.",
                                    onClick = { powerToolsTab = PowerToolsTab.DECOY_PIN }
                                )
                            }
                        }
                    }

                    // 7. About (Slate)
                    if (matchAbout) {
                        val flavorLabel = if (BuildConfig.IS_PLAY_EDITION) "Play" else "Full"
                        SettingsFoldableGroupCard(
                            title = aboutTitle,
                            icon = VeloIcons.Info,
                            palette = VeloDS.sections.settings,
                            expanded = aboutExpanded || isSearching,
                            onToggle = { aboutExpanded = !aboutExpanded },
                            liveValue = "v${BuildConfig.VERSION_NAME} ($flavorLabel) • $primaryAbi",
                            headerTag = "section_about"
                        ) {
                            SettingsDrillInRow(
                                title = if (isArabic) "التفاصيل والإصدار والتحديثات" else "Version Details & Updates",
                                icon = VeloIcons.Engine,
                                tint = VeloDS.sections.settings.primary,
                                liveValue = "v${BuildConfig.VERSION_NAME} ($flavorLabel)",
                                isArabic = isArabic,
                                onClick = { activeSectionName = SettingsSection.ABOUT.name }
                            )
                            SettingsDrillInRow(
                                title = if (isArabic) "طبيب التحميلات والتشخيص" else "Download Doctor & Diagnostics",
                                icon = VeloIcons.Fix,
                                tint = VeloDS.sections.settings.primary,
                                isArabic = isArabic,
                                onClick = { showDoctorSheet = true }
                            )
                            SettingsDrillInRow(
                                title = if (isArabic) "سياسة الخصوصية" else "Privacy Policy",
                                icon = VeloIcons.Privacy,
                                tint = VeloDS.sections.settings.primary,
                                isArabic = isArabic,
                                onClick = { showPrivacySheet = true }
                            )
                            SettingsDrillInRow(
                                title = if (isArabic) "تراخيص المصادر المفتوحة" else "Open-Source Licenses",
                                icon = VeloIcons.Info,
                                tint = VeloDS.sections.settings.primary,
                                isArabic = isArabic,
                                onClick = { showLicensesSheet = true }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(VeloSpacing.lg))
                }
            } else {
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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SettingsSubPageHeader(
                        title = sectionTitle,
                        onBack = { activeSectionName = null },
                        onReset = if (canReset) { { confirmResetSection = currentSection } } else null,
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

        VeloConfirmSheet(
            visible = confirmClearCache,
            title = str(R.string.settings_clear_cache),
            message = if (isArabic) "سيتم حذف الملفات المؤقتة فقط. ملفاتك المكتملة والتحميلات القابلة للاستئناف لن تتأثر." else "Only temporary files will be deleted. Completed files and resumable downloads stay untouched.",
            confirmLabel = str(R.string.action_delete),
            cancelLabel = str(R.string.action_cancel),
            onConfirm = {
                confirmClearCache = false
                viewModel.clearTempCache { freed -> localizedContext.getString(R.string.settings_cache_cleared, freed) }
            },
            onDismiss = { confirmClearCache = false }
        )
        VeloConfirmSheet(
            visible = confirmResetSection != null,
            title = str(R.string.settings_reset_section),
            message = if (isArabic) "ستعود إعدادات هذا القسم إلى الوضع الافتراضي. ملفاتك وحساباتك لن تتأثر." else "This section returns to its defaults. Your files and accounts stay untouched.",
            confirmLabel = str(R.string.settings_reset_section),
            cancelLabel = str(R.string.action_cancel),
            onConfirm = {
                confirmResetSection?.let { section ->
                    viewModel.resetSection(section, localizedContext.getString(R.string.settings_section_reset_done))
                }
                confirmResetSection = null
            },
            onDismiss = { confirmResetSection = null }
        )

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
            onClearEntitlement = viewModel::clearProEntitlement,
            onShowMessage = onShowMessage,
            onDismiss = { showProPaywallSheet = false },
            initialFocusRedeem = paywallFocusRedeem
        )

        VeloPowerToolsSheet(
            visible = powerToolsTab != null,
            initialTab = powerToolsTab ?: PowerToolsTab.STUDIO,
            isProActive = entitlement.isProActive,
            onOpenPaywall = {
                powerToolsTab = null
                showProPaywallSheet = true
            },
            onShowMessage = onShowMessage,
            onDismiss = { powerToolsTab = null }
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
