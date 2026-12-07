package dev.sakwala.twilight.home

/** How strong the glow wash is. The strengths are resources; this is only the order and the saved key. */
enum class GlowChoice(val key: String) {
    OFF("off"), SOFT("soft"), NORMAL("normal"), STRONG("strong");

    companion object {
        /** The choice saved under [key]; anything unknown (or null) is [NORMAL]. */
        fun parse(key: String?): GlowChoice = values().firstOrNull { it.key == key } ?: NORMAL

        /** Off, soft, normal, strong, then off again. */
        fun next(choice: GlowChoice): GlowChoice = values()[(choice.ordinal + 1) % values().size]
    }
}

/** The accent colour of focus rings, focused chips and buttons, and the chip hero name. The colours are resources. */
enum class AccentChoice(val key: String) {
    WARM("warm"), ICE("ice"), AMBER("amber");

    companion object {
        /** The choice saved under [key]; anything unknown (or null) is [WARM]. */
        fun parse(key: String?): AccentChoice = values().firstOrNull { it.key == key } ?: WARM

        /** Warm white, ice blue, amber, then warm white again. */
        fun next(choice: AccentChoice): AccentChoice = values()[(choice.ordinal + 1) % values().size]
    }
}

/** How the home screen shows what is playing: a card in the bottom-right corner, a mark on the app's tile, both, or nothing. */
enum class NowPlayingMode(val key: String) {
    CARD("card"), TILE("tile"), BOTH("both"), OFF("off");

    companion object {
        /** The choice saved under [key]; anything unknown (or null) is [BOTH]. */
        fun parse(key: String?): NowPlayingMode = values().firstOrNull { it.key == key } ?: BOTH

        /** Card, on the tile, both, off, then card again. */
        fun next(choice: NowPlayingMode): NowPlayingMode = values()[(choice.ordinal + 1) % values().size]
    }
}

/**
 * The numbers of one lighter look: tile fills (HSL lightness of the unfocused gradient's two ends and of the focused
 * fill and glow), the least saturation of a coloured tile, the lightness of the light tint (idle glyph and the large app
 * name, lighter than the design's 0.78 so the name reads on the lighter sky), and the sky's lift (lightness factor, a floor so night's
 * near-black becomes a deep blue, a ceiling, and a saturation added), then the clouds: the opacity of a cloud's whitest
 * point on the daytime skies (dawn, dusk; white) and at night (a cool light white), at most [SkyLifeLogic.PEAK_CAP].
 */
class LookSteps(
    val dark1: Float, val dark2: Float, val mid: Float, val bright: Float, val minSat: Float, val tint: Float,
    val skyLift: Float, val skyFloor: Float, val skyCap: Float, val skySat: Float,
    val cloudDay: Float = 0f, val cloudNight: Float = 0f,
    val sky: SkyHue = SkyHue.NONE,
)

/**
 * How a lighter look turns the sky blue: a gradient stop whose hue lies in [from]..[to] (indigo, violet, plum, magenta;
 * lifted, they read purple) takes the blue [top] at the top of the screen through [bottom] at the foot (towards cyan),
 * so each sky keeps a gradient; stops already blue keep their hue. A warm horizon glow keeps [glowKeep] of its alpha and
 * moves [glowWhite] of the way to the pale warm white [glowTo], so where it meets the blue no lilac band forms.
 */
class SkyHue(
    val from: Float, val to: Float, val top: Float, val bottom: Float,
    val glowKeep: Float, val glowWhite: Float, val glowTo: Int = 0xFFF6EC,
) {
    companion object {
        /** Deep: hues and glow as designed. */
        val NONE = SkyHue(0f, -1f, 0f, 0f, 1f, 0f)
    }
}

/** The lighter looks' blue sky (owner, 2026-12-07: lifted indigo and plum "looks purplish"; the TV photo is blue to cyan-blue). */
private val BLUE_SKY = SkyHue(from = 226f, to = 330f, top = 222f, bottom = 205f, glowKeep = 0.6f, glowWhite = 0.65f)

/**
 * How light the home screen draws: [DEEP] is the original dark design (no steps: every colour as it is), [BRIGHT] and
 * [VIVID] lift tiles and sky for TVs that are watched as they are. All three levels' numbers live here.
 */
enum class LookChoice(val key: String, val steps: LookSteps?) {
    DEEP("deep", null),
    BRIGHT("bright", LookSteps(0.34f, 0.42f, 0.50f, 0.62f, 0.60f, 0.85f, 1.6f, 0.14f, 0.56f, 0.06f, 0.28f, 0.21f, BLUE_SKY)),
    VIVID("vivid", LookSteps(0.44f, 0.52f, 0.60f, 0.70f, 0.65f, 0.85f, 2.2f, 0.20f, 0.62f, 0.10f, 0.34f, 0.25f, BLUE_SKY));

    companion object {
        /** The choice saved under [key]; anything unknown (or null) is [VIVID], the default since the owner chose it on 2026-12-07. */
        fun parse(key: String?): LookChoice = values().firstOrNull { it.key == key } ?: VIVID

        /** Deep, bright, vivid, then deep again. */
        fun next(choice: LookChoice): LookChoice = values()[(choice.ordinal + 1) % values().size]
    }
}
