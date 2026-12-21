package com.example.util

import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream

/**
 * Multi-layer ad blocker for WebView portals (with deep zero-flash YouTube ad removal):
 * 1. Network layer: blocks known ad servers and YouTube ad/tracking endpoints in shouldInterceptRequest.
 * 2. Player/Feed data layer: strips adPlacements, playerAds, adSlots, and adSlotRenderer from
 *    ytInitialPlayerResponse, ytInitialData, fetch/Response.json, JSON.parse, and XHR JSON payloads.
 * 3. Instant DOM/CSS layer: hides ad slots & frames (.ad-showing video { opacity: 0 }) at 0ms and
 *    uses a MutationObserver + video event listeners to mute, jump past, and skip any fallback ad
 *    before a frame flashes on screen.
 */
object YouTubeAdBlockHelper {

    private val BLOCKED_AD_HOST_KEYWORDS = listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.",
        "pagead2.googlesyndication.com",
        "ads.youtube.com",
        "2mdn.net",
        "fundingchoicesmessages.google.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "adsterra.com",
        "exoclick.com",
        "juicyads.com",
        "trafficjunky.com",
        "clickadu.com",
        "hilltopads.net",
        "acscdn.com",
        "usrpubtrk.com"
    )

    private val YOUTUBE_AD_PATH_PREFIXES = listOf(
        "/pagead/",
        "/ptracking",
        "/get_midroll_info",
        "/pcs/activeview",
        "/api/stats/ads",
        "/api/stats/atr",
        "/youtubei/v1/player/ad_break",
        "/youtubei/v1/ad_"
    )

    fun isAdResourceUrl(uri: Uri): Boolean {
        val host = uri.host?.lowercase().orEmpty()
        if (host.isBlank()) return false
        if (BLOCKED_AD_HOST_KEYWORDS.any { host.contains(it) }) {
            return true
        }
        val isYouTubeHost = host == "youtube.com" ||
            host.endsWith(".youtube.com") ||
            host == "youtu.be" ||
            host == "youtubei.googleapis.com"
        if (isYouTubeHost) {
            val path = uri.encodedPath?.lowercase().orEmpty()
            if (YOUTUBE_AD_PATH_PREFIXES.any { path.startsWith(it) || path.contains(it) }) {
                return true
            }
        }
        return false
    }

    fun emptyNoContentResponse(): WebResourceResponse {
        return WebResourceResponse(
            "text/plain",
            "utf-8",
            204,
            "No Content",
            mapOf(
                "Access-Control-Allow-Origin" to "*",
                "Cache-Control" to "no-store"
            ),
            ByteArrayInputStream(ByteArray(0))
        )
    }

    fun buildAdBlockerScript(enabled: Boolean): String {
        if (!enabled) {
            return """
                (function() {
                    try {
                        window.__webtubeAdBlockEnabled = false;
                        var style = document.getElementById('webtube-adblock-style');
                        if (style && style.parentNode) {
                            style.parentNode.removeChild(style);
                        }
                        if (window.__webtubeAdObserver) {
                            window.__webtubeAdObserver.disconnect();
                            window.__webtubeAdObserver = null;
                        }
                        if (window.__webtubeAdInterval) {
                            clearInterval(window.__webtubeAdInterval);
                            window.__webtubeAdInterval = null;
                        }
                        var video = document.querySelector('video');
                        if (video && (window.__webtubeAdActive || window.__webtubeMutedByAd)) {
                            window.__webtubeAdActive = false;
                            if (window.__webtubeMutedByAd) {
                                video.muted = false;
                                window.__webtubeMutedByAd = false;
                            }
                            try {
                                video.playbackRate = 1.0;
                            } catch (e) {}
                        }
                    } catch (e) {}
                })();
            """.trimIndent()
        }

        return """
            (function() {
                try {
                    window.__webtubeAdBlockEnabled = true;

                    var style = document.getElementById('webtube-adblock-style');
                    if (!style) {
                        style = document.createElement('style');
                        style.id = 'webtube-adblock-style';
                        style.textContent = `
                            .ytp-ad-overlay-container,
                            .ytp-ad-message-container,
                            .ytp-ad-player-overlay,
                            .ytp-ad-player-overlay-layout,
                            .ytp-ad-player-overlay-instream-info,
                            .ytp-ad-module,
                            .ytp-ad-action-interstitial,
                            .ytp-ad-skip-ad-slot,
                            .ytp-ad-preview-container,
                            .ytp-ad-text,
                            .ytp-ad-visit-advertiser-button,
                            ytm-ad-slot-renderer,
                            ytm-promoted-sparkles-web-renderer,
                            ytm-promoted-sparkles-text-search-renderer,
                            ytm-promoted-video-renderer,
                            ytm-companion-ad-renderer,
                            ytm-in-feed-ad-layout-renderer,
                            ytm-statement-banner-renderer,
                            ytm-banner-promo-renderer,
                            ytm-primetime-promo-renderer,
                            ytd-ad-slot-renderer,
                            ytd-in-feed-ad-layout-renderer,
                            ytd-banner-promo-renderer,
                            ytd-DisplayAdRenderer,
                            ytd-promoted-sparkles-web-renderer,
                            ytd-compact-promoted-video-renderer,
                            ytd-statement-banner-renderer,
                            ytd-primetime-promo-renderer,
                            ytd-engagement-panel-section-list-renderer[target-id="engagement-panel-ads"],
                            ad-slot-renderer,
                            #masthead-ad,
                            #player-ads,
                            [id^="google_ads_iframe"] {
                                display: none !important;
                                height: 0 !important;
                                min-height: 0 !important;
                                max-height: 0 !important;
                                overflow: hidden !important;
                                pointer-events: none !important;
                            }
                            ytm-rich-item-renderer:has(ytm-ad-slot-renderer),
                            ytm-item-section-renderer:has(ytm-ad-slot-renderer),
                            ytm-video-with-context-renderer:has(ytm-ad-slot-renderer),
                            ytm-reel-video-renderer:has(ytm-ad-slot-renderer),
                            ytm-reel-video-renderer:has(ad-slot-renderer),
                            ytd-rich-item-renderer:has(ytd-ad-slot-renderer) {
                                display: none !important;
                                height: 0 !important;
                                min-height: 0 !important;
                                overflow: hidden !important;
                                pointer-events: none !important;
                            }
                            #movie_player.ad-showing .html5-video-container,
                            #movie_player.ad-interrupting .html5-video-container,
                            #movie_player.ad-showing video,
                            #movie_player.ad-interrupting video,
                            .html5-video-player.ad-showing .html5-video-container,
                            .html5-video-player.ad-interrupting .html5-video-container,
                            .html5-video-player.ad-showing video,
                            .html5-video-player.ad-interrupting video {
                                opacity: 0 !important;
                            }
                        `;
                        var styleParent = document.head || document.documentElement;
                        if (styleParent) styleParent.appendChild(style);
                    }

                    var host = (window.location && window.location.hostname ? window.location.hostname : '').toLowerCase();
                    var isYouTubeContentSite = /(^|\.)youtube\.com$/.test(host) && !/^studio\.youtube\.com$/.test(host);

                    function isAdRequestUrl(url) {
                        if (!url || typeof url !== 'string') return false;
                        var u = url.toLowerCase();
                        return u.indexOf('doubleclick.net') !== -1 ||
                            u.indexOf('googlesyndication.com') !== -1 ||
                            u.indexOf('googleadservices.com') !== -1 ||
                            u.indexOf('adservice.google.') !== -1 ||
                            u.indexOf('ads.youtube.com') !== -1 ||
                            u.indexOf('/pagead/') !== -1 ||
                            u.indexOf('/ptracking') !== -1 ||
                            u.indexOf('/get_midroll_info') !== -1 ||
                            u.indexOf('/pcs/activeview') !== -1 ||
                            u.indexOf('/api/stats/ads') !== -1 ||
                            u.indexOf('/api/stats/atr') !== -1 ||
                            u.indexOf('/youtubei/v1/player/ad_break') !== -1;
                    }

                    function hasAdRendererKey(item) {
                        return Boolean(
                            item.adSlotRenderer ||
                            item.promotedSparklesWebRenderer ||
                            item.promotedSparklesTextSearchRenderer ||
                            item.promotedVideoRenderer ||
                            item.compactPromotedVideoRenderer ||
                            item.inFeedAdLayoutRenderer ||
                            item.displayAdRenderer ||
                            item.statementBannerRenderer ||
                            item.bannerPromoRenderer ||
                            item.primetimePromoRenderer ||
                            (item.richItemRenderer && item.richItemRenderer.content &&
                                (item.richItemRenderer.content.adSlotRenderer || item.richItemRenderer.content.promotedVideoRenderer)) ||
                            (item.reelWatchEndpoint && item.adSlotRenderer)
                        );
                    }

                    function stripYouTubeAds(obj, depth) {
                        if (!obj || typeof obj !== 'object' || depth > 8) return obj;
                        if (Array.isArray(obj)) {
                            for (var i = obj.length - 1; i >= 0; i--) {
                                var item = obj[i];
                                if (item && typeof item === 'object') {
                                    if (hasAdRendererKey(item)) {
                                        obj.splice(i, 1);
                                        continue;
                                    }
                                    stripYouTubeAds(item, depth + 1);
                                }
                            }
                            return obj;
                        }
                        if ('adPlacements' in obj) obj.adPlacements = [];
                        if ('playerAds' in obj) obj.playerAds = [];
                        if ('adSlots' in obj) obj.adSlots = [];
                        if ('adBreakHeartbeatParams' in obj) delete obj.adBreakHeartbeatParams;

                        var childKeys = [
                            'playerResponse',
                            'response',
                            'contents',
                            'twoColumnWatchNextResults',
                            'singleColumnWatchNextResults',
                            'results',
                            'secondaryResults',
                            'sectionListRenderer',
                            'itemSectionRenderer',
                            'richGridRenderer',
                            'onResponseReceivedEndpoints',
                            'onResponseReceivedActions',
                            'appendContinuationItemsAction',
                            'continuationItems',
                            'entries'
                        ];
                        for (var k = 0; k < childKeys.length; k++) {
                            var child = obj[childKeys[k]];
                            if (child && typeof child === 'object') {
                                stripYouTubeAds(child, depth + 1);
                            }
                        }
                        return obj;
                    }

                    if (isYouTubeContentSite) {
                        if (window.ytInitialPlayerResponse && typeof window.ytInitialPlayerResponse === 'object') {
                            stripYouTubeAds(window.ytInitialPlayerResponse, 0);
                        }
                        if (window.ytInitialData && typeof window.ytInitialData === 'object') {
                            stripYouTubeAds(window.ytInitialData, 0);
                        }

                        var trapGlobal = function(propName) {
                            var desc = Object.getOwnPropertyDescriptor(window, propName);
                            if (desc && !desc.configurable) return;
                            if (window['__webtubeTrap_' + propName]) return;
                            window['__webtubeTrap_' + propName] = true;
                            var stored = desc && 'value' in desc ? stripYouTubeAds(desc.value, 0) : undefined;
                            try {
                                Object.defineProperty(window, propName, {
                                    configurable: true,
                                    enumerable: true,
                                    get: function() { return stored; },
                                    set: function(val) {
                                        stored = window.__webtubeAdBlockEnabled ? stripYouTubeAds(val, 0) : val;
                                    }
                                });
                            } catch (propErr) {}
                        };
                        trapGlobal('ytInitialPlayerResponse');
                        trapGlobal('ytInitialData');

                        if (!JSON.__webtubeOrigParse) {
                            JSON.__webtubeOrigParse = JSON.parse;
                            JSON.parse = function(text, reviver) {
                                var parsed = JSON.__webtubeOrigParse.call(JSON, text, reviver);
                                if (window.__webtubeAdBlockEnabled && parsed && typeof parsed === 'object' && typeof text === 'string' &&
                                    (text.indexOf('adPlacements') !== -1 ||
                                     text.indexOf('playerAds') !== -1 ||
                                     text.indexOf('adSlots') !== -1 ||
                                     text.indexOf('adSlotRenderer') !== -1)) {
                                    try { stripYouTubeAds(parsed, 0); } catch (e) {}
                                }
                                return parsed;
                            };
                        }

                        if (window.Response && Response.prototype && !Response.prototype.__webtubeOrigJson) {
                            Response.prototype.__webtubeOrigJson = Response.prototype.json;
                            Response.prototype.json = function() {
                                return Response.prototype.__webtubeOrigJson.apply(this, arguments).then(function(data) {
                                    if (window.__webtubeAdBlockEnabled && data && typeof data === 'object') {
                                        try { stripYouTubeAds(data, 0); } catch (e) {}
                                    }
                                    return data;
                                });
                            };
                        }

                        if (typeof window.fetch === 'function' && !window.fetch.__webtubeWrapped) {
                            var origFetch = window.fetch;
                            var wrappedFetch = function(input, init) {
                                try {
                                    if (window.__webtubeAdBlockEnabled) {
                                        var reqUrl = (typeof input === 'string') ? input : (input && input.url ? input.url : '');
                                        if (isAdRequestUrl(reqUrl)) {
                                            return Promise.resolve(new Response('', { status: 204, statusText: 'No Content' }));
                                        }
                                    }
                                } catch (e) {}
                                return origFetch.apply(this, arguments);
                            };
                            wrappedFetch.__webtubeWrapped = true;
                            window.fetch = wrappedFetch;
                        }

                        if (window.XMLHttpRequest && XMLHttpRequest.prototype && !XMLHttpRequest.prototype.__webtubeRespWrapped) {
                            XMLHttpRequest.prototype.__webtubeRespWrapped = true;
                            var xhrRespDesc = Object.getOwnPropertyDescriptor(XMLHttpRequest.prototype, 'response');
                            if (xhrRespDesc && xhrRespDesc.get && xhrRespDesc.configurable) {
                                var origXhrRespGet = xhrRespDesc.get;
                                Object.defineProperty(XMLHttpRequest.prototype, 'response', {
                                    configurable: true,
                                    enumerable: xhrRespDesc.enumerable,
                                    get: function() {
                                        var val = origXhrRespGet.apply(this, arguments);
                                        if (window.__webtubeAdBlockEnabled && this.responseType === 'json' && val && typeof val === 'object') {
                                            try { stripYouTubeAds(val, 0); } catch (e) {}
                                        }
                                        return val;
                                    }
                                });
                            }
                        }
                    }

                    function attachVideoAdGuard(video) {
                        if (!video || video.__webtubeAdEventsHooked) return;
                        video.__webtubeAdEventsHooked = true;
                        var onVideoUpdate = function() {
                            if (window.__webtubeAdBlockEnabled) {
                                cleanActiveAds();
                            }
                        };
                        video.addEventListener('loadedmetadata', onVideoUpdate, true);
                        video.addEventListener('durationchange', onVideoUpdate, true);
                        video.addEventListener('play', onVideoUpdate, true);
                        video.addEventListener('playing', onVideoUpdate, true);
                    }

                    function cleanActiveAds() {
                        if (!window.__webtubeAdBlockEnabled) return;
                        try {
                            var skipBtns = document.querySelectorAll('.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button, .ytp-ad-overlay-close-button, button[id^="skip-button"], button[class*="ad-skip"]');
                            for (var i = 0; i < skipBtns.length; i++) {
                                skipBtns[i].click();
                            }

                            var playerContainer = document.querySelector('#movie_player, .html5-video-player');
                            var video = document.querySelector('video.html5-main-video, .html5-video-player video, video');
                            if (video) attachVideoAdGuard(video);

                            var isAdShowing = Boolean(playerContainer && (
                                playerContainer.classList.contains('ad-showing') ||
                                playerContainer.classList.contains('ad-interrupting')
                            ));

                            if (isAdShowing && video) {
                                window.__webtubeAdActive = true;
                                if (!video.muted) {
                                    video.muted = true;
                                    window.__webtubeMutedByAd = true;
                                }
                                try {
                                    if (isFinite(video.duration) && video.duration > 0.1 && video.currentTime < video.duration - 0.02) {
                                        video.currentTime = video.duration;
                                    }
                                } catch (seekErr) {}
                                try {
                                    if (video.playbackRate < 16.0) {
                                        video.playbackRate = 16.0;
                                    }
                                } catch (rateErr) {}
                            } else if (video && (window.__webtubeAdActive || window.__webtubeMutedByAd)) {
                                window.__webtubeAdActive = false;
                                if (window.__webtubeMutedByAd) {
                                    video.muted = false;
                                    window.__webtubeMutedByAd = false;
                                }
                                try {
                                    if (video.playbackRate !== 1.0) {
                                        video.playbackRate = 1.0;
                                    }
                                } catch (rateErr) {}
                            }
                        } catch (err) {}
                    }

                    cleanActiveAds();

                    if (!window.__webtubeAdObserver && typeof MutationObserver !== 'undefined') {
                        var observeTarget = document.documentElement || document.body;
                        if (observeTarget) {
                            var pendingClean = false;
                            window.__webtubeAdObserver = new MutationObserver(function(mutations) {
                                if (!window.__webtubeAdBlockEnabled || pendingClean) return;
                                var shouldCheck = false;
                                for (var m = 0; m < mutations.length; m++) {
                                    var mut = mutations[m];
                                    if (mut.type === 'attributes') {
                                        var t = mut.target;
                                        if (t && t.classList && (t.classList.contains('ad-showing') || t.classList.contains('ad-interrupting') || t.id === 'movie_player')) {
                                            shouldCheck = true;
                                            break;
                                        }
                                    } else if (mut.addedNodes && mut.addedNodes.length > 0) {
                                        shouldCheck = true;
                                        break;
                                    }
                                }
                                if (shouldCheck) {
                                    pendingClean = true;
                                    cleanActiveAds();
                                    pendingClean = false;
                                }
                            });
                            window.__webtubeAdObserver.observe(observeTarget, {
                                subtree: true,
                                childList: true,
                                attributes: true,
                                attributeFilter: ['class']
                            });
                        }
                    }

                    if (!window.__webtubeAdNavHooked) {
                        window.__webtubeAdNavHooked = true;
                        window.addEventListener('yt-navigate-finish', function() {
                            if (isYouTubeContentSite && window.__webtubeAdBlockEnabled) {
                                try {
                                    if (window.ytInitialPlayerResponse) stripYouTubeAds(window.ytInitialPlayerResponse, 0);
                                    if (window.ytInitialData) stripYouTubeAds(window.ytInitialData, 0);
                                } catch (e) {}
                            }
                            cleanActiveAds();
                        }, true);
                    }

                    if (!window.__webtubeAdInterval) {
                        window.__webtubeAdInterval = setInterval(cleanActiveAds, 250);
                    }
                } catch (e) {}
            })();
        """.trimIndent()
    }
}
