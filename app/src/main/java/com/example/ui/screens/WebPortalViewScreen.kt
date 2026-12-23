package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Outline
import android.net.Uri
import android.os.Build
import android.os.Message
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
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
import com.example.util.SponsorBlockHelper
import com.example.util.WebCacheCleaner
import com.example.util.WebDownloadHelper
import com.example.util.YouTubeAdBlockHelper
import com.example.util.YouTubeExtrasHelper
import com.example.util.YouTubeMiniPlayerHelper
import kotlinx.coroutines.delay
import org.json.JSONObject
import kotlin.math.roundToInt

const val STUDIO_WEB_SCALE_PERCENT = 50

private const val MOBILE_CHROME_UA =
    "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

private const val DESKTOP_CHROME_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

private enum class YouTubeOverlayMode {
    NORMAL,
    MINI_PLAYER,
    FEED_ONLY
}

/**
 * Custom WebView that keeps reporting VISIBLE window, view, & focus state to Chromium when
 * Screen-Off / Background Media Play is enabled so HTML5 video/audio streams
 * continue playing when the screen is turned off or the app is backgrounded.
 */
class BackgroundPlayWebView(context: Context) : WebView(context) {
    var allowScreenOffMediaPlay: Boolean = true
    var suppressViewFocusLoss: Boolean = false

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

    override fun onFocusChanged(
        gainFocus: Boolean,
        direction: Int,
        previouslyFocusedRect: android.graphics.Rect?
    ) {
        if (suppressViewFocusLoss && !gainFocus) {
            return
        }
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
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
    onToggleLandscapeGesture: (() -> Unit)? = null,
    onCaptureAccountSession: () -> Unit = {}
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
    var feedWebViewRef by remember(portal) { mutableStateOf<BackgroundPlayWebView?>(null) }
    var customFullscreenView by remember(portal) { mutableStateOf<View?>(null) }
    var customViewCallback by remember(portal) { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var fileUploadCallback by remember(portal) { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    var ytOverlayMode by remember(portal) { mutableStateOf(YouTubeOverlayMode.NORMAL) }
    var feedUrlToLoad by remember(portal) { mutableStateOf(WebPortal.YOUTUBE_MOBILE.baseUrl) }
    var miniPlayerIsPlaying by remember(portal) { mutableStateOf(true) }
    var miniOffsetX by remember(portal) { mutableFloatStateOf(0f) }
    var miniOffsetY by remember(portal) { mutableFloatStateOf(0f) }
    var lastFeedUrl by remember(portal) { mutableStateOf(WebPortal.YOUTUBE_MOBILE.baseUrl) }

    var handledReloadTrigger by remember(portal) { mutableIntStateOf(portalState.reloadTrigger) }
    var handledClearCacheTrigger by remember(portal) { mutableIntStateOf(portalState.clearCacheTrigger) }

    val isStreamingPortal = portal == WebPortal.YOUTUBE_MOBILE ||
        portal == WebPortal.ANIMESALT ||
        portal == WebPortal.YOUTUBE_MUSIC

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
        if (granted && isStreamingPortal) {
            BackgroundMediaService.syncServiceState(
                context = context,
                enable = true,
                title = portalState.pageTitle.ifBlank { portal.title },
                artist = portal.shortTitle,
                fallbackArtwork = portal.bannerRes
            )
        }
    }

    LaunchedEffect(portal) {
        if (isStreamingPortal && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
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
    val currentCaptureAccountCallback by rememberUpdatedState(onCaptureAccountSession)

    val enterMiniPlayer: (String?) -> Unit = { targetFeedUrl ->
        val view = webViewRef
        if (portal == WebPortal.YOUTUBE_MOBILE && view != null) {
            val resolvedFeed = targetFeedUrl
                ?.takeIf { it.startsWith("http") && YouTubeMiniPlayerHelper.isFeedOrHomeUrl(it) }
                ?: lastFeedUrl.takeIf { YouTubeMiniPlayerHelper.isFeedOrHomeUrl(it) }
                ?: WebPortal.YOUTUBE_MOBILE.baseUrl
            val wasPlaying = !BackgroundMediaService.isUserPausedByControl || miniPlayerIsPlaying
            feedUrlToLoad = resolvedFeed
            lastFeedUrl = resolvedFeed
            miniOffsetX = 0f
            miniOffsetY = 0f
            miniPlayerIsPlaying = wasPlaying
            view.allowScreenOffMediaPlay = true
            view.suppressViewFocusLoss = wasPlaying
            applyLiveBackgroundPlay(view, true)
            ytOverlayMode = YouTubeOverlayMode.MINI_PLAYER
            if (wasPlaying) {
                BackgroundMediaService.isUserPausedByControl = false
                view.onResume()
                view.resumeTimers()
            }
            view.evaluateJavascript(YouTubeMiniPlayerHelper.buildMiniPlayerStyleScript(true), null)
            view.evaluateJavascript(YouTubeMiniPlayerHelper.buildMiniPlayerKeepPlayingScript(wasPlaying), null)
            feedWebViewRef?.let { feedView ->
                feedView.evaluateJavascript(YouTubeMiniPlayerHelper.buildFeedAutoplayBlockerScript(), null)
                if (feedView.url != resolvedFeed) {
                    feedView.loadUrl(resolvedFeed)
                }
            }
        }
    }

    val expandMiniPlayer: () -> Unit = {
        val view = webViewRef
        if (portal == WebPortal.YOUTUBE_MOBILE && view != null) {
            ytOverlayMode = YouTubeOverlayMode.NORMAL
            view.suppressViewFocusLoss = false
            view.allowScreenOffMediaPlay = currentIsBgPlay
            view.evaluateJavascript(YouTubeMiniPlayerHelper.buildMiniPlayerKeepPlayingScript(false), null)
            view.onResume()
            view.resumeTimers()
            view.evaluateJavascript(YouTubeMiniPlayerHelper.buildMiniPlayerStyleScript(false), null)
        }
    }

    val closeMiniPlayer: () -> Unit = {
        val view = webViewRef
        if (portal == WebPortal.YOUTUBE_MOBILE && view != null) {
            view.suppressViewFocusLoss = false
            view.evaluateJavascript(
                "(function(){window.__webtubeUserPaused=true;window.__webtubeMiniActive=false;window.__webtubeMiniGuardActive=false;})();",
                null
            )
            view.evaluateJavascript(YouTubeMiniPlayerHelper.buildMiniPlayerKeepPlayingScript(false), null)
            executeNotificationMediaControl(
                webView = view,
                action = BackgroundMediaService.ACTION_PAUSE,
                context = context,
                onPlayStateChanged = { miniPlayerIsPlaying = it }
            )
            view.evaluateJavascript(YouTubeMiniPlayerHelper.buildMiniPlayerStyleScript(false), null)
            view.allowScreenOffMediaPlay = currentIsBgPlay
            miniPlayerIsPlaying = false
            ytOverlayMode = YouTubeOverlayMode.FEED_ONLY
        }
    }

    val openVideoFromFeed: (String) -> Unit = { videoUrl ->
        val view = webViewRef
        if (portal == WebPortal.YOUTUBE_MOBILE && view != null) {
            ytOverlayMode = YouTubeOverlayMode.NORMAL
            miniPlayerIsPlaying = true
            BackgroundMediaService.isUserPausedByControl = false
            view.suppressViewFocusLoss = false
            view.allowScreenOffMediaPlay = currentIsBgPlay
            view.evaluateJavascript(
                "(function(){window.__webtubeUserPaused=false;window.__webtubeMiniActive=false;window.__webtubeMiniGuardActive=false;})();",
                null
            )
            view.evaluateJavascript(YouTubeMiniPlayerHelper.buildMiniPlayerKeepPlayingScript(false), null)
            view.onResume()
            view.resumeTimers()
            view.evaluateJavascript(YouTubeMiniPlayerHelper.buildMiniPlayerStyleScript(false), null)
            view.loadUrl(videoUrl)
        }
    }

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
        } else if (portal == WebPortal.YOUTUBE_MOBILE && ytOverlayMode != YouTubeOverlayMode.NORMAL) {
            val feedView = feedWebViewRef
            if (feedView != null && feedView.canGoBack()) {
                feedView.goBack()
            } else {
                onReturnToSelector()
            }
        } else {
            val view = webViewRef
            val activeUrl = view?.url ?: portalState.currentUrl
            if (portal == WebPortal.YOUTUBE_MOBILE && YouTubeMiniPlayerHelper.isWatchUrl(activeUrl)) {
                enterMiniPlayer(lastFeedUrl)
            } else if (view != null && view.canGoBack()) {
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
            val activeReloadView = if (portal == WebPortal.YOUTUBE_MOBILE && ytOverlayMode != YouTubeOverlayMode.NORMAL) {
                feedWebViewRef ?: view
            } else {
                view
            }
            activeReloadView.loadUrl(
                if (activeReloadView === feedWebViewRef) {
                    activeReloadView.url?.takeIf { it.startsWith("http") } ?: feedUrlToLoad
                } else {
                    targetReloadUrl
                }
            )
            applyDesktopModeOverrides(activeReloadView, portalState.isDesktopMode, portal)
            applyLiveDomTheme(activeReloadView, currentIsDark, currentSyncWebDark, portal)
            applyLiveAdBlocker(activeReloadView, currentIsAdBlock)
            applyLiveBackgroundPlay(activeReloadView, currentIsBgPlay)
        }
    }

    // Respond to Quick Theme Switch Button triggers in real time on the active WebView
    LaunchedEffect(portalState.themeSyncTrigger, uiState.isDarkTheme, uiState.syncWebDarkTheme, webViewRef, feedWebViewRef) {
        syncYouTubeThemeCookie(uiState.isDarkTheme, uiState.syncWebDarkTheme)
        webViewRef?.let { view ->
            applyLiveDomTheme(view, uiState.isDarkTheme, uiState.syncWebDarkTheme, portal)
        }
        feedWebViewRef?.let { view ->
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
            artist = portal.shortTitle,
            fallbackArtwork = portal.bannerRes
        )
        webViewRef?.let { view ->
            view.allowScreenOffMediaPlay = uiState.isBackgroundPlayEnabled
            if (uiState.isBackgroundPlayEnabled && !BackgroundMediaService.isUserPausedByControl) {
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
                portal = portal,
                onDetectedVideoUrl = { detected ->
                    if (portal == WebPortal.YOUTUBE_MOBILE || portal == WebPortal.YOUTUBE_MUSIC) {
                        currentVideoUrlCallback(detected)
                    }
                },
                context = context,
                onPlayStateChanged = { playing ->
                    if (portal == WebPortal.YOUTUBE_MOBILE) {
                        miniPlayerIsPlaying = playing
                    }
                },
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
                    executeNotificationMediaControl(
                        webView = view,
                        action = action,
                        context = context,
                        onPlayStateChanged = { playing ->
                            if (portal == WebPortal.YOUTUBE_MOBILE) {
                                miniPlayerIsPlaying = playing
                            }
                        }
                    )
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
            val preserveSession = !uiState.accountCenterState.isGuestMode &&
                uiState.accountCenterState.activeAccount != null
            WebCacheCleaner.clearActiveWebViewInstance(view)
            WebCacheCleaner.burnAllSiteCaches(context, preserveLoginSessions = preserveSession)
        }
    }

    // Respond to pending deep-link or Home navigation requests once webViewRef is ready
    LaunchedEffect(portalState.pendingNavigationUrl, webViewRef) {
        val targetUrl = portalState.pendingNavigationUrl
        val view = webViewRef
        if (!targetUrl.isNullOrBlank() && view != null) {
            if (portal == WebPortal.YOUTUBE_MOBILE && ytOverlayMode != YouTubeOverlayMode.NORMAL &&
                (YouTubeMiniPlayerHelper.isWatchUrl(targetUrl) || YouTubeMiniPlayerHelper.isYouTubeShortsUrl(targetUrl))
            ) {
                openVideoFromFeed(targetUrl)
            } else if (view.url != targetUrl) {
                view.loadUrl(targetUrl)
            }
            onConsumePendingNavigation(portal)
        }
    }

    DisposableEffect(portal) {
        onDispose {
            fileUploadCallback?.onReceiveValue(null)
            fileUploadCallback = null
            feedWebViewRef?.apply {
                allowScreenOffMediaPlay = false
                stopLoading()
                onPause()
                destroy()
            }
            feedWebViewRef = null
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
        val isYouTubeMiniActive = portal == WebPortal.YOUTUBE_MOBILE && ytOverlayMode == YouTubeOverlayMode.MINI_PLAYER
        val isYouTubeFeedPrimary = portal == WebPortal.YOUTUBE_MOBILE && ytOverlayMode != YouTubeOverlayMode.NORMAL
        val density = LocalDensity.current
        val containerWidthPx = with(density) { maxWidth.toPx() }
        val containerHeightPx = with(density) { maxHeight.toPx() }
        val miniWidthDp = minOf(maxWidth * 0.56f, 250.dp).coerceAtLeast(168.dp)
        val miniHeightDp = miniWidthDp * (9f / 16f)
        val miniWidthPx = with(density) { miniWidthDp.toPx() }
        val miniHeightPx = with(density) { miniHeightDp.toPx() }

        Box(modifier = webContainerModifier) {
            // Primary WebView — stays at slot 0 unconditionally so inserting the feed browser never detaches it
            val cornerRadiusPx = with(density) { 12.dp.toPx() }
            val miniOutlineProvider = remember(cornerRadiusPx) {
                object : ViewOutlineProvider() {
                    override fun getOutline(v: View, outline: Outline) {
                        outline.setRoundRect(0, 0, v.width, v.height, cornerRadiusPx)
                    }
                }
            }
            val primaryHostModifier = when {
                isYouTubeMiniActive -> Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = 16.dp)
                    .offset { IntOffset(miniOffsetX.roundToInt(), miniOffsetY.roundToInt()) }
                    .width(miniWidthDp)
                    .aspectRatio(16f / 9f)
                    .shadow(elevation = 12.dp, shape = RoundedCornerShape(12.dp), clip = false)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black)
                    .zIndex(5f)
                    .testTag("youtube_floating_miniplayer")

                ytOverlayMode == YouTubeOverlayMode.FEED_ONLY && portal == WebPortal.YOUTUBE_MOBILE -> Modifier
                    .size(1.dp)
                    .alpha(0f)
                    .zIndex(0f)

                else -> Modifier
                    .fillMaxSize()
                    .zIndex(2f)
            }

            key("yt_primary_host", portal) {
                Box(modifier = primaryHostModifier) {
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
                                        if (portal == WebPortal.YOUTUBE_MOBILE &&
                                            !url.isNullOrBlank() &&
                                            YouTubeMiniPlayerHelper.isFeedOrHomeUrl(url)
                                        ) {
                                            lastFeedUrl = url
                                        }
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
                                    onPageSessionFinished = {
                                        currentCaptureAccountCallback()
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
                                if (portal == WebPortal.YOUTUBE_MOBILE) {
                                    addJavascriptInterface(object {
                                        @JavascriptInterface
                                        fun onNavigateToFeed(targetUrl: String) {
                                            post { enterMiniPlayer(targetUrl) }
                                        }
                                    }, "AndroidMiniPlayer")
                                }
                                val startUrl = initialUrl.ifBlank { portal.baseUrl }
                                loadUrl(startUrl)
                                webViewRef = this
                            }
                        },
                        update = { view ->
                            view.allowScreenOffMediaPlay = currentIsBgPlay || isYouTubeMiniActive
                            view.suppressViewFocusLoss = isYouTubeMiniActive && miniPlayerIsPlaying
                            if (isYouTubeMiniActive) {
                                if (view.outlineProvider !== miniOutlineProvider) {
                                    view.outlineProvider = miniOutlineProvider
                                }
                                if (!view.clipToOutline) {
                                    view.clipToOutline = true
                                }
                            } else if (view.clipToOutline) {
                                view.clipToOutline = false
                            }
                            if (webViewRef !== view) {
                                webViewRef = view
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("portal_webview")
                    )

                    // Floating miniplayer touch overlay: drag to move, tap to expand, top-left Play/Pause, top-right Close (X)
                    if (isYouTubeMiniActive) {
                        val maxDragLeft = -(containerWidthPx - miniWidthPx - with(density) { 24.dp.toPx() }).coerceAtLeast(0f)
                        val maxDragUp = -(containerHeightPx - miniHeightPx - with(density) { 80.dp.toPx() }).coerceAtLeast(0f)

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(maxDragLeft, maxDragUp) {
                                    detectTapGestures(
                                        onTap = { expandMiniPlayer() }
                                    )
                                }
                                .pointerInput(maxDragLeft, maxDragUp) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        val (nx, ny) = YouTubeMiniPlayerHelper.clampOffset(
                                            x = miniOffsetX + dragAmount.x,
                                            y = miniOffsetY + dragAmount.y,
                                            minX = maxDragLeft,
                                            maxX = 0f,
                                            minY = maxDragUp,
                                            maxY = 0f
                                        )
                                        miniOffsetX = nx
                                        miniOffsetY = ny
                                    }
                                }
                                .testTag("miniplayer_touch_surface")
                        )

                        // Top-left circular Pause / Play button (matching screenshot)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .size(44.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {
                                        val targetPlaying = !miniPlayerIsPlaying
                                        val targetAction = if (targetPlaying) {
                                            BackgroundMediaService.ACTION_PLAY
                                        } else {
                                            BackgroundMediaService.ACTION_PAUSE
                                        }
                                        miniPlayerIsPlaying = targetPlaying
                                        BackgroundMediaService.isUserPausedByControl = !targetPlaying
                                        BackgroundMediaService.updateMediaPlaybackState(
                                            context = context,
                                            isPlaying = targetPlaying
                                        )
                                        webViewRef?.let { view ->
                                            view.suppressViewFocusLoss = targetPlaying
                                            view.evaluateJavascript(
                                                "(function(){window.__webtubeUserPaused=${!targetPlaying};window.__webtubeMiniActive=$targetPlaying;window.__webtubeMiniGuardActive=$targetPlaying;})();",
                                                null
                                            )
                                            executeNotificationMediaControl(
                                                webView = view,
                                                action = targetAction,
                                                context = context,
                                                onPlayStateChanged = { playing -> miniPlayerIsPlaying = playing }
                                            )
                                        }
                                    }
                                )
                                .testTag("miniplayer_play_pause_button")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.68f),
                                modifier = Modifier.size(30.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (miniPlayerIsPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = stringResource(
                                            if (miniPlayerIsPlaying) R.string.miniplayer_pause_desc else R.string.miniplayer_play_desc
                                        ),
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        // Top-right circular Close (X) button (matching screenshot)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(44.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = closeMiniPlayer
                                )
                                .testTag("miniplayer_close_button")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.68f),
                                modifier = Modifier.size(30.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.miniplayer_close_desc),
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Secondary Home/Feed WebView rendered full-screen behind the floating YouTube miniplayer
            if (isYouTubeFeedPrimary) {
                key("yt_feed_webview") {
                    AndroidView(
                        factory = { ctx ->
                            BackgroundPlayWebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                allowScreenOffMediaPlay = false
                                isFocusableInTouchMode = true
                                clearFocus()
                                syncYouTubeThemeCookie(currentIsDark, currentSyncWebDark)
                                configureAndroid7WebView(
                                    webView = this,
                                    portal = WebPortal.YOUTUBE_MOBILE,
                                    isDesktopMode = false,
                                    getIsDesktopMode = { false },
                                    getIsDark = { currentIsDark },
                                    getSyncWebDark = { currentSyncWebDark },
                                    getIsAdBlockEnabled = { currentIsAdBlock },
                                    getIsBackgroundPlayEnabled = { false },
                                    getAdvancedSettings = { currentAdvancedSettings },
                                    onProgressUpdate = { url, title, loading, progress, back, forward ->
                                        if (!url.isNullOrBlank() && YouTubeMiniPlayerHelper.isFeedOrHomeUrl(url)) {
                                            lastFeedUrl = url
                                        }
                                        // Only update page title/progress when miniplayer is closed so the feed never overwrites video metadata
                                        if (ytOverlayMode == YouTubeOverlayMode.FEED_ONLY) {
                                            currentProgressCallback(url, title, loading, progress, back, forward)
                                        }
                                    },
                                    onDetectedVideoUrl = { detectedUrl ->
                                        if (YouTubeMiniPlayerHelper.isWatchUrl(detectedUrl) ||
                                            YouTubeMiniPlayerHelper.isYouTubeShortsUrl(detectedUrl)
                                        ) {
                                            openVideoFromFeed(detectedUrl)
                                        }
                                    },
                                    onInterceptYouTubeVideoUrl = { videoUrl ->
                                        openVideoFromFeed(videoUrl)
                                    },
                                    onMainFrameError = { msg -> currentErrorCallback(msg) },
                                    onDownloadStatus = { msg -> currentDownloadStatusCallback(msg) },
                                    onEnterFullscreen = { _, _ -> },
                                    onExitFullscreen = {},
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
                                addJavascriptInterface(object {
                                    @JavascriptInterface
                                    fun onOpenVideo(videoUrl: String) {
                                        post { openVideoFromFeed(videoUrl) }
                                    }
                                }, "AndroidFeedVideo")
                                loadUrl(feedUrlToLoad)
                                feedWebViewRef = this
                            }
                        },
                        update = { view ->
                            if (feedWebViewRef !== view) {
                                feedWebViewRef = view
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(1f)
                            .testTag("youtube_feed_webview")
                    )
                }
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
    onLaunchFilePicker: (ValueCallback<Array<Uri>>) -> Unit,
    onInterceptYouTubeVideoUrl: ((String) -> Unit)? = null,
    onPageSessionFinished: (() -> Unit)? = null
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

    val isFeedBrowser = onInterceptYouTubeVideoUrl != null
    webView.settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        databaseEnabled = true
        // Prevent the secondary YouTube Home/Feed WebView from autoplaying previews and stealing AudioFocus
        mediaPlaybackRequiresUserGesture = isFeedBrowser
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
            if (request != null && !request.isForMainFrame) {
                val uri = request.url
                if (uri != null && isFeedBrowser &&
                    YouTubeMiniPlayerHelper.isFeedBlockedMediaStreamUrl(uri.host, uri.path)
                ) {
                    return YouTubeAdBlockHelper.emptyNoContentResponse()
                }
                if (getIsAdBlockEnabled() && uri != null && isAdResourceUrl(uri)) {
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
                if (isMainFrame && onInterceptYouTubeVideoUrl != null &&
                    (YouTubeMiniPlayerHelper.isWatchUrl(uri.toString()) ||
                        YouTubeMiniPlayerHelper.isYouTubeShortsUrl(uri.toString()))
                ) {
                    onInterceptYouTubeVideoUrl(uri.toString())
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
                applyDesktopModeOverrides(view, getIsDesktopMode(), portal)
                applyLiveAdBlocker(view, getIsAdBlockEnabled())
                if (isFeedBrowser) {
                    view.evaluateJavascript(YouTubeMiniPlayerHelper.buildFeedAutoplayBlockerScript(), null)
                } else {
                    applyLiveBackgroundPlay(view, getIsBackgroundPlayEnabled())
                }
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
                applyDesktopModeOverrides(view, getIsDesktopMode(), portal)
                applyLiveDomTheme(view, getIsDark(), getSyncWebDark(), portal)
                applyLiveAdBlocker(view, getIsAdBlockEnabled())
                if (isFeedBrowser) {
                    view.evaluateJavascript(YouTubeMiniPlayerHelper.buildFeedAutoplayBlockerScript(), null)
                } else {
                    applyLiveBackgroundPlay(view, getIsBackgroundPlayEnabled())
                }
                WebDownloadHelper.injectDomDownloadInterceptor(view)
                if (portal == WebPortal.YOUTUBE_MOBILE) {
                    if (isFeedBrowser &&
                        (YouTubeMiniPlayerHelper.isWatchUrl(url) || YouTubeMiniPlayerHelper.isYouTubeShortsUrl(url))
                    ) {
                        url?.let { onInterceptYouTubeVideoUrl?.invoke(it) }
                        if (view.canGoBack()) {
                            view.goBack()
                        }
                        return
                    }
                    if (!isFeedBrowser) {
                        view.evaluateJavascript(YouTubeMiniPlayerHelper.buildHomeClickInterceptorScript(), null)
                    }
                }
                if (!isFeedBrowser) {
                    probeActivePlayingVideoUrl(view, onDetectedVideoUrl, portal = portal)
                }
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
                if (pageTitle.contains("Webpage not available", ignoreCase = true)) {
                    onMainFrameError(view.context.getString(R.string.status_offline_desc))
                    return
                }
                applyDesktopModeOverrides(view, getIsDesktopMode(), portal)
                applyLiveDomTheme(view, getIsDark(), getSyncWebDark(), portal)
                applyLiveAdBlocker(view, getIsAdBlockEnabled())
                if (isFeedBrowser) {
                    view.evaluateJavascript(YouTubeMiniPlayerHelper.buildFeedAutoplayBlockerScript(), null)
                } else {
                    applyLiveBackgroundPlay(view, getIsBackgroundPlayEnabled())
                }
                if (portal == WebPortal.YOUTUBE_MOBILE || portal == WebPortal.YOUTUBE_MUSIC) {
                    view.evaluateJavascript(YouTubeExtrasHelper.buildExtrasScript(getAdvancedSettings()), null)
                }
                if (portal == WebPortal.YOUTUBE_MOBILE) {
                    if (isFeedBrowser) {
                        injectFeedVideoInterceptor(view)
                    } else {
                        view.evaluateJavascript(YouTubeMiniPlayerHelper.buildHomeClickInterceptorScript(), null)
                    }
                }
                WebDownloadHelper.injectDomDownloadInterceptor(view)
                if (!isFeedBrowser) {
                    probeActivePlayingVideoUrl(view, onDetectedVideoUrl, portal = portal)
                    onPageSessionFinished?.invoke()
                }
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

            if (request?.isForMainFrame == true && isNetworkFailure) {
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
                    if (isFeedBrowser) {
                        view.evaluateJavascript(YouTubeMiniPlayerHelper.buildFeedAutoplayBlockerScript(), null)
                    } else {
                        applyLiveBackgroundPlay(view, getIsBackgroundPlayEnabled())
                    }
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
                    var unlockIframes = function() {
                        var iframes = document.querySelectorAll('iframe');
                        for (var i = 0; i < iframes.length; i++) {
                            var ifr = iframes[i];
                            var allowVal = ifr.getAttribute('allow') || '';
                            if (allowVal.indexOf('autoplay') === -1) {
                                ifr.setAttribute('allow', 'autoplay; fullscreen; encrypted-media; picture-in-picture');
                            }
                            if (!ifr.hasAttribute('allowfullscreen')) {
                                ifr.setAttribute('allowfullscreen', 'true');
                            }
                            ifr.style.visibility = 'visible';
                            ifr.style.opacity = '1';
                        }
                    };
                    unlockIframes();
                    if (!window.__webtubeIframeObserver && document.documentElement) {
                        window.__webtubeIframeObserver = new MutationObserver(function() {
                            unlockIframes();
                        });
                        window.__webtubeIframeObserver.observe(document.documentElement, { childList: true, subtree: true });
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

private fun injectFeedVideoInterceptor(webView: WebView) {
    val js = """
        (function() {
            try {
                if (window.__webtubeFeedHooked) return;
                window.__webtubeFeedHooked = true;
                document.addEventListener('click', function(e) {
                    try {
                        var anchor = e.target && e.target.closest ? e.target.closest('a[href*="/watch"], a[href*="/shorts/"]') : null;
                        if (!anchor) return;
                        var href = anchor.getAttribute('href') || '';
                        if (!href) return;
                        var absUrl = '';
                        try { absUrl = new URL(href, window.location.origin).href; } catch (uErr) { absUrl = href; }
                        if ((absUrl.indexOf('/watch') !== -1 || absUrl.indexOf('/shorts/') !== -1) &&
                            window.AndroidFeedVideo && typeof window.AndroidFeedVideo.onOpenVideo === 'function') {
                            e.preventDefault();
                            e.stopImmediatePropagation();
                            e.stopPropagation();
                            window.AndroidFeedVideo.onOpenVideo(absUrl);
                        }
                    } catch (inner) {}
                }, true);
            } catch (err) {}
        })();
    """.trimIndent()
    webView.evaluateJavascript(js, null)
}

/**
 * Extracts the canonical YouTube watch/Shorts link, the active playing video title,
 * and play/pause state so the notification panel always displays the video playing title.
 */
private fun probeActivePlayingVideoUrl(
    webView: WebView,
    onDetectedVideoUrl: (String) -> Unit,
    context: Context? = null,
    portal: WebPortal = WebPortal.YOUTUBE_MOBILE,
    onPlayStateChanged: ((Boolean) -> Unit)? = null,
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
                    var dt = document.title
                        .replace(/^\(\d+\)\s*/, '')
                        .replace(/\s*-\s*YouTube(?:\s+Music)?$/i, '')
                        .replace(/\s*[|\-–]\s*AnimeSalt(?:\.cx)?$/i, '')
                        .trim();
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
            if (hasVideo) {
                if (isPlaying) {
                    BackgroundMediaService.isUserPausedByControl = false
                }
                onPlayStateChanged?.invoke(isPlaying)
            }
            val effectiveIsPlaying: Boolean? = if (hasVideo) {
                isPlaying
            } else if (portal == WebPortal.ANIMESALT) {
                val systemPlaying = BackgroundMediaService.isSystemAudioPlaying(ctx)
                when {
                    BackgroundMediaService.isUserPausedByControl -> false
                    systemPlaying -> true
                    else -> null
                }
            } else {
                null
            }
            if (title.isNotBlank() || hasVideo || effectiveIsPlaying != null) {
                BackgroundMediaService.updateMediaPlaybackState(
                    context = ctx,
                    title = title.takeIf { it.isNotBlank() },
                    isPlaying = effectiveIsPlaying,
                    positionMs = positionMs.takeIf { it >= 0L },
                    durationMs = durationMs.takeIf { it > 0L }
                )
            }
            if (effectiveIsPlaying == true && onPlayStateChanged != null) {
                BackgroundMediaService.refreshActivePlaybackPriority()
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
    context: Context,
    onPlayStateChanged: ((Boolean) -> Unit)? = null
) {
    // Only pre-resume Chromium when NOT issuing an explicit pause, so cross-origin iframe pause works cleanly
    if (action != BackgroundMediaService.ACTION_PAUSE) {
        try {
            webView.settings.mediaPlaybackRequiresUserGesture = false
            if (action != BackgroundMediaService.ACTION_PLAY_PAUSE || BackgroundMediaService.currentIsPlaying) {
                webView.onResume()
                webView.resumeTimers()
            }
        } catch (_: Throwable) {
        }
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
        function hasCrossOriginIframes() {
            try {
                var frames = document.querySelectorAll('iframe');
                for (var i = 0; i < frames.length; i++) {
                    var f = frames[i];
                    var src = (f.getAttribute('src') || '').toLowerCase();
                    var rect = f.getBoundingClientRect ? f.getBoundingClientRect() : null;
                    var isTiny = rect && rect.width < 120 && rect.height < 80;
                    if (isTiny) continue;
                    try {
                        var _doc = f.contentWindow && f.contentWindow.document;
                        if (!_doc && src.indexOf('http') === 0) return true;
                    } catch (e) {
                        return true;
                    }
                    if (src.indexOf('http') === 0 &&
                        (src.indexOf('embed') !== -1 ||
                            src.indexOf('player') !== -1 ||
                            src.indexOf('stream') !== -1 ||
                            src.indexOf('video') !== -1)) {
                        return true;
                    }
                }
                return false;
            } catch (e) {
                return false;
            }
        }
        function postToIframes(cmd) {
            try {
                var frames = document.querySelectorAll('iframe');
                for (var i = 0; i < frames.length; i++) {
                    var w = frames[i].contentWindow;
                    if (!w) continue;
                    try { w.postMessage(JSON.stringify({ event: 'command', func: cmd === 'play' ? 'playVideo' : 'pauseVideo', args: [] }), '*'); } catch (e) {}
                    try { w.postMessage(JSON.stringify({ method: cmd }), '*'); } catch (e) {}
                    try { w.postMessage({ type: cmd, action: cmd, command: cmd }, '*'); } catch (e) {}
                    try { w.postMessage(cmd, '*'); } catch (e) {}
                }
            } catch (e) {}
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
        function clickEpisodeLink(isNext) {
            var selectors = isNext
                ? ['a[rel="next"]', '.next-ep a', 'a.next-ep', '.episode-next a', 'a[title*="Next" i]', 'button[aria-label*="Next" i]']
                : ['a[rel="prev"]', '.prev-ep a', 'a.prev-ep', '.episode-prev a', 'a[title*="Prev" i]', 'button[aria-label*="Prev" i]'];
            if (clickFirst(selectors)) return true;
            var links = document.querySelectorAll('a, button');
            for (var i = 0; i < links.length; i++) {
                var txt = (links[i].textContent || '').trim().toLowerCase();
                if (isNext && (txt === 'next' || txt === 'next episode' || txt === 'next ep')) {
                    links[i].click();
                    return true;
                }
                if (!isNext && (txt === 'prev' || txt === 'previous' || txt === 'prev episode' || txt === 'previous episode')) {
                    links[i].click();
                    return true;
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
            if (hasCrossOriginIframes()) {
                postToIframes('play');
                return 'no_media_play';
            }
            return 'no_media_play';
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
                try {
                    var realPause = window.__webtubeOrigPause || media.pause;
                    realPause.call(media);
                } catch (e) {}
                return 'paused';
            }
            if (!media && clickFirst(['.ytp-play-button[aria-label*="Pause"]', '[aria-label="Pause video"]', '[aria-label="Pause"]'])) {
                return 'paused';
            }
            if (!media && hasCrossOriginIframes()) {
                postToIframes('pause');
                return 'no_media_pause';
            }
            return 'no_media_pause';
        }
    """.trimIndent()

    val js = when (action) {
        BackgroundMediaService.ACTION_PLAY -> """
            (function() {
                try {
                    window.__webtubeUserPaused = false;
                    $findMediaFn
                    return tryPlayMedia(findBestMedia());
                } catch (e) {}
                return 'no_media_play';
            })();
        """.trimIndent()

        BackgroundMediaService.ACTION_PAUSE -> """
            (function() {
                try {
                    window.__webtubeUserPaused = true;
                    window.__webtubeMiniActive = false;
                    window.__webtubeMiniGuardActive = false;
                    $findMediaFn
                    return tryPauseMedia(findBestMedia());
                } catch (e) {}
                return 'no_media_pause';
            })();
        """.trimIndent()

        BackgroundMediaService.ACTION_PLAY_PAUSE -> """
            (function() {
                try {
                    $findMediaFn
                    var media = findBestMedia();
                    if (media) {
                        if (media.paused || media.ended) {
                            window.__webtubeUserPaused = false;
                            return tryPlayMedia(media);
                        } else {
                            window.__webtubeUserPaused = true;
                            window.__webtubeMiniActive = false;
                            window.__webtubeMiniGuardActive = false;
                            return tryPauseMedia(media);
                        }
                    }
                    if (clickFirst(['.ytp-play-button', 'button.player-control-play-pause-icon', '[aria-label="Play"]', '[aria-label="Pause"]'])) {
                        return 'pending_play';
                    }
                    if (hasCrossOriginIframes()) {
                        return 'no_media_toggle';
                    }
                } catch (e) {}
                return 'no_media_toggle';
            })();
        """.trimIndent()

        BackgroundMediaService.ACTION_NEXT -> """
            (function() {
                try {
                    window.__webtubeUserPaused = false;
                    $findMediaFn
                    var currentVid = '';
                    try {
                        var cm = (window.location.href || '').match(/[?&]v=([a-zA-Z0-9_-]{11})/);
                        if (cm && cm[1]) currentVid = cm[1];
                    } catch (ce) {}
                    if (clickFirst([
                        '.ytp-next-button',
                        'button[aria-label*="Next video" i]',
                        'button[aria-label*="Next track" i]',
                        'button[aria-label*="Next" i]',
                        '.player-control-prev-next-icon[aria-label*="Next" i]',
                        'ytm-mobile-player-controls button[aria-label*="Next" i]'
                    ])) {
                        return 'next';
                    }
                    if (clickEpisodeLink(true)) {
                        return 'next';
                    }
                    var nextCandidates = document.querySelectorAll(
                        'ytm-compact-autoplay-renderer a[href*="/watch"], ytm-item-section-renderer ytm-video-with-context-renderer a[href*="/watch"], ytd-watch-next-secondary-results-renderer a[href*="/watch"]'
                    );
                    for (var n = 0; n < nextCandidates.length; n++) {
                        var href = nextCandidates[n].getAttribute('href') || '';
                        if (href && (!currentVid || href.indexOf(currentVid) === -1)) {
                            nextCandidates[n].click();
                            return 'next';
                        }
                    }
                    var mp = document.getElementById('movie_player');
                    if (mp && typeof mp.getPlaylist === 'function' && typeof mp.nextVideo === 'function') {
                        var pl = mp.getPlaylist();
                        if (pl && pl.length > 1) {
                            mp.nextVideo();
                            return 'next';
                        }
                    }
                    var media = findBestMedia();
                    if (media && isFinite(media.duration)) {
                        media.currentTime = Math.min(media.duration, media.currentTime + 10);
                    } else if (hasCrossOriginIframes()) {
                        postToIframes('next');
                    }
                } catch (e) {}
                return 'next';
            })();
        """.trimIndent()

        BackgroundMediaService.ACTION_PREVIOUS -> """
            (function() {
                try {
                    window.__webtubeUserPaused = false;
                    $findMediaFn
                    if (clickFirst([
                        '.ytp-prev-button',
                        'button[aria-label*="Previous video" i]',
                        'button[aria-label*="Previous track" i]',
                        'button[aria-label*="Previous" i]',
                        '.player-control-prev-next-icon[aria-label*="Prev" i]',
                        'ytm-mobile-player-controls button[aria-label*="Prev" i]'
                    ])) {
                        return 'previous';
                    }
                    if (clickEpisodeLink(false)) {
                        return 'previous';
                    }
                    var media = findBestMedia();
                    if (media && media.currentTime > 5) {
                        media.currentTime = 0;
                        tryPlayMedia(media);
                        return 'previous';
                    }
                    var mp = document.getElementById('movie_player');
                    if (mp && typeof mp.getPlaylistIndex === 'function' && typeof mp.previousVideo === 'function') {
                        if (mp.getPlaylistIndex() > 0) {
                            mp.previousVideo();
                            return 'previous';
                        }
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
            "playing" -> {
                BackgroundMediaService.isUserPausedByControl = false
                BackgroundMediaService.updateMediaPlaybackState(context, isPlaying = true)
                onPlayStateChanged?.invoke(true)
            }
            "paused" -> {
                BackgroundMediaService.isUserPausedByControl = true
                BackgroundMediaService.updateMediaPlaybackState(context, isPlaying = false)
                onPlayStateChanged?.invoke(false)
            }
            "no_media_play" -> {
                dispatchCrossOriginIframeMediaAction(webView, shouldPlay = true, context = context)
                onPlayStateChanged?.invoke(true)
            }
            "no_media_pause" -> {
                dispatchCrossOriginIframeMediaAction(webView, shouldPlay = false, context = context)
                onPlayStateChanged?.invoke(false)
            }
            "no_media_toggle" -> {
                val targetShouldPlay = BackgroundMediaService.currentIsPlaying
                dispatchCrossOriginIframeMediaAction(webView, shouldPlay = targetShouldPlay, context = context)
                onPlayStateChanged?.invoke(targetShouldPlay)
            }
            "pending_play" -> {
                BackgroundMediaService.isUserPausedByControl = false
                // Re-probe after async play() settles so MediaSession reflects actual DOM state
                webView.postDelayed({
                    probeActivePlayingVideoUrl(
                        webView = webView,
                        onDetectedVideoUrl = {},
                        context = context,
                        onPlayStateChanged = onPlayStateChanged
                    )
                }, 300L)
            }
        }
    }
}

/**
 * Fallback media control for cross-origin iframe video players (such as AnimeSalt embeds)
 * where top-frame JavaScript cannot read the iframe's `<video>` element directly due to SOP.
 * Combines Chromium direct media key dispatch, postMessage commands, and WebView lifecycle
 * suspend/resume so Bluetooth earbuds and lockscreen controls reliably pause/play audio.
 */
private fun dispatchCrossOriginIframeMediaAction(
    webView: WebView,
    shouldPlay: Boolean,
    context: Context
) {
    try {
        val cmd = if (shouldPlay) "play" else "pause"
        val ytFunc = if (shouldPlay) "playVideo" else "pauseVideo"
        val postMsgJs = """
            (function() {
                try {
                    var frames = document.querySelectorAll('iframe');
                    for (var i = 0; i < frames.length; i++) {
                        var w = frames[i].contentWindow;
                        if (!w) continue;
                        try { w.postMessage(JSON.stringify({ event: 'command', func: '$ytFunc', args: [] }), '*'); } catch (e) {}
                        try { w.postMessage(JSON.stringify({ method: '$cmd' }), '*'); } catch (e) {}
                        try { w.postMessage({ type: '$cmd', action: '$cmd', command: '$cmd' }, '*'); } catch (e) {}
                        try { w.postMessage('$cmd', '*'); } catch (e) {}
                    }
                } catch (e) {}
            })();
        """.trimIndent()
        val now = SystemClock.uptimeMillis()
        val keyCode = if (shouldPlay) KeyEvent.KEYCODE_MEDIA_PLAY else KeyEvent.KEYCODE_MEDIA_PAUSE
        if (shouldPlay) {
            BackgroundMediaService.isUserPausedByControl = false
            webView.settings.mediaPlaybackRequiresUserGesture = false
            webView.onResume()
            webView.resumeTimers()
            webView.evaluateJavascript(postMsgJs, null)
            webView.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
            webView.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
            BackgroundMediaService.updateMediaPlaybackState(context, isPlaying = true)
        } else {
            BackgroundMediaService.isUserPausedByControl = true
            webView.evaluateJavascript(postMsgJs, null)
            webView.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
            webView.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
            webView.onPause()
            BackgroundMediaService.updateMediaPlaybackState(context, isPlaying = false)
        }
    } catch (_: Throwable) {
    }
}

