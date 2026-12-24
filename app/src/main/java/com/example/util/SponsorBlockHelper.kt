package com.example.util

import com.example.model.SponsorBlockCategory
import com.example.model.SponsorSegment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

object SponsorBlockHelper {

    private const val API_BASE = "https://sponsor.ajay.app/api/skipSegments"
    private val VIDEO_ID_REGEX = Regex(
        """(?:youtube\.com/(?:watch\?.*?v=|shorts/|embed/|live/)|music\.youtube\.com/watch\?.*?v=|youtu\.be/)([a-zA-Z0-9_-]{11})"""
    )

    private val cache = ConcurrentHashMap<String, List<SponsorSegment>>()

    fun extractYouTubeVideoId(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return VIDEO_ID_REGEX.find(url)?.groupValues?.getOrNull(1)
    }

    fun buildRequestUrl(
        videoId: String,
        categories: Set<SponsorBlockCategory>
    ): String {
        val catsJson = JSONArray().apply {
            categories.forEach { put(it.apiKey) }
        }.toString()
        val encodedVideo = URLEncoder.encode(videoId, "UTF-8")
        val encodedCats = URLEncoder.encode(catsJson, "UTF-8")
        return "$API_BASE?videoID=$encodedVideo&categories=$encodedCats"
    }

    fun parseSkipSegmentsJson(json: String): List<SponsorSegment> {
        if (json.isBlank()) return emptyList()
        return try {
            val array = JSONArray(json)
            val result = mutableListOf<SponsorSegment>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val segArr = obj.optJSONArray("segment") ?: continue
                if (segArr.length() < 2) continue
                val start = segArr.optDouble(0, -1.0)
                val end = segArr.optDouble(1, -1.0)
                if (start < 0.0 || end <= start) continue
                result.add(
                    SponsorSegment(
                        uuid = obj.optString("UUID", "${start}_$end"),
                        category = obj.optString("category", "sponsor"),
                        startTimeSec = start,
                        endTimeSec = end
                    )
                )
            }
            result.sortedBy { it.startTimeSec }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    suspend fun fetchSkipSegments(
        videoId: String,
        categories: Set<SponsorBlockCategory>
    ): List<SponsorSegment> = withContext(Dispatchers.IO) {
        if (videoId.isBlank() || categories.isEmpty()) return@withContext emptyList()
        val cacheKey = "${videoId}_${categories.map { it.apiKey }.sorted().joinToString(",")}"
        cache[cacheKey]?.let { return@withContext it }

        var connection: HttpURLConnection? = null
        try {
            val endpoint = buildRequestUrl(videoId, categories)
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5_000
                readTimeout = 5_000
                setRequestProperty("User-Agent", "WEBTUBE-Android/7.5")
            }
            if (connection.responseCode == 404) {
                cache[cacheKey] = emptyList()
                return@withContext emptyList()
            }
            if (connection.responseCode !in 200..299) {
                return@withContext emptyList()
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val parsed = parseSkipSegmentsJson(body)
            cache[cacheKey] = parsed
            parsed
        } catch (_: Throwable) {
            emptyList()
        } finally {
            connection?.disconnect()
        }
    }

    fun clearCache() {
        cache.clear()
    }

    fun buildAutoSkipScript(
        videoId: String?,
        enabled: Boolean,
        segments: List<SponsorSegment>
    ): String {
        if (!enabled || videoId.isNullOrBlank() || segments.isEmpty()) {
            return """
                (function() {
                    try {
                        window.__webtubeSbEnabled = false;
                        window.__webtubeSbSegments = [];
                        if (window.__webtubeSbTimer) {
                            clearInterval(window.__webtubeSbTimer);
                            window.__webtubeSbTimer = null;
                        }
                    } catch (e) {}
                })();
            """.trimIndent()
        }

        val jsonArr = JSONArray()
        segments.forEach { seg ->
            jsonArr.put(
                JSONObject().apply {
                    put("id", seg.uuid)
                    put("cat", seg.category)
                    put("start", seg.startTimeSec)
                    put("end", seg.endTimeSec)
                }
            )
        }
        val escapedVideoId = JSONObject.quote(videoId)

        return """
            (function() {
                try {
                    window.__webtubeSbEnabled = true;
                    window.__webtubeSbVideoId = $escapedVideoId;
                    window.__webtubeSbSegments = $jsonArr;
                    if (window.__webtubeSbLastVideo !== $escapedVideoId) {
                        window.__webtubeSbLastVideo = $escapedVideoId;
                        window.__webtubeSbSkipped = {};
                    }
                    if (!window.__webtubeSbTimer) {
                        window.__webtubeSbTimer = setInterval(function() {
                            if (!window.__webtubeSbEnabled) return;
                            var loc = window.location ? window.location.href : '';
                            if (window.__webtubeSbVideoId && loc.indexOf(window.__webtubeSbVideoId) === -1) return;
                            var player = document.querySelector('#movie_player, .html5-video-player');
                            if (player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting'))) return;
                            var video = document.querySelector('video.html5-main-video, .html5-video-player video, video');
                            if (!video || video.paused || !isFinite(video.currentTime)) return;
                            var t = video.currentTime;
                            var segs = window.__webtubeSbSegments || [];
                            for (var i = 0; i < segs.length; i++) {
                                var s = segs[i];
                                if (t >= s.start && t < (s.end - 0.35)) {
                                    video.currentTime = s.end;
                                    break;
                                }
                            }
                        }, 300);
                    }
                } catch (e) {}
            })();
        """.trimIndent()
    }
}
