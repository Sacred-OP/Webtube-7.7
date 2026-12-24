package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Message
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.toColorInt
import com.example.R
import com.example.model.PortalWebState
import com.example.model.TubeDeckUiState
import com.example.model.WebPortal
import com.example.service.BackgroundMediaService
import com.example.ui.theme.SafeOutlinedButton
import com.example.ui.theme.SafePrimaryButton
import com.example.util.DownloadSource
import com.example.util.ImmersiveModeHelper
import com.example.util.NetworkUtils
import androidx.compose.ui.input.pointer.pointerInput
import com.example.util.SponsorBlockHelper
import com.example.util.WebCacheCleaner
import com.example.util.WebDownloadHelper
import com.example.util.YouTubeAdBlockHelper
import com.example.util.YouTubeExtrasHelper
import kotlinx.coroutines.delay
import org.json.JSONObject

const val STUDIO_WEB_SCALE_PERCENT = 50

private const val MOBILE_CHROME_UA =
    "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

private const val DESKTOP_CHROME_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

/**
 * Custom WebView that keeps reporting VISIBLE window, view, & focus state to Chromium when
 * Screen-Off / Background Media Play is enabled so HTML5 video/audio streams
 * continue playing when the screen is turned off or the app is backgrounded.
 */
class BackgroundPlayWebView(context: Context) : WebView(context) {
    var allowScreenOffMediaPlay: Boolean = true

    init {
        setLayerType(View.LAYER_TYPE_HARDWARE, null)
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        if (allowScreenOffMediaPlay && visibility != View.VISIBLE) {
            super.onWindowVisibilityChanged(View.VISIBLE)
            resumeTimers()
        } else {
            super.onWindowVisibilityChanged(visibility)
        }
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        if (allowScreenOffMediaPlay && visibility != View.VISIBLE) {
            super.onVisibilityChanged(changedView, View.VISIBLE)
        } else {
            super.onVisibilityChanged(changedView, visibility)
        }
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        if (allowScreenOffMediaPlay && !hasWindowFocus) {
            super.onWindowFocusChanged(true)
        } else {
            super.onWindowFocusChanged(hasWindowFocus)
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebPortalViewScreen(
    portal: WebPortal,
    initialUrl: String,
    uiState: TubeDeckUiState,
    onReturnToSelector: () -> Unit,
    onReload: () -> Unit,
    onConsumePendingNavigation: (WebPortal) -> Unit,
    onWebProgressUpdate: (
        url: String?,
        title: String?,
        isLoading: Boolean,
        progress: Int,
        canGoBack: Boolean,
        canGoForward: Boolean
    ) -> Unit,
    onWebError: (String) -> Unit,
    modifier: Modifier = Modifier,
    onVideoUrlDetected: (String) -> Unit = {},
    onDownloadStatus: (String) -> Unit = {},
    onEndOfVideoReached: () -> Unit = {},
    onToggleLandscapeGesture: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val portalState: PortalWebState = when (portal) {
        WebPortal.YOUTUBE_MOBILE -> uiState.youtubeWebState
        WebPortal.YOUTUBE_STUDIO -> uiState.studioWebState
        WebPortal.ANIMESALT -> uiState.animeSaltWebState
        WebPortal.GAMESNACKS -> uiState.gameSnacksWebState
        WebPortal.YOUTUBE_MUSIC -> uiState.youtubeMusicWebState
    }

    var webViewRef by remember(portal) { mutableStateOf<BackgroundPlayWebView?>(null) }
    var customFullscreenView by remember(portal) { mutableStateOf<View?>(null) }
    var customViewCallback by remember(portal) { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var fileUploadCallback by remember(portal) { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    var handledReloadTrigger by remember(portal) { mutableIntStateOf(portalState.reloadTrigger) }
    var handledClearCacheTrigger by remember(portal) { mutableIntStateOf(portalState.clearCacheTrigger) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val callback = fileUploadCallback
        fileUploadCallback = null
        if (uri != null) {
            callback?.onReceiveValue(arrayOf(uri))
        } else {
            callback?.onReceiveValue(null)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && portal == WebPortal.YOUTUBE_MOBILE) {
            BackgroundMediaService.syncServiceState(
                context = context,
                enable = true,
                title = portalState.pageTitle.ifBlank { portal.title }
            )
        }
    }

    LaunchedEffect(portal) {
        if (portal == WebPortal.YOUTUBE_MOBILE && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasNotifPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasNotifPerm) {
                try {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } catch (_: Throwable) {
                }
            }
        }
    }

    val currentIsDark by rememberUpdatedState(uiState.isDarkTheme)
    val currentIsAdBlock by rememberUpdatedState(uiState.isAdBlockEnabled)
    val currentIsBgPlay by rememberUpdatedState(uiState.isBackgroundPlayEnabled)
    val currentIsLandscape by rememberUpdatedState(uiState.isLandscapeMode)
    val currentSyncWebDark by rememberUpdatedState(uiState.syncWebDarkTheme)
    val currentIsDesktopMode by rememberUpdatedState(portalState.isDesktopMode)
    val currentProgressCallback by rememberUpdatedState(onWebProgressUpdate)
    val currentVideoUrlCallback by rememberUpdatedState(onVideoUrlDetected)
    val currentErrorCallback by rememberUpdatedState(onWebError)
    val currentDownloadStatusCallback by rememberUpdatedState(onDownloadStatus)
    val currentAdvancedSettings by rememberUpdatedState(uiState.advancedSettings)
    val currentEndOfVideoCallback by rememberUpdatedState(onEndOfVideoReached)

    BackHandler(enabled = true) {
        if (customFullscreenView != null) {
            customViewCallback?.onCustomViewHidden()
            customFullscreenView = null
            customViewCallback = null
            (context as? android.app.Activity)?.requestedOrientation =
                if (currentIsLandscape) {
                    android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                } else {
                    android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_USER
                }
        } else {
            val view = webViewRef
            if (view != null && view.canGoBack()) {
                view.goBack()
            } else {
                onReturnToSelector()
            }
        }
    }

    // Respond only to new Reload / Retry button triggers from the ViewModel
    LaunchedEffect(portalState.reloadTrigger, webViewRef) {
        val view = webViewRef ?: return@LaunchedEffect
        if (portalState.reloadTrigger > handledReloadTrigger) {
            handledReloadTrigger = portalState.reloadTrigger
            if (!NetworkUtils.isInternetAvailable(context)) {
                currentErrorCallback(context.getString(R.string.status_offline_desc))
                return@LaunchedEffect
            }
            view.settings.userAgentString = if (portalState.isDesktopMode) {
                DESKTOP_CHROME_UA
            } else {
                MOBILE_CHROME_UA
            }
            view.setInitialScale(if (portal == WebPortal.YOUTUBE_STUDIO) STUDIO_WEB_SCALE_PERCENT else 0)
            syncYouTubeThemeCookie(currentIsDark, currentSyncWebDark)
            val targetReloadUrl = portalState.currentUrl
                .takeIf { it.startsWith("http") }
                ?: portal.baseUrl
            view.loadUrl(targetReloadUrl)
            applyDesktopModeOverrides(view, portalState.isDesktopMode, portal)
            applyLiveDomTheme(view, currentIsDark, currentSyncWebDark, portal)
            applyLiveAdBlocker(view, currentIsAdBlock)
            applyLiveBackgroundPlay(view, currentIsBgPlay)
        }
    }

    // Respond to Quick Theme Switch Button triggers in real time on the active WebView
    LaunchedEffect(portalState.themeSyncTrigger, uiState.isDarkTheme, uiState.syncWebDarkTheme, webViewRef) {
        webViewRef?.let { view ->
            syncYouTubeThemeCookie(uiState.isDarkTheme, uiState.syncWebDarkTheme)
            applyLiveDomTheme(view, uiState.isDarkTheme, uiState.syncWebDarkTheme, portal)
        }
    }

    // Respond to Remove Ads (Ad-Blocker) toggle in real time on the active WebView
    LaunchedEffect(portalState.adBlockSyncTrigger, uiState.isAdBlockEnabled, webViewRef) {
        webViewRef?.let { view ->
            applyLiveAdBlocker(view, uiState.isAdBlockEnabled)
        }
    }

    // Respond to Screen-Off Media Play toggle, Notification Panel Controls, and Bluetooth/Earphone MediaSession
    LaunchedEffect(portal, portalState.bgPlaySyncTrigger, uiState.isBackgroundPlayEnabled, webViewRef) {
        val isStreamingPortal = portal == WebPortal.YOUTUBE_MOBILE ||
            portal == WebPortal.ANIMESALT ||
            portal == WebPortal.YOUTUBE_MUSIC
        val shouldEnableMediaService = isStreamingPortal || uiState.isBackgroundPlayEnabled
        BackgroundMediaService.syncServiceState(
            context = context,
            enable = shouldEnableMediaService,
            title = portalState.pageTitle.ifBlank { portal.title },
            fallbackArtwork = portal.bannerRes
        )
        webViewRef?.let { view ->
            view.allowScreenOffMediaPlay = uiState.isBackgroundPlayEnabled
            if (uiState.isBackgroundPlayEnabled) {
                view.onResume()
                view.resumeTimers()
            }
            applyLiveBackgroundPlay(view, uiState.isBackgroundPlayEnabled)
        }
    }

    // Apply YouTube extra filters (Shorts/Comments/Posts/Blocklist/AudioBoost/Speed) live
    LaunchedEffect(uiState.extrasSyncTrigger, uiState.advancedSettings, portal, webViewRef) {
        val isYouTubeFamily = portal == WebPortal.YOUTUBE_MOBILE || portal == WebPortal.YOUTUBE_MUSIC
        if (isYouTubeFamily) {
            webViewRef?.evaluateJavascript(
                YouTubeExtrasHelper.buildExtrasScript(uiState.advancedSettings),
                null
            )
        }
    }

    // Fetch and inject SponsorBlock skip segments when active video changes
    val activeSponsorVideoId = remember(portal, portalState.currentUrl, portalState.lastDetectedVideoUrl) {
        if (portal == WebPortal.YOUTUBE_MOBILE || portal == WebPortal.YOUTUBE_MUSIC) {
            SponsorBlockHelper.extractYouTubeVideoId(portalState.currentUrl)
                ?: SponsorBlockHelper.extractYouTubeVideoId(portalState.lastDetectedVideoUrl)
        } else {
            null
        }
    }
    LaunchedEffect(
        activeSponsorVideoId,
        uiState.advancedSettings.sponsorBlockEnabled,
        uiState.advancedSettings.sponsorBlockCategories,
        webViewRef
    ) {
        val view = webViewRef ?: return@LaunchedEffect
        val isEnabled = uiState.advancedSettings.sponsorBlockEnabled
        if (!isEnabled || activeSponsorVideoId.isNullOrBlank()) {
            view.evaluateJavascript(
                SponsorBlockHelper.buildAutoSkipScript(activeSponsorVideoId, false, emptyList()),
                null
            )
            return@LaunchedEffect
        }
        val segments = SponsorBlockHelper.fetchSkipSegments(
            videoId = activeSponsorVideoId,
            categories = uiState.advancedSettings.sponsorBlockCategories
        )
        view.evaluateJavascript(
            SponsorBlockHelper.buildAutoSkipScript(activeSponsorVideoId, true, segments),
            null
        )
    }

    // Keep notification panel & MediaSession metadata title updated with the active media title
    LaunchedEffect(portal, portalState.pageTitle) {
        val isStreamingPortal = portal == WebPortal.YOUTUBE_MOBILE ||
            portal == WebPortal.ANIMESALT ||
            portal == WebPortal.YOUTUBE_MUSIC
        if (isStreamingPortal && portalState.pageTitle.isNotBlank()) {
            BackgroundMediaService.updateMediaPlaybackState(
                context = context,
                title = portalState.pageTitle
            )
        }
    }

    // Periodically probe the live playing video title, artwork, duration, position, & play/pause state
    LaunchedEffect(portal, webViewRef) {
        val view = webViewRef ?: return@LaunchedEffect
        val isStreamingPortal = portal == WebPortal.YOUTUBE_MOBILE ||
            portal == WebPortal.ANIMESALT ||
            portal == WebPortal.YOUTUBE_MUSIC
        if (!isStreamingPortal) return@LaunchedEffect
        while (true) {
            probeActivePlayingVideoUrl(
                webView = view,
                onDetectedVideoUrl = { detected ->
                    if (portal == WebPortal.YOUTUBE_MOBILE || portal == WebPortal.YOUTUBE_MUSIC) {
                        currentVideoUrlCallback(detected)
                    }
                },
                context = context,
                onVideoEnded = {
                    currentEndOfVideoCallback()
                }
            )
            delay(1000L)
        }
    }

    // Register direct WebView controller so Notification Panel & Bluetooth/Earphone buttons control active media
    DisposableEffect(webViewRef, portal) {
        val view = webViewRef
        if (view != null) {
            BackgroundMediaService.registerWebViewController { action ->
                view.post {
                    executeNotificationMediaControl(view, action, context)
                }
            }
            BackgroundMediaService.registerSeekController { positionMs ->
                view.post {
                    executeNotificationMediaSeek(view, positionMs)
                }
            }
        }
        onDispose {
            BackgroundMediaService.registerWebViewController(null)
            BackgroundMediaService.registerSeekController(null)
        }
    }

    // Respond to new deep cache clearing triggers ("Burn Junks")
    LaunchedEffect(portalState.clearCacheTrigger, webViewRef) {
        val view = webViewRef ?: return@LaunchedEffect
        if (portalState.clearCacheTrigger > handledClearCacheTrigger) {
            handledClearCacheTrigger = portalState.clearCacheTrigger
            WebCacheCleaner.clearActiveWebViewInstance(view)
            WebCacheCleaner.burnAllSiteCaches(context)
        }
    }

    // Respond to pending deep-link or Home navigation requests once webViewRef is ready
    LaunchedEffect(portalState.pendingNavigationUrl, webViewRef) {
        val targetUrl = portalState.pendingNavigationUrl
        val view = webViewRef
        if (!targetUrl.isNullOrBlank() && view != null) {
            if (view.url != targetUrl) {
                view.loadUrl(targetUrl)
            }
            onConsumePendingNavigation(portal)
        }
    }

    DisposableEffect(portal) {
        onDispose {
            fileUploadCallback?.onReceiveValue(null)
            fileUploadCallback = null
            webViewRef?.apply {
                allowScreenOffMediaPlay = false
                stopLoading()
                onPause()
            }
            BackgroundMediaService.syncServiceState(context, false)
        }
    }

    val localView = LocalView.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                if (customFullscreenView != null) Color.Black
                else MaterialTheme.colorScheme.background
            )
            .testTag("web_portal_screen")
    ) {
        val activity = context as? Activity
        val isInMultiWindow = ImmersiveModeHelper.isActivityInMultiWindow(activity)
        val isImmersiveFullscreen = ImmersiveModeHelper.shouldUseImmersiveFullscreen(
            hasCustomFullscreenView = customFullscreenView != null,
            isLandscapeModeSetting = uiState.isLandscapeMode,
            isLandscapeViewport = maxWidth > maxHeight,
            isHandheldHeight = maxHeight < 600.dp,
            isInMultiWindowMode = isInMultiWindow
        )

        DisposableEffect(activity, localView, isImmersiveFullscreen, uiState.isDarkTheme) {
            ImmersiveModeHelper.applyImmersiveSystemBars(
                activity = activity,
                anchorView = localView,
                enableImmersive = isImmersiveFullscreen,
                isDarkTheme = uiState.isDarkTheme
            )
            val focusListener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
                if (hasFocus && isImmersiveFullscreen) {
                    ImmersiveModeHelper.applyImmersiveSystemBars(
                        activity = activity,
                        anchorView = localView,
                        enableImmersive = true,
                        isDarkTheme = uiState.isDarkTheme
                    )
                }
            }
            if (isImmersiveFullscreen) {
                localView.viewTreeObserver.addOnWindowFocusChangeListener(focusListener)
            }
            onDispose {
                if (isImmersiveFullscreen) {
                    localView.viewTreeObserver.removeOnWindowFocusChangeListener(focusListener)
                    ImmersiveModeHelper.applyImmersiveSystemBars(
                        activity = activity,
                        anchorView = localView,
                        enableImmersive = false,
                        isDarkTheme = uiState.isDarkTheme
                    )
                }
            }
        }

        // Full-Screen WebView Container (No top toolbar or bottom bar)
        val webContainerModifier = if (isImmersiveFullscreen) {
            Modifier.fillMaxSize()
        } else {
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        }
        Box(modifier = webContainerModifier) {
            key(portal) {
                AndroidView(
                    factory = { ctx ->
                        BackgroundPlayWebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            allowScreenOffMediaPlay = currentIsBgPlay
                            syncYouTubeThemeCookie(currentIsDark, currentSyncWebDark)
                            configureAndroid7WebView(
                                webView = this,
                                portal = portal,
                                isDesktopMode = portalState.isDesktopMode,
                                getIsDesktopMode = { currentIsDesktopMode },
                                getIsDark = { currentIsDark },
                                getSyncWebDark = { currentSyncWebDark },
                                getIsAdBlockEnabled = { currentIsAdBlock },
                                getIsBackgroundPlayEnabled = { currentIsBgPlay },
                                getAdvancedSettings = { currentAdvancedSettings },
                                onProgressUpdate = { url, title, loading, progress, back, forward ->
                                    currentProgressCallback(url, title, loading, progress, back, forward)
                                    if (!url.isNullOrBlank() && (url.contains("/watch") || url.contains("/shorts/"))) {
                                        currentVideoUrlCallback(url)
                                    }
                                },
                                onDetectedVideoUrl = { detectedUrl ->
                                    currentVideoUrlCallback(detectedUrl)
                                },
                                onMainFrameError = { msg ->
                                    currentErrorCallback(msg)
                                },
                                onDownloadStatus = { msg ->
                                    currentDownloadStatusCallback(msg)
                                },
                                onEnterFullscreen = { view, callback ->
                                    customFullscreenView = view
                                    customViewCallback = callback
                                    val hostActivity = ctx as? Activity
                                    hostActivity?.requestedOrientation =
                                        android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                    ImmersiveModeHelper.applyImmersiveSystemBars(
                                        activity = hostActivity,
                                        anchorView = view,
                                        enableImmersive = true,
                                        isDarkTheme = currentIsDark
                                    )
                                },
                                onExitFullscreen = {
                                    customFullscreenView = null
                                    customViewCallback = null
                                    val hostActivity = ctx as? Activity
                                    hostActivity?.requestedOrientation =
                                        if (currentIsLandscape) {
                                            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                        } else {
                                            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_USER
                                        }
                                    if (!currentIsLandscape) {
                                        ImmersiveModeHelper.applyImmersiveSystemBars(
                                            activity = hostActivity,
                                            anchorView = localView,
                                            enableImmersive = false,
                                            isDarkTheme = currentIsDark
                                        )
                                    }
                                },
                                onLaunchFilePicker = { callback ->
                                    fileUploadCallback?.onReceiveValue(null)
                                    fileUploadCallback = callback
                                    try {
                                        filePickerLauncher.launch("*/*")
                                    } catch (_: Exception) {
                                        fileUploadCallback = null
                                        callback.onReceiveValue(null)
                                    }
                                }
                            )
                            val startUrl = initialUrl.ifBlank { portal.baseUrl }
                            loadUrl(startUrl)
                            webViewRef = this
                        }
                    },
                    update = { view ->
                        view.allowScreenOffMediaPlay = currentIsBgPlay
                        if (webViewRef !== view) {
                            webViewRef = view
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("portal_webview")
                )
            }

            // Thin edge loading progress line at the very top of the WebView
            AnimatedVisibility(
                visible = portalState.isLoading,
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                LinearProgressIndicator(
                    progress = { (portalState.progress.coerceIn(5, 100)) / 100f },
                    color = when (portal) {
                        WebPortal.YOUTUBE_MOBILE -> MaterialTheme.colorScheme.primary
                        WebPortal.YOUTUBE_STUDIO -> MaterialTheme.colorScheme.secondary
                        WebPortal.ANIMESALT -> MaterialTheme.colorScheme.tertiary
                        WebPortal.GAMESNACKS -> Color(0xFF00B0FF)
                        WebPortal.YOUTUBE_MUSIC -> Color(0xFFFF1744)
                    },
                    trackColor = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .testTag("web_loading_indicator")
                )
            }

            // Optional vertical edge swipe strip for toggling fullscreen/landscape mode without blocking normal WebView scroll
            if (uiState.advancedSettings.swipeGesturesEnabled && onToggleLandscapeGesture != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(24.dp)
                        .height(220.dp)
                        .pointerInput(onToggleLandscapeGesture) {
                            var totalDrag = 0f
                            detectVerticalDragGestures(
                                onDragStart = { totalDrag = 0f },
                                onDragEnd = {
                                    if (kotlin.math.abs(totalDrag) > 120f) {
                                        onToggleLandscapeGesture()
                                    }
                                    totalDrag = 0f
                                }
                            ) { _, dragAmount ->
                                totalDrag += dragAmount
                            }
                        }
                        .testTag("swipe_fullscreen_gesture_strip")
                )
            }

            // Full-Screen YOU ARE OFFLINE Overlay with Retry Button underneath
            if (portalState.hasError) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .testTag("offline_overlay_container")
                ) {
                    WebErrorOverlay(
                        portal = portal,
                        errorMessage = portalState.errorMessage,
                        onRetryReload = onReload,
                        onBackToSelector = onReturnToSelector
                    )
                }
            }
        }

        // Fullscreen HTML5 Video Container (edge-to-edge centered, system bars hidden)
        customFullscreenView?.let { videoView ->
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        setLayerType(View.LAYER_TYPE_HARDWARE, null)
                        setBackgroundColor(android.graphics.Color.BLACK)
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        ImmersiveModeHelper.consumeFullscreenInsets(this)
                    }
                },
                update = { container ->
                    ImmersiveModeHelper.consumeFullscreenInsets(container)
                    ImmersiveModeHelper.consumeFullscreenInsets(videoView)
                    if (videoView.parent !== container) {
                        (videoView.parent as? ViewGroup)?.removeView(videoView)
                        container.removeAllViews()
                        container.addView(
                            videoView,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                Gravity.CENTER
                            )
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("fullscreen_video_container")
            )
        }
    }
}

@Composable
private fun WebErrorOverlay(
    portal: WebPortal,
    errorMessage: String?,
    onRetryReload: () -> Unit,
    onBackToSelector: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp)
            .testTag("web_error_card")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.WifiOff,
                contentDescription = stringResource(R.string.status_offline_title),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.status_offline_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("you_are_offline_text")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = errorMessage ?: stringResource(R.string.status_offline_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(22.dp))
            SafePrimaryButton(
                onClick = onRetryReload,
                shape = RoundedCornerShape(14.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color.White,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 50.dp)
                    .testTag("error_reload_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = stringResource(R.string.retry_button_label),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.retry_button_label),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            SafeOutlinedButton(
                onClick = onBackToSelector,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
            ) {
                Text(
                    text = stringResource(R.string.back_to_hub_label),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

private fun syncYouTubeThemeCookie(isDark: Boolean, syncEnabled: Boolean) {
    if (!syncEnabled) return
    try {
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        val prefValue = if (isDark) "PREF=f6=400&hl=en; domain=.youtube.com; path=/"
        else "PREF=f6=80000&hl=en; domain=.youtube.com; path=/"
        cookieManager.setCookie("https://m.youtube.com", prefValue)
        cookieManager.setCookie("https://studio.youtube.com", prefValue)
        cookieManager.setCookie("https://www.youtube.com", prefValue)
        cookieManager.flush()
    } catch (_: Throwable) {
    }
}

private fun isAdResourceUrl(uri: Uri): Boolean {
    return YouTubeAdBlockHelper.isAdResourceUrl(uri)
}

@SuppressLint("SetJavaScriptEnabled")
private fun configureAndroid7WebView(
    webView: BackgroundPlayWebView,
    portal: WebPortal,
    isDesktopMode: Boolean,
    getIsDesktopMode: () -> Boolean,
    getIsDark: () -> Boolean,
    getSyncWebDark: () -> Boolean,
    getIsAdBlockEnabled: () -> Boolean,
    getIsBackgroundPlayEnabled: () -> Boolean,
    getAdvancedSettings: () -> com.example.model.AdvancedPlayerSettings = { com.example.model.AdvancedPlayerSettings() },
    onProgressUpdate: (
        url: String?,
        title: String?,
        isLoading: Boolean,
        progress: Int,
        canGoBack: Boolean,
        canGoForward: Boolean
    ) -> Unit,
    onDetectedVideoUrl: (String) -> Unit,
    onMainFrameError: (String) -> Unit,
    onDownloadStatus: (String) -> Unit,
    onEnterFullscreen: (View, WebChromeClient.CustomViewCallback) -> Unit,
    onExitFullscreen: () -> Unit,
    onLaunchFilePicker: (ValueCallback<Array<Uri>>) -> Unit
) {
    val downloadSource = when (portal) {
        WebPortal.YOUTUBE_STUDIO -> DownloadSource.YT_STUDIO
        WebPortal.YOUTUBE_MOBILE, WebPortal.YOUTUBE_MUSIC -> DownloadSource.YOUTUBE_MOBILE
        WebPortal.ANIMESALT -> DownloadSource.ANIMESALT
        WebPortal.GAMESNACKS -> DownloadSource.GAMESNACKS
    }

    try {
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)
    } catch (_: Throwable) {
    }

    webView.settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        databaseEnabled = true
        mediaPlaybackRequiresUserGesture = false
        loadsImagesAutomatically = true
        javaScriptCanOpenWindowsAutomatically = true
        setSupportMultipleWindows(true)
        allowFileAccess = true
        allowContentAccess = true
        setSupportZoom(true)
        builtInZoomControls = true
        displayZoomControls = false
        useWideViewPort = true
        loadWithOverviewMode = true
        cacheMode = WebSettings.LOAD_DEFAULT
        mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        userAgentString = if (isDesktopMode) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
    }
    webView.setBackgroundColor("#0F0F0F".toColorInt())
    webView.setInitialScale(if (portal == WebPortal.YOUTUBE_STUDIO) STUDIO_WEB_SCALE_PERCENT else 0)

    WebDownloadHelper.attachDownloadSupport(
        webView = webView,
        source = downloadSource,
        onStatusMessage = onDownloadStatus
    )

    webView.webViewClient = object : WebViewClient() {
        override fun shouldInterceptRequest(
            view: WebView?,
            request: WebResourceRequest?
        ): WebResourceResponse? {
            if (getIsAdBlockEnabled() && request != null && !request.isForMainFrame) {
                val uri = request.url
                if (uri != null && isAdResourceUrl(uri)) {
                    return YouTubeAdBlockHelper.emptyNoContentResponse()
                }
            }
            return super.shouldInterceptRequest(view, request)
        }

        override fun shouldOverrideUrlLoading(
            view: WebView?,
            request: WebResourceRequest?
        ): Boolean {
            val uri = request?.url ?: return false
            val scheme = uri.scheme?.lowercase() ?: return false
            val host = uri.host?.lowercase().orEmpty()
            val isMainFrame = request.isForMainFrame

            // Always allow internal browser schemes used by embedded iframe video players
            if (scheme == "about" || scheme == "blob" || scheme == "data" || scheme == "javascript") {
                return false
            }

            if (getIsAdBlockEnabled() && YouTubeAdBlockHelper.isAdResourceUrl(uri)) {
                return true
            }

            // Prevent Play Store app-install redirects when opening YouTube Studio in web mode
            if (host == "play.google.com" || scheme == "market") {
                if (portal == WebPortal.YOUTUBE_STUDIO) {
                    view?.loadUrl("https://studio.youtube.com/?app=desktop&persist_app=1")
                }
                return true
            }

            // Do not intercept subframe (iframe) video embeds as file downloads
            if (isMainFrame && view != null && WebDownloadHelper.isDirectDownloadOrStreamUrl(uri.toString())) {
                WebDownloadHelper.handleWebViewDownload(
                    webView = view,
                    url = uri.toString(),
                    userAgent = view.settings.userAgentString,
                    contentDisposition = null,
                    mimeType = null,
                    source = downloadSource,
                    onStatusMessage = onDownloadStatus
                )
                return true
            }

            if (scheme == "http" || scheme == "https") {
                if (isMainFrame && view != null && !NetworkUtils.isInternetAvailable(view.context)) {
                    onMainFrameError(view.context.getString(R.string.status_offline_desc))
                    return true
                }
                // On AnimeSalt streaming portal, prevent ad scripts inside embedded video players
                // from hijacking the main frame away from the streaming site while allowing all cross-origin iframe video player subframes (!isMainFrame).
                val isStreamingPortal = portal == WebPortal.ANIMESALT
                if (isStreamingPortal && isMainFrame && host.isNotBlank()) {
                    if (!host.contains("animesalt")) {
                        return true
                    }
                }
                return false
            }

            if (scheme == "intent") {
                return try {
                    val parsedIntent = Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
                    val fallbackUrl = parsedIntent.getStringExtra("browser_fallback_url")
                    if (!fallbackUrl.isNullOrBlank() && !fallbackUrl.contains("play.google.com")) {
                        if (portal != WebPortal.ANIMESALT || fallbackUrl.contains("animesalt", ignoreCase = true)) {
                            view?.loadUrl(fallbackUrl)
                        }
                    } else if (portal == WebPortal.YOUTUBE_STUDIO) {
                        view?.loadUrl("https://studio.youtube.com/?app=desktop&persist_app=1")
                    }
                    true
                } catch (_: Exception) {
                    true
                }
            }

            return true
        }

        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            super.onPageStarted(view, url, favicon)
            if (view != null) {
                if (!NetworkUtils.isInternetAvailable(view.context)) {
                    onMainFrameError(view.context.getString(R.string.status_offline_desc))
                    return
                }
                applyDesktopModeOverrides(view, getIsDesktopMode(), portal)
                applyLiveAdBlocker(view, getIsAdBlockEnabled())
                applyLiveBackgroundPlay(view, getIsBackgroundPlayEnabled())
                onProgressUpdate(
                    url,
                    view.title,
                    true,
                    15,
                    view.canGoBack(),
                    view.canGoForward()
                )
            }
        }

        override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
            super.doUpdateVisitedHistory(view, url, isReload)
            if (view != null) {
                if (!NetworkUtils.isInternetAvailable(view.context)) {
                    onMainFrameError(view.context.getString(R.string.status_offline_desc))
                    return
                }
                applyDesktopModeOverrides(view, getIsDesktopMode(), portal)
                applyLiveDomTheme(view, getIsDark(), getSyncWebDark(), portal)
                applyLiveAdBlocker(view, getIsAdBlockEnabled())
                applyLiveBackgroundPlay(view, getIsBackgroundPlayEnabled())
                WebDownloadHelper.injectDomDownloadInterceptor(view)
                probeActivePlayingVideoUrl(view, onDetectedVideoUrl)
                onProgressUpdate(
                    url ?: view.url,
                    view.title,
                    view.progress < 100,
                    view.progress.coerceIn(10, 100),
                    view.canGoBack(),
                    view.canGoForward()
                )
            }
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            super.onPageFinished(view, url)
            if (view != null) {
                val pageTitle = view.title.orEmpty()
                if (!NetworkUtils.isInternetAvailable(view.context) ||
                    pageTitle.contains("Webpage not available", ignoreCase = true)
                ) {
                    onMainFrameError(view.context.getString(R.string.status_offline_desc))
                    return
                }
                applyDesktopModeOverrides(view, getIsDesktopMode(), portal)
                applyLiveDomTheme(view, getIsDark(), getSyncWebDark(), portal)
                applyLiveAdBlocker(view, getIsAdBlockEnabled())
                applyLiveBackgroundPlay(view, getIsBackgroundPlayEnabled())
                if (portal == WebPortal.YOUTUBE_MOBILE || portal == WebPortal.YOUTUBE_MUSIC) {
                    view.evaluateJavascript(YouTubeExtrasHelper.buildExtrasScript(getAdvancedSettings()), null)
                }
                WebDownloadHelper.injectDomDownloadInterceptor(view)
                probeActivePlayingVideoUrl(view, onDetectedVideoUrl)
                onProgressUpdate(
                    url,
                    view.title,
                    false,
                    100,
                    view.canGoBack(),
                    view.canGoForward()
                )
            }
        }

        override fun onReceivedError(
            view: WebView?,
            request: WebResourceRequest?,
            error: WebResourceError?
        ) {
            super.onReceivedError(view, request, error)
            val isOffline = view != null && !NetworkUtils.isInternetAvailable(view.context)
            val desc = error?.description?.toString().orEmpty()
            val errorCode = error?.errorCode ?: 0
            val isNetworkFailure = isOffline ||
                errorCode == ERROR_HOST_LOOKUP ||
                errorCode == ERROR_CONNECT ||
                errorCode == ERROR_TIMEOUT ||
                errorCode == ERROR_IO ||
                desc.contains("ERR_INTERNET_DISCONNECTED", ignoreCase = true) ||
                desc.contains("ERR_NAME_NOT_RESOLVED", ignoreCase = true) ||
                desc.contains("ERR_ADDRESS_UNREACHABLE", ignoreCase = true) ||
                desc.contains("ERR_NETWORK_CHANGED", ignoreCase = true) ||
                desc.contains("ERR_CONNECTION_", ignoreCase = true)

            if ((request?.isForMainFrame == true || isOffline) && isNetworkFailure) {
                val fallbackMsg = view?.context?.getString(R.string.status_offline_desc)
                    ?: "Unable to reach this site without an internet connection. Check your Wi-Fi or mobile data and tap Retry."
                onMainFrameError(fallbackMsg)
            }
        }

        @RequiresApi(Build.VERSION_CODES.O)
        override fun onRenderProcessGone(
            view: WebView?,
            detail: RenderProcessGoneDetail?
        ): Boolean {
            view?.setLayerType(View.LAYER_TYPE_HARDWARE, null)
            view?.post {
                try {
                    view.reload()
                } catch (_: Throwable) {
                }
            }
            return true
        }
    }

    webView.webChromeClient = object : WebChromeClient() {
        override fun getDefaultVideoPoster(): Bitmap {
            return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        }

        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            super.onProgressChanged(view, newProgress)
            if (view != null) {
                if (newProgress >= 5 && getIsAdBlockEnabled()) {
                    applyLiveAdBlocker(view, true)
                }
                if (newProgress >= 30) {
                    applyDesktopModeOverrides(view, getIsDesktopMode(), portal)
                    applyLiveBackgroundPlay(view, getIsBackgroundPlayEnabled())
                }
                val loading = newProgress < 100
                onProgressUpdate(
                    view.url,
                    view.title,
                    loading,
                    newProgress,
                    view.canGoBack(),
                    view.canGoForward()
                )
            }
        }

        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
            if (view != null && callback != null) {
                onEnterFullscreen(view, callback)
            } else {
                super.onShowCustomView(view, callback)
            }
        }

        override fun onHideCustomView() {
            onExitFullscreen()
            super.onHideCustomView()
        }

        override fun onShowFileChooser(
            webView: WebView?,
            filePathCallback: ValueCallback<Array<Uri>>?,
            fileChooserParams: FileChooserParams?
        ): Boolean {
            if (filePathCallback == null) return false
            onLaunchFilePicker(filePathCallback)
            return true
        }

        override fun onCreateWindow(
            view: WebView?,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message?
        ): Boolean {
            val parent = view ?: return false
            return WebDownloadHelper.handleCreateWindowForDownload(
                parentWebView = parent,
                resultMsg = resultMsg,
                source = downloadSource,
                onStatusMessage = onDownloadStatus,
                onNavigateNormalUrl = { targetUrl ->
                    val targetHost = try {
                        Uri.parse(targetUrl).host?.lowercase().orEmpty()
                    } catch (_: Throwable) {
                        ""
                    }
                    // On streaming portals, ignore cross-domain popup ads triggered by clicking the video player
                    val allowPopup = when (portal) {
                        WebPortal.ANIMESALT -> targetHost.contains("animesalt")
                        else -> true
                    }
                    if (allowPopup) {
                        parent.loadUrl(targetUrl)
                    }
                }
            )
        }
    }
}

/**
 * Ensures YouTube Studio's Client Hints (`navigator.userAgentData`), 50% scale visibility,
 * and platform check recognize Desktop Mode on Android WebView and automatically bypasses
 * the mobile app promo link.
 */
private fun applyDesktopModeOverrides(
    webView: WebView,
    isDesktopMode: Boolean,
    portal: WebPortal
) {
    val isStudioPortal = portal == WebPortal.YOUTUBE_STUDIO
    val isEmbedVideoPortal = portal == WebPortal.ANIMESALT
    val isGameSnacksPortal = portal == WebPortal.GAMESNACKS
    val jsCode = """
        (function() {
            try {
                if ($isEmbedVideoPortal) {
                    var iframes = document.querySelectorAll('iframe');
                    for (var i = 0; i < iframes.length; i++) {
                        var ifr = iframes[i];
                        if (!ifr.getAttribute('allow')) {
                            ifr.setAttribute('allow', 'autoplay; fullscreen; encrypted-media; picture-in-picture');
                        }
                        if (!ifr.hasAttribute('allowfullscreen')) {
                            ifr.setAttribute('allowfullscreen', 'true');
                        }
                        ifr.style.visibility = 'visible';
                        ifr.style.opacity = '1';
                    }
                }
                if ($isGameSnacksPortal) {
                    // Ensure touch and viewport allow full HTML5 game canvas interaction
                    var vp = document.querySelector('meta[name="viewport"]');
                    if (vp) {
                        vp.setAttribute('content', 'width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no');
                    }
                }
                if ($isStudioPortal) {
                    var vp = document.querySelector('meta[name="viewport"]');
                    if (!vp && document.head) {
                        vp = document.createElement('meta');
                        vp.name = 'viewport';
                        document.head.appendChild(vp);
                    }
                    if (vp) {
                        var targetW = Math.max(Math.round((window.screen ? window.screen.width : 400) * 2), 960);
                        vp.setAttribute('content', 'width=' + targetW + ', initial-scale=0.5, minimum-scale=0.25, maximum-scale=5.0, user-scalable=yes');
                    }
                    if (document.documentElement) {
                        var currentScale = (window.visualViewport && window.visualViewport.scale) ? window.visualViewport.scale : 1.0;
                        if (currentScale > 0.75) {
                            document.documentElement.style.zoom = '0.5';
                        } else {
                            document.documentElement.style.zoom = '';
                        }
                    }
                }
                if ($isDesktopMode) {
                    Object.defineProperty(navigator, 'platform', {
                        get: function() { return 'Win32'; },
                        configurable: true
                    });
                    Object.defineProperty(navigator, 'userAgentData', {
                        get: function() {
                            return {
                                brands: [
                                    { brand: 'Chromium', version: '124' },
                                    { brand: 'Google Chrome', version: '124' },
                                    { brand: 'Not-A.Brand', version: '99' }
                                ],
                                mobile: false,
                                platform: 'Windows',
                                getHighEntropyValues: function() {
                                    return Promise.resolve({
                                        architecture: 'x86',
                                        bitness: '64',
                                        mobile: false,
                                        model: '',
                                        platform: 'Windows',
                                        platformVersion: '15.0.0',
                                        uaFullVersion: '124.0.0.0'
                                    });
                                }
                            };
                        },
                        configurable: true
                    });
                }
                var continueLink = document.querySelector('.continue-to-studio, a[href*="studio.youtube.com"]');
                if (continueLink && document.body && document.body.innerText.indexOf('Get the app') !== -1) {
                    continueLink.click();
                }
            } catch (e) {}
        })();
    """.trimIndent()
    webView.evaluateJavascript(jsCode, null)
}

private fun applyLiveDomTheme(
    webView: WebView,
    isDark: Boolean,
    syncEnabled: Boolean,
    portal: WebPortal = WebPortal.YOUTUBE_MOBILE
) {
    val isNonYouTube = portal == WebPortal.ANIMESALT || portal == WebPortal.GAMESNACKS
    if (isNonYouTube || !syncEnabled) {
        if (portal == WebPortal.ANIMESALT) {
            webView.setBackgroundColor("#0F0F0F".toColorInt())
        }
        val removeThemeOverrideJs = """
            (function() {
                var s = document.getElementById('webtube-theme-override');
                if (s && s.parentNode) s.parentNode.removeChild(s);
            })();
        """.trimIndent()
        webView.evaluateJavascript(removeThemeOverrideJs, null)
        return
    }
    val bgColor = if (isDark) "#0F0F0F".toColorInt() else "#FFFFFF".toColorInt()
    webView.setBackgroundColor(bgColor)

    val jsCode = if (isDark) {
        """
        (function() {
            try {
                document.cookie = "PREF=f6=400&hl=en; domain=.youtube.com; path=/; max-age=31536000";
                document.documentElement.setAttribute('dark', 'true');
                document.documentElement.setAttribute('darker-dark-theme', '');
                document.documentElement.style.colorScheme = 'dark';
                var ytd = document.querySelector('ytd-app');
                if (ytd) ytd.setAttribute('dark', '');
                var ytm = document.querySelector('ytm-app');
                if (ytm) ytm.setAttribute('dark', '');
                var ytcp = document.querySelector('ytcp-app');
                if (ytcp) ytcp.setAttribute('dark', '');
                var meta = document.querySelector('meta[name="color-scheme"]');
                if (!meta) {
                    meta = document.createElement('meta');
                    meta.name = 'color-scheme';
                    if (document.head) document.head.appendChild(meta);
                }
                if (meta) meta.content = 'dark';
                var style = document.getElementById('webtube-theme-override');
                if (!style) {
                    style = document.createElement('style');
                    style.id = 'webtube-theme-override';
                    if (document.head) document.head.appendChild(style);
                }
                if (style) {
                    style.textContent = `
                        html, ytm-app, ytd-app, ytcp-app {
                            --yt-spec-base-background: #0f0f0f !important;
                            --yt-spec-raised-background: #181818 !important;
                            --yt-spec-menu-background: #212121 !important;
                            --yt-spec-text-primary: #f1f1f1 !important;
                            --yt-spec-text-secondary: #aaaaaa !important;
                            --ytcp-brand-background-solid: #0f0f0f !important;
                            --ytcp-general-background-a: #181818 !important;
                            --ytcp-text-primary: #f1f1f1 !important;
                        }
                        html, body {
                            background-color: #0f0f0f !important;
                            color: #f1f1f1 !important;
                        }
                        #player-container-id, #player, #movie_player, .html5-video-player,
                        .html5-video-container, video.html5-main-video, video {
                            visibility: visible !important;
                            opacity: 1 !important;
                        }
                    `;
                }
            } catch (e) {}
        })();
        """.trimIndent()
    } else {
        """
        (function() {
            try {
                document.cookie = "PREF=f6=80000&hl=en; domain=.youtube.com; path=/; max-age=31536000";
                document.documentElement.removeAttribute('dark');
                document.documentElement.removeAttribute('darker-dark-theme');
                document.documentElement.style.colorScheme = 'light';
                var ytd = document.querySelector('ytd-app');
                if (ytd) ytd.removeAttribute('dark');
                var ytm = document.querySelector('ytm-app');
                if (ytm) ytm.removeAttribute('dark');
                var ytcp = document.querySelector('ytcp-app');
                if (ytcp) ytcp.removeAttribute('dark');
                var meta = document.querySelector('meta[name="color-scheme"]');
                if (meta) meta.content = 'light';
                var style = document.getElementById('webtube-theme-override');
                if (!style) {
                    style = document.createElement('style');
                    style.id = 'webtube-theme-override';
                    if (document.head) document.head.appendChild(style);
                }
                if (style) {
                    style.textContent = `
                        html, ytm-app, ytd-app, ytcp-app {
                            --yt-spec-base-background: #ffffff !important;
                            --yt-spec-raised-background: #f8f8f8 !important;
                            --yt-spec-menu-background: #ffffff !important;
                            --yt-spec-text-primary: #0f0f0f !important;
                            --yt-spec-text-secondary: #606060 !important;
                            --ytcp-brand-background-solid: #ffffff !important;
                            --ytcp-general-background-a: #f8f8f8 !important;
                            --ytcp-text-primary: #0f0f0f !important;
                        }
                        html, body {
                            background-color: #ffffff !important;
                            color: #0f0f0f !important;
                        }
                        #player-container-id, #player, #movie_player, .html5-video-player,
                        .html5-video-container, video.html5-main-video, video {
                            visibility: visible !important;
                            opacity: 1 !important;
                        }
                    `;
                }
            } catch (e) {}
        })();
        """.trimIndent()
    }

    webView.evaluateJavascript(jsCode, null)
}

/**
 * Injects or removes zero-flash CSS, YouTube JSON/fetch/XHR ad-payload strippers,
 * and MutationObserver-driven video ad skipping inside the WebView.
 */
private fun applyLiveAdBlocker(
    webView: WebView,
    enabled: Boolean
) {
    webView.evaluateJavascript(YouTubeAdBlockHelper.buildAdBlockerScript(enabled), null)
}

/**
 * Overrides the Page Visibility API, focus checks, and YouTube's idle timer so media playback
 * continues uninterrupted when the device screen is turned off.
 */
private fun applyLiveBackgroundPlay(
    webView: WebView,
    enabled: Boolean
) {
    val jsCode = """
        (function() {
            try {
                window.__webtubeBgPlay = $enabled;
                if ($enabled) {
                    try {
                        Object.defineProperty(Document.prototype, 'hidden', { get: function() { return false; }, configurable: true });
                        Object.defineProperty(Document.prototype, 'webkitHidden', { get: function() { return false; }, configurable: true });
                        Object.defineProperty(Document.prototype, 'visibilityState', { get: function() { return 'visible'; }, configurable: true });
                        Object.defineProperty(Document.prototype, 'webkitVisibilityState', { get: function() { return 'visible'; }, configurable: true });
                        Document.prototype.hasFocus = function() { return true; };
                    } catch (protoErr) {}
                    try {
                        Object.defineProperty(document, 'hidden', { get: function() { return false; }, configurable: true });
                        Object.defineProperty(document, 'webkitHidden', { get: function() { return false; }, configurable: true });
                        Object.defineProperty(document, 'visibilityState', { get: function() { return 'visible'; }, configurable: true });
                        Object.defineProperty(document, 'webkitVisibilityState', { get: function() { return 'visible'; }, configurable: true });
                    } catch (docErr) {}

                    if (!window.__webtubeVisHooked) {
                        window.__webtubeVisHooked = true;
                        var blockIfEnabled = function(e) {
                            if (window.__webtubeBgPlay) {
                                e.stopImmediatePropagation();
                            }
                        };
                        window.addEventListener('visibilitychange', blockIfEnabled, true);
                        window.addEventListener('webkitvisibilitychange', blockIfEnabled, true);
                        document.addEventListener('visibilitychange', blockIfEnabled, true);
                        document.addEventListener('webkitvisibilitychange', blockIfEnabled, true);
                        window.addEventListener('pagehide', blockIfEnabled, true);
                        window.addEventListener('blur', blockIfEnabled, true);
                    }
                    if (!window.__webtubeLactInterval) {
                        window.__webtubeLactInterval = setInterval(function() {
                            if (window.__webtubeBgPlay) {
                                window._lact = Date.now();
                            }
                        }, 4000);
                    }
                } else {
                    if (window.__webtubeLactInterval) {
                        clearInterval(window.__webtubeLactInterval);
                        window.__webtubeLactInterval = null;
                    }
                }
                if (window.__webtubeVideoCanvasLoop) {
                    clearInterval(window.__webtubeVideoCanvasLoop);
                    window.__webtubeVideoCanvasLoop = null;
                }
                var legacyCanvas = document.getElementById('webtube-sw-video-canvas');
                if (legacyCanvas && legacyCanvas.parentNode) {
                    legacyCanvas.parentNode.removeChild(legacyCanvas);
                }
            } catch (e) {}
        })();
    """.trimIndent()

    webView.evaluateJavascript(jsCode, null)
}

/**
 * Extracts the canonical YouTube watch/Shorts link, the active playing video title,
 * and play/pause state so the notification panel always displays the video playing title.
 */
private fun probeActivePlayingVideoUrl(
    webView: WebView,
    onDetectedVideoUrl: (String) -> Unit,
    context: Context? = null,
    onVideoEnded: (() -> Unit)? = null
) {
    val js = """
        (function() {
            try {
                var detectedUrl = '';
                var loc = window.location ? window.location.href : '';
                if (loc.indexOf('/watch') !== -1 || loc.indexOf('/shorts/') !== -1) {
                    detectedUrl = loc;
                }
                if (!detectedUrl) {
                    var canonical = document.querySelector('link[rel="canonical"]');
                    if (canonical && canonical.href && (canonical.href.indexOf('/watch') !== -1 || canonical.href.indexOf('/shorts/') !== -1)) {
                        detectedUrl = canonical.href;
                    }
                }
                if (!detectedUrl) {
                    var activePlayerLink = document.querySelector('a.ytp-title-link[href*="watch"], ytm-slim-video-metadata-section-renderer a[href*="watch"]');
                    if (activePlayerLink && activePlayerLink.href) {
                        detectedUrl = activePlayerLink.href;
                    }
                }

                var videoTitle = '';
                if (navigator.mediaSession && navigator.mediaSession.metadata && navigator.mediaSession.metadata.title) {
                    videoTitle = navigator.mediaSession.metadata.title.trim();
                }
                if (!videoTitle) {
                    var selectors = [
                        '.slim-video-information-title',
                        'ytm-slim-video-metadata-section-renderer .yt-core-attributed-string',
                        'ytm-slim-video-metadata-section-renderer h2',
                        'ytm-reel-player-header-renderer h2',
                        'ytm-reel-player-header-renderer .reel-player-header-title',
                        'h1.ytd-watch-metadata yt-formatted-string',
                        'a.ytp-title-link'
                    ];
                    for (var i = 0; i < selectors.length; i++) {
                        var el = document.querySelector(selectors[i]);
                        if (el && el.textContent && el.textContent.trim()) {
                            videoTitle = el.textContent.trim();
                            break;
                        }
                    }
                }
                if (!videoTitle && document.title) {
                    var dt = document.title.replace(/^\(\d+\)\s*/, '').replace(/\s*-\s*YouTube$/i, '').trim();
                    if (dt && dt.toLowerCase() !== 'youtube' && dt.toLowerCase() !== 'home') {
                        videoTitle = dt;
                    }
                }

                var video = document.querySelector('video.html5-main-video, .html5-video-player video, video');
                var hasPlayingState = Boolean(video && video.readyState > 0);
                var isPlaying = hasPlayingState ? (!video.paused && !video.ended) : true;
                var positionMs = (video && isFinite(video.currentTime)) ? Math.max(0, Math.floor(video.currentTime * 1000)) : -1;
                var durationMs = (video && isFinite(video.duration) && video.duration > 0) ? Math.floor(video.duration * 1000) : -1;

                var artworkUrl = '';
                try {
                    if (navigator.mediaSession && navigator.mediaSession.metadata && navigator.mediaSession.metadata.artwork && navigator.mediaSession.metadata.artwork.length > 0) {
                        var arts = navigator.mediaSession.metadata.artwork;
                        artworkUrl = arts[arts.length - 1].src || arts[0].src || '';
                    }
                } catch (artErr) {}
                if (!artworkUrl) {
                    var sourceForId = detectedUrl || loc || '';
                    var ytMatch = sourceForId.match(/(?:[?&]v=|\/shorts\/)([a-zA-Z0-9_-]{11})/);
                    if (ytMatch && ytMatch[1]) {
                        artworkUrl = 'https://i.ytimg.com/vi/' + ytMatch[1] + '/hqdefault.jpg';
                    }
                }
                if (!artworkUrl && video && video.poster) {
                    artworkUrl = video.poster;
                }
                if (!artworkUrl) {
                    var ogImg = document.querySelector('meta[property="og:image"], meta[name="twitter:image"]');
                    if (ogImg && ogImg.content) {
                        artworkUrl = ogImg.content;
                    }
                }

                var isEnded = Boolean(video && video.ended);
                return JSON.stringify({
                    url: detectedUrl || '',
                    title: videoTitle || '',
                    hasVideo: hasPlayingState,
                    isPlaying: isPlaying,
                    isEnded: isEnded,
                    positionMs: positionMs,
                    durationMs: durationMs,
                    artwork: artworkUrl || ''
                });
            } catch (e) {
                return '';
            }
        })();
    """.trimIndent()
    webView.evaluateJavascript(js) { rawResult ->
        val raw = rawResult?.trim().orEmpty()
        if (raw.isBlank() || raw == "null" || raw == "\"\"") return@evaluateJavascript
        try {
            val unquoted = if (raw.startsWith("\"") && raw.endsWith("\"")) {
                JSONObject("{\"v\":$raw}").optString("v")
            } else {
                raw
            }
            val obj = JSONObject(unquoted)
            val url = obj.optString("url").trim()
            val title = obj.optString("title").trim()
            val hasVideo = obj.optBoolean("hasVideo", false)
            val isPlaying = obj.optBoolean("isPlaying", true)
            val isEnded = obj.optBoolean("isEnded", false)
            val positionMs = obj.optLong("positionMs", -1L)
            val durationMs = obj.optLong("durationMs", -1L)
            val artwork = obj.optString("artwork").trim()

            if (isEnded) {
                onVideoEnded?.invoke()
            }
            if (url.startsWith("http")) {
                onDetectedVideoUrl(url)
            }
            val ctx = context ?: webView.context
            if (artwork.startsWith("http")) {
                BackgroundMediaService.updateArtworkFromUrl(ctx, artwork)
            }
            if (title.isNotBlank() || hasVideo) {
                BackgroundMediaService.updateMediaPlaybackState(
                    context = ctx,
                    title = title.takeIf { it.isNotBlank() },
                    isPlaying = if (hasVideo) isPlaying else null,
                    positionMs = positionMs.takeIf { it >= 0L },
                    durationMs = durationMs.takeIf { it > 0L }
                )
            }
        } catch (_: Throwable) {
        }
    }
}

/**
 * Seeks the active HTML5 media player to [positionMs] when scrubbed from the notification shade.
 */
internal fun executeNotificationMediaSeek(
    webView: WebView,
    positionMs: Long
) {
    val targetSeconds = (positionMs.coerceAtLeast(0L) / 1000.0)
    val js = """
        (function() {
            try {
                var mp = document.getElementById('movie_player');
                if (mp && typeof mp.seekTo === 'function') {
                    mp.seekTo($targetSeconds, true);
                    return 'seeked';
                }
                var video = document.querySelector('video.html5-main-video, .html5-video-player video, video, audio');
                if (video && isFinite(video.duration)) {
                    video.currentTime = Math.min(video.duration, Math.max(0, $targetSeconds));
                    return 'seeked';
                }
            } catch (e) {}
            return '';
        })();
    """.trimIndent()
    webView.evaluateJavascript(js, null)
}

/**
 * Executes video/audio player controls (Play, Pause, Play/Pause, Previous, Next, Fast-Forward, Rewind)
 * triggered from Bluetooth earpieces, wired earphone buttons, or the Notification Panel directly on the
 * active HTML5 player inside the WebView (including accessible same-origin iframes).
 */
internal fun executeNotificationMediaControl(
    webView: WebView,
    action: String,
    context: Context
) {
    // Wake Chromium WebView JS/media pipeline so background Play/Resume executes immediately
    try {
        webView.settings.mediaPlaybackRequiresUserGesture = false
        webView.onResume()
        webView.resumeTimers()
    } catch (_: Throwable) {
    }

    val findMediaFn = """
        function collectDocs(win, out) {
            try {
                if (win && win.document) {
                    out.push(win.document);
                    var frames = win.document.querySelectorAll('iframe');
                    for (var i = 0; i < frames.length; i++) {
                        try {
                            if (frames[i].contentWindow) {
                                collectDocs(frames[i].contentWindow, out);
                            }
                        } catch (e) {}
                    }
                }
            } catch (e) {}
        }
        function findBestMedia() {
            var docs = [];
            collectDocs(window, docs);
            var fallback = null;
            for (var d = 0; d < docs.length; d++) {
                var els = docs[d].querySelectorAll('video.html5-main-video, .html5-video-player video, video, audio');
                for (var i = 0; i < els.length; i++) {
                    var el = els[i];
                    if (!fallback) fallback = el;
                    if (!el.paused && !el.ended && el.readyState > 0) return el;
                    if (el.readyState > 0) fallback = el;
                }
            }
            return fallback;
        }
        function clickFirst(selectors) {
            var docs = [];
            collectDocs(window, docs);
            for (var d = 0; d < docs.length; d++) {
                for (var s = 0; s < selectors.length; s++) {
                    var btn = docs[d].querySelector(selectors[s]);
                    if (btn && !btn.disabled && btn.getAttribute('aria-disabled') !== 'true') {
                        btn.click();
                        return true;
                    }
                }
            }
            return false;
        }
        function isPlayButton(btn) {
            if (!btn) return false;
            var label = (btn.getAttribute('aria-label') || btn.getAttribute('title') || '').toLowerCase();
            if (label.indexOf('pause') !== -1) return false;
            return true;
        }
        function tryPlayMedia(media) {
            if (media && !media.paused && !media.ended) {
                return 'playing';
            }
            var mp = document.getElementById('movie_player');
            if (mp && typeof mp.playVideo === 'function') {
                try {
                    mp.playVideo();
                    if (media && media.paused) {
                        setTimeout(function() {
                            try {
                                if (media.paused) {
                                    var p2 = media.play();
                                    if (p2 && typeof p2.catch === 'function') p2.catch(function(){});
                                }
                            } catch (e2) {}
                        }, 180);
                    }
                    return 'pending_play';
                } catch (e) {}
            }
            if (media) {
                try {
                    var p = media.play();
                    if (p && typeof p.catch === 'function') {
                        p.catch(function() {
                            if (!media.paused) return;
                            var playSelectors = [
                                '.ytp-large-play-button',
                                '.ytp-play-button',
                                'button.player-control-play-pause-icon',
                                '[aria-label*="Play"]'
                            ];
                            var docs = [];
                            collectDocs(window, docs);
                            for (var d = 0; d < docs.length; d++) {
                                for (var s = 0; s < playSelectors.length; s++) {
                                    var btn = docs[d].querySelector(playSelectors[s]);
                                    if (btn && !btn.disabled && isPlayButton(btn)) {
                                        btn.click();
                                        return;
                                    }
                                }
                            }
                        });
                    }
                } catch (e) {}
                return media.paused ? 'pending_play' : 'playing';
            }
            if (clickFirst(['.ytp-play-button[aria-label*="Play"]', '.ytp-large-play-button', '[aria-label="Play video"]', '[aria-label="Play"]'])) {
                return 'pending_play';
            }
            return '';
        }
        function tryPauseMedia(media) {
            if (media && media.paused) {
                return 'paused';
            }
            var mp = document.getElementById('movie_player');
            if (mp && typeof mp.pauseVideo === 'function') {
                try { mp.pauseVideo(); } catch (e) {}
            }
            if (media && !media.paused) {
                try { media.pause(); } catch (e) {}
                return 'paused';
            }
            if (!media && clickFirst(['.ytp-play-button[aria-label*="Pause"]', '[aria-label="Pause video"]', '[aria-label="Pause"]'])) {
                return 'paused';
            }
            return 'paused';
        }
    """.trimIndent()

    val js = when (action) {
        BackgroundMediaService.ACTION_PLAY -> """
            (function() {
                try {
                    $findMediaFn
                    return tryPlayMedia(findBestMedia());
                } catch (e) {}
                return '';
            })();
        """.trimIndent()

        BackgroundMediaService.ACTION_PAUSE -> """
            (function() {
                try {
                    $findMediaFn
                    return tryPauseMedia(findBestMedia());
                } catch (e) {}
                return '';
            })();
        """.trimIndent()

        BackgroundMediaService.ACTION_PLAY_PAUSE -> """
            (function() {
                try {
                    $findMediaFn
                    var media = findBestMedia();
                    if (media) {
                        if (media.paused || media.ended) {
                            return tryPlayMedia(media);
                        } else {
                            return tryPauseMedia(media);
                        }
                    }
                    if (clickFirst(['.ytp-play-button', 'button.player-control-play-pause-icon', '[aria-label="Play"]', '[aria-label="Pause"]'])) {
                        return 'pending_play';
                    }
                } catch (e) {}
                return '';
            })();
        """.trimIndent()

        BackgroundMediaService.ACTION_NEXT -> """
            (function() {
                try {
                    $findMediaFn
                    var mp = document.getElementById('movie_player');
                    if (mp && typeof mp.nextVideo === 'function') {
                        mp.nextVideo();
                        return 'next';
                    }
                    if (clickFirst(['.ytp-next-button', 'button[aria-label="Next video"]', 'button[aria-label="Next"]', '.player-control-prev-next-icon[aria-label*="Next"]'])) {
                        return 'next';
                    }
                    var nextLink = document.querySelector('ytm-compact-autoplay-renderer a[href*="/watch"], ytm-item-section-renderer ytm-video-with-context-renderer a[href*="/watch"], ytd-watch-next-secondary-results-renderer a[href*="/watch"]');
                    if (nextLink) {
                        nextLink.click();
                        return 'next';
                    }
                    var media = findBestMedia();
                    if (media && isFinite(media.duration)) {
                        media.currentTime = Math.min(media.duration, media.currentTime + 10);
                    }
                } catch (e) {}
                return 'next';
            })();
        """.trimIndent()

        BackgroundMediaService.ACTION_PREVIOUS -> """
            (function() {
                try {
                    $findMediaFn
                    var mp = document.getElementById('movie_player');
                    if (mp && typeof mp.previousVideo === 'function') {
                        mp.previousVideo();
                        return 'previous';
                    }
                    if (clickFirst(['.ytp-prev-button', 'button[aria-label="Previous video"]', 'button[aria-label="Previous"]', '.player-control-prev-next-icon[aria-label*="Previous"]'])) {
                        return 'previous';
                    }
                    var media = findBestMedia();
                    if (media && media.currentTime > 5) {
                        media.currentTime = 0;
                        tryPlayMedia(media);
                        return 'previous';
                    }
                    if (window.history.length > 1) {
                        window.history.back();
                    }
                } catch (e) {}
                return 'previous';
            })();
        """.trimIndent()

        BackgroundMediaService.ACTION_FAST_FORWARD -> """
            (function() {
                try {
                    $findMediaFn
                    var media = findBestMedia();
                    if (media && isFinite(media.duration)) {
                        media.currentTime = Math.min(media.duration, media.currentTime + 10);
                    }
                } catch (e) {}
                return 'ff';
            })();
        """.trimIndent()

        BackgroundMediaService.ACTION_REWIND -> """
            (function() {
                try {
                    $findMediaFn
                    var media = findBestMedia();
                    if (media) {
                        media.currentTime = Math.max(0, media.currentTime - 10);
                    }
                } catch (e) {}
                return 'rewind';
            })();
        """.trimIndent()

        else -> return
    }

    webView.evaluateJavascript(js) { result ->
        val cleaned = result?.trim()?.removeSurrounding("\"").orEmpty()
        when (cleaned) {
            "playing" -> BackgroundMediaService.updateMediaPlaybackState(context, isPlaying = true)
            "paused" -> BackgroundMediaService.updateMediaPlaybackState(context, isPlaying = false)
            "pending_play" -> {
                // Re-probe after async play() settles so MediaSession reflects actual DOM state
                webView.postDelayed({
                    probeActivePlayingVideoUrl(webView = webView, onDetectedVideoUrl = {}, context = context)
                }, 300L)
            }
        }
    }
}

