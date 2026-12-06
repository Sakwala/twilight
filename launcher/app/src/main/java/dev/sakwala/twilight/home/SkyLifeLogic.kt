package dev.sakwala.twilight.home

import dev.sakwala.twilight.weather.WeatherKind

/** Pure rules of the living sky layer ([SkyLifeView]): how many clouds and rain streaks, and the moon's phase. No Android types. */
object SkyLifeLogic {
    const val MAX_CLOUDS = 5
    const val MAX_STREAKS = 16
    /** Mean length of a lunar month in days. */
    const val SYNODIC_DAYS = 29.530588853
    /** A new moon: 2000-01-06 18:14 UTC, in milliseconds since the epoch. */
    const val REF_NEW_MOON_MS = 947_182_440_000L
    private const val DAY_MS = 86_400_000.0

    /**
     * Clouds to draw. The cover decides (none under 20 %, two up to 45 %, three up to 70 %, five above);
     * a cloudy or foggy sky has at least four. Without a cover it follows the kind alone.
     */
    fun clouds(kind: WeatherKind?, cloudPct: Int?): Int {
        val byKind = when (kind) {
            null, WeatherKind.CLEAR -> 0
            WeatherKind.PARTLY_CLOUDY -> 2
            WeatherKind.FOG -> MAX_CLOUDS
            else -> 4
        }
        val byCover = when {
            cloudPct == null -> return byKind
            cloudPct < 20 -> 0
            cloudPct <= 45 -> 2
            cloudPct <= 70 -> 3
            else -> MAX_CLOUDS
        }
        return if (kind == WeatherKind.CLOUDY || kind == WeatherKind.FOG) maxOf(byCover, byKind) else byCover
    }

    /** Rain streaks: a few for drizzle, more for rain, most for thunder, none otherwise. */
    fun streaks(kind: WeatherKind?): Int = when (kind) {
        WeatherKind.DRIZZLE -> 6
        WeatherKind.RAIN -> 12
        WeatherKind.THUNDER -> MAX_STREAKS
        else -> 0
    }

    /** How fast the streaks fall, relative to rain. */
    fun rainSpeed(kind: WeatherKind?): Float = when (kind) {
        WeatherKind.DRIZZLE -> 0.55f
        WeatherKind.THUNDER -> 1.25f
        else -> 1f
    }

    /** The moon's age at [epochMs] as a fraction of the lunar month: 0 new, 0.25 first quarter, 0.5 full, 0.75 last quarter. */
    fun moonPhase(epochMs: Long): Double {
        val f = ((epochMs - REF_NEW_MOON_MS) / DAY_MS / SYNODIC_DAYS) % 1.0
        return if (f < 0) f + 1.0 else f
    }

    /** The lit part of the disc for a [phase] from [moonPhase]: 0 new, 1 full. */
    fun litFraction(phase: Double): Double = (1 - Math.cos(2 * Math.PI * phase)) / 2
}
