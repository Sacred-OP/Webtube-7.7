package com.example.util

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.core.content.edit
import com.example.model.AccountCenterState
import com.example.model.AccountProfile
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.UUID

/**
 * Manages multiple local WebView account sessions plus an ephemeral Guest Mode.
 * All saved (non-guest) account profiles and cookie snapshots are persisted inside
 * app-private user data (`MODE_PRIVATE` SharedPreferences). Guest Mode sessions are
 * never written to disk and are wiped upon entry and exit.
 */
object AccountSessionManager {

    internal const val PREFS_NAME = "webtube_account_center_prefs"
    private const val KEY_ACCOUNTS_JSON = "key_saved_accounts_json"
    private const val KEY_ACTIVE_ACCOUNT_ID = "key_active_account_id"
    private const val KEY_COOKIE_SNAPSHOT_PREFIX = "key_cookies_"

    const val GOOGLE_SIGN_IN_URL =
        "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fm.youtube.com%2F"
    const val GOOGLE_ACCOUNT_CHOOSER_URL =
        "https://accounts.google.com/AccountChooser?continue=https%3A%2F%2Fm.youtube.com%2F"

    val TRACKED_COOKIE_URLS: List<String> = listOf(
        "https://accounts.google.com/",
        "https://google.com/",
        "https://www.google.com/",
        "https://youtube.com/",
        "https://m.youtube.com/",
        "https://www.youtube.com/",
        "https://studio.youtube.com/",
        "https://music.youtube.com/",
        "https://animesalt.cx/",
        "https://gamesnacks.com/"
    )

    private val SHARED_GOOGLE_COOKIES = setOf(
        "SID", "HSID", "SSID", "APISID", "SAPISID",
        "__Secure-1PSID", "__Secure-3PSID",
        "__Secure-1PAPISID", "__Secure-3PAPISID",
        "__Secure-1PSIDTS", "__Secure-3PSIDTS",
        "__Secure-1PSIDCC", "__Secure-3PSIDCC",
        "SIDCC", "NID", "SOCS", "AEC"
    )

    private val SHARED_YOUTUBE_COOKIES = setOf(
        "SID", "HSID", "SSID", "APISID", "SAPISID",
        "__Secure-1PSID", "__Secure-3PSID",
        "__Secure-1PAPISID", "__Secure-3PAPISID",
        "__Secure-1PSIDTS", "__Secure-3PSIDTS",
        "__Secure-1PSIDCC", "__Secure-3PSIDCC",
        "LOGIN_INFO", "PREF", "VISITOR_INFO1_LIVE", "YSC", "GPS"
    )

    fun loadState(context: Context, isGuestMode: Boolean = false): AccountCenterState {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val accounts = parseAccountsJson(prefs.getString(KEY_ACCOUNTS_JSON, null))
        val savedActiveId = prefs.getString(KEY_ACTIVE_ACCOUNT_ID, null)?.takeIf { id ->
            accounts.any { it.id == id }
        } ?: accounts.firstOrNull()?.id

        return AccountCenterState(
            accounts = accounts,
            activeAccountId = savedActiveId,
            isGuestMode = isGuestMode
        )
    }

    internal fun parseAccountsJson(raw: String?): List<AccountProfile> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val label = obj.optString("label").trim()
                    if (id.isBlank() || id.equals("guest", ignoreCase = true) || label.isBlank()) {
                        continue
                    }
                    add(
                        AccountProfile(
                            id = id,
                            label = label,
                            createdAtMs = obj.optLong("createdAtMs", 0L),
                            lastUsedAtMs = obj.optLong("lastUsedAtMs", 0L),
                            hasSavedSession = obj.optBoolean("hasSavedSession", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveAccounts(context: Context, accounts: List<AccountProfile>, activeAccountId: String?) {
        val safeAccounts = accounts.filterNot { it.id.equals("guest", ignoreCase = true) }
        val arr = JSONArray()
        safeAccounts.forEach { acc ->
            arr.put(
                JSONObject().apply {
                    put("id", acc.id)
                    put("label", acc.label)
                    put("createdAtMs", acc.createdAtMs)
                    put("lastUsedAtMs", acc.lastUsedAtMs)
                    put("hasSavedSession", acc.hasSavedSession)
                }
            )
        }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit {
            putString(KEY_ACCOUNTS_JSON, arr.toString())
            if (activeAccountId != null && safeAccounts.any { it.id == activeAccountId }) {
                putString(KEY_ACTIVE_ACCOUNT_ID, activeAccountId)
            } else {
                remove(KEY_ACTIVE_ACCOUNT_ID)
            }
        }
    }

    fun generateDefaultLabel(existingAccounts: List<AccountProfile>): String {
        var index = existingAccounts.size + 1
        val usedLabels = existingAccounts.map { it.label.lowercase() }.toSet()
        while ("account $index" in usedLabels) {
            index++
        }
        return "Account $index"
    }

    /**
     * Reads current live cookies from the WebView cookie store and saves them under [accountId]
     * in app-private user data. Never persists cookies when [isGuestMode] is true.
     */
    fun captureCurrentSessionForAccount(
        context: Context,
        accountId: String?,
        isGuestMode: Boolean,
        cookieReader: (String) -> String? = ::defaultReadCookie
    ): Boolean {
        if (isGuestMode || accountId.isNullOrBlank() || accountId.equals("guest", ignoreCase = true)) {
            return false
        }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val accounts = parseAccountsJson(prefs.getString(KEY_ACCOUNTS_JSON, null))
        if (accounts.none { it.id == accountId }) return false

        val snapshot = JSONObject()
        var foundAnyCookie = false
        for (url in TRACKED_COOKIE_URLS) {
            val cookieStr = cookieReader(url)?.trim().orEmpty()
            if (cookieStr.isNotEmpty()) {
                snapshot.put(url, cookieStr)
                foundAnyCookie = true
            }
        }

        if (foundAnyCookie) {
            prefs.edit {
                putString("$KEY_COOKIE_SNAPSHOT_PREFIX$accountId", snapshot.toString())
            }
        }

        val now = System.currentTimeMillis()
        val updated = accounts.map { acc ->
            if (acc.id == accountId) {
                acc.copy(
                    lastUsedAtMs = now,
                    hasSavedSession = acc.hasSavedSession || foundAnyCookie
                )
            } else {
                acc
            }
        }
        saveAccounts(context, updated, accountId)
        return foundAnyCookie
    }

    /**
     * Saves the outgoing non-guest account's cookies, creates a new saved account profile,
     * and clears the live WebView session so the user can sign in cleanly to a new account.
     */
    fun createAndActivateAccount(
        context: Context,
        requestedLabel: String,
        currentActiveAccountId: String?,
        currentlyInGuestMode: Boolean,
        cookieReader: (String) -> String? = ::defaultReadCookie,
        sessionClearer: () -> Unit = ::clearLiveWebSession
    ): AccountCenterState {
        if (!currentlyInGuestMode && !currentActiveAccountId.isNullOrBlank()) {
            captureCurrentSessionForAccount(
                context = context,
                accountId = currentActiveAccountId,
                isGuestMode = false,
                cookieReader = cookieReader
            )
        }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = parseAccountsJson(prefs.getString(KEY_ACCOUNTS_JSON, null))
        val cleanLabel = requestedLabel.trim().take(32).ifBlank { generateDefaultLabel(existing) }
        val now = System.currentTimeMillis()
        val newAccount = AccountProfile(
            id = UUID.randomUUID().toString(),
            label = cleanLabel,
            createdAtMs = now,
            lastUsedAtMs = now,
            hasSavedSession = false
        )
        val updated = existing + newAccount
        saveAccounts(context, updated, newAccount.id)
        sessionClearer()
        return AccountCenterState(
            accounts = updated,
            activeAccountId = newAccount.id,
            isGuestMode = false
        )
    }

    /**
     * Switches to an existing saved account, saving the outgoing non-guest session first
     * (never saving Guest Mode data) and restoring the target account's cookie snapshot.
     */
    fun switchToAccount(
        context: Context,
        targetAccountId: String,
        currentActiveAccountId: String?,
        currentlyInGuestMode: Boolean,
        cookieReader: (String) -> String? = ::defaultReadCookie,
        cookieWriter: (url: String, cookieHeader: String) -> Unit = ::defaultWriteCookie,
        cookieFlusher: () -> Unit = ::defaultFlushCookies,
        sessionClearer: () -> Unit = ::clearLiveWebSession
    ): AccountCenterState {
        if (!currentlyInGuestMode && !currentActiveAccountId.isNullOrBlank() && currentActiveAccountId != targetAccountId) {
            captureCurrentSessionForAccount(
                context = context,
                accountId = currentActiveAccountId,
                isGuestMode = false,
                cookieReader = cookieReader
            )
        }

        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val accounts = parseAccountsJson(prefs.getString(KEY_ACCOUNTS_JSON, null))
        if (accounts.none { it.id == targetAccountId }) {
            return AccountCenterState(accounts = accounts, activeAccountId = currentActiveAccountId, isGuestMode = currentlyInGuestMode)
        }

        val rawSnapshot = prefs.getString("$KEY_COOKIE_SNAPSHOT_PREFIX$targetAccountId", null)
        clearThenRestore(
            rawSnapshotJson = rawSnapshot,
            cookieWriter = cookieWriter,
            cookieFlusher = cookieFlusher,
            sessionClearer = sessionClearer
        )

        val now = System.currentTimeMillis()
        val updated = accounts.map { acc ->
            if (acc.id == targetAccountId) acc.copy(lastUsedAtMs = now) else acc
        }
        saveAccounts(context, updated, targetAccountId)
        return AccountCenterState(
            accounts = updated,
            activeAccountId = targetAccountId,
            isGuestMode = false
        )
    }

    /**
     * Enters ephemeral Guest Mode: snapshots the outgoing saved account (if any), then wipes
     * live cookies and WebStorage so Guest Mode starts completely blank and saves nothing.
     */
    fun enterGuestMode(
        context: Context,
        currentActiveAccountId: String?,
        currentlyInGuestMode: Boolean,
        cookieReader: (String) -> String? = ::defaultReadCookie,
        sessionClearer: () -> Unit = ::clearLiveWebSession
    ): AccountCenterState {
        if (!currentlyInGuestMode && !currentActiveAccountId.isNullOrBlank()) {
            captureCurrentSessionForAccount(
                context = context,
                accountId = currentActiveAccountId,
                isGuestMode = false,
                cookieReader = cookieReader
            )
        }
        sessionClearer()
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val accounts = parseAccountsJson(prefs.getString(KEY_ACCOUNTS_JSON, null))
        val retainedActiveId = currentActiveAccountId?.takeIf { id -> accounts.any { it.id == id } }
            ?: prefs.getString(KEY_ACTIVE_ACCOUNT_ID, null)?.takeIf { id -> accounts.any { it.id == id } }
            ?: accounts.firstOrNull()?.id
        return AccountCenterState(
            accounts = accounts,
            activeAccountId = retainedActiveId,
            isGuestMode = true
        )
    }

    /**
     * Leaves Guest Mode without persisting any guest cookies/history. If a saved account exists,
     * restores that saved account's cookie snapshot.
     */
    fun exitGuestMode(
        context: Context,
        restoreAccountId: String?,
        cookieWriter: (url: String, cookieHeader: String) -> Unit = ::defaultWriteCookie,
        cookieFlusher: () -> Unit = ::defaultFlushCookies,
        sessionClearer: () -> Unit = ::clearLiveWebSession
    ): AccountCenterState {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val accounts = parseAccountsJson(prefs.getString(KEY_ACCOUNTS_JSON, null))
        val targetId = restoreAccountId?.takeIf { id -> accounts.any { it.id == id } }
            ?: prefs.getString(KEY_ACTIVE_ACCOUNT_ID, null)?.takeIf { id -> accounts.any { it.id == id } }
            ?: accounts.firstOrNull()?.id

        val rawSnapshot = targetId?.let { prefs.getString("$KEY_COOKIE_SNAPSHOT_PREFIX$it", null) }
        clearThenRestore(
            rawSnapshotJson = rawSnapshot,
            cookieWriter = cookieWriter,
            cookieFlusher = cookieFlusher,
            sessionClearer = sessionClearer
        )
        return AccountCenterState(
            accounts = accounts,
            activeAccountId = targetId,
            isGuestMode = false
        )
    }

    fun renameAccount(
        context: Context,
        accountId: String,
        newLabel: String,
        currentlyInGuestMode: Boolean
    ): AccountCenterState {
        val clean = newLabel.trim().take(32)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val accounts = parseAccountsJson(prefs.getString(KEY_ACCOUNTS_JSON, null))
        val activeId = prefs.getString(KEY_ACTIVE_ACCOUNT_ID, null)
        if (clean.isBlank()) {
            return AccountCenterState(accounts = accounts, activeAccountId = activeId, isGuestMode = currentlyInGuestMode)
        }
        val updated = accounts.map { acc ->
            if (acc.id == accountId) acc.copy(label = clean) else acc
        }
        saveAccounts(context, updated, activeId)
        return AccountCenterState(
            accounts = updated,
            activeAccountId = activeId,
            isGuestMode = currentlyInGuestMode
        )
    }

    fun removeAccount(
        context: Context,
        accountId: String,
        currentlyInGuestMode: Boolean,
        cookieWriter: (url: String, cookieHeader: String) -> Unit = ::defaultWriteCookie,
        cookieFlusher: () -> Unit = ::defaultFlushCookies,
        sessionClearer: () -> Unit = ::clearLiveWebSession
    ): AccountCenterState {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val accounts = parseAccountsJson(prefs.getString(KEY_ACCOUNTS_JSON, null))
        val currentActiveId = prefs.getString(KEY_ACTIVE_ACCOUNT_ID, null)
        val updated = accounts.filterNot { it.id == accountId }

        prefs.edit {
            remove("$KEY_COOKIE_SNAPSHOT_PREFIX$accountId")
        }

        val wasActive = currentActiveId == accountId
        val nextActiveId = if (wasActive) updated.firstOrNull()?.id else currentActiveId
        saveAccounts(context, updated, nextActiveId)

        if (wasActive && !currentlyInGuestMode) {
            val rawSnapshot = nextActiveId?.let { prefs.getString("$KEY_COOKIE_SNAPSHOT_PREFIX$it", null) }
            clearThenRestore(
                rawSnapshotJson = rawSnapshot,
                cookieWriter = cookieWriter,
                cookieFlusher = cookieFlusher,
                sessionClearer = sessionClearer
            )
        }
        return AccountCenterState(
            accounts = updated,
            activeAccountId = nextActiveId,
            isGuestMode = currentlyInGuestMode
        )
    }

    fun hasSavedSnapshot(context: Context, accountId: String): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return !prefs.getString("$KEY_COOKIE_SNAPSHOT_PREFIX$accountId", null).isNullOrBlank()
    }

    internal fun restoreCookieSnapshot(
        rawSnapshotJson: String?,
        cookieWriter: (url: String, cookieHeader: String) -> Unit,
        cookieFlusher: () -> Unit
    ): Int {
        if (rawSnapshotJson.isNullOrBlank()) return 0
        var restoredCount = 0
        runCatching {
            val snapshot = JSONObject(rawSnapshotJson)
            val keys = snapshot.keys()
            while (keys.hasNext()) {
                val url = keys.next()
                val cookieLine = snapshot.optString(url)
                if (cookieLine.isBlank()) continue
                val pairs = cookieLine.split(";")
                for (pair in pairs) {
                    val trimmed = pair.trim()
                    val eqIdx = trimmed.indexOf('=')
                    if (eqIdx <= 0) continue
                    val name = trimmed.substring(0, eqIdx).trim()
                    val value = trimmed.substring(eqIdx + 1).trim()
                    val header = buildSetCookieHeader(url, name, value)
                    cookieWriter(url, header)
                    restoredCount++
                }
            }
            cookieFlusher()
        }
        return restoredCount
    }

    fun hasLiveGoogleAuthCookies(
        cookieReader: (String) -> String? = ::defaultReadCookie
    ): Boolean {
        val authNames = setOf("SID", "SAPISID", "LOGIN_INFO", "__Secure-1PSID", "__Secure-3PSID")
        val checkUrls = listOf(
            "https://m.youtube.com/",
            "https://www.youtube.com/",
            "https://accounts.google.com/"
        )
        return checkUrls.any { url ->
            val raw = cookieReader(url).orEmpty()
            raw.split(';').any { pair ->
                val name = pair.substringBefore('=').trim()
                name in authNames
            }
        }
    }

    /**
     * Restores the active saved account's cookie snapshot only when live WebView auth cookies
     * are missing (for example, if a previous version's Burn Junks wiped live cookies).
     */
    fun restoreSavedSessionIfLiveMissing(
        context: Context,
        accountId: String?,
        isGuestMode: Boolean,
        cookieReader: (String) -> String? = ::defaultReadCookie,
        cookieWriter: (url: String, cookieHeader: String) -> Unit = ::defaultWriteCookie,
        cookieFlusher: () -> Unit = ::defaultFlushCookies
    ): Boolean {
        if (isGuestMode || accountId.isNullOrBlank() || accountId.equals("guest", ignoreCase = true)) {
            return false
        }
        if (hasLiveGoogleAuthCookies(cookieReader)) return false
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawSnapshot = prefs.getString("$KEY_COOKIE_SNAPSHOT_PREFIX$accountId", null) ?: return false
        return restoreCookieSnapshot(rawSnapshot, cookieWriter, cookieFlusher) > 0
    }

    internal fun buildSetCookieHeader(url: String, name: String, value: String): String {
        val host = runCatching { URI(url).host?.lowercase().orEmpty() }.getOrDefault("")
        val isHostPrefixed = name.startsWith("__Host-")
        val needsSecure = isHostPrefixed || name.startsWith("__Secure-") || url.startsWith("https://", ignoreCase = true)
        val domainAttr = when {
            isHostPrefixed -> ""
            host.endsWith("google.com") && name in SHARED_GOOGLE_COOKIES -> "; Domain=.google.com"
            host.endsWith("youtube.com") && name in SHARED_YOUTUBE_COOKIES -> "; Domain=.youtube.com"
            else -> ""
        }
        val secureAttr = if (needsSecure) "; Secure" else ""
        return "$name=$value$domainAttr; Path=/; Max-Age=31536000$secureAttr"
    }

    private fun clearThenRestore(
        rawSnapshotJson: String?,
        cookieWriter: (url: String, cookieHeader: String) -> Unit,
        cookieFlusher: () -> Unit,
        sessionClearer: () -> Unit
    ) {
        if (sessionClearer === ::clearLiveWebSession) {
            clearLiveWebSessionAndThen {
                if (!rawSnapshotJson.isNullOrBlank()) {
                    restoreCookieSnapshot(rawSnapshotJson, cookieWriter, cookieFlusher)
                }
            }
        } else {
            sessionClearer()
            if (!rawSnapshotJson.isNullOrBlank()) {
                restoreCookieSnapshot(rawSnapshotJson, cookieWriter, cookieFlusher)
            }
        }
    }

    fun clearLiveWebSession() {
        clearLiveWebSessionAndThen(onCleared = {})
    }

    fun clearLiveWebSessionAndThen(onCleared: () -> Unit) {
        try {
            WebStorage.getInstance().deleteAllData()
        } catch (_: Throwable) {
        }
        try {
            val cm = CookieManager.getInstance()
            cm.removeAllCookies { _ ->
                try {
                    cm.flush()
                } catch (_: Throwable) {
                }
                onCleared()
            }
        } catch (_: Throwable) {
            onCleared()
        }
    }

    private fun defaultReadCookie(url: String): String? {
        return try {
            CookieManager.getInstance().getCookie(url)
        } catch (_: Throwable) {
            null
        }
    }

    private fun defaultWriteCookie(url: String, cookieHeader: String) {
        try {
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            cm.setCookie(url, cookieHeader)
        } catch (_: Throwable) {
        }
    }

    private fun defaultFlushCookies() {
        try {
            CookieManager.getInstance().flush()
        } catch (_: Throwable) {
        }
    }
}
