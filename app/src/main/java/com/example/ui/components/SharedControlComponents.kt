package com.example.ui.components

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.StayCurrentLandscape
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.model.ToolbarActionId
import com.example.ui.theme.SafeClickableSurface
import com.example.ui.theme.SafePrimaryButton
import com.example.util.DownloadSource
import com.example.util.ExternalBrowserHelper
import com.example.util.NetworkUtils
import com.example.util.WebDownloadHelper
import kotlinx.coroutines.delay
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * Relocatable (freely draggable) and hideable side-bar style Floating Settings Button.
 * Adapts automatically between Portrait and Landscape modes.
 * Contains pure icon-only controls (no text/name views inside):
 * - Quick Theme Switch icon button
 * - Reload icon button
 * - Remove Ads (Ad-Block) icon button
 * - Screen-Off Media Play (Background Play) icon button
 * - Copy Video Link & Open Floating Downloader icon button
 * - Landscape / Portrait Orientation Switch icon button
 * - Optional Pin/Bookmark Current Page icon button
 * - Optional Return to App Selector icon button
 * - Hide to Side-Bar Edge icon button
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FloatingSettingsMenu(
    isDarkTheme: Boolean,
    isAdBlockEnabled: Boolean,
    isBackgroundPlayEnabled: Boolean,
    isLandscapeMode: Boolean,
    isLoading: Boolean,
    onToggleTheme: () -> Unit,
    onToggleAdBlock: () -> Unit,
    onToggleBackgroundPlay: () -> Unit,
    onToggleLandscapeMode: () -> Unit,
    onCopyVideoAndOpenDownloader: () -> Unit,
    onReload: () -> Unit,
    modifier: Modifier = Modifier,
    showYouTubeWebControls: Boolean = false,
    isCurrentPagePinned: Boolean = false,
    toolbarOrder: List<ToolbarActionId> = ToolbarActionId.DEFAULT_ORDER,
    onOpenAdvancedTools: (() -> Unit)? = null,
    onTogglePinCurrentPage: (() -> Unit)? = null,
    onReturnToSelector: (() -> Unit)? = null
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var isHiddenToEdge by rememberSaveable { mutableStateOf(false) }
    var isDockedLeft by rememberSaveable { mutableStateOf(false) }

    // Normalized position fractions (0f..1f) so dragging persists across Portrait <-> Landscape
    var xFraction by rememberSaveable { mutableFloatStateOf(0.84f) }
    var yFraction by rememberSaveable { mutableFloatStateOf(0.74f) }
    var measuredPodWidthPx by rememberSaveable { mutableFloatStateOf(0f) }
    var measuredPodHeightPx by rememberSaveable { mutableFloatStateOf(0f) }

    LaunchedEffect(showYouTubeWebControls, onTogglePinCurrentPage != null, onReturnToSelector != null, onOpenAdvancedTools != null, toolbarOrder) {
        measuredPodWidthPx = 0f
        measuredPodHeightPx = 0f
    }

    val gearRotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "SettingsGearRotation"
    )

    val density = LocalDensity.current
    val safeInsets = WindowInsets.statusBars
        .union(WindowInsets.navigationBars)
        .union(WindowInsets.displayCutout)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(safeInsets)
    ) {
        val isLandscapeContainer = maxWidth > maxHeight || isLandscapeMode
        val containerWidthPx = with(density) { maxWidth.toPx().coerceAtLeast(1f) }
        val containerHeightPx = with(density) { maxHeight.toPx().coerceAtLeast(1f) }
        val fabSizeDp = 48.dp
        val fabSizePx = with(density) { fabSizeDp.toPx() }
        val edgeMarginPx = with(density) { 10.dp.toPx() }
        val gapPx = with(density) { 8.dp.toPx() }

        val maxOffsetX = (containerWidthPx - fabSizePx - edgeMarginPx).coerceAtLeast(edgeMarginPx)
        val maxOffsetY = (containerHeightPx - fabSizePx - edgeMarginPx).coerceAtLeast(edgeMarginPx)

        val currentX = (xFraction * containerWidthPx).coerceIn(edgeMarginPx, maxOffsetX)
        val currentY = (yFraction * containerHeightPx).coerceIn(edgeMarginPx, maxOffsetY)

        // Always keep latest state references for pointerInput closures so repeated drags never jump
        val latestX by rememberUpdatedState(currentX)
        val latestY by rememberUpdatedState(currentY)
        val latestMaxOffsetX by rememberUpdatedState(maxOffsetX)
        val latestMaxOffsetY by rememberUpdatedState(maxOffsetY)

        if (isHiddenToEdge) {
            // Slim Side-Bar Edge Handle (flush against Left or Right screen edge, draggable vertically)
            val handleWidthDp = 22.dp
            val handleHeightDp = 52.dp
            val handleWidthPx = with(density) { handleWidthDp.toPx() }
            val handleX = if (isDockedLeft) 0f else (containerWidthPx - handleWidthPx).coerceAtLeast(0f)

            val handleShape = if (isDockedLeft) {
                RoundedCornerShape(topStart = 0.dp, bottomStart = 0.dp, topEnd = 10.dp, bottomEnd = 10.dp)
            } else {
                RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp, topEnd = 0.dp, bottomEnd = 0.dp)
            }

            SafeClickableSurface(
                onClick = {
                    isHiddenToEdge = false
                    xFraction = if (isDockedLeft) {
                        (edgeMarginPx / containerWidthPx).coerceIn(0.02f, 0.95f)
                    } else {
                        (latestMaxOffsetX / containerWidthPx).coerceIn(0.02f, 0.95f)
                    }
                },
                shape = handleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier
                    .offset { IntOffset(handleX.roundToInt(), currentY.roundToInt()) }
                    .width(handleWidthDp)
                    .height(handleHeightDp)
                    .pointerInput(containerHeightPx) {
                        var dragY = 0f
                        detectDragGestures(
                            onDragStart = { dragY = latestY }
                        ) { change, dragAmount ->
                            change.consume()
                            dragY = (dragY + dragAmount.y).coerceIn(edgeMarginPx, latestMaxOffsetY)
                            yFraction = (dragY / containerHeightPx).coerceIn(0.02f, 0.96f)
                        }
                    }
                    .testTag("floating_sidebar_handle")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isDockedLeft) {
                            Icons.AutoMirrored.Filled.KeyboardArrowRight
                        } else {
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft
                        },
                        contentDescription = stringResource(R.string.show_sidebar_content_desc),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        } else {
            // Expandable Icon-Only Menu Pod:
            // In Landscape mode, uses a compact 2-column grid so it fits comfortably in shorter screen height.
            val expandDownwards = yFraction < 0.45f
            val fallbackPodWidthPx = with(density) {
                (if (isLandscapeContainer) 96.dp else 50.dp).toPx()
            }
            val effectivePodWidthPx = if (measuredPodWidthPx > 0f) measuredPodWidthPx else fallbackPodWidthPx
            val podX = (currentX + (fabSizePx - effectivePodWidthPx) / 2f)
                .coerceIn(edgeMarginPx, (containerWidthPx - effectivePodWidthPx - edgeMarginPx).coerceAtLeast(edgeMarginPx))

            val fallbackPodHeightPx = with(density) {
                val baseItems = 3 +
                    (if (showYouTubeWebControls) 4 else 0) +
                    (if (onOpenAdvancedTools != null) 1 else 0) +
                    (if (onTogglePinCurrentPage != null) 1 else 0) +
                    (if (onReturnToSelector != null) 1 else 0)
                if (isLandscapeContainer) {
                    val rows = (baseItems + 1) / 2
                    (rows * 42 + 12).dp.toPx()
                } else {
                    (baseItems * 42 + 12).dp.toPx()
                }
            }
            val effectivePodHeightPx = if (measuredPodHeightPx > 0f) measuredPodHeightPx else fallbackPodHeightPx

            val podY = if (expandDownwards) {
                (currentY + fabSizePx + gapPx)
                    .coerceAtMost((containerHeightPx - effectivePodHeightPx - edgeMarginPx).coerceAtLeast(edgeMarginPx))
            } else {
                (currentY - effectivePodHeightPx - gapPx).coerceAtLeast(edgeMarginPx)
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(160)) + scaleIn(initialScale = 0.85f),
                exit = fadeOut(tween(130)) + scaleOut(targetScale = 0.85f),
                modifier = Modifier.offset { IntOffset(podX.roundToInt(), podY.roundToInt()) }
            ) {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f)
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier
                        .heightIn(max = maxHeight * 0.82f)
                        .widthIn(max = if (isLandscapeContainer) 104.dp else 54.dp)
                        .onSizeChanged { size ->
                            if (size.width > 0 && size.height > 0) {
                                measuredPodWidthPx = size.width.toFloat()
                                measuredPodHeightPx = size.height.toFloat()
                            }
                        }
                        .testTag("floating_settings_menu")
                ) {
                    val menuContent: @Composable () -> Unit = {
                        toolbarOrder.forEach { action ->
                            when (action) {
                                ToolbarActionId.THEME -> QuickThemeSwitchButton(
                                    isDarkTheme = isDarkTheme,
                                    onToggleTheme = onToggleTheme
                                )

                                ToolbarActionId.RELOAD -> if (showYouTubeWebControls) {
                                    QuickReloadButton(
                                        isLoading = isLoading,
                                        onReload = {
                                            onReload()
                                            expanded = false
                                        }
                                    )
                                }

                                ToolbarActionId.AD_BLOCK -> if (showYouTubeWebControls) {
                                    QuickAdBlockButton(
                                        isAdBlockEnabled = isAdBlockEnabled,
                                        onToggleAdBlock = onToggleAdBlock
                                    )
                                }

                                ToolbarActionId.BG_PLAY -> if (showYouTubeWebControls) {
                                    QuickBackgroundPlayButton(
                                        isBackgroundPlayEnabled = isBackgroundPlayEnabled,
                                        onToggleBackgroundPlay = onToggleBackgroundPlay
                                    )
                                }

                                ToolbarActionId.DOWNLOAD -> if (showYouTubeWebControls) {
                                    QuickVideoDownloaderButton(
                                        onCopyAndOpenDownloader = {
                                            expanded = false
                                            onCopyVideoAndOpenDownloader()
                                        }
                                    )
                                }

                                ToolbarActionId.LANDSCAPE -> QuickOrientationButton(
                                    isLandscapeMode = isLandscapeMode,
                                    onToggleOrientation = onToggleLandscapeMode
                                )

                                ToolbarActionId.PIN -> if (onTogglePinCurrentPage != null) {
                                    QuickPinPageButton(
                                        isPinned = isCurrentPagePinned,
                                        onTogglePin = onTogglePinCurrentPage
                                    )
                                }

                                ToolbarActionId.HOME -> if (onReturnToSelector != null) {
                                    SafeClickableSurface(
                                        onClick = {
                                            expanded = false
                                            onReturnToSelector()
                                        },
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                                        ),
                                        modifier = Modifier
                                            .size(36.dp)
                                            .testTag("back_to_selector_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Filled.Apps,
                                                contentDescription = stringResource(R.string.back_to_hub_content_desc),
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }
                                }

                                ToolbarActionId.ADVANCED -> if (onOpenAdvancedTools != null) {
                                    QuickAdvancedToolsButton(
                                        onClick = {
                                            expanded = false
                                            onOpenAdvancedTools()
                                        }
                                    )
                                }

                                ToolbarActionId.HIDE -> SafeClickableSurface(
                                    onClick = {
                                        expanded = false
                                        isDockedLeft = latestX < (containerWidthPx / 2f)
                                        isHiddenToEdge = true
                                    },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                    ),
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("hide_floating_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isDockedLeft) {
                                                Icons.AutoMirrored.Filled.KeyboardArrowLeft
                                            } else {
                                                Icons.AutoMirrored.Filled.KeyboardArrowRight
                                            },
                                            contentDescription = stringResource(R.string.hide_sidebar_content_desc),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (isLandscapeContainer) {
                        FlowRow(
                            maxItemsInEachRow = 2,
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(6.dp)
                        ) {
                            menuContent()
                        }
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(6.dp)
                        ) {
                            menuContent()
                        }
                    }
                }
            }

            // Main Draggable Floating Gear Button
            Box(
                modifier = Modifier
                    .offset { IntOffset(currentX.roundToInt(), currentY.roundToInt()) }
                    .pointerInput(containerWidthPx, containerHeightPx) {
                        var dragX = 0f
                        var dragY = 0f
                        detectDragGestures(
                            onDragStart = {
                                dragX = latestX
                                dragY = latestY
                            },
                            onDragEnd = {
                                isDockedLeft = dragX < (containerWidthPx / 2f)
                                // Auto-hide into side-bar handle if dragged flush against the outer left/right edge
                                if (dragX <= edgeMarginPx * 0.35f) {
                                    isDockedLeft = true
                                    expanded = false
                                    isHiddenToEdge = true
                                    xFraction = (edgeMarginPx / containerWidthPx).coerceIn(0.02f, 0.95f)
                                } else if (dragX >= latestMaxOffsetX + edgeMarginPx * 0.65f) {
                                    isDockedLeft = false
                                    expanded = false
                                    isHiddenToEdge = true
                                    xFraction = (latestMaxOffsetX / containerWidthPx).coerceIn(0.02f, 0.95f)
                                } else {
                                    // Keep the button at its exact relocated coordinates
                                    xFraction = (dragX.coerceIn(edgeMarginPx, latestMaxOffsetX) / containerWidthPx)
                                        .coerceIn(0.02f, 0.95f)
                                    yFraction = (dragY.coerceIn(edgeMarginPx, latestMaxOffsetY) / containerHeightPx)
                                        .coerceIn(0.02f, 0.96f)
                                }
                            }
                        ) { change, dragAmount ->
                            change.consume()
                            dragX = (dragX + dragAmount.x).coerceIn(0f, containerWidthPx - fabSizePx)
                            dragY = (dragY + dragAmount.y).coerceIn(edgeMarginPx, latestMaxOffsetY)
                            xFraction = (dragX / containerWidthPx).coerceIn(0f, 0.98f)
                            yFraction = (dragY / containerHeightPx).coerceIn(0.02f, 0.96f)
                            isDockedLeft = dragX < (containerWidthPx / 2f)
                        }
                    }
            ) {
                MainFloatingGearButton(
                    expanded = expanded,
                    gearRotation = gearRotation,
                    onClick = { expanded = !expanded },
                    sizeDp = fabSizeDp
                )
            }
        }
    }
}

/**
 * Draggable Floating Window overlay that opens https://www.snapyt.app/
 * with the copied YouTube video link ready to paste (and auto-filled into the downloader input),
 * featuring a prominent X mark button in the top-right corner to close the window.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun FloatingDownloaderWindow(
    downloaderUrl: String,
    copiedVideoUrl: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onDownloadStatus: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var isLoading by remember { mutableStateOf(true) }
    var loadProgress by remember { mutableIntStateOf(15) }
    var hasOfflineError by remember { mutableStateOf(!NetworkUtils.isInternetAvailable(context)) }
    var floatingWebViewRef by remember { mutableStateOf<WebView?>(null) }
    var currentWebsiteUrl by remember(downloaderUrl) { mutableStateOf(downloaderUrl) }

    // Normalized window offset so user can drag the floating window around the screen
    var winXFraction by rememberSaveable { mutableFloatStateOf(0.05f) }
    var winYFraction by rememberSaveable { mutableFloatStateOf(0.08f) }

    val latestCopiedUrl by rememberUpdatedState(copiedVideoUrl)
    val latestOnDownloadStatus by rememberUpdatedState(onDownloadStatus)

    // Re-inject copied video URL if the user taps the Download button again while window is open
    LaunchedEffect(copiedVideoUrl, floatingWebViewRef) {
        val view = floatingWebViewRef
        if (view != null && copiedVideoUrl.isNotBlank()) {
            autoFillVideoLinkInDownloader(view, copiedVideoUrl)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            floatingWebViewRef?.apply {
                stopLoading()
                onPause()
            }
            floatingWebViewRef = null
        }
    }

    val safeInsets = WindowInsets.statusBars
        .union(WindowInsets.navigationBars)
        .union(WindowInsets.displayCutout)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(safeInsets)
    ) {
        val isLandscape = maxWidth > maxHeight
        val windowWidthDp = if (isLandscape) {
            (maxWidth * 0.78f).coerceIn(320.dp, 680.dp)
        } else {
            (maxWidth * 0.92f).coerceIn(280.dp, 500.dp)
        }
        val windowHeightDp = if (isLandscape) {
            (maxHeight * 0.86f).coerceIn(240.dp, 520.dp)
        } else {
            (maxHeight * 0.72f).coerceIn(340.dp, 640.dp)
        }

        val containerWidthPx = with(density) { maxWidth.toPx().coerceAtLeast(1f) }
        val containerHeightPx = with(density) { maxHeight.toPx().coerceAtLeast(1f) }
        val windowWidthPx = with(density) { windowWidthDp.toPx() }
        val windowHeightPx = with(density) { windowHeightDp.toPx() }
        val maxWinX = (containerWidthPx - windowWidthPx).coerceAtLeast(0f)
        val maxWinY = (containerHeightPx - windowHeightPx).coerceAtLeast(0f)

        val currentWinX = (winXFraction * containerWidthPx).coerceIn(0f, maxWinX)
        val currentWinY = (winYFraction * containerHeightPx).coerceIn(0f, maxWinY)

        val latestWinX by rememberUpdatedState(currentWinX)
        val latestWinY by rememberUpdatedState(currentWinY)
        val latestMaxWinX by rememberUpdatedState(maxWinX)
        val latestMaxWinY by rememberUpdatedState(maxWinY)

        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 16.dp),
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
            modifier = Modifier
                .offset { IntOffset(currentWinX.roundToInt(), currentWinY.roundToInt()) }
                .width(windowWidthDp)
                .height(windowHeightDp)
                .testTag("floating_downloader_window")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Draggable Floating Window Header with Paste/Copy Helper & X Close Button
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .pointerInput(containerWidthPx, containerHeightPx) {
                            var dragX = 0f
                            var dragY = 0f
                            detectDragGestures(
                                onDragStart = {
                                    dragX = latestWinX
                                    dragY = latestWinY
                                }
                            ) { change, dragAmount ->
                                change.consume()
                                dragX = (dragX + dragAmount.x).coerceIn(0f, latestMaxWinX)
                                dragY = (dragY + dragAmount.y).coerceIn(0f, latestMaxWinY)
                                winXFraction = (dragX / containerWidthPx).coerceIn(0f, 0.95f)
                                winYFraction = (dragY / containerHeightPx).coerceIn(0f, 0.95f)
                            }
                        }
                        .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DragIndicator,
                            contentDescription = "Drag floating downloader window",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        // 1-tap button to re-copy & auto-paste the copied video link into the downloader
                        SafeClickableSurface(
                            onClick = {
                                if (latestCopiedUrl.isNotBlank()) {
                                    try {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        clipboard?.setPrimaryClip(
                                            ClipData.newPlainText("YouTube Video Link", latestCopiedUrl)
                                        )
                                    } catch (_: Throwable) {
                                    }
                                    floatingWebViewRef?.let { view ->
                                        autoFillVideoLinkInDownloader(view, latestCopiedUrl)
                                    }
                                }
                            },
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .defaultMinSize(minHeight = 36.dp)
                                .testTag("paste_video_link_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentPaste,
                                    contentDescription = "Paste copied video link",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.paste_video_link_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        // Button beside Paste Video Link to open the website URL in Chrome or another browser
                        SafeClickableSurface(
                            onClick = {
                                val websiteLink = currentWebsiteUrl.ifBlank { downloaderUrl }
                                ExternalBrowserHelper.openInBrowser(
                                    context = context,
                                    url = websiteLink,
                                    chooserTitle = context.getString(R.string.open_in_browser_label),
                                    onStatus = { msg -> latestOnDownloadStatus(msg) }
                                )
                            },
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.9f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 36.dp)
                                .testTag("open_website_in_browser_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = stringResource(R.string.open_in_browser_desc),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.open_in_browser_short),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    // X mark button to close the floating downloader window
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                    ) {
                        SafeClickableSurface(
                            onClick = onClose,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("close_floating_downloader_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.close_downloader_window_desc),
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                if (isLoading) {
                    LinearProgressIndicator(
                        progress = { (loadProgress.coerceIn(5, 100)) / 100f },
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                    )
                }

                // Embedded Downloader WebView + YOU ARE OFFLINE Overlay
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                try {
                                    val cm = CookieManager.getInstance()
                                    cm.setAcceptCookie(true)
                                    cm.setAcceptThirdPartyCookies(this, true)
                                } catch (_: Throwable) {
                                }

                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    databaseEnabled = true
                                    loadsImagesAutomatically = true
                                    javaScriptCanOpenWindowsAutomatically = true
                                    setSupportMultipleWindows(true)
                                    allowFileAccess = true
                                    allowContentAccess = true
                                    useWideViewPort = true
                                    loadWithOverviewMode = true
                                    setSupportZoom(true)
                                    builtInZoomControls = true
                                    displayZoomControls = false
                                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                    cacheMode = WebSettings.LOAD_DEFAULT
                                    userAgentString =
                                        "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                                }

                                WebDownloadHelper.attachDownloadSupport(
                                    webView = this,
                                    source = DownloadSource.SNAP_YT,
                                    onStatusMessage = { msg -> latestOnDownloadStatus(msg) }
                                )

                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val uri = request?.url ?: return false
                                        val urlStr = uri.toString()
                                        val scheme = uri.scheme?.lowercase() ?: return false
                                        val host = uri.host?.lowercase().orEmpty()

                                        if (WebDownloadHelper.isBlockedAdHost(host)) {
                                            return true
                                        }

                                        if (view != null && WebDownloadHelper.isDirectDownloadOrStreamUrl(urlStr)) {
                                            WebDownloadHelper.handleWebViewDownload(
                                                webView = view,
                                                url = urlStr,
                                                userAgent = view.settings.userAgentString,
                                                contentDisposition = null,
                                                mimeType = null,
                                                source = DownloadSource.SNAP_YT,
                                                onStatusMessage = { msg -> latestOnDownloadStatus(msg) }
                                            )
                                            return true
                                        }

                                        if (scheme == "http" || scheme == "https") {
                                            if (request.isForMainFrame && view != null && !NetworkUtils.isInternetAvailable(view.context)) {
                                                hasOfflineError = true
                                                return true
                                            }
                                            return false
                                        }
                                        return true
                                    }

                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        super.onPageStarted(view, url, favicon)
                                        if (!url.isNullOrBlank() && (url.startsWith("http://") || url.startsWith("https://"))) {
                                            currentWebsiteUrl = url
                                        }
                                        if (view != null && !NetworkUtils.isInternetAvailable(view.context)) {
                                            hasOfflineError = true
                                            isLoading = false
                                            return
                                        }
                                        isLoading = true
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        super.onPageFinished(view, url)
                                        isLoading = false
                                        if (!url.isNullOrBlank() && (url.startsWith("http://") || url.startsWith("https://"))) {
                                            currentWebsiteUrl = url
                                        }
                                        val pageTitle = view?.title.orEmpty()
                                        if (view != null && (!NetworkUtils.isInternetAvailable(view.context) ||
                                                pageTitle.contains("Webpage not available", ignoreCase = true))
                                        ) {
                                            hasOfflineError = true
                                            return
                                        }
                                        if (view != null) {
                                            WebDownloadHelper.injectDomDownloadInterceptor(view)
                                            if (latestCopiedUrl.isNotBlank()) {
                                                autoFillVideoLinkInDownloader(view, latestCopiedUrl)
                                            }
                                        }
                                    }

                                    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                        super.doUpdateVisitedHistory(view, url, isReload)
                                        if (!url.isNullOrBlank() && (url.startsWith("http://") || url.startsWith("https://"))) {
                                            currentWebsiteUrl = url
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
                                            desc.contains("ERR_NETWORK_CHANGED", ignoreCase = true)
                                        if ((request?.isForMainFrame == true || isOffline) && isNetworkFailure) {
                                            hasOfflineError = true
                                            isLoading = false
                                        }
                                    }
                                }

                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        super.onProgressChanged(view, newProgress)
                                        loadProgress = newProgress
                                        isLoading = newProgress < 100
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
                                            source = DownloadSource.SNAP_YT,
                                            onStatusMessage = { msg -> latestOnDownloadStatus(msg) }
                                        )
                                    }
                                }

                                loadUrl(downloaderUrl)
                                floatingWebViewRef = this
                            }
                        },
                        update = { view ->
                            if (floatingWebViewRef !== view) {
                                floatingWebViewRef = view
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("floating_downloader_webview")
                    )

                    if (hasOfflineError) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(20.dp)
                                .testTag("downloader_offline_overlay")
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.WifiOff,
                                    contentDescription = stringResource(R.string.status_offline_title),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = stringResource(R.string.status_offline_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.status_offline_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                SafePrimaryButton(
                                    onClick = {
                                        if (NetworkUtils.isInternetAvailable(context)) {
                                            hasOfflineError = false
                                            isLoading = true
                                            floatingWebViewRef?.loadUrl(downloaderUrl)
                                        } else {
                                            hasOfflineError = true
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = Color.White,
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 140.dp, minHeight = 48.dp)
                                        .testTag("downloader_retry_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = stringResource(R.string.retry_button_label),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.retry_button_label),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun autoFillVideoLinkInDownloader(webView: WebView, videoUrl: String) {
    if (videoUrl.isBlank()) return
    val escapedUrl = JSONObject.quote(videoUrl)
    val js = """
        (function() {
            try {
                var targetUrl = $escapedUrl;
                var inputs = document.querySelectorAll('input[type="text"], input[type="url"], input[type="search"], input:not([type])');
                for (var i = 0; i < inputs.length; i++) {
                    var inp = inputs[i];
                    if (inp && !inp.readOnly && !inp.disabled) {
                        var nativeSetter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value');
                        if (nativeSetter && nativeSetter.set) {
                            nativeSetter.set.call(inp, targetUrl);
                        } else {
                            inp.value = targetUrl;
                        }
                        inp.dispatchEvent(new Event('input', { bubbles: true }));
                        inp.dispatchEvent(new Event('change', { bubbles: true }));
                        break;
                    }
                }
            } catch (e) {}
        })();
    """.trimIndent()
    webView.evaluateJavascript(js, null)
}

@Composable
private fun MainFloatingGearButton(
    expanded: Boolean,
    gearRotation: Float,
    onClick: () -> Unit,
    sizeDp: androidx.compose.ui.unit.Dp = 48.dp
) {
    SafeClickableSurface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shadowElevation = 6.dp,
        modifier = Modifier
            .size(sizeDp)
            .testTag("floating_settings_button")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (expanded) Icons.Filled.Close else Icons.Filled.Settings,
                contentDescription = "Quick settings menu",
                modifier = Modifier
                    .size(23.dp)
                    .rotate(gearRotation)
            )
        }
    }
}

@Composable
fun QuickThemeSwitchButton(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentDesc = stringResource(R.string.theme_switch_content_desc)
    SafeClickableSurface(
        onClick = onToggleTheme,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        modifier = modifier
            .size(36.dp)
            .testTag("theme_switch_button")
            .semantics {
                contentDescription = contentDesc
                role = Role.Button
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = isDarkTheme,
                transitionSpec = {
                    (fadeIn(tween(180)) + scaleIn(initialScale = 0.8f)) togetherWith
                        (fadeOut(tween(140)) + scaleOut(targetScale = 0.8f))
                },
                label = "ThemeSwitchIcon"
            ) { dark ->
                Icon(
                    imageVector = if (dark) Icons.Filled.DarkMode else Icons.Filled.LightMode,
                    contentDescription = if (dark) {
                        stringResource(R.string.theme_switch_dark)
                    } else {
                        stringResource(R.string.theme_switch_light)
                    },
                    tint = if (dark) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

@Composable
fun QuickReloadButton(
    isLoading: Boolean,
    onReload: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentDesc = stringResource(R.string.reload_button_content_desc)
    val infiniteTransition = rememberInfiniteTransition(label = "ReloadSpin")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ReloadRotation"
    )

    SafeClickableSurface(
        onClick = onReload,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = modifier
            .size(36.dp)
            .testTag("reload_button")
            .semantics {
                contentDescription = contentDesc
                role = Role.Button
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = stringResource(R.string.reload_button_label),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(17.dp)
                    .rotate(if (isLoading) rotation else 0f)
            )
        }
    }
}

@Composable
fun QuickAdBlockButton(
    isAdBlockEnabled: Boolean,
    onToggleAdBlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentDesc = stringResource(R.string.ad_block_content_desc)
    SafeClickableSurface(
        onClick = onToggleAdBlock,
        shape = CircleShape,
        color = if (isAdBlockEnabled) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        contentColor = if (isAdBlockEnabled) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        border = BorderStroke(
            1.dp,
            if (isAdBlockEnabled) {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
            }
        ),
        modifier = modifier
            .size(36.dp)
            .testTag("ad_block_button")
            .semantics {
                contentDescription = contentDesc
                role = Role.Button
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isAdBlockEnabled) Icons.Filled.GppGood else Icons.Outlined.Shield,
                contentDescription = contentDesc,
                tint = if (isAdBlockEnabled) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
fun QuickBackgroundPlayButton(
    isBackgroundPlayEnabled: Boolean,
    onToggleBackgroundPlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentDesc = stringResource(R.string.bg_play_content_desc)
    SafeClickableSurface(
        onClick = onToggleBackgroundPlay,
        shape = CircleShape,
        color = if (isBackgroundPlayEnabled) {
            MaterialTheme.colorScheme.tertiaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        contentColor = if (isBackgroundPlayEnabled) {
            MaterialTheme.colorScheme.onTertiaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        border = BorderStroke(
            1.dp,
            if (isBackgroundPlayEnabled) {
                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
            }
        ),
        modifier = modifier
            .size(36.dp)
            .testTag("background_play_button")
            .semantics {
                contentDescription = contentDesc
                role = Role.Button
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isBackgroundPlayEnabled) {
                    Icons.Filled.Headphones
                } else {
                    Icons.Outlined.Headphones
                },
                contentDescription = contentDesc,
                tint = if (isBackgroundPlayEnabled) {
                    MaterialTheme.colorScheme.tertiary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
fun QuickVideoDownloaderButton(
    onCopyAndOpenDownloader: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentDesc = stringResource(R.string.video_downloader_content_desc)
    SafeClickableSurface(
        onClick = onCopyAndOpenDownloader,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
        ),
        modifier = modifier
            .size(36.dp)
            .testTag("video_downloader_button")
            .semantics {
                contentDescription = contentDesc
                role = Role.Button
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Filled.Download,
                contentDescription = contentDesc,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
fun QuickOrientationButton(
    isLandscapeMode: Boolean,
    onToggleOrientation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentDesc = stringResource(R.string.orientation_switch_content_desc)
    SafeClickableSurface(
        onClick = onToggleOrientation,
        shape = CircleShape,
        color = if (isLandscapeMode) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        contentColor = if (isLandscapeMode) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        border = BorderStroke(
            1.dp,
            if (isLandscapeMode) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
            }
        ),
        modifier = modifier
            .size(36.dp)
            .testTag("orientation_switch_button")
            .semantics {
                contentDescription = contentDesc
                role = Role.Button
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isLandscapeMode) {
                    Icons.Filled.StayCurrentLandscape
                } else {
                    Icons.Filled.ScreenRotation
                },
                contentDescription = contentDesc,
                tint = if (isLandscapeMode) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
fun QuickPinPageButton(
    isPinned: Boolean,
    onTogglePin: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentDesc = stringResource(R.string.pin_page_desc)
    SafeClickableSurface(
        onClick = onTogglePin,
        shape = CircleShape,
        color = if (isPinned) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        contentColor = if (isPinned) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        border = BorderStroke(
            1.dp,
            if (isPinned) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
            }
        ),
        modifier = modifier
            .size(36.dp)
            .testTag("pin_page_button")
            .semantics {
                contentDescription = contentDesc
                role = Role.Button
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isPinned) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                contentDescription = contentDesc,
                tint = if (isPinned) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
fun QuickAdvancedToolsButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentDesc = stringResource(R.string.advanced_tools_desc)
    SafeClickableSurface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)
        ),
        modifier = modifier
            .size(36.dp)
            .testTag("advanced_tools_button")
            .semantics {
                contentDescription = contentDesc
                role = Role.Button
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Filled.Tune,
                contentDescription = contentDesc,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
fun StatusToastBanner(
    message: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(message) {
        if (message != null) {
            delay(2200)
            onDismiss()
        }
    }

    AnimatedVisibility(
        visible = message != null,
        enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.92f),
        exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.92f),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            tonalElevation = 8.dp,
            shadowElevation = 6.dp
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Status notification",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = message.orEmpty(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.inverseOnSurface
                )
            }
        }
    }
}
