package com.example.util

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.provider.MediaStore
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder
import java.util.concurrent.Executors

/**
 * Defines the target subfolder inside `Downloads/WEBTUBE/` for each web source:
 * - SnapYT Web downloads -> `Downloads/WEBTUBE/SnapYT/`
 * - YouTube Studio Web downloads -> `Downloads/WEBTUBE/YTStudio/`
 * - YouTube Mobile Web downloads -> `Downloads/WEBTUBE/YouTube/`
 */
enum class DownloadSource(
    val subfolder: String,
    val displayLabel: String
) {
    SNAP_YT(
        subfolder = "SnapYT",
        displayLabel = "SnapYT"
    ),
    YT_STUDIO(
        subfolder = "YTStudio",
        displayLabel = "YTStudio"
    ),
    YOUTUBE_MOBILE(
        subfolder = "YouTube",
        displayLabel = "YouTube"
    ),
    ANIMESALT(
        subfolder = "AnimeSalt",
        displayLabel = "AnimeSalt"
    ),
    GAMESNACKS(
        subfolder = "GameSnacks",
        displayLabel = "GameSnacks"
    );

    val relativeSubfolderPath: String
        get() = "${WebDownloadHelper.ROOT_DOWNLOAD_FOLDER}/$subfolder"

    val displayFolderPath: String
        get() = "Downloads/$relativeSubfolderPath"
}

object WebDownloadHelper {
    const val ROOT_DOWNLOAD_FOLDER = "WEBTUBE"
    const val JS_BRIDGE_NAME = "WebTubeDownloadBridge"

    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private val DIRECT_DOWNLOAD_EXTENSIONS = listOf(
        ".mp4", ".mp3", ".m4a", ".webm", ".mkv", ".3gp", ".flv",
        ".wav", ".aac", ".ogg", ".flac", ".opus",
        ".csv", ".tsv", ".xlsx", ".zip", ".pdf", ".srt", ".vtt"
    )

    private val BLOCKED_POPUP_AD_HOSTS = listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.",
        "s0.2mdn.net",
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

    fun isBlockedAdHost(host: String): Boolean {
        val lower = host.lowercase()
        return BLOCKED_POPUP_AD_HOSTS.any { lower.contains(it) }
    }

    /**
     * Checks if a URL is a direct media/file download endpoint from SnapYT, googlevideo,
     * or YouTube Studio (such as video downloads, Audio Library tracks, or CSV exports).
     */
    fun isDirectDownloadOrStreamUrl(url: String): Boolean {
        if (url.isBlank()) return false
        val lower = url.lowercase()
        if (lower.startsWith("blob:") || lower.startsWith("data:")) {
            // Do not treat data:text/html iframe embeds as file downloads
            return !lower.startsWith("data:text/html")
        }
        val uri = try {
            Uri.parse(url)
        } catch (_: Throwable) {
            return false
        }
        val host = uri.host?.lowercase().orEmpty()
        val path = uri.path?.lowercase().orEmpty()
        val query = uri.query?.lowercase().orEmpty()

        // Direct googlevideo or CDN media streams triggered by SnapYT or YT Studio
        if (host.contains("googlevideo.com") && path.contains("videoplayback")) {
            return true
        }
        // YouTube Studio direct video & audio library download endpoints
        if (host.contains("youtube.com") && (
                path.contains("/download_my_video") ||
                    path.contains("/audiolibrary/download") ||
                    query.contains("action_download=1")
                )
        ) {
            return true
        }
        // Explicit download query markers used by SnapYT and converter backends
        if (query.contains("force_download=") ||
            query.contains("download=1") ||
            query.contains("disposition=attachment") ||
            query.contains("response-content-disposition=attachment")
        ) {
            return true
        }
        // Direct file extensions in path
        if (DIRECT_DOWNLOAD_EXTENSIONS.any { ext -> path.endsWith(ext) }) {
            return true
        }
        return false
    }

    /**
     * Sanitizes a filename and ensures it has an appropriate extension.
     */
    fun sanitizeFileName(
        rawFileName: String?,
        url: String?,
        contentDisposition: String?,
        mimeType: String?,
        source: DownloadSource
    ): String {
        val guessed = when {
            !rawFileName.isNullOrBlank() -> rawFileName
            !url.isNullOrBlank() -> URLUtil.guessFileName(url, contentDisposition, mimeType)
            else -> "${source.subfolder.lowercase()}_${System.currentTimeMillis()}"
        }
        var cleaned = guessed
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .trim()
            .trim('.')

        if (cleaned.isBlank() || cleaned.equals("downloadfile", ignoreCase = true) || cleaned.equals("videoplayback", ignoreCase = true)) {
            cleaned = "${source.subfolder.lowercase()}_${System.currentTimeMillis()}"
        }

        val resolvedMime = resolveMimeType(cleaned, mimeType, url)
        val hasExtension = cleaned.substringAfterLast('.', "").length in 2..5
        if (!hasExtension) {
            val ext = extensionForMimeType(resolvedMime, url)
            cleaned = "$cleaned.$ext"
        }
        return cleaned
    }

    private fun resolveMimeType(fileName: String, mimeType: String?, url: String?): String {
        if (!mimeType.isNullOrBlank() && mimeType != "application/octet-stream" && mimeType != "*/*") {
            return mimeType.substringBefore(';').trim()
        }
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext.isNotBlank()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let { return it }
        }
        val lowerUrl = url?.lowercase().orEmpty()
        return when {
            lowerUrl.contains("mime=audio") || lowerUrl.endsWith(".mp3") -> "audio/mpeg"
            lowerUrl.contains("mime=video") || lowerUrl.contains("videoplayback") || lowerUrl.endsWith(".mp4") -> "video/mp4"
            lowerUrl.contains(".csv") -> "text/csv"
            else -> mimeType?.substringBefore(';')?.trim()?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
        }
    }

    private fun extensionForMimeType(mimeType: String, url: String?): String {
        val lowerMime = mimeType.lowercase()
        val lowerUrl = url?.lowercase().orEmpty()
        return when {
            lowerMime.contains("video/mp4") || lowerUrl.contains("mime=video%2fmp4") || lowerUrl.contains("mime=video/mp4") -> "mp4"
            lowerMime.contains("video/webm") -> "webm"
            lowerMime.contains("audio/mpeg") || lowerMime.contains("audio/mp3") -> "mp3"
            lowerMime.contains("audio/mp4") || lowerMime.contains("audio/x-m4a") -> "m4a"
            lowerMime.contains("text/csv") -> "csv"
            lowerMime.contains("application/json") -> "json"
            lowerMime.contains("application/pdf") -> "pdf"
            lowerMime.contains("application/zip") -> "zip"
            else -> MimeTypeMap.getSingleton().getExtensionFromMimeType(lowerMime) ?: "mp4"
        }
    }

    /**
     * Attaches the JavaScript download bridge and configures `setDownloadListener` on a WebView
     * so all HTTP/HTTPS, `blob:`, and `data:` downloads are saved to `Downloads/WEBTUBE/<Subfolder>/`.
     */
    @SuppressLint("JavascriptInterface")
    fun attachDownloadSupport(
        webView: WebView,
        source: DownloadSource,
        onStatusMessage: (String) -> Unit
    ) {
        val appContext = webView.context.applicationContext
        webView.addJavascriptInterface(
            JsDownloadBridge(
                context = appContext,
                source = source,
                onStatusMessage = { msg ->
                    mainHandler.post { onStatusMessage(msg) }
                }
            ),
            JS_BRIDGE_NAME
        )

        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            handleWebViewDownload(
                webView = webView,
                url = url,
                userAgent = userAgent,
                contentDisposition = contentDisposition,
                mimeType = mimeType,
                source = source,
                onStatusMessage = onStatusMessage
            )
        }
    }

    /**
     * Handles a download URL from `setDownloadListener`, `shouldOverrideUrlLoading`, or `onCreateWindow`.
     */
    fun handleWebViewDownload(
        webView: WebView,
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?,
        source: DownloadSource,
        suggestedFileName: String? = null,
        onStatusMessage: (String) -> Unit
    ) {
        val trimmedUrl = url.trim()
        if (trimmedUrl.isBlank()) return

        val context = webView.context.applicationContext
        val pageUrl = webView.url
        val effectiveUa = userAgent?.takeIf { it.isNotBlank() }
            ?: webView.settings.userAgentString

        when {
            trimmedUrl.startsWith("blob:", ignoreCase = true) -> {
                val fallbackName = sanitizeFileName(
                    rawFileName = suggestedFileName,
                    url = trimmedUrl,
                    contentDisposition = contentDisposition,
                    mimeType = mimeType,
                    source = source
                )
                fetchBlobAndDownload(
                    webView = webView,
                    blobUrl = trimmedUrl,
                    fileName = fallbackName,
                    mimeType = mimeType.orEmpty()
                )
            }

            trimmedUrl.startsWith("data:", ignoreCase = true) -> {
                val fallbackName = sanitizeFileName(
                    rawFileName = suggestedFileName,
                    url = null,
                    contentDisposition = contentDisposition,
                    mimeType = mimeType,
                    source = source
                )
                ioExecutor.execute {
                    val savedName = saveDataUrlToSubfolder(
                        context = context,
                        dataUrl = trimmedUrl,
                        rawFileName = fallbackName,
                        fallbackMimeType = mimeType,
                        source = source
                    )
                    mainHandler.post {
                        if (savedName != null) {
                            onStatusMessage("Saved to ${source.displayFolderPath}/$savedName")
                        } else {
                            onStatusMessage("Download failed in ${source.displayFolderPath}")
                        }
                    }
                }
            }

            trimmedUrl.startsWith("http://", ignoreCase = true) ||
                trimmedUrl.startsWith("https://", ignoreCase = true) -> {
                val fileName = sanitizeFileName(
                    rawFileName = suggestedFileName,
                    url = trimmedUrl,
                    contentDisposition = contentDisposition,
                    mimeType = mimeType,
                    source = source
                )
                val resolvedMime = resolveMimeType(fileName, mimeType, trimmedUrl)
                enqueueHttpDownloadToSubfolder(
                    context = context,
                    url = trimmedUrl,
                    pageUrl = pageUrl,
                    userAgent = effectiveUa,
                    fileName = fileName,
                    mimeType = resolvedMime,
                    source = source,
                    onStatusMessage = onStatusMessage
                )
            }
        }
    }

    private fun enqueueHttpDownloadToSubfolder(
        context: Context,
        url: String,
        pageUrl: String?,
        userAgent: String?,
        fileName: String,
        mimeType: String,
        source: DownloadSource,
        onStatusMessage: (String) -> Unit
    ) {
        try {
            // Ensure target subfolder exists in public Downloads directory when accessible
            try {
                val publicDownloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                File(publicDownloads, source.relativeSubfolderPath).mkdirs()
            } catch (_: Throwable) {
            }

            val subPath = "${source.relativeSubfolderPath}/$fileName"
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setTitle(fileName)
                setDescription("Saving to ${source.displayFolderPath}")
                setMimeType(mimeType)
                if (!userAgent.isNullOrBlank()) {
                    addRequestHeader("User-Agent", userAgent)
                }
                if (!pageUrl.isNullOrBlank() && (pageUrl.startsWith("http://") || pageUrl.startsWith("https://"))) {
                    addRequestHeader("Referer", pageUrl)
                }
                try {
                    val cookieManager = CookieManager.getInstance()
                    val targetCookie = cookieManager.getCookie(url)
                    val pageCookie = if (!pageUrl.isNullOrBlank()) cookieManager.getCookie(pageUrl) else null
                    val combinedCookie = when {
                        !targetCookie.isNullOrBlank() && !pageCookie.isNullOrBlank() && targetCookie != pageCookie ->
                            "$targetCookie; $pageCookie"
                        !targetCookie.isNullOrBlank() -> targetCookie
                        !pageCookie.isNullOrBlank() -> pageCookie
                        else -> null
                    }
                    if (!combinedCookie.isNullOrBlank()) {
                        addRequestHeader("Cookie", combinedCookie)
                    }
                } catch (_: Throwable) {
                }

                @Suppress("DEPRECATION")
                allowScanningByMediaScanner()
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
                setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                )
                setDestinationInExternalPublicDir(
                    Environment.DIRECTORY_DOWNLOADS,
                    subPath
                )
            }

            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            if (dm != null) {
                dm.enqueue(request)
                mainHandler.post {
                    onStatusMessage("Downloading to ${source.displayFolderPath}/$fileName")
                }
            } else {
                mainHandler.post {
                    onStatusMessage("Download Manager unavailable")
                }
            }
        } catch (e: Throwable) {
            mainHandler.post {
                onStatusMessage("Unable to start download to ${source.displayFolderPath}")
            }
        }
    }

    private fun fetchBlobAndDownload(
        webView: WebView,
        blobUrl: String,
        fileName: String,
        mimeType: String
    ) {
        val escapedBlobUrl = JSONObject.quote(blobUrl)
        val escapedFileName = JSONObject.quote(fileName)
        val escapedMime = JSONObject.quote(mimeType)
        val js = """
            (function() {
                try {
                    fetch($escapedBlobUrl)
                        .then(function(response) { return response.blob(); })
                        .then(function(blob) {
                            var reader = new FileReader();
                            reader.onloadend = function() {
                                if (reader.result && window.$JS_BRIDGE_NAME) {
                                    window.$JS_BRIDGE_NAME.saveDataUrl(
                                        reader.result,
                                        $escapedFileName,
                                        blob.type || $escapedMime
                                    );
                                }
                            };
                            reader.readAsDataURL(blob);
                        })
                        .catch(function(err) {});
                } catch (e) {}
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    /**
     * Injects a DOM listener that intercepts `<a download>` clicks (especially `blob:` and `data:` links
     * in YouTube Studio CSV exports and SnapYT downloads) so they always save into the portal's subfolder.
     */
    fun injectDomDownloadInterceptor(webView: WebView) {
        val js = """
            (function() {
                try {
                    if (window.__webtubeDownloadHookInstalled) return;
                    window.__webtubeDownloadHookInstalled = true;

                    document.addEventListener('click', function(e) {
                        var el = e.target;
                        while (el && el.tagName !== 'A') {
                            el = el.parentElement;
                        }
                        if (!el || !el.href) return;
                        var href = el.href;
                        var downloadAttr = el.getAttribute('download');
                        if (href.indexOf('blob:') === 0) {
                            e.preventDefault();
                            var suggestedName = downloadAttr || 'download';
                            fetch(href)
                                .then(function(r) { return r.blob(); })
                                .then(function(blob) {
                                    var reader = new FileReader();
                                    reader.onloadend = function() {
                                        if (reader.result && window.$JS_BRIDGE_NAME) {
                                            window.$JS_BRIDGE_NAME.saveDataUrl(
                                                reader.result,
                                                suggestedName,
                                                blob.type || ''
                                            );
                                        }
                                    };
                                    reader.readAsDataURL(blob);
                                });
                        } else if (href.indexOf('data:') === 0 && downloadAttr !== null) {
                            e.preventDefault();
                            if (window.$JS_BRIDGE_NAME) {
                                window.$JS_BRIDGE_NAME.saveDataUrl(
                                    href,
                                    downloadAttr || 'download',
                                    ''
                                );
                            }
                        } else if (downloadAttr !== null && (href.indexOf('http://') === 0 || href.indexOf('https://') === 0)) {
                            if (window.$JS_BRIDGE_NAME) {
                                e.preventDefault();
                                window.$JS_BRIDGE_NAME.downloadHttpUrl(
                                    href,
                                    downloadAttr || '',
                                    ''
                                );
                            }
                        }
                    }, true);
                } catch (e) {}
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    /**
     * Handles `WebChromeClient.onCreateWindow` (triggered by `window.open` or `target="_blank"` download buttons
     * on `snapyt.app` and `studio.youtube.com`) so popup download links are routed to the right subfolder
     * without leaving the current page or opening ad popups.
     */
    @SuppressLint("SetJavaScriptEnabled")
    fun handleCreateWindowForDownload(
        parentWebView: WebView,
        resultMsg: Message?,
        source: DownloadSource,
        onStatusMessage: (String) -> Unit,
        onNavigateNormalUrl: ((String) -> Unit)? = null
    ): Boolean {
        val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
        val popupWebView = WebView(parentWebView.context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.userAgentString = parentWebView.settings.userAgentString

            setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                handleWebViewDownload(
                    webView = parentWebView,
                    url = url,
                    userAgent = userAgent,
                    contentDisposition = contentDisposition,
                    mimeType = mimeType,
                    source = source,
                    onStatusMessage = onStatusMessage
                )
                try {
                    destroy()
                } catch (_: Throwable) {
                }
            }

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val uri = request?.url ?: return true
                    val urlStr = uri.toString()
                    val host = uri.host?.lowercase().orEmpty()

                    if (isBlockedAdHost(host)) {
                        try {
                            view?.destroy()
                        } catch (_: Throwable) {
                        }
                        return true
                    }

                    if (isDirectDownloadOrStreamUrl(urlStr)) {
                        handleWebViewDownload(
                            webView = parentWebView,
                            url = urlStr,
                            userAgent = parentWebView.settings.userAgentString,
                            contentDisposition = null,
                            mimeType = null,
                            source = source,
                            onStatusMessage = onStatusMessage
                        )
                        try {
                            view?.destroy()
                        } catch (_: Throwable) {
                        }
                        return true
                    }

                    if (uri.scheme == "http" || uri.scheme == "https") {
                        // Let popupWebView follow HTTP redirects to see if it resolves to a Content-Disposition download
                        if (source == DownloadSource.YT_STUDIO || source == DownloadSource.SNAP_YT) {
                            return false
                        }
                        onNavigateNormalUrl?.invoke(urlStr)
                        try {
                            view?.destroy()
                        } catch (_: Throwable) {
                        }
                        return true
                    }
                    return true
                }
            }
        }
        transport.webView = popupWebView
        resultMsg.sendToTarget()
        return true
    }

    /**
     * Decodes a `data:` URI (Base64 or URL-encoded) and saves it into `Downloads/WEBTUBE/<Subfolder>/`.
     */
    fun saveDataUrlToSubfolder(
        context: Context,
        dataUrl: String,
        rawFileName: String?,
        fallbackMimeType: String?,
        source: DownloadSource
    ): String? {
        return try {
            val commaIndex = dataUrl.indexOf(',')
            if (commaIndex == -1) return null
            val header = dataUrl.substring(5, commaIndex) // after "data:"
            val payload = dataUrl.substring(commaIndex + 1)
            val isBase64 = header.contains(";base64", ignoreCase = true)
            val headerMime = header.substringBefore(';').takeIf { it.isNotBlank() }
                ?: fallbackMimeType?.takeIf { it.isNotBlank() }
                ?: "application/octet-stream"

            val bytes: ByteArray = if (isBase64) {
                Base64.decode(payload, Base64.DEFAULT)
            } else {
                URLDecoder.decode(payload, "UTF-8").toByteArray(Charsets.UTF_8)
            }

            val fileName = sanitizeFileName(
                rawFileName = rawFileName,
                url = null,
                contentDisposition = null,
                mimeType = headerMime,
                source = source
            )
            saveBytesToSubfolder(
                context = context,
                bytes = bytes,
                fileName = fileName,
                mimeType = headerMime,
                source = source
            )
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Writes raw bytes into `Downloads/WEBTUBE/<Subfolder>/<fileName>` using `MediaStore.Downloads`
     * on Android 10+ (API 29+) and `Environment.DIRECTORY_DOWNLOADS` on Android 7.0–9.0 (API 24–28).
     */
    fun saveBytesToSubfolder(
        context: Context,
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
        source: DownloadSource
    ): String? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/${source.relativeSubfolderPath}"
                val contentValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                    ?: return null
                resolver.openOutputStream(itemUri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                }
                val completeValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(itemUri, completeValues, null, null)
                fileName
            } else {
                val baseDir = try {
                    val pub = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                    val dir = File(pub, source.relativeSubfolderPath)
                    if (dir.exists() || dir.mkdirs()) dir else null
                } catch (_: Throwable) {
                    null
                } ?: File(
                    context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                    source.relativeSubfolderPath
                ).apply { mkdirs() }

                val targetFile = File(baseDir, fileName)
                FileOutputStream(targetFile).use { out ->
                    out.write(bytes)
                    out.flush()
                }
                fileName
            }
        } catch (_: Throwable) {
            null
        }
    }

    private class JsDownloadBridge(
        private val context: Context,
        private val source: DownloadSource,
        private val onStatusMessage: (String) -> Unit
    ) {
        @JavascriptInterface
        fun saveDataUrl(dataUrl: String?, suggestedFileName: String?, mimeType: String?) {
            if (dataUrl.isNullOrBlank()) return
            ioExecutor.execute {
                val savedName = saveDataUrlToSubfolder(
                    context = context,
                    dataUrl = dataUrl,
                    rawFileName = suggestedFileName,
                    fallbackMimeType = mimeType,
                    source = source
                )
                if (savedName != null) {
                    onStatusMessage("Saved to ${source.displayFolderPath}/$savedName")
                } else {
                    onStatusMessage("Unable to save file to ${source.displayFolderPath}")
                }
            }
        }

        @JavascriptInterface
        fun downloadHttpUrl(url: String?, suggestedFileName: String?, mimeType: String?) {
            if (url.isNullOrBlank()) return
            val fileName = sanitizeFileName(
                rawFileName = suggestedFileName,
                url = url,
                contentDisposition = null,
                mimeType = mimeType,
                source = source
            )
            val resolvedMime = resolveMimeType(fileName, mimeType, url)
            enqueueHttpDownloadToSubfolder(
                context = context,
                url = url,
                pageUrl = null,
                userAgent = null,
                fileName = fileName,
                mimeType = resolvedMime,
                source = source,
                onStatusMessage = onStatusMessage
            )
        }
    }
}
