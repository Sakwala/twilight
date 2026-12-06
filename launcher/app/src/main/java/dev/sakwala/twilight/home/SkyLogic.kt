package dev.sakwala.twilight.home

/** The four skies of the home screen. */
enum class Sky { DUSK, NIGHT, DAWN, DARK }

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

    /** The next choice in the order auto, dusk, night, dawn, dark, then auto again. */
    fun next(choice: SkyChoice): SkyChoice {
        val all = SkyChoice.values()
        return all[(choice.ordinal + 1) % all.size]
    }
}
