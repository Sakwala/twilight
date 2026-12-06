package dev.sakwala.twilight.weather

import java.util.Locale

/** Pure weather rules: URL, parsing, code mapping, freshness. No Android types, so JVM-testable. */
object WeatherLogic {
    const val FRESH_MS = 30 * 60_000L
    const val MAX_AGE_MS = 3 * 3_600_000L
    private const val MIN_TEMP_C = -90.0
    private const val MAX_TEMP_C = 60.0

    fun url(lat: Double, lon: Double): String =
        "https://api.open-meteo.com/v1/forecast?latitude=${coord(lat)}&longitude=${coord(lon)}" +
            "&current=temperature_2m,weather_code,is_day,cloud_cover" +
            "&daily=temperature_2m_max,temperature_2m_min,sunrise,sunset,precipitation_probability_max" +
            "&forecast_days=1&timezone=auto"

    private fun coord(v: Double): String = String.format(Locale.US, "%.4f", v)

    /**
     * The Open-Meteo `current` values, or null on anything malformed, missing or out of range. The extras
     * (today's [high] and [low] in whole degrees, [sunrise] and [sunset] in minutes after local midnight,
     * [rainPct] the day's highest rain chance, [cloudPct] the cloud cover now) are each null when missing
     * or malformed, without failing the reading.
     */
    data class Parsed(
        val tempC: Int, val kind: WeatherKind, val isNight: Boolean,
        val high: Int? = null, val low: Int? = null,
        val sunrise: Int? = null, val sunset: Int? = null,
        val rainPct: Int? = null, val cloudPct: Int? = null,
    )

    private val currentObject = Regex("\"current\"\\s*:\\s*\\{([^{}]*)\\}")
    private val temperature = Regex("\"temperature_2m\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)\\s*(?:,|$)")
    private val code = Regex("\"weather_code\"\\s*:\\s*(\\d+)\\s*(?:,|$)")
    private val isDay = Regex("\"is_day\"\\s*:\\s*(0|1|true|false)\\s*(?:,|$)")
    private val cloudCover = Regex("\"cloud_cover\"\\s*:\\s*(\\d+(?:\\.\\d+)?)\\s*(?:,|$)")
    private val dailyObject = Regex("\"daily\"\\s*:\\s*\\{([^{}]*)\\}")

    /** The first number of the array under [key] in [obj] (`"key":[31.2]`), or null. */
    private fun firstNumber(obj: String, key: String): Double? =
        Regex("\"$key\"\\s*:\\s*\\[\\s*(-?\\d+(?:\\.\\d+)?)\\s*[,\\]]").find(obj)?.groupValues?.get(1)?.toDoubleOrNull()

    /** Minutes after midnight of the first local time of the array under [key] (`"key":["2026-12-06T06:12"]`), or null. */
    private fun firstMinute(obj: String, key: String): Int? {
        val m = Regex("\"$key\"\\s*:\\s*\\[\\s*\"\\d{4}-\\d{2}-\\d{2}T(\\d{2}):(\\d{2})(?::\\d{2})?\"").find(obj) ?: return null
        val h = m.groupValues[1].toInt()
        val min = m.groupValues[2].toInt()
        return if (h in 0..23 && min in 0..59) h * 60 + min else null
    }

    private fun temp(v: Double?): Int? = v?.takeIf { it >= MIN_TEMP_C && it <= MAX_TEMP_C }?.let { Math.round(it).toInt() }

    private fun percent(v: Double?): Int? = v?.takeIf { it >= 0.0 && it <= 100.0 }?.let { Math.round(it).toInt() }

    fun parse(body: String?): Parsed? {
        if (body == null) return null
        val cur = currentObject.find(body)?.groupValues?.get(1) ?: return null
        val t = temperature.find(cur)?.groupValues?.get(1)?.toDoubleOrNull() ?: return null
        val c = code.find(cur)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        val d = isDay.find(cur)?.groupValues?.get(1) ?: return null
        if (t.isNaN() || t < MIN_TEMP_C || t > MAX_TEMP_C) return null
        val day = dailyObject.find(body)?.groupValues?.get(1)
        return Parsed(
            Math.round(t).toInt(), kindOf(c), !(d == "1" || d == "true"),
            high = day?.let { temp(firstNumber(it, "temperature_2m_max")) },
            low = day?.let { temp(firstNumber(it, "temperature_2m_min")) },
            sunrise = day?.let { firstMinute(it, "sunrise") },
            sunset = day?.let { firstMinute(it, "sunset") },
            rainPct = day?.let { percent(firstNumber(it, "precipitation_probability_max")) },
            cloudPct = percent(cloudCover.find(cur)?.groupValues?.get(1)?.toDoubleOrNull()),
        )
    }

    fun kindOf(wmo: Int): WeatherKind = when (wmo) {
        0 -> WeatherKind.CLEAR
        1, 2 -> WeatherKind.PARTLY_CLOUDY
        3 -> WeatherKind.CLOUDY
        45, 48 -> WeatherKind.FOG
        in 51..57 -> WeatherKind.DRIZZLE
        in 61..67, in 80..82 -> WeatherKind.RAIN
        in 71..77, 85, 86 -> WeatherKind.SNOW
        in 95..99 -> WeatherKind.THUNDER
        else -> WeatherKind.CLOUDY
    }

    /** Younger than 30 minutes. A reading from the future (clock moved back) is not fresh. */
    fun isFresh(nowMs: Long, fetchedAtMs: Long): Boolean = (nowMs - fetchedAtMs) in 0 until FRESH_MS

    /** Shown at all: not older than 3 hours. A reading from the future (clock moved back) is not shown. */
    fun isShowable(nowMs: Long, fetchedAtMs: Long): Boolean = (nowMs - fetchedAtMs) in 0..MAX_AGE_MS
}
