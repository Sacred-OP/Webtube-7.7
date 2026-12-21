package com.example.util

import java.util.regex.Pattern

/**
 * Pure helper functions for the YouTube floating 16:9 miniplayer overlay
 * (triggered when navigating back or returning to the YouTube Home feed).
 */
object YouTubeMiniPlayerHelper {

    private val VIDEO_ID_PATTERN = Pattern.compile(
        "(?:[?&]v=|/embed/|/shorts/|youtu\\.be/)([a-zA-Z0-9_-]{11})"
    )

    fun extractVideoId(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val matcher = VIDEO_ID_PATTERN.matcher(url)
        return if (matcher.find()) matcher.group(1) else null
    }

    fun isWatchUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.lowercase()
        val isYouTubeHost = lower.contains("youtube.com") || lower.contains("youtu.be")
        return isYouTubeHost && (
            lower.contains("/watch") ||
                lower.contains("youtu.be/")
            ) && !lower.contains("/shorts/")
    }

    fun isFeedOrHomeUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.lowercase()
        if (!lower.contains("youtube.com")) return false
        if (lower.contains("/watch") || lower.contains("/shorts/") || lower.contains("/embed/")) {
            return false
        }
        return true
    }

    fun isYouTubeShortsUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.lowercase()
        return lower.contains("youtube.com/shorts/")
    }

    fun clampOffset(
        x: Float,
        y: Float,
        minX: Float,
        maxX: Float,
        minY: Float,
        maxY: Float
    ): Pair<Float, Float> {
        val clampedX = x.coerceIn(minOf(minX, maxX), maxOf(minX, maxX))
        val clampedY = y.coerceIn(minOf(minY, maxY), maxOf(minY, maxY))
        return clampedX to clampedY
    }

    fun isFeedBlockedMediaStreamUrl(host: String?, path: String?): Boolean {
        val h = host?.lowercase().orEmpty()
        val p = path?.lowercase().orEmpty()
        return h.endsWith("googlevideo.com") ||
            p.contains("/videoplayback") ||
            p.contains("/api/stats/playback") ||
            p.contains("/api/stats/watchtime")
    }

    /**
     * Injects or removes the frameless 16:9 miniplayer video crop stylesheet so only
     * the live playing video element fills the rounded floating card (matching YouTube's
     * native corner miniplayer) without collapsing player DOM containers.
     */
    fun buildMiniPlayerStyleScript(enabled: Boolean): String {
        return if (enabled) {
            """
            (function() {
                try {
                    var id = 'webtube-miniplayer-style';
                    var style = document.getElementById(id);
                    if (!style) {
                        style = document.createElement('style');
                        style.id = id;
                        if (document.head) document.head.appendChild(style);
                        else if (document.documentElement) document.documentElement.appendChild(style);
                    }
                    style.textContent = `
                        html, body {
                            overflow: hidden !important;
                            background: #000000 !important;
                            margin: 0 !important;
                            padding: 0 !important;
                            width: 100vw !important;
                            height: 100vh !important;
                        }
                        ytm-mobile-topbar-renderer,
                        .mobile-topbar-header,
                        ytm-pivot-bar-renderer,
                        ytm-watch-metadata,
                        ytm-slim-video-metadata-section-renderer,
                        ytm-item-section-renderer,
                        ytm-single-column-watch-next-results-renderer,
                        ytm-comment-section-renderer,
                        ytm-companion-slot-renderer,
                        ytm-engagement-panel-section-list-renderer,
                        #player-control-overlay,
                        .player-controls-content,
                        .player-controls-top,
                        .player-controls-bottom,
                        .player-controls-background,
                        .ytp-chrome-top,
                        .ytp-chrome-bottom,
                        .ytp-gradient-top,
                        .ytp-gradient-bottom,
                        .ytp-large-play-button,
                        .ytp-watermark,
                        .ytp-ce-element,
                        .ytm-autonav-bar,
                        .player-size-toggle-container,
                        .ad-showing .ytp-ad-overlay-container {
                            opacity: 0 !important;
                            visibility: hidden !important;
                            pointer-events: none !important;
                        }
                        #player-container-id,
                        #player,
                        #movie_player,
                        .html5-video-player,
                        .html5-video-container,
                        video.html5-main-video,
                        video {
                            position: fixed !important;
                            top: 0 !important;
                            left: 0 !important;
                            right: 0 !important;
                            bottom: 0 !important;
                            width: 100vw !important;
                            height: 100vh !important;
                            max-width: 100vw !important;
                            max-height: 100vh !important;
                            min-width: 100vw !important;
                            min-height: 100vh !important;
                            margin: 0 !important;
                            padding: 0 !important;
                            transform: none !important;
                            z-index: 2147483647 !important;
                            background: #000000 !important;
                            object-fit: cover !important;
                            visibility: visible !important;
                            opacity: 1 !important;
                        }
                    `;
                } catch (e) {}
            })();
            """.trimIndent()
        } else {
            """
            (function() {
                try {
                    var style = document.getElementById('webtube-miniplayer-style');
                    if (style && style.parentNode) {
                        style.parentNode.removeChild(style);
                    }
                    window.dispatchEvent(new Event('resize'));
                } catch (e) {}
            })();
            """.trimIndent()
        }
    }

    /**
     * Installs a capture-phase click listener on YouTube Mobile watch pages so tapping the
     * YouTube Home logo or bottom Home/Subscriptions/Library nav links triggers the native
     * floating miniplayer instead of destroying the active `<video>` element.
     */
    fun buildHomeClickInterceptorScript(): String {
        return """
        (function() {
            try {
                if (window.__webtubeMiniHomeHooked) return;
                window.__webtubeMiniHomeHooked = true;
                document.addEventListener('click', function(e) {
                    try {
                        var loc = window.location ? window.location.href : '';
                        if (loc.indexOf('/watch') === -1) return;
                        var anchor = e.target && e.target.closest ? e.target.closest('a[href], ytm-home-logo, button.topbar-menu-button-avatar-button, .mobile-topbar-header-endpoint') : null;
                        if (!anchor) return;
                        var href = '';
                        if (anchor.tagName && anchor.tagName.toLowerCase() === 'ytm-home-logo') {
                            href = 'https://m.youtube.com/';
                        } else if (anchor.getAttribute) {
                            href = anchor.getAttribute('href') || '';
                        }
                        if (!href) return;
                        var absUrl = '';
                        try { absUrl = new URL(href, window.location.origin).href; } catch (uErr) { absUrl = href; }
                        var lower = absUrl.toLowerCase();
                        var isFeedNav = (lower === 'https://m.youtube.com/' ||
                            lower === 'https://m.youtube.com' ||
                            lower.indexOf('/feed/') !== -1 ||
                            lower.indexOf('/results?') !== -1 ||
                            lower.indexOf('/@') !== -1 ||
                            lower.indexOf('/channel/') !== -1) &&
                            lower.indexOf('/watch') === -1 &&
                            lower.indexOf('/shorts/') === -1;
                        if (isFeedNav && window.AndroidMiniPlayer && typeof window.AndroidMiniPlayer.onNavigateToFeed === 'function') {
                            e.preventDefault();
                            e.stopImmediatePropagation();
                            e.stopPropagation();
                            window.AndroidMiniPlayer.onNavigateToFeed(absUrl);
                        }
                    } catch (inner) {}
                }, true);
            } catch (err) {}
        })();
        """.trimIndent()
    }

    /**
     * Prevents inline preview videos on the secondary YouTube Home/Feed WebView from
     * autoplaying, grabbing Chromium AudioFocus, or hijacking MediaSession while the
     * floating miniplayer is playing.
     */
    fun buildFeedAutoplayBlockerScript(): String {
        return """
        (function() {
            try {
                window.__webtubeFeedSilent = true;
                var styleId = 'webtube-feed-silent-style';
                if (!document.getElementById(styleId)) {
                    var st = document.createElement('style');
                    st.id = styleId;
                    st.textContent = 'video, audio, #inline-preview-player, ytm-video-preview { display: none !important; opacity: 0 !important; pointer-events: none !important; }';
                    var host = document.head || document.documentElement;
                    if (host) host.appendChild(st);
                }
                if (!window.__webtubeFeedPlayBlocked && typeof HTMLMediaElement !== 'undefined' && HTMLMediaElement.prototype) {
                    window.__webtubeFeedPlayBlocked = true;
                    HTMLMediaElement.prototype.play = function() {
                        try {
                            this.muted = true;
                            this.pause();
                        } catch (e) {}
                        return Promise.resolve();
                    };
                }
                if (!window.__webtubeFeedSessionBlocked && typeof navigator !== 'undefined' && navigator.mediaSession) {
                    window.__webtubeFeedSessionBlocked = true;
                    try {
                        navigator.mediaSession.setActionHandler = function() {};
                        navigator.mediaSession.metadata = null;
                        navigator.mediaSession.playbackState = 'none';
                    } catch (msErr) {}
                }
                var silenceAll = function() {
                    try {
                        var mediaEls = document.querySelectorAll('video, audio');
                        for (var i = 0; i < mediaEls.length; i++) {
                            var m = mediaEls[i];
                            try {
                                m.muted = true;
                                m.autoplay = false;
                                if (!m.paused) m.pause();
                            } catch (me) {}
                        }
                    } catch (e) {}
                };
                silenceAll();
                if (!window.__webtubeFeedObserver && typeof MutationObserver !== 'undefined' && document.documentElement) {
                    window.__webtubeFeedObserver = new MutationObserver(function() {
                        silenceAll();
                    });
                    window.__webtubeFeedObserver.observe(document.documentElement, {
                        childList: true,
                        subtree: true
                    });
                }
            } catch (err) {}
        })();
        """.trimIndent()
    }

    /**
     * Guards the active watch-page `<video>` for the entire lifetime of the floating
     * miniplayer so YouTube/Chromium resize or focus transitions cannot auto-pause playback,
     * while still letting explicit Pause / Close / Bluetooth Pause commands use
     * `window.__webtubeOrigPause`.
     */
    fun buildMiniPlayerKeepPlayingScript(shouldKeepPlaying: Boolean): String {
        return if (shouldKeepPlaying) {
            """
            (function() {
                try {
                    if (typeof HTMLMediaElement !== 'undefined' && HTMLMediaElement.prototype && !window.__webtubeOrigPause) {
                        window.__webtubeOrigPause = HTMLMediaElement.prototype.pause;
                        HTMLMediaElement.prototype.pause = function() {
                            try {
                                if (window.__webtubeMiniActive && !window.__webtubeUserPaused && !this.ended &&
                                    this.tagName && this.tagName.toLowerCase() === 'video') {
                                    return;
                                }
                            } catch (guardErr) {}
                            return window.__webtubeOrigPause.apply(this, arguments);
                        };
                    }
                    window.__webtubeUserPaused = false;
                    window.__webtubeMiniActive = true;
                    window.__webtubeMiniGuardActive = true;
                    if (window.__webtubeMiniGuardTimers && window.__webtubeMiniGuardTimers.length) {
                        for (var t = 0; t < window.__webtubeMiniGuardTimers.length; t++) {
                            clearTimeout(window.__webtubeMiniGuardTimers[t]);
                        }
                    }
                    window.__webtubeMiniGuardTimers = [];
                    var ensurePlaying = function() {
                        try {
                            if (!window.__webtubeMiniActive || window.__webtubeUserPaused) return;
                            var video = document.querySelector('video.html5-main-video, .html5-video-player video, video');
                            if (video && video.paused && !video.ended) {
                                var p = video.play();
                                if (p && typeof p.catch === 'function') p.catch(function() {});
                            } else if (!video) {
                                var mp = document.getElementById('movie_player');
                                if (mp && typeof mp.playVideo === 'function') mp.playVideo();
                            }
                        } catch (e) {}
                    };
                    if (!window.__webtubeMiniPauseGuardHooked) {
                        window.__webtubeMiniPauseGuardHooked = true;
                        document.addEventListener('pause', function(ev) {
                            try {
                                if (window.__webtubeMiniActive && !window.__webtubeUserPaused) {
                                    var target = ev && ev.target;
                                    if (target && target.tagName && target.tagName.toLowerCase() === 'video' && !target.ended) {
                                        setTimeout(ensurePlaying, 50);
                                    }
                                }
                            } catch (e) {}
                        }, true);
                    }
                    ensurePlaying();
                    var delays = [80, 220, 480, 900, 1500, 2500, 4000];
                    for (var i = 0; i < delays.length; i++) {
                        window.__webtubeMiniGuardTimers.push(setTimeout(ensurePlaying, delays[i]));
                    }
                } catch (err) {}
            })();
            """.trimIndent()
        } else {
            """
            (function() {
                try {
                    window.__webtubeMiniActive = false;
                    window.__webtubeMiniGuardActive = false;
                    if (window.__webtubeMiniGuardTimers && window.__webtubeMiniGuardTimers.length) {
                        for (var t = 0; t < window.__webtubeMiniGuardTimers.length; t++) {
                            clearTimeout(window.__webtubeMiniGuardTimers[t]);
                        }
                    }
                    window.__webtubeMiniGuardTimers = [];
                } catch (err) {}
            })();
            """.trimIndent()
        }
    }
}
