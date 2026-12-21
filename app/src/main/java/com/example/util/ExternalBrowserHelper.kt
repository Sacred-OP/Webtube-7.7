package com.example.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build

/**
 * Helper for opening web links explicitly in Chrome or another installed web browser,
 * preventing third-party non-browser apps (e.g., Drive/YouTube) from intercepting browser-intended links.
 */
object ExternalBrowserHelper {

    private val PREFERRED_CHROME_PACKAGES = listOf(
        "com.android.chrome",
        "com.chrome.beta",
        "com.chrome.dev",
        "com.chrome.canary"
    )

    /**
     * Queries installed web browsers capable of handling HTTPS browsable links,
     * excluding this application package and prioritizing Chrome first.
     */
    fun queryBrowserPackages(context: Context): List<String> {
        return try {
            val probeIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
            val pm = context.packageManager
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    probeIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(probeIntent, PackageManager.MATCH_ALL)
            }

            val packages = resolved
                .mapNotNull { it.activityInfo?.packageName }
                .filter { it.isNotBlank() && it != context.packageName }
                .distinct()

            val chromeFirst = PREFERRED_CHROME_PACKAGES.filter { it in packages }
            val others = packages.filter { it !in PREFERRED_CHROME_PACKAGES }
            chromeFirst + others
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /**
     * Builds an [Intent] to open [url] in Chrome or another installed web browser.
     */
    fun buildOpenInBrowserIntent(
        context: Context,
        url: String,
        chooserTitle: String = "Open in Browser"
    ): Intent? {
        val normalized = normalizeWebUrl(url) ?: return null
        val uri = Uri.parse(normalized)
        val browserPackages = queryBrowserPackages(context)

        if (browserPackages.isEmpty()) {
            val fallback = Intent(Intent.ACTION_VIEW, uri).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return Intent.createChooser(fallback, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        if (browserPackages.size == 1) {
            return Intent(Intent.ACTION_VIEW, uri).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                setPackage(browserPackages.first())
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        val targetedIntents = browserPackages.map { pkg ->
            Intent(Intent.ACTION_VIEW, uri).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        return Intent.createChooser(targetedIntents.first(), chooserTitle).apply {
            putExtra(
                Intent.EXTRA_INITIAL_INTENTS,
                targetedIntents.drop(1).toTypedArray()
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Launches Chrome or another available browser for [url], reporting status via [onStatus].
     */
    fun openInBrowser(
        context: Context,
        url: String,
        chooserTitle: String = "Open in Browser",
        onStatus: (String) -> Unit = {}
    ) {
        val normalized = normalizeWebUrl(url)
        if (normalized == null) {
            onStatus("Invalid website link")
            return
        }

        try {
            val intent = buildOpenInBrowserIntent(context, normalized, chooserTitle)
            if (intent != null) {
                context.startActivity(intent)
                onStatus("Opening link in browser…")
                return
            }
        } catch (_: Throwable) {
            // Fall through to generic ACTION_VIEW attempt below
        }

        try {
            val directIntent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(directIntent)
            onStatus("Opening link in browser…")
        } catch (_: Throwable) {
            onStatus("No external browser found on this device")
        }
    }

    internal fun normalizeWebUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }
}
