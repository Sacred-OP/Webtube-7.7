package com.example.util

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.core.content.edit
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicBoolean

object FirstLaunchDriveReporter {

    private const val TAG = "FirstLaunchReporter"
    private const val PREFS_NAME = "tubedeck_first_launch_prefs"
    private const val KEY_FIRST_LAUNCH_TIME = "key_first_launch_time"
    private const val KEY_FIRST_LAUNCH_UPLOADED = "key_first_launch_uploaded"
    private const val MAX_REDIRECT_HOPS = 4

    private val uploadInFlight = AtomicBoolean(false)
    private val timeLock = Any()

    fun getOrRecordFirstLaunchTime(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_FIRST_LAUNCH_TIME, null)?.takeIf { it.isNotBlank() }
        if (existing != null && !existing.endsWith("Z")) {
            return existing
        }

        synchronized(timeLock) {
            val lockedExisting = prefs.getString(KEY_FIRST_LAUNCH_TIME, null)?.takeIf { it.isNotBlank() }
            if (lockedExisting != null) {
                if (!lockedExisting.endsWith("Z")) {
                    return lockedExisting
                }
                val migrated = convertLegacyUtcToIst(lockedExisting)
                if (migrated != null) {
                    prefs.edit { putString(KEY_FIRST_LAUNCH_TIME, migrated) }
                    return migrated
                }
            }

            val formatted = formatIstTimestamp(nowMillis)
            prefs.edit { putString(KEY_FIRST_LAUNCH_TIME, formatted) }
            return formatted
        }
    }

    fun hasUploadedFirstLaunch(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_FIRST_LAUNCH_UPLOADED, false)
    }

    fun formatIstTimestamp(millis: Long): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss'_IST'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Kolkata")
        }
        return formatter.format(Date(millis))
    }

    private fun convertLegacyUtcToIst(utcTimestamp: String): String? {
        return runCatching {
            val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            parser.parse(utcTimestamp)?.let { formatIstTimestamp(it.time) }
        }.getOrNull()
    }

    fun resolveDeviceModel(
        manufacturer: String? = Build.MANUFACTURER,
        model: String? = Build.MODEL
    ): String {
        val cleanManufacturer = manufacturer.orEmpty().trim()
        val cleanModel = model.orEmpty().trim()
        return when {
            cleanModel.isBlank() && cleanManufacturer.isBlank() -> "Unknown Device"
            cleanManufacturer.isBlank() -> cleanModel
            cleanModel.isBlank() -> cleanManufacturer
            cleanModel.startsWith(cleanManufacturer, ignoreCase = true) -> cleanModel
            else -> "$cleanManufacturer $cleanModel"
        }
    }

    fun buildPayloadJson(deviceModel: String, firstLaunchTime: String): String {
        return JSONObject().apply {
            put("deviceModel", deviceModel)
            put("firstLaunchTime", firstLaunchTime)
        }.toString()
    }

    internal fun isAppsScriptSuccessResponse(statusCode: Int, responseBody: String): Boolean {
        if (statusCode !in 200..299) return false
        val trimmed = responseBody.trim()
        if (trimmed.isEmpty()) return true
        if (trimmed.startsWith("<", ignoreCase = true)) return false
        return try {
            val json = JSONObject(trimmed)
            json.optString("status").equals("ok", ignoreCase = true) || !json.has("error")
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun reportIfNeeded(
        context: Context,
        endpointUrl: String? = null,
        transport: (suspend (url: String, jsonPayload: String) -> Boolean)? = null
    ): Boolean {
        val appContext = context.applicationContext
        val launchTime = getOrRecordFirstLaunchTime(appContext)
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        if (prefs.getBoolean(KEY_FIRST_LAUNCH_UPLOADED, false)) {
            return true
        }

        if (transport == null && Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) {
            return false
        }

        val resolvedUrl = endpointUrl?.trim()?.takeIf { it.isNotBlank() }
            ?: runCatching { appContext.getString(R.string.first_launch_report_url).trim() }
                .getOrDefault("")

        if (resolvedUrl.isBlank()) {
            return false
        }

        if (transport == null && !NetworkUtils.isInternetAvailable(appContext)) {
            return false
        }

        if (!uploadInFlight.compareAndSet(false, true)) {
            return false
        }

        return try {
            val payload = buildPayloadJson(
                deviceModel = resolveDeviceModel(),
                firstLaunchTime = launchTime
            )
            val success = withContext(Dispatchers.IO) {
                if (transport != null) {
                    transport(resolvedUrl, payload)
                } else {
                    postToAppsScript(resolvedUrl, payload)
                }
            }
            if (success) {
                prefs.edit { putBoolean(KEY_FIRST_LAUNCH_UPLOADED, true) }
            }
            success
        } catch (t: Throwable) {
            Log.w(TAG, "First-launch upload failed; will retry on next launch", t)
            false
        } finally {
            uploadInFlight.set(false)
        }
    }

    private fun postToAppsScript(endpointUrl: String, jsonPayload: String): Boolean {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 15_000
                doOutput = true
                instanceFollowRedirects = false
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
            }

            val bytes = jsonPayload.toByteArray(Charsets.UTF_8)
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use { out ->
                out.write(bytes)
                out.flush()
            }

            val code = connection.responseCode
            if (code in 300..399) {
                val redirectUrl = connection.getHeaderField("Location")
                connection.disconnect()
                connection = null
                if (redirectUrl.isNullOrBlank()) {
                    return false
                }
                return followRedirectGet(redirectUrl)
            }

            val body = readResponseBody(connection, code)
            isAppsScriptSuccessResponse(code, body)
        } catch (t: Throwable) {
            Log.w(TAG, "Error posting first-launch payload to Apps Script", t)
            false
        } finally {
            connection?.disconnect()
        }
    }

    private fun followRedirectGet(initialUrl: String): Boolean {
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
                }
                val code = conn.responseCode
                if (code in 300..399) {
                    val nextUrl = conn.getHeaderField("Location")
                    if (nextUrl.isNullOrBlank()) return false
                    currentUrl = nextUrl
                } else {
                    val body = readResponseBody(conn, code)
                    return isAppsScriptSuccessResponse(code, body)
                }
            } finally {
                conn?.disconnect()
            }
        }
        return false
    }

    private fun readResponseBody(conn: HttpURLConnection, statusCode: Int): String {
        val stream = if (statusCode in 200..299) conn.inputStream else conn.errorStream
        return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
    }
}
