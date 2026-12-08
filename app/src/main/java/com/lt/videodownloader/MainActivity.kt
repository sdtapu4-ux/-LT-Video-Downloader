package com.lt.videodownloader

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.lt.videodownloader.domain.model.SharedLinkState
import com.lt.videodownloader.media.VideoPlayerActivity
import com.lt.videodownloader.navigation.AppRoute
import com.lt.videodownloader.navigation.AppTab
import com.lt.videodownloader.navigation.toRoute
import com.lt.videodownloader.ui.completed.CompletedScreen
import com.lt.videodownloader.ui.completed.CompletedViewModel
import com.lt.videodownloader.ui.components.CinematicBackdrop
import com.lt.videodownloader.ui.components.LTBottomNavigationBar
import com.lt.videodownloader.ui.components.VideoAnalysisOverlay
import com.lt.videodownloader.ui.downloads.DownloadsScreen
import com.lt.videodownloader.ui.downloads.DownloadsViewModel
import com.lt.videodownloader.ui.home.HomeScreen
import com.lt.videodownloader.ui.home.HomeViewModel
import com.lt.videodownloader.ui.home.SharedLinkViewModel
import com.lt.videodownloader.ui.settings.SettingsScreen
import com.lt.videodownloader.ui.settings.SettingsViewModel
import com.lt.videodownloader.ui.splash.SplashScreen
import com.lt.videodownloader.ui.theme.LTVideoDownloaderTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val appContainer by lazy { (application as LTVideoDownloaderApp).container }

    private val sharedLinkViewModel: SharedLinkViewModel by viewModels {
        SharedLinkViewModel.Factory(appContainer)
    }
    private val homeViewModel: HomeViewModel by viewModels {
        HomeViewModel.Factory(appContainer)
    }
    private val downloadsViewModel: DownloadsViewModel by viewModels {
        DownloadsViewModel.Factory(appContainer)
    }
    private val completedViewModel: CompletedViewModel by viewModels {
        CompletedViewModel.Factory(appContainer)
    }
    private val settingsViewModel: SettingsViewModel by viewModels {
        SettingsViewModel.Factory(appContainer)
    }

    private var launchedViaShare by mutableStateOf(false)
    private var requestedNavTab by mutableStateOf<AppTab?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val settings by settingsViewModel.settings.collectAsStateWithLifecycle()

            LTVideoDownloaderTheme(themeMode = settings.themeMode) {
                var showSplash by rememberSaveable { mutableStateOf(true) }

                AnimatedContent(
                    targetState = showSplash,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "splash_to_main",
                ) { isSplash ->
                    if (isSplash) {
                        SplashScreen(
                            fastBypass = launchedViaShare,
                            reducedMotion = settings.reducedMotion,
                            onFinished = { showSplash = false },
                        )
                    } else {
                        MainAppShell(
                            homeViewModel = homeViewModel,
                            sharedLinkViewModel = sharedLinkViewModel,
                            downloadsViewModel = downloadsViewModel,
                            completedViewModel = completedViewModel,
                            settingsViewModel = settingsViewModel,
                            initialRequestedTab = requestedNavTab,
                            onConsumeRequestedTab = { requestedNavTab = null },
                            onOpenVideo = { uriString, localPath, title ->
                                val playable = appContainer.storageHelper.resolvePlayableUri(uriString, localPath)
                                startActivity(
                                    VideoPlayerActivity.createIntent(
                                        context = this@MainActivity,
                                        uri = playable.toString(),
                                        title = title,
                                    )
                                )
                            },
                            onShareVideo = { uriString, localPath, title ->
                                val shareIntent = appContainer.storageHelper.createShareVideoIntent(
                                    uriString = uriString,
                                    localFilePath = localPath,
                                    title = title,
                                )
                                startActivity(Intent.createChooser(shareIntent, "Share Video"))
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val navExtra = intent?.getStringExtra("navigate_tab")
        if (navExtra == "downloads") requestedNavTab = AppTab.DOWNLOADS
        if (navExtra == "completed") requestedNavTab = AppTab.COMPLETED

        val received = appContainer.sharedLinkReceiver.extractFromIntent(intent)
        if (received != null) {
            launchedViaShare = true
            sharedLinkViewModel.processSharedPayload(received.rawText)
        } else {
            sharedLinkViewModel.restorePendingShareIfNeeded()
        }
    }
}

@Composable
private fun MainAppShell(
    homeViewModel: HomeViewModel,
    sharedLinkViewModel: SharedLinkViewModel,
    downloadsViewModel: DownloadsViewModel,
    completedViewModel: CompletedViewModel,
    settingsViewModel: SettingsViewModel,
    initialRequestedTab: AppTab?,
    onConsumeRequestedTab: () -> Unit,
    onOpenVideo: (uriString: String, localPath: String?, title: String) -> Unit,
    onShareVideo: (uriString: String, localPath: String?, title: String) -> Unit,
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current

    val homeState by homeViewModel.uiState.collectAsStateWithLifecycle()
    val sharedLinkState by sharedLinkViewModel.state.collectAsStateWithLifecycle()
    val downloadsState by downloadsViewModel.uiState.collectAsStateWithLifecycle()
    val completedState by completedViewModel.uiState.collectAsStateWithLifecycle()
    val settings by settingsViewModel.settings.collectAsStateWithLifecycle()
    val storageStats by settingsViewModel.storageStats.collectAsStateWithLifecycle()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    val currentTab = when {
        currentDest?.hasRoute<AppRoute.Downloads>() == true -> AppTab.DOWNLOADS
        currentDest?.hasRoute<AppRoute.Completed>() == true -> AppTab.COMPLETED
        currentDest?.hasRoute<AppRoute.Settings>() == true -> AppTab.SETTINGS
        else -> AppTab.HOME
    }

    fun navigateToTab(tab: AppTab) {
        navController.navigate(tab.toRoute()) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        sharedLinkViewModel.startSelectedDownload(
            onStarted = { navigateToTab(AppTab.DOWNLOADS) },
        )
    }

    LaunchedEffect(initialRequestedTab) {
        if (initialRequestedTab != null) {
            navigateToTab(initialRequestedTab)
            onConsumeRequestedTab()
        }
    }

    LaunchedEffect(Unit) {
        sharedLinkViewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    CinematicBackdrop(
        enableLighting = settings.effectiveLightingEnabled,
        enableAnimation = settings.effectiveAnimationsEnabled,
    ) {
        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (sharedLinkState is SharedLinkState.Idle) {
                    LTBottomNavigationBar(
                        currentTab = currentTab,
                        activeDownloadCount = homeState.activeCount,
                        onSelectTab = ::navigateToTab,
                    )
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                NavHost(
                    navController = navController,
                    startDestination = AppRoute.Home,
                ) {
                    composable<AppRoute.Home> {
                        HomeScreen(
                            uiState = homeState,
                            settings = settings,
                            onManualLinkSubmit = { url ->
                                sharedLinkViewModel.processSharedPayload(url)
                            },
                            onOpenDownloadsTab = { navigateToTab(AppTab.DOWNLOADS) },
                            onOpenCompletedTab = { navigateToTab(AppTab.COMPLETED) },
                            onPlayVideo = { video ->
                                onOpenVideo(video.localFileUri, video.localFilePath, video.title)
                            },
                        )
                    }

                    composable<AppRoute.Downloads> {
                        DownloadsScreen(
                            uiState = downloadsState,
                            settings = settings,
                            onSelectTab = downloadsViewModel::selectTab,
                            onPause = downloadsViewModel::pause,
                            onResume = downloadsViewModel::resume,
                            onCancel = downloadsViewModel::cancel,
                            onRetry = downloadsViewModel::retry,
                            onDelete = downloadsViewModel::delete,
                            onOpen = { entity ->
                                val uri = entity.localFileUri ?: return@DownloadsScreen
                                onOpenVideo(uri, entity.localFilePath, entity.title)
                            },
                            onShare = { entity ->
                                val uri = entity.localFileUri ?: return@DownloadsScreen
                                onShareVideo(uri, entity.localFilePath, entity.title)
                            },
                            onPauseAll = downloadsViewModel::pauseAll,
                            onResumeAll = downloadsViewModel::resumeAll,
                        )
                    }

                    composable<AppRoute.Completed> {
                        CompletedScreen(
                            uiState = completedState,
                            settings = settings,
                            onSelectSort = completedViewModel::setSortOption,
                            onSearchQueryChange = completedViewModel::setSearchQuery,
                            onOpenVideo = { video ->
                                onOpenVideo(video.localFileUri, video.localFilePath, video.title)
                            },
                            onShareVideo = { video ->
                                onShareVideo(video.localFileUri, video.localFilePath, video.title)
                            },
                            onDeleteVideo = { video ->
                                completedViewModel.deleteVideo(video)
                                scope.launch {
                                    snackbarHostState.showSnackbar("Deleted ${video.fileName}")
                                }
                            },
                        )
                    }

                    composable<AppRoute.Settings> {
                        LaunchedEffect(Unit) {
                            settingsViewModel.refreshStorageStats()
                        }
                        SettingsScreen(
                            settings = settings,
                            storageStats = storageStats,
                            viewModel = settingsViewModel,
                            onManageFiles = { navigateToTab(AppTab.COMPLETED) },
                            onShowMessage = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            },
                        )
                    }
                }

                VideoAnalysisOverlay(
                    state = sharedLinkState,
                    enable3D = settings.effective3DEnabled,
                    onSelectQuality = sharedLinkViewModel::selectQuality,
                    onDownloadClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            settings.notificationsEnabled &&
                            ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS,
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            sharedLinkViewModel.startSelectedDownload(
                                onStarted = { navigateToTab(AppTab.DOWNLOADS) },
                            )
                        }
                    },
                    onDismiss = sharedLinkViewModel::dismissAnalysis,
                )
            }
        }
    }
}
