package com.example.model

enum class SponsorBlockCategory(
    val apiKey: String,
    val label: String
) {
    SPONSOR("sponsor", "Sponsor"),
    INTRO("intro", "Intro"),
    OUTRO("outro", "Outro"),
    SELFPROMO("selfpromo", "Self-Promo"),
    INTERACTION("interaction", "Interaction");

    companion object {
        val DEFAULT_CATEGORIES: Set<SponsorBlockCategory> = setOf(
            SPONSOR,
            INTRO,
            OUTRO,
            SELFPROMO
        )

        fun fromApiKey(key: String): SponsorBlockCategory? {
            return entries.firstOrNull { it.apiKey == key }
        }
    }
}

data class SponsorSegment(
    val uuid: String,
    val category: String,
    val startTimeSec: Double,
    val endTimeSec: Double
)

enum class SleepTimerOption(
    val id: String,
    val label: String,
    val minutes: Int
) {
    OFF("off", "Off", 0),
    MIN_15("15m", "15 min", 15),
    MIN_30("30m", "30 min", 30),
    MIN_60("60m", "60 min", 60),
    END_OF_VIDEO("eov", "End of video", -1)
}

enum class ToolbarActionId(
    val id: String,
    val label: String
) {
    THEME("theme", "Theme Switch"),
    RELOAD("reload", "Reload Page"),
    AD_BLOCK("ad_block", "Ad Blocker"),
    BG_PLAY("bg_play", "Background Play"),
    DOWNLOAD("download", "Video Downloader"),
    LANDSCAPE("landscape", "Landscape / Portrait"),
    PIN("pin", "Pin Current Page"),
    HOME("home", "Back to Hub"),
    ADVANCED("advanced", "Advanced Tools"),
    HIDE("hide", "Hide to Edge");

    companion object {
        val DEFAULT_ORDER: List<ToolbarActionId> = listOf(
            THEME,
            RELOAD,
            AD_BLOCK,
            BG_PLAY,
            DOWNLOAD,
            LANDSCAPE,
            PIN,
            HOME,
            ADVANCED,
            HIDE
        )

        fun fromId(id: String): ToolbarActionId? {
            return entries.firstOrNull { it.id == id }
        }

        fun parseOrder(raw: String?): List<ToolbarActionId> {
            if (raw.isNullOrBlank()) return DEFAULT_ORDER
            val parsed = raw.split(",")
                .mapNotNull { fromId(it.trim()) }
                .distinct()
                .toMutableList()
            DEFAULT_ORDER.forEach { action ->
                if (action !in parsed) parsed.add(action)
            }
            return parsed
        }
    }
}

data class WatchHistoryItem(
    val id: String,
    val title: String,
    val url: String,
    val timestamp: Long
)

data class WatchlistItem(
    val id: String,
    val title: String,
    val url: String,
    val addedAt: Long
)

data class RssChannel(
    val id: String,
    val channelId: String,
    val title: String,
    val feedUrl: String
)

data class RssVideoItem(
    val videoId: String,
    val title: String,
    val url: String,
    val channelTitle: String,
    val publishedAt: String
)

data class AdvancedPlayerSettings(
    val hideShorts: Boolean = false,
    val hideComments: Boolean = false,
    val hideCommunityPosts: Boolean = false,
    val swipeGesturesEnabled: Boolean = false,
    val audioBoostPercent: Int = 100,
    val playbackSpeed: Float = 1.0f,
    val sponsorBlockEnabled: Boolean = false,
    val sponsorBlockCategories: Set<SponsorBlockCategory> = SponsorBlockCategory.DEFAULT_CATEGORIES,
    val blockedChannels: List<String> = emptyList(),
    val recordLocalHistory: Boolean = true
)
