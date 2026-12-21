package com.example.util

import com.example.model.AdvancedPlayerSettings
import org.json.JSONArray
import org.json.JSONObject

/**
 * Injects NouTube-inspired YouTube quality-of-life controls (without Custom CSS Injector):
 * - Hide Shorts shelves, tab, and /shorts/ cards
 * - Hide Comments & Community Posts
 * - Channel Blocklist (filters matching videos, community posts, and polls)
 * - Audio Boost (>100% via Web Audio API GainNode)
 * - Custom Playback Speed (0.5x - 3.0x, preserving ad-skip acceleration)
 */
object YouTubeExtrasHelper {

    fun buildExtrasScript(settings: AdvancedPlayerSettings): String {
        val cssParts = mutableListOf<String>()

        if (settings.hideShorts) {
            cssParts.add(
                """
                ytm-reel-shelf-renderer,
                ytd-reel-shelf-renderer,
                ytd-rich-section-renderer:has(ytd-rich-shelf-renderer[is-shorts]),
                ytm-rich-section-renderer:has(ytm-reel-shelf-renderer),
                ytm-pivot-bar-item-renderer:has(a[href*="/shorts"]),
                ytm-pivot-bar-item-renderer:has(.pivot-shorts),
                ytd-guide-entry-renderer:has(a[href*="/shorts"]),
                ytd-mini-guide-entry-renderer:has(a[href*="/shorts"]),
                ytm-video-with-context-renderer:has(a[href*="/shorts/"]),
                ytm-rich-item-renderer:has(a[href*="/shorts/"]),
                ytd-rich-item-renderer:has(a[href*="/shorts/"]),
                ytd-video-renderer:has(a[href*="/shorts/"]),
                ytm-compact-video-renderer:has(a[href*="/shorts/"]) {
                    display: none !important;
                }
                """.trimIndent()
            )
        }

        if (settings.hideComments) {
            cssParts.add(
                """
                ytm-comment-section-renderer,
                ytd-comments,
                #comments,
                ytm-engagement-panel-section-list-renderer[target-id="engagement-panel-comments-section"],
                ytd-engagement-panel-section-list-renderer[target-id="engagement-panel-comments-section"],
                ytm-slim-video-information-renderer ~ ytm-item-section-renderer[section-identifier="comment-item-section"],
                ytm-item-section-renderer[section-identifier="comment-item-section"] {
                    display: none !important;
                }
                """.trimIndent()
            )
        }

        if (settings.hideCommunityPosts) {
            cssParts.add(
                """
                ytm-backstage-post-thread-renderer,
                ytd-backstage-post-thread-renderer,
                ytm-backstage-post-renderer,
                ytd-backstage-post-renderer,
                ytm-post-renderer,
                ytd-post-renderer,
                ytm-rich-item-renderer:has(ytm-backstage-post-thread-renderer),
                ytd-rich-item-renderer:has(ytd-backstage-post-thread-renderer),
                ytm-poll-renderer,
                ytd-poll-renderer {
                    display: none !important;
                }
                """.trimIndent()
            )
        }

        val combinedCssJson = JSONObject.quote(cssParts.joinToString("\n"))
        val blockedJson = JSONArray().apply {
            settings.blockedChannels
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() }
                .forEach { put(it) }
        }.toString()
        val gainValue = (settings.audioBoostPercent.coerceIn(100, 200) / 100.0)
        val speedValue = settings.playbackSpeed.coerceIn(0.5f, 3.0f).toDouble()

        return """
            (function() {
                try {
                    var cssText = $combinedCssJson;
                    var existingStyle = document.getElementById('webtube-extras-style');
                    if (cssText && cssText.length > 0) {
                        if (!existingStyle) {
                            existingStyle = document.createElement('style');
                            existingStyle.id = 'webtube-extras-style';
                            var parent = document.head || document.documentElement;
                            if (parent) parent.appendChild(existingStyle);
                        }
                        if (existingStyle.textContent !== cssText) {
                            existingStyle.textContent = cssText;
                        }
                    } else if (existingStyle && existingStyle.parentNode) {
                        existingStyle.parentNode.removeChild(existingStyle);
                    }

                    window.__webtubeBlockedChannels = $blockedJson;
                    window.__webtubeGainValue = $gainValue;
                    window.__webtubePlaybackSpeed = $speedValue;

                    function applyAudioBoostAndSpeed() {
                        var vids = document.querySelectorAll('video, audio');
                        var targetSpeed = window.__webtubePlaybackSpeed || 1.0;
                        var gainVal = window.__webtubeGainValue || 1.0;
                        var isAdActive = Boolean(window.__webtubeAdActive);

                        for (var i = 0; i < vids.length; i++) {
                            var el = vids[i];
                            if (!isAdActive && Math.abs((el.playbackRate || 1.0) - targetSpeed) > 0.02) {
                                try {
                                    el.preservesPitch = true;
                                    el.playbackRate = targetSpeed;
                                } catch (se) {}
                            }
                            if (gainVal > 1.01 || el.__webtubeGainNode) {
                                try {
                                    var AC = window.AudioContext || window.webkitAudioContext;
                                    if (AC) {
                                        if (!el.__webtubeAudioCtx) {
                                            var ctx = new AC();
                                            var src = ctx.createMediaElementSource(el);
                                            var gain = ctx.createGain();
                                            src.connect(gain);
                                            gain.connect(ctx.destination);
                                            el.__webtubeAudioCtx = ctx;
                                            el.__webtubeGainNode = gain;
                                        }
                                        if (el.__webtubeAudioCtx.state === 'suspended' && !el.paused) {
                                            el.__webtubeAudioCtx.resume().catch(function(){});
                                        }
                                        el.__webtubeGainNode.gain.value = gainVal;
                                    }
                                } catch (ae) {}
                            }
                        }
                    }

                    function applyChannelBlocklist() {
                        var list = window.__webtubeBlockedChannels || [];
                        var cards = document.querySelectorAll(
                            'ytm-video-with-context-renderer, ytm-rich-item-renderer, ytm-compact-video-renderer, ytm-backstage-post-thread-renderer, ytd-rich-item-renderer, ytd-video-renderer, ytd-compact-video-renderer, ytd-backstage-post-thread-renderer'
                        );
                        for (var i = 0; i < cards.length; i++) {
                            var card = cards[i];
                            if (list.length === 0) {
                                if (card.dataset && card.dataset.wtBlocked === '1') {
                                    card.style.display = '';
                                    card.dataset.wtBlocked = '0';
                                }
                                continue;
                            }
                            var authorEl = card.querySelector(
                                '.ytm-badge-and-byline-item-byline, ytd-channel-name, #channel-name, #author-text, a[href*="/@"], a[href*="/channel/"]'
                            );
                            var authorText = (authorEl ? (authorEl.textContent + ' ' + (authorEl.getAttribute('href') || '')) : '').toLowerCase();
                            var blocked = false;
                            for (var b = 0; b < list.length; b++) {
                                var term = list[b];
                                if (term && authorText.indexOf(term) !== -1) {
                                    blocked = true;
                                    break;
                                }
                            }
                            if (blocked) {
                                card.style.display = 'none';
                                if (card.dataset) card.dataset.wtBlocked = '1';
                            } else if (card.dataset && card.dataset.wtBlocked === '1') {
                                card.style.display = '';
                                card.dataset.wtBlocked = '0';
                            }
                        }
                    }

                    applyAudioBoostAndSpeed();
                    applyChannelBlocklist();

                    if (!window.__webtubeExtrasInterval) {
                        window.__webtubeExtrasInterval = setInterval(function() {
                            applyAudioBoostAndSpeed();
                            applyChannelBlocklist();
                        }, 1200);
                    }
                } catch (e) {}
            })();
        """.trimIndent()
    }
}
