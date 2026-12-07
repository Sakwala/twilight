package dev.sakwala.twilight.home

/**
 * The skies of the home screen: four to choose from, and [TWILIGHT] and [GOLDEN], which only the Auto sky shows around
 * sunrise and sunset. [night] is how much of a night each is: the stars' opacity, the clouds' night colour, the moon's
 * night form and the land's night shade follow it (see [SkyLogic.SkyMix.night]).
 */
enum class Sky(val night: Float) { DUSK(0f), NIGHT(1f), DAWN(0f), DARK(1f), TWILIGHT(0.6f), GOLDEN(0.15f) }

/** The user's saved sky choice: [AUTO] follows the hour. */
enum class SkyChoice(val key: String) {
    AUTO("auto"), DUSK("dusk"), NIGHT("night"), DAWN("dawn"), DARK("dark");

    companion object {
        /** The choice saved under [key]; anything unknown (or null) is [AUTO]. */
        fun parse(key: String?): SkyChoice = values().firstOrNull { it.key == key } ?: AUTO
    }
}

/** Pure sky rules; no Android calls so they run on the JVM. */
object SkyLogic {
    /** Dawn 05-10, Dusk 11-18, Night 19-04. */
    fun forHour(hour: Int): Sky = when (((hour % 24) + 24) % 24) {
        in 5..10 -> Sky.DAWN
        in 11..18 -> Sky.DUSK
        else -> Sky.NIGHT
    }

    /** How long before sunrise the night ends and after sunset it begins, in minutes. */
    const val TWILIGHT_MIN = 45
    /** Dawn gives way to Dusk at 11:00. */
    const val MIDDAY_MIN = 11 * 60

    /**
     * The sky by the sun at [minute] after local midnight: Night until 45 minutes before [sunrise], Dawn from
     * then until 11:00, Dusk from 11:00 until 45 minutes after [sunset], Night after. Without both sun times
     * it is the hour rule ([forHour]).
     */
    fun forMinute(minute: Int, sunrise: Int?, sunset: Int?): Sky {
        val m = ((minute % 1440) + 1440) % 1440
        if (sunrise == null || sunset == null) return forHour(m / 60)
        return when {
            m < sunrise - TWILIGHT_MIN -> Sky.NIGHT
            m < MIDDAY_MIN -> Sky.DAWN
            m < sunset + TWILIGHT_MIN -> Sky.DUSK
            else -> Sky.NIGHT
        }
    }

    /** The sky to draw for a saved [choice] at [minute] after midnight; [AUTO][SkyChoice.AUTO] follows the sun when its times are known. */
    fun resolve(choice: SkyChoice, minute: Int, sunrise: Int?, sunset: Int?): Sky =
        if (choice == SkyChoice.AUTO) forMinute(minute, sunrise, sunset) else resolve(choice, 0)

    /** The sky to draw for a saved [choice] at [hour]. */
    fun resolve(choice: SkyChoice, hour: Int): Sky = when (choice) {
        SkyChoice.AUTO -> forHour(hour)
        SkyChoice.DUSK -> Sky.DUSK
        SkyChoice.NIGHT -> Sky.NIGHT
        SkyChoice.DAWN -> Sky.DAWN
        SkyChoice.DARK -> Sky.DARK
    }

    /** The sun for the Auto sky: its [altitude] in degrees, whether it is before its highest point, its arc [progress] while up. */
    data class SunState(val altitude: Double, val morning: Boolean, val progress: Double?)

    /** Two skies drawn over each other: [from] in full, [to] over it at opacity [t] (0..1). A plain sky has [t] 0. */
    data class SkyMix(val from: Sky, val to: Sky, val t: Float) {
        /** How much of a night the picture is, 0..1: the two skies' [Sky.night] blended by [t]. */
        val night: Float get() = from.night + (to.night - from.night) * t

        /** How much of the picture is [s], 0..1. */
        fun share(s: Sky): Float = (if (from == s) 1f - t else 0f) + (if (to == s) t else 0f)

        companion object {
            fun plain(s: Sky) = SkyMix(s, s, 0f)
        }
    }

    /** At or below this sun altitude (degrees) the Auto sky is all Night. */
    const val NIGHT_ALT = -12.0
    /** Night has become all Twilight at this sun altitude (degrees). */
    const val TWILIGHT_ALT = -4.0
    /** Twilight has become all Golden at this sun altitude (degrees). */
    const val GOLDEN_ALT = 4.0
    /** At or above this sun altitude (degrees) the Auto sky is all day. */
    const val DAY_ALT = 16.0
    /** Dawn blends into Dusk while the sun's arc progress goes from [NOON_FROM] to [NOON_TO]. */
    const val NOON_FROM = 0.40
    const val NOON_TO = 0.60
    /** Without a place, the altitude by the clock is this times sin(pi * (minute - 06:00) / 12 h): about 0.22 degree a minute at the horizon (the sun at latitude 7 in December climbs about 0.23), so each 8-degree blend round the horizon takes about 36 minutes. */
    const val CLOCK_ALT = 50.0

    /**
     * The Auto sky for the [sun], always two skies at most, each step t linear in altitude and the same on the way down:
     * Night at or below [NIGHT_ALT]; Night into Twilight up to [TWILIGHT_ALT]; Twilight into Golden up to [GOLDEN_ALT];
     * Golden into the day sky (Dawn before the highest point, Dusk after it) up to [DAY_ALT]. Above that, while the arc
     * progress runs from [NOON_FROM] to [NOON_TO], Dawn blends into Dusk; otherwise the plain day sky. The low blends win
     * when both apply (only where the sun stays under [DAY_ALT] at noon, far from the tropics).
     */
    fun mix(sun: SunState): SkyMix {
        val day = if (sun.morning) Sky.DAWN else Sky.DUSK
        val a = sun.altitude
        if (a <= NIGHT_ALT) return SkyMix.plain(Sky.NIGHT)
        if (a < TWILIGHT_ALT) return SkyMix(Sky.NIGHT, Sky.TWILIGHT, ((a - NIGHT_ALT) / (TWILIGHT_ALT - NIGHT_ALT)).toFloat())
        if (a < GOLDEN_ALT) return SkyMix(Sky.TWILIGHT, Sky.GOLDEN, ((a - TWILIGHT_ALT) / (GOLDEN_ALT - TWILIGHT_ALT)).toFloat())
        if (a < DAY_ALT) return SkyMix(Sky.GOLDEN, day, ((a - GOLDEN_ALT) / (DAY_ALT - GOLDEN_ALT)).toFloat())
        val p = sun.progress ?: return SkyMix.plain(day)
        if (p <= NOON_FROM) return SkyMix.plain(Sky.DAWN)
        if (p >= NOON_TO) return SkyMix.plain(Sky.DUSK)
        return SkyMix(Sky.DAWN, Sky.DUSK, ((p - NOON_FROM) / (NOON_TO - NOON_FROM)).toFloat())
    }

    /**
     * The sun at [utcMs] (local [minuteOfDay]) from [lat], [lon]; without a place by the clock: up 06:00 to 18:00 as in
     * [SkyBodies.sunByClock], altitude [CLOCK_ALT] x sin(pi (minute - 360) / 720), negative before 06:00 and after 18:00.
     */
    fun sunState(utcMs: Long, minuteOfDay: Int, lat: Double?, lon: Double?): SunState {
        if (lat == null || lon == null) {
            val m = ((minuteOfDay % 1440) + 1440) % 1440
            val alt = CLOCK_ALT * Math.sin(Math.PI * (m - 360) / 720.0)
            return SunState(alt, m < 720, SkyBodies.sunByClock(m)?.progress)
        }
        val p = SkyBodies.sunPlace(utcMs, lat, lon)
        return SunState(p.altitude, p.hourAngle < 0, SkyBodies.sun(utcMs, lat, lon)?.progress)
    }

    /** The sky to draw for a saved [choice]: Auto mixes by the [sun]; every fixed choice is its plain sky. */
    fun mixFor(choice: SkyChoice, sun: SunState): SkyMix =
        if (choice == SkyChoice.AUTO) mix(sun) else SkyMix.plain(resolve(choice, 0))

    /** The next choice in the order auto, dusk, night, dawn, dark, then auto again. */
    fun next(choice: SkyChoice): SkyChoice {
        val all = SkyChoice.values()
        return all[(choice.ordinal + 1) % all.size]
    }
}
