package com.mediaarchiver.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.mediaarchiver.engine.UpdateCheckResult
import com.mediaarchiver.security.VeloUrlSecurity
import com.mediaarchiver.ui.components.FullPlayerOverlay
import com.mediaarchiver.ui.components.MiniPlayerBar
import com.mediaarchiver.ui.components.VeloLogo
import com.mediaarchiver.ui.designsystem.VeloAdaptiveRail
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloDockItem
import com.mediaarchiver.ui.designsystem.VeloFloatingDock
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloMotion
import com.mediaarchiver.ui.designsystem.VeloToastHost
import com.mediaarchiver.ui.designsystem.rememberVeloDockScrollConnection
import com.mediaarchiver.ui.designsystem.rememberVeloToastState
import com.mediaarchiver.ui.screens.CaptureScreen
import com.mediaarchiver.ui.screens.LibraryScreen
import com.mediaarchiver.ui.screens.OnboardingScreen
import com.mediaarchiver.ui.screens.QueueScreen
import com.mediaarchiver.ui.screens.SettingsScreen
import com.mediaarchiver.ui.screens.VeloBrowserScreen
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
    data object Settings : VeloRoute

    @Serializable
    data class Browser(
        val initialUrl: String,
        val targetDomain: String? = null,
        val isLoginFocus: Boolean = false
    ) : VeloRoute
}

private data class NavTab(
    val id: String,
    val route: VeloRoute,
    val labelRes: Int,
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
    val hasAppUpdate = settingsUiState.appUpdateResult is UpdateCheckResult.UpdateAvailable
    val captureState by captureViewModel.uiState.collectAsStateWithLifecycle()
    val playerState by playerViewModel.uiState.collectAsStateWithLifecycle()
    val exoPlayer by playerViewModel.activeExoPlayer.collectAsStateWithLifecycle()
    val runningCount by QueueRuntimeState.activeRunningCount.collectAsStateWithLifecycle()

    val appContext = LocalContext.current.applicationContext
    val repository = remember(appContext) { DownloadRepository(appContext) }
    val activeQueueCount by repository.activeQueueCount.collectAsStateWithLifecycle(initialValue = 0)

    VeloTheme(
        language = prefs.language,
        themeMode = prefs.themeMode,
        reduceMotionPref = prefs.reduceMotion
    ) {
        val colors = VeloDS.colors
        val reduceMotion = VeloDS.reduceMotion
        val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = navBackStackEntry?.destination
        val isBrowserRoute = currentDestination?.hasRoute<VeloRoute.Browser>() == true
        val toastState = rememberVeloToastState()
        var dockCollapsed by remember { mutableStateOf(false) }
        var accountsRefreshTick by remember { mutableIntStateOf(0) }

        val dockScrollConnection = rememberVeloDockScrollConnection { shouldCollapse ->
            if (dockCollapsed != shouldCollapse) {
                dockCollapsed = shouldCollapse
            }
        }

        val selectedTabId = VeloTabs.firstOrNull { tab ->
            currentDestination?.hasRoute(tab.route::class) == true
        }?.id ?: "capture"

        val dockItems = VeloTabs.map { tab ->
            VeloDockItem(
                id = tab.id,
                label = str(tab.labelRes),
                icon = tab.icon,
                badgeCount = if (tab.route is VeloRoute.Queue) activeQueueCount else 0,
                hasDot = tab.route is VeloRoute.Settings && hasAppUpdate,
                testTag = tab.tag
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

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = colors.background
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = if (isBrowserRoute) WindowInsets(0) else WindowInsets.safeDrawing,
                    bottomBar = {
                        if (!useRail && !isInPipMode && !isBrowserRoute) {
                            Column {
                                if (playerState.currentTask != null) {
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
                                        else fadeIn(VeloMotion.shortTween(false)) +
                                            slideInHorizontally(VeloMotion.screenTween(false)) { it / 18 }
                                    },
                                    exitTransition = {
                                        if (reduceMotion) ExitTransition.None
                                        else fadeOut(VeloMotion.shortTween(false))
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
                                            }
                                        )
                                    }
                                    composable<VeloRoute.Queue> {
                                        QueueScreen(viewModel = queueViewModel)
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
                                            onShowMessage = { msg -> toastState.show(msg) },
                                            onOpenSettings = { navigateTo(VeloRoute.Settings) }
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

                            if (useRail && !isInPipMode && !isBrowserRoute && playerState.currentTask != null) {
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
                    VeloToastHost(
                        state = toastState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(
                                bottom = if (useRail) 24.dp else if (playerState.currentTask != null) 148.dp else 92.dp,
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
                    onCollapse = { playerViewModel.setExpanded(false) },
                    onClose = playerViewModel::close
                )
            }
        }
    }
}
