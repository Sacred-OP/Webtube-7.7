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
        assertEquals("7.5 beta", context.getString(R.string.app_version))
        assertEquals("DONT WORRY PABITRA IS HERE", context.getString(R.string.app_description))
        assertEquals("7.5 beta", BuildConfig.VERSION_NAME)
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
        assertTrue(viewModel.uiState.value.isDownloadSheetOpen)
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", viewModel.uiState.value.downloadTargetUrl)
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", viewModel.uiState.value.copiedVideoUrl)
        viewModel.closeDownloaderWindow()
        assertFalse(viewModel.uiState.value.isDownloadSheetOpen)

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

        // yt-dlp request builder checks
        val outDir = java.io.File(app.cacheDir, "test_ytdlp_out")
        val opusReq = com.example.util.YtDlpDownloadManager.buildRequestForPreset(
            url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            outputDir = outDir,
            preset = com.example.model.DownloadQualityPreset.AUDIO_OPUS
        )
        val opusArgs = opusReq.buildCommand()
        assertTrue(opusArgs.contains("--embed-metadata"))
        assertTrue(opusArgs.contains("--embed-thumbnail"))
        assertTrue(opusArgs.contains("opus"))

        val videoReq = com.example.util.YtDlpDownloadManager.buildRequestForPreset(
            url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            outputDir = outDir,
            preset = com.example.model.DownloadQualityPreset.VIDEO_720P
        )
        val videoArgs = videoReq.buildCommand()
        assertTrue(videoArgs.contains("mp4"))

        val customReq = com.example.util.YtDlpDownloadManager.buildRequestForPreset(
            url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            outputDir = outDir,
            preset = com.example.model.DownloadQualityPreset.CUSTOM,
            customFormat = "bestvideo[ext=mp4]+bestaudio"
        )
        assertTrue(customReq.buildCommand().contains("bestvideo[ext=mp4]+bestaudio"))

        // Deep WebCacheCleaner wipes cache files while preserving updates/ APK staging dir
        val junkFile = java.io.File(app.cacheDir, "site_junk.bin").apply { writeText("cached-data") }
        val updateDir = java.io.File(app.cacheDir, "updates").apply { mkdirs() }
        val stagedApk = java.io.File(updateDir, "pending.apk").apply { writeText("apk") }
        val report = com.example.util.WebCacheCleaner.burnAllSiteCaches(app)
        assertFalse(junkFile.exists())
        assertTrue(stagedApk.exists())
        assertTrue(report.bytesFreed >= 11L)
        stagedApk.delete()
        updateDir.delete()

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
}
