package com.mediaarchiver.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Scaffold
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.mediaarchiver.QueueRuntimeState
import com.mediaarchiver.R
import com.mediaarchiver.data.repository.DownloadRepository
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.repository.ArchiveRepository
import com.mediaarchiver.engine.UpdateCheckResult
import com.mediaarchiver.security.VeloUrlSecurity
import com.mediaarchiver.ui.components.FullPlayerOverlay
import com.mediaarchiver.ui.components.MiniPlayerBar
import com.mediaarchiver.ui.components.VeloLogo
import com.mediaarchiver.ui.designsystem.VeloAdaptiveRail
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloBottomSheet
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloDockItem
import com.mediaarchiver.ui.designsystem.VeloFloatingDock
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloMotion
import com.mediaarchiver.ui.designsystem.VeloSearchField
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloToastHost
import com.mediaarchiver.ui.designsystem.rememberVeloDockScrollConnection
import com.mediaarchiver.ui.designsystem.rememberVeloToastState
import com.mediaarchiver.ui.screens.CaptureScreen
import com.mediaarchiver.ui.screens.GoogleDriveBackupSheet
import com.mediaarchiver.ui.screens.LibraryScreen
import com.mediaarchiver.ui.screens.OnboardingScreen
import com.mediaarchiver.ui.screens.ProPaywallSheet
import com.mediaarchiver.ui.screens.QueueScreen
import com.mediaarchiver.ui.screens.SettingsScreen
import com.mediaarchiver.ui.screens.StudioScreen
import com.mediaarchiver.ui.screens.StudioToolTab
import com.mediaarchiver.ui.screens.ToolsScreen
import com.mediaarchiver.ui.screens.VaultScreen
import com.mediaarchiver.ui.screens.VeloBrowserScreen
import com.mediaarchiver.ui.screens.findActivityOrNull
import com.mediaarchiver.ui.theme.LocalLocalizedContext
import com.mediaarchiver.ui.theme.VeloTheme
import com.mediaarchiver.ui.theme.str
import com.mediaarchiver.ui.viewmodel.CaptureViewModel
import com.mediaarchiver.ui.viewmodel.LibraryViewModel
import com.mediaarchiver.ui.viewmodel.PlayerViewModel
import com.mediaarchiver.ui.viewmodel.QueueViewModel
import com.mediaarchiver.ui.viewmodel.SettingsSection
import com.mediaarchiver.ui.viewmodel.SettingsViewModel
import kotlinx.serialization.Serializable

@Serializable
sealed interface VeloRoute {
    @Serializable
    data object Capture : VeloRoute

    @Serializable
    data object Queue : VeloRoute

    @Serializable
    data object Library : VeloRoute

    @Serializable
    data object Tools : VeloRoute

    @Serializable
    data object Premium : VeloRoute

    @Serializable
    data object Settings : VeloRoute

    @Serializable
    data class Browser(
        val initialUrl: String,
        val targetDomain: String? = null,
        val isLoginFocus: Boolean = false
    ) : VeloRoute

    @Serializable
    data class Studio(
        val initialTab: String = "CONVERT"
    ) : VeloRoute

    @Serializable
    data object Vault : VeloRoute
}

private data class NavTab(
    val id: String,
    val route: VeloRoute,
    val labelRes: Int,
    val labelEnFallback: String? = null,
    val labelArFallback: String? = null,
    val icon: ImageVector,
    val tag: String
)

private val VeloTabs = listOf(
    NavTab(
        id = "capture",
        route = VeloRoute.Capture,
        labelRes = R.string.nav_capture,
        icon = VeloIcons.Capture,
        tag = "nav_tab_capture"
    ),
    NavTab(
        id = "queue",
        route = VeloRoute.Queue,
        labelRes = R.string.nav_queue,
        icon = VeloIcons.Queue,
        tag = "nav_tab_queue"
    ),
    NavTab(
        id = "library",
        route = VeloRoute.Library,
        labelRes = R.string.nav_library,
        icon = VeloIcons.Library,
        tag = "nav_tab_library"
    ),
    NavTab(
        id = "tools",
        route = VeloRoute.Tools,
        labelRes = R.string.nav_tools,
        icon = VeloIcons.Fix,
        tag = "nav_tab_tools"
    ),
    NavTab(
        id = "premium",
        route = VeloRoute.Premium,
        labelRes = R.string.nav_premium,
        icon = VeloIcons.Premium,
        tag = "nav_tab_premium"
    ),
    NavTab(
        id = "settings",
        route = VeloRoute.Settings,
        labelRes = R.string.nav_settings,
        icon = VeloIcons.Settings,
        tag = "nav_tab_settings"
    )
)

@Composable
fun VeloApp(
    sharedUrl: MutableState<String?>,
    requestedTab: MutableState<String?> = remember { mutableStateOf(null) },
    clipboardCaptureTrigger: MutableIntState = remember { mutableIntStateOf(0) },
    widthSizeClass: WindowWidthSizeClass,
    isInPipMode: Boolean = false,
    captureViewModel: CaptureViewModel = viewModel(),
    queueViewModel: QueueViewModel = viewModel(),
    libraryViewModel: LibraryViewModel = viewModel(),
    settingsViewModel: SettingsViewModel = viewModel(),
    playerViewModel: PlayerViewModel = viewModel()
) {
    val prefs by settingsViewModel.preferences.collectAsStateWithLifecycle()
    val settingsUiState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val entitlement by settingsViewModel.entitlementState.collectAsStateWithLifecycle()
    val proProducts by settingsViewModel.proProducts.collectAsStateWithLifecycle()
    val hasAppUpdate = settingsUiState.appUpdateResult is UpdateCheckResult.UpdateAvailable
    val captureState by captureViewModel.uiState.collectAsStateWithLifecycle()
    val playerState by playerViewModel.uiState.collectAsStateWithLifecycle()
    val exoPlayer by playerViewModel.activeExoPlayer.collectAsStateWithLifecycle()
    val runningCount by QueueRuntimeState.activeRunningCount.collectAsStateWithLifecycle()

    val appContext = LocalContext.current.applicationContext
    val repository = remember(appContext) { DownloadRepository(appContext) }
    val activeQueueCount by repository.activeQueueCount.collectAsStateWithLifecycle(initialValue = 0)
    val effectiveLogoGold = prefs.logoColorGold && entitlement.isProActive

    VeloTheme(
        language = prefs.language,
        themeMode = prefs.themeMode,
        reduceMotionPref = prefs.reduceMotion,
        motionLevel = prefs.motionLevel.raw,
        hapticsEnabled = prefs.hapticsEnabled,
        logoIsGold = effectiveLogoGold
    ) {
        val colors = VeloDS.colors
        val reduceMotion = VeloDS.reduceMotion
        val isArabicUi = LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"
        val hostActivity = LocalContext.current.findActivityOrNull()
        val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = navBackStackEntry?.destination
        val isBrowserRoute = currentDestination?.hasRoute<VeloRoute.Browser>() == true ||
            currentDestination?.hasRoute<VeloRoute.Studio>() == true ||
            currentDestination?.hasRoute<VeloRoute.Vault>() == true
        val toastState = rememberVeloToastState()
        // Vault files are usable only inside the vault: leaving it locks it and stops playback.
        val vaultOpen by libraryViewModel.privateVaultUnlocked.collectAsStateWithLifecycle()
        val onVaultRoute = currentDestination?.hasRoute<VeloRoute.Vault>() == true
        // Runs on every screen change; the unlock itself never navigates.
        LaunchedEffect(currentDestination?.route) {
            if (!onVaultRoute) {
                libraryViewModel.setPrivateVaultUnlocked(false)
                if (playerViewModel.uiState.value.currentTask?.isPrivateVault == true) {
                    playerViewModel.close()
                }
                com.mediaarchiver.security.VaultStore.wipePlayCache(appContext)
            }
        }
        LaunchedEffect(vaultOpen) {
            if (!vaultOpen) {
                if (playerViewModel.uiState.value.currentTask?.isPrivateVault == true) {
                    playerViewModel.close()
                }
                com.mediaarchiver.security.VaultStore.wipePlayCache(appContext)
            }
        }
        var dockCollapsed by remember { mutableStateOf(false) }
        var accountsRefreshTick by remember { mutableIntStateOf(0) }
        var showGlobalSearch by remember { mutableStateOf(false) }
        var showHomeDriveSheet by remember { mutableStateOf(false) }
        var showGlobalPaywall by remember { mutableStateOf(false) }
        com.mediaarchiver.ui.screens.VaultHost(
            viewModel = libraryViewModel,
            onStopVaultMedia = {
                if (playerViewModel.uiState.value.currentTask?.isPrivateVault == true) {
                    playerViewModel.close()
                }
            }
        )
        val allLibraryTasks by repository.libraryTasks.collectAsStateWithLifecycle(initialValue = emptyList())
        val allQueueTasks by queueViewModel.queueTasks.collectAsStateWithLifecycle()

        val dockScrollConnection = rememberVeloDockScrollConnection { shouldCollapse ->
            if (dockCollapsed != shouldCollapse) {
                dockCollapsed = shouldCollapse
            }
        }

        val selectedTabId = VeloTabs.firstOrNull { tab ->
            currentDestination?.hasRoute(tab.route::class) == true
        }?.id ?: "capture"

        val dockItems = VeloTabs.map { tab ->
            val section = when (tab.route) {
                is VeloRoute.Capture -> VeloDS.sections.homeCapture
                is VeloRoute.Queue -> VeloDS.sections.downloads
                is VeloRoute.Library -> VeloDS.sections.library
                is VeloRoute.Tools -> VeloDS.sections.tools
                is VeloRoute.Premium -> VeloDS.sections.premium
                else -> VeloDS.sections.settings
            }
            val label = when {
                isArabicUi && tab.labelArFallback != null -> tab.labelArFallback
                !isArabicUi && tab.labelEnFallback != null -> tab.labelEnFallback
                else -> str(tab.labelRes)
            }
            VeloDockItem(
                id = tab.id,
                label = label,
                icon = tab.icon,
                badgeCount = if (tab.route is VeloRoute.Queue) activeQueueCount else 0,
                hasDot = tab.route is VeloRoute.Settings && hasAppUpdate,
                testTag = tab.tag,
                accentColor = section.primary,
                softColor = section.soft(colors.isDark),
                labelColor = section.labelColor(colors.isDark),
                gradientStart = section.gradientStart,
                gradientEnd = section.gradientEnd,
                onGradient = section.onPrimary
            )
        }

        fun navigateTo(route: VeloRoute) {
            dockCollapsed = false
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        fun navigateById(id: String) {
            VeloTabs.firstOrNull { it.id == id }?.let { navigateTo(it.route) }
        }

        val navReady = navBackStackEntry != null
        val incomingUrl = sharedUrl.value
        LaunchedEffect(incomingUrl, navReady) {
            if (incomingUrl != null && navReady) {
                captureViewModel.onSharedUrlReceived(incomingUrl)
                sharedUrl.value = null
                navigateTo(VeloRoute.Capture)
            }
        }

        val pendingTab = requestedTab.value
        LaunchedEffect(pendingTab, navReady) {
            if (!pendingTab.isNullOrBlank() && navReady) {
                requestedTab.value = null
                navigateById(pendingTab)
            }
        }

        val clipTrigger = clipboardCaptureTrigger.intValue
        LaunchedEffect(clipTrigger, navReady) {
            if (clipTrigger > 0 && navReady) {
                val cm = appContext.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                val rawClip = cm?.primaryClip?.getItemAt(0)?.coerceToText(appContext)?.toString()
                captureViewModel.checkClipboardCandidate(rawClip)
                captureViewModel.acceptClipboardCandidate()
                navigateTo(VeloRoute.Capture)
            }
        }

        LaunchedEffect(Unit) {
            QueueRuntimeState.openFileEvents.collect { (uriStr, mimeType) ->
                if (VeloUrlSecurity.isExecutableOrPackage(uriStr, mimeType, uriStr)) {
                    toastState.show(appContext.getString(R.string.apk_auto_open_blocked))
                    return@collect
                }
                val viewIntent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                    setDataAndType(android.net.Uri.parse(uriStr), mimeType.ifBlank { "*/*" })
                    addFlags(
                        android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                runCatching {
                    appContext.startActivity(viewIntent)
                }
            }
        }

        val useRail = widthSizeClass != WindowWidthSizeClass.Compact

        if (!prefs.hasCompletedOnboarding) {
            OnboardingScreen(
                prefs = prefs,
                onSelectLanguage = settingsViewModel::setLanguage,
                onSelectTheme = settingsViewModel::setThemeMode,
                onSelectDefaultQuality = settingsViewModel::setDefaultQuality,
                onSetRememberChoices = settingsViewModel::setRememberCaptureChoices,
                onFinish = { settingsViewModel.setOnboardingCompleted(true) }
            )
            return@VeloTheme
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Scaffold(
                    containerColor = Color.Transparent,
                    // Only the browser handles its own insets; Vault and Studio titles were clipped without them.
                    contentWindowInsets = if (currentDestination?.hasRoute<VeloRoute.Browser>() == true) WindowInsets(0) else WindowInsets.safeDrawing,
                    bottomBar = {
                        val showMiniPlayer = playerState.currentTask != null &&
                            (playerState.currentTask?.isPrivateVault != true || (onVaultRoute && vaultOpen))
                        if (!useRail && !isInPipMode && !isBrowserRoute) {
                            Column {
                                if (showMiniPlayer) {
                                    MiniPlayerBar(
                                        state = playerState,
                                        onTogglePlay = playerViewModel::togglePlayPause,
                                        onExpand = { playerViewModel.setExpanded(true) },
                                        onClose = playerViewModel::close
                                    )
                                }
                                VeloFloatingDock(
                                    items = dockItems,
                                    selectedId = selectedTabId,
                                    collapsed = dockCollapsed,
                                    onSelect = ::navigateById
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useRail && !isInPipMode && !isBrowserRoute) {
                            VeloAdaptiveRail(
                                items = dockItems,
                                selectedId = selectedTabId,
                                onSelect = ::navigateById,
                                header = {
                                    VeloLogo(
                                        size = 36.dp,
                                        isActiveDownloading = runningCount > 0
                                    )
                                }
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .nestedScroll(dockScrollConnection)
                            ) {
                                NavHost(
                                    navController = navController,
                                    startDestination = VeloRoute.Capture,
                                    enterTransition = {
                                        if (reduceMotion) EnterTransition.None
                                        else fadeIn(VeloMotion.screenTween(false)) +
                                            scaleIn(VeloMotion.screenTween(false), initialScale = 0.985f) +
                                            slideInHorizontally(VeloMotion.screenTween(false)) { it / 36 }
                                    },
                                    exitTransition = {
                                        if (reduceMotion) ExitTransition.None
                                        else fadeOut(VeloMotion.shortTween(false)) +
                                            scaleOut(VeloMotion.screenTween(false), targetScale = 0.99f)
                                    },
                                    popEnterTransition = {
                                        if (reduceMotion) EnterTransition.None
                                        else fadeIn(VeloMotion.shortTween(false))
                                    },
                                    popExitTransition = {
                                        if (reduceMotion) ExitTransition.None
                                        else fadeOut(VeloMotion.shortTween(false))
                                    }
                                ) {
                                    composable<VeloRoute.Capture> {
                                        CaptureScreen(
                                            state = captureState,
                                            viewModel = captureViewModel,
                                            isActiveDownloading = runningCount > 0,
                                            activeCount = activeQueueCount,
                                            driveAccountEmail = prefs.driveAccountEmail,
                                            driveAccountName = prefs.driveAccountName,
                                            driveAccountAvatarUrl = prefs.driveAccountAvatarUrl,
                                            onOpenGoogleSignIn = { showHomeDriveSheet = true },
                                            onToggleLanguageQuick = settingsViewModel::toggleLanguageQuick,
                                            onDownloadStarted = { goToQueue ->
                                                if (goToQueue) navigateTo(VeloRoute.Queue)
                                            },
                                            onShowMessage = { msg, isErr ->
                                                toastState.show(msg, error = isErr)
                                            },
                                            onNavigateToAccounts = {
                                                settingsViewModel.openSection(SettingsSection.ACCOUNTS)
                                                navigateTo(VeloRoute.Settings)
                                            },
                                            onOpenBrowser = { targetUrl ->
                                                navController.navigate(
                                                    VeloRoute.Browser(
                                                        initialUrl = targetUrl,
                                                        targetDomain = null,
                                                        isLoginFocus = false
                                                    )
                                                )
                                            },
                                            onOpenGlobalSearch = { showGlobalSearch = true },
                                            onOpenDownloads = { navigateTo(VeloRoute.Queue) },
                                            onOpenLibrary = { navigateTo(VeloRoute.Library) },
                                            onOpenTools = { navigateTo(VeloRoute.Tools) }
                                        )
                                    }
                                    composable<VeloRoute.Queue> {
                                        QueueScreen(
                                            viewModel = queueViewModel,
                                            onOpenBrowser = { targetUrl, targetDomain, loginFocus ->
                                                navController.navigate(
                                                    VeloRoute.Browser(
                                                        initialUrl = targetUrl,
                                                        targetDomain = targetDomain,
                                                        isLoginFocus = loginFocus
                                                    )
                                                )
                                            },
                                            onOpenStorageSettings = {
                                                settingsViewModel.openSection(SettingsSection.STORAGE)
                                                navigateTo(VeloRoute.Settings)
                                            },
                                            onOpenHome = { navigateTo(VeloRoute.Capture) }
                                        )
                                    }
                                    composable<VeloRoute.Library> {
                                        LibraryScreen(
                                            viewModel = libraryViewModel,
                                            onPlayTask = { task, forceAudio ->
                                                playerViewModel.playTask(
                                                    task = task,
                                                    expand = !forceAudio && !task.isAudioOnly,
                                                    forceAudioOnly = forceAudio
                                                )
                                            },
                                            onPlayLocalUri = { uri ->
                                                playerViewModel.playLocalUri(uri, expand = true)
                                            },
                                            onShowMessage = { msg -> toastState.show(msg) },
                                            onOpenSettings = { navigateTo(VeloRoute.Settings) },
                                            onOpenVault = { navController.navigate(VeloRoute.Vault) }
                                        )
                                    }
                                    composable<VeloRoute.Tools> {
                                        ToolsScreen(
                                            entitlement = entitlement,
                                            onOpenBrowser = { url ->
                                                navController.navigate(
                                                    VeloRoute.Browser(
                                                        initialUrl = url,
                                                        targetDomain = null,
                                                        isLoginFocus = false
                                                    )
                                                )
                                            },
                                            onOpenStudio = { tab ->
                                                navController.navigate(VeloRoute.Studio(initialTab = tab.name))
                                            },
                                            onOpenVault = {
                                                navController.navigate(VeloRoute.Vault)
                                            },
                                            onOpenPaywall = { showGlobalPaywall = true },
                                            onOpenEngineSettings = {
                                                settingsViewModel.openSection(SettingsSection.ENGINE)
                                                navigateTo(VeloRoute.Settings)
                                            },
                                            onOpenProfilesSettings = {
                                                settingsViewModel.openSection(SettingsSection.PROFILES)
                                                navigateTo(VeloRoute.Settings)
                                            },
                                            onOpenAccounts = {
                                                settingsViewModel.openSection(SettingsSection.ACCOUNTS)
                                                navigateTo(VeloRoute.Settings)
                                            },
                                            onShowMessage = { msg -> toastState.show(msg) }
                                        )
                                    }
                                    composable<VeloRoute.Studio> { backStackEntry ->
                                        val route = backStackEntry.toRoute<VeloRoute.Studio>()
                                        val startTab = runCatching { StudioToolTab.valueOf(route.initialTab) }
                                            .getOrDefault(StudioToolTab.CONVERT)
                                        StudioScreen(
                                            isProActive = entitlement.isProActive,
                                            initialTab = startTab,
                                            onOpenPaywall = { showGlobalPaywall = true },
                                            onShowMessage = { msg -> toastState.show(msg) },
                                            onBack = { navController.popBackStack() }
                                        )
                                    }
                                    composable<VeloRoute.Vault> {
                                        VaultScreen(
                                            libraryViewModel = libraryViewModel,
                                            onPlayTask = { task, forceAudio ->
                                                playerViewModel.playTask(
                                                    task = task,
                                                    expand = !forceAudio && !task.isAudioOnly,
                                                    forceAudioOnly = forceAudio
                                                )
                                            },
                                            onStopVaultMedia = {
                                                if (playerViewModel.uiState.value.currentTask?.isPrivateVault == true) {
                                                    playerViewModel.close()
                                                }
                                            },
                                            onShowMessage = { msg -> toastState.show(msg) },
                                            onBack = { navController.popBackStack() }
                                        )
                                    }
                                    composable<VeloRoute.Premium> {
                                        ProPaywallSheet(
                                            visible = true,
                                            embedded = true,
                                            entitlement = entitlement,
                                            products = proProducts,
                                            supportsPlayBilling = settingsViewModel.supportsPlayBilling,
                                            onPurchasePlan = { plan ->
                                                if (hostActivity != null) settingsViewModel.purchaseProPlan(hostActivity, plan)
                                            },
                                            onRestorePurchases = settingsViewModel::restoreProPurchases,
                                            onOpenPlayPromo = {
                                                if (hostActivity != null) settingsViewModel.openPlayPromoRedemption(hostActivity)
                                            },
                                            onRedeemSignedCode = settingsViewModel::redeemEntitlementCode,
                                            onClearEntitlement = settingsViewModel::clearProEntitlement,
                                            onShowMessage = { msg -> toastState.show(msg) },
                                            onDismiss = { navigateTo(VeloRoute.Capture) }
                                        )
                                    }
                                    composable<VeloRoute.Settings> {
                                        SettingsScreen(
                                            viewModel = settingsViewModel,
                                            onShowMessage = { msg -> toastState.show(msg) },
                                            onOpenBrowser = { url, domain ->
                                                navController.navigate(
                                                    VeloRoute.Browser(
                                                        initialUrl = url,
                                                        targetDomain = domain,
                                                        isLoginFocus = true
                                                    )
                                                )
                                            },
                                            accountsRefreshTick = accountsRefreshTick
                                        )
                                    }
                                    composable<VeloRoute.Browser> { backStackEntry ->
                                        val route = backStackEntry.toRoute<VeloRoute.Browser>()
                                        VeloBrowserScreen(
                                            initialUrl = route.initialUrl,
                                            targetAccountDomain = route.targetDomain,
                                            isLoginFocus = route.isLoginFocus,
                                            onDownloadSniffed = { items ->
                                                captureViewModel.enqueueSniffedItems(items)
                                                navController.popBackStack()
                                                navigateTo(VeloRoute.Queue)
                                            },
                                            onDownloadPageYtDlp = { url, title, ua, cookie ->
                                                captureViewModel.enqueueBrowserPageWithYtDlp(url, title, ua, cookie)
                                                navController.popBackStack()
                                                navigateTo(VeloRoute.Queue)
                                            },
                                            onMagnetDetected = { magnet ->
                                                captureViewModel.onSharedUrlReceived(magnet)
                                                navController.popBackStack()
                                                navigateTo(VeloRoute.Capture)
                                            },
                                            onAccountSaved = { _, _ ->
                                                accountsRefreshTick++
                                                captureViewModel.refreshSignedInAccounts()
                                            },
                                            onShowMessage = { msg, err ->
                                                toastState.show(msg, error = err)
                                            },
                                            onBack = { navController.popBackStack() }
                                        )
                                    }
                                }
                            }

                            val showMiniRail = playerState.currentTask != null &&
                                (playerState.currentTask?.isPrivateVault != true || (onVaultRoute && vaultOpen))
                            if (useRail && !isInPipMode && !isBrowserRoute && showMiniRail) {
                                MiniPlayerBar(
                                    state = playerState,
                                    onTogglePlay = playerViewModel::togglePlayPause,
                                    onExpand = { playerViewModel.setExpanded(true) },
                                    onClose = playerViewModel::close
                                )
                            }
                        }
                    }
                }

                if (!isInPipMode) {
                    val miniVisible = playerState.currentTask != null &&
                        (playerState.currentTask?.isPrivateVault != true || (onVaultRoute && vaultOpen))
                    VeloToastHost(
                        state = toastState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(
                                bottom = if (useRail) 24.dp else if (miniVisible) 148.dp else 92.dp,
                                start = 16.dp,
                                end = 16.dp
                            )
                    )
                }

                FullPlayerOverlay(
                    state = playerState,
                    exoPlayer = exoPlayer,
                    isInPipMode = isInPipMode,
                    onTogglePlay = playerViewModel::togglePlayPause,
                    onSeek = playerViewModel::seekTo,
                    onSeekBy = playerViewModel::seekBy,
                    onSelectSpeed = playerViewModel::setPlaybackSpeed,
                    onCycleABLoop = playerViewModel::cycleABLoop,
                    onSelectSleepMinutes = playerViewModel::setSleepTimerMinutes,
                    onToggleSubtitles = playerViewModel::toggleSubtitles,
                    onToggleAudioMode = playerViewModel::toggleAudioOnlyMode,
                    onRefreshLink = {
                        playerState.currentTask?.let { t ->
                            libraryViewModel.refreshExpiredLink(t.id) { ok ->
                                toastState.show(
                                    if (ok) appContext.getString(R.string.link_refreshed_toast)
                                    else appContext.getString(R.string.link_refresh_failed_toast),
                                    error = !ok
                                )
                            }
                        }
                    },
                    onRedownload = {
                        playerState.currentTask?.let { t ->
                            libraryViewModel.redownloadTask(t)
                            toastState.show(appContext.getString(R.string.status_redownloading))
                        }
                    },
                    onCollapse = { playerViewModel.setExpanded(false) },
                    onClose = playerViewModel::close
                )

                VeloGlobalSearchSheet(
                    visible = showGlobalSearch,
                    libraryTasks = allLibraryTasks,
                    queueTasks = allQueueTasks,
                    onSelectLibraryTask = { task ->
                        showGlobalSearch = false
                        libraryViewModel.openDetail(task.id)
                        navigateTo(VeloRoute.Library)
                    },
                    onSelectQueueTask = {
                        showGlobalSearch = false
                        navigateTo(VeloRoute.Queue)
                    },
                    onSelectSettingsSection = { section ->
                        showGlobalSearch = false
                        settingsViewModel.openSection(section)
                        navigateTo(VeloRoute.Settings)
                    },
                    onDismiss = { showGlobalSearch = false }
                )

                GoogleDriveBackupSheet(
                    visible = showHomeDriveSheet,
                    prefs = prefs,
                    uiState = settingsUiState,
                    viewModel = settingsViewModel,
                    onDismiss = { showHomeDriveSheet = false }
                )

                ProPaywallSheet(
                    visible = showGlobalPaywall,
                    entitlement = entitlement,
                    products = proProducts,
                    supportsPlayBilling = settingsViewModel.supportsPlayBilling,
                    onPurchasePlan = { plan ->
                        if (hostActivity != null) settingsViewModel.purchaseProPlan(hostActivity, plan)
                    },
                    onRestorePurchases = settingsViewModel::restoreProPurchases,
                    onOpenPlayPromo = {
                        if (hostActivity != null) settingsViewModel.openPlayPromoRedemption(hostActivity)
                    },
                    onRedeemSignedCode = settingsViewModel::redeemEntitlementCode,
                    onClearEntitlement = settingsViewModel::clearProEntitlement,
                    onShowMessage = { msg -> toastState.show(msg) },
                    onDismiss = { showGlobalPaywall = false }
                )
            }
        }
    }
}

@Composable
private fun VeloGlobalSearchSheet(
    visible: Boolean,
    libraryTasks: List<DownloadTaskEntity>,
    queueTasks: List<DownloadTaskEntity>,
    onSelectLibraryTask: (DownloadTaskEntity) -> Unit,
    onSelectQueueTask: (DownloadTaskEntity) -> Unit,
    onSelectSettingsSection: (SettingsSection) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    var query by remember(visible) { mutableStateOf("") }
    val trimmed = query.trim().lowercase()

    val sectionLabels = mapOf(
        SettingsSection.APPEARANCE to str(R.string.settings_appearance_section),
        SettingsSection.DOWNLOADS to str(R.string.settings_download_section),
        SettingsSection.PROFILES to str(R.string.settings_profiles_section),
        SettingsSection.ACCOUNTS to str(R.string.settings_accounts_section),
        SettingsSection.ENGINE to str(R.string.settings_engine_section),
        SettingsSection.STORAGE to str(R.string.settings_storage_section),
        SettingsSection.NETWORK to str(R.string.settings_network_section),
        SettingsSection.PRIVACY to str(R.string.settings_privacy_section),
        SettingsSection.ABOUT to str(R.string.settings_about_section)
    )

    val matchedQueue = remember(visible, trimmed, queueTasks) {
        if (!visible) emptyList()
        else if (trimmed.isEmpty()) queueTasks.take(3)
        else queueTasks.filter {
            it.title.lowercase().contains(trimmed) || it.url.lowercase().contains(trimmed)
        }.take(6)
    }

    val queueIds = remember(queueTasks) { queueTasks.map { it.id }.toSet() }
    val matchedLibrary = remember(visible, trimmed, libraryTasks, queueIds) {
        if (!visible) emptyList()
        else {
            // Never expose Private Vault items inside unauthenticated global search
            val publicItems = libraryTasks.filter { !it.isPrivateVault && it.id !in queueIds }
            if (trimmed.isEmpty()) publicItems.take(5)
            else publicItems.filter {
                it.title.lowercase().contains(trimmed) ||
                    it.channelName.lowercase().contains(trimmed) ||
                    it.platform.lowercase().contains(trimmed) ||
                    it.notes.lowercase().contains(trimmed) ||
                    it.url.lowercase().contains(trimmed)
            }.take(10)
        }
    }

    val matchedSections = remember(visible, trimmed, sectionLabels) {
        if (!visible || trimmed.isEmpty()) emptyList()
        else sectionLabels.entries.filter { (sec, label) ->
            val keywords = when (sec) {
                SettingsSection.APPEARANCE -> "theme dark light language logo motion مظهر داكن فاتح لغة شعار حركة"
                SettingsSection.DOWNLOADS -> "quality wifi speed folder جودة واي فاي سرعة مجلد تحميل"
                SettingsSection.PROFILES -> "profiles folders rules بروفايلات مجلدات قواعد"
                SettingsSection.ACCOUNTS -> "google drive account login حساب جوجل دخول"
                SettingsSection.ENGINE -> "engine parts segments torrent محرك أجزاء تورنت"
                SettingsSection.STORAGE -> "storage cache backup clean تخزين مؤقتة نسخة تنظيف"
                SettingsSection.NETWORK -> "network quota data شبكة بيانات باقة"
                SettingsSection.PRIVACY -> "privacy cookies browser vault خصوصية كوكيز متصفح خزنة"
                SettingsSection.ABOUT -> "about version update license حول إصدار تحديث تراخيص"
            }
            label.lowercase().contains(trimmed) || sec.name.lowercase().contains(trimmed) || keywords.contains(trimmed)
        }
    }

    VeloBottomSheet(visible = visible, onDismiss = onDismiss) {
        Text(
            text = str(R.string.global_search_title),
            style = VeloDS.type.headline,
            color = colors.textPrimary
        )
        VeloSearchField(
            query = query,
            onQueryChange = { query = it },
            placeholder = str(R.string.global_search_hint),
            clearContentDescription = str(R.string.action_clear),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("global_search_input")
        )
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 380.dp),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
        ) {
            if (matchedQueue.isNotEmpty()) {
                item(key = "gs_queue_hdr") {
                    Text(
                        text = str(R.string.nav_queue),
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                        color = colors.accent
                    )
                }
                items(matchedQueue, key = { "q_${it.id}" }) { task ->
                    GlobalSearchResultRow(
                        title = task.title,
                        subtitle = task.status.name.lowercase().replace("_", " ").replaceFirstChar { it.uppercase() },
                        icon = VeloIcons.Queue,
                        onClick = { onSelectQueueTask(task) }
                    )
                }
            }

            if (matchedLibrary.isNotEmpty()) {
                item(key = "gs_lib_hdr") {
                    Text(
                        text = str(R.string.nav_library),
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                        color = colors.accent
                    )
                }
                items(matchedLibrary, key = { "l_${it.id}" }) { task ->
                    GlobalSearchResultRow(
                        title = task.title,
                        subtitle = task.platform.ifBlank { task.targetFormat.uppercase() },
                        icon = if (task.isAudioOnly) VeloIcons.Audio else VeloIcons.Video,
                        onClick = { onSelectLibraryTask(task) }
                    )
                }
            }

            if (trimmed.isNotEmpty() && matchedQueue.isEmpty() && matchedLibrary.isEmpty() && matchedSections.isEmpty()) {
                item(key = "gs_empty") {
                    Text(
                        text = str(R.string.settings_search_empty_title),
                        style = VeloDS.type.body,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(VeloSpacing.md)
                    )
                }
            }
            if (matchedSections.isNotEmpty()) {
                item(key = "gs_set_hdr") {
                    Text(
                        text = str(R.string.nav_settings),
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                        color = colors.accent
                    )
                }
                items(matchedSections, key = { "s_${it.key.name}" }) { entry ->
                    GlobalSearchResultRow(
                        title = entry.value,
                        subtitle = str(R.string.nav_settings),
                        icon = VeloIcons.Settings,
                        onClick = { onSelectSettingsSection(entry.key) }
                    )
                }
            }
        }
    }
}

@Composable
private fun GlobalSearchResultRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    val colors = VeloDS.colors
    VeloBentoCard(
        tone = VeloCardTone.Low,
        contentPadding = PaddingValues(horizontal = VeloSpacing.sm, vertical = VeloSpacing.xs),
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accent
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = VeloDS.type.caption,
                        color = colors.textSecondary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
