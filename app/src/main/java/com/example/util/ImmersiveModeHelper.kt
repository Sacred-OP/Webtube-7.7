package com.example.util

import android.app.Activity
import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Coordinates sticky immersive fullscreen system bars and edge-to-edge inset consumption
 * during HTML5 fullscreen video playback and handheld landscape portal viewing.
 */
object ImmersiveModeHelper {

    fun shouldUseImmersiveFullscreen(
        hasCustomFullscreenView: Boolean,
        isLandscapeModeSetting: Boolean,
        isLandscapeViewport: Boolean,
        isHandheldHeight: Boolean,
        isInMultiWindowMode: Boolean
    ): Boolean {
        if (hasCustomFullscreenView) return true
        if (isInMultiWindowMode) return false
        if (isLandscapeModeSetting) return true
        return isLandscapeViewport && isHandheldHeight
    }

    fun isActivityInMultiWindow(activity: Activity?): Boolean {
        return try {
            activity?.isInMultiWindowMode == true
        } catch (_: Throwable) {
            false
        }
    }

    fun applyImmersiveSystemBars(
        activity: Activity?,
        anchorView: View?,
        enableImmersive: Boolean,
        isDarkTheme: Boolean
    ) {
        val window = activity?.window ?: return
        val targetView = anchorView ?: window.decorView
        try {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val insetsController = WindowCompat.getInsetsController(window, targetView)
            if (enableImmersive) {
                insetsController.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                insetsController.hide(WindowInsetsCompat.Type.systemBars())

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val attrs = window.attributes
                    if (attrs.layoutInDisplayCutoutMode !=
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    ) {
                        attrs.layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                        window.attributes = attrs
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                }
            } else {
                insetsController.show(WindowInsetsCompat.Type.systemBars())
                insetsController.isAppearanceLightStatusBars = !isDarkTheme
                insetsController.isAppearanceLightNavigationBars = !isDarkTheme

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val desiredCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    } else {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                    }
                    val attrs = window.attributes
                    if (attrs.layoutInDisplayCutoutMode != desiredCutoutMode) {
                        attrs.layoutInDisplayCutoutMode = desiredCutoutMode
                        window.attributes = attrs
                    }
                }
            }
        } catch (_: Throwable) {
        }
    }

    fun consumeFullscreenInsets(view: View) {
        view.setPadding(0, 0, 0, 0)
        ViewCompat.setOnApplyWindowInsetsListener(view) { target, _ ->
            target.setPadding(0, 0, 0, 0)
            WindowInsetsCompat.CONSUMED
        }
    }
}
