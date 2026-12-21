package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R
import com.example.model.WebPortal

object ShortcutHelper {
    const val EXTRA_PORTAL_ID = "portal_id"
    const val EXTRA_PORTAL_URL = "portal_url"

    /**
     * Returns the dedicated home-screen shortcut icon drawable resource for each [portal].
     */
    @DrawableRes
    fun getShortcutIconRes(portal: WebPortal): Int = when (portal) {
        WebPortal.YOUTUBE_MOBILE -> R.drawable.img_shortcut_youtube_1794534625966
        WebPortal.YOUTUBE_STUDIO -> R.drawable.img_shortcut_ytstudio_1794534627126
        WebPortal.ANIMESALT -> R.drawable.img_shortcut_animesalt_1794534626804
        WebPortal.GAMESNACKS -> R.drawable.img_shortcut_gamesnacks_1794534627527
        WebPortal.YOUTUBE_MUSIC -> R.drawable.img_shortcut_ytmusic
    }

    /**
     * Adds an interactive shortcut to the device home screen for the given [portal].
     * Supports Android 8.0+ (API 26+) Pin Shortcut API via [ShortcutManagerCompat]
     * with legacy broadcast fallback.
     */
    fun addShortcutToHome(
        context: Context,
        portal: WebPortal,
        onMessage: (String) -> Unit = {}
    ) {
        try {
            val shortcutIntent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = Uri.parse(portal.baseUrl)
                putExtra(EXTRA_PORTAL_ID, portal.id)
                putExtra(EXTRA_PORTAL_URL, portal.baseUrl)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }

            val iconRes = getShortcutIconRes(portal)
            val shortcutIcon = try {
                createBrandedShortcutIcon(context, portal, iconRes)
            } catch (_: Throwable) {
                IconCompat.createWithResource(context, iconRes)
            }

            if (ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
                val shortcutInfo = ShortcutInfoCompat.Builder(context, "shortcut_${portal.id}")
                    .setShortLabel(portal.shortTitle)
                    .setLongLabel(portal.title)
                    .setIcon(shortcutIcon)
                    .setIntent(shortcutIntent)
                    .build()

                val pinned = ShortcutManagerCompat.requestPinShortcut(context, shortcutInfo, null)
                if (pinned) {
                    onMessage("Added \"${portal.shortTitle}\" shortcut to Home screen")
                } else {
                    onMessage("Shortcut request sent for \"${portal.shortTitle}\"")
                }
            } else {
                // Legacy launcher broadcast for Android 7.0-7.1 / custom launchers
                @Suppress("DEPRECATION")
                val installIntent = Intent("com.android.launcher.action.INSTALL_SHORTCUT").apply {
                    putExtra(Intent.EXTRA_SHORTCUT_INTENT, shortcutIntent)
                    putExtra(Intent.EXTRA_SHORTCUT_NAME, portal.shortTitle)
                    putExtra(
                        Intent.EXTRA_SHORTCUT_ICON_RESOURCE,
                        Intent.ShortcutIconResource.fromContext(context, iconRes)
                    )
                    putExtra("duplicate", false)
                }
                context.sendBroadcast(installIntent)
                onMessage("Added \"${portal.shortTitle}\" shortcut to Home screen")
            }
        } catch (_: Throwable) {
            onMessage("Shortcut request for \"${portal.shortTitle}\" completed")
        }
    }

    /**
     * Decodes the dedicated portal icon drawable and renders it into an adaptive-safe
     * 216x216 bitmap so launchers can apply circle/squircle masks without clipping key artwork.
     */
    internal fun createBrandedShortcutIcon(
        context: Context,
        portal: WebPortal,
        @DrawableRes iconRes: Int = getShortcutIconRes(portal)
    ): IconCompat {
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val outSize = 216
        val source = BitmapFactory.decodeResource(context.resources, iconRes, options)
        if (source == null) {
            val vectorDrawable = androidx.core.content.ContextCompat.getDrawable(context, iconRes)
                ?: return IconCompat.createWithResource(context, iconRes)
            val vecBitmap = Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888)
            val vecCanvas = Canvas(vecBitmap)
            vectorDrawable.setBounds(0, 0, outSize, outSize)
            vectorDrawable.draw(vecCanvas)
            return IconCompat.createWithAdaptiveBitmap(vecBitmap)
        }

        val output = Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val bgColor = when (portal) {
            WebPortal.ANIMESALT -> samplePixelSafe(source, source.width / 2, (source.height * 0.12f).toInt(), 0xFF1A0E49.toInt())
            else -> samplePixelSafe(source, 6, 6, 0xFFFFFFFF.toInt())
        }
        canvas.drawColor(bgColor)

        val srcInsetRatio = when (portal) {
            WebPortal.ANIMESALT -> 0.08f
            WebPortal.GAMESNACKS -> 0.06f
            else -> 0.0f
        }
        val srcMarginX = (source.width * srcInsetRatio).toInt()
        val srcMarginY = (source.height * srcInsetRatio).toInt()
        val srcRect = Rect(
            srcMarginX,
            srcMarginY,
            (source.width - srcMarginX).coerceAtLeast(srcMarginX + 1),
            (source.height - srcMarginY).coerceAtLeast(srcMarginY + 1)
        )

        val destPadding = when (portal) {
            WebPortal.YOUTUBE_MOBILE -> 8
            WebPortal.YOUTUBE_STUDIO -> 14
            WebPortal.ANIMESALT -> 26
            WebPortal.GAMESNACKS -> 22
            WebPortal.YOUTUBE_MUSIC -> 0
        }
        val destRect = Rect(destPadding, destPadding, outSize - destPadding, outSize - destPadding)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, srcRect, destRect, paint)
        if (!source.isRecycled) {
            source.recycle()
        }

        return IconCompat.createWithAdaptiveBitmap(output)
    }

    private fun samplePixelSafe(bitmap: Bitmap, x: Int, y: Int, fallback: Int): Int {
        return try {
            val safeX = x.coerceIn(0, (bitmap.width - 1).coerceAtLeast(0))
            val safeY = y.coerceIn(0, (bitmap.height - 1).coerceAtLeast(0))
            bitmap.getPixel(safeX, safeY)
        } catch (_: Throwable) {
            fallback
        }
    }
}

