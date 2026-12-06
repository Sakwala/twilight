package dev.sakwala.twilight.weather

import android.content.Context

/** The last reading and the town it is for, in the `weather` preferences file. A reading for another town is not returned. */
internal class WeatherStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("weather", Context.MODE_PRIVATE)

    fun read(place: String): WeatherNow? {
        if (!prefs.contains("fetched")) return null
        if (prefs.getString("for", null) != place) return null
        val kind = WeatherKind.values().firstOrNull { it.name == prefs.getString("kind", null) } ?: return null
        return WeatherNow(
            tempC = prefs.getInt("temp", 0),
            kind = kind,
            isNight = prefs.getBoolean("night", false),
            place = place,
            fetchedAtMs = prefs.getLong("fetched", 0L),
            highC = int("high"),
            lowC = int("low"),
            sunriseMin = int("sunrise"),
            sunsetMin = int("sunset"),
            rainPct = int("rain"),
            cloudPct = int("cloud"),
        )
    }

    private fun int(key: String): Int? = if (prefs.contains(key)) prefs.getInt(key, 0) else null

    fun write(w: WeatherNow) {
        val e = prefs.edit()
        for ((key, v) in listOf("high" to w.highC, "low" to w.lowC, "sunrise" to w.sunriseMin, "sunset" to w.sunsetMin, "rain" to w.rainPct, "cloud" to w.cloudPct)) {
            if (v == null) e.remove(key) else e.putInt(key, v)
        }
        e
            .putInt("temp", w.tempC)
            .putString("kind", w.kind.name)
            .putBoolean("night", w.isNight)
            .putLong("fetched", w.fetchedAtMs)
            .putString("for", w.place)
            .apply()
    }
}
