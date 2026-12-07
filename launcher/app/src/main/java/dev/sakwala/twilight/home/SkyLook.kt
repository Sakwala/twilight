package dev.sakwala.twilight.home

import dev.sakwala.twilight.apps.TileLadder

/** Pure sky lift for the lighter looks; no Android calls so it runs on the JVM. The numbers are [LookChoice]'s. */
object SkyLook {
    /** The text colours drawn on the sky (res/values/colors.xml `text` and `text_secondary`). */
    const val TEXT = 0xFFF4F5F7.toInt()
    const val TEXT_SECONDARY = 0xB8F4F5F7.toInt()

    /** Gradient stops at or above this height (fraction from the top) sit behind the clock, date and weather. */
    const val TEXT_ZONE = 0.5f

    const val SMALL_TEXT = 4.5
    const val LARGE_TEXT = 3.0

    /** Lightness given back per try when a lifted stop would no longer carry its text. */
    private const val STEP_DOWN = 0.005f

    /** The gradient [colors] at [positions] drawn for [look]: Deep returns [colors] itself. */
    fun stops(colors: IntArray, positions: FloatArray, look: LookChoice): IntArray {
        val st = look.steps ?: return colors
        return IntArray(colors.size) { i -> lift(colors[i], st, positions[i] <= TEXT_ZONE) }
    }

    /**
     * One stop lifted: HSL lightness times the factor, at least the floor, at most the cap, saturation raised; then
     * lowered again until the text behind it reads (small secondary text in the text zone, large white text elsewhere).
     */
    fun lift(argb: Int, st: LookSteps, textZone: Boolean): Int {
        val hsl = TileLadder.toHsl(argb)
        val l = hsl[2]
        val s = minOf(1f, hsl[1] + st.skySat)
        var target = maxOf(l, minOf(st.skyCap, maxOf(l * st.skyLift, st.skyFloor)))
        var out = TileLadder.fromHsl(hsl[0], s, target)
        while (target > l && !reads(out, textZone)) {
            target = maxOf(l, target - STEP_DOWN)
            out = TileLadder.fromHsl(hsl[0], s, target)
        }
        return (argb and 0xFF000000.toInt()) or (out and 0x00FFFFFF)
    }

    /** True when the screen's text reads on the opaque [bg]. */
    fun reads(bg: Int, textZone: Boolean): Boolean {
        val o = bg or 0xFF000000.toInt()
        return if (textZone) TileLadder.contrast(TileLadder.over(TEXT_SECONDARY, o), o) >= SMALL_TEXT
        else TileLadder.contrast(TEXT, o) >= LARGE_TEXT
    }
}
