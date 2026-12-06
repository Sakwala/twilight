package dev.sakwala.twilight.weather

import java.util.Locale

/** The "today" line under the weather: pure, so JVM-testable. The templates are the app's strings (defaults are the English ones). */
object TodayLine {
    const val RAIN_FROM_PCT = 20
    const val SEPARATOR = " · "

    /**
     * "31° / 24° · Rain 60% · Sunset 17:58" from whatever is known: high / low (both needed), the rain chance when it
     * is [RAIN_FROM_PCT] or more, and Sunset before [sunset] or Sunrise after it ([nowMinute] after local midnight).
     * Null when no part is known (the line is hidden).
     */
    fun build(
        high: Int?, low: Int?, rainPct: Int?, sunrise: Int?, sunset: Int?, nowMinute: Int,
        highLow: String = "%1\$d° / %2\$d°", rain: String = "Rain %1\$d%%",
        sunsetText: String = "Sunset %1\$s", sunriseText: String = "Sunrise %1\$s",
    ): String? {
        val parts = ArrayList<String>(3)
        if (high != null && low != null) parts.add(String.format(Locale.US, highLow, high, low))
        if (rainPct != null && rainPct >= RAIN_FROM_PCT) parts.add(String.format(Locale.US, rain, rainPct))
        when {
            sunset != null && nowMinute < sunset -> parts.add(String.format(Locale.US, sunsetText, clock(sunset)))
            sunrise != null -> parts.add(String.format(Locale.US, sunriseText, clock(sunrise)))
        }
        return if (parts.isEmpty()) null else parts.joinToString(SEPARATOR)
    }

    /** 24-hour "HH:MM" for [minute] after midnight. */
    fun clock(minute: Int): String = String.format(Locale.US, "%02d:%02d", minute / 60, minute % 60)
}
