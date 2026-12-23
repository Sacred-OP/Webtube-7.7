package com.example

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.AutoUpdateDialogState
import com.example.model.ScreenDestination
import com.example.model.WebPortal
import com.example.ui.components.AdvancedControlsSheet
import com.example.ui.components.AppOutdatedDialog
import com.example.ui.components.FloatingDownloaderWindow
import com.example.ui.components.FloatingSettingsMenu
import com.example.ui.components.StatusToastBanner
import com.example.ui.screens.AppSelectorScreen
import com.example.ui.screens.AutoUpdateStatusDialog
import com.example.ui.screens.DeviceLockScreen
import com.example.ui.screens.WebPortalViewScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.util.AppExpiryHelper
import com.example.util.DeviceApprovalManager
import com.example.util.DeviceApprovalState
import com.example.util.FirstLaunchDriveReporter
import com.example.util.NativeLogFilter
import com.example.viewmodel.TubeDeckViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    init {
        NativeLogFilter.install()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        NativeLogFilter.install()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch {
            FirstLaunchDriveReporter.reportIfNeeded(applicationContext)
        }
        setContent {
            TubeDeckApp()
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (com.example.service.BackgroundMediaService.isMediaKeyCode(event.keyCode) &&
            com.example.service.BackgroundMediaService.hasActiveController()
        ) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                com.example.service.BackgroundMediaService.handleMediaKeyEvent(this, event)
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}

@Composable
fun TubeDeckApp(
    viewModel: TubeDeckViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity
    val coroutineScope = rememberCoroutineScope()
    val lockEnabled = remember(context) { DeviceApprovalManager.isLockEnabled(context) }
    var approvalState by remember {
        mutableStateOf<DeviceApprovalState>(
            if (lockEnabled) {
                val code = DeviceApprovalManager.getDeviceCode(context)
                if (DeviceApprovalManager.isCachedApproved(context, code)) {
                    DeviceApprovalState.Approved(code)
                } else {
                    DeviceApprovalState.Checking
                }
            } else {
                DeviceApprovalState.Approved(DeviceApprovalManager.getDeviceCode(context))
            }
        )
    }
    var hasAppliedInitialOrientation by remember { mutableStateOf(false) }
    var isAppOutdated by remember { mutableStateOf(AppExpiryHelper.isAppExpired()) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isAppOutdated = AppExpiryHelper.isAppExpired()
            } else if (event == Lifecycle.Event.ON_PAUSE) {
                viewModel.captureActiveAccountSession()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(lockEnabled) {
        if (lockEnabled) {
            approvalState = DeviceApprovalManager.verifyApproval(context)
        }
    }

    // Handle launcher shortcut clicks or external view intents
    LaunchedEffect(activity?.intent) {
        val intent = activity?.intent
        if (intent != null) {
            viewModel.handleLaunchIntent(intent)
        }
    }

    // Only request Activity orientation change when Landscape Mode is active or explicitly toggled
    LaunchedEffect(uiState.isLandscapeMode) {
        if (!hasAppliedInitialOrientation && !uiState.isLandscapeMode) {
            hasAppliedInitialOrientation = true
            return@LaunchedEffect
        }
        hasAppliedInitialOrientation = true
        try {
            activity?.requestedOrientation = if (uiState.isLandscapeMode) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_FULL_USER
            }
        } catch (_: Throwable) {
        }
    }

    val activeDestination = uiState.currentDestination
    val sessionToken by com.example.service.BackgroundMediaService.mediaSessionTokenFlow.collectAsStateWithLifecycle()

    DisposableEffect(activity, sessionToken, activeDestination) {
        if (activity != null) {
            activity.mediaController = if (activeDestination is ScreenDestination.WebPortalScreen && sessionToken != null) {
                try {
                    android.media.session.MediaController(activity, sessionToken!!)
                } catch (_: Throwable) {
                    null
                }
            } else {
                null
            }
        }
        onDispose {
            if (activity != null && activeDestination !is ScreenDestination.WebPortalScreen) {
                activity.mediaController = null
            }
        }
    }
    val isActivePortalLoading = when (activeDestination) {
        is ScreenDestination.AppSelector -> false
        is ScreenDestination.WebPortalScreen -> when (activeDestination.portal) {
            WebPortal.YOUTUBE_MOBILE -> uiState.youtubeWebState.isLoading
            WebPortal.YOUTUBE_STUDIO -> uiState.studioWebState.isLoading
            WebPortal.ANIMESALT -> uiState.animeSaltWebState.isLoading
            WebPortal.GAMESNACKS -> uiState.gameSnacksWebState.isLoading
            WebPortal.YOUTUBE_MUSIC -> uiState.youtubeMusicWebState.isLoading
        }
    }

    val isCurrentPagePinned = when (activeDestination) {
        is ScreenDestination.AppSelector -> false
        is ScreenDestination.WebPortalScreen -> {
            val activeUrl = when (activeDestination.portal) {
                WebPortal.YOUTUBE_MOBILE -> uiState.youtubeWebState.currentUrl
                WebPortal.YOUTUBE_STUDIO -> uiState.studioWebState.currentUrl
                WebPortal.ANIMESALT -> uiState.animeSaltWebState.currentUrl
                WebPortal.GAMESNACKS -> uiState.gameSnacksWebState.currentUrl
                WebPortal.YOUTUBE_MUSIC -> uiState.youtubeMusicWebState.currentUrl
            }.ifBlank { activeDestination.portal.baseUrl }
            uiState.pinnedPages.any { it.url == activeUrl }
        }
    }

    MyApplicationTheme(darkTheme = uiState.isDarkTheme) {
        Surface(modifier = Modifier.fillMaxSize()) {
            if (lockEnabled && approvalState !is DeviceApprovalState.Approved) {
                DeviceLockScreen(
                    state = approvalState,
                    onRetryCheck = {
                        approvalState = DeviceApprovalState.Checking
                        coroutineScope.launch {
                            approvalState = DeviceApprovalManager.verifyApproval(
                                context = context,
                                forceNetwork = true,
                                countAsAppOpen = false
                            )
                        }
                    }
                )
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                Crossfade(
                    targetState = activeDestination,
                    animationSpec = tween(durationMillis = 220),
                    label = "ScreenDestinationTransition"
                ) { destination ->
                    when (destination) {
                        is ScreenDestination.AppSelector -> {
                            AppSelectorScreen(
                                uiState = uiState,
                                onSelectPortal = { portal, customUrl ->
                                    viewModel.selectPortal(portal, customUrl)
                                },
                                onToggleSyncWebDark = { enabled ->
                                    viewModel.toggleSyncWebDarkTheme(enabled)
                                },
                                onToggleSmartStudioDesktop = { enabled ->
                                    viewModel.toggleSmartStudioDesktopMode(enabled)
                                },
                                onToggleLandscapeMode = { enabled ->
                                    viewModel.setLandscapeMode(enabled)
                                },
                                onRemovePinnedPage = { id ->
                                    viewModel.removePinnedPage(id)
                                },
                                onClearWebCache = {
                                    viewModel.clearWebCacheAndReset()
                                },
                                onAddShortcutToHome = { portal ->
                                    com.example.util.ShortcutHelper.addShortcutToHome(context, portal) { message ->
                                        viewModel.showDownloadStatusMessage(message)
                                    }
                                },
                                onAutoUpdateCheck = {
                                    viewModel.startAutoUpdateCheck(
                                        context.getString(R.string.check_for_update_url)
                                    )
                                },
                                onInstallDownloadedUpdate = {
                                    viewModel.triggerPendingApkInstall()
                                },
                                onRefreshInstallPermission = {
                                    viewModel.refreshInstallPermissionState()
                                },
                                onDismissAutoUpdateDialog = {
                                    viewModel.dismissAutoUpdateDialog()
                                },
                                onTogglePortalVisibility = { portal, visible ->
                                    viewModel.setPortalVisibility(portal, visible)
                                },
                                onResetAllPortalsVisible = {
                                    viewModel.resetAllPortalsVisible()
                                },
                                onAddAccountAndSignIn = { label ->
                                    viewModel.addAccount(label, openSignIn = true)
                                },
                                onSwitchAccount = { accountId ->
                                    viewModel.switchAccount(accountId)
                                },
                                onRenameAccount = { accountId, newLabel ->
                                    viewModel.renameAccount(accountId, newLabel)
                                },
                                onRemoveAccount = { accountId ->
                                    viewModel.removeAccount(accountId)
                                },
                                onEnterGuestMode = {
                                    viewModel.enterGuestMode()
                                },
                                onExitGuestMode = {
                                    viewModel.exitGuestMode()
                                },
                                onOpenGoogleSignIn = {
                                    viewModel.openGoogleSignIn(WebPortal.YOUTUBE_MOBILE)
                                },
                                onOpenGoogleAccountChooser = {
                                    viewModel.openGoogleAccountChooser(WebPortal.YOUTUBE_MOBILE)
                                }
                            )
                        }

                        is ScreenDestination.WebPortalScreen -> {
                            WebPortalViewScreen(
                                portal = destination.portal,
                                initialUrl = destination.initialUrl,
                                uiState = uiState,
                                onReturnToSelector = { viewModel.returnToAppSelector() },
                                onReload = { viewModel.triggerReload() },
                                onConsumePendingNavigation = { portal ->
                                    viewModel.consumePendingNavigation(portal)
                                },
                                onWebProgressUpdate = { url, title, isLoading, progress, canGoBack, canGoForward ->
                                    viewModel.updateWebPageProgress(
                                        portal = destination.portal,
                                        url = url,
                                        title = title,
                                        isLoading = isLoading,
                                        progress = progress,
                                        canGoBack = canGoBack,
                                        canGoForward = canGoForward
                                    )
                                },
                                onVideoUrlDetected = { videoUrl ->
                                    viewModel.onVideoUrlDetected(destination.portal, videoUrl)
                                },
                                onDownloadStatus = { message ->
                                    viewModel.showDownloadStatusMessage(message)
                                },
                                onWebError = { message ->
                                    viewModel.onWebPageError(destination.portal, message)
                                },
                                onEndOfVideoReached = {
                                    viewModel.onEndOfVideoSleepTriggered()
                                },
                                onToggleLandscapeGesture = {
                                    viewModel.toggleLandscapeMode()
                                },
                                onCaptureAccountSession = {
                                    viewModel.captureActiveAccountSession()
                                }
                            )
                        }
                    }
                }

                // Floating SnapYT Downloader Window overlay
                AnimatedVisibility(
                    visible = uiState.isDownloaderWindowOpen,
                    enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.92f),
                    exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.92f)
                ) {
                    FloatingDownloaderWindow(
                        downloaderUrl = uiState.downloaderTargetUrl,
                        copiedVideoUrl = uiState.copiedVideoUrl,
                        onClose = { viewModel.closeDownloaderWindow() },
                        onDownloadStatus = { message ->
                            viewModel.showDownloadStatusMessage(message)
                        }
                    )
                }

                // Advanced Tools Sheet (all NouTube-inspired features; no Custom CSS Injector; PiP hidden on API < 26)
                if (uiState.isAdvancedSheetOpen) {
                    AdvancedControlsSheet(
                        uiState = uiState,
                        canEnterPipNow = activeDestination is ScreenDestination.WebPortalScreen &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O,
                        onDismiss = { viewModel.closeAdvancedSheet() },
                        onToggleHideShorts = { viewModel.setHideShorts(it) },
                        onToggleHideComments = { viewModel.setHideComments(it) },
                        onToggleHideCommunityPosts = { viewModel.setHideCommunityPosts(it) },
                        onToggleSwipeGestures = { viewModel.setSwipeGesturesEnabled(it) },
                        onAudioBoostChange = { viewModel.setAudioBoostPercent(it) },
                        onPlaybackSpeedChange = { viewModel.setPlaybackSpeed(it) },
                        onSelectSleepTimer = { viewModel.selectSleepTimer(it) },
                        onRequestPip = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
                                try {
                                    val params = PictureInPictureParams.Builder()
                                        .setAspectRatio(Rational(16, 9))
                                        .build()
                                    activity.enterPictureInPictureMode(params)
                                } catch (_: Throwable) {
                                    viewModel.showDownloadStatusMessage("PiP is unavailable on this device")
                                }
                            }
                        },
                        onOpenPortal = { portal, url -> viewModel.selectPortal(portal, url) },
                        onToggleSponsorBlock = { viewModel.setSponsorBlockEnabled(it) },
                        onToggleSponsorCategory = { viewModel.toggleSponsorBlockCategory(it) },
                        onToggleRecordHistory = { viewModel.setRecordLocalHistory(it) },
                        onAddCurrentToWatchlist = { viewModel.addCurrentVideoToWatchlist() },
                        onRemoveWatchlistItem = { viewModel.removeWatchlistItem(it) },
                        onRemoveHistoryItem = { viewModel.removeHistoryItem(it) },
                        onClearHistory = { viewModel.clearWatchHistory() },
                        onAddRssChannel = { viewModel.addRssChannel(it) },
                        onRemoveRssChannel = { viewModel.removeRssChannel(it) },
                        onRefreshRss = { viewModel.refreshRssFeeds() },
                        onAddBlockedChannel = { viewModel.addBlockedChannel(it) },
                        onRemoveBlockedChannel = { viewModel.removeBlockedChannel(it) },
                        onMoveToolbarAction = { action, delta -> viewModel.moveToolbarAction(action, delta) },
                        onResetToolbarOrder = { viewModel.resetToolbarOrder() },
                        onOpenDownloader = { viewModel.copyVideoLinkAndOpenDownloader() },
                        onBurnJunks = { viewModel.clearWebCacheAndReset() }
                    )
                }

                // Single persistent relocatable & hideable side-bar Floating Settings Button across the app
                val activePortal = (activeDestination as? ScreenDestination.WebPortalScreen)?.portal
                val isUsingStreamingWeb = activePortal == WebPortal.YOUTUBE_MOBILE ||
                    activePortal == WebPortal.ANIMESALT ||
                    activePortal == WebPortal.YOUTUBE_MUSIC
                FloatingSettingsMenu(
                    isDarkTheme = uiState.isDarkTheme,
                    isAdBlockEnabled = uiState.isAdBlockEnabled,
                    isBackgroundPlayEnabled = uiState.isBackgroundPlayEnabled,
                    isLandscapeMode = uiState.isLandscapeMode,
                    isLoading = isActivePortalLoading,
                    onToggleTheme = { viewModel.toggleTheme() },
                    onToggleAdBlock = { viewModel.toggleAdBlock() },
                    onToggleBackgroundPlay = { viewModel.toggleBackgroundPlay() },
                    onToggleLandscapeMode = { viewModel.toggleLandscapeMode() },
                    onCopyVideoAndOpenDownloader = { viewModel.copyVideoLinkAndOpenDownloader() },
                    onReload = { viewModel.triggerReload() },
                    showYouTubeWebControls = isUsingStreamingWeb,
                    isCurrentPagePinned = isCurrentPagePinned,
                    toolbarOrder = uiState.toolbarOrder,
                    onOpenAdvancedTools = { viewModel.openAdvancedSheet() },
                    onTogglePinCurrentPage = if (activeDestination is ScreenDestination.WebPortalScreen) {
                        { viewModel.togglePinCurrentPage() }
                    } else {
                        null
                    },
                    onReturnToSelector = if (activeDestination is ScreenDestination.WebPortalScreen) {
                        { viewModel.returnToAppSelector() }
                    } else {
                        null
                    }
                )

                StatusToastBanner(
                    message = uiState.statusBannerMessage,
                    onDismiss = { viewModel.dismissStatusBanner() },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(bottom = 28.dp)
                )
            }
            }

            if (isAppOutdated) {
                if (uiState.autoUpdateDialogState != AutoUpdateDialogState.Hidden) {
                    AutoUpdateStatusDialog(
                        dialogState = uiState.autoUpdateDialogState,
                        onDismiss = { viewModel.dismissAutoUpdateDialog() },
                        onRetry = {
                            viewModel.startAutoUpdateCheck(
                                context.getString(R.string.check_for_update_url)
                            )
                        },
                        onInstallUpdate = {
                            viewModel.triggerPendingApkInstall()
                        }
                    )
                } else {
                    AppOutdatedDialog(
                        onUpdateClick = {
                            viewModel.startAutoUpdateCheck(
                                context.getString(R.string.check_for_update_url)
                            )
                        }
                    )
                }
            }
        }
    }
}
