package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.model.AccountCenterState
import com.example.model.AutoUpdateDialogState
import com.example.model.PinnedPage
import com.example.model.TubeDeckUiState
import com.example.model.WebPortal
import com.example.ui.components.AccountCenterDialog
import com.example.ui.theme.SafeClickableSurface
import com.example.ui.theme.SafeOutlinedButton
import com.example.ui.theme.SafePrimaryButton
import com.example.ui.theme.SafeSwitch
import com.example.util.DriveUpdateHelper
import com.example.util.ExternalBrowserHelper

@Composable
fun AppSelectorScreen(
    uiState: TubeDeckUiState,
    onSelectPortal: (WebPortal, String?) -> Unit,
    onToggleSyncWebDark: (Boolean) -> Unit,
    onToggleSmartStudioDesktop: (Boolean) -> Unit,
    onToggleLandscapeMode: (Boolean) -> Unit,
    onRemovePinnedPage: (String) -> Unit,
    onClearWebCache: () -> Unit,
    onAddShortcutToHome: (WebPortal) -> Unit,
    onAutoUpdateCheck: () -> Unit = {},
    onInstallDownloadedUpdate: () -> Unit = {},
    onRefreshInstallPermission: () -> Unit = {},
    onDismissAutoUpdateDialog: () -> Unit = {},
    onTogglePortalVisibility: (WebPortal, Boolean) -> Unit = { _, _ -> },
    onResetAllPortalsVisible: () -> Unit = {},
    onAddAccountAndSignIn: (String) -> Unit = {},
    onSwitchAccount: (String) -> Unit = {},
    onRenameAccount: (String, String) -> Unit = { _, _ -> },
    onRemoveAccount: (String) -> Unit = {},
    onEnterGuestMode: () -> Unit = {},
    onExitGuestMode: () -> Unit = {},
    onOpenGoogleSignIn: () -> Unit = {},
    onOpenGoogleAccountChooser: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val safeTopAndCutoutInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout)
    val lifecycleOwner = LocalLifecycleOwner.current
    var showCustomiseCardsDialog by remember { mutableStateOf(false) }
    var showAccountCenterDialog by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, uiState.autoUpdateDialogState) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME &&
                uiState.autoUpdateDialogState is AutoUpdateDialogState.ReadyToInstall
            ) {
                onRefreshInstallPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("app_selector_screen")
    ) {
        // Main Scrollable Workspace Selector Content (Adapts to Portrait & Landscape)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(safeTopAndCutoutInsets)
        ) {
            val isLandscapeContainer = maxWidth > maxHeight || uiState.isLandscapeMode
            val isLandscapeOrWide = maxWidth >= 560.dp || isLandscapeContainer
            val bannerHeight = if (isLandscapeContainer) 136.dp else 168.dp

            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = 12.dp,
                        bottom = 96.dp
                    )
            ) {
                // Filtered Primary App Selection Cards (controlled by Customise Cards)
                val visiblePortalList = WebPortal.entries.filter { it in uiState.visiblePortals }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 1040.dp)
                ) {
                    if (visiblePortalList.isEmpty()) {
                        EmptyPortalCardsPrompt(
                            onOpenCustomiseCards = { showCustomiseCardsDialog = true }
                        )
                    } else if (isLandscapeOrWide) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            visiblePortalList.chunked(2).forEach { rowPortals ->
                                if (rowPortals.size == 2) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        rowPortals.forEach { portal ->
                                            ConfiguredPortalCard(
                                                portal = portal,
                                                uiState = uiState,
                                                bannerHeight = bannerHeight,
                                                onSelectPortal = onSelectPortal,
                                                onAddShortcutToHome = onAddShortcutToHome,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                } else {
                                    val singlePortal = rowPortals.first()
                                    ConfiguredPortalCard(
                                        portal = singlePortal,
                                        uiState = uiState,
                                        bannerHeight = bannerHeight,
                                        onSelectPortal = onSelectPortal,
                                        onAddShortcutToHome = onAddShortcutToHome,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    } else {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            visiblePortalList.forEach { portal ->
                                ConfiguredPortalCard(
                                    portal = portal,
                                    uiState = uiState,
                                    bannerHeight = bannerHeight,
                                    onSelectPortal = onSelectPortal,
                                    onAddShortcutToHome = onAddShortcutToHome,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                // Pinned Pages Section
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 1040.dp)
                ) {
                    PinnedPagesSection(
                        pinnedPages = uiState.pinnedPages,
                        onOpenPinnedPage = { pinned ->
                            onSelectPortal(pinned.portal, pinned.url)
                        },
                        onRemovePinnedPage = onRemovePinnedPage
                    )
                }

                // Web Engine & Android 7.0+ Settings Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 1040.dp)
                ) {
                    EngineControlsCard(
                        accountCenterState = uiState.accountCenterState,
                        syncWebDarkTheme = uiState.syncWebDarkTheme,
                        smartStudioDesktopMode = uiState.smartStudioDesktopMode,
                        isLandscapeMode = uiState.isLandscapeMode,
                        showStudioDesktopOption = WebPortal.YOUTUBE_STUDIO in uiState.visiblePortals,
                        visiblePortalsCount = uiState.visiblePortals.size,
                        totalPortalsCount = WebPortal.entries.size,
                        onOpenAccountCenter = { showAccountCenterDialog = true },
                        onToggleSyncWebDark = onToggleSyncWebDark,
                        onToggleSmartStudioDesktop = onToggleSmartStudioDesktop,
                        onToggleLandscapeMode = onToggleLandscapeMode,
                        onOpenCustomiseCards = { showCustomiseCardsDialog = true },
                        onAutoUpdateCheck = onAutoUpdateCheck,
                        onClearWebCache = onClearWebCache
                    )
                }
            }
        }

        if (showAccountCenterDialog) {
            AccountCenterDialog(
                accountCenterState = uiState.accountCenterState,
                onAddAccountAndSignIn = onAddAccountAndSignIn,
                onSwitchAccount = onSwitchAccount,
                onRenameAccount = onRenameAccount,
                onRemoveAccount = onRemoveAccount,
                onEnterGuestMode = onEnterGuestMode,
                onExitGuestMode = onExitGuestMode,
                onOpenGoogleSignIn = onOpenGoogleSignIn,
                onOpenGoogleAccountChooser = onOpenGoogleAccountChooser,
                onDismiss = { showAccountCenterDialog = false }
            )
        }

        if (showCustomiseCardsDialog) {
            CustomiseCardsDialog(
                visiblePortals = uiState.visiblePortals,
                onTogglePortalVisibility = onTogglePortalVisibility,
                onShowAllPortals = onResetAllPortalsVisible,
                onDismiss = { showCustomiseCardsDialog = false }
            )
        }

        if (uiState.autoUpdateDialogState !is AutoUpdateDialogState.Hidden) {
            AutoUpdateStatusDialog(
                dialogState = uiState.autoUpdateDialogState,
                onDismiss = onDismissAutoUpdateDialog,
                onRetry = onAutoUpdateCheck,
                onInstallUpdate = onInstallDownloadedUpdate
            )
        }
    }
}

@Composable
private fun ConfiguredPortalCard(
    portal: WebPortal,
    uiState: TubeDeckUiState,
    bannerHeight: Dp,
    onSelectPortal: (WebPortal, String?) -> Unit,
    onAddShortcutToHome: (WebPortal) -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor = when (portal) {
        WebPortal.YOUTUBE_MOBILE -> MaterialTheme.colorScheme.primary
        WebPortal.YOUTUBE_STUDIO -> MaterialTheme.colorScheme.secondary
        WebPortal.ANIMESALT -> MaterialTheme.colorScheme.tertiary
        WebPortal.GAMESNACKS -> Color(0xFF00B0FF)
        WebPortal.YOUTUBE_MUSIC -> Color(0xFFFF1744)
    }
    val lastVisitedUrl = when (portal) {
        WebPortal.YOUTUBE_MOBILE -> uiState.lastVisitedYoutubeUrl
        WebPortal.YOUTUBE_STUDIO -> uiState.lastVisitedStudioUrl
        WebPortal.ANIMESALT -> uiState.lastVisitedAnimeSaltUrl
        WebPortal.GAMESNACKS -> uiState.lastVisitedGameSnacksUrl
        WebPortal.YOUTUBE_MUSIC -> uiState.lastVisitedYoutubeMusicUrl
    }
    val isDesktopBadge = when (portal) {
        WebPortal.YOUTUBE_MOBILE -> uiState.youtubeWebState.isDesktopMode
        WebPortal.YOUTUBE_STUDIO -> uiState.smartStudioDesktopMode
        WebPortal.ANIMESALT -> uiState.animeSaltWebState.isDesktopMode
        WebPortal.GAMESNACKS -> uiState.gameSnacksWebState.isDesktopMode
        WebPortal.YOUTUBE_MUSIC -> uiState.youtubeMusicWebState.isDesktopMode
    }
    val cardTestTag = when (portal) {
        WebPortal.YOUTUBE_MOBILE -> "card_youtube"
        WebPortal.YOUTUBE_STUDIO -> "card_studio"
        WebPortal.ANIMESALT -> "card_animesalt"
        WebPortal.GAMESNACKS -> "card_gamesnacks"
        WebPortal.YOUTUBE_MUSIC -> "card_ytmusic"
    }
    val buttonTestTag = when (portal) {
        WebPortal.YOUTUBE_MOBILE -> "select_youtube_button"
        WebPortal.YOUTUBE_STUDIO -> "select_studio_button"
        WebPortal.ANIMESALT -> "select_animesalt_button"
        WebPortal.GAMESNACKS -> "select_gamesnacks_button"
        WebPortal.YOUTUBE_MUSIC -> "select_ytmusic_button"
    }

    PortalSelectorCard(
        portal = portal,
        accentColor = accentColor,
        lastVisitedUrl = lastVisitedUrl,
        isDesktopBadge = isDesktopBadge,
        bannerHeight = bannerHeight,
        cardTestTag = cardTestTag,
        buttonTestTag = buttonTestTag,
        buttonLabel = stringResource(portal.ctaRes),
        onLaunchPortal = { url -> onSelectPortal(portal, url) },
        onAddShortcutToHome = onAddShortcutToHome,
        modifier = modifier
    )
}

@Composable
private fun EmptyPortalCardsPrompt(
    onOpenCustomiseCards: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("no_cards_selected_empty_state")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.DashboardCustomize,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp)
            )
            Text(
                text = "No portal cards visible",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Tap Customise Cards to choose which website cards appear on the main screen.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SafePrimaryButton(
                onClick = onOpenCustomiseCards,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.DashboardCustomize,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.customise_cards_label),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun PortalSelectorCard(
    portal: WebPortal,
    accentColor: Color,
    lastVisitedUrl: String,
    isDesktopBadge: Boolean,
    bannerHeight: Dp,
    cardTestTag: String,
    buttonTestTag: String,
    buttonLabel: String,
    onLaunchPortal: (String?) -> Unit,
    onAddShortcutToHome: (WebPortal) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.35f)),
        modifier = modifier
            .testTag(cardTestTag)
            .clickable { onLaunchPortal(portal.baseUrl) }
    ) {
        val portalTitle = stringResource(portal.titleRes)
        val portalTag = stringResource(portal.tagLineRes)
        val portalDesc = stringResource(portal.descriptionRes)

        Column(modifier = Modifier.fillMaxWidth()) {
            // Hero Banner with Overlay Badges and Top-Right Shortcut Button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(bannerHeight)
            ) {
                Image(
                    painter = painterResource(id = portal.bannerRes),
                    contentDescription = portalTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.25f),
                                    Color.Black.copy(alpha = 0.82f)
                                )
                            )
                        )
                )

                // Top Row: Category Badge on the Left, Add Shortcut to Home Button on the Top Right Corner
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                        .align(Alignment.TopStart)
                ) {
                    // Left Badge
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accentColor,
                        contentColor = Color.White
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = when (portal) {
                                    WebPortal.YOUTUBE_MOBILE -> Icons.Filled.PlayCircleFilled
                                    WebPortal.YOUTUBE_STUDIO -> Icons.Filled.Analytics
                                    WebPortal.ANIMESALT -> Icons.Filled.Movie
                                    WebPortal.GAMESNACKS -> Icons.Filled.SportsEsports
                                    WebPortal.YOUTUBE_MUSIC -> Icons.Filled.LibraryMusic
                                },
                                contentDescription = portalTag,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = portalTag,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    // Top Right Corner Button: Add Shortcut to Home
                    SafeClickableSurface(
                        onClick = { onAddShortcutToHome(portal) },
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.65f),
                        contentColor = Color.White,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 36.dp)
                            .testTag("add_shortcut_${portal.id}_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddToHomeScreen,
                                contentDescription = stringResource(R.string.add_shortcut_content_desc),
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = stringResource(R.string.add_shortcut_label),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }
                }

                // Bottom Title inside Banner
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = portalTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White
                    )
                }
            }

            // Card Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Text(
                    text = portalDesc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Resume Last Visited Session button if different from base URL (without showing raw link)
                if (lastVisitedUrl.isNotBlank() && lastVisitedUrl != portal.baseUrl) {
                    Spacer(modifier = Modifier.height(10.dp))
                    SafeOutlinedButton(
                        onClick = { onLaunchPortal(lastVisitedUrl) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f)),
                        contentColor = accentColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = "Resume session",
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.resume_last_session_label),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Primary Select App CTA Button
                SafePrimaryButton(
                    onClick = { onLaunchPortal(portal.baseUrl) },
                    shape = RoundedCornerShape(14.dp),
                    containerColor = accentColor,
                    contentColor = Color.White,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .testTag(buttonTestTag)
                ) {
                    Text(
                        text = buttonLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = buttonLabel,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PinnedPagesSection(
    pinnedPages: List<PinnedPage>,
    onOpenPinnedPage: (PinnedPage) -> Unit,
    onRemovePinnedPage: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Bookmark,
                    contentDescription = "Pinned pages",
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.saved_pins_header),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (pinnedPages.isEmpty()) {
                Text(
                    text = stringResource(R.string.saved_pins_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    pinnedPages.forEach { pinned ->
                        SafeClickableSurface(
                            onClick = { onOpenPinnedPage(pinned) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = when (pinned.portal) {
                                        WebPortal.YOUTUBE_MOBILE -> MaterialTheme.colorScheme.primary
                                        WebPortal.YOUTUBE_STUDIO -> MaterialTheme.colorScheme.secondary
                                        WebPortal.ANIMESALT -> MaterialTheme.colorScheme.tertiary
                                        WebPortal.GAMESNACKS -> Color(0xFF00B0FF)
                                        WebPortal.YOUTUBE_MUSIC -> Color(0xFFFF1744)
                                    },
                                    modifier = Modifier.size(10.dp)
                                ) {}
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pinned.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                SafeClickableSurface(
                                    onClick = { onRemovePinnedPage(pinned.id) },
                                    shape = CircleShape,
                                    color = Color.Transparent,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Remove pinned page",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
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
}

@Composable
private fun EngineControlsCard(
    accountCenterState: AccountCenterState,
    syncWebDarkTheme: Boolean,
    smartStudioDesktopMode: Boolean,
    isLandscapeMode: Boolean,
    showStudioDesktopOption: Boolean,
    visiblePortalsCount: Int,
    totalPortalsCount: Int,
    onOpenAccountCenter: () -> Unit,
    onToggleSyncWebDark: (Boolean) -> Unit,
    onToggleSmartStudioDesktop: (Boolean) -> Unit,
    onToggleLandscapeMode: (Boolean) -> Unit,
    onOpenCustomiseCards: () -> Unit,
    onAutoUpdateCheck: () -> Unit,
    onClearWebCache: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Account Center button (directly above Sync Web Dark Theme)
            SafeClickableSurface(
                onClick = onOpenAccountCenter,
                shape = RoundedCornerShape(14.dp),
                color = if (accountCenterState.isGuestMode) {
                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
                } else {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                },
                border = BorderStroke(
                    1.dp,
                    if (accountCenterState.isGuestMode) {
                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("account_center_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ManageAccounts,
                            contentDescription = stringResource(R.string.account_center_title),
                            tint = if (accountCenterState.isGuestMode) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.account_center_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (accountCenterState.isGuestMode) {
                                MaterialTheme.colorScheme.tertiary
                            } else if (accountCenterState.activeAccount != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            }
                        ) {
                            Text(
                                text = accountCenterState.activeBadgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (accountCenterState.isGuestMode) {
                                    MaterialTheme.colorScheme.onTertiary
                                } else if (accountCenterState.activeAccount != null) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .widthIn(max = 110.dp)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
            )

            // Setting 1: Sync Web Dark Theme (Title only, details removed)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DarkMode,
                        contentDescription = stringResource(R.string.setting_web_dark_title),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.setting_web_dark_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                SafeSwitch(
                    checked = syncWebDarkTheme,
                    onCheckedChange = onToggleSyncWebDark,
                    modifier = Modifier.testTag("sync_web_dark_switch")
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
            )

            // Setting 2: Smart Studio Desktop Mode (hidden when YouTube Studio card is hidden)
            if (showStudioDesktopOption) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DesktopWindows,
                            contentDescription = stringResource(R.string.setting_studio_desktop_title),
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.setting_studio_desktop_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    SafeSwitch(
                        checked = smartStudioDesktopMode,
                        onCheckedChange = onToggleSmartStudioDesktop,
                        modifier = Modifier.testTag("smart_studio_desktop_switch")
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                )
            }

            // Setting 3: Landscape Mode Toggle (Title only, details removed)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ScreenRotation,
                        contentDescription = stringResource(R.string.setting_landscape_title),
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.setting_landscape_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                SafeSwitch(
                    checked = isLandscapeMode,
                    onCheckedChange = onToggleLandscapeMode,
                    modifier = Modifier.testTag("landscape_mode_switch")
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
            )

            // Setting 4: Customise Cards option directly under Landscape Mode
            SafeClickableSurface(
                onClick = onOpenCustomiseCards,
                shape = RoundedCornerShape(12.dp),
                color = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("customise_cards_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DashboardCustomize,
                            contentDescription = stringResource(R.string.customise_cards_desc),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.customise_cards_label),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                    ) {
                        Text(
                            text = "$visiblePortalsCount/$totalPortalsCount",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            SafePrimaryButton(
                onClick = onAutoUpdateCheck,
                shape = RoundedCornerShape(12.dp),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("auto_update_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.CloudDownload,
                    contentDescription = stringResource(R.string.auto_update_button_desc),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.auto_update_button_label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            SafeOutlinedButton(
                onClick = onClearWebCache,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("clear_cache_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.LocalFireDepartment,
                    contentDescription = stringResource(R.string.setting_clear_cache_label),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.setting_clear_cache_label),
                    style = MaterialTheme.typography.labelLarge
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("app_version_description_row")
            ) {
                Text(
                    text = stringResource(R.string.app_description),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "v${stringResource(R.string.app_version)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
internal fun AutoUpdateStatusDialog(
    dialogState: AutoUpdateDialogState,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onInstallUpdate: () -> Unit
) {
    val context = LocalContext.current
    when (dialogState) {
        AutoUpdateDialogState.Hidden -> Unit

        AutoUpdateDialogState.Checking -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(text = stringResource(R.string.auto_update_dialog_title)) },
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = "Checking Google Drive folder for update files…",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                }
            )
        }

        AutoUpdateDialogState.NoUpdateAvailable -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(text = stringResource(R.string.auto_update_dialog_title)) },
                text = {
                    Text(
                        text = stringResource(R.string.no_update_available_message),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.testTag("no_update_available_dialog_text")
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("no_update_ok_button")
                    ) {
                        Text("OK")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            onDismiss()
                            ExternalBrowserHelper.openInBrowser(
                                context = context,
                                url = context.getString(R.string.check_for_update_url),
                                chooserTitle = context.getString(R.string.open_in_browser_label)
                            )
                        }
                    ) {
                        Text("Open Folder")
                    }
                }
            )
        }

        is AutoUpdateDialogState.Downloading -> {
            val hasKnownTotal = dialogState.totalBytes > 0L
            val progressFraction = if (hasKnownTotal) {
                (dialogState.bytesDownloaded.toFloat() / dialogState.totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            val downloadedMb = String.format("%.2f MB", dialogState.bytesDownloaded / (1024.0 * 1024.0))
            val totalMb = if (hasKnownTotal) {
                " / " + String.format("%.2f MB", dialogState.totalBytes / (1024.0 * 1024.0))
            } else {
                ""
            }

            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Downloading Update") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = dialogState.fileName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (hasKnownTotal) {
                            LinearProgressIndicator(
                                progress = { progressFraction },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Text(
                            text = "$downloadedMb$totalMb",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                }
            )
        }

        is AutoUpdateDialogState.ReadyToInstall -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = {
                    Icon(
                        imageVector = Icons.Filled.InstallMobile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = {
                    Text(
                        text = if (dialogState.needsInstallPermission) {
                            "Allow App Install"
                        } else {
                            "Update Ready to Install"
                        }
                    )
                },
                text = {
                    Text(
                        text = if (dialogState.needsInstallPermission) {
                            "Downloaded ${dialogState.fileName}. Enable \"Allow from this source\" in Settings, then return to install."
                        } else {
                            "Downloaded ${dialogState.fileName}. Tap Install Now if the Android installer did not open automatically."
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            if (dialogState.needsInstallPermission) {
                                DriveUpdateHelper.launchUnknownSourcesSettings(context)
                            } else {
                                onInstallUpdate()
                            }
                        }
                    ) {
                        Text(if (dialogState.needsInstallPermission) "Open Settings" else "Install Now")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text("Close")
                    }
                }
            )
        }

        is AutoUpdateDialogState.Error -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(text = stringResource(R.string.auto_update_dialog_title)) },
                text = {
                    Text(
                        text = dialogState.message,
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    TextButton(onClick = onRetry) {
                        Text("Retry")
                    }
                },
                dismissButton = {
                    Row {
                        TextButton(
                            onClick = {
                                onDismiss()
                                ExternalBrowserHelper.openInBrowser(
                                    context = context,
                                    url = context.getString(R.string.check_for_update_url),
                                    chooserTitle = context.getString(R.string.open_in_browser_label)
                                )
                            }
                        ) {
                            Text("Open Browser")
                        }
                        TextButton(onClick = onDismiss) {
                            Text("Close")
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun CustomiseCardsDialog(
    visiblePortals: Set<WebPortal>,
    onTogglePortalVisibility: (WebPortal, Boolean) -> Unit,
    onShowAllPortals: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.DashboardCustomize,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(text = stringResource(R.string.customise_cards_label))
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag("customise_cards_dialog")
            ) {
                Text(
                    text = stringResource(R.string.customise_cards_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                WebPortal.entries.forEach { portal ->
                    val isVisible = portal in visiblePortals
                    val portalIcon = when (portal) {
                        WebPortal.YOUTUBE_MOBILE -> Icons.Filled.PlayCircleFilled
                        WebPortal.YOUTUBE_STUDIO -> Icons.Filled.Analytics
                        WebPortal.ANIMESALT -> Icons.Filled.Movie
                        WebPortal.GAMESNACKS -> Icons.Filled.SportsEsports
                        WebPortal.YOUTUBE_MUSIC -> Icons.Filled.LibraryMusic
                    }
                    val portalTint = when (portal) {
                        WebPortal.YOUTUBE_MOBILE -> MaterialTheme.colorScheme.primary
                        WebPortal.YOUTUBE_STUDIO -> MaterialTheme.colorScheme.secondary
                        WebPortal.ANIMESALT -> MaterialTheme.colorScheme.tertiary
                        WebPortal.GAMESNACKS -> Color(0xFF00B0FF)
                        WebPortal.YOUTUBE_MUSIC -> Color(0xFFFF1744)
                    }
                    SafeClickableSurface(
                        onClick = { onTogglePortalVisibility(portal, !isVisible) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isVisible) {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isVisible) portalTint.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("customise_card_row_${portal.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = portalIcon,
                                    contentDescription = portal.title,
                                    tint = portalTint,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = stringResource(portal.titleRes),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(portal.tagLineRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            SafeSwitch(
                                checked = isVisible,
                                onCheckedChange = { checked ->
                                    onTogglePortalVisibility(portal, checked)
                                },
                                modifier = Modifier.testTag("customise_card_switch_${portal.id}")
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("customise_cards_done_button")
            ) {
                Text("Done")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onShowAllPortals,
                modifier = Modifier.testTag("customise_cards_show_all_button")
            ) {
                Text("Show All")
            }
        }
    )
}

