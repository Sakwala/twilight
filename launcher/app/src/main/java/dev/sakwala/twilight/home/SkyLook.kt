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
