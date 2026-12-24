package com.example.model

enum class DownloadQualityPreset(
    val id: String,
    val label: String,
    val subtitle: String,
    val isAudioOnly: Boolean,
    val formatSelector: String,
    val audioFormat: String? = null
) {
    BEST_VIDEO(
        id = "best_video",
        label = "Best Video + Audio",
        subtitle = "Highest MP4/MKV quality",
        isAudioOnly = false,
        formatSelector = "bv*+ba/b"
    ),
    VIDEO_1080P(
        id = "video_1080p",
        label = "Video 1080p",
        subtitle = "Full HD MP4",
        isAudioOnly = false,
        formatSelector = "bv*[height<=1080]+ba/b[height<=1080]/best"
    ),
    VIDEO_720P(
        id = "video_720p",
        label = "Video 720p",
        subtitle = "HD balanced size",
        isAudioOnly = false,
        formatSelector = "bv*[height<=720]+ba/b[height<=720]/best"
    ),
    VIDEO_360P(
        id = "video_360p",
        label = "Video 360p",
        subtitle = "Fast & data-saving",
        isAudioOnly = false,
        formatSelector = "bv*[height<=360]+ba/b[height<=360]/worst"
    ),
    AUDIO_OPUS(
        id = "audio_opus",
        label = "Audio Opus",
        subtitle = "With metadata & cover art",
        isAudioOnly = true,
        formatSelector = "bestaudio/best",
        audioFormat = "opus"
    ),
    AUDIO_MP3(
        id = "audio_mp3",
        label = "Audio MP3",
        subtitle = "With metadata & cover art",
        isAudioOnly = true,
        formatSelector = "bestaudio/best",
        audioFormat = "mp3"
    ),
    CUSTOM(
        id = "custom",
        label = "Custom Format",
        subtitle = "Custom yt-dlp -f string",
        isAudioOnly = false,
        formatSelector = "best"
    );

    companion object {
        fun fromId(id: String): DownloadQualityPreset {
            return entries.firstOrNull { it.id == id } ?: VIDEO_720P
        }
    }
}

enum class DownloadStatus {
    QUEUED,
    RUNNING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class DownloadQueueItem(
    val id: String,
    val url: String,
    val title: String,
    val preset: DownloadQualityPreset,
    val customFormat: String = "",
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progressPercent: Float = 0f,
    val etaText: String = "",
    val statusText: String = "Queued",
    val fileName: String = "",
    val outputUriOrPath: String = "",
    val displayLocation: String = "Downloads/WEBTUBE/YouTube",
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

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
    DOWNLOAD("download", "On-Device Download"),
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
