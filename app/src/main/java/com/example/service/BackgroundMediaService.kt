package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.KeyEvent
import androidx.annotation.DrawableRes
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class MediaCommandEvent(
    val action: String,
    val timestamp: Long = System.nanoTime()
)

/**
 * Keeps the CPU and WebView media pipeline active when the device screen is turned off
 * or the app is in the background on Android 7.0+ (API 24+), hosts an active [MediaSession]
 * with audio focus, cover artwork, duration/position, and hardware media button handling
 * for Bluetooth earpieces, wired earphone buttons, and the notification shade media player.
 */
class BackgroundMediaService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var mediaSession: MediaSession? = null
    private var noisyReceiverRegistered: Boolean = false

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && currentIsPlaying) {
                currentIsPlaying = false
                syncSessionPlaybackAndMetadata()
                refreshNotification(this@BackgroundMediaService)
                dispatchMediaAction(ACTION_PAUSE)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        acquireLocks()
        ensureMediaSession()
        registerNoisyReceiver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_STOP) {
            lastSyncedEnabled = false
            releaseMediaSession()
            releaseLocks()
            try {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            } catch (_: Throwable) {
            }
            stopSelf()
            return START_NOT_STICKY
        }

        ensureMediaSession()
        intent?.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() }?.let {
            currentTitle = cleanTitle(it)
        }
        if (intent?.hasExtra(EXTRA_IS_PLAYING) == true) {
            currentIsPlaying = intent.getBooleanExtra(EXTRA_IS_PLAYING, currentIsPlaying)
        }

        when (action) {
            ACTION_PLAY -> {
                currentIsPlaying = true
                dispatchMediaAction(ACTION_PLAY)
            }

            ACTION_PAUSE -> {
                currentIsPlaying = false
                dispatchMediaAction(ACTION_PAUSE)
            }

            ACTION_PLAY_PAUSE -> {
                currentIsPlaying = !currentIsPlaying
                dispatchMediaAction(ACTION_PLAY_PAUSE)
            }

            ACTION_PREVIOUS -> {
                currentIsPlaying = true
                dispatchMediaAction(ACTION_PREVIOUS)
            }

            ACTION_NEXT -> {
                currentIsPlaying = true
                dispatchMediaAction(ACTION_NEXT)
            }

            ACTION_FAST_FORWARD -> {
                dispatchMediaAction(ACTION_FAST_FORWARD)
            }

            ACTION_REWIND -> {
                dispatchMediaAction(ACTION_REWIND)
            }
        }

        syncSessionPlaybackAndMetadata()
        acquireLocks()
        val notification = buildMediaNotification(currentTitle, currentIsPlaying)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Throwable) {
            // Keep the service & MediaSession alive with a regular notification fallback
            // so Bluetooth earbud buttons remain active even if foreground promotion is restricted.
            try {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.notify(NOTIFICATION_ID, notification)
            } catch (_: Throwable) {
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        lastSyncedEnabled = false
        unregisterNoisyReceiver()
        releaseMediaSession()
        releaseLocks()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureMediaSession() {
        if (mediaSession != null) {
            activeMediaSession = mediaSession
            mediaSessionToken = mediaSession?.sessionToken
            return
        }
        try {
            val session = MediaSession(this, MEDIA_SESSION_TAG).apply {
                @Suppress("DEPRECATION")
                setFlags(
                    MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or
                        MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS
                )
                setPlaybackToLocal(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build()
                )

                val sessionActivityIntent = Intent(this@BackgroundMediaService, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val sessionActivityPendingIntent = PendingIntent.getActivity(
                    this@BackgroundMediaService,
                    REQUEST_CODE_SESSION_ACTIVITY,
                    sessionActivityIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                setSessionActivity(sessionActivityPendingIntent)

                val mediaButtonIntent = Intent(Intent.ACTION_MEDIA_BUTTON).apply {
                    component = ComponentName(this@BackgroundMediaService, MediaButtonReceiver::class.java)
                }
                val mediaButtonFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                } else {
                    PendingIntent.FLAG_UPDATE_CURRENT
                }
                val mediaButtonPendingIntent = PendingIntent.getBroadcast(
                    this@BackgroundMediaService,
                    REQUEST_CODE_MEDIA_BUTTON,
                    mediaButtonIntent,
                    mediaButtonFlags
                )
                setMediaButtonReceiver(mediaButtonPendingIntent)

                setCallback(object : MediaSession.Callback() {
                    override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                        val keyEvent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            mediaButtonIntent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            mediaButtonIntent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
                        }
                        if (keyEvent != null && isMediaKeyCode(keyEvent.keyCode)) {
                            if (keyEvent.action == KeyEvent.ACTION_DOWN && keyEvent.repeatCount == 0) {
                                return handleMediaKeyEvent(this@BackgroundMediaService, keyEvent)
                            }
                            return true
                        }
                        return super.onMediaButtonEvent(mediaButtonIntent)
                    }

                    override fun onPlay() {
                        currentIsPlaying = true
                        isUserPausedByControl = false
                        syncSessionPlaybackAndMetadata()
                        refreshNotification(this@BackgroundMediaService)
                        dispatchMediaAction(ACTION_PLAY)
                    }

                    override fun onPause() {
                        currentIsPlaying = false
                        isUserPausedByControl = true
                        syncSessionPlaybackAndMetadata()
                        refreshNotification(this@BackgroundMediaService)
                        dispatchMediaAction(ACTION_PAUSE)
                    }

                    override fun onStop() {
                        currentIsPlaying = false
                        isUserPausedByControl = true
                        syncSessionPlaybackAndMetadata()
                        refreshNotification(this@BackgroundMediaService)
                        dispatchMediaAction(ACTION_PAUSE)
                    }

                    override fun onSkipToNext() {
                        currentIsPlaying = true
                        isUserPausedByControl = false
                        syncSessionPlaybackAndMetadata()
                        refreshNotification(this@BackgroundMediaService)
                        dispatchMediaAction(ACTION_NEXT)
                    }

                    override fun onSkipToPrevious() {
                        currentIsPlaying = true
                        isUserPausedByControl = false
                        syncSessionPlaybackAndMetadata()
                        refreshNotification(this@BackgroundMediaService)
                        dispatchMediaAction(ACTION_PREVIOUS)
                    }

                    override fun onFastForward() {
                        dispatchMediaAction(ACTION_FAST_FORWARD)
                    }

                    override fun onRewind() {
                        dispatchMediaAction(ACTION_REWIND)
                    }

                    override fun onSeekTo(pos: Long) {
                        val safePos = pos.coerceAtLeast(0L)
                        currentPositionMs = safePos
                        syncSessionPlaybackAndMetadata()
                        dispatchSeekPosition(safePos)
                    }
                }, mainHandler)

                isActive = true
            }
            mediaSession = session
            activeMediaSession = session
            mediaSessionToken = session.sessionToken
            _mediaSessionTokenFlow.value = session.sessionToken
            syncSessionPlaybackAndMetadata()
        } catch (_: Throwable) {
        }
    }

    private fun releaseMediaSession() {
        try {
            mediaSession?.isActive = false
            mediaSession?.release()
        } catch (_: Throwable) {
        }
        mediaSession = null
        activeMediaSession = null
        mediaSessionToken = null
        _mediaSessionTokenFlow.value = null
    }


    private fun registerNoisyReceiver() {
        if (noisyReceiverRegistered) return
        try {
            val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            ContextCompat.registerReceiver(
                this,
                becomingNoisyReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            noisyReceiverRegistered = true
        } catch (_: Throwable) {
        }
    }

    private fun unregisterNoisyReceiver() {
        if (!noisyReceiverRegistered) return
        try {
            unregisterReceiver(becomingNoisyReceiver)
        } catch (_: Throwable) {
        }
        noisyReceiverRegistered = false
    }

    private fun acquireLocks() {
        try {
            if (wakeLock?.isHeld != true) {
                val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = powerManager?.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "WEBTUBE::ScreenOffMediaWakeLock"
                )?.apply {
                    setReferenceCounted(false)
                    acquire(4 * 60 * 60 * 1000L)
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun releaseLocks() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
            wakeLock = null
        } catch (_: Throwable) {
        }
    }

    internal fun buildMediaNotification(
        title: String = currentTitle,
        isPlaying: Boolean = currentIsPlaying
    ): Notification {
        return createMediaControlNotification(this, title, isPlaying)
    }

    companion object {
        const val CHANNEL_ID = "webtube_bg_media_channel"
        const val NOTIFICATION_ID = 4021
        private const val MEDIA_SESSION_TAG = "WEBTUBE_MEDIA_SESSION"
        private const val REQUEST_CODE_MEDIA_BUTTON = 4099
        private const val REQUEST_CODE_SESSION_ACTIVITY = 4098
        private const val MAX_COVER_ART_DIMENSION_PX = 512

        const val ACTION_START = "com.example.service.START_BG_MEDIA"
        const val ACTION_STOP = "com.example.service.STOP_BG_MEDIA"
        const val ACTION_UPDATE_STATE = "com.example.service.UPDATE_MEDIA_STATE"
        const val ACTION_PREVIOUS = "com.example.service.MEDIA_PREVIOUS"
        const val ACTION_PLAY_PAUSE = "com.example.service.MEDIA_PLAY_PAUSE"
        const val ACTION_PLAY = "com.example.service.MEDIA_PLAY"
        const val ACTION_PAUSE = "com.example.service.MEDIA_PAUSE"
        const val ACTION_NEXT = "com.example.service.MEDIA_NEXT"
        const val ACTION_FAST_FORWARD = "com.example.service.MEDIA_FAST_FORWARD"
        const val ACTION_REWIND = "com.example.service.MEDIA_REWIND"

        const val EXTRA_TITLE = "extra_media_title"
        const val EXTRA_IS_PLAYING = "extra_is_playing"

        private const val SUPPORTED_MEDIA_ACTIONS: Long =
            PlaybackState.ACTION_PLAY or
                PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_SKIP_TO_NEXT or
                PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                PlaybackState.ACTION_FAST_FORWARD or
                PlaybackState.ACTION_REWIND or
                PlaybackState.ACTION_SEEK_TO or
                PlaybackState.ACTION_STOP

        @Volatile
        var currentTitle: String = "WEBTUBE"

        @Volatile
        var currentArtist: String = "WEBTUBE"

        @Volatile
        var currentIsPlaying: Boolean = true

        @Volatile
        var isUserPausedByControl: Boolean = false

        @Volatile
        var currentPositionMs: Long = PlaybackState.PLAYBACK_POSITION_UNKNOWN

        @Volatile
        var currentDurationMs: Long = -1L

        @Volatile
        var currentArtworkUrl: String? = null
            private set

        @Volatile
        var currentArtworkBitmap: Bitmap? = null
            private set

        @Volatile
        private var fallbackArtworkRes: Int? = null

        @Volatile
        private var activeMediaSession: MediaSession? = null

        @Volatile
        var mediaSessionToken: MediaSession.Token? = null
            private set

        private val _mediaSessionTokenFlow = MutableStateFlow<MediaSession.Token?>(null)
        val mediaSessionTokenFlow: StateFlow<MediaSession.Token?> = _mediaSessionTokenFlow.asStateFlow()

        @Volatile
        private var lastHandledKeyCode: Int = KeyEvent.KEYCODE_UNKNOWN

        @Volatile
        private var lastHandledDownTime: Long = -1L

        @Volatile
        private var lastToggleWallTimeMs: Long = -1L

        private val mainHandler = Handler(Looper.getMainLooper())
        private val artworkScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private var artworkFetchJob: Job? = null

        @Volatile
        private var activeWebViewController: ((String) -> Unit)? = null

        @Volatile
        private var activeSeekController: ((Long) -> Unit)? = null

        private val _mediaCommandFlow = MutableStateFlow<MediaCommandEvent?>(null)
        val mediaCommandFlow: StateFlow<MediaCommandEvent?> = _mediaCommandFlow.asStateFlow()

        fun registerWebViewController(controller: ((String) -> Unit)?) {
            activeWebViewController = controller
        }

        fun registerSeekController(controller: ((Long) -> Unit)?) {
            activeSeekController = controller
        }

        fun hasActiveController(): Boolean = activeWebViewController != null

        fun isMediaKeyCode(keyCode: Int): Boolean {
            return mapKeyCodeToMediaAction(keyCode) != null
        }

        fun mapKeyCodeToMediaAction(keyCode: Int): String? {
            return when (keyCode) {
                KeyEvent.KEYCODE_MEDIA_PLAY -> ACTION_PLAY
                KeyEvent.KEYCODE_MEDIA_PAUSE,
                KeyEvent.KEYCODE_MEDIA_STOP -> ACTION_PAUSE
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                KeyEvent.KEYCODE_HEADSETHOOK -> ACTION_PLAY_PAUSE
                KeyEvent.KEYCODE_MEDIA_NEXT -> ACTION_NEXT
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> ACTION_PREVIOUS
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> ACTION_FAST_FORWARD
                KeyEvent.KEYCODE_MEDIA_REWIND -> ACTION_REWIND
                else -> null
            }
        }

        fun handleMediaKeyEvent(context: Context, keyEvent: KeyEvent): Boolean {
            val mappedAction = mapKeyCodeToMediaAction(keyEvent.keyCode) ?: return false
            // Deduplicate identical physical key events when delivered by both Activity and MediaSession/Receiver
            if (keyEvent.downTime > 0L) {
                if (keyEvent.keyCode == lastHandledKeyCode && keyEvent.downTime == lastHandledDownTime) {
                    return true
                }
                val nowMs = SystemClock.uptimeMillis()
                if (mappedAction == ACTION_PLAY_PAUSE &&
                    lastToggleWallTimeMs >= 0L &&
                    (nowMs - lastToggleWallTimeMs) < 220L
                ) {
                    return true
                }
                lastHandledKeyCode = keyEvent.keyCode
                lastHandledDownTime = keyEvent.downTime
                if (mappedAction == ACTION_PLAY_PAUSE) {
                    lastToggleWallTimeMs = nowMs
                }
            }

            when (mappedAction) {
                ACTION_PLAY -> {
                    currentIsPlaying = true
                    isUserPausedByControl = false
                }
                ACTION_PAUSE -> {
                    currentIsPlaying = false
                    isUserPausedByControl = true
                }
                ACTION_PLAY_PAUSE -> {
                    currentIsPlaying = !currentIsPlaying
                    isUserPausedByControl = !currentIsPlaying
                }
                ACTION_NEXT, ACTION_PREVIOUS -> {
                    currentIsPlaying = true
                    isUserPausedByControl = false
                }
            }
            syncSessionPlaybackAndMetadata()
            refreshNotification(context)
            dispatchMediaAction(mappedAction)
            return true
        }

        fun isSystemAudioPlaying(context: Context): Boolean {
            return try {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                am?.isMusicActive == true
            } catch (_: Throwable) {
                false
            }
        }

        fun dispatchMediaAction(action: String) {
            _mediaCommandFlow.value = MediaCommandEvent(action)
            val controller = activeWebViewController
            if (controller != null) {
                if (Looper.myLooper() == Looper.getMainLooper()) {
                    controller(action)
                } else {
                    mainHandler.post { controller(action) }
                }
            }
        }

        private fun dispatchSeekPosition(positionMs: Long) {
            val controller = activeSeekController ?: return
            if (Looper.myLooper() == Looper.getMainLooper()) {
                controller(positionMs)
            } else {
                mainHandler.post { controller(positionMs) }
            }
        }

        internal fun cleanTitle(rawTitle: String, fallback: String = "WEBTUBE"): String {
            return rawTitle
                .replace(Regex("^\\(\\d+\\)\\s*"), "")
                .replace(Regex("\\s*-\\s*YouTube(?:\\s+Music)?$", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s*[|\\-–]\\s*AnimeSalt(?:\\.cx)?$", RegexOption.IGNORE_CASE), "")
                .trim()
                .ifBlank { fallback }
        }

        fun setFallbackArtwork(context: Context, @DrawableRes drawableRes: Int) {
            if (fallbackArtworkRes == drawableRes && currentArtworkBitmap != null) return
            fallbackArtworkRes = drawableRes
            if (currentArtworkUrl.isNullOrBlank()) {
                val decoded = decodeScaledDrawable(context, drawableRes)
                if (decoded != null) {
                    currentArtworkBitmap = decoded
                    syncSessionPlaybackAndMetadata()
                    refreshNotification(context)
                }
            }
        }

        fun updateArtworkFromUrl(context: Context, artworkUrl: String?) {
            val normalizedUrl = artworkUrl?.trim()?.takeIf {
                it.startsWith("https://", ignoreCase = true) ||
                    it.startsWith("http://", ignoreCase = true)
            } ?: return

            if (normalizedUrl == currentArtworkUrl && currentArtworkBitmap != null) {
                return
            }
            currentArtworkUrl = normalizedUrl
            val appContext = context.applicationContext
            artworkFetchJob?.cancel()
            artworkFetchJob = artworkScope.launch {
                val downloaded = fetchScaledArtworkBitmap(normalizedUrl)
                if (downloaded != null && normalizedUrl == currentArtworkUrl) {
                    mainHandler.post {
                        if (normalizedUrl == currentArtworkUrl) {
                            currentArtworkBitmap = downloaded
                            syncSessionPlaybackAndMetadata()
                            refreshNotification(appContext)
                        }
                    }
                }
            }
        }

        internal fun scaleArtworkBitmap(source: Bitmap): Bitmap {
            val w = source.width
            val h = source.height
            if (w <= 0 || h <= 0) return source
            val maxDim = maxOf(w, h)
            if (maxDim <= MAX_COVER_ART_DIMENSION_PX) return source
            val scale = MAX_COVER_ART_DIMENSION_PX.toFloat() / maxDim.toFloat()
            val targetW = (w * scale).toInt().coerceAtLeast(1)
            val targetH = (h * scale).toInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(source, targetW, targetH, true)
        }

        private fun decodeScaledDrawable(context: Context, @DrawableRes resId: Int): Bitmap? {
            return try {
                val decoded = BitmapFactory.decodeResource(context.resources, resId) ?: return null
                scaleArtworkBitmap(decoded)
            } catch (_: Throwable) {
                null
            }
        }

        private fun fetchScaledArtworkBitmap(url: String): Bitmap? {
            var connection: HttpURLConnection? = null
            return try {
                connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8_000
                    readTimeout = 8_000
                    instanceFollowRedirects = true
                    setRequestProperty(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                    )
                }
                if (connection.responseCode !in 200..299) return null
                val bitmap = connection.inputStream.use { BitmapFactory.decodeStream(it) } ?: return null
                scaleArtworkBitmap(bitmap)
            } catch (_: Throwable) {
                null
            } finally {
                connection?.disconnect()
            }
        }

        internal fun buildPlaybackState(
            isPlaying: Boolean,
            positionMs: Long = currentPositionMs,
            elapsedRealtimeMs: Long = SystemClock.elapsedRealtime()
        ): PlaybackState {
            val state = if (isPlaying) {
                PlaybackState.STATE_PLAYING
            } else {
                PlaybackState.STATE_PAUSED
            }
            return PlaybackState.Builder()
                .setActions(SUPPORTED_MEDIA_ACTIONS)
                .setState(
                    state,
                    positionMs,
                    if (isPlaying) 1.0f else 0.0f,
                    elapsedRealtimeMs
                )
                .build()
        }

        private fun syncSessionPlaybackAndMetadata() {
            val session = activeMediaSession ?: return
            try {
                if (!session.isActive) {
                    session.isActive = true
                }
                session.setPlaybackState(buildPlaybackState(currentIsPlaying, currentPositionMs))

                val cleaned = cleanTitle(currentTitle)
                val artistLabel = currentArtist.ifBlank { "WEBTUBE" }
                val metadataBuilder = MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, cleaned)
                    .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, cleaned)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, artistLabel)
                if (currentDurationMs > 0L) {
                    metadataBuilder.putLong(MediaMetadata.METADATA_KEY_DURATION, currentDurationMs)
                }
                currentArtworkBitmap?.takeIf { !it.isRecycled }?.let { art ->
                    metadataBuilder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art)
                    metadataBuilder.putBitmap(MediaMetadata.METADATA_KEY_ART, art)
                    metadataBuilder.putBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON, art)
                }
                session.setMetadata(metadataBuilder.build())
            } catch (_: Throwable) {
            }
        }

        private fun refreshNotification(context: Context) {
            try {
                val appContext = context.applicationContext
                val notification = createMediaControlNotification(appContext, currentTitle, currentIsPlaying)
                val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.notify(NOTIFICATION_ID, notification)
            } catch (_: Throwable) {
            }
        }

        internal fun createMediaControlNotification(
            context: Context,
            title: String = currentTitle,
            isPlaying: Boolean = currentIsPlaying
        ): Notification {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "WEBTUBE Video Player Controls",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Video player controls and background playback"
                    setShowBadge(false)
                }
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.createNotificationChannel(channel)
            }

            val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val contentPendingIntent = PendingIntent.getActivity(context, 0, openIntent, pendingFlags)

            val prevIntent = Intent(context, BackgroundMediaService::class.java).apply {
                action = ACTION_PREVIOUS
            }
            val prevPendingIntent = PendingIntent.getService(context, 101, prevIntent, pendingFlags)

            val playPauseIntent = Intent(context, BackgroundMediaService::class.java).apply {
                action = if (isPlaying) ACTION_PAUSE else ACTION_PLAY
            }
            val playPausePendingIntent = PendingIntent.getService(context, 102, playPauseIntent, pendingFlags)

            val nextIntent = Intent(context, BackgroundMediaService::class.java).apply {
                action = ACTION_NEXT
            }
            val nextPendingIntent = PendingIntent.getService(context, 103, nextIntent, pendingFlags)

            val playPauseIcon = if (isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play
            val playPauseLabel = if (isPlaying) {
                context.getString(R.string.notif_action_pause)
            } else {
                context.getString(R.string.notif_action_play)
            }

            val cleanedVideoTitle = cleanTitle(title, context.getString(R.string.app_name))

            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Notification.Builder(context, CHANNEL_ID)
            } else {
                @Suppress("DEPRECATION")
                Notification.Builder(context)
            }

            val prevAction = Notification.Action.Builder(
                Icon.createWithResource(context, R.drawable.ic_media_previous),
                context.getString(R.string.notif_action_previous),
                prevPendingIntent
            ).build()

            val playPauseAction = Notification.Action.Builder(
                Icon.createWithResource(context, playPauseIcon),
                playPauseLabel,
                playPausePendingIntent
            ).build()

            val nextAction = Notification.Action.Builder(
                Icon.createWithResource(context, R.drawable.ic_media_next),
                context.getString(R.string.notif_action_next),
                nextPendingIntent
            ).build()

            val mediaStyle = Notification.MediaStyle()
                .setShowActionsInCompactView(0, 1, 2)
                .apply {
                    mediaSessionToken?.let { setMediaSession(it) }
                }

            val coverBitmap = currentArtworkBitmap?.takeIf { !it.isRecycled }
                ?: fallbackArtworkRes?.let { decodeScaledDrawable(context, it) }

            builder
                .setSmallIcon(R.drawable.ic_stat_play)
                .setContentTitle(cleanedVideoTitle)
                .setContentText(cleanedVideoTitle)
                .setContentIntent(contentPendingIntent)
                .setOngoing(isPlaying)
                .setOnlyAlertOnce(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setCategory(Notification.CATEGORY_TRANSPORT)
                .setStyle(mediaStyle)
                .addAction(prevAction)
                .addAction(playPauseAction)
                .addAction(nextAction)

            if (coverBitmap != null) {
                builder.setLargeIcon(coverBitmap)
            }

            return builder.build()
        }

        fun updateMediaPlaybackState(
            context: Context,
            title: String? = null,
            isPlaying: Boolean? = null,
            positionMs: Long? = null,
            durationMs: Long? = null
        ) {
            val cleanedTitle = title?.let { cleanTitle(it, "") }
            val titleChanged = !cleanedTitle.isNullOrBlank() && cleanedTitle != currentTitle
            val playingChanged = isPlaying != null && isPlaying != currentIsPlaying
            val positionChanged = positionMs != null && positionMs >= 0L && kotlin.math.abs(positionMs - currentPositionMs) >= 1500L
            val durationChanged = durationMs != null && durationMs > 0L && durationMs != currentDurationMs

            if (!cleanedTitle.isNullOrBlank()) {
                currentTitle = cleanedTitle
            }
            if (isPlaying != null) {
                currentIsPlaying = isPlaying
            }
            if (positionMs != null && positionMs >= 0L) {
                currentPositionMs = positionMs
            }
            if (durationMs != null && durationMs > 0L) {
                currentDurationMs = durationMs
            }
            if (!titleChanged && !playingChanged && !positionChanged && !durationChanged) return

            syncSessionPlaybackAndMetadata()
            if (titleChanged || playingChanged) {
                refreshNotification(context)
            }
        }

        fun hasActiveSession(): Boolean =
            activeMediaSession?.isActive == true && mediaSessionToken != null

        internal fun refreshActivePlaybackPriority() {
            val session = activeMediaSession ?: return
            try {
                if (!session.isActive) session.isActive = true
                session.setPlaybackState(buildPlaybackState(currentIsPlaying, currentPositionMs))
            } catch (_: Throwable) {
            }
        }

        @Volatile
        private var lastSyncedEnabled: Boolean? = null

        fun syncServiceState(
            context: Context,
            enable: Boolean,
            title: String? = null,
            isPlaying: Boolean? = null,
            artist: String? = null,
            @DrawableRes fallbackArtwork: Int? = null
        ) {
            try {
                if (!artist.isNullOrBlank()) {
                    currentArtist = artist
                }
                if (fallbackArtwork != null) {
                    setFallbackArtwork(context, fallbackArtwork)
                }
                if (enable && lastSyncedEnabled == true &&
                    activeMediaSession?.isActive == true &&
                    mediaSessionToken != null
                ) {
                    updateMediaPlaybackState(context, title = title, isPlaying = isPlaying)
                    return
                }
                if (!enable && lastSyncedEnabled == false && activeMediaSession == null) {
                    return
                }
                lastSyncedEnabled = enable
                if (!title.isNullOrBlank()) {
                    currentTitle = cleanTitle(title)
                }
                if (isPlaying != null) {
                    currentIsPlaying = isPlaying
                    if (isPlaying) isUserPausedByControl = false
                }
                if (!enable) {
                    currentArtworkUrl = null
                    currentArtworkBitmap = null
                    currentPositionMs = PlaybackState.PLAYBACK_POSITION_UNKNOWN
                    currentDurationMs = -1L
                    isUserPausedByControl = false
                }
                syncSessionPlaybackAndMetadata()
                val appContext = context.applicationContext
                val intent = Intent(appContext, BackgroundMediaService::class.java).apply {
                    action = if (enable) ACTION_START else ACTION_STOP
                    if (!title.isNullOrBlank()) putExtra(EXTRA_TITLE, title)
                    if (isPlaying != null) putExtra(EXTRA_IS_PLAYING, isPlaying)
                }
                if (enable) {
                    try {
                        ContextCompat.startForegroundService(appContext, intent)
                    } catch (_: Throwable) {
                        appContext.startService(intent)
                    }
                } else {
                    val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    nm?.cancel(NOTIFICATION_ID)
                    appContext.stopService(intent)
                }
            } catch (_: Throwable) {
                if (enable) {
                    refreshNotification(context)
                }
            }
        }
    }
}
