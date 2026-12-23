package com.example

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.model.ScreenDestination
import com.example.model.WebPortal
import com.example.service.BackgroundMediaService
import com.example.ui.screens.STUDIO_WEB_SCALE_PERCENT
import com.example.util.DownloadSource
import com.example.util.WebDownloadHelper
import com.example.viewmodel.TubeDeckViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name and portal URLs from resources`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("WEBTUBE", context.getString(R.string.app_name))
        assertEquals("com.webtube.sacred", BuildConfig.APPLICATION_ID)
        assertEquals("8.1 stable", context.getString(R.string.app_version))
        assertEquals("DONT WORRY PABITRA IS HERE", context.getString(R.string.app_description))
        assertEquals("8.1 stable", BuildConfig.VERSION_NAME)
        assertEquals(81, BuildConfig.VERSION_CODE)
        assertEquals("Account Center", context.getString(R.string.account_center_title))
        assertEquals("Guest Mode", context.getString(R.string.account_center_guest_mode))
        assertEquals("https://m.youtube.com/", context.getString(R.string.portal_youtube_url))
        assertEquals("https://studio.youtube.com/", context.getString(R.string.portal_studio_url))
        assertEquals("https://animesalt.cx/", context.getString(R.string.portal_animesalt_url))
        assertEquals("AnimeSalt.cx", context.getString(R.string.portal_animesalt_title))
        assertEquals("https://gamesnacks.com/", context.getString(R.string.portal_gamesnacks_url))
        assertEquals("GameSnacks", context.getString(R.string.portal_gamesnacks_title))
        assertEquals("Add to Home", context.getString(R.string.add_shortcut_label))
        assertEquals("https://drive.google.com/drive/folders/1M3GjHJF8q2V4Ylj6Fz1-DS7tsz31-7cZ", context.getString(R.string.check_for_update_url))
        assertEquals("Browser", context.getString(R.string.open_in_browser_short))
        assertEquals("Auto Download & Install Update", context.getString(R.string.auto_update_button_label))
        assertEquals("No update available currently", context.getString(R.string.no_update_available_message))
        assertEquals("Burn Junks", context.getString(R.string.setting_clear_cache_label))
        assertEquals("Customise Cards", context.getString(R.string.customise_cards_label))
        assertEquals(50, STUDIO_WEB_SCALE_PERCENT)
        assertEquals("YOU ARE OFFLINE", context.getString(R.string.status_offline_title))
        assertEquals("Retry", context.getString(R.string.retry_button_label))

        // Verify notification panel video player controls use icons and display the video playing title
        val playingNotif = BackgroundMediaService.createMediaControlNotification(
            context = context,
            title = "Sacred Melodies - YouTube",
            isPlaying = true
        )
        assertEquals(3, playingNotif.actions.size)
        assertEquals("⏮", playingNotif.actions[0].title.toString())
        assertEquals("⏸", playingNotif.actions[1].title.toString())
        assertEquals("⏭", playingNotif.actions[2].title.toString())
        assertEquals(
            "Sacred Melodies",
            playingNotif.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString()
        )
        assertEquals(
            "Sacred Melodies",
            playingNotif.extras.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString()
        )

        val pausedNotif = BackgroundMediaService.createMediaControlNotification(
            context = context,
            title = "Sacred Melodies",
            isPlaying = false
        )
        assertEquals(3, pausedNotif.actions.size)
        assertEquals("▶", pausedNotif.actions[1].title.toString())

        BackgroundMediaService.setFallbackArtwork(context, R.drawable.img_youtube_portal_1791074732755)
        BackgroundMediaService.updateMediaPlaybackState(
            context = context,
            title = "Sacred Melodies",
            isPlaying = true,
            positionMs = 15_000L,
            durationMs = 180_000L
        )
        assertEquals(15_000L, BackgroundMediaService.currentPositionMs)
        assertEquals(180_000L, BackgroundMediaService.currentDurationMs)
        val notifWithCover = BackgroundMediaService.createMediaControlNotification(
            context = context,
            title = "Sacred Melodies",
            isPlaying = true
        )
        assertTrue(notifWithCover.getLargeIcon() != null)
        assertTrue(BackgroundMediaService.currentArtworkBitmap != null)

        var receivedAction: String? = null
        BackgroundMediaService.registerWebViewController { action -> receivedAction = action }
        BackgroundMediaService.dispatchMediaAction(BackgroundMediaService.ACTION_PLAY_PAUSE)
        assertEquals(BackgroundMediaService.ACTION_PLAY_PAUSE, receivedAction)
        BackgroundMediaService.dispatchMediaAction(BackgroundMediaService.ACTION_NEXT)
        assertEquals(BackgroundMediaService.ACTION_NEXT, receivedAction)
        BackgroundMediaService.dispatchMediaAction(BackgroundMediaService.ACTION_PREVIOUS)
        assertEquals(BackgroundMediaService.ACTION_PREVIOUS, receivedAction)

        // Verify hardware media button events (Bluetooth earpiece / wired earphone button)
        val receiver = com.example.service.MediaButtonReceiver()
        val headsetTap = android.content.Intent(android.content.Intent.ACTION_MEDIA_BUTTON).apply {
            putExtra(
                android.content.Intent.EXTRA_KEY_EVENT,
                android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_HEADSETHOOK)
            )
        }
        receiver.onReceive(context, headsetTap)
        assertEquals(BackgroundMediaService.ACTION_PLAY_PAUSE, receivedAction)

        val btPlay = android.content.Intent(android.content.Intent.ACTION_MEDIA_BUTTON).apply {
            putExtra(
                android.content.Intent.EXTRA_KEY_EVENT,
                android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_PLAY)
            )
        }
        receiver.onReceive(context, btPlay)
        assertEquals(BackgroundMediaService.ACTION_PLAY, receivedAction)
        assertTrue(BackgroundMediaService.currentIsPlaying)

        val btPause = android.content.Intent(android.content.Intent.ACTION_MEDIA_BUTTON).apply {
            putExtra(
                android.content.Intent.EXTRA_KEY_EVENT,
                android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE)
            )
        }
        receiver.onReceive(context, btPause)
        assertEquals(BackgroundMediaService.ACTION_PAUSE, receivedAction)
        assertFalse(BackgroundMediaService.currentIsPlaying)

        val btNext = android.content.Intent(android.content.Intent.ACTION_MEDIA_BUTTON).apply {
            putExtra(
                android.content.Intent.EXTRA_KEY_EVENT,
                android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_NEXT)
            )
        }
        receiver.onReceive(context, btNext)
        assertEquals(BackgroundMediaService.ACTION_NEXT, receivedAction)

        val btPrev = android.content.Intent(android.content.Intent.ACTION_MEDIA_BUTTON).apply {
            putExtra(
                android.content.Intent.EXTRA_KEY_EVENT,
                android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            )
        }
        receiver.onReceive(context, btPrev)
        assertEquals(BackgroundMediaService.ACTION_PREVIOUS, receivedAction)

        var duplicateDispatchCount = 0
        BackgroundMediaService.registerWebViewController { duplicateDispatchCount++ }
        val samePhysicalTap = android.view.KeyEvent(
            12345L,
            12345L,
            android.view.KeyEvent.ACTION_DOWN,
            android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            0
        )
        assertTrue(BackgroundMediaService.handleMediaKeyEvent(context, samePhysicalTap))
        assertTrue(BackgroundMediaService.handleMediaKeyEvent(context, samePhysicalTap))
        assertEquals(1, duplicateDispatchCount)

        BackgroundMediaService.registerWebViewController(null)

        com.example.util.NativeLogFilter.install()
        val webView = com.example.ui.screens.BackgroundPlayWebView(context)
        assertEquals(android.view.View.LAYER_TYPE_HARDWARE, webView.layerType)
        assertFalse(WebDownloadHelper.isDirectDownloadOrStreamUrl("data:text/html;base64,PGh0bWw+PC9odG1sPg=="))

        // Verify YouTubeAdBlockHelper blocks ad networks and YouTube ad endpoints while allowing video streams
        assertTrue(com.example.util.YouTubeAdBlockHelper.isAdResourceUrl(android.net.Uri.parse("https://googleads.g.doubleclick.net/pagead/id")))
        assertTrue(com.example.util.YouTubeAdBlockHelper.isAdResourceUrl(android.net.Uri.parse("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js")))
        assertTrue(com.example.util.YouTubeAdBlockHelper.isAdResourceUrl(android.net.Uri.parse("https://m.youtube.com/api/stats/ads?v=abc")))
        assertTrue(com.example.util.YouTubeAdBlockHelper.isAdResourceUrl(android.net.Uri.parse("https://m.youtube.com/get_midroll_info?v=abc")))
        assertTrue(com.example.util.YouTubeAdBlockHelper.isAdResourceUrl(android.net.Uri.parse("https://m.youtube.com/pagead/lvz")))
        assertTrue(com.example.util.YouTubeAdBlockHelper.isAdResourceUrl(android.net.Uri.parse("https://www.youtube.com/youtubei/v1/player/ad_break")))
        assertFalse(com.example.util.YouTubeAdBlockHelper.isAdResourceUrl(android.net.Uri.parse("https://m.youtube.com/watch?v=dQw4w9WgXcQ")))
        assertFalse(com.example.util.YouTubeAdBlockHelper.isAdResourceUrl(android.net.Uri.parse("https://m.youtube.com/youtubei/v1/player")))
        assertFalse(com.example.util.YouTubeAdBlockHelper.isAdResourceUrl(android.net.Uri.parse("https://m.youtube.com/api/stats/playback")))
        assertFalse(com.example.util.YouTubeAdBlockHelper.isAdResourceUrl(android.net.Uri.parse("https://rr1---sn-abc.googlevideo.com/videoplayback?id=123")))

        val enabledAdScript = com.example.util.YouTubeAdBlockHelper.buildAdBlockerScript(true)
        assertTrue(enabledAdScript.contains("adPlacements"))
        assertTrue(enabledAdScript.contains("playerAds"))
        assertTrue(enabledAdScript.contains("adSlots"))
        assertTrue(enabledAdScript.contains("MutationObserver"))
        assertTrue(enabledAdScript.contains("opacity: 0 !important;"))
        val disabledAdScript = com.example.util.YouTubeAdBlockHelper.buildAdBlockerScript(false)
        assertTrue(disabledAdScript.contains("window.__webtubeAdBlockEnabled = false"))

        // Verify ShortcutHelper maps each portal to its custom icon and builds adaptive shortcut icons
        assertEquals(R.drawable.img_shortcut_youtube_1794534625966, com.example.util.ShortcutHelper.getShortcutIconRes(WebPortal.YOUTUBE_MOBILE))
        assertEquals(R.drawable.img_shortcut_ytstudio_1794534627126, com.example.util.ShortcutHelper.getShortcutIconRes(WebPortal.YOUTUBE_STUDIO))
        assertEquals(R.drawable.img_shortcut_animesalt_1794534626804, com.example.util.ShortcutHelper.getShortcutIconRes(WebPortal.ANIMESALT))
        assertEquals(R.drawable.img_shortcut_gamesnacks_1794534627527, com.example.util.ShortcutHelper.getShortcutIconRes(WebPortal.GAMESNACKS))
        assertEquals(R.drawable.img_shortcut_ytmusic, com.example.util.ShortcutHelper.getShortcutIconRes(WebPortal.YOUTUBE_MUSIC))
        WebPortal.entries.forEach { portal ->
            val icon = com.example.util.ShortcutHelper.createBrandedShortcutIcon(context, portal)
            assertEquals(androidx.core.graphics.drawable.IconCompat.TYPE_ADAPTIVE_BITMAP, icon.type)
            com.example.util.ShortcutHelper.addShortcutToHome(context, portal)
        }

        // Verify ExternalBrowserHelper builds browser intents cleanly for website and update URLs
        val snapYtIntent = com.example.util.ExternalBrowserHelper.buildOpenInBrowserIntent(
            context,
            "https://www.snapyt.app/"
        )
        assertTrue(snapYtIntent != null)
        val updateUrl = context.getString(R.string.check_for_update_url)
        val updateIntent = com.example.util.ExternalBrowserHelper.buildOpenInBrowserIntent(
            context,
            updateUrl
        )
        assertTrue(updateIntent != null)
        assertEquals(
            "https://drive.google.com/drive/folders/1M3GjHJF8q2V4Ylj6Fz1-DS7tsz31-7cZ",
            com.example.util.ExternalBrowserHelper.normalizeWebUrl("drive.google.com/drive/folders/1M3GjHJF8q2V4Ylj6Fz1-DS7tsz31-7cZ")
        )

        // Verify DriveUpdateHelper folder ID extraction, empty-folder detection, and APK selection
        assertEquals(
            "1M3GjHJF8q2V4Ylj6Fz1-DS7tsz31-7cZ",
            com.example.util.DriveUpdateHelper.extractFolderId(updateUrl)
        )
        val emptyFolderFiles = com.example.util.DriveUpdateHelper.parseEmbeddedFolderHtml(
            "<html><body><div class=\"flip-entries\"></div></body></html>"
        )
        assertTrue(emptyFolderFiles.isEmpty())

        val populatedHtml = """
            <div class="flip-entry" id="entry-abc1234567890xyz">
              <div class="flip-entry-title">WEBTUBE_6.4.apk</div>
            </div>
            <div class="flip-entry" id="entry-def9876543210uvw">
              <div class="flip-entry-title">WEBTUBE_6.5.apk</div>
            </div>
        """.trimIndent()
        val parsedFiles = com.example.util.DriveUpdateHelper.parseEmbeddedFolderHtml(populatedHtml)
        assertEquals(2, parsedFiles.size)
        val chosenFile = com.example.util.DriveUpdateHelper.selectBestUpdateFile(parsedFiles)
        assertEquals("def9876543210uvw", chosenFile.id)
        assertEquals("WEBTUBE_6.5.apk", chosenFile.name)

        val confirmHtml = """
            <form id="download-form" action="https://drive.usercontent.google.com/download" method="get">
              <input type="hidden" name="id" value="def9876543210uvw" />
              <input type="hidden" name="confirm" value="t" />
            </form>
        """.trimIndent()
        val confirmUrl = com.example.util.DriveUpdateHelper.extractDriveConfirmDownloadUrl(confirmHtml)
        assertEquals(
            "https://drive.usercontent.google.com/download?id=def9876543210uvw&confirm=t",
            confirmUrl
        )
    }

    @Test
    fun `first screen app selection and floating menu toggles work`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = TubeDeckViewModel(app)

        // Initially on First Screen (AppSelector) with YouTube Studio & GameSnacks hidden by default
        assertTrue(viewModel.uiState.value.currentDestination is ScreenDestination.AppSelector)
        assertEquals(setOf(WebPortal.YOUTUBE_MOBILE, WebPortal.ANIMESALT), viewModel.uiState.value.visiblePortals)
        assertFalse(WebPortal.YOUTUBE_STUDIO in viewModel.uiState.value.visiblePortals)
        assertFalse(WebPortal.GAMESNACKS in viewModel.uiState.value.visiblePortals)
        assertFalse(WebPortal.YOUTUBE_MUSIC in viewModel.uiState.value.visiblePortals)

        // Customise Cards: enable YouTube Studio, hide AnimeSalt, and verify persistence across ViewModel instances
        viewModel.setPortalVisibility(WebPortal.YOUTUBE_STUDIO, true)
        viewModel.setPortalVisibility(WebPortal.ANIMESALT, false)
        assertFalse(WebPortal.ANIMESALT in viewModel.uiState.value.visiblePortals)
        assertFalse(WebPortal.GAMESNACKS in viewModel.uiState.value.visiblePortals)
        assertFalse(WebPortal.YOUTUBE_MUSIC in viewModel.uiState.value.visiblePortals)
        assertTrue(WebPortal.YOUTUBE_MOBILE in viewModel.uiState.value.visiblePortals)
        assertTrue(WebPortal.YOUTUBE_STUDIO in viewModel.uiState.value.visiblePortals)
        val reloadedVm = TubeDeckViewModel(app)
        assertEquals(setOf(WebPortal.YOUTUBE_MOBILE, WebPortal.YOUTUBE_STUDIO), reloadedVm.uiState.value.visiblePortals)
        viewModel.resetAllPortalsVisible()
        assertEquals(5, viewModel.uiState.value.visiblePortals.size)

        // Burn Junks clears session & updates status message
        viewModel.clearWebCacheAndReset()
        assertTrue(
            viewModel.uiState.value.statusBannerMessage.orEmpty()
                .startsWith("Junks burned • All site caches cleared")
        )

        // Quick Theme Switch Button toggles Dark <-> Light
        val initialDark = viewModel.uiState.value.isDarkTheme
        viewModel.toggleTheme()
        assertEquals(!initialDark, viewModel.uiState.value.isDarkTheme)

        // Ad-Block toggle inside Floating Settings Button
        val initialAdBlock = viewModel.uiState.value.isAdBlockEnabled
        viewModel.toggleAdBlock()
        assertEquals(!initialAdBlock, viewModel.uiState.value.isAdBlockEnabled)

        // Screen-Off Media Play toggle inside Floating Settings Button
        val initialBgPlay = viewModel.uiState.value.isBackgroundPlayEnabled
        viewModel.toggleBackgroundPlay()
        assertEquals(!initialBgPlay, viewModel.uiState.value.isBackgroundPlayEnabled)

        // Landscape Mode toggle inside Floating Settings Button & First Screen
        val initialLandscape = viewModel.uiState.value.isLandscapeMode
        viewModel.toggleLandscapeMode()
        assertEquals(!initialLandscape, viewModel.uiState.value.isLandscapeMode)

        // Select YouTube Mobile (https://m.youtube.com/)
        viewModel.selectPortal(WebPortal.YOUTUBE_MOBILE)
        val ytDest = viewModel.uiState.value.currentDestination as ScreenDestination.WebPortalScreen
        assertEquals(WebPortal.YOUTUBE_MOBILE, ytDest.portal)
        assertEquals("https://m.youtube.com/", ytDest.initialUrl)

        // Simulate playing a video and triggering the floating downloader button
        viewModel.onVideoUrlDetected(WebPortal.YOUTUBE_MOBILE, "https://m.youtube.com/watch?v=dQw4w9WgXcQ")
        viewModel.copyVideoLinkAndOpenDownloader()
        assertTrue(viewModel.uiState.value.isDownloaderWindowOpen)
        assertEquals("https://www.snapyt.app/", viewModel.uiState.value.downloaderTargetUrl)
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", viewModel.uiState.value.copiedVideoUrl)
        viewModel.closeDownloaderWindow()
        assertFalse(viewModel.uiState.value.isDownloaderWindowOpen)

        // Pin current page from Floating Settings Button
        val initialPinCount = viewModel.uiState.value.pinnedPages.size
        viewModel.togglePinCurrentPage()
        assertEquals(initialPinCount + 1, viewModel.uiState.value.pinnedPages.size)
        viewModel.togglePinCurrentPage()
        assertEquals(initialPinCount, viewModel.uiState.value.pinnedPages.size)

        // Trigger Reload button on YouTube Mobile
        val beforeReload = viewModel.uiState.value.youtubeWebState.reloadTrigger
        viewModel.triggerReload()
        assertEquals(beforeReload + 1, viewModel.uiState.value.youtubeWebState.reloadTrigger)

        // Simulate offline error when trying to reach site without internet connection and retry
        viewModel.onWebPageError(WebPortal.YOUTUBE_MOBILE, "Unable to reach site without internet")
        assertTrue(viewModel.uiState.value.youtubeWebState.hasError)
        // Progress finishing on failed page should not clear the YOU ARE OFFLINE state prematurely
        viewModel.updateWebPageProgress(
            portal = WebPortal.YOUTUBE_MOBILE,
            url = "https://m.youtube.com/",
            title = "YouTube",
            isLoading = false,
            progress = 100,
            canGoBack = false,
            canGoForward = false
        )
        assertTrue(viewModel.uiState.value.youtubeWebState.hasError)
        // Clicking Retry clears error when connection is restored and increments reloadTrigger
        viewModel.triggerReload()
        assertFalse(viewModel.uiState.value.youtubeWebState.hasError)

        // Return to First Screen and select YouTube Studio (https://studio.youtube.com/)
        viewModel.returnToAppSelector()
        assertTrue(viewModel.uiState.value.currentDestination is ScreenDestination.AppSelector)

        viewModel.selectPortal(WebPortal.YOUTUBE_STUDIO)
        val studioDest = viewModel.uiState.value.currentDestination as ScreenDestination.WebPortalScreen
        assertEquals(WebPortal.YOUTUBE_STUDIO, studioDest.portal)
        assertEquals("https://studio.youtube.com/", studioDest.initialUrl)
        assertFalse(viewModel.uiState.value.studioWebState.hasError)

        // Return to First Screen and select AnimeSalt.cx (https://animesalt.cx/)
        viewModel.returnToAppSelector()
        assertTrue(viewModel.uiState.value.currentDestination is ScreenDestination.AppSelector)

        viewModel.selectPortal(WebPortal.ANIMESALT)
        val animeSaltDest = viewModel.uiState.value.currentDestination as ScreenDestination.WebPortalScreen
        assertEquals(WebPortal.ANIMESALT, animeSaltDest.portal)
        assertEquals("https://animesalt.cx/", animeSaltDest.initialUrl)
        assertFalse(viewModel.uiState.value.animeSaltWebState.hasError)

        // Return to First Screen and select GameSnacks (https://gamesnacks.com/)
        viewModel.returnToAppSelector()
        assertTrue(viewModel.uiState.value.currentDestination is ScreenDestination.AppSelector)

        viewModel.selectPortal(WebPortal.GAMESNACKS)
        val gameSnacksDest = viewModel.uiState.value.currentDestination as ScreenDestination.WebPortalScreen
        assertEquals(WebPortal.GAMESNACKS, gameSnacksDest.portal)
        assertEquals("https://gamesnacks.com/", gameSnacksDest.initialUrl)
        assertFalse(viewModel.uiState.value.gameSnacksWebState.hasError)

        // Test launch intent handling (e.g. from Home Screen Shortcut)
        val shortcutIntent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            putExtra(com.example.util.ShortcutHelper.EXTRA_PORTAL_ID, WebPortal.GAMESNACKS.id)
            putExtra(com.example.util.ShortcutHelper.EXTRA_PORTAL_URL, "https://gamesnacks.com/category/action")
        }
        viewModel.handleLaunchIntent(shortcutIntent)
        val shortcutDest = viewModel.uiState.value.currentDestination as ScreenDestination.WebPortalScreen
        assertEquals(WebPortal.GAMESNACKS, shortcutDest.portal)
        assertEquals("https://gamesnacks.com/category/action", shortcutDest.initialUrl)

        // Verify SnapYT Web, YT Studio Web, AnimeSalt, and GameSnacks download paths
        assertEquals("WEBTUBE/SnapYT", DownloadSource.SNAP_YT.relativeSubfolderPath)
        assertEquals("WEBTUBE/YTStudio", DownloadSource.YT_STUDIO.relativeSubfolderPath)
        assertEquals("WEBTUBE/AnimeSalt", DownloadSource.ANIMESALT.relativeSubfolderPath)
        assertEquals("WEBTUBE/GameSnacks", DownloadSource.GAMESNACKS.relativeSubfolderPath)
        assertEquals("Downloads/WEBTUBE/SnapYT", DownloadSource.SNAP_YT.displayFolderPath)
        assertEquals("Downloads/WEBTUBE/YTStudio", DownloadSource.YT_STUDIO.displayFolderPath)
        assertEquals("Downloads/WEBTUBE/GameSnacks", DownloadSource.GAMESNACKS.displayFolderPath)
        assertTrue(WebDownloadHelper.isDirectDownloadOrStreamUrl("https://rr1---sn-abc.googlevideo.com/videoplayback?mime=video/mp4"))
        assertTrue(WebDownloadHelper.isDirectDownloadOrStreamUrl("https://studio.youtube.com/download_my_video?v=123"))
        assertEquals(
            "my_video.mp4",
            WebDownloadHelper.sanitizeFileName("my:video", "https://www.snapyt.app/file.mp4", null, "video/mp4", DownloadSource.SNAP_YT)
        )

        // Verify ImmersiveModeHelper triggers immersive fullscreen and consumes insets cleanly
        assertTrue(
            com.example.util.ImmersiveModeHelper.shouldUseImmersiveFullscreen(
                hasCustomFullscreenView = true,
                isLandscapeModeSetting = false,
                isLandscapeViewport = false,
                isHandheldHeight = true,
                isInMultiWindowMode = false
            )
        )
        assertTrue(
            com.example.util.ImmersiveModeHelper.shouldUseImmersiveFullscreen(
                hasCustomFullscreenView = false,
                isLandscapeModeSetting = true,
                isLandscapeViewport = false,
                isHandheldHeight = true,
                isInMultiWindowMode = false
            )
        )
        assertTrue(
            com.example.util.ImmersiveModeHelper.shouldUseImmersiveFullscreen(
                hasCustomFullscreenView = false,
                isLandscapeModeSetting = false,
                isLandscapeViewport = true,
                isHandheldHeight = true,
                isInMultiWindowMode = false
            )
        )
        assertFalse(
            com.example.util.ImmersiveModeHelper.shouldUseImmersiveFullscreen(
                hasCustomFullscreenView = false,
                isLandscapeModeSetting = false,
                isLandscapeViewport = false,
                isHandheldHeight = true,
                isInMultiWindowMode = false
            )
        )
        assertFalse(
            com.example.util.ImmersiveModeHelper.shouldUseImmersiveFullscreen(
                hasCustomFullscreenView = false,
                isLandscapeModeSetting = true,
                isLandscapeViewport = true,
                isHandheldHeight = true,
                isInMultiWindowMode = true
            )
        )

        val paddedView = android.widget.FrameLayout(app).apply {
            setPadding(12, 24, 12, 48)
        }
        com.example.util.ImmersiveModeHelper.consumeFullscreenInsets(paddedView)
        assertEquals(0, paddedView.paddingTop)
        assertEquals(0, paddedView.paddingBottom)
        assertEquals(0, paddedView.paddingLeft)
        assertEquals(0, paddedView.paddingRight)

        val activityController = org.robolectric.Robolectric.buildActivity(MainActivity::class.java).setup()
        val testActivity = activityController.get()
        com.example.util.ImmersiveModeHelper.applyImmersiveSystemBars(
            activity = testActivity,
            anchorView = testActivity.window.decorView,
            enableImmersive = true,
            isDarkTheme = true
        )
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            assertEquals(
                android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES,
                testActivity.window.attributes.layoutInDisplayCutoutMode
            )
        }
        com.example.util.ImmersiveModeHelper.applyImmersiveSystemBars(
            activity = testActivity,
            anchorView = testActivity.window.decorView,
            enableImmersive = false,
            isDarkTheme = true
        )
    }

    @Test
    fun `first launch drive reporter records timestamp once and retries until upload succeeds`() =
        kotlinx.coroutines.test.runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val prefs = context.getSharedPreferences("tubedeck_first_launch_prefs", Context.MODE_PRIVATE)
            prefs.edit().clear().commit()

            val expectedUrl =
                "https://script.google.com/macros/s/AKfycbyvGFeiiMsaJAK5uky71M-8yzgzX8cY8f8ictU0tr9hq_4DxRTBTLKsmR4kjDm7dF1v/exec"
            assertEquals(expectedUrl, context.getString(R.string.first_launch_report_url))

            assertEquals("Google Pixel 8", com.example.util.FirstLaunchDriveReporter.resolveDeviceModel("Google", "Pixel 8"))
            assertEquals("Samsung SM-S928B", com.example.util.FirstLaunchDriveReporter.resolveDeviceModel("Samsung", "Samsung SM-S928B"))

            assertEquals(
                "2023-11-15_03-43-20_IST",
                com.example.util.FirstLaunchDriveReporter.formatIstTimestamp(1_700_000_000_000L)
            )
            prefs.edit().putString("key_first_launch_time", "2023-11-14T22:13:20.000Z").commit()
            assertEquals(
                "2023-11-15_03-43-20_IST",
                com.example.util.FirstLaunchDriveReporter.getOrRecordFirstLaunchTime(context, 1_800_000_000_000L)
            )
            prefs.edit().clear().commit()

            val firstTime = com.example.util.FirstLaunchDriveReporter.getOrRecordFirstLaunchTime(context, 1_700_000_000_000L)
            assertEquals("2023-11-15_03-43-20_IST", firstTime)
            val secondTime = com.example.util.FirstLaunchDriveReporter.getOrRecordFirstLaunchTime(context, 1_800_000_000_000L)
            assertEquals(firstTime, secondTime)

            assertTrue(com.example.util.FirstLaunchDriveReporter.isAppsScriptSuccessResponse(200, """{"status":"ok"}"""))
            assertFalse(com.example.util.FirstLaunchDriveReporter.isAppsScriptSuccessResponse(200, "<html>Login</html>"))
            assertFalse(com.example.util.FirstLaunchDriveReporter.isAppsScriptSuccessResponse(500, """{"status":"ok"}"""))

            var uploadAttempts = 0
            var capturedPayload = ""
            val failedAttempt = com.example.util.FirstLaunchDriveReporter.reportIfNeeded(
                context = context,
                transport = { _, payload ->
                    uploadAttempts++
                    capturedPayload = payload
                    false
                }
            )
            assertFalse(failedAttempt)
            assertFalse(com.example.util.FirstLaunchDriveReporter.hasUploadedFirstLaunch(context))

            val succeededAttempt = com.example.util.FirstLaunchDriveReporter.reportIfNeeded(
                context = context,
                transport = { url, payload ->
                    assertEquals(expectedUrl, url)
                    uploadAttempts++
                    capturedPayload = payload
                    true
                }
            )
            assertTrue(succeededAttempt)
            assertTrue(com.example.util.FirstLaunchDriveReporter.hasUploadedFirstLaunch(context))

            val json = org.json.JSONObject(capturedPayload)
            assertEquals(firstTime, json.getString("firstLaunchTime"))
            assertTrue(json.getString("deviceModel").isNotBlank())

            // Subsequent launches must not re-upload once already marked uploaded
            val thirdAttempt = com.example.util.FirstLaunchDriveReporter.reportIfNeeded(
                context = context,
                transport = { _, _ ->
                    uploadAttempts++
                    true
                }
            )
            assertTrue(thirdAttempt)
            assertEquals(2, uploadAttempts)
        }

    @Test
    fun `advanced helpers and deep cache cleaner work cleanly`() {
        val app = ApplicationProvider.getApplicationContext<Application>()

        // SponsorBlock ID extraction, request URL, and JSON parsing
        assertEquals(
            "dQw4w9WgXcQ",
            com.example.util.SponsorBlockHelper.extractYouTubeVideoId("https://m.youtube.com/watch?v=dQw4w9WgXcQ&t=5s")
        )
        assertEquals(
            "dQw4w9WgXcQ",
            com.example.util.SponsorBlockHelper.extractYouTubeVideoId("https://youtu.be/dQw4w9WgXcQ")
        )
        assertEquals(
            "dQw4w9WgXcQ",
            com.example.util.SponsorBlockHelper.extractYouTubeVideoId("https://music.youtube.com/watch?v=dQw4w9WgXcQ")
        )
        val sbUrl = com.example.util.SponsorBlockHelper.buildRequestUrl(
            "dQw4w9WgXcQ",
            setOf(com.example.model.SponsorBlockCategory.SPONSOR, com.example.model.SponsorBlockCategory.INTRO)
        )
        assertTrue(sbUrl.contains("videoID=dQw4w9WgXcQ"))
        val segments = com.example.util.SponsorBlockHelper.parseSkipSegmentsJson(
            """[{"UUID":"u1","category":"sponsor","segment":[12.5,35.0]},{"UUID":"bad","category":"intro","segment":[10.0,5.0]}]"""
        )
        assertEquals(1, segments.size)
        assertEquals(12.5, segments[0].startTimeSec, 0.01)
        assertEquals(35.0, segments[0].endTimeSec, 0.01)
        val sbScript = com.example.util.SponsorBlockHelper.buildAutoSkipScript("dQw4w9WgXcQ", true, segments)
        assertTrue(sbScript.contains("window.__webtubeSbEnabled = true"))

        // RSS URL normalization and XML parsing
        val norm = com.example.util.YouTubeRssHelper.normalizeChannelFeedUrl(
            "https://www.youtube.com/channel/UC_x5XG1OV2P6uZZ5FSM9Ttw"
        )
        assertEquals("UC_x5XG1OV2P6uZZ5FSM9Ttw", norm?.first)
        assertEquals(
            "https://www.youtube.com/feeds/videos.xml?channel_id=UC_x5XG1OV2P6uZZ5FSM9Ttw",
            norm?.second
        )
        val rssXml = """
            <feed xmlns="http://www.w3.org/2005/Atom" xmlns:yt="http://www.youtube.com/xml/schemas/2015">
              <title>Test Channel</title>
              <entry>
                <yt:videoId>abc12345678</yt:videoId>
                <title>Sample Upload</title>
                <link rel="alternate" href="https://www.youtube.com/watch?v=abc12345678"/>
                <published>2026-01-10T12:00:00+00:00</published>
              </entry>
            </feed>
        """.trimIndent()
        val (chTitle, videos) = com.example.util.YouTubeRssHelper.parseRssFeedXml(rssXml)
        assertEquals("Test Channel", chTitle)
        assertEquals(1, videos.size)
        assertEquals("https://m.youtube.com/watch?v=abc12345678", videos[0].url)

        // YouTube extras script (no Custom CSS Injector)
        val extrasScript = com.example.util.YouTubeExtrasHelper.buildExtrasScript(
            com.example.model.AdvancedPlayerSettings(
                hideShorts = true,
                hideComments = true,
                hideCommunityPosts = true,
                audioBoostPercent = 150,
                playbackSpeed = 1.75f,
                blockedChannels = listOf("SpamChannel")
            )
        )
        assertTrue(extrasScript.contains("ytm-reel-shelf-renderer"))
        assertTrue(extrasScript.contains("ytm-comment-section-renderer"))
        assertTrue(extrasScript.contains("ytm-backstage-post-thread-renderer"))
        assertTrue(extrasScript.contains("spamchannel"))
        assertTrue(extrasScript.contains("1.5"))
        assertTrue(extrasScript.contains("1.75"))

        // Deep WebCacheCleaner wipes cache files including cached update APKs inside cacheDir/updates/
        val junkFile = java.io.File(app.cacheDir, "site_junk.bin").apply { writeText("cached-data") }
        val updateDir = java.io.File(app.cacheDir, "updates").apply { mkdirs() }
        val stagedApk = java.io.File(updateDir, "pending.apk").apply { writeText("apk-payload") }
        val report = com.example.util.WebCacheCleaner.burnAllSiteCaches(app)
        assertFalse(junkFile.exists())
        assertFalse(stagedApk.exists())
        assertFalse(updateDir.exists())
        assertTrue(report.bytesFreed >= 22L)

        // ViewModel advanced tools: YouTube Music portal, blocklist, watchlist, history, toolbar reorder, sleep timer
        val vm = TubeDeckViewModel(app)
        vm.selectPortal(WebPortal.YOUTUBE_MUSIC)
        val musicDest = vm.uiState.value.currentDestination as ScreenDestination.WebPortalScreen
        assertEquals(WebPortal.YOUTUBE_MUSIC, musicDest.portal)
        assertEquals("https://music.youtube.com/", musicDest.initialUrl)

        vm.openAdvancedSheet()
        assertTrue(vm.uiState.value.isAdvancedSheetOpen)
        vm.closeAdvancedSheet()
        assertFalse(vm.uiState.value.isAdvancedSheetOpen)

        vm.addBlockedChannel("BadChannel")
        assertTrue("BadChannel" in vm.uiState.value.advancedSettings.blockedChannels)
        vm.removeBlockedChannel("BadChannel")
        assertFalse("BadChannel" in vm.uiState.value.advancedSettings.blockedChannels)

        vm.addCurrentVideoToWatchlist()
        assertEquals(1, vm.uiState.value.watchlist.size)
        vm.removeWatchlistItem(vm.uiState.value.watchlist.first().id)
        assertTrue(vm.uiState.value.watchlist.isEmpty())

        val initialOrder = vm.uiState.value.toolbarOrder
        vm.moveToolbarAction(com.example.model.ToolbarActionId.ADVANCED, -1)
        assertTrue(
            vm.uiState.value.toolbarOrder.indexOf(com.example.model.ToolbarActionId.ADVANCED) <
                initialOrder.indexOf(com.example.model.ToolbarActionId.ADVANCED)
        )
        vm.resetToolbarOrder()
        assertEquals(com.example.model.ToolbarActionId.DEFAULT_ORDER, vm.uiState.value.toolbarOrder)

        vm.selectSleepTimer(com.example.model.SleepTimerOption.END_OF_VIDEO)
        assertEquals(com.example.model.SleepTimerOption.END_OF_VIDEO, vm.uiState.value.sleepTimerOption)
        vm.onEndOfVideoSleepTriggered()
        assertEquals(com.example.model.SleepTimerOption.OFF, vm.uiState.value.sleepTimerOption)
    }

    @Test
    fun `device approval manager hashes ids, caches approval, and revokes when blocked`() =
        kotlinx.coroutines.test.runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val prefs = context.getSharedPreferences("webtube_device_approval_prefs", Context.MODE_PRIVATE)
            prefs.edit().clear().commit()

            // Hashing is deterministic, formatted XXXX-XXXX-XXXX-XXXX, and never leaks raw ID
            val hash1 = com.example.util.DeviceApprovalManager.hashToDeviceCode("abc123rawdevice")
            val hash2 = com.example.util.DeviceApprovalManager.hashToDeviceCode("abc123rawdevice")
            val hashOther = com.example.util.DeviceApprovalManager.hashToDeviceCode("differentdevice")
            assertEquals(hash1, hash2)
            assertFalse(hash1 == hashOther)
            assertFalse(hash1.contains("abc123"))
            assertTrue(Regex("^[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}$").matches(hash1))

            assertEquals("A3F972C18B04D1E5", com.example.util.DeviceApprovalManager.normalizeCode("a3f9-72c1 8b04-d1e5"))

            // Lock is active now that Google Sheet Web App URL is configured
            assertTrue(com.example.util.DeviceApprovalManager.isLockEnabled(context))

            val testUrl = "https://script.google.com/macros/s/test/exec"
            val deviceCode = com.example.util.DeviceApprovalManager.getDeviceCode(context)

            // Pending response keeps app locked
            val pending = com.example.util.DeviceApprovalManager.verifyApproval(
                context = context,
                endpointUrl = testUrl,
                fetcher = { 200 to """{"status":"pending"}""" }
            )
            assertTrue(pending is com.example.util.DeviceApprovalState.PendingApproval)
            assertFalse(com.example.util.DeviceApprovalManager.isCachedApproved(context, deviceCode))

            // Approved response unlocks and caches approval locally
            val approved = com.example.util.DeviceApprovalManager.verifyApproval(
                context = context,
                endpointUrl = testUrl,
                fetcher = { url ->
                    assertTrue(url.contains("code=$deviceCode"))
                    200 to """{"status":"approved"}"""
                }
            )
            assertTrue(approved is com.example.util.DeviceApprovalState.Approved)
            assertTrue(com.example.util.DeviceApprovalManager.isCachedApproved(context, deviceCode))

            // Transient network error keeps previously approved friend unlocked offline
            val offlineApproved = com.example.util.DeviceApprovalManager.verifyApproval(
                context = context,
                endpointUrl = testUrl,
                forceNetwork = true,
                fetcher = { throw java.io.IOException("No internet") }
            )
            assertTrue(offlineApproved is com.example.util.DeviceApprovalState.Approved)

            // Blocking on sheet immediately revokes cached approval
            val blocked = com.example.util.DeviceApprovalManager.verifyApproval(
                context = context,
                endpointUrl = testUrl,
                forceNetwork = true,
                fetcher = { 200 to """{"status":"blocked"}""" }
            )
            assertTrue(blocked is com.example.util.DeviceApprovalState.Blocked)
            assertFalse(com.example.util.DeviceApprovalManager.isCachedApproved(context, deviceCode))

            // Verify every-10-openings recheck interval
            prefs.edit().clear().commit()
            var networkChecks = 0
            val initialApprove = com.example.util.DeviceApprovalManager.verifyApproval(
                context = context,
                endpointUrl = testUrl,
                fetcher = {
                    networkChecks++
                    200 to """{"status":"approved"}"""
                }
            )
            assertTrue(initialApprove is com.example.util.DeviceApprovalState.Approved)
            assertEquals(1, networkChecks)
            assertEquals(0, com.example.util.DeviceApprovalManager.getOpensSinceLastCheck(context))

            // Opens 1 through 9 must not hit the server
            repeat(9) { idx ->
                val state = com.example.util.DeviceApprovalManager.verifyApproval(
                    context = context,
                    endpointUrl = testUrl,
                    fetcher = {
                        networkChecks++
                        200 to """{"status":"approved"}"""
                    }
                )
                assertTrue(state is com.example.util.DeviceApprovalState.Approved)
                assertEquals(1, networkChecks)
                assertEquals(idx + 1, com.example.util.DeviceApprovalManager.getOpensSinceLastCheck(context))
            }

            // Open 10 fails offline: stays unlocked and keeps counter >= 10 so next open retries
            val tenthOffline = com.example.util.DeviceApprovalManager.verifyApproval(
                context = context,
                endpointUrl = testUrl,
                fetcher = {
                    networkChecks++
                    throw java.io.IOException("Offline")
                }
            )
            assertTrue(tenthOffline is com.example.util.DeviceApprovalState.Approved)
            assertEquals(2, networkChecks)
            assertTrue(com.example.util.DeviceApprovalManager.getOpensSinceLastCheck(context) >= 10)

            // Next open (11) retries and resets counter on approved response
            val retryOnline = com.example.util.DeviceApprovalManager.verifyApproval(
                context = context,
                endpointUrl = testUrl,
                fetcher = {
                    networkChecks++
                    200 to """{"status":"approved"}"""
                }
            )
            assertTrue(retryOnline is com.example.util.DeviceApprovalState.Approved)
            assertEquals(3, networkChecks)
            assertEquals(0, com.example.util.DeviceApprovalManager.getOpensSinceLastCheck(context))

            // Another 9 opens stay cached, and the 10th revokes access if blocked on sheet
            repeat(9) {
                com.example.util.DeviceApprovalManager.verifyApproval(
                    context = context,
                    endpointUrl = testUrl,
                    fetcher = {
                        networkChecks++
                        200 to """{"status":"blocked"}"""
                    }
                )
            }
            assertEquals(3, networkChecks)
            val tenthBlocked = com.example.util.DeviceApprovalManager.verifyApproval(
                context = context,
                endpointUrl = testUrl,
                fetcher = {
                    networkChecks++
                    200 to """{"status":"blocked"}"""
                }
            )
            assertEquals(4, networkChecks)
            assertTrue(tenthBlocked is com.example.util.DeviceApprovalState.Blocked)
            assertFalse(com.example.util.DeviceApprovalManager.isCachedApproved(context, deviceCode))
        }

    @Test
    fun `app expiry helper, animesalt media cleanup, and youtube miniplayer helper work correctly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // 15 Jan 2027 00:00:00 GMT+05:30 == 14 Jan 2027 18:30:00 UTC
        val istCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("GMT+05:30")).apply {
            clear()
            set(2027, java.util.Calendar.JANUARY, 15, 0, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val utcCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(2027, java.util.Calendar.JANUARY, 14, 18, 30, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        assertEquals(utcCal.timeInMillis, com.example.util.AppExpiryHelper.cutoffEpochMillis)
        assertEquals(istCal.timeInMillis, com.example.util.AppExpiryHelper.cutoffEpochMillis)
        assertFalse(com.example.util.AppExpiryHelper.isAppExpired(istCal.timeInMillis - 1L))
        assertTrue(com.example.util.AppExpiryHelper.isAppExpired(istCal.timeInMillis))
        assertTrue(com.example.util.AppExpiryHelper.isAppExpired(istCal.timeInMillis + 60_000L))
        assertEquals("App version is outdated. Update the app.", context.getString(R.string.app_outdated_message))
        assertEquals("Update", context.getString(R.string.app_outdated_update_button))

        // AnimeSalt title cleanup & Bluetooth pause/play flag tracking
        assertEquals("Naruto Episode 1", BackgroundMediaService.cleanTitle("Naruto Episode 1 - AnimeSalt.cx"))
        assertEquals("One Piece Ep 100", BackgroundMediaService.cleanTitle("One Piece Ep 100 | AnimeSalt"))
        assertEquals("My Track", BackgroundMediaService.cleanTitle("My Track - YouTube Music"))
        BackgroundMediaService.handleMediaKeyEvent(
            context,
            android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE)
        )
        assertTrue(BackgroundMediaService.isUserPausedByControl)
        assertFalse(BackgroundMediaService.currentIsPlaying)
        BackgroundMediaService.handleMediaKeyEvent(
            context,
            android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_PLAY)
        )
        assertFalse(BackgroundMediaService.isUserPausedByControl)
        assertTrue(BackgroundMediaService.currentIsPlaying)

        // YouTube MiniPlayer helper URL detection, offset clamping, and scripts
        assertTrue(com.example.util.YouTubeMiniPlayerHelper.isWatchUrl("https://m.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertFalse(com.example.util.YouTubeMiniPlayerHelper.isWatchUrl("https://m.youtube.com/"))
        assertFalse(com.example.util.YouTubeMiniPlayerHelper.isWatchUrl("https://m.youtube.com/shorts/abc12345678"))
        assertTrue(com.example.util.YouTubeMiniPlayerHelper.isFeedOrHomeUrl("https://m.youtube.com/"))
        assertTrue(com.example.util.YouTubeMiniPlayerHelper.isFeedOrHomeUrl("https://m.youtube.com/feed/subscriptions"))
        assertFalse(com.example.util.YouTubeMiniPlayerHelper.isFeedOrHomeUrl("https://m.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(com.example.util.YouTubeMiniPlayerHelper.isYouTubeShortsUrl("https://m.youtube.com/shorts/abc12345678"))
        assertEquals("dQw4w9WgXcQ", com.example.util.YouTubeMiniPlayerHelper.extractVideoId("https://m.youtube.com/watch?v=dQw4w9WgXcQ&t=12s"))
        assertEquals(-100f to -50f, com.example.util.YouTubeMiniPlayerHelper.clampOffset(-150f, -50f, -100f, 0f, -200f, 0f))
        assertTrue(com.example.util.YouTubeMiniPlayerHelper.buildMiniPlayerStyleScript(true).contains("webtube-miniplayer-style"))
        assertTrue(com.example.util.YouTubeMiniPlayerHelper.buildMiniPlayerStyleScript(false).contains("removeChild"))
        assertTrue(com.example.util.YouTubeMiniPlayerHelper.buildHomeClickInterceptorScript().contains("AndroidMiniPlayer"))

        val feedBlocker = com.example.util.YouTubeMiniPlayerHelper.buildFeedAutoplayBlockerScript()
        assertTrue(feedBlocker.contains("HTMLMediaElement.prototype.play"))
        assertTrue(feedBlocker.contains("navigator.mediaSession"))
        assertTrue(feedBlocker.contains("webtube-feed-silent-style"))
        assertTrue(feedBlocker.contains("MutationObserver"))
        assertTrue(com.example.util.YouTubeMiniPlayerHelper.isFeedBlockedMediaStreamUrl("rr1---sn-abc.googlevideo.com", "/videoplayback"))
        assertTrue(com.example.util.YouTubeMiniPlayerHelper.isFeedBlockedMediaStreamUrl("m.youtube.com", "/api/stats/playback"))
        assertFalse(com.example.util.YouTubeMiniPlayerHelper.isFeedBlockedMediaStreamUrl("i.ytimg.com", "/vi/abc/hqdefault.jpg"))
        assertFalse(com.example.util.YouTubeMiniPlayerHelper.isFeedBlockedMediaStreamUrl("m.youtube.com", "/"))

        val keepPlayingOn = com.example.util.YouTubeMiniPlayerHelper.buildMiniPlayerKeepPlayingScript(true)
        assertTrue(keepPlayingOn.contains("window.__webtubeOrigPause"))
        assertTrue(keepPlayingOn.contains("window.__webtubeMiniActive = true"))
        assertTrue(keepPlayingOn.contains("window.__webtubeMiniGuardActive = true"))
        assertTrue(keepPlayingOn.contains("window.__webtubeUserPaused = false"))
        val keepPlayingOff = com.example.util.YouTubeMiniPlayerHelper.buildMiniPlayerKeepPlayingScript(false)
        assertTrue(keepPlayingOff.contains("window.__webtubeMiniActive = false"))
        assertTrue(keepPlayingOff.contains("window.__webtubeMiniGuardActive = false"))

        // Verify PlaybackState includes fresh timestamp and all Bluetooth transport actions
        val playingState = BackgroundMediaService.buildPlaybackState(
            isPlaying = true,
            positionMs = 42_000L,
            elapsedRealtimeMs = 999_999L
        )
        assertEquals(android.media.session.PlaybackState.STATE_PLAYING, playingState.state)
        assertEquals(42_000L, playingState.position)
        assertEquals(999_999L, playingState.lastPositionUpdateTime)
        assertTrue((playingState.actions and android.media.session.PlaybackState.ACTION_PLAY_PAUSE) != 0L)
        assertTrue((playingState.actions and android.media.session.PlaybackState.ACTION_SKIP_TO_NEXT) != 0L)
        assertTrue((playingState.actions and android.media.session.PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0L)

        val pausedState = BackgroundMediaService.buildPlaybackState(
            isPlaying = false,
            positionMs = 42_000L,
            elapsedRealtimeMs = 1_000_500L
        )
        assertEquals(android.media.session.PlaybackState.STATE_PAUSED, pausedState.state)
        assertEquals(0.0f, pausedState.playbackSpeed, 0.001f)

        // Verify BackgroundMediaService keeps MediaSession active & exposes token for Activity binding
        val serviceController = org.robolectric.Robolectric.buildService(BackgroundMediaService::class.java).create()
        val service = serviceController.get()
        service.onStartCommand(
            android.content.Intent(context, BackgroundMediaService::class.java).apply {
                action = BackgroundMediaService.ACTION_START
                putExtra(BackgroundMediaService.EXTRA_TITLE, "Test Episode - AnimeSalt.cx")
                putExtra(BackgroundMediaService.EXTRA_IS_PLAYING, true)
            },
            0,
            1
        )
        assertTrue(BackgroundMediaService.hasActiveSession())
        assertTrue(BackgroundMediaService.mediaSessionTokenFlow.value != null)
        assertEquals("Test Episode", BackgroundMediaService.currentTitle)

        service.onStartCommand(
            android.content.Intent(context, BackgroundMediaService::class.java).apply {
                action = BackgroundMediaService.ACTION_STOP
            },
            0,
            2
        )
        assertFalse(BackgroundMediaService.hasActiveSession())
        assertEquals(null, BackgroundMediaService.mediaSessionTokenFlow.value)
        serviceController.destroy()
    }

    @Test
    fun `AccountSessionManager persists multiple accounts and excludes guest mode`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences(
            com.example.util.AccountSessionManager.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        prefs.edit().clear().commit()

        val fakeJar = mutableMapOf<String, String>()
        val writtenHeaders = mutableListOf<Pair<String, String>>()
        var clearCount = 0
        var flushCount = 0

        val reader: (String) -> String? = { url -> fakeJar[url] }
        val writer: (String, String) -> Unit = { url, header ->
            writtenHeaders.add(url to header)
            val pair = header.substringBefore(';').trim()
            val existing = fakeJar[url]
            fakeJar[url] = if (existing.isNullOrBlank()) pair else "$existing; $pair"
        }
        val flusher: () -> Unit = { flushCount++ }
        val clearer: () -> Unit = {
            clearCount++
            fakeJar.clear()
        }

        // 1. Create first saved account and simulate signing in
        val state1 = com.example.util.AccountSessionManager.createAndActivateAccount(
            context = context,
            requestedLabel = "Personal",
            currentActiveAccountId = null,
            currentlyInGuestMode = false,
            cookieReader = reader,
            sessionClearer = clearer
        )
        val personalId = state1.activeAccountId!!
        assertEquals(1, state1.accounts.size)
        assertEquals("Personal", state1.accounts.first().label)
        assertFalse(state1.isGuestMode)

        fakeJar["https://accounts.google.com/"] = "SID=personal_sid; __Host-1PLSID=host_token_1"
        fakeJar["https://m.youtube.com/"] = "LOGIN_INFO=personal_yt; PREF=f6=400"

        // 2. Create second saved account (should snapshot Personal first and clear live jar)
        val state2 = com.example.util.AccountSessionManager.createAndActivateAccount(
            context = context,
            requestedLabel = "Studio",
            currentActiveAccountId = personalId,
            currentlyInGuestMode = false,
            cookieReader = reader,
            sessionClearer = clearer
        )
        val studioId = state2.activeAccountId!!
        assertEquals(2, state2.accounts.size)
        assertTrue(com.example.util.AccountSessionManager.hasSavedSnapshot(context, personalId))
        assertTrue(fakeJar.isEmpty())

        fakeJar["https://accounts.google.com/"] = "SID=studio_sid"
        fakeJar["https://studio.youtube.com/"] = "LOGIN_INFO=studio_yt"

        // 3. Enter Guest Mode (snapshots Studio, then wipes live jar)
        val guestState = com.example.util.AccountSessionManager.enterGuestMode(
            context = context,
            currentActiveAccountId = studioId,
            currentlyInGuestMode = false,
            cookieReader = reader,
            sessionClearer = clearer
        )
        assertTrue(guestState.isGuestMode)
        assertEquals("Guest", guestState.activeBadgeLabel)
        assertTrue(com.example.util.AccountSessionManager.hasSavedSnapshot(context, studioId))
        assertTrue(fakeJar.isEmpty())

        // Attempt to capture cookies while in Guest Mode -> must be refused
        fakeJar["https://m.youtube.com/"] = "LOGIN_INFO=guest_secret_should_not_persist"
        val guestSaved = com.example.util.AccountSessionManager.captureCurrentSessionForAccount(
            context = context,
            accountId = studioId,
            isGuestMode = true,
            cookieReader = reader
        )
        assertFalse(guestSaved)

        // 4. Exit Guest Mode (wipes guest cookies, restores Studio without persisting guest data)
        val afterGuest = com.example.util.AccountSessionManager.exitGuestMode(
            context = context,
            restoreAccountId = studioId,
            cookieWriter = writer,
            cookieFlusher = flusher,
            sessionClearer = clearer
        )
        assertFalse(afterGuest.isGuestMode)
        assertEquals(studioId, afterGuest.activeAccountId)
        assertFalse(fakeJar["https://m.youtube.com/"].orEmpty().contains("guest_secret"))
        assertTrue(fakeJar["https://studio.youtube.com/"].orEmpty().contains("LOGIN_INFO=studio_yt"))

        // 5. Switch back to Personal and verify __Host- has no Domain= and shared cookies get Domain=.google.com/.youtube.com
        writtenHeaders.clear()
        val switchedToPersonal = com.example.util.AccountSessionManager.switchToAccount(
            context = context,
            targetAccountId = personalId,
            currentActiveAccountId = studioId,
            currentlyInGuestMode = false,
            cookieReader = reader,
            cookieWriter = writer,
            cookieFlusher = flusher,
            sessionClearer = clearer
        )
        assertEquals(personalId, switchedToPersonal.activeAccountId)
        val hostHeader = writtenHeaders.firstOrNull { it.second.startsWith("__Host-1PLSID=") }?.second
        val sidHeader = writtenHeaders.firstOrNull { it.second.startsWith("SID=personal_sid") }?.second
        val ytHeader = writtenHeaders.firstOrNull { it.second.startsWith("LOGIN_INFO=personal_yt") }?.second
        assertTrue(hostHeader != null && !hostHeader.contains("Domain=", ignoreCase = true) && hostHeader.contains("Secure"))
        assertTrue(sidHeader != null && sidHeader.contains("Domain=.google.com"))
        assertTrue(ytHeader != null && ytHeader.contains("Domain=.youtube.com"))

        // 6. Rename and remove account
        val renamed = com.example.util.AccountSessionManager.renameAccount(
            context = context,
            accountId = personalId,
            newLabel = "Main Channel",
            currentlyInGuestMode = false
        )
        assertEquals("Main Channel", renamed.activeAccount?.label)

        val afterRemove = com.example.util.AccountSessionManager.removeAccount(
            context = context,
            accountId = studioId,
            currentlyInGuestMode = false,
            cookieWriter = writer,
            cookieFlusher = flusher,
            sessionClearer = clearer
        )
        assertEquals(1, afterRemove.accounts.size)
        assertFalse(com.example.util.AccountSessionManager.hasSavedSnapshot(context, studioId))
        assertTrue(clearCount >= 4)
        assertTrue(flushCount >= 2)
    }

    @Test
    fun `TubeDeckViewModel does not persist URLs or watch history in Guest Mode`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val mainPrefs = app.getSharedPreferences("tubedeck_prefs", Context.MODE_PRIVATE)
        mainPrefs.edit().clear().commit()
        val accountPrefs = app.getSharedPreferences(
            com.example.util.AccountSessionManager.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        accountPrefs.edit().clear().commit()

        val vm = TubeDeckViewModel(app)
        vm.enterGuestMode()
        assertTrue(vm.uiState.value.accountCenterState.isGuestMode)

        vm.updateWebPageProgress(
            portal = WebPortal.YOUTUBE_MOBILE,
            url = "https://m.youtube.com/watch?v=guestVideo99",
            title = "Guest Only Video - YouTube",
            isLoading = false,
            progress = 100,
            canGoBack = true,
            canGoForward = false
        )

        assertEquals(null, mainPrefs.getString("key_last_yt_url", null))
        assertEquals(WebPortal.YOUTUBE_MOBILE.baseUrl, vm.uiState.value.lastVisitedYoutubeUrl)
        assertTrue(vm.uiState.value.watchHistory.isEmpty())

        vm.exitGuestMode()
        assertFalse(vm.uiState.value.accountCenterState.isGuestMode)
        assertEquals(null, mainPrefs.getString("key_last_yt_url", null))
        assertTrue(vm.uiState.value.watchHistory.isEmpty())

        // Verify non-guest mode still persists normally
        vm.updateWebPageProgress(
            portal = WebPortal.YOUTUBE_MOBILE,
            url = "https://m.youtube.com/watch?v=savedVideo01",
            title = "Saved User Video - YouTube",
            isLoading = false,
            progress = 100,
            canGoBack = true,
            canGoForward = false
        )
        assertEquals("https://m.youtube.com/watch?v=savedVideo01", mainPrefs.getString("key_last_yt_url", null))
        assertEquals(1, vm.uiState.value.watchHistory.size)
        assertEquals("Saved User Video", vm.uiState.value.watchHistory.first().title)
    }

    @Test
    fun `Burn Junks preserves login session files when preserveLoginSessions is true`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val junkFile = java.io.File(app.cacheDir, "http_junk.bin").apply { writeText("junk") }
        val updatesDir = java.io.File(app.cacheDir, "updates").apply { mkdirs() }
        val stagedApk = java.io.File(updatesDir, "update.apk").apply { writeText("apk") }

        val webViewRoot = java.io.File(app.applicationInfo.dataDir, "app_webview/Default").apply { mkdirs() }
        val httpCacheDir = java.io.File(webViewRoot, "Cache").apply { mkdirs() }
        val httpCacheEntry = java.io.File(httpCacheDir, "data_0").apply { writeText("cache") }
        val cookiesFile = java.io.File(webViewRoot, "Cookies").apply { writeText("sqlite-cookies") }
        val localStorageDir = java.io.File(webViewRoot, "Local Storage").apply { mkdirs() }
        val localStorageEntry = java.io.File(localStorageDir, "00001.ldb").apply { writeText("storage") }

        val report = com.example.util.WebCacheCleaner.burnAllSiteCaches(
            context = app,
            preserveLoginSessions = true
        )
        assertFalse(junkFile.exists())
        assertFalse(stagedApk.exists())
        assertFalse(httpCacheEntry.exists())
        assertTrue(cookiesFile.exists())
        assertTrue(localStorageEntry.exists())
        assertTrue(report.bytesFreed >= 12L)

        // Verify restoreSavedSessionIfLiveMissing recovers cookies only when live auth cookies are missing
        val accountPrefs = app.getSharedPreferences(
            com.example.util.AccountSessionManager.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        accountPrefs.edit().clear().commit()
        val fakeJar = mutableMapOf<String, String>()
        val state = com.example.util.AccountSessionManager.createAndActivateAccount(
            context = app,
            requestedLabel = "Main",
            currentActiveAccountId = null,
            currentlyInGuestMode = false,
            cookieReader = { fakeJar[it] },
            sessionClearer = { fakeJar.clear() }
        )
        val accountId = state.activeAccountId!!
        fakeJar["https://m.youtube.com/"] = "LOGIN_INFO=token123; SAPISID=sapi456"
        assertTrue(
            com.example.util.AccountSessionManager.captureCurrentSessionForAccount(
                context = app,
                accountId = accountId,
                isGuestMode = false,
                cookieReader = { fakeJar[it] }
            )
        )

        // Live cookies wiped -> should restore
        fakeJar.clear()
        val written = mutableListOf<String>()
        val restored = com.example.util.AccountSessionManager.restoreSavedSessionIfLiveMissing(
            context = app,
            accountId = accountId,
            isGuestMode = false,
            cookieReader = { fakeJar[it] },
            cookieWriter = { url, header ->
                written.add(header)
                val pair = header.substringBefore(';').trim()
                val existing = fakeJar[url]
                fakeJar[url] = if (existing.isNullOrBlank()) pair else "$existing; $pair"
            },
            cookieFlusher = {}
        )
        assertTrue(restored)
        assertTrue(fakeJar["https://m.youtube.com/"].orEmpty().contains("LOGIN_INFO=token123"))
        assertTrue(written.all { it.contains("Max-Age=31536000") })

        // Calling again when live cookies exist -> no-op
        val restoredAgain = com.example.util.AccountSessionManager.restoreSavedSessionIfLiveMissing(
            context = app,
            accountId = accountId,
            isGuestMode = false,
            cookieReader = { fakeJar[it] },
            cookieWriter = { _, _ -> throw AssertionError("Should not overwrite live auth cookies") },
            cookieFlusher = {}
        )
        assertFalse(restoredAgain)
    }
}
