package com.mediaarchiver.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Queue
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Queue
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.mediaarchiver.QueueRuntimeState
import com.mediaarchiver.R
import com.mediaarchiver.data.repository.DownloadRepository
import com.mediaarchiver.ui.components.FullPlayerOverlay
import com.mediaarchiver.ui.components.MiniPlayerBar
import com.mediaarchiver.ui.components.VeloLogo
import com.mediaarchiver.ui.screens.CaptureScreen
import com.mediaarchiver.ui.screens.LibraryScreen
import com.mediaarchiver.ui.screens.QueueScreen
import com.mediaarchiver.ui.screens.SettingsScreen
import com.mediaarchiver.ui.theme.VeloTheme
import com.mediaarchiver.ui.theme.str
import com.mediaarchiver.ui.viewmodel.CaptureViewModel
import com.mediaarchiver.ui.viewmodel.LibraryViewModel
import com.mediaarchiver.ui.viewmodel.PlayerViewModel
import com.mediaarchiver.ui.viewmodel.QueueViewModel
import com.mediaarchiver.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.launch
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
}

private data class NavTab(
    val route: VeloRoute,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

private val VeloTabs = listOf(
    NavTab(
        route = VeloRoute.Capture,
        labelRes = R.string.nav_capture,
        selectedIcon = Icons.Rounded.Download,
        unselectedIcon = Icons.Outlined.Download,
        tag = "nav_tab_capture"
    ),
    NavTab(
        route = VeloRoute.Queue,
        labelRes = R.string.nav_queue,
        selectedIcon = Icons.Rounded.Queue,
        unselectedIcon = Icons.Outlined.Queue,
        tag = "nav_tab_queue"
    ),
    NavTab(
        route = VeloRoute.Library,
        labelRes = R.string.nav_library,
        selectedIcon = Icons.Rounded.VideoLibrary,
        unselectedIcon = Icons.Outlined.VideoLibrary,
        tag = "nav_tab_library"
    ),
    NavTab(
        route = VeloRoute.Settings,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        tag = "nav_tab_settings"
    )
)

@Composable
fun VeloApp(
    sharedUrl: MutableState<String?>,
    widthSizeClass: WindowWidthSizeClass,
    captureViewModel: CaptureViewModel = viewModel(),
    queueViewModel: QueueViewModel = viewModel(),
    libraryViewModel: LibraryViewModel = viewModel(),
    settingsViewModel: SettingsViewModel = viewModel(),
    playerViewModel: PlayerViewModel = viewModel()
) {
    val prefs by settingsViewModel.preferences.collectAsStateWithLifecycle()
    val settingsUiState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val hasAppUpdate = settingsUiState.appUpdateResult is com.mediaarchiver.engine.UpdateCheckResult.UpdateAvailable
    val captureState by captureViewModel.uiState.collectAsStateWithLifecycle()
    val playerState by playerViewModel.uiState.collectAsStateWithLifecycle()
    val runningCount by QueueRuntimeState.activeRunningCount.collectAsStateWithLifecycle()

    val appContext = LocalContext.current.applicationContext
    val repository = remember(appContext) { DownloadRepository(appContext) }
    val activeQueueCount by repository.activeQueueCount.collectAsStateWithLifecycle(initialValue = 0)

    VeloTheme(
        language = prefs.language,
        themeMode = prefs.themeMode
    ) {
        val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = navBackStackEntry?.destination
        val snackbarHostState = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()

        fun navigateTo(route: VeloRoute) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        val incomingUrl = sharedUrl.value
        LaunchedEffect(incomingUrl) {
            if (incomingUrl != null) {
                captureViewModel.onSharedUrlReceived(incomingUrl)
                sharedUrl.value = null
                navigateTo(VeloRoute.Capture)
            }
        }

        val useRail = widthSizeClass != WindowWidthSizeClass.Compact

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (!useRail) {
                            Column {
                                if (playerState.currentTask != null) {
                                    MiniPlayerBar(
                                        state = playerState,
                                        onTogglePlay = playerViewModel::togglePlayPause,
                                        onExpand = { playerViewModel.setExpanded(true) },
                                        onClose = playerViewModel::close
                                    )
                                }
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                ) {
                                    VeloTabs.forEach { tab ->
                                        val selected = currentDestination?.hasRoute(tab.route::class) == true
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { navigateTo(tab.route) },
                                            icon = {
                                                TabIconWithBadge(
                                                    tab = tab,
                                                    selected = selected,
                                                    queueCount = activeQueueCount,
                                                    hasAppUpdate = hasAppUpdate
                                                )
                                            },
                                            label = { Text(str(tab.labelRes)) },
                                            modifier = Modifier.testTag(tab.tag)
                                        )
                                    }
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useRail) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                header = {
                                    VeloLogo(
                                        size = 36.dp,
                                        isActiveDownloading = runningCount > 0,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    )
                                },
                                modifier = Modifier.fillMaxHeight()
                            ) {
                                VeloTabs.forEach { tab ->
                                    val selected = currentDestination?.hasRoute(tab.route::class) == true
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { navigateTo(tab.route) },
                                        icon = {
                                            TabIconWithBadge(
                                                tab = tab,
                                                selected = selected,
                                                queueCount = activeQueueCount,
                                                hasAppUpdate = hasAppUpdate
                                            )
                                        },
                                        label = { Text(str(tab.labelRes)) },
                                        modifier = Modifier.testTag(tab.tag)
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            Box(modifier = Modifier.weight(1f)) {
                                NavHost(
                                    navController = navController,
                                    startDestination = VeloRoute.Capture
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
                                            }
                                        )
                                    }
                                    composable<VeloRoute.Queue> {
                                        QueueScreen(viewModel = queueViewModel)
                                    }
                                    composable<VeloRoute.Library> {
                                        LibraryScreen(
                                            viewModel = libraryViewModel,
                                            onPlayTask = { task ->
                                                playerViewModel.playTask(task, expand = !task.isAudioOnly)
                                            },
                                            onShowMessage = { msg ->
                                                scope.launch { snackbarHostState.showSnackbar(msg) }
                                            }
                                        )
                                    }
                                    composable<VeloRoute.Settings> {
                                        SettingsScreen(
                                            viewModel = settingsViewModel,
                                            onShowMessage = { msg ->
                                                scope.launch { snackbarHostState.showSnackbar(msg) }
                                            }
                                        )
                                    }
                                }
                            }

                            if (useRail && playerState.currentTask != null) {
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

                FullPlayerOverlay(
                    state = playerState,
                    exoPlayer = playerViewModel.exoPlayer,
                    onTogglePlay = playerViewModel::togglePlayPause,
                    onSeek = playerViewModel::seekTo,
                    onCollapse = { playerViewModel.setExpanded(false) },
                    onClose = playerViewModel::close
                )
            }
        }
    }
}

@Composable
private fun TabIconWithBadge(
    tab: NavTab,
    selected: Boolean,
    queueCount: Int,
    hasAppUpdate: Boolean
) {
    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
    val label = str(tab.labelRes)
    if (tab.route is VeloRoute.Queue && queueCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Text(queueCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = label)
        }
    } else if (tab.route is VeloRoute.Settings && hasAppUpdate) {
        BadgedBox(
            badge = {
                Badge(containerColor = MaterialTheme.colorScheme.primary)
            }
        ) {
            Icon(imageVector = icon, contentDescription = label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = label)
    }
}
