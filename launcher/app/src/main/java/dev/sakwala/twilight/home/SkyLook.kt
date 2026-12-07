package dev.sakwala.twilight.home

import dev.sakwala.twilight.apps.TileLadder

/** Pure sky lift for the lighter looks; no Android calls so it runs on the JVM. The numbers are [LookChoice]'s. */
object SkyLook {
    /** The text colours drawn on the sky (res/values/colors.xml `text` and `text_secondary`). */
    const val TEXT = 0xFFF4F5F7.toInt()
    const val TEXT_SECONDARY = 0xB8F4F5F7.toInt()

    /** Gradient stops at or above this height (fraction from the top) sit behind the clock, date and weather. */
    const val TEXT_ZONE = 0.5f

    /** Stops at or above this height frame the large app name (it spans about 0.44..0.56 of the height). */
    const val NAME_ZONE = 0.72f

    /** The darkest light tint the name can wear on a lifted look: blue at the tint lightness 0.85. */
    const val NAME_WORST = 0xFFB3B3FF.toInt()

    /** The soft low-opacity navy shadow under text on the sky on the lighter looks, so it holds over a white cloud. */
    const val TEXT_SHADOW = 0x660A1433

    /**
     * The stronger navy shadow under the hero's kicker, large name and subtitle on every look (navy at 60 %), so they
     * hold over the sun and the moon, which are never dimmed behind text.
     */
    const val HERO_SHADOW = 0x990A1433.toInt()

    /** The secondary text colour on [look]: Deep's dimmed white, full white on the lighter looks (their clouds are white). */
    fun secondaryText(look: LookChoice): Int = if (look.steps == null) TEXT_SECONDARY else TEXT

    /** The shadow colour under text on the sky on [look]; 0 (none) on Deep. */
    fun textShadow(look: LookChoice): Int = if (look.steps == null) 0 else TEXT_SHADOW

    const val SMALL_TEXT = 4.5
    const val LARGE_TEXT = 3.0

    /** Lightness given back per try when a lifted stop would no longer carry its text. */
    private const val STEP_DOWN = 0.005f

    /**
     * The twilight sky's colours, top, middle (0.5) and the horizon line ([HOUR_STOPS]), held below the line: near-black
     * navy, blue, then a dusky purple low down.
     */
    val TWILIGHT_COLORS = intArrayOf(0xFF0B1430.toInt(), 0xFF1D2C58.toInt(), 0xFF4E3E6C.toInt(), 0xFF4E3E6C.toInt())

    /** The golden hour's sky at [HOUR_STOPS]: deep blue at the top, a rose-violet middle, orange on the horizon line. */
    val GOLDEN_COLORS = intArrayOf(0xFF1A3870.toInt(), 0xFF725C86.toInt(), 0xFFEE7A44.toInt(), 0xFFEE7A44.toInt())

    /** Where the twilight and golden-hour colours sit: top, middle, the horizon line ([SkyLifeLogic.ARC_BASE]), the foot. */
    val HOUR_STOPS = floatArrayOf(0f, 0.5f, SkyLifeLogic.ARC_BASE, 1f)

    /** [HOUR_STOPS] with the horizon line moved down by [shift] ([SkyLifeLogic.groundShift]); [HOUR_STOPS] itself for 0. */
    fun hourStops(shift: Float): FloatArray =
        if (shift == 0f) HOUR_STOPS else floatArrayOf(0f, 0.5f, SkyLifeLogic.ARC_BASE + shift, 1f)

    /**
     * Sky [s]'s gradient [colors] at [positions] as drawn on [look]. [Sky.TWILIGHT] and [Sky.GOLDEN] are drawn as they are
     * on every look: the lift steers violet to magenta into blue and raises the lightness, which would take away the purple,
     * rose and orange these two skies exist for (and their light stops already carry white text where text sits).
     */
    fun skyStops(s: Sky, colors: IntArray, positions: FloatArray, look: LookChoice): IntArray =
        if (s == Sky.TWILIGHT || s == Sky.GOLDEN) colors else stops(colors, positions, look)

    /** The gradient [colors] at [positions] drawn for [look]: Deep returns [colors] itself. */
    fun stops(colors: IntArray, positions: FloatArray, look: LookChoice): IntArray {
        val st = look.steps ?: return colors
        return IntArray(colors.size) { i -> lift(colors[i], st, positions[i] <= TEXT_ZONE, positions[i] <= NAME_ZONE, positions[i]) }
    }

    /** The hue a stop at height [pos] (0 top, 1 foot) is drawn with: violet to magenta steered into [SkyHue]'s blue. */
    fun hue(h: Float, pos: Float, sh: SkyHue): Float =
        if (h >= sh.from && h <= sh.to) sh.top + (sh.bottom - sh.top) * pos.coerceIn(0f, 1f) else h

    /**
     * The horizon glow's colours for [look]: Deep returns [colors] itself; a warm glow (orange, peach) keeps
     * [SkyHue.glowKeep] of its alpha and moves [SkyHue.glowWhite] towards [SkyHue.glowTo]; a cool glow stays.
     */
    fun glow(colors: IntArray, look: LookChoice): IntArray {
        val sh = look.steps?.sky ?: return colors
        return IntArray(colors.size) { i ->
            val c = colors[i]
            val h = TileLadder.toHsl(c or 0xFF000000.toInt())[0]
            if (h > 60f && h < 330f) return@IntArray c
            fun ch(s: Int) = Math.round(((c shr s) and 0xFF) * (1 - sh.glowWhite) + ((sh.glowTo shr s) and 0xFF) * sh.glowWhite)
            val a = Math.round(((c ushr 24) and 0xFF) * sh.glowKeep)
            (a shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
        }
    }

    /**
     * One stop lifted: hue steered into blue ([hue]), HSL lightness times the factor, at least the floor, at most the cap, saturation raised; then
     * lowered again until the text on it reads (small secondary text in the text zone, the name's tint in the name zone,
     * large white text everywhere).
     */
    fun lift(argb: Int, st: LookSteps, textZone: Boolean, nameZone: Boolean, pos: Float = 0f): Int {
        val hsl = TileLadder.toHsl(argb)
        hsl[0] = hue(hsl[0], pos, st.sky)
        val l = hsl[2]
        val s = minOf(1f, hsl[1] + st.skySat)
        var target = maxOf(l, minOf(st.skyCap, maxOf(l * st.skyLift, st.skyFloor)))
        var out = TileLadder.fromHsl(hsl[0], s, target)
        while (target > l && !reads(out, textZone, nameZone)) {
            target = maxOf(l, target - STEP_DOWN)
            out = TileLadder.fromHsl(hsl[0], s, target)
        }
        return (argb and 0xFF000000.toInt()) or (out and 0x00FFFFFF)
    }

    /** True when the screen's text reads on the opaque [bg]. */
    fun reads(bg: Int, textZone: Boolean, nameZone: Boolean): Boolean {
        val o = bg or 0xFF000000.toInt()
        if (TileLadder.contrast(TEXT, o) < LARGE_TEXT) return false
        if (textZone && TileLadder.contrast(TileLadder.over(TEXT_SECONDARY, o), o) < SMALL_TEXT) return false
        return !nameZone || TileLadder.contrast(NAME_WORST, o) >= LARGE_TEXT
    }
}
