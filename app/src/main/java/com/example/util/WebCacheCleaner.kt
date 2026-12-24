package com.example.util

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import java.io.File

data class CacheCleanReport(
    val bytesFreed: Long,
    val itemsCleared: Int
) {
    val formattedSize: String
        get() = when {
            bytesFreed >= 1024L * 1024L -> String.format("%.1f MB", bytesFreed / (1024.0 * 1024.0))
            bytesFreed >= 1024L -> String.format("%.0f KB", bytesFreed / 1024.0)
            else -> "$bytesFreed B"
        }
}

/**
 * Deep site-cache and WebView storage cleaner for "Burn Junks".
 * Clears WebView memory/disk caches, cookies (including session cookies), WebStorage,
 * IndexedDB, CacheStorage, Service Worker caches, GPUCache, Code Cache, form data,
 * SSL preferences, search matches, and legacy WebView SQLite databases.
 */
object WebCacheCleaner {

    private val WEBVIEW_DATABASES = listOf(
        "webview.db",
        "webview.db-journal",
        "webview.db-wal",
        "webview.db-shm",
        "webviewCache.db",
        "webviewCache.db-journal",
        "webviewCookiesChromium.db",
        "webviewCookiesChromiumPrivate.db"
    )

    private val APP_WEBVIEW_SUBDIRS_TO_CLEAN = listOf(
        "Cache",
        "Code Cache",
        "GPUCache",
        "Default/Cache",
        "Default/Code Cache",
        "Default/GPUCache",
        "Default/Service Worker",
        "Default/IndexedDB",
        "Default/Local Storage",
        "Default/Session Storage",
        "Default/WebStorage",
        "Default/Shared Dictionary",
        "Default/blob_storage",
        "Default/databases",
        "Default/Cookies",
        "Default/Cookies-journal",
        "Default/Network Persistent State",
        "Default/QuotaManager",
        "Default/QuotaManager-journal",
        "Service Worker",
        "IndexedDB",
        "Local Storage",
        "Session Storage",
        "WebStorage",
        "blob_storage",
        "databases",
        "Cookies",
        "Cookies-journal"
    )

    fun clearActiveWebViewInstance(webView: WebView?) {
        if (webView == null) return
        try {
            webView.clearCache(true)
            webView.clearHistory()
            webView.clearFormData()
            webView.clearSslPreferences()
            webView.clearMatches()
        } catch (_: Throwable) {
        }
    }

    fun burnAllSiteCaches(context: Context): CacheCleanReport {
        var bytesFreed = 0L
        var itemsCleared = 0

        // 1. Clear WebStorage (localStorage, sessionStorage, WebSQL, IndexedDB via Chromium API)
        try {
            WebStorage.getInstance().deleteAllData()
            itemsCleared++
        } catch (_: Throwable) {
        }

        // 2. Clear all cookies + session cookies and flush to disk
        try {
            val cookieManager = CookieManager.getInstance()
            cookieManager.removeSessionCookies(null)
            cookieManager.removeAllCookies(null)
            cookieManager.flush()
            itemsCleared++
        } catch (_: Throwable) {
        }

        // 3. Clear SponsorBlock in-memory cache
        try {
            SponsorBlockHelper.clearCache()
            itemsCleared++
        } catch (_: Throwable) {
        }

        // 4. Delete legacy WebView SQLite databases
        WEBVIEW_DATABASES.forEach { dbName ->
            try {
                if (context.deleteDatabase(dbName)) {
                    itemsCleared++
                }
            } catch (_: Throwable) {
            }
        }

        // 5. Clear internal cacheDir (skip APK update staging folder only if actively installing? Clear all site cache folders + temp files)
        try {
            context.cacheDir?.let { cacheRoot ->
                cacheRoot.listFiles()?.forEach { child ->
                    if (!child.name.equals("updates", ignoreCase = true)) {
                        val (b, c) = deleteRecursivelyWithStats(child)
                        bytesFreed += b
                        itemsCleared += c
                    }
                }
            }
        } catch (_: Throwable) {
        }

        // 6. Clear codeCacheDir
        try {
            context.codeCacheDir?.let { codeCache ->
                codeCache.listFiles()?.forEach { child ->
                    val (b, c) = deleteRecursivelyWithStats(child)
                    bytesFreed += b
                    itemsCleared += c
                }
            }
        } catch (_: Throwable) {
        }

        // 7. Clear externalCacheDir
        try {
            context.externalCacheDir?.let { extCache ->
                extCache.listFiles()?.forEach { child ->
                    val (b, c) = deleteRecursivelyWithStats(child)
                    bytesFreed += b
                    itemsCleared += c
                }
            }
        } catch (_: Throwable) {
        }

        // 8. Clear Chromium app_webview directories (Service Worker, Cache, IndexedDB, Local Storage, Cookies, etc.)
        try {
            val dataDir = context.applicationInfo.dataDir?.let { File(it) }
            val candidateRoots = listOfNotNull(
                dataDir?.let { File(it, "app_webview") },
                dataDir?.let { File(it, "app_xwalkcore") },
                context.getDir("webview", Context.MODE_PRIVATE)
            ).distinctBy { it.absolutePath }

            candidateRoots.forEach { root ->
                if (root.exists()) {
                    APP_WEBVIEW_SUBDIRS_TO_CLEAN.forEach { relPath ->
                        val target = File(root, relPath)
                        if (target.exists()) {
                            val (b, c) = deleteRecursivelyWithStats(target)
                            bytesFreed += b
                            itemsCleared += c
                        }
                    }
                }
            }
        } catch (_: Throwable) {
        }

        return CacheCleanReport(bytesFreed = bytesFreed, itemsCleared = itemsCleared)
    }

    internal fun deleteRecursivelyWithStats(file: File): Pair<Long, Int> {
        if (!file.exists()) return 0L to 0
        var bytes = 0L
        var count = 0
        if (file.isDirectory) {
            file.listFiles()?.forEach { child ->
                val (b, c) = deleteRecursivelyWithStats(child)
                bytes += b
                count += c
            }
        } else {
            bytes += file.length().coerceAtLeast(0L)
        }
        return if (file.delete()) {
            bytes to (count + 1)
        } else {
            bytes to count
        }
    }
}
