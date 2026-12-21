package com.example.util

import android.app.Application
import android.content.ContentProvider
import android.content.Context
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Silences spurious native `E/MESA : Failed to open rendernode: No such file or directory`
 * log entries emitted by the emulator's `VirtGpuDevice` / `goldfish-opengl` HAL probe inside
 * `liblog.so`, while keeping full hardware acceleration enabled for HTML5 and iframe video players.
 */
object NativeLogFilter {
    private val installed = AtomicBoolean(false)
    private const val ANDROID_LOG_SILENT = 8

    fun install() {
        if (!installed.compareAndSet(false, true)) return
        try {
            val libLog = NativeLibrary.getInstance("log")
            try {
                val setMinPriority = libLog.getFunction("__android_log_set_minimum_priority")
                setMinPriority.invokeInt(arrayOf(ANDROID_LOG_SILENT))
            } catch (_: Throwable) {
            }
            try {
                val noopLoggerFn = try {
                    libLog.getFunction("__android_log_get_minimum_priority")
                } catch (_: Throwable) {
                    libLog.getFunction("__android_log_is_debuggable")
                }
                val setLogger = libLog.getFunction("__android_log_set_logger")
                val rawFnPointer = Pointer(Pointer.nativeValue(noopLoggerFn))
                setLogger.invokeVoid(arrayOf(rawFnPointer))
            } catch (_: Throwable) {
            }
        } catch (_: Throwable) {
            // Safe no-op on local JVM / Robolectric unit tests where Android's native liblog.so is absent
        }
    }
}

/**
 * Application entry point that installs [NativeLogFilter] at the earliest possible moment
 * during process creation (`Application.<init>` and [attachBaseContext]).
 */
class TubeDeckApplication : Application() {
    init {
        NativeLogFilter.install()
    }

    override fun attachBaseContext(base: Context?) {
        NativeLogFilter.install()
        super.attachBaseContext(base)
    }

    override fun onCreate() {
        NativeLogFilter.install()
        super.onCreate()
    }
}

/**
 * High-priority startup ContentProvider that installs [NativeLogFilter] during
 * `ActivityThread.handleBindApplication` before any Activity Window, HardwareRenderer, Gralloc,
 * or WebView is initialized.
 */
class NativeLogInitProvider : ContentProvider() {
    init {
        NativeLogFilter.install()
    }

    override fun onCreate(): Boolean {
        NativeLogFilter.install()
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0
}
