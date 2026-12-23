package com.example.viewmodel

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.model.AdvancedPlayerSettings
import com.example.model.AutoUpdateDialogState
import com.example.model.PinnedPage
import com.example.model.PortalWebState
import com.example.model.RssChannel
import com.example.model.RssVideoItem
import com.example.model.ScreenDestination
import com.example.model.SleepTimerOption
import com.example.model.SponsorBlockCategory
import com.example.model.ToolbarActionId
import com.example.model.TubeDeckUiState
import com.example.model.WatchHistoryItem
import com.example.model.WatchlistItem
import com.example.model.WebPortal
import com.example.model.YT_ULTRA_DOWNLOADER_URL
import com.example.service.BackgroundMediaService
import com.example.util.AccountSessionManager
import com.example.util.DriveFolderCheckResult
import com.example.util.DriveUpdateHelper
import com.example.util.NetworkUtils
import com.example.util.WebCacheCleaner
import com.example.util.YouTubeRssHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

class TubeDeckViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private var autoUpdateJob: Job? = null
    private var sleepTimerJob: Job? = null

    private val _uiState = MutableStateFlow(loadInitialState())
    val uiState: StateFlow<TubeDeckUiState> = _uiState.asStateFlow()

    private fun loadInitialState(): TubeDeckUiState {
        val isDark = prefs.getBoolean(KEY_DARK_THEME, true)
        val isAdBlock = prefs.getBoolean(KEY_AD_BLOCK_ENABLED, true)
        val isBgPlay = prefs.getBoolean(KEY_BG_PLAY_ENABLED, true)
        val isLandscape = prefs.getBoolean(KEY_LANDSCAPE_MODE, false)
        val syncWebDark = prefs.getBoolean(KEY_SYNC_WEB_DARK, true)
        val smartStudioDesktop = prefs.getBoolean(KEY_SMART_STUDIO_DESKTOP, true)
        val lastYtUrl = prefs.getString(KEY_LAST_YT_URL, WebPortal.YOUTUBE_MOBILE.baseUrl)
            ?: WebPortal.YOUTUBE_MOBILE.baseUrl
        val lastStudioUrl = prefs.getString(KEY_LAST_STUDIO_URL, WebPortal.YOUTUBE_STUDIO.baseUrl)
            ?: WebPortal.YOUTUBE_STUDIO.baseUrl
        val lastAnimeSaltUrl = prefs.getString(KEY_LAST_ANIMESALT_URL, WebPortal.ANIMESALT.baseUrl)
            ?: WebPortal.ANIMESALT.baseUrl
        val lastGameSnacksUrl = prefs.getString(KEY_LAST_GAMESNACKS_URL, WebPortal.GAMESNACKS.baseUrl)
            ?: WebPortal.GAMESNACKS.baseUrl
        val lastYtMusicUrl = prefs.getString(KEY_LAST_YTMUSIC_URL, WebPortal.YOUTUBE_MUSIC.baseUrl)
            ?: WebPortal.YOUTUBE_MUSIC.baseUrl
        val visiblePortals = loadVisiblePortals()
        val pinned = loadPinnedPages()
        val advSettings = loadAdvancedSettings()
        val history = loadWatchHistory()
        val watchlist = loadWatchlist()
        val rssChannels = loadRssChannels()
        val toolbarOrder = ToolbarActionId.parseOrder(prefs.getString(KEY_TOOLBAR_ORDER, null))

        val initialAccountState = AccountSessionManager.loadState(getApplication(), isGuestMode = false)
        if (!initialAccountState.isGuestMode && initialAccountState.activeAccountId != null) {
            AccountSessionManager.restoreSavedSessionIfLiveMissing(
                context = getApplication(),
                accountId = initialAccountState.activeAccountId,
                isGuestMode = false
            )
        }
        return TubeDeckUiState(
            currentDestination = ScreenDestination.AppSelector,
            isDarkTheme = isDark,
            isAdBlockEnabled = isAdBlock,
            isBackgroundPlayEnabled = isBgPlay,
            isLandscapeMode = isLandscape,
            syncWebDarkTheme = syncWebDark,
            smartStudioDesktopMode = smartStudioDesktop,
            youtubeWebState = PortalWebState(
                currentUrl = WebPortal.YOUTUBE_MOBILE.baseUrl,
                pageTitle = WebPortal.YOUTUBE_MOBILE.title,
                isDesktopMode = false
            ),
            studioWebState = PortalWebState(
                currentUrl = WebPortal.YOUTUBE_STUDIO.baseUrl,
                pageTitle = WebPortal.YOUTUBE_STUDIO.title,
                isDesktopMode = smartStudioDesktop
            ),
            animeSaltWebState = PortalWebState(
                currentUrl = WebPortal.ANIMESALT.baseUrl,
                pageTitle = WebPortal.ANIMESALT.title,
                isDesktopMode = false
            ),
            gameSnacksWebState = PortalWebState(
                currentUrl = WebPortal.GAMESNACKS.baseUrl,
                pageTitle = WebPortal.GAMESNACKS.title,
                isDesktopMode = false
            ),
            youtubeMusicWebState = PortalWebState(
                currentUrl = WebPortal.YOUTUBE_MUSIC.baseUrl,
                pageTitle = WebPortal.YOUTUBE_MUSIC.title,
                isDesktopMode = false
            ),
            lastVisitedYoutubeUrl = lastYtUrl,
            lastVisitedStudioUrl = lastStudioUrl,
            lastVisitedAnimeSaltUrl = lastAnimeSaltUrl,
            lastVisitedGameSnacksUrl = lastGameSnacksUrl,
            lastVisitedYoutubeMusicUrl = lastYtMusicUrl,
            visiblePortals = visiblePortals,
            pinnedPages = pinned,
            advancedSettings = advSettings,
            watchHistory = history,
            watchlist = watchlist,
            rssChannels = rssChannels,
            toolbarOrder = toolbarOrder,
            accountCenterState = initialAccountState
        )
    }

    fun handleLaunchIntent(intent: android.content.Intent?) {
        if (intent == null) return
        val portalId = intent.getStringExtra(com.example.util.ShortcutHelper.EXTRA_PORTAL_ID)
            ?: intent.data?.let { uri ->
                val host = uri.host?.lowercase().orEmpty()
                when {
                    host.contains("music.youtube") -> "youtube_music"
                    host.contains("youtube") -> if (host.contains("studio")) "youtube_studio" else "youtube_mobile"
                    host.contains("animesalt") -> "animesalt"
                    host.contains("gamesnacks") -> "gamesnacks"
                    else -> null
                }
            }
        val customUrl = intent.getStringExtra(com.example.util.ShortcutHelper.EXTRA_PORTAL_URL)
            ?: intent.data?.toString()
        if (portalId != null) {
            val portal = WebPortal.fromId(portalId)
            selectPortal(portal, customUrl)
        }
    }

    fun toggleTheme() {
        val nextDark = !_uiState.value.isDarkTheme
        prefs.edit { putBoolean(KEY_DARK_THEME, nextDark) }

        _uiState.update { state ->
            state.copy(
                isDarkTheme = nextDark,
                youtubeWebState = state.youtubeWebState.copy(
                    themeSyncTrigger = state.youtubeWebState.themeSyncTrigger + 1
                ),
                studioWebState = state.studioWebState.copy(
                    themeSyncTrigger = state.studioWebState.themeSyncTrigger + 1
                ),
                animeSaltWebState = state.animeSaltWebState.copy(
                    themeSyncTrigger = state.animeSaltWebState.themeSyncTrigger + 1
                ),
                gameSnacksWebState = state.gameSnacksWebState.copy(
                    themeSyncTrigger = state.gameSnacksWebState.themeSyncTrigger + 1
                ),
                youtubeMusicWebState = state.youtubeMusicWebState.copy(
                    themeSyncTrigger = state.youtubeMusicWebState.themeSyncTrigger + 1
                ),
                statusBannerMessage = if (nextDark) "Switched to Dark Theme" else "Switched to Light Theme"
            )
        }
    }

    fun toggleAdBlock() {
        val nextAdBlock = !_uiState.value.isAdBlockEnabled
        prefs.edit { putBoolean(KEY_AD_BLOCK_ENABLED, nextAdBlock) }

        _uiState.update { state ->
            state.copy(
                isAdBlockEnabled = nextAdBlock,
                youtubeWebState = state.youtubeWebState.copy(
                    adBlockSyncTrigger = state.youtubeWebState.adBlockSyncTrigger + 1
                ),
                studioWebState = state.studioWebState.copy(
                    adBlockSyncTrigger = state.studioWebState.adBlockSyncTrigger + 1
                ),
                animeSaltWebState = state.animeSaltWebState.copy(
                    adBlockSyncTrigger = state.animeSaltWebState.adBlockSyncTrigger + 1
                ),
                gameSnacksWebState = state.gameSnacksWebState.copy(
                    adBlockSyncTrigger = state.gameSnacksWebState.adBlockSyncTrigger + 1
                ),
                youtubeMusicWebState = state.youtubeMusicWebState.copy(
                    adBlockSyncTrigger = state.youtubeMusicWebState.adBlockSyncTrigger + 1
                ),
                statusBannerMessage = if (nextAdBlock) "Ad Removal Enabled" else "Ad Removal Disabled"
            )
        }
    }

    fun toggleBackgroundPlay() {
        val nextBgPlay = !_uiState.value.isBackgroundPlayEnabled
        prefs.edit { putBoolean(KEY_BG_PLAY_ENABLED, nextBgPlay) }

        _uiState.update { state ->
            state.copy(
                isBackgroundPlayEnabled = nextBgPlay,
                youtubeWebState = state.youtubeWebState.copy(
                    bgPlaySyncTrigger = state.youtubeWebState.bgPlaySyncTrigger + 1
                ),
                studioWebState = state.studioWebState.copy(
                    bgPlaySyncTrigger = state.studioWebState.bgPlaySyncTrigger + 1
                ),
                animeSaltWebState = state.animeSaltWebState.copy(
                    bgPlaySyncTrigger = state.animeSaltWebState.bgPlaySyncTrigger + 1
                ),
                gameSnacksWebState = state.gameSnacksWebState.copy(
                    bgPlaySyncTrigger = state.gameSnacksWebState.bgPlaySyncTrigger + 1
                ),
                youtubeMusicWebState = state.youtubeMusicWebState.copy(
                    bgPlaySyncTrigger = state.youtubeMusicWebState.bgPlaySyncTrigger + 1
                ),
                statusBannerMessage = if (nextBgPlay) {
                    "Screen-Off Media Play Enabled"
                } else {
                    "Screen-Off Media Play Disabled"
                }
            )
        }
    }

    fun toggleLandscapeMode() {
        setLandscapeMode(!_uiState.value.isLandscapeMode)
    }

    fun setLandscapeMode(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_LANDSCAPE_MODE, enabled) }
        _uiState.update { state ->
            state.copy(
                isLandscapeMode = enabled,
                statusBannerMessage = if (enabled) {
                    "Landscape Mode Enabled"
                } else {
                    "Portrait / Auto Orientation Enabled"
                }
            )
        }
    }

    fun onVideoUrlDetected(portal: WebPortal, videoUrl: String) {
        if (videoUrl.isBlank()) return
        val normalized = normalizeShareableVideoUrl(videoUrl)
        _uiState.update { state ->
            when (portal) {
                WebPortal.YOUTUBE_MOBILE -> state.copy(
                    youtubeWebState = state.youtubeWebState.copy(
                        lastDetectedVideoUrl = normalized
                    )
                )
                WebPortal.YOUTUBE_STUDIO -> state.copy(
                    studioWebState = state.studioWebState.copy(
                        lastDetectedVideoUrl = normalized
                    )
                )
                WebPortal.ANIMESALT -> state.copy(
                    animeSaltWebState = state.animeSaltWebState.copy(
                        lastDetectedVideoUrl = normalized
                    )
                )
                WebPortal.GAMESNACKS -> state.copy(
                    gameSnacksWebState = state.gameSnacksWebState.copy(
                        lastDetectedVideoUrl = normalized
                    )
                )
                WebPortal.YOUTUBE_MUSIC -> state.copy(
                    youtubeMusicWebState = state.youtubeMusicWebState.copy(
                        lastDetectedVideoUrl = normalized
                    )
                )
            }
        }
    }

    /**
     * Copies the active playing video link (or current YouTube URL) to the clipboard
     * and opens https://www.snapyt.app/ in a floating window.
     */
    fun copyVideoLinkAndOpenDownloader(explicitVideoUrl: String? = null) {
        val state = _uiState.value
        val activePortalUrl = when (val dest = state.currentDestination) {
            is ScreenDestination.WebPortalScreen -> when (dest.portal) {
                WebPortal.YOUTUBE_MOBILE -> {
                    state.youtubeWebState.currentUrl
                        .takeIf { isYouTubeVideoOrShortsUrl(it) }
                        ?: state.youtubeWebState.lastDetectedVideoUrl.ifBlank {
                            state.youtubeWebState.currentUrl
                        }
                }
                WebPortal.YOUTUBE_STUDIO -> {
                    state.studioWebState.lastDetectedVideoUrl.ifBlank {
                        state.studioWebState.currentUrl
                    }
                }
                WebPortal.ANIMESALT -> {
                    state.animeSaltWebState.lastDetectedVideoUrl.ifBlank {
                        state.animeSaltWebState.currentUrl
                    }
                }
                WebPortal.GAMESNACKS -> {
                    state.gameSnacksWebState.lastDetectedVideoUrl.ifBlank {
                        state.gameSnacksWebState.currentUrl
                    }
                }
                WebPortal.YOUTUBE_MUSIC -> {
                    state.youtubeMusicWebState.currentUrl
                        .takeIf { isYouTubeVideoOrShortsUrl(it) }
                        ?: state.youtubeMusicWebState.lastDetectedVideoUrl.ifBlank {
                            state.youtubeMusicWebState.currentUrl
                        }
                }
            }
            is ScreenDestination.AppSelector -> {
                state.youtubeWebState.lastDetectedVideoUrl.ifBlank {
                    state.lastVisitedYoutubeUrl
                }
            }
        }

        val activeTitle = when (val dest = state.currentDestination) {
            is ScreenDestination.WebPortalScreen -> when (dest.portal) {
                WebPortal.YOUTUBE_MOBILE -> state.youtubeWebState.pageTitle
                WebPortal.YOUTUBE_STUDIO -> state.studioWebState.pageTitle
                WebPortal.ANIMESALT -> state.animeSaltWebState.pageTitle
                WebPortal.GAMESNACKS -> state.gameSnacksWebState.pageTitle
                WebPortal.YOUTUBE_MUSIC -> state.youtubeMusicWebState.pageTitle
            }
            is ScreenDestination.AppSelector -> state.youtubeWebState.pageTitle
        }

        val rawUrl = explicitVideoUrl?.takeIf { it.isNotBlank() }
            ?: activePortalUrl.ifBlank { WebPortal.YOUTUBE_MOBILE.baseUrl }
        val videoLinkToCopy = normalizeShareableVideoUrl(rawUrl)

        copyTextToClipboard(videoLinkToCopy)

        _uiState.update { current ->
            current.copy(
                isDownloaderWindowOpen = true,
                isDownloadSheetOpen = false,
                downloadTargetUrl = videoLinkToCopy,
                downloadTargetTitle = activeTitle.ifBlank { "YouTube Media" },
                copiedVideoUrl = videoLinkToCopy,
                downloaderTargetUrl = YT_ULTRA_DOWNLOADER_URL,
                statusBannerMessage = null
            )
        }
    }

    fun openDownloadSheet(url: String? = null, title: String? = null) {
        copyVideoLinkAndOpenDownloader(explicitVideoUrl = url)
        if (!title.isNullOrBlank()) {
            _uiState.update { it.copy(downloadTargetTitle = title) }
        }
    }

    fun closeDownloaderWindow() {
        _uiState.update { current ->
            current.copy(
                isDownloaderWindowOpen = false,
                isDownloadSheetOpen = false
            )
        }
    }

    fun openAdvancedSheet() {
        _uiState.update { it.copy(isAdvancedSheetOpen = true) }
    }

    fun closeAdvancedSheet() {
        _uiState.update { it.copy(isAdvancedSheetOpen = false) }
    }

    private fun copyTextToClipboard(text: String) {
        try {
            val clipboard = getApplication<Application>()
                .getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clip = ClipData.newPlainText("YouTube Video Link", text)
            clipboard?.setPrimaryClip(clip)
        } catch (_: Throwable) {
        }
    }

    private fun isYouTubeVideoOrShortsUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("/watch") || lower.contains("/shorts/") || lower.contains("youtu.be/")
    }

    private fun normalizeShareableVideoUrl(url: String): String {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return WebPortal.YOUTUBE_MOBILE.baseUrl
        return trimmed.replaceFirst("://m.youtube.com/watch", "://www.youtube.com/watch")
            .replaceFirst("://m.youtube.com/shorts/", "://www.youtube.com/shorts/")
    }

    fun selectPortal(portal: WebPortal, targetUrl: String? = null) {
        val resolvedUrl = targetUrl ?: portal.baseUrl
        val isOnline = NetworkUtils.isInternetAvailable(getApplication())
        val offlineMsg = "Unable to reach this site without an internet connection. Check your Wi-Fi or mobile data and tap Retry."
        _uiState.update { state ->
            val updatedYoutubeState = if (portal == WebPortal.YOUTUBE_MOBILE) {
                state.youtubeWebState.copy(
                    currentUrl = resolvedUrl,
                    pendingNavigationUrl = resolvedUrl,
                    hasError = !isOnline,
                    errorMessage = if (!isOnline) offlineMsg else null
                )
            } else {
                state.youtubeWebState
            }

            val updatedStudioState = if (portal == WebPortal.YOUTUBE_STUDIO) {
                state.studioWebState.copy(
                    currentUrl = resolvedUrl,
                    pendingNavigationUrl = resolvedUrl,
                    isDesktopMode = state.smartStudioDesktopMode,
                    hasError = !isOnline,
                    errorMessage = if (!isOnline) offlineMsg else null
                )
            } else {
                state.studioWebState
            }

            val updatedAnimeSaltState = if (portal == WebPortal.ANIMESALT) {
                state.animeSaltWebState.copy(
                    currentUrl = resolvedUrl,
                    pendingNavigationUrl = resolvedUrl,
                    hasError = !isOnline,
                    errorMessage = if (!isOnline) offlineMsg else null
                )
            } else {
                state.animeSaltWebState
            }

            val updatedGameSnacksState = if (portal == WebPortal.GAMESNACKS) {
                state.gameSnacksWebState.copy(
                    currentUrl = resolvedUrl,
                    pendingNavigationUrl = resolvedUrl,
                    hasError = !isOnline,
                    errorMessage = if (!isOnline) offlineMsg else null
                )
            } else {
                state.gameSnacksWebState
            }

            val updatedYoutubeMusicState = if (portal == WebPortal.YOUTUBE_MUSIC) {
                state.youtubeMusicWebState.copy(
                    currentUrl = resolvedUrl,
                    pendingNavigationUrl = resolvedUrl,
                    hasError = !isOnline,
                    errorMessage = if (!isOnline) offlineMsg else null
                )
            } else {
                state.youtubeMusicWebState
            }

            state.copy(
                currentDestination = ScreenDestination.WebPortalScreen(
                    portal = portal,
                    initialUrl = resolvedUrl
                ),
                youtubeWebState = updatedYoutubeState,
                studioWebState = updatedStudioState,
                animeSaltWebState = updatedAnimeSaltState,
                gameSnacksWebState = updatedGameSnacksState,
                youtubeMusicWebState = updatedYoutubeMusicState,
                statusBannerMessage = if (!isOnline) "YOU ARE OFFLINE" else null
            )
        }
    }

    fun returnToAppSelector() {
        captureActiveAccountSession()
        _uiState.update { state ->
            state.copy(
                currentDestination = ScreenDestination.AppSelector,
                statusBannerMessage = null
            )
        }
    }

    fun captureActiveAccountSession() {
        val currentAccount = _uiState.value.accountCenterState
        if (currentAccount.isGuestMode || currentAccount.activeAccountId.isNullOrBlank()) {
            return
        }
        val app = getApplication<Application>()
        val captured = AccountSessionManager.captureCurrentSessionForAccount(
            context = app,
            accountId = currentAccount.activeAccountId,
            isGuestMode = false
        )
        if (captured) {
            val refreshed = AccountSessionManager.loadState(app, isGuestMode = false)
            _uiState.update { state ->
                if (state.accountCenterState.isGuestMode) state else state.copy(accountCenterState = refreshed)
            }
        }
    }

    fun addAccount(label: String, openSignIn: Boolean = true) {
        val app = getApplication<Application>()
        val current = _uiState.value.accountCenterState
        val updatedState = AccountSessionManager.createAndActivateAccount(
            context = app,
            requestedLabel = label,
            currentActiveAccountId = current.activeAccountId,
            currentlyInGuestMode = current.isGuestMode
        )
        val createdLabel = updatedState.activeAccount?.label ?: "Account"
        _uiState.update { state ->
            state.copy(
                accountCenterState = updatedState,
                youtubeWebState = state.youtubeWebState.copy(
                    reloadTrigger = state.youtubeWebState.reloadTrigger + 1
                ),
                studioWebState = state.studioWebState.copy(
                    reloadTrigger = state.studioWebState.reloadTrigger + 1
                ),
                animeSaltWebState = state.animeSaltWebState.copy(
                    reloadTrigger = state.animeSaltWebState.reloadTrigger + 1
                ),
                gameSnacksWebState = state.gameSnacksWebState.copy(
                    reloadTrigger = state.gameSnacksWebState.reloadTrigger + 1
                ),
                youtubeMusicWebState = state.youtubeMusicWebState.copy(
                    reloadTrigger = state.youtubeMusicWebState.reloadTrigger + 1
                ),
                statusBannerMessage = "Switched to $createdLabel • Sign in to save session"
            )
        }
        if (openSignIn) {
            selectPortal(WebPortal.YOUTUBE_MOBILE, AccountSessionManager.GOOGLE_SIGN_IN_URL)
        }
    }

    fun switchAccount(accountId: String) {
        val app = getApplication<Application>()
        val current = _uiState.value.accountCenterState
        val updatedState = AccountSessionManager.switchToAccount(
            context = app,
            targetAccountId = accountId,
            currentActiveAccountId = current.activeAccountId,
            currentlyInGuestMode = current.isGuestMode
        )
        val activeLabel = updatedState.activeAccount?.label ?: "Account"
        val restoredLastYt = prefs.getString(KEY_LAST_YT_URL, WebPortal.YOUTUBE_MOBILE.baseUrl)
            ?: WebPortal.YOUTUBE_MOBILE.baseUrl
        val restoredLastStudio = prefs.getString(KEY_LAST_STUDIO_URL, WebPortal.YOUTUBE_STUDIO.baseUrl)
            ?: WebPortal.YOUTUBE_STUDIO.baseUrl
        val restoredLastAnime = prefs.getString(KEY_LAST_ANIMESALT_URL, WebPortal.ANIMESALT.baseUrl)
            ?: WebPortal.ANIMESALT.baseUrl
        val restoredLastGames = prefs.getString(KEY_LAST_GAMESNACKS_URL, WebPortal.GAMESNACKS.baseUrl)
            ?: WebPortal.GAMESNACKS.baseUrl
        val restoredLastMusic = prefs.getString(KEY_LAST_YTMUSIC_URL, WebPortal.YOUTUBE_MUSIC.baseUrl)
            ?: WebPortal.YOUTUBE_MUSIC.baseUrl

        _uiState.update { state ->
            state.copy(
                accountCenterState = updatedState,
                lastVisitedYoutubeUrl = restoredLastYt,
                lastVisitedStudioUrl = restoredLastStudio,
                lastVisitedAnimeSaltUrl = restoredLastAnime,
                lastVisitedGameSnacksUrl = restoredLastGames,
                lastVisitedYoutubeMusicUrl = restoredLastMusic,
                youtubeWebState = state.youtubeWebState.copy(
                    reloadTrigger = state.youtubeWebState.reloadTrigger + 1
                ),
                studioWebState = state.studioWebState.copy(
                    reloadTrigger = state.studioWebState.reloadTrigger + 1
                ),
                animeSaltWebState = state.animeSaltWebState.copy(
                    reloadTrigger = state.animeSaltWebState.reloadTrigger + 1
                ),
                gameSnacksWebState = state.gameSnacksWebState.copy(
                    reloadTrigger = state.gameSnacksWebState.reloadTrigger + 1
                ),
                youtubeMusicWebState = state.youtubeMusicWebState.copy(
                    reloadTrigger = state.youtubeMusicWebState.reloadTrigger + 1
                ),
                statusBannerMessage = "Switched to $activeLabel"
            )
        }
    }

    fun renameAccount(accountId: String, newLabel: String) {
        val app = getApplication<Application>()
        val updatedState = AccountSessionManager.renameAccount(
            context = app,
            accountId = accountId,
            newLabel = newLabel,
            currentlyInGuestMode = _uiState.value.accountCenterState.isGuestMode
        )
        _uiState.update { state ->
            state.copy(
                accountCenterState = updatedState,
                statusBannerMessage = "Account renamed"
            )
        }
    }

    fun removeAccount(accountId: String) {
        val app = getApplication<Application>()
        val current = _uiState.value.accountCenterState
        val wasActive = current.activeAccountId == accountId
        val updatedState = AccountSessionManager.removeAccount(
            context = app,
            accountId = accountId,
            currentlyInGuestMode = current.isGuestMode
        )
        _uiState.update { state ->
            state.copy(
                accountCenterState = updatedState,
                youtubeWebState = if (wasActive && !current.isGuestMode) {
                    state.youtubeWebState.copy(reloadTrigger = state.youtubeWebState.reloadTrigger + 1)
                } else state.youtubeWebState,
                studioWebState = if (wasActive && !current.isGuestMode) {
                    state.studioWebState.copy(reloadTrigger = state.studioWebState.reloadTrigger + 1)
                } else state.studioWebState,
                animeSaltWebState = if (wasActive && !current.isGuestMode) {
                    state.animeSaltWebState.copy(reloadTrigger = state.animeSaltWebState.reloadTrigger + 1)
                } else state.animeSaltWebState,
                gameSnacksWebState = if (wasActive && !current.isGuestMode) {
                    state.gameSnacksWebState.copy(reloadTrigger = state.gameSnacksWebState.reloadTrigger + 1)
                } else state.gameSnacksWebState,
                youtubeMusicWebState = if (wasActive && !current.isGuestMode) {
                    state.youtubeMusicWebState.copy(reloadTrigger = state.youtubeMusicWebState.reloadTrigger + 1)
                } else state.youtubeMusicWebState,
                statusBannerMessage = "Saved account removed"
            )
        }
    }

    fun enterGuestMode() {
        val app = getApplication<Application>()
        val current = _uiState.value.accountCenterState
        val updatedState = AccountSessionManager.enterGuestMode(
            context = app,
            currentActiveAccountId = current.activeAccountId,
            currentlyInGuestMode = current.isGuestMode
        )
        _uiState.update { state ->
            state.copy(
                accountCenterState = updatedState,
                lastVisitedYoutubeUrl = WebPortal.YOUTUBE_MOBILE.baseUrl,
                lastVisitedStudioUrl = WebPortal.YOUTUBE_STUDIO.baseUrl,
                lastVisitedAnimeSaltUrl = WebPortal.ANIMESALT.baseUrl,
                lastVisitedGameSnacksUrl = WebPortal.GAMESNACKS.baseUrl,
                lastVisitedYoutubeMusicUrl = WebPortal.YOUTUBE_MUSIC.baseUrl,
                youtubeWebState = state.youtubeWebState.copy(
                    reloadTrigger = state.youtubeWebState.reloadTrigger + 1
                ),
                studioWebState = state.studioWebState.copy(
                    reloadTrigger = state.studioWebState.reloadTrigger + 1
                ),
                animeSaltWebState = state.animeSaltWebState.copy(
                    reloadTrigger = state.animeSaltWebState.reloadTrigger + 1
                ),
                gameSnacksWebState = state.gameSnacksWebState.copy(
                    reloadTrigger = state.gameSnacksWebState.reloadTrigger + 1
                ),
                youtubeMusicWebState = state.youtubeMusicWebState.copy(
                    reloadTrigger = state.youtubeMusicWebState.reloadTrigger + 1
                ),
                statusBannerMessage = "Guest Mode active • Not saved to app data"
            )
        }
    }

    fun exitGuestMode() {
        val app = getApplication<Application>()
        val current = _uiState.value.accountCenterState
        val updatedState = AccountSessionManager.exitGuestMode(
            context = app,
            restoreAccountId = current.activeAccountId
        )
        val restoredLastYt = prefs.getString(KEY_LAST_YT_URL, WebPortal.YOUTUBE_MOBILE.baseUrl)
            ?: WebPortal.YOUTUBE_MOBILE.baseUrl
        val restoredLastStudio = prefs.getString(KEY_LAST_STUDIO_URL, WebPortal.YOUTUBE_STUDIO.baseUrl)
            ?: WebPortal.YOUTUBE_STUDIO.baseUrl
        val restoredLastAnime = prefs.getString(KEY_LAST_ANIMESALT_URL, WebPortal.ANIMESALT.baseUrl)
            ?: WebPortal.ANIMESALT.baseUrl
        val restoredLastGames = prefs.getString(KEY_LAST_GAMESNACKS_URL, WebPortal.GAMESNACKS.baseUrl)
            ?: WebPortal.GAMESNACKS.baseUrl
        val restoredLastMusic = prefs.getString(KEY_LAST_YTMUSIC_URL, WebPortal.YOUTUBE_MUSIC.baseUrl)
            ?: WebPortal.YOUTUBE_MUSIC.baseUrl
        val banner = updatedState.activeAccount?.let { "Exited Guest Mode • Restored ${it.label}" }
            ?: "Exited Guest Mode • Guest session wiped"

        _uiState.update { state ->
            state.copy(
                accountCenterState = updatedState,
                lastVisitedYoutubeUrl = restoredLastYt,
                lastVisitedStudioUrl = restoredLastStudio,
                lastVisitedAnimeSaltUrl = restoredLastAnime,
                lastVisitedGameSnacksUrl = restoredLastGames,
                lastVisitedYoutubeMusicUrl = restoredLastMusic,
                youtubeWebState = state.youtubeWebState.copy(
                    reloadTrigger = state.youtubeWebState.reloadTrigger + 1
                ),
                studioWebState = state.studioWebState.copy(
                    reloadTrigger = state.studioWebState.reloadTrigger + 1
                ),
                animeSaltWebState = state.animeSaltWebState.copy(
                    reloadTrigger = state.animeSaltWebState.reloadTrigger + 1
                ),
                gameSnacksWebState = state.gameSnacksWebState.copy(
                    reloadTrigger = state.gameSnacksWebState.reloadTrigger + 1
                ),
                youtubeMusicWebState = state.youtubeMusicWebState.copy(
                    reloadTrigger = state.youtubeMusicWebState.reloadTrigger + 1
                ),
                statusBannerMessage = banner
            )
        }
    }

    fun openGoogleSignIn(portal: WebPortal = WebPortal.YOUTUBE_MOBILE) {
        selectPortal(portal, AccountSessionManager.GOOGLE_SIGN_IN_URL)
    }

    fun openGoogleAccountChooser(portal: WebPortal = WebPortal.YOUTUBE_MOBILE) {
        selectPortal(portal, AccountSessionManager.GOOGLE_ACCOUNT_CHOOSER_URL)
    }

    fun triggerReload() {
        val dest = _uiState.value.currentDestination
        val isOnline = NetworkUtils.isInternetAvailable(getApplication())

        if (dest is ScreenDestination.WebPortalScreen) {
            val offlineMsg = "Unable to reach this site without an internet connection. Check your Wi-Fi or mobile data and tap Retry."
            _uiState.update { state ->
                when (dest.portal) {
                    WebPortal.YOUTUBE_MOBILE -> state.copy(
                        youtubeWebState = state.youtubeWebState.copy(
                            hasError = !isOnline,
                            errorMessage = if (!isOnline) offlineMsg else null,
                            reloadTrigger = state.youtubeWebState.reloadTrigger + 1
                        ),
                        statusBannerMessage = if (!isOnline) "YOU ARE OFFLINE — Check connection and retry" else "Reloading YouTube Mobile..."
                    )
                    WebPortal.YOUTUBE_STUDIO -> state.copy(
                        studioWebState = state.studioWebState.copy(
                            hasError = !isOnline,
                            errorMessage = if (!isOnline) offlineMsg else null,
                            reloadTrigger = state.studioWebState.reloadTrigger + 1
                        ),
                        statusBannerMessage = if (!isOnline) "YOU ARE OFFLINE — Check connection and retry" else "Reloading YouTube Studio..."
                    )
                    WebPortal.ANIMESALT -> state.copy(
                        animeSaltWebState = state.animeSaltWebState.copy(
                            hasError = !isOnline,
                            errorMessage = if (!isOnline) offlineMsg else null,
                            reloadTrigger = state.animeSaltWebState.reloadTrigger + 1
                        ),
                        statusBannerMessage = if (!isOnline) "YOU ARE OFFLINE — Check connection and retry" else "Reloading AnimeSalt.cx..."
                    )
                    WebPortal.GAMESNACKS -> state.copy(
                        gameSnacksWebState = state.gameSnacksWebState.copy(
                            hasError = !isOnline,
                            errorMessage = if (!isOnline) offlineMsg else null,
                            reloadTrigger = state.gameSnacksWebState.reloadTrigger + 1
                        ),
                        statusBannerMessage = if (!isOnline) "YOU ARE OFFLINE — Check connection and retry" else "Reloading GameSnacks..."
                    )
                    WebPortal.YOUTUBE_MUSIC -> state.copy(
                        youtubeMusicWebState = state.youtubeMusicWebState.copy(
                            hasError = !isOnline,
                            errorMessage = if (!isOnline) offlineMsg else null,
                            reloadTrigger = state.youtubeMusicWebState.reloadTrigger + 1
                        ),
                        statusBannerMessage = if (!isOnline) "YOU ARE OFFLINE — Check connection and retry" else "Reloading YouTube Music..."
                    )
                }
            }
        } else {
            _uiState.update { state ->
                state.copy(
                    youtubeWebState = state.youtubeWebState.copy(
                        hasError = !isOnline,
                        errorMessage = null,
                        reloadTrigger = state.youtubeWebState.reloadTrigger + 1
                    ),
                    studioWebState = state.studioWebState.copy(
                        hasError = !isOnline,
                        errorMessage = null,
                        reloadTrigger = state.studioWebState.reloadTrigger + 1
                    ),
                    animeSaltWebState = state.animeSaltWebState.copy(
                        hasError = !isOnline,
                        errorMessage = null,
                        reloadTrigger = state.animeSaltWebState.reloadTrigger + 1
                    ),
                    gameSnacksWebState = state.gameSnacksWebState.copy(
                        hasError = !isOnline,
                        errorMessage = null,
                        reloadTrigger = state.gameSnacksWebState.reloadTrigger + 1
                    ),
                    youtubeMusicWebState = state.youtubeMusicWebState.copy(
                        hasError = !isOnline,
                        errorMessage = null,
                        reloadTrigger = state.youtubeMusicWebState.reloadTrigger + 1
                    ),
                    statusBannerMessage = if (!isOnline) "YOU ARE OFFLINE" else "Web portals & session state refreshed"
                )
            }
        }
    }

    fun consumePendingNavigation(portal: WebPortal) {
        _uiState.update { state ->
            when (portal) {
                WebPortal.YOUTUBE_MOBILE -> state.copy(
                    youtubeWebState = state.youtubeWebState.copy(pendingNavigationUrl = null)
                )
                WebPortal.YOUTUBE_STUDIO -> state.copy(
                    studioWebState = state.studioWebState.copy(pendingNavigationUrl = null)
                )
                WebPortal.ANIMESALT -> state.copy(
                    animeSaltWebState = state.animeSaltWebState.copy(pendingNavigationUrl = null)
                )
                WebPortal.GAMESNACKS -> state.copy(
                    gameSnacksWebState = state.gameSnacksWebState.copy(pendingNavigationUrl = null)
                )
                WebPortal.YOUTUBE_MUSIC -> state.copy(
                    youtubeMusicWebState = state.youtubeMusicWebState.copy(pendingNavigationUrl = null)
                )
            }
        }
    }

    fun updateWebPageProgress(
        portal: WebPortal,
        url: String?,
        title: String?,
        isLoading: Boolean,
        progress: Int,
        canGoBack: Boolean,
        canGoForward: Boolean
    ) {
        _uiState.update { state ->
            val currentPortalState = when (portal) {
                WebPortal.YOUTUBE_MOBILE -> state.youtubeWebState
                WebPortal.YOUTUBE_STUDIO -> state.studioWebState
                WebPortal.ANIMESALT -> state.animeSaltWebState
                WebPortal.GAMESNACKS -> state.gameSnacksWebState
                WebPortal.YOUTUBE_MUSIC -> state.youtubeMusicWebState
            }
            val cleanedUrl = url?.takeIf { it.isNotBlank() && it != "about:blank" }
                ?: currentPortalState.currentUrl
            val cleanedTitle = title?.takeIf { it.isNotBlank() && !it.startsWith("http") }
                ?: currentPortalState.pageTitle.ifBlank { portal.title }

            val updatedLastVideoUrl = if (isYouTubeVideoOrShortsUrl(cleanedUrl)) {
                normalizeShareableVideoUrl(cleanedUrl)
            } else {
                currentPortalState.lastDetectedVideoUrl
            }

            val previousLastUrl = when (portal) {
                WebPortal.YOUTUBE_MOBILE -> state.lastVisitedYoutubeUrl
                WebPortal.YOUTUBE_STUDIO -> state.lastVisitedStudioUrl
                WebPortal.ANIMESALT -> state.lastVisitedAnimeSaltUrl
                WebPortal.GAMESNACKS -> state.lastVisitedGameSnacksUrl
                WebPortal.YOUTUBE_MUSIC -> state.lastVisitedYoutubeMusicUrl
            }

            val isGuestMode = state.accountCenterState.isGuestMode

            if (!isGuestMode && cleanedUrl.startsWith("http") && cleanedUrl != previousLastUrl) {
                val prefKey = when (portal) {
                    WebPortal.YOUTUBE_MOBILE -> KEY_LAST_YT_URL
                    WebPortal.YOUTUBE_STUDIO -> KEY_LAST_STUDIO_URL
                    WebPortal.ANIMESALT -> KEY_LAST_ANIMESALT_URL
                    WebPortal.GAMESNACKS -> KEY_LAST_GAMESNACKS_URL
                    WebPortal.YOUTUBE_MUSIC -> KEY_LAST_YTMUSIC_URL
                }
                prefs.edit { putString(prefKey, cleanedUrl) }
            }

            val isErrorPageTitle = title?.contains("Webpage not available", ignoreCase = true) == true ||
                title?.contains("ERR_", ignoreCase = true) == true
            val resolvedHasError = if (isErrorPageTitle) {
                true
            } else {
                currentPortalState.hasError
            }

            val updatedPortalState = currentPortalState.copy(
                currentUrl = cleanedUrl,
                lastDetectedVideoUrl = updatedLastVideoUrl,
                pageTitle = if (isErrorPageTitle) currentPortalState.pageTitle else cleanedTitle,
                isLoading = isLoading,
                progress = progress,
                canGoBack = canGoBack,
                canGoForward = canGoForward,
                hasError = resolvedHasError
            )

            val updatedHistory = if (
                !isGuestMode &&
                state.advancedSettings.recordLocalHistory &&
                (portal == WebPortal.YOUTUBE_MOBILE || portal == WebPortal.YOUTUBE_MUSIC) &&
                isYouTubeVideoOrShortsUrl(cleanedUrl) &&
                !isErrorPageTitle &&
                cleanedTitle.isNotBlank() &&
                !cleanedTitle.equals("YouTube", ignoreCase = true) &&
                !cleanedTitle.equals("YouTube Mobile", ignoreCase = true) &&
                !cleanedTitle.equals("YouTube Music", ignoreCase = true)
            ) {
                val norm = normalizeShareableVideoUrl(cleanedUrl)
                val existing = state.watchHistory.firstOrNull { it.url == norm }
                if (existing != null && existing.title == cleanedTitle) {
                    state.watchHistory
                } else {
                    val entry = WatchHistoryItem(
                        id = existing?.id ?: UUID.randomUUID().toString(),
                        title = cleanedTitle.replace(Regex("\\s*-\\s*YouTube$", RegexOption.IGNORE_CASE), "").trim(),
                        url = norm,
                        timestamp = System.currentTimeMillis()
                    )
                    val list = (listOf(entry) + state.watchHistory.filterNot { it.url == norm }).take(100)
                    saveWatchHistory(list)
                    list
                }
            } else {
                state.watchHistory
            }

            when (portal) {
                WebPortal.YOUTUBE_MOBILE -> state.copy(
                    youtubeWebState = updatedPortalState,
                    lastVisitedYoutubeUrl = if (isGuestMode) state.lastVisitedYoutubeUrl else cleanedUrl,
                    watchHistory = updatedHistory
                )
                WebPortal.YOUTUBE_STUDIO -> state.copy(
                    studioWebState = updatedPortalState,
                    lastVisitedStudioUrl = if (isGuestMode) state.lastVisitedStudioUrl else cleanedUrl
                )
                WebPortal.ANIMESALT -> state.copy(
                    animeSaltWebState = updatedPortalState,
                    lastVisitedAnimeSaltUrl = if (isGuestMode) state.lastVisitedAnimeSaltUrl else cleanedUrl
                )
                WebPortal.GAMESNACKS -> state.copy(
                    gameSnacksWebState = updatedPortalState,
                    lastVisitedGameSnacksUrl = if (isGuestMode) state.lastVisitedGameSnacksUrl else cleanedUrl
                )
                WebPortal.YOUTUBE_MUSIC -> state.copy(
                    youtubeMusicWebState = updatedPortalState,
                    lastVisitedYoutubeMusicUrl = if (isGuestMode) state.lastVisitedYoutubeMusicUrl else cleanedUrl,
                    watchHistory = updatedHistory
                )
            }
        }
    }

    fun onWebPageError(portal: WebPortal, message: String) {
        _uiState.update { state ->
            when (portal) {
                WebPortal.YOUTUBE_MOBILE -> state.copy(
                    youtubeWebState = state.youtubeWebState.copy(
                        isLoading = false,
                        hasError = true,
                        errorMessage = message
                    )
                )
                WebPortal.YOUTUBE_STUDIO -> state.copy(
                    studioWebState = state.studioWebState.copy(
                        isLoading = false,
                        hasError = true,
                        errorMessage = message
                    )
                )
                WebPortal.ANIMESALT -> state.copy(
                    animeSaltWebState = state.animeSaltWebState.copy(
                        isLoading = false,
                        hasError = true,
                        errorMessage = message
                    )
                )
                WebPortal.GAMESNACKS -> state.copy(
                    gameSnacksWebState = state.gameSnacksWebState.copy(
                        isLoading = false,
                        hasError = true,
                        errorMessage = message
                    )
                )
                WebPortal.YOUTUBE_MUSIC -> state.copy(
                    youtubeMusicWebState = state.youtubeMusicWebState.copy(
                        isLoading = false,
                        hasError = true,
                        errorMessage = message
                    )
                )
            }
        }
    }

    fun toggleDesktopModeForActivePortal() {
        val dest = _uiState.value.currentDestination
        if (dest is ScreenDestination.WebPortalScreen) {
            _uiState.update { state ->
                when (dest.portal) {
                    WebPortal.YOUTUBE_MOBILE -> {
                        val nextDesktop = !state.youtubeWebState.isDesktopMode
                        state.copy(
                            youtubeWebState = state.youtubeWebState.copy(
                                isDesktopMode = nextDesktop,
                                reloadTrigger = state.youtubeWebState.reloadTrigger + 1
                            ),
                            statusBannerMessage = if (nextDesktop) "Desktop Mode Enabled" else "Standard Mode Enabled"
                        )
                    }
                    WebPortal.YOUTUBE_STUDIO -> {
                        val nextDesktop = !state.studioWebState.isDesktopMode
                        state.copy(
                            studioWebState = state.studioWebState.copy(
                                isDesktopMode = nextDesktop,
                                reloadTrigger = state.studioWebState.reloadTrigger + 1
                            ),
                            statusBannerMessage = if (nextDesktop) "Studio Desktop Mode Enabled" else "Studio Standard Mode Enabled"
                        )
                    }
                    WebPortal.ANIMESALT -> {
                        val nextDesktop = !state.animeSaltWebState.isDesktopMode
                        state.copy(
                            animeSaltWebState = state.animeSaltWebState.copy(
                                isDesktopMode = nextDesktop,
                                reloadTrigger = state.animeSaltWebState.reloadTrigger + 1
                            ),
                            statusBannerMessage = if (nextDesktop) "Desktop Mode Enabled" else "Standard Mode Enabled"
                        )
                    }
                    WebPortal.GAMESNACKS -> {
                        val nextDesktop = !state.gameSnacksWebState.isDesktopMode
                        state.copy(
                            gameSnacksWebState = state.gameSnacksWebState.copy(
                                isDesktopMode = nextDesktop,
                                reloadTrigger = state.gameSnacksWebState.reloadTrigger + 1
                            ),
                            statusBannerMessage = if (nextDesktop) "Desktop Mode Enabled" else "Standard Mode Enabled"
                        )
                    }
                    WebPortal.YOUTUBE_MUSIC -> {
                        val nextDesktop = !state.youtubeMusicWebState.isDesktopMode
                        state.copy(
                            youtubeMusicWebState = state.youtubeMusicWebState.copy(
                                isDesktopMode = nextDesktop,
                                reloadTrigger = state.youtubeMusicWebState.reloadTrigger + 1
                            ),
                            statusBannerMessage = if (nextDesktop) "Desktop Mode Enabled" else "Standard Mode Enabled"
                        )
                    }
                }
            }
        }
    }

    fun toggleSyncWebDarkTheme(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SYNC_WEB_DARK, enabled) }
        _uiState.update { state ->
            state.copy(
                syncWebDarkTheme = enabled,
                youtubeWebState = state.youtubeWebState.copy(
                    themeSyncTrigger = state.youtubeWebState.themeSyncTrigger + 1
                ),
                studioWebState = state.studioWebState.copy(
                    themeSyncTrigger = state.studioWebState.themeSyncTrigger + 1
                ),
                animeSaltWebState = state.animeSaltWebState.copy(
                    themeSyncTrigger = state.animeSaltWebState.themeSyncTrigger + 1
                ),
                gameSnacksWebState = state.gameSnacksWebState.copy(
                    themeSyncTrigger = state.gameSnacksWebState.themeSyncTrigger + 1
                ),
                youtubeMusicWebState = state.youtubeMusicWebState.copy(
                    themeSyncTrigger = state.youtubeMusicWebState.themeSyncTrigger + 1
                ),
                statusBannerMessage = if (enabled) "Web dark mode sync enabled" else "Web dark mode sync disabled"
            )
        }
    }

    fun toggleSmartStudioDesktopMode(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SMART_STUDIO_DESKTOP, enabled) }
        _uiState.update { state ->
            state.copy(
                smartStudioDesktopMode = enabled,
                studioWebState = state.studioWebState.copy(isDesktopMode = enabled),
                statusBannerMessage = if (enabled) "Smart Studio Desktop Mode active" else "Standard Mode for Studio"
            )
        }
    }

    fun togglePinCurrentPage() {
        val dest = _uiState.value.currentDestination
        if (dest !is ScreenDestination.WebPortalScreen) return

        val portalState = when (dest.portal) {
            WebPortal.YOUTUBE_MOBILE -> _uiState.value.youtubeWebState
            WebPortal.YOUTUBE_STUDIO -> _uiState.value.studioWebState
            WebPortal.ANIMESALT -> _uiState.value.animeSaltWebState
            WebPortal.GAMESNACKS -> _uiState.value.gameSnacksWebState
            WebPortal.YOUTUBE_MUSIC -> _uiState.value.youtubeMusicWebState
        }

        val currentUrl = portalState.currentUrl.ifBlank { dest.portal.baseUrl }
        val existing = _uiState.value.pinnedPages.firstOrNull { it.url == currentUrl }

        val updatedList = if (existing != null) {
            _uiState.value.pinnedPages.filterNot { it.url == currentUrl }
        } else {
            val newPin = PinnedPage(
                id = UUID.randomUUID().toString(),
                title = portalState.pageTitle.ifBlank { dest.portal.title },
                url = currentUrl,
                portal = dest.portal,
                timestamp = System.currentTimeMillis()
            )
            listOf(newPin) + _uiState.value.pinnedPages
        }

        savePinnedPages(updatedList)
        _uiState.update { state ->
            state.copy(
                pinnedPages = updatedList,
                statusBannerMessage = if (existing != null) "Removed from Pinned Pages" else "Pinned to First Screen"
            )
        }
    }

    fun removePinnedPage(id: String) {
        val updatedList = _uiState.value.pinnedPages.filterNot { it.id == id }
        savePinnedPages(updatedList)
        _uiState.update { state ->
            state.copy(
                pinnedPages = updatedList,
                statusBannerMessage = "Removed pinned page"
            )
        }
    }

    fun clearWebCacheAndReset() {
        prefs.edit {
            remove(KEY_LAST_YT_URL)
            remove(KEY_LAST_STUDIO_URL)
            remove(KEY_LAST_ANIMESALT_URL)
            remove(KEY_LAST_GAMESNACKS_URL)
            remove(KEY_LAST_YTMUSIC_URL)
        }

        val currentAccount = _uiState.value.accountCenterState
        val preserveLoginSession = !currentAccount.isGuestMode && currentAccount.activeAccount != null
        if (preserveLoginSession) {
            captureActiveAccountSession()
        }

        val app = getApplication<Application>()
        val report = WebCacheCleaner.burnAllSiteCaches(
            context = app,
            preserveLoginSessions = preserveLoginSession
        )

        _uiState.update { state ->
            state.copy(
                lastVisitedYoutubeUrl = WebPortal.YOUTUBE_MOBILE.baseUrl,
                lastVisitedStudioUrl = WebPortal.YOUTUBE_STUDIO.baseUrl,
                lastVisitedAnimeSaltUrl = WebPortal.ANIMESALT.baseUrl,
                lastVisitedGameSnacksUrl = WebPortal.GAMESNACKS.baseUrl,
                lastVisitedYoutubeMusicUrl = WebPortal.YOUTUBE_MUSIC.baseUrl,
                youtubeWebState = state.youtubeWebState.copy(
                    currentUrl = WebPortal.YOUTUBE_MOBILE.baseUrl,
                    clearCacheTrigger = state.youtubeWebState.clearCacheTrigger + 1,
                    reloadTrigger = state.youtubeWebState.reloadTrigger + 1
                ),
                studioWebState = state.studioWebState.copy(
                    currentUrl = WebPortal.YOUTUBE_STUDIO.baseUrl,
                    clearCacheTrigger = state.studioWebState.clearCacheTrigger + 1,
                    reloadTrigger = state.studioWebState.reloadTrigger + 1
                ),
                animeSaltWebState = state.animeSaltWebState.copy(
                    currentUrl = WebPortal.ANIMESALT.baseUrl,
                    clearCacheTrigger = state.animeSaltWebState.clearCacheTrigger + 1,
                    reloadTrigger = state.animeSaltWebState.reloadTrigger + 1
                ),
                gameSnacksWebState = state.gameSnacksWebState.copy(
                    currentUrl = WebPortal.GAMESNACKS.baseUrl,
                    clearCacheTrigger = state.gameSnacksWebState.clearCacheTrigger + 1,
                    reloadTrigger = state.gameSnacksWebState.reloadTrigger + 1
                ),
                youtubeMusicWebState = state.youtubeMusicWebState.copy(
                    currentUrl = WebPortal.YOUTUBE_MUSIC.baseUrl,
                    clearCacheTrigger = state.youtubeMusicWebState.clearCacheTrigger + 1,
                    reloadTrigger = state.youtubeMusicWebState.reloadTrigger + 1
                ),
                autoUpdateDialogState = if (state.autoUpdateDialogState is AutoUpdateDialogState.ReadyToInstall) {
                    AutoUpdateDialogState.Hidden
                } else {
                    state.autoUpdateDialogState
                },
                statusBannerMessage = if (preserveLoginSession) {
                    "Junks burned • Saved account stayed signed in (${report.formattedSize})"
                } else {
                    "Junks burned • All site caches cleared (${report.formattedSize})"
                }
            )
        }
    }

    fun setPortalVisibility(portal: WebPortal, visible: Boolean) {
        val updated = _uiState.value.visiblePortals.toMutableSet().apply {
            if (visible) add(portal) else remove(portal)
        }.toSet()
        saveVisiblePortals(updated)
        _uiState.update { state ->
            state.copy(visiblePortals = updated)
        }
    }

    fun resetAllPortalsVisible() {
        val all = WebPortal.entries.toSet()
        saveVisiblePortals(all)
        _uiState.update { state ->
            state.copy(
                visiblePortals = all,
                statusBannerMessage = "All portal cards restored"
            )
        }
    }

    fun dismissStatusBanner() {
        _uiState.update { it.copy(statusBannerMessage = null) }
    }

    fun showDownloadStatusMessage(message: String) {
        if (message.isBlank()) return
        _uiState.update { it.copy(statusBannerMessage = message) }
    }

    /**
     * Checks the configured Google Drive update folder for update files.
     * Shows "No update available currently" if no files are detected in the folder,
     * otherwise downloads the update APK and launches the system package installer.
     */
    fun startAutoUpdateCheck(folderUrl: String = DriveUpdateHelper.UPDATE_FOLDER_URL) {
        autoUpdateJob?.cancel()
        val app = getApplication<Application>()
        if (!NetworkUtils.isInternetAvailable(app)) {
            _uiState.update {
                it.copy(
                    autoUpdateDialogState = AutoUpdateDialogState.Error(
                        "Unable to check for updates without an internet connection."
                    )
                )
            }
            return
        }

        _uiState.update { it.copy(autoUpdateDialogState = AutoUpdateDialogState.Checking) }

        autoUpdateJob = viewModelScope.launch {
            try {
                when (val checkResult = DriveUpdateHelper.checkDriveFolderForUpdate(folderUrl)) {
                    is DriveFolderCheckResult.NoUpdateAvailable -> {
                        _uiState.update {
                            it.copy(autoUpdateDialogState = AutoUpdateDialogState.NoUpdateAvailable)
                        }
                    }

                    is DriveFolderCheckResult.Error -> {
                        _uiState.update {
                            it.copy(autoUpdateDialogState = AutoUpdateDialogState.Error(checkResult.message))
                        }
                    }

                    is DriveFolderCheckResult.UpdateAvailable -> {
                        val file = checkResult.file
                        _uiState.update {
                            it.copy(
                                autoUpdateDialogState = AutoUpdateDialogState.Downloading(
                                    fileName = file.name,
                                    bytesDownloaded = 0L,
                                    totalBytes = -1L
                                )
                            )
                        }

                        val downloadResult = DriveUpdateHelper.downloadDriveFile(
                            context = app,
                            file = file,
                            onProgress = { bytesRead, totalBytes ->
                                _uiState.update { current ->
                                    if (current.autoUpdateDialogState is AutoUpdateDialogState.Downloading) {
                                        current.copy(
                                            autoUpdateDialogState = AutoUpdateDialogState.Downloading(
                                                fileName = file.name,
                                                bytesDownloaded = bytesRead,
                                                totalBytes = totalBytes
                                            )
                                        )
                                    } else {
                                        current
                                    }
                                }
                            }
                        )

                        downloadResult.fold(
                            onSuccess = { downloadedFile ->
                                val canInstall = DriveUpdateHelper.canInstallPackages(app)
                                _uiState.update {
                                    it.copy(
                                        autoUpdateDialogState = AutoUpdateDialogState.ReadyToInstall(
                                            fileName = downloadedFile.name,
                                            filePath = downloadedFile.absolutePath,
                                            needsInstallPermission = !canInstall
                                        )
                                    )
                                }
                                if (canInstall) {
                                    DriveUpdateHelper.installApkFile(app, downloadedFile)
                                }
                            },
                            onFailure = { error ->
                                _uiState.update {
                                    it.copy(
                                        autoUpdateDialogState = AutoUpdateDialogState.Error(
                                            error.message?.takeIf { msg -> msg.isNotBlank() }
                                                ?: "Unable to download update file from Google Drive."
                                        )
                                    )
                                }
                            }
                        )
                    }
                }
            } catch (_: CancellationException) {
                // User dismissed/cancelled update check
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        autoUpdateDialogState = AutoUpdateDialogState.Error(
                            t.message?.takeIf { msg -> msg.isNotBlank() }
                                ?: "Update check failed unexpectedly."
                        )
                    )
                }
            }
        }
    }

    fun triggerPendingApkInstall() {
        val readyState = _uiState.value.autoUpdateDialogState as? AutoUpdateDialogState.ReadyToInstall ?: return
        val app = getApplication<Application>()
        val canInstall = DriveUpdateHelper.canInstallPackages(app)
        if (!canInstall) {
            _uiState.update {
                it.copy(autoUpdateDialogState = readyState.copy(needsInstallPermission = true))
            }
            DriveUpdateHelper.launchUnknownSourcesSettings(app)
            return
        }

        val file = File(readyState.filePath)
        val result = DriveUpdateHelper.installApkFile(app, file)
        result.fold(
            onSuccess = {
                _uiState.update {
                    it.copy(
                        autoUpdateDialogState = readyState.copy(needsInstallPermission = false),
                        statusBannerMessage = "Opening installer for ${readyState.fileName}"
                    )
                }
            },
            onFailure = { err ->
                _uiState.update {
                    it.copy(
                        autoUpdateDialogState = AutoUpdateDialogState.Error(
                            err.message?.takeIf { msg -> msg.isNotBlank() }
                                ?: "Unable to launch package installer."
                        )
                    )
                }
            }
        )
    }

    fun refreshInstallPermissionState() {
        val readyState = _uiState.value.autoUpdateDialogState as? AutoUpdateDialogState.ReadyToInstall ?: return
        val app = getApplication<Application>()
        val canInstall = DriveUpdateHelper.canInstallPackages(app)
        if (readyState.needsInstallPermission && canInstall) {
            _uiState.update {
                it.copy(autoUpdateDialogState = readyState.copy(needsInstallPermission = false))
            }
            DriveUpdateHelper.installApkFile(app, File(readyState.filePath))
        }
    }

    fun dismissAutoUpdateDialog() {
        autoUpdateJob?.cancel()
        autoUpdateJob = null
        _uiState.update { it.copy(autoUpdateDialogState = AutoUpdateDialogState.Hidden) }
    }

    private fun loadPinnedPages(): List<PinnedPage> {
        val raw = prefs.getString(KEY_PINNED_PAGES, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            val result = mutableListOf<PinnedPage>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                result.add(
                    PinnedPage(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        title = obj.optString("title", "Saved Page"),
                        url = obj.optString("url", WebPortal.YOUTUBE_MOBILE.baseUrl),
                        portal = WebPortal.fromId(obj.optString("portal", WebPortal.YOUTUBE_MOBILE.id)),
                        timestamp = obj.optLong("timestamp", 0L)
                    )
                )
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun savePinnedPages(pages: List<PinnedPage>) {
        try {
            val array = JSONArray()
            pages.forEach { page ->
                val obj = JSONObject().apply {
                    put("id", page.id)
                    put("title", page.title)
                    put("url", page.url)
                    put("portal", page.portal.id)
                    put("timestamp", page.timestamp)
                }
                array.put(obj)
            }
            prefs.edit { putString(KEY_PINNED_PAGES, array.toString()) }
        } catch (_: Exception) {
        }
    }

    private fun loadVisiblePortals(): Set<WebPortal> {
        if (!prefs.contains(KEY_VISIBLE_PORTALS)) {
            return WebPortal.DEFAULT_VISIBLE_PORTALS
        }
        val raw = prefs.getString(KEY_VISIBLE_PORTALS, null) ?: return WebPortal.DEFAULT_VISIBLE_PORTALS
        if (raw.isBlank()) return emptySet()
        return raw.split(",")
            .mapNotNull { id -> WebPortal.entries.firstOrNull { it.id == id.trim() } }
            .toSet()
    }

    private fun saveVisiblePortals(portals: Set<WebPortal>) {
        prefs.edit {
            putString(KEY_VISIBLE_PORTALS, portals.joinToString(",") { it.id })
        }
    }

    private fun updateAdvancedSettings(transform: (AdvancedPlayerSettings) -> AdvancedPlayerSettings) {
        val next = transform(_uiState.value.advancedSettings)
        saveAdvancedSettings(next)
        _uiState.update { state ->
            state.copy(
                advancedSettings = next,
                extrasSyncTrigger = state.extrasSyncTrigger + 1
            )
        }
    }

    fun setHideShorts(enabled: Boolean) = updateAdvancedSettings { it.copy(hideShorts = enabled) }
    fun setHideComments(enabled: Boolean) = updateAdvancedSettings { it.copy(hideComments = enabled) }
    fun setHideCommunityPosts(enabled: Boolean) = updateAdvancedSettings { it.copy(hideCommunityPosts = enabled) }
    fun setSwipeGesturesEnabled(enabled: Boolean) = updateAdvancedSettings { it.copy(swipeGesturesEnabled = enabled) }
    fun setAudioBoostPercent(percent: Int) = updateAdvancedSettings { it.copy(audioBoostPercent = percent.coerceIn(100, 200)) }
    fun setPlaybackSpeed(speed: Float) = updateAdvancedSettings { it.copy(playbackSpeed = speed.coerceIn(0.5f, 3.0f)) }
    fun setSponsorBlockEnabled(enabled: Boolean) = updateAdvancedSettings { it.copy(sponsorBlockEnabled = enabled) }
    fun setRecordLocalHistory(enabled: Boolean) = updateAdvancedSettings { it.copy(recordLocalHistory = enabled) }

    fun toggleSponsorBlockCategory(category: SponsorBlockCategory) {
        updateAdvancedSettings { current ->
            val next = current.sponsorBlockCategories.toMutableSet().apply {
                if (category in this) remove(category) else add(category)
            }.toSet()
            current.copy(sponsorBlockCategories = next)
        }
    }

    fun addBlockedChannel(name: String) {
        val cleaned = name.trim()
        if (cleaned.isBlank()) return
        updateAdvancedSettings { current ->
            if (current.blockedChannels.any { it.equals(cleaned, ignoreCase = true) }) current
            else current.copy(blockedChannels = current.blockedChannels + cleaned)
        }
        showDownloadStatusMessage("Blocked $cleaned")
    }

    fun removeBlockedChannel(name: String) {
        updateAdvancedSettings { current ->
            current.copy(blockedChannels = current.blockedChannels.filterNot { it.equals(name, ignoreCase = true) })
        }
    }

    fun selectSleepTimer(option: SleepTimerOption) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null

        when (option) {
            SleepTimerOption.OFF -> {
                _uiState.update {
                    it.copy(
                        sleepTimerOption = SleepTimerOption.OFF,
                        sleepTimerRemainingSeconds = 0,
                        statusBannerMessage = "Sleep timer turned off"
                    )
                }
            }

            SleepTimerOption.END_OF_VIDEO -> {
                _uiState.update {
                    it.copy(
                        sleepTimerOption = SleepTimerOption.END_OF_VIDEO,
                        sleepTimerRemainingSeconds = 0,
                        statusBannerMessage = "Sleep timer set for end of video"
                    )
                }
            }

            else -> {
                val totalSeconds = option.minutes * 60
                _uiState.update {
                    it.copy(
                        sleepTimerOption = option,
                        sleepTimerRemainingSeconds = totalSeconds,
                        statusBannerMessage = "Sleep timer set for ${option.label}"
                    )
                }
                sleepTimerJob = viewModelScope.launch {
                    var remaining = totalSeconds
                    while (remaining > 0) {
                        delay(1000L)
                        remaining--
                        _uiState.update { it.copy(sleepTimerRemainingSeconds = remaining) }
                    }
                    BackgroundMediaService.dispatchMediaAction(BackgroundMediaService.ACTION_PAUSE)
                    _uiState.update {
                        it.copy(
                            sleepTimerOption = SleepTimerOption.OFF,
                            sleepTimerRemainingSeconds = 0,
                            statusBannerMessage = "Sleep timer ended — playback paused"
                        )
                    }
                }
            }
        }
    }

    fun onEndOfVideoSleepTriggered() {
        if (_uiState.value.sleepTimerOption == SleepTimerOption.END_OF_VIDEO) {
            BackgroundMediaService.dispatchMediaAction(BackgroundMediaService.ACTION_PAUSE)
            _uiState.update {
                it.copy(
                    sleepTimerOption = SleepTimerOption.OFF,
                    sleepTimerRemainingSeconds = 0,
                    statusBannerMessage = "Playback paused at end of video"
                )
            }
        }
    }

    fun addCurrentVideoToWatchlist() {
        val state = _uiState.value
        val activePortalState = when (val dest = state.currentDestination) {
            is ScreenDestination.WebPortalScreen -> when (dest.portal) {
                WebPortal.YOUTUBE_MOBILE -> state.youtubeWebState
                WebPortal.YOUTUBE_STUDIO -> state.studioWebState
                WebPortal.ANIMESALT -> state.animeSaltWebState
                WebPortal.GAMESNACKS -> state.gameSnacksWebState
                WebPortal.YOUTUBE_MUSIC -> state.youtubeMusicWebState
            }
            ScreenDestination.AppSelector -> state.youtubeWebState
        }
        val targetUrl = normalizeShareableVideoUrl(
            activePortalState.lastDetectedVideoUrl.ifBlank { activePortalState.currentUrl }
        )
        if (!targetUrl.startsWith("http")) {
            showDownloadStatusMessage("Open a video first to save it")
            return
        }
        val existing = state.watchlist.firstOrNull { it.url == targetUrl }
        if (existing != null) {
            showDownloadStatusMessage("Already in Watchlist")
            return
        }
        val entry = WatchlistItem(
            id = UUID.randomUUID().toString(),
            title = activePortalState.pageTitle.ifBlank { "Saved Video" },
            url = targetUrl,
            addedAt = System.currentTimeMillis()
        )
        val updated = listOf(entry) + state.watchlist
        saveWatchlist(updated)
        _uiState.update {
            it.copy(
                watchlist = updated,
                statusBannerMessage = "Saved to Watchlist"
            )
        }
    }

    fun removeWatchlistItem(id: String) {
        val updated = _uiState.value.watchlist.filterNot { it.id == id }
        saveWatchlist(updated)
        _uiState.update { it.copy(watchlist = updated) }
    }

    fun removeHistoryItem(id: String) {
        val updated = _uiState.value.watchHistory.filterNot { it.id == id }
        saveWatchHistory(updated)
        _uiState.update { it.copy(watchHistory = updated) }
    }

    fun clearWatchHistory() {
        saveWatchHistory(emptyList())
        _uiState.update {
            it.copy(
                watchHistory = emptyList(),
                statusBannerMessage = "Local watch history cleared"
            )
        }
    }

    fun addRssChannel(input: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingRss = true, rssError = null) }
            val result = YouTubeRssHelper.fetchChannelFeed(input)
            result.fold(
                onSuccess = { (channel, videos) ->
                    val currentChannels = _uiState.value.rssChannels
                    val updatedChannels = if (currentChannels.any { it.channelId == channel.channelId }) {
                        currentChannels
                    } else {
                        currentChannels + channel
                    }
                    saveRssChannels(updatedChannels)
                    val mergedVideos = (videos + _uiState.value.rssVideos)
                        .distinctBy { it.url }
                        .sortedByDescending { it.publishedAt }
                    _uiState.update {
                        it.copy(
                            rssChannels = updatedChannels,
                            rssVideos = mergedVideos,
                            isRefreshingRss = false,
                            rssError = null,
                            statusBannerMessage = "Subscribed to ${channel.title}"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isRefreshingRss = false,
                            rssError = err.message ?: "Unable to load RSS feed"
                        )
                    }
                }
            )
        }
    }

    fun removeRssChannel(id: String) {
        val updated = _uiState.value.rssChannels.filterNot { it.id == id }
        saveRssChannels(updated)
        _uiState.update { it.copy(rssChannels = updated) }
    }

    fun refreshRssFeeds() {
        val channels = _uiState.value.rssChannels
        if (channels.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingRss = true, rssError = null) }
            val allVideos = mutableListOf<RssVideoItem>()
            var lastError: String? = null
            withContext(Dispatchers.IO) {
                channels.forEach { ch ->
                    YouTubeRssHelper.fetchChannelFeed(ch.feedUrl).fold(
                        onSuccess = { (_, vids) -> allVideos.addAll(vids) },
                        onFailure = { err -> lastError = err.message }
                    )
                }
            }
            _uiState.update {
                it.copy(
                    rssVideos = allVideos.distinctBy { v -> v.url }.sortedByDescending { v -> v.publishedAt },
                    isRefreshingRss = false,
                    rssError = if (allVideos.isEmpty()) lastError else null,
                    statusBannerMessage = "RSS feeds refreshed (${allVideos.size} items)"
                )
            }
        }
    }

    fun moveToolbarAction(action: ToolbarActionId, delta: Int) {
        val current = _uiState.value.toolbarOrder.toMutableList()
        val index = current.indexOf(action)
        val newIndex = (index + delta).coerceIn(0, current.lastIndex)
        if (index == -1 || index == newIndex) return
        current.removeAt(index)
        current.add(newIndex, action)
        saveToolbarOrder(current)
        _uiState.update { it.copy(toolbarOrder = current) }
    }

    fun resetToolbarOrder() {
        val def = ToolbarActionId.DEFAULT_ORDER
        saveToolbarOrder(def)
        _uiState.update {
            it.copy(
                toolbarOrder = def,
                statusBannerMessage = "Toolbar order reset"
            )
        }
    }

    private fun saveToolbarOrder(order: List<ToolbarActionId>) {
        prefs.edit { putString(KEY_TOOLBAR_ORDER, order.joinToString(",") { it.id }) }
    }

    private fun loadAdvancedSettings(): AdvancedPlayerSettings {
        val sbCatsRaw = prefs.getString(KEY_SB_CATEGORIES, null)
        val sbCats = if (sbCatsRaw == null) {
            SponsorBlockCategory.DEFAULT_CATEGORIES
        } else {
            sbCatsRaw.split(",").mapNotNull { SponsorBlockCategory.fromApiKey(it.trim()) }.toSet()
        }
        val blockedRaw = prefs.getString(KEY_BLOCKED_CHANNELS, null)
        val blocked = if (blockedRaw.isNullOrBlank()) emptyList() else {
            try {
                val arr = JSONArray(blockedRaw)
                (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }
            } catch (_: Exception) {
                emptyList()
            }
        }
        return AdvancedPlayerSettings(
            hideShorts = prefs.getBoolean(KEY_HIDE_SHORTS, false),
            hideComments = prefs.getBoolean(KEY_HIDE_COMMENTS, false),
            hideCommunityPosts = prefs.getBoolean(KEY_HIDE_COMMUNITY_POSTS, false),
            swipeGesturesEnabled = prefs.getBoolean(KEY_SWIPE_GESTURES, false),
            audioBoostPercent = prefs.getInt(KEY_AUDIO_BOOST, 100).coerceIn(100, 200),
            playbackSpeed = prefs.getFloat(KEY_PLAYBACK_SPEED, 1.0f).coerceIn(0.5f, 3.0f),
            sponsorBlockEnabled = prefs.getBoolean(KEY_SB_ENABLED, false),
            sponsorBlockCategories = sbCats,
            blockedChannels = blocked,
            recordLocalHistory = prefs.getBoolean(KEY_RECORD_HISTORY, true)
        )
    }

    private fun saveAdvancedSettings(settings: AdvancedPlayerSettings) {
        val blockedJson = JSONArray().apply { settings.blockedChannels.forEach { put(it) } }.toString()
        prefs.edit {
            putBoolean(KEY_HIDE_SHORTS, settings.hideShorts)
            putBoolean(KEY_HIDE_COMMENTS, settings.hideComments)
            putBoolean(KEY_HIDE_COMMUNITY_POSTS, settings.hideCommunityPosts)
            putBoolean(KEY_SWIPE_GESTURES, settings.swipeGesturesEnabled)
            putInt(KEY_AUDIO_BOOST, settings.audioBoostPercent)
            putFloat(KEY_PLAYBACK_SPEED, settings.playbackSpeed)
            putBoolean(KEY_SB_ENABLED, settings.sponsorBlockEnabled)
            putString(KEY_SB_CATEGORIES, settings.sponsorBlockCategories.joinToString(",") { it.apiKey })
            putString(KEY_BLOCKED_CHANNELS, blockedJson)
            putBoolean(KEY_RECORD_HISTORY, settings.recordLocalHistory)
        }
    }

    private fun loadWatchHistory(): List<WatchHistoryItem> {
        val raw = prefs.getString(KEY_WATCH_HISTORY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                WatchHistoryItem(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    title = obj.optString("title", "Video"),
                    url = obj.optString("url", ""),
                    timestamp = obj.optLong("timestamp", 0L)
                ).takeIf { it.url.startsWith("http") }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveWatchHistory(list: List<WatchHistoryItem>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("url", item.url)
                    put("timestamp", item.timestamp)
                }
            )
        }
        prefs.edit { putString(KEY_WATCH_HISTORY, arr.toString()) }
    }

    private fun loadWatchlist(): List<WatchlistItem> {
        val raw = prefs.getString(KEY_WATCHLIST, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                WatchlistItem(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    title = obj.optString("title", "Saved Video"),
                    url = obj.optString("url", ""),
                    addedAt = obj.optLong("addedAt", 0L)
                ).takeIf { it.url.startsWith("http") }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveWatchlist(list: List<WatchlistItem>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("url", item.url)
                    put("addedAt", item.addedAt)
                }
            )
        }
        prefs.edit { putString(KEY_WATCHLIST, arr.toString()) }
    }

    private fun loadRssChannels(): List<RssChannel> {
        val raw = prefs.getString(KEY_RSS_CHANNELS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                RssChannel(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    channelId = obj.optString("channelId", ""),
                    title = obj.optString("title", "Channel"),
                    feedUrl = obj.optString("feedUrl", "")
                ).takeIf { it.feedUrl.startsWith("http") }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveRssChannels(list: List<RssChannel>) {
        val arr = JSONArray()
        list.forEach { ch ->
            arr.put(
                JSONObject().apply {
                    put("id", ch.id)
                    put("channelId", ch.channelId)
                    put("title", ch.title)
                    put("feedUrl", ch.feedUrl)
                }
            )
        }
        prefs.edit { putString(KEY_RSS_CHANNELS, arr.toString()) }
    }

    companion object {
        private const val PREFS_NAME = "tubedeck_prefs"
        private const val KEY_DARK_THEME = "key_dark_theme"
        private const val KEY_AD_BLOCK_ENABLED = "key_ad_block_enabled"
        private const val KEY_BG_PLAY_ENABLED = "key_bg_play_enabled"
        private const val KEY_LANDSCAPE_MODE = "key_landscape_mode"
        private const val KEY_SYNC_WEB_DARK = "key_sync_web_dark"
        private const val KEY_SMART_STUDIO_DESKTOP = "key_smart_studio_desktop"
        private const val KEY_LAST_YT_URL = "key_last_yt_url"
        private const val KEY_LAST_STUDIO_URL = "key_last_studio_url"
        private const val KEY_LAST_ANIMESALT_URL = "key_last_animesalt_url"
        private const val KEY_LAST_GAMESNACKS_URL = "key_last_gamesnacks_url"
        private const val KEY_LAST_YTMUSIC_URL = "key_last_ytmusic_url"
        private const val KEY_PINNED_PAGES = "key_pinned_pages"
        private const val KEY_VISIBLE_PORTALS = "key_visible_portals"
        private const val KEY_HIDE_SHORTS = "key_hide_shorts"
        private const val KEY_HIDE_COMMENTS = "key_hide_comments"
        private const val KEY_HIDE_COMMUNITY_POSTS = "key_hide_community_posts"
        private const val KEY_SWIPE_GESTURES = "key_swipe_gestures"
        private const val KEY_AUDIO_BOOST = "key_audio_boost"
        private const val KEY_PLAYBACK_SPEED = "key_playback_speed"
        private const val KEY_SB_ENABLED = "key_sb_enabled"
        private const val KEY_SB_CATEGORIES = "key_sb_categories"
        private const val KEY_BLOCKED_CHANNELS = "key_blocked_channels"
        private const val KEY_RECORD_HISTORY = "key_record_history"
        private const val KEY_WATCH_HISTORY = "key_watch_history"
        private const val KEY_WATCHLIST = "key_watchlist"
        private const val KEY_RSS_CHANNELS = "key_rss_channels"
        private const val KEY_TOOLBAR_ORDER = "key_toolbar_order"
    }
}
