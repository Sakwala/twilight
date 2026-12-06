package dev.sakwala.twilight.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager

enum class NetworkKind { WIFI, ETHERNET, OFFLINE }

/** [name] is the Wi-Fi network's name when the system gives it, otherwise null. */
data class NetworkState(val kind: NetworkKind, val name: String?)

object NetworkLabel {
    /** Cheap, main-thread safe, never throws. */
    fun current(context: Context): NetworkState = try {
        val app = context.applicationContext
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        when {
            caps == null -> NetworkState(NetworkKind.OFFLINE, null)
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkState(NetworkKind.ETHERNET, null)
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkState(NetworkKind.WIFI, wifiName(app))
            else -> NetworkState(NetworkKind.OFFLINE, null)
        }
    } catch (e: Exception) {
        NetworkState(NetworkKind.OFFLINE, null)
    }

    @Suppress("DEPRECATION")
    private fun wifiName(app: Context): String? = try {
        val wm = app.getSystemService(Context.WIFI_SERVICE) as WifiManager
        cleanSsid(wm.connectionInfo?.ssid)
    } catch (e: Exception) {
        null
    }

    /** Removes surrounding quotes; null for empty, blank or `<unknown ssid>`. */
    fun cleanSsid(raw: String?): String? {
        if (raw == null) return null
        var s = raw.trim()
        if (s.length >= 2 && s.startsWith("\"") && s.endsWith("\"")) s = s.substring(1, s.length - 1)
        if (s.isEmpty() || s.equals("<unknown ssid>", ignoreCase = true)) return null
        return s
    }
}
