package dev.sakwala.twilight.weather

import java.io.ByteArrayOutputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection

internal object WeatherClient {
    private const val MAX_BYTES = 64 * 1024

    /** One HTTPS GET, no redirects. Null on any exception or non-200 status. [onOpen] receives the connection so it can be disconnected from outside. */
    fun fetch(url: String, cancelled: () -> Boolean, onOpen: (HttpsURLConnection) -> Unit): String? {
        var conn: HttpsURLConnection? = null
        return try {
            if (cancelled() || !url.startsWith("https://")) return null
            val c = URL(url).openConnection() as HttpsURLConnection
            conn = c
            onOpen(c)
            if (cancelled()) return null
            c.connectTimeout = 10_000
            c.readTimeout = 10_000
            c.requestMethod = "GET"
            c.useCaches = false
            c.instanceFollowRedirects = false
            c.setRequestProperty("Accept", "application/json")
            if (c.responseCode != 200) return null
            val out = ByteArrayOutputStream()
            c.inputStream.use { input ->
                val buf = ByteArray(4096)
                while (out.size() < MAX_BYTES) {
                    val n = input.read(buf, 0, minOf(buf.size, MAX_BYTES - out.size()))
                    if (n < 0) break
                    out.write(buf, 0, n)
                }
            }
            out.toString("UTF-8")
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
