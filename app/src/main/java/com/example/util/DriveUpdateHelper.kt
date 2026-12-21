package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class DriveFolderFile(
    val id: String,
    val name: String
)

sealed interface DriveFolderCheckResult {
    data object NoUpdateAvailable : DriveFolderCheckResult
    data class UpdateAvailable(val file: DriveFolderFile) : DriveFolderCheckResult
    data class Error(val message: String) : DriveFolderCheckResult
}

object DriveUpdateHelper {

    const val UPDATE_FOLDER_URL =
        "https://drive.google.com/drive/folders/1M3GjHJF8q2V4Ylj6Fz1-DS7tsz31-7cZ"

    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

    private val FOLDER_ID_PATTERNS = listOf(
        Regex("/folders/([a-zA-Z0-9_-]+)"),
        Regex("[?&]id=([a-zA-Z0-9_-]+)")
    )

    private val EMBEDDED_ENTRY_REGEX = Regex(
        """<div[^>]*class=["'][^"']*flip-entry[^"']*["'][^>]*id=["']entry-([a-zA-Z0-9_-]+)["'][^>]*>.*?<div[^>]*class=["'][^"']*flip-entry-title[^"']*["'][^>]*>(.*?)</div>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )

    private val EMBEDDED_ENTRY_ALT_REGEX = Regex(
        """<div[^>]*id=["']entry-([a-zA-Z0-9_-]+)["'][^>]*class=["'][^"']*flip-entry[^"']*["'][^>]*>.*?<div[^>]*class=["'][^"']*flip-entry-title[^"']*["'][^>]*>(.*?)</div>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )

    private val DOWNLOAD_FORM_REGEX = Regex(
        """<form[^>]*id=["']download-form["'][^>]*action=["']([^"']+)["'][^>]*>(.*?)</form>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )

    private val HIDDEN_INPUT_REGEX = Regex(
        """<input[^>]*type=["']hidden["'][^>]*>""",
        setOf(RegexOption.IGNORE_CASE)
    )

    private val NAME_ATTR_REGEX = Regex("""name=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val VALUE_ATTR_REGEX = Regex("""value=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
    private val HTML_TAG_REGEX = Regex("<[^>]+>")
    private val VERSION_TOKEN_REGEX = Regex("""(\d+(?:\.\d+)*)""")

    fun extractFolderId(folderUrl: String): String? {
        val trimmed = folderUrl.trim()
        if (trimmed.isEmpty()) return null
        for (pattern in FOLDER_ID_PATTERNS) {
            val match = pattern.find(trimmed)
            val id = match?.groupValues?.getOrNull(1)?.trim()
            if (!id.isNullOrEmpty()) return id
        }
        return null
    }

    fun parseEmbeddedFolderHtml(html: String): List<DriveFolderFile> {
        if (html.isBlank()) return emptyList()
        val seenIds = linkedSetOf<String>()
        val results = mutableListOf<DriveFolderFile>()

        listOf(EMBEDDED_ENTRY_REGEX, EMBEDDED_ENTRY_ALT_REGEX).forEach { regex ->
            regex.findAll(html).forEach { match ->
                val id = match.groupValues[1].trim()
                val rawTitle = match.groupValues[2]
                    .replace(HTML_TAG_REGEX, "")
                    .let(::unescapeHtmlEntities)
                    .trim()
                if (id.isNotEmpty() && rawTitle.isNotEmpty() && seenIds.add(id)) {
                    results.add(DriveFolderFile(id = id, name = rawTitle))
                }
            }
        }
        return results
    }

    fun selectBestUpdateFile(files: List<DriveFolderFile>): DriveFolderFile {
        require(files.isNotEmpty()) { "Update file list must not be empty" }
        val apkFiles = files.filter { it.name.endsWith(".apk", ignoreCase = true) }
        val candidates = if (apkFiles.isNotEmpty()) apkFiles else files
        return candidates.maxWithOrNull { a, b -> compareFileNames(a.name, b.name) } ?: candidates.last()
    }

    fun extractDriveConfirmDownloadUrl(html: String): String? {
        if (html.isBlank()) return null
        val formMatch = DOWNLOAD_FORM_REGEX.find(html) ?: return null
        val actionUrl = unescapeHtmlEntities(formMatch.groupValues[1].trim())
        val formBody = formMatch.groupValues[2]
        val params = mutableListOf<String>()

        HIDDEN_INPUT_REGEX.findAll(formBody).forEach { inputMatch ->
            val tag = inputMatch.value
            val name = NAME_ATTR_REGEX.find(tag)?.groupValues?.getOrNull(1)?.trim()
            val value = VALUE_ATTR_REGEX.find(tag)?.groupValues?.getOrNull(1)?.trim() ?: ""
            if (!name.isNullOrEmpty()) {
                val encName = URLEncoder.encode(unescapeHtmlEntities(name), "UTF-8")
                val encVal = URLEncoder.encode(unescapeHtmlEntities(value), "UTF-8")
                params.add("$encName=$encVal")
            }
        }

        return if (params.isEmpty()) {
            actionUrl
        } else {
            val separator = if ('?' in actionUrl) "&" else "?"
            "$actionUrl$separator${params.joinToString("&")}"
        }
    }

    suspend fun checkDriveFolderForUpdate(folderUrl: String): DriveFolderCheckResult =
        withContext(Dispatchers.IO) {
            val folderId = extractFolderId(folderUrl)
                ?: return@withContext DriveFolderCheckResult.Error("Invalid Google Drive update folder link.")

            val embeddedUrl = "https://drive.google.com/embeddedfolderview?id=$folderId#list"
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(embeddedUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 15_000
                    readTimeout = 15_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", USER_AGENT)
                    setRequestProperty("Accept", "text/html,application/xhtml+xml")
                }

                val code = connection.responseCode
                if (code !in 200..299) {
                    return@withContext DriveFolderCheckResult.Error(
                        "Unable to access update folder (HTTP $code). Check folder sharing permissions or open in browser."
                    )
                }

                val html = connection.inputStream.bufferedReader().use { it.readText() }
                val lowerHtml = html.lowercase()
                if ("accounts.google.com/servicelogin" in lowerHtml && "flip-entries" !in lowerHtml) {
                    return@withContext DriveFolderCheckResult.Error(
                        "Google Drive folder requires sign-in or public link access."
                    )
                }

                val files = parseEmbeddedFolderHtml(html)
                if (files.isEmpty()) {
                    DriveFolderCheckResult.NoUpdateAvailable
                } else {
                    DriveFolderCheckResult.UpdateAvailable(selectBestUpdateFile(files))
                }
            } catch (t: Throwable) {
                DriveFolderCheckResult.Error(
                    t.message?.takeIf { it.isNotBlank() }
                        ?: "Failed to check Google Drive folder for updates."
                )
            } finally {
                connection?.disconnect()
            }
        }

    suspend fun downloadDriveFile(
        context: Context,
        file: DriveFolderFile,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val safeName = sanitizeApkFileName(file.name)
            val destFile = File(updatesDir, safeName)
            val initialUrl = "https://drive.google.com/uc?export=download&id=${file.id}"

            val cookies = mutableListOf<String>()
            var conn = openDownloadConnection(initialUrl, cookies)
            var code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                return@withContext Result.failure(IllegalStateException("Download failed with HTTP $code"))
            }

            val contentType = (conn.contentType ?: "").lowercase()
            if (contentType.contains("text/html")) {
                val html = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val confirmUrl = extractDriveConfirmDownloadUrl(html)
                    ?: "https://drive.usercontent.google.com/download?id=${file.id}&export=download&confirm=t"
                conn = openDownloadConnection(confirmUrl, cookies)
                code = conn.responseCode
                if (code !in 200..299) {
                    conn.disconnect()
                    return@withContext Result.failure(IllegalStateException("Confirmed download failed with HTTP $code"))
                }
                val confirmedType = (conn.contentType ?: "").lowercase()
                if (confirmedType.contains("text/html")) {
                    conn.disconnect()
                    return@withContext Result.failure(
                        IllegalStateException("Google Drive returned a webpage instead of the update APK file.")
                    )
                }
            }

            val totalBytes = conn.contentLengthLong
            var downloadedBytes = 0L
            conn.inputStream.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var read: Int
                    var lastReported = 0L
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        if (downloadedBytes - lastReported >= 64 * 1024 || downloadedBytes == totalBytes) {
                            lastReported = downloadedBytes
                            withContext(Dispatchers.Main) {
                                onProgress(downloadedBytes, totalBytes)
                            }
                        }
                    }
                    output.flush()
                }
            }
            conn.disconnect()
            withContext(Dispatchers.Main) {
                onProgress(downloadedBytes, if (totalBytes > 0L) totalBytes else downloadedBytes)
            }

            if (!destFile.exists() || destFile.length() == 0L) {
                return@withContext Result.failure(IllegalStateException("Downloaded update file is empty."))
            }

            Result.success(destFile)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                context.packageManager.canRequestPackageInstalls()
            } catch (_: Throwable) {
                false
            }
        } else {
            true
        }
    }

    fun launchUnknownSourcesSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Throwable) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Throwable) {
            }
        }
    }

    fun installApkFile(context: Context, apkFile: File): Result<Unit> {
        return try {
            if (!apkFile.exists()) {
                return Result.failure(IllegalStateException("Update file not found on device."))
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun openDownloadConnection(url: String, cookies: MutableList<String>): HttpURLConnection {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 20_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
            if (cookies.isNotEmpty()) {
                setRequestProperty("Cookie", cookies.joinToString("; "))
            }
        }
        conn.headerFields["Set-Cookie"]?.forEach { rawCookie ->
            val pair = rawCookie.substringBefore(';').trim()
            if (pair.isNotEmpty() && pair !in cookies) {
                cookies.add(pair)
            }
        }
        return conn
    }

    private fun compareFileNames(a: String, b: String): Int {
        val verA = VERSION_TOKEN_REGEX.findAll(a).lastOrNull()?.value
        val verB = VERSION_TOKEN_REGEX.findAll(b).lastOrNull()?.value
        if (verA != null && verB != null) {
            val partsA = verA.split('.').mapNotNull { it.toIntOrNull() }
            val partsB = verB.split('.').mapNotNull { it.toIntOrNull() }
            val maxLen = maxOf(partsA.size, partsB.size)
            for (i in 0 until maxLen) {
                val pA = partsA.getOrElse(i) { 0 }
                val pB = partsB.getOrElse(i) { 0 }
                if (pA != pB) return pA.compareTo(pB)
            }
        }
        return a.compareTo(b, ignoreCase = true)
    }

    private fun sanitizeApkFileName(name: String): String {
        val cleaned = name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return if (cleaned.endsWith(".apk", ignoreCase = true)) cleaned else "$cleaned.apk"
    }

    private fun unescapeHtmlEntities(input: String): String {
        return input
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
    }
}
