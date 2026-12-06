package dev.sakwala.twilight.weather

import android.content.Context
import java.net.URLEncoder
import java.util.Locale

/** A town the weather is shown for. [name] is shown on the home screen; [detail] (region, country) only in search results. */
data class Place(val name: String, val lat: Double, val lon: Double, val detail: String = "")

/**
 * Pure rules for finding a place: the two service URLs and the parsing of their answers. No Android
 * types, so JVM-testable. Search is Open-Meteo's geocoding service (the weather's own provider);
 * the first guess comes from ipwho.is, which answers with the rough location of the caller's
 * internet address (usually the provider's nearest city, not the user's town).
 */
object PlaceLogic {
    const val MIN_QUERY = 3
    const val MAX_RESULTS = 5

    fun searchUrl(query: String): String =
        "https://geocoding-api.open-meteo.com/v1/search?name=" + URLEncoder.encode(query.trim(), "UTF-8") +
            "&count=$MAX_RESULTS&language=en&format=json"

    const val DETECT_URL = "https://ipwho.is/?fields=success,city,region,country,latitude,longitude"

    /**
     * Whether the home screen asks, once, before the lookup at [DETECT_URL]: only when no place is
     * saved and the question was never answered ([answer] null). A saved place means never.
     */
    fun shouldAskDetect(hasPlace: Boolean, answer: Boolean?): Boolean = !hasPlace && answer == null

    /** Whether the weather may look the place up at [DETECT_URL] by itself: no place saved and the user said yes. */
    fun mayDetect(hasPlace: Boolean, answer: Boolean?): Boolean = !hasPlace && answer == true

    private val resultsArray = Regex("\"results\"\\s*:\\s*\\[(.*)]", RegexOption.DOT_MATCHES_ALL)
    private val flatObject = Regex("\\{[^{}]*\\}")

    private fun text(obj: String, key: String): String? =
        Regex("\"$key\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(obj)?.groupValues?.get(1)?.let(::unescape)?.trim()?.takeIf { it.isNotEmpty() }

    private fun number(obj: String, key: String): Double? =
        Regex("\"$key\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)").find(obj)?.groupValues?.get(1)?.toDoubleOrNull()

    private fun unescape(s: String): String {
        if ('\\' !in s) return s
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c != '\\' || i + 1 >= s.length) { out.append(c); i++; continue }
            val n = s[i + 1]
            if (n == 'u' && i + 5 < s.length) {
                val code = s.substring(i + 2, i + 6).toIntOrNull(16)
                if (code != null) { out.append(code.toChar()); i += 6; continue }
            }
            out.append(when (n) { 'n', 't', 'r' -> ' '; else -> n })
            i += 2
        }
        return out.toString()
    }

    private fun valid(lat: Double?, lon: Double?): Boolean =
        lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0

    /** The towns in a geocoding answer, best match first; empty on anything malformed or when nothing matched. */
    fun parseSearch(body: String?): List<Place> {
        val array = resultsArray.find(body ?: return emptyList())?.groupValues?.get(1) ?: return emptyList()
        val out = ArrayList<Place>()
        for (m in flatObject.findAll(array)) {
            val o = m.value
            val name = text(o, "name") ?: continue
            val lat = number(o, "latitude")
            val lon = number(o, "longitude")
            if (!valid(lat, lon)) continue
            val detail = listOfNotNull(text(o, "admin1"), text(o, "country")).filter { it != name }.joinToString(", ")
            out.add(Place(name, lat!!, lon!!, detail))
            if (out.size == MAX_RESULTS) break
        }
        return out
    }

    /** The place in an ipwho.is answer, or null when the service said no or the answer is malformed. */
    fun parseDetect(body: String?): Place? {
        if (body == null || !Regex("\"success\"\\s*:\\s*true").containsMatchIn(body)) return null
        val name = text(body, "city") ?: text(body, "region") ?: return null
        val lat = number(body, "latitude")
        val lon = number(body, "longitude")
        if (!valid(lat, lon)) return null
        return Place(name, lat!!, lon!!, listOfNotNull(text(body, "region"), text(body, "country")).filter { it != name }.joinToString(", "))
    }

    /** One line for a search result: the name, then region and country when known. */
    fun label(p: Place): String = if (p.detail.isEmpty()) p.name else "${p.name} · ${p.detail}"

    /** What the typed letters become after [key]: a letter or space is appended, [BACKSPACE] removes the last one. */
    fun type(query: String, key: Char): String = when {
        key == BACKSPACE -> query.dropLast(1)
        query.length >= MAX_QUERY -> query
        key == ' ' && (query.isEmpty() || query.endsWith(' ')) -> query
        else -> query + key.toString().uppercase(Locale.ROOT)
    }

    const val BACKSPACE = '\b'
    const val MAX_QUERY = 30
}

/** The saved place, in the `weather` preferences file. Nothing saved means it has not been chosen or guessed yet. */
object PlaceStore {
    fun saved(context: Context): Place? {
        val sp = prefs(context)
        val name = sp.getString("place_name", null) ?: return null
        if (!sp.contains("place_lat") || !sp.contains("place_lon")) return null
        return Place(name, sp.getFloat("place_lat", 0f).toDouble(), sp.getFloat("place_lon", 0f).toDouble())
    }

    fun save(context: Context, place: Place) {
        prefs(context).edit()
            .putString("place_name", place.name)
            .putFloat("place_lat", place.lat.toFloat())
            .putFloat("place_lon", place.lon.toFloat())
            .apply()
    }

    /** The answer to the first-run question about the lookup from the internet address: true yes, false no, null never asked or answered. */
    fun detectAnswer(context: Context): Boolean? {
        val sp = prefs(context)
        return if (sp.contains("detect_answer")) sp.getBoolean("detect_answer", false) else null
    }

    fun answerDetect(context: Context, yes: Boolean) {
        prefs(context).edit().putBoolean("detect_answer", yes).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("weather", Context.MODE_PRIVATE)
}
