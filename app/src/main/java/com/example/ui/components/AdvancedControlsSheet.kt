package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.SleepTimerOption
import com.example.model.SponsorBlockCategory
import com.example.model.ToolbarActionId
import com.example.model.TubeDeckUiState
import com.example.model.WebPortal
import com.example.ui.theme.SafeClickableSurface
import com.example.ui.theme.SafeOutlinedButton
import com.example.ui.theme.SafePrimaryButton
import com.example.ui.theme.SafeSwitch
import com.example.util.DeviceApprovalManager

private enum class AdvancedTab(val label: String) {
    PLAYER("Player"),
    SPONSORBLOCK("SponsorBlock"),
    LIBRARY("Library"),
    RSS("RSS Feeds"),
    BLOCKLIST("Blocklist"),
    TOOLBAR("Toolbar"),
    TOOLS("Tools")
}

private val SPEED_PRESETS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f, 3.0f)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdvancedControlsSheet(
    uiState: TubeDeckUiState,
    canEnterPipNow: Boolean,
    onDismiss: () -> Unit,
    onToggleHideShorts: (Boolean) -> Unit,
    onToggleHideComments: (Boolean) -> Unit,
    onToggleHideCommunityPosts: (Boolean) -> Unit,
    onToggleSwipeGestures: (Boolean) -> Unit,
    onAudioBoostChange: (Int) -> Unit,
    onPlaybackSpeedChange: (Float) -> Unit,
    onSelectSleepTimer: (SleepTimerOption) -> Unit,
    onRequestPip: () -> Unit,
    onOpenPortal: (WebPortal, String?) -> Unit,
    onToggleSponsorBlock: (Boolean) -> Unit,
    onToggleSponsorCategory: (SponsorBlockCategory) -> Unit,
    onToggleRecordHistory: (Boolean) -> Unit,
    onAddCurrentToWatchlist: () -> Unit,
    onRemoveWatchlistItem: (String) -> Unit,
    onRemoveHistoryItem: (String) -> Unit,
    onClearHistory: () -> Unit,
    onAddRssChannel: (String) -> Unit,
    onRemoveRssChannel: (String) -> Unit,
    onRefreshRss: () -> Unit,
    onAddBlockedChannel: (String) -> Unit,
    onRemoveBlockedChannel: (String) -> Unit,
    onMoveToolbarAction: (ToolbarActionId, Int) -> Unit,
    onResetToolbarOrder: () -> Unit,
    onOpenDownloader: () -> Unit,
    onBurnJunks: () -> Unit
) {
    val settings = uiState.advancedSettings
    val context = LocalContext.current
    val deviceCode = remember(context) { DeviceApprovalManager.getDeviceCode(context) }
    val isLockActive = remember(context) { DeviceApprovalManager.isLockEnabled(context) }
    var copiedDeviceCode by remember { mutableStateOf(false) }

    var selectedTab by remember { mutableStateOf(AdvancedTab.PLAYER) }
    var rssInput by remember { mutableStateOf("") }
    var blockInput by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 600.dp)
                .heightIn(max = 700.dp)
                .testTag("advanced_controls_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Sheet Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Tune,
                                    contentDescription = "Advanced tools",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Advanced Tools",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Filters, SponsorBlock, Library, RSS & Player",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    SafeClickableSurface(
                        onClick = onDismiss,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("close_advanced_sheet_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close advanced tools",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Scrollable Tabs
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    AdvancedTab.entries.forEach { tab ->
                        FilterChip(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            label = { Text(tab.label, maxLines = 1) },
                            modifier = Modifier.testTag("advanced_tab_${tab.name.lowercase()}")
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                // Tab Body
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    when (selectedTab) {
                        AdvancedTab.PLAYER -> {
                            ToggleSettingRow("Hide Shorts", "Hide Shorts shelves, tab & cards", settings.hideShorts, onToggleHideShorts, "toggle_hide_shorts")
                            ToggleSettingRow("Hide Comments", "Clean distraction-free watch page", settings.hideComments, onToggleHideComments, "toggle_hide_comments")
                            ToggleSettingRow("Hide Community Posts", "Hide posts & polls from feeds", settings.hideCommunityPosts, onToggleHideCommunityPosts, "toggle_hide_posts")
                            ToggleSettingRow("Swipe Fullscreen Gestures", "Vertical swipe to toggle landscape fullscreen", settings.swipeGesturesEnabled, onToggleSwipeGestures, "toggle_swipe_gestures")

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                            // Audio Boost Slider
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Audio Boost", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text("${settings.audioBoostPercent}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                }
                                Slider(
                                    value = settings.audioBoostPercent.toFloat(),
                                    onValueChange = { onAudioBoostChange(it.toInt()) },
                                    valueRange = 100f..200f,
                                    steps = 9,
                                    modifier = Modifier.testTag("audio_boost_slider")
                                )
                            }

                            // Playback Speed
                            Text("Playback Speed", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                SPEED_PRESETS.forEach { spd ->
                                    val label = if (spd == spd.toInt().toFloat()) "${spd.toInt()}x" else "${spd}x"
                                    FilterChip(
                                        selected = kotlin.math.abs(settings.playbackSpeed - spd) < 0.01f,
                                        onClick = { onPlaybackSpeedChange(spd) },
                                        label = { Text(label) }
                                    )
                                }
                            }

                            // Sleep Timer
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Sleep Timer", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                if (uiState.sleepTimerOption != SleepTimerOption.OFF) {
                                    val badge = if (uiState.sleepTimerOption == SleepTimerOption.END_OF_VIDEO) {
                                        "End of video"
                                    } else {
                                        val min = uiState.sleepTimerRemainingSeconds / 60
                                        val sec = uiState.sleepTimerRemainingSeconds % 60
                                        String.format("%02d:%02d left", min, sec)
                                    }
                                    Text(
                                        text = badge,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                SleepTimerOption.entries.forEach { option ->
                                    FilterChip(
                                        selected = uiState.sleepTimerOption == option,
                                        onClick = { onSelectSleepTimer(option) },
                                        label = { Text(option.label) },
                                        modifier = Modifier.testTag("sleep_timer_${option.id}")
                                    )
                                }
                            }

                            // Picture-in-Picture: strictly gated & hidden on Android < 8.0 (API 26)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                SafePrimaryButton(
                                    onClick = {
                                        onDismiss()
                                        onRequestPip()
                                    },
                                    enabled = canEnterPipNow,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("enter_pip_button")
                                ) {
                                    Icon(Icons.Filled.PictureInPictureAlt, contentDescription = "Picture in Picture", modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Picture-in-Picture (PiP)")
                                }
                            }

                            // Quick open YouTube Music
                            SafeOutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onOpenPortal(WebPortal.YOUTUBE_MUSIC, WebPortal.YOUTUBE_MUSIC.baseUrl)
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("open_ytmusic_from_advanced_button")
                            ) {
                                Icon(Icons.Filled.LibraryMusic, contentDescription = "Open YouTube Music", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Open YouTube Music")
                            }
                        }

                        AdvancedTab.SPONSORBLOCK -> {
                            ToggleSettingRow(
                                "Auto-Skip SponsorBlock",
                                "Automatically skip crowd-sourced segments via sponsor.ajay.app",
                                settings.sponsorBlockEnabled,
                                onToggleSponsorBlock,
                                "toggle_sponsorblock"
                            )
                            Text("Categories to skip", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                SponsorBlockCategory.entries.forEach { cat ->
                                    FilterChip(
                                        selected = cat in settings.sponsorBlockCategories,
                                        onClick = { onToggleSponsorCategory(cat) },
                                        label = { Text(cat.label) },
                                        modifier = Modifier.testTag("sb_cat_${cat.apiKey}")
                                    )
                                }
                            }
                        }

                        AdvancedTab.LIBRARY -> {
                            SafePrimaryButton(
                                onClick = onAddCurrentToWatchlist,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("save_to_watchlist_button")
                            ) {
                                Icon(Icons.Filled.BookmarkAdd, contentDescription = "Save to Watchlist", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Save Current Video to Watchlist")
                            }

                            Text("Watchlist (${uiState.watchlist.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            if (uiState.watchlist.isEmpty()) {
                                Text("No saved videos yet (stored locally, no login needed).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                uiState.watchlist.forEach { item ->
                                    SimpleLinkRow(
                                        title = item.title,
                                        subtitle = item.url,
                                        onOpen = {
                                            onDismiss()
                                            onOpenPortal(WebPortal.YOUTUBE_MOBILE, item.url)
                                        },
                                        onDelete = { onRemoveWatchlistItem(item.id) }
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                            ToggleSettingRow(
                                "Local Watch History",
                                "Record watched videos on-device without Google login",
                                settings.recordLocalHistory,
                                onToggleRecordHistory,
                                "toggle_local_history"
                            )

                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Watch History (${uiState.watchHistory.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                if (uiState.watchHistory.isNotEmpty()) {
                                    TextButton(onClick = onClearHistory) { Text("Clear") }
                                }
                            }
                            if (uiState.watchHistory.isEmpty()) {
                                Text("Watched YouTube videos will appear here.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                uiState.watchHistory.take(40).forEach { item ->
                                    SimpleLinkRow(
                                        title = item.title,
                                        subtitle = item.url,
                                        onOpen = {
                                            onDismiss()
                                            onOpenPortal(WebPortal.YOUTUBE_MOBILE, item.url)
                                        },
                                        onDelete = { onRemoveHistoryItem(item.id) }
                                    )
                                }
                            }
                        }

                        AdvancedTab.RSS -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedTextField(
                                    value = rssInput,
                                    onValueChange = { rssInput = it },
                                    label = { Text("Channel ID (UC...) or /channel/ URL") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("rss_channel_input")
                                )
                                SafePrimaryButton(
                                    onClick = {
                                        if (rssInput.isNotBlank()) {
                                            onAddRssChannel(rssInput.trim())
                                            rssInput = ""
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("add_rss_channel_button")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = "Add RSS channel")
                                }
                            }

                            SafeOutlinedButton(
                                onClick = onRefreshRss,
                                enabled = !uiState.isRefreshingRss && uiState.rssChannels.isNotEmpty(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (uiState.isRefreshingRss) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                } else {
                                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh RSS feeds", modifier = Modifier.size(17.dp))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Refresh Feeds (${uiState.rssChannels.size})")
                            }

                            uiState.rssError?.let {
                                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                            }

                            if (uiState.rssChannels.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    uiState.rssChannels.forEach { ch ->
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                                            ) {
                                                Icon(Icons.Filled.RssFeed, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(ch.title, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                SafeClickableSurface(
                                                    onClick = { onRemoveRssChannel(ch.id) },
                                                    shape = CircleShape,
                                                    color = Color.Transparent,
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(Icons.Filled.Close, contentDescription = "Remove feed", modifier = Modifier.size(14.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (uiState.rssVideos.isEmpty()) {
                                Text("Subscribe to a channel ID above for a login-free video feed.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                uiState.rssVideos.take(30).forEach { vid ->
                                    SimpleLinkRow(
                                        title = vid.title,
                                        subtitle = "${vid.channelTitle} • ${vid.publishedAt}".trimEnd(' ', '•'),
                                        onOpen = {
                                            onDismiss()
                                            onOpenPortal(WebPortal.YOUTUBE_MOBILE, vid.url)
                                        },
                                        onDelete = null
                                    )
                                }
                            }
                        }

                        AdvancedTab.BLOCKLIST -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedTextField(
                                    value = blockInput,
                                    onValueChange = { blockInput = it },
                                    label = { Text("Channel name or @handle") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("block_channel_input")
                                )
                                SafePrimaryButton(
                                    onClick = {
                                        if (blockInput.isNotBlank()) {
                                            onAddBlockedChannel(blockInput.trim())
                                            blockInput = ""
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("add_blocked_channel_button")
                                ) {
                                    Icon(Icons.Filled.Block, contentDescription = "Block channel")
                                }
                            }
                            if (settings.blockedChannels.isEmpty()) {
                                Text("No blocked channels. Matching videos, posts & polls are hidden automatically.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                settings.blockedChannels.forEach { name ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                            SafeClickableSurface(
                                                onClick = { onRemoveBlockedChannel(name) },
                                                shape = CircleShape,
                                                color = Color.Transparent,
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Unblock $name", modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        AdvancedTab.TOOLBAR -> {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Floating Toolbar Order", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                TextButton(onClick = onResetToolbarOrder) { Text("Reset") }
                            }
                            uiState.toolbarOrder.forEachIndexed { idx, action ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text("${idx + 1}. ${action.label}", style = MaterialTheme.typography.bodyMedium)
                                        Row {
                                            SafeClickableSurface(
                                                onClick = { onMoveToolbarAction(action, -1) },
                                                enabled = idx > 0,
                                                shape = CircleShape,
                                                color = Color.Transparent,
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        Icons.Filled.ArrowUpward,
                                                        contentDescription = "Move up",
                                                        tint = if (idx > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            SafeClickableSurface(
                                                onClick = { onMoveToolbarAction(action, 1) },
                                                enabled = idx < uiState.toolbarOrder.lastIndex,
                                                shape = CircleShape,
                                                color = Color.Transparent,
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        Icons.Filled.ArrowDownward,
                                                        contentDescription = "Move down",
                                                        tint = if (idx < uiState.toolbarOrder.lastIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        AdvancedTab.TOOLS -> {
                            SafePrimaryButton(
                                onClick = {
                                    onDismiss()
                                    onOpenDownloader()
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Open SnapYT Downloader")
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                            SafeOutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onBurnJunks()
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("advanced_burn_junks_button")
                            ) {
                                Icon(Icons.Filled.LocalFireDepartment, contentDescription = "Burn Junks", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Burn Junks (Deep Clean All Site Caches)")
                            }
                            Text(
                                text = "Clears WebView cache, cookies, session cookies, localStorage, IndexedDB, Service Worker caches, GPU/Code cache, form data, SSL prefs, and web databases.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Filled.Lock,
                                                contentDescription = "Device approval code",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Device Approval Code",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = deviceCode,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (isLockActive) {
                                                "Approval lock is active"
                                            } else {
                                                "Lock inactive (add your Google Sheet URL to activate)"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    SafeOutlinedButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("WEBTUBE Device Code", deviceCode))
                                            copiedDeviceCode = true
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 42.dp)
                                            .testTag("tools_copy_device_code_button")
                                    ) {
                                        Icon(
                                            imageVector = if (copiedDeviceCode) Icons.Filled.Check else Icons.Filled.ContentCopy,
                                            contentDescription = "Copy device code",
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(if (copiedDeviceCode) "Copied" else "Copy")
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
private fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(8.dp))
        SafeSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SimpleLinkRow(
    title: String,
    subtitle: String,
    onOpen: () -> Unit,
    onDelete: (() -> Unit)?
) {
    SafeClickableSurface(
        onClick = onOpen,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onDelete != null) {
                SafeClickableSurface(
                    onClick = onDelete,
                    shape = CircleShape,
                    color = Color.Transparent,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Remove item",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
