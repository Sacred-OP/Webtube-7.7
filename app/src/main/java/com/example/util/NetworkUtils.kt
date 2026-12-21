package com.example.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

object NetworkUtils {
    /**
     * Checks whether the device currently has an active internet-capable network connection
     * on Android 7.0+ (API 24+).
     */
    @Suppress("DEPRECATION")
    fun isInternetAvailable(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val activeNetwork = cm.activeNetwork
            val capabilities = if (activeNetwork != null) cm.getNetworkCapabilities(activeNetwork) else null
            val hasModernConnection = capabilities != null && (
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                )
            if (hasModernConnection) {
                return true
            }
            val legacyInfo = cm.activeNetworkInfo
            legacyInfo != null && legacyInfo.isConnected
        } catch (_: Throwable) {
            true
        }
    }
}
