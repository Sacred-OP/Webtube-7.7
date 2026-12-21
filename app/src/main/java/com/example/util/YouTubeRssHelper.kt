package com.example.util

import android.util.Xml
import com.example.model.RssChannel
import com.example.model.RssVideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

object YouTubeRssHelper {

    private val CHANNEL_ID_REGEX = Regex("""(UC[a-zA-Z0-9_-]{20,26})""")

    fun normalizeChannelFeedUrl(input: String): Pair<String, String>? {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return null

        val directId = CHANNEL_ID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
        if (directId != null) {
            return directId to "https://www.youtube.com/feeds/videos.xml?channel_id=$directId"
        }

        if (trimmed.startsWith("https://www.youtube.com/feeds/videos.xml", ignoreCase = true) ||
            trimmed.startsWith("https://youtube.com/feeds/videos.xml", ignoreCase = true)
        ) {
            val id = trimmed.substringAfter("channel_id=", "").substringBefore("&").ifBlank {
                trimmed.hashCode().toString()
            }
            return id to trimmed
        }

        return null
    }

    fun parseRssFeedXml(xml: String): Pair<String, List<RssVideoItem>> {
        if (xml.isBlank()) return "" to emptyList()
        val videos = mutableListOf<RssVideoItem>()
        var channelTitle = ""

        try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            parser.setInput(StringReader(xml))

            var eventType = parser.eventType
            var insideEntry = false
            var insideAuthor = false

            var currentVideoId = ""
            var currentTitle = ""
            var currentLink = ""
            var currentPublished = ""
            var currentAuthor = ""

            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.orEmpty().lowercase()
                        when {
                            tag == "entry" -> {
                                insideEntry = true
                                currentVideoId = ""
                                currentTitle = ""
                                currentLink = ""
                                currentPublished = ""
                                currentAuthor = ""
                            }

                            tag == "author" -> insideAuthor = true

                            tag == "title" -> {
                                val text = safeNextText(parser).trim()
                                if (insideEntry) {
                                    currentTitle = text
                                } else if (channelTitle.isBlank()) {
                                    channelTitle = text
                                }
                            }

                            tag == "name" && insideAuthor -> {
                                val text = safeNextText(parser).trim()
                                if (insideEntry) {
                                    currentAuthor = text
                                } else if (channelTitle.isBlank()) {
                                    channelTitle = text
                                }
                            }

                            tag == "videoid" && insideEntry -> {
                                currentVideoId = safeNextText(parser).trim()
                            }

                            tag == "published" && insideEntry -> {
                                currentPublished = safeNextText(parser).trim().take(10)
                            }

                            tag == "link" && insideEntry -> {
                                val href = parser.getAttributeValue(null, "href").orEmpty()
                                val rel = parser.getAttributeValue(null, "rel").orEmpty()
                                if (href.startsWith("http") && (rel.isBlank() || rel == "alternate")) {
                                    currentLink = href
                                }
                            }
                        }
                    }

                    XmlPullParser.END_TAG -> {
                        val tag = parser.name.orEmpty().lowercase()
                        if (tag == "author") {
                            insideAuthor = false
                        } else if (tag == "entry" && insideEntry) {
                            insideEntry = false
                            val resolvedUrl = currentLink.ifBlank {
                                if (currentVideoId.isNotBlank()) "https://m.youtube.com/watch?v=$currentVideoId" else ""
                            }
                            if (currentTitle.isNotBlank() && resolvedUrl.isNotBlank()) {
                                videos.add(
                                    RssVideoItem(
                                        videoId = currentVideoId.ifBlank { resolvedUrl.hashCode().toString() },
                                        title = currentTitle,
                                        url = resolvedUrl.replaceFirst("://www.youtube.com/", "://m.youtube.com/"),
                                        channelTitle = currentAuthor.ifBlank { channelTitle.ifBlank { "Channel" } },
                                        publishedAt = currentPublished
                                    )
                                )
                            }
                        }
                    }
                }
                eventType = parser.next()
            }
        } catch (_: Throwable) {
        }
        return channelTitle to videos
    }

    private fun safeNextText(parser: XmlPullParser): String {
        return try {
            parser.nextText().orEmpty()
        } catch (_: Throwable) {
            ""
        }
    }

    suspend fun fetchChannelFeed(input: String): Result<Pair<RssChannel, List<RssVideoItem>>> =
        withContext(Dispatchers.IO) {
            val normalized = normalizeChannelFeedUrl(input)
                ?: return@withContext Result.failure(
                    IllegalArgumentException("Enter a YouTube channel ID (UC...) or /channel/UC... URL.")
                )
            val (channelId, feedUrl) = normalized
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(feedUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8_000
                    readTimeout = 8_000
                    setRequestProperty("User-Agent", "WEBTUBE-Android/8.0")
                }
                if (connection.responseCode !in 200..299) {
                    return@withContext Result.failure(
                        IllegalStateException("RSS feed returned HTTP ${connection.responseCode}")
                    )
                }
                val xml = connection.inputStream.bufferedReader().use { it.readText() }
                val (channelTitle, videos) = parseRssFeedXml(xml)
                val channel = RssChannel(
                    id = UUID.randomUUID().toString(),
                    channelId = channelId,
                    title = channelTitle.ifBlank { channelId },
                    feedUrl = feedUrl
                )
                Result.success(channel to videos)
            } catch (t: Throwable) {
                Result.failure(t)
            } finally {
                connection?.disconnect()
            }
        }
}
