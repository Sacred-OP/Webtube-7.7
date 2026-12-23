package com.example.model

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.example.R

const val YT_ULTRA_DOWNLOADER_URL = "https://www.snapyt.app/"

enum class WebPortal(
    val id: String,
    val title: String,
    val shortTitle: String,
    val baseUrl: String,
    @StringRes val titleRes: Int,
    @StringRes val urlRes: Int,
    @StringRes val tagLineRes: Int,
    @StringRes val descriptionRes: Int,
    @StringRes val ctaRes: Int,
    @DrawableRes val bannerRes: Int,
    val defaultDesktopMode: Boolean,
    val quickLinks: List<QuickDeepLink>
) {
    YOUTUBE_MOBILE(
        id = "youtube_mobile",
        title = "YouTube Mobile",
        shortTitle = "YouTube",
        baseUrl = "https://m.youtube.com/",
        titleRes = R.string.portal_youtube_title,
        urlRes = R.string.portal_youtube_url,
        tagLineRes = R.string.portal_youtube_tag,
        descriptionRes = R.string.portal_youtube_desc,
        ctaRes = R.string.portal_youtube_cta,
        bannerRes = R.drawable.img_youtube_portal_1791074732755,
        defaultDesktopMode = false,
        quickLinks = listOf(
            QuickDeepLink("Home", "https://m.youtube.com/"),
            QuickDeepLink("Shorts", "https://m.youtube.com/shorts"),
            QuickDeepLink("Subscriptions", "https://m.youtube.com/feed/subscriptions"),
            QuickDeepLink("Trending", "https://m.youtube.com/feed/trending"),
            QuickDeepLink("Library", "https://m.youtube.com/feed/library")
        )
    ),
    YOUTUBE_STUDIO(
        id = "youtube_studio",
        title = "YouTube Studio",
        shortTitle = "YT Studio",
        baseUrl = "https://studio.youtube.com/",
        titleRes = R.string.portal_studio_title,
        urlRes = R.string.portal_studio_url,
        tagLineRes = R.string.portal_studio_tag,
        descriptionRes = R.string.portal_studio_desc,
        ctaRes = R.string.portal_studio_cta,
        bannerRes = R.drawable.img_studio_portal_1791074745688,
        defaultDesktopMode = true,
        quickLinks = listOf(
            QuickDeepLink("Dashboard", "https://studio.youtube.com/"),
            QuickDeepLink("Desktop Studio", "https://studio.youtube.com/?app=desktop&persist_app=1"),
            QuickDeepLink("Creator Hub", "https://www.youtube.com/creators/"),
            QuickDeepLink("My Channel", "https://m.youtube.com/feed/library")
        )
    ),
    ANIMESALT(
        id = "animesalt",
        title = "AnimeSalt.cx",
        shortTitle = "AnimeSalt",
        baseUrl = "https://animesalt.cx/",
        titleRes = R.string.portal_animesalt_title,
        urlRes = R.string.portal_animesalt_url,
        tagLineRes = R.string.portal_animesalt_tag,
        descriptionRes = R.string.portal_animesalt_desc,
        ctaRes = R.string.portal_animesalt_cta,
        bannerRes = R.drawable.img_animesalt_portal_1791612620189,
        defaultDesktopMode = false,
        quickLinks = listOf(
            QuickDeepLink("Home", "https://animesalt.cx/"),
            QuickDeepLink("Series", "https://animesalt.cx/series/"),
            QuickDeepLink("Movies", "https://animesalt.cx/movies/")
        )
    ),
    GAMESNACKS(
        id = "gamesnacks",
        title = "GameSnacks",
        shortTitle = "GameSnacks",
        baseUrl = "https://gamesnacks.com/",
        titleRes = R.string.portal_gamesnacks_title,
        urlRes = R.string.portal_gamesnacks_url,
        tagLineRes = R.string.portal_gamesnacks_tag,
        descriptionRes = R.string.portal_gamesnacks_desc,
        ctaRes = R.string.portal_gamesnacks_cta,
        bannerRes = R.drawable.img_gamesnacks_portal_1794310311939,
        defaultDesktopMode = false,
        quickLinks = listOf(
            QuickDeepLink("Home", "https://gamesnacks.com/"),
            QuickDeepLink("Action", "https://gamesnacks.com/category/action"),
            QuickDeepLink("Puzzle", "https://gamesnacks.com/category/puzzle")
        )
    ),
    YOUTUBE_MUSIC(
        id = "youtube_music",
        title = "YouTube Music",
        shortTitle = "YT Music",
        baseUrl = "https://music.youtube.com/",
        titleRes = R.string.portal_ytmusic_title,
        urlRes = R.string.portal_ytmusic_url,
        tagLineRes = R.string.portal_ytmusic_tag,
        descriptionRes = R.string.portal_ytmusic_desc,
        ctaRes = R.string.portal_ytmusic_cta,
        bannerRes = R.drawable.img_ytmusic_portal,
        defaultDesktopMode = false,
        quickLinks = listOf(
            QuickDeepLink("Home", "https://music.youtube.com/"),
            QuickDeepLink("Explore", "https://music.youtube.com/explore"),
            QuickDeepLink("Library", "https://music.youtube.com/library")
        )
    );

    companion object {
        val DEFAULT_VISIBLE_PORTALS: Set<WebPortal> = setOf(
            YOUTUBE_MOBILE,
            ANIMESALT
        )

        fun fromId(id: String): WebPortal {
            return entries.firstOrNull { it.id == id } ?: YOUTUBE_MOBILE
        }
    }
}

data class QuickDeepLink(
    val label: String,
    val url: String
)

data class PinnedPage(
    val id: String,
    val title: String,
    val url: String,
    val portal: WebPortal,
    val timestamp: Long
)

sealed class ScreenDestination {
    data object AppSelector : ScreenDestination()
    data class WebPortalScreen(
        val portal: WebPortal,
        val initialUrl: String = portal.baseUrl
    ) : ScreenDestination()
}

data class PortalWebState(
    val currentUrl: String = "",
    val lastDetectedVideoUrl: String = "",
    val pageTitle: String = "",
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isDesktopMode: Boolean = false,
    val hasError: Boolean = false,
    val errorMessage: String? = null,
    val reloadTrigger: Int = 0,
    val themeSyncTrigger: Int = 0,
    val adBlockSyncTrigger: Int = 0,
    val bgPlaySyncTrigger: Int = 0,
    val clearCacheTrigger: Int = 0,
    val pendingNavigationUrl: String? = null
)

sealed interface AutoUpdateDialogState {
    data object Hidden : AutoUpdateDialogState
    data object Checking : AutoUpdateDialogState
    data object NoUpdateAvailable : AutoUpdateDialogState
    data class Downloading(
        val fileName: String,
        val bytesDownloaded: Long,
        val totalBytes: Long
    ) : AutoUpdateDialogState

    data class ReadyToInstall(
        val fileName: String,
        val filePath: String,
        val needsInstallPermission: Boolean
    ) : AutoUpdateDialogState

    data class Error(val message: String) : AutoUpdateDialogState
}

data class TubeDeckUiState(
    val currentDestination: ScreenDestination = ScreenDestination.AppSelector,
    val isDarkTheme: Boolean = true,
    val isAdBlockEnabled: Boolean = true,
    val isBackgroundPlayEnabled: Boolean = true,
    val isLandscapeMode: Boolean = false,
    val isDownloaderWindowOpen: Boolean = false,
    val downloaderTargetUrl: String = YT_ULTRA_DOWNLOADER_URL,
    val copiedVideoUrl: String = "",
    val syncWebDarkTheme: Boolean = true,
    val smartStudioDesktopMode: Boolean = true,
    val youtubeWebState: PortalWebState = PortalWebState(
        currentUrl = WebPortal.YOUTUBE_MOBILE.baseUrl,
        pageTitle = WebPortal.YOUTUBE_MOBILE.title,
        isDesktopMode = WebPortal.YOUTUBE_MOBILE.defaultDesktopMode
    ),
    val studioWebState: PortalWebState = PortalWebState(
        currentUrl = WebPortal.YOUTUBE_STUDIO.baseUrl,
        pageTitle = WebPortal.YOUTUBE_STUDIO.title,
        isDesktopMode = WebPortal.YOUTUBE_STUDIO.defaultDesktopMode
    ),
    val animeSaltWebState: PortalWebState = PortalWebState(
        currentUrl = WebPortal.ANIMESALT.baseUrl,
        pageTitle = WebPortal.ANIMESALT.title,
        isDesktopMode = WebPortal.ANIMESALT.defaultDesktopMode
    ),
    val gameSnacksWebState: PortalWebState = PortalWebState(
        currentUrl = WebPortal.GAMESNACKS.baseUrl,
        pageTitle = WebPortal.GAMESNACKS.title,
        isDesktopMode = WebPortal.GAMESNACKS.defaultDesktopMode
    ),
    val youtubeMusicWebState: PortalWebState = PortalWebState(
        currentUrl = WebPortal.YOUTUBE_MUSIC.baseUrl,
        pageTitle = WebPortal.YOUTUBE_MUSIC.title,
        isDesktopMode = WebPortal.YOUTUBE_MUSIC.defaultDesktopMode
    ),
    val lastVisitedYoutubeUrl: String = WebPortal.YOUTUBE_MOBILE.baseUrl,
    val lastVisitedStudioUrl: String = WebPortal.YOUTUBE_STUDIO.baseUrl,
    val lastVisitedAnimeSaltUrl: String = WebPortal.ANIMESALT.baseUrl,
    val lastVisitedGameSnacksUrl: String = WebPortal.GAMESNACKS.baseUrl,
    val lastVisitedYoutubeMusicUrl: String = WebPortal.YOUTUBE_MUSIC.baseUrl,
    val visiblePortals: Set<WebPortal> = WebPortal.DEFAULT_VISIBLE_PORTALS,
    val pinnedPages: List<PinnedPage> = emptyList(),
    val autoUpdateDialogState: AutoUpdateDialogState = AutoUpdateDialogState.Hidden,
    val isAdvancedSheetOpen: Boolean = false,
    val isDownloadSheetOpen: Boolean = false,
    val downloadTargetUrl: String = "",
    val downloadTargetTitle: String = "",
    val advancedSettings: AdvancedPlayerSettings = AdvancedPlayerSettings(),
    val extrasSyncTrigger: Int = 0,
    val sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    val sleepTimerRemainingSeconds: Int = 0,
    val watchHistory: List<WatchHistoryItem> = emptyList(),
    val watchlist: List<WatchlistItem> = emptyList(),
    val rssChannels: List<RssChannel> = emptyList(),
    val rssVideos: List<RssVideoItem> = emptyList(),
    val isRefreshingRss: Boolean = false,
    val rssError: String? = null,
    val toolbarOrder: List<ToolbarActionId> = ToolbarActionId.DEFAULT_ORDER,
    val accountCenterState: AccountCenterState = AccountCenterState(),
    val statusBannerMessage: String? = null
)
