package com.example.util

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.core.content.edit
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

sealed interface DeviceApprovalState {
    data object Checking : DeviceApprovalState
    data class Approved(val deviceCode: String) : DeviceApprovalState
    data class PendingApproval(
        val deviceCode: String,
        val message: String = "This phone is not approved yet. Send this code privately to the app owner to unlock WEBTUBE."
    ) : DeviceApprovalState

    data class Blocked(
        val deviceCode: String,
        val message: String = "Access for this phone has been blocked by the app owner."
    ) : DeviceApprovalState

    data class NetworkError(
        val deviceCode: String,
        val message: String = "Connect to the internet once to verify your approval."
    ) : DeviceApprovalState
}

internal enum class ServerApprovalStatus {
    APPROVED,
    PENDING,
    BLOCKED,
    INVALID
}

object DeviceApprovalManager {

    private const val PREFS_NAME = "webtube_device_approval_prefs"
    private const val KEY_FALLBACK_ID = "key_fallback_install_id"
    private const val KEY_IS_APPROVED = "key_is_approved"
    private const val KEY_LAST_CHECK_MS = "key_last_check_ms"
    private const val KEY_APPROVED_CODE = "key_approved_code"
    private const val KEY_OPENS_SINCE_CHECK = "key_opens_since_check"

    private const val HASH_SALT = "com.webtube.sacred:device_lock_v1:"
    private const val MAX_REDIRECT_HOPS = 4
    const val RECHECK_OPEN_INTERVAL = 10

    fun getConfiguredApprovalUrl(context: Context): String {
        return runCatching {
            context.applicationContext.getString(R.string.device_approval_url).trim()
        }.getOrDefault("")
    }

    fun isLockEnabled(context: Context): Boolean {
        val url = getConfiguredApprovalUrl(context)
        return url.startsWith("https://", ignoreCase = true)
    }

    @SuppressLint("HardwareIds")
    fun getDeviceCode(context: Context): String {
        val appContext = context.applicationContext
        val rawAndroidId = runCatching {
            Settings.Secure.getString(appContext.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull()?.trim().orEmpty()

        val sourceId = if (rawAndroidId.isNotBlank() &&
            !rawAndroidId.equals("9774d56d682e549c", ignoreCase = true)
        ) {
            rawAndroidId
        } else {
            getOrCreateFallbackId(appContext)
        }
        return hashToDeviceCode(sourceId)
    }

    internal fun hashToDeviceCode(rawId: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest((HASH_SALT + rawId.trim()).toByteArray(Charsets.UTF_8))
        val hex = digest.take(8).joinToString("") { byte ->
            String.format(Locale.US, "%02X", byte)
        }
        return hex.chunked(4).joinToString("-")
    }

    internal fun normalizeCode(code: String): String {
        return code.uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "")
    }

    private fun getOrCreateFallbackId(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_FALLBACK_ID, null)?.takeIf { it.isNotBlank() }
        if (existing != null) return existing
        val generated = UUID.randomUUID().toString()
        prefs.edit { putString(KEY_FALLBACK_ID, generated) }
        return generated
    }

    fun isCachedApproved(context: Context, deviceCode: String): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedCode = prefs.getString(KEY_APPROVED_CODE, null).orEmpty()
        return prefs.getBoolean(KEY_IS_APPROVED, false) &&
            normalizeCode(savedCode) == normalizeCode(deviceCode)
    }

    fun getOpensSinceLastCheck(context: Context): Int {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_OPENS_SINCE_CHECK, 0)
    }

    internal fun recordAppOpen(context: Context): Int {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val nextCount = prefs.getInt(KEY_OPENS_SINCE_CHECK, 0) + 1
        prefs.edit { putInt(KEY_OPENS_SINCE_CHECK, nextCount) }
        return nextCount
    }

    fun shouldBackgroundRecheck(context: Context): Boolean {
        return getOpensSinceLastCheck(context) >= RECHECK_OPEN_INTERVAL
    }

    internal fun parseApprovalResponse(statusCode: Int, responseBody: String): ServerApprovalStatus {
        if (statusCode !in 200..299) return ServerApprovalStatus.INVALID
        val trimmed = responseBody.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("<")) return ServerApprovalStatus.INVALID
        return try {
            val json = JSONObject(trimmed)
            when (json.optString("status").trim().lowercase(Locale.US)) {
                "approved", "allow", "allowed", "active", "ok" -> ServerApprovalStatus.APPROVED
                "blocked", "banned", "revoked", "denied" -> ServerApprovalStatus.BLOCKED
                "pending", "not_found", "unknown" -> ServerApprovalStatus.PENDING
                else -> ServerApprovalStatus.INVALID
            }
        } catch (_: Throwable) {
            ServerApprovalStatus.INVALID
        }
    }

    internal fun buildCheckUrl(endpointUrl: String, deviceCode: String, deviceModel: String): String {
        val separator = if (endpointUrl.contains("?")) "&" else "?"
        val encodedCode = URLEncoder.encode(deviceCode, "UTF-8")
        val encodedModel = URLEncoder.encode(deviceModel, "UTF-8")
        return "$endpointUrl${separator}code=$encodedCode&model=$encodedModel"
    }

    private fun saveApprovalResult(
        context: Context,
        deviceCode: String,
        approved: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit {
            putBoolean(KEY_IS_APPROVED, approved)
            putString(KEY_APPROVED_CODE, if (approved) deviceCode else "")
            putLong(KEY_LAST_CHECK_MS, nowMs)
            putInt(KEY_OPENS_SINCE_CHECK, 0)
        }
    }

    suspend fun verifyApproval(
        context: Context,
        endpointUrl: String? = null,
        forceNetwork: Boolean = false,
        countAsAppOpen: Boolean = true,
        fetcher: (suspend (url: String) -> Pair<Int, String>)? = null
    ): DeviceApprovalState {
        val appContext = context.applicationContext
        val deviceCode = getDeviceCode(appContext)
        val resolvedUrl = endpointUrl?.trim()?.takeIf { it.isNotBlank() }
            ?: getConfiguredApprovalUrl(appContext)

        if (!resolvedUrl.startsWith("https://", ignoreCase = true)) {
            return DeviceApprovalState.Approved(deviceCode)
        }

        val cachedApproved = isCachedApproved(appContext, deviceCode)
        val opensSinceCheck = if (cachedApproved && !forceNetwork && countAsAppOpen) {
            recordAppOpen(appContext)
        } else {
            getOpensSinceLastCheck(appContext)
        }
        val hasInternet = fetcher != null || NetworkUtils.isInternetAvailable(appContext)

        // If already approved locally, skip network check until every 10th opening (or stay unlocked offline)
        if (cachedApproved && !forceNetwork && (!hasInternet || opensSinceCheck < RECHECK_OPEN_INTERVAL)) {
            return DeviceApprovalState.Approved(deviceCode)
        }

        if (!hasInternet) {
            return if (cachedApproved) {
                DeviceApprovalState.Approved(deviceCode)
            } else {
                DeviceApprovalState.NetworkError(deviceCode)
            }
        }

        val model = FirstLaunchDriveReporter.resolveDeviceModel()
        val requestUrl = buildCheckUrl(resolvedUrl, deviceCode, model)

        val response = withContext(Dispatchers.IO) {
            try {
                if (fetcher != null) {
                    fetcher(requestUrl)
                } else {
                    executeGetWithRedirects(requestUrl)
                }
            } catch (_: Throwable) {
                null
            }
        }

        if (response == null) {
            return if (cachedApproved) {
                DeviceApprovalState.Approved(deviceCode)
            } else {
                DeviceApprovalState.NetworkError(
                    deviceCode = deviceCode,
                    message = "Could not reach the approval sheet. Check your internet and tap Check Approval."
                )
            }
        }

        return when (parseApprovalResponse(response.first, response.second)) {
            ServerApprovalStatus.APPROVED -> {
                saveApprovalResult(appContext, deviceCode, approved = true)
                DeviceApprovalState.Approved(deviceCode)
            }

            ServerApprovalStatus.BLOCKED -> {
                saveApprovalResult(appContext, deviceCode, approved = false)
                DeviceApprovalState.Blocked(deviceCode)
            }

            ServerApprovalStatus.PENDING -> {
                saveApprovalResult(appContext, deviceCode, approved = false)
                DeviceApprovalState.PendingApproval(deviceCode)
            }

            ServerApprovalStatus.INVALID -> {
                if (cachedApproved) {
                    DeviceApprovalState.Approved(deviceCode)
                } else {
                    DeviceApprovalState.NetworkError(
                        deviceCode = deviceCode,
                        message = "Approval server returned an unexpected response. Try again shortly."
                    )
                }
            }
        }
    }

    private fun executeGetWithRedirects(initialUrl: String): Pair<Int, String> {
        var currentUrl = initialUrl
        repeat(MAX_REDIRECT_HOPS) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 15_000
                    readTimeout = 15_000
                    instanceFollowRedirects = false
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "WEBTUBE-Android/8.1")
                }
                val code = conn.responseCode
                if (code in 300..399) {
                    val nextUrl = conn.getHeaderField("Location")
                    if (nextUrl.isNullOrBlank()) return code to ""
                    currentUrl = nextUrl
                } else {
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                    return code to body
                }
            } finally {
                conn?.disconnect()
            }
        }
        return 500 to ""
    }
}
