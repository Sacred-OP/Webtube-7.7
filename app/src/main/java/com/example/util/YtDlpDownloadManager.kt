package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.example.model.DownloadQualityPreset
import com.example.model.DownloadQueueItem
import com.example.model.DownloadStatus
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID

/**
 * On-device yt-dlp + FFmpeg download manager powered by youtubedl-android.
 * Exports completed files into `Downloads/WEBTUBE/YouTube/`.
 */
object YtDlpDownloadManager {

    private const val DOWNLOAD_SUBFOLDER = "WEBTUBE/YouTube"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initMutex = Mutex()

    @Volatile
    private var initialized = false

    private val _queue = MutableStateFlow<List<DownloadQueueItem>>(emptyList())
    val queue: StateFlow<List<DownloadQueueItem>> = _queue.asStateFlow()

    private val _isUpdatingEngine = MutableStateFlow(false)
    val isUpdatingEngine: StateFlow<Boolean> = _isUpdatingEngine.asStateFlow()

    private val _engineStatus = MutableStateFlow("Ready (yt-dlp + FFmpeg)")
    val engineStatus: StateFlow<String> = _engineStatus.asStateFlow()

    fun buildRequestForPreset(
        url: String,
        outputDir: File,
        preset: DownloadQualityPreset,
        customFormat: String = ""
    ): YoutubeDLRequest {
        val request = YoutubeDLRequest(url)
        request.addOption("--no-playlist")
        request.addOption("--newline")
        request.addOption("--restrict-filenames")
        request.addOption("-o", File(outputDir, "%(title).90s.%(ext)s").absolutePath)

        val resolvedFormat = if (preset == DownloadQualityPreset.CUSTOM && customFormat.isNotBlank()) {
            customFormat.trim()
        } else {
            preset.formatSelector
        }
        request.addOption("-f", resolvedFormat)

        if (preset.isAudioOnly && !preset.audioFormat.isNullOrBlank()) {
            request.addOption("-x")
            request.addOption("--audio-format", preset.audioFormat)
            request.addOption("--audio-quality", "0")
            request.addOption("--embed-metadata")
            request.addOption("--embed-thumbnail")
        } else if (!preset.isAudioOnly && preset != DownloadQualityPreset.CUSTOM) {
            request.addOption("--merge-output-format", "mp4")
        }
        return request
    }

    private suspend fun ensureInitialized(context: Context): Result<Unit> = initMutex.withLock {
        if (initialized) return Result.success(Unit)
        return try {
            val appCtx = context.applicationContext
            _engineStatus.value = "Initializing yt-dlp & FFmpeg…"
            YoutubeDL.getInstance().init(appCtx)
            FFmpeg.getInstance().init(appCtx)
            initialized = true
            _engineStatus.value = "Ready (yt-dlp + FFmpeg)"
            Result.success(Unit)
        } catch (t: Throwable) {
            val msg = t.message?.takeIf { it.isNotBlank() } ?: "Failed to initialize yt-dlp engine"
            _engineStatus.value = msg
            Result.failure(t)
        }
    }

    fun enqueueDownload(
        context: Context,
        url: String,
        title: String,
        preset: DownloadQualityPreset,
        customFormat: String = "",
        onStatus: (String) -> Unit = {}
    ): DownloadQueueItem {
        val cleanUrl = url.trim()
        val item = DownloadQueueItem(
            id = UUID.randomUUID().toString(),
            url = cleanUrl,
            title = title.ifBlank { "YouTube Media" },
            preset = preset,
            customFormat = customFormat.trim(),
            status = DownloadStatus.QUEUED,
            statusText = "Queued"
        )
        _queue.update { listOf(item) + it }
        onStatus("Queued: ${preset.label}")
        startDownloadTask(context.applicationContext, item, onStatus)
        return item
    }

    fun retryDownload(
        context: Context,
        itemId: String,
        onStatus: (String) -> Unit = {}
    ) {
        val target = _queue.value.firstOrNull { it.id == itemId } ?: return
        val reset = target.copy(
            status = DownloadStatus.QUEUED,
            progressPercent = 0f,
            etaText = "",
            statusText = "Retrying…",
            errorMessage = null
        )
        updateItem(reset)
        startDownloadTask(context.applicationContext, reset, onStatus)
    }

    fun cancelDownload(itemId: String) {
        try {
            YoutubeDL.getInstance().destroyProcessById(itemId)
        } catch (_: Throwable) {
        }
        _queue.update { list ->
            list.map { item ->
                if (item.id == itemId &&
                    (item.status == DownloadStatus.RUNNING || item.status == DownloadStatus.QUEUED)
                ) {
                    item.copy(status = DownloadStatus.CANCELLED, statusText = "Cancelled")
                } else {
                    item
                }
            }
        }
    }

    fun removeItem(itemId: String) {
        cancelDownload(itemId)
        _queue.update { list -> list.filterNot { it.id == itemId } }
    }

    fun clearFinished() {
        _queue.update { list ->
            list.filter { it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.QUEUED }
        }
    }

    fun updateYoutubeDl(context: Context, onStatus: (String) -> Unit = {}) {
        if (_isUpdatingEngine.value) return
        scope.launch {
            _isUpdatingEngine.value = true
            _engineStatus.value = "Updating yt-dlp…"
            val initResult = ensureInitialized(context.applicationContext)
            if (initResult.isFailure) {
                _isUpdatingEngine.value = false
                val msg = initResult.exceptionOrNull()?.message ?: "Engine init failed"
                onStatus(msg)
                return@launch
            }
            try {
                val status = YoutubeDL.getInstance().updateYoutubeDL(
                    context.applicationContext,
                    YoutubeDL.UpdateChannel.STABLE
                )
                val message = when (status) {
                    YoutubeDL.UpdateStatus.DONE -> "yt-dlp updated to latest stable"
                    YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "yt-dlp is already up to date"
                    else -> "yt-dlp update check complete"
                }
                _engineStatus.value = message
                onStatus(message)
            } catch (t: Throwable) {
                val msg = t.message?.takeIf { it.isNotBlank() } ?: "yt-dlp update failed"
                _engineStatus.value = msg
                onStatus(msg)
            } finally {
                _isUpdatingEngine.value = false
            }
        }
    }

    private fun startDownloadTask(
        appContext: Context,
        initialItem: DownloadQueueItem,
        onStatus: (String) -> Unit
    ) {
        scope.launch {
            updateItem(initialItem.copy(status = DownloadStatus.RUNNING, statusText = "Preparing engine…"))
            val initRes = ensureInitialized(appContext)
            if (initRes.isFailure) {
                val err = initRes.exceptionOrNull()?.message ?: "yt-dlp engine init failed"
                updateItem(
                    initialItem.copy(
                        status = DownloadStatus.FAILED,
                        statusText = "Engine error",
                        errorMessage = err
                    )
                )
                onStatus(err)
                return@launch
            }

            val workDir = File(appContext.cacheDir, "ytdlp_work/${initialItem.id}").apply {
                mkdirs()
            }
            try {
                val request = buildRequestForPreset(
                    url = initialItem.url,
                    outputDir = workDir,
                    preset = initialItem.preset,
                    customFormat = initialItem.customFormat
                )
                YoutubeDL.getInstance().execute(request, initialItem.id) { progress, etaInSeconds, line ->
                    val current = _queue.value.firstOrNull { it.id == initialItem.id }
                    if (current?.status == DownloadStatus.CANCELLED) return@execute
                    val clamped = progress.coerceIn(0f, 100f)
                    val etaStr = if (etaInSeconds > 0L) "${etaInSeconds}s ETA" else ""
                    val cleanLine = line?.trim()?.take(60).orEmpty()
                    updateItem(
                        (current ?: initialItem).copy(
                            status = DownloadStatus.RUNNING,
                            progressPercent = clamped,
                            etaText = etaStr,
                            statusText = if (clamped > 0f) {
                                String.format("%.0f%% %s", clamped, etaStr).trim()
                            } else {
                                cleanLine.ifBlank { "Downloading…" }
                            }
                        )
                    )
                }

                val currentAfter = _queue.value.firstOrNull { it.id == initialItem.id }
                if (currentAfter?.status == DownloadStatus.CANCELLED) {
                    workDir.deleteRecursively()
                    return@launch
                }

                val downloadedFile = workDir.listFiles()
                    ?.filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") }
                    ?.maxByOrNull { it.lastModified() }

                if (downloadedFile == null || !downloadedFile.exists()) {
                    throw IllegalStateException("No output file produced by yt-dlp.")
                }

                val exported = exportToPublicDownloads(appContext, downloadedFile)
                updateItem(
                    (currentAfter ?: initialItem).copy(
                        status = DownloadStatus.COMPLETED,
                        progressPercent = 100f,
                        etaText = "",
                        statusText = "Saved",
                        fileName = downloadedFile.name,
                        outputUriOrPath = exported,
                        displayLocation = "Downloads/$DOWNLOAD_SUBFOLDER/${downloadedFile.name}"
                    )
                )
                onStatus("Saved ${downloadedFile.name}")
            } catch (t: Throwable) {
                val current = _queue.value.firstOrNull { it.id == initialItem.id }
                if (current?.status != DownloadStatus.CANCELLED) {
                    val errMsg = t.message?.lineSequence()?.lastOrNull { it.isNotBlank() }?.take(140)
                        ?: "Download failed"
                    updateItem(
                        (current ?: initialItem).copy(
                            status = DownloadStatus.FAILED,
                            statusText = "Failed",
                            errorMessage = errMsg
                        )
                    )
                    onStatus("Download failed: $errMsg")
                }
            } finally {
                try {
                    workDir.deleteRecursively()
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun exportToPublicDownloads(context: Context, sourceFile: File): String {
        val ext = sourceFile.extension.lowercase()
        val mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: if (ext in listOf("opus", "mp3", "m4a", "ogg")) "audio/*" else "video/*"

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, sourceFile.name)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$DOWNLOAD_SUBFOLDER")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("MediaStore insert failed")
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            }
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
            uri.toString()
        } else {
            val baseDir = try {
                val pub = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                File(pub, DOWNLOAD_SUBFOLDER).apply { mkdirs() }
            } catch (_: Throwable) {
                File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), DOWNLOAD_SUBFOLDER)
                    .apply { mkdirs() }
            }
            val targetFile = File(baseDir, sourceFile.name)
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(targetFile).use { out ->
                    input.copyTo(out)
                }
            }
            targetFile.absolutePath
        }
    }

    fun openDownloadedFile(context: Context, item: DownloadQueueItem, onStatus: (String) -> Unit) {
        launchFileIntent(context, item, Intent.ACTION_VIEW, onStatus)
    }

    fun shareDownloadedFile(context: Context, item: DownloadQueueItem, onStatus: (String) -> Unit) {
        launchFileIntent(context, item, Intent.ACTION_SEND, onStatus)
    }

    private fun launchFileIntent(
        context: Context,
        item: DownloadQueueItem,
        action: String,
        onStatus: (String) -> Unit
    ) {
        try {
            val uri = resolveShareableUri(context, item) ?: run {
                onStatus("File not accessible")
                return
            }
            val ext = item.fileName.substringAfterLast('.', "").lowercase()
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
            val intent = if (action == Intent.ACTION_SEND) {
                Intent(Intent.ACTION_SEND).apply {
                    type = mime
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } else {
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, mime)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            val chooser = Intent.createChooser(intent, item.fileName).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (_: Throwable) {
            onStatus("No app found to handle ${item.fileName}")
        }
    }

    private fun resolveShareableUri(context: Context, item: DownloadQueueItem): Uri? {
        val raw = item.outputUriOrPath
        if (raw.isBlank()) return null
        if (raw.startsWith("content://")) {
            return Uri.parse(raw)
        }
        val file = File(raw)
        if (!file.exists()) return null
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    private fun updateItem(updated: DownloadQueueItem) {
        _queue.update { list ->
            list.map { if (it.id == updated.id) updated else it }
        }
    }
}
