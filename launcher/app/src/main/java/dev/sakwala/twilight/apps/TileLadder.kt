package dev.sakwala.twilight.apps

import dev.sakwala.twilight.home.LookChoice
import dev.sakwala.twilight.home.LookSteps

/**
 * The five colours of one app's tile: two dark shades, a light tint, a mid fill and a bright glow. Opaque ARGB.
 * [icon] is the idle glyph's colour (the light tint unless a lighter look needs another to stay readable);
 * [iconFocused] the focused glyph's, null for the design's white (resource `tile_glyph_focused`).
 */
data class Ladder(
    val dark1: Int, val dark2: Int, val light: Int, val mid: Int, val bright: Int,
    val icon: Int = light, val iconFocused: Int? = null,
)

/** Pure colour ladder from the colour [TileMath.tileColor] extracts; no Android calls. */
object TileLadder {
    /** Below this saturation a colour counts as grey. */
    const val GREY_SATURATION = 0.12f

    /** The least contrast of a tile's glyph (a line icon or a large letter) against the fill behind it. */
    const val ICON_CONTRAST = 3.0

    const val WHITE = 0xFFFFFFFF.toInt()

    /** Lightness of the dark glyph a light tile falls back to. */
    private const val DARK_GLYPH = 0.13f

    /**
     * The ladder for [base]: hue kept, saturation and lightness set on the steps of [look] (Deep: the design's).
     * Grey or missing: [neutral], lifted to [look].
     */
    fun of(base: Int?, neutral: Ladder, look: LookChoice = LookChoice.DEEP): Ladder {
        if (base == null) return lift(neutral, look)
        val hsl = toHsl(base)
        if (hsl[1] < GREY_SATURATION) return lift(neutral, look)
        val h = hsl[0]
        val sat = hsl[1].coerceIn(0.55f, 1f)
        val st = look.steps
        if (st != null) return build(h, maxOf(st.minSat, sat), fromHsl(h, 1f, st.tint), st)
        return Ladder(
            dark1 = fromHsl(h, sat, 0.20f),
            dark2 = fromHsl(h, sat, 0.28f),
            light = fromHsl(h, 1f, 0.78f),
            mid = fromHsl(h, sat, 0.44f),
            bright = fromHsl(h, minOf(1f, sat + 0.2f), 0.58f),
        )
    }

    /** A ladder made for Deep (a design row from resources, or the neutral one) redrawn on the steps of [look]; Deep returns it as it is. */
    fun lift(l: Ladder, look: LookChoice): Ladder {
        val st = look.steps ?: return l
        val hsl = toHsl(l.mid)
        val sat = if (hsl[1] < GREY_SATURATION) hsl[1] else maxOf(st.minSat, hsl[1])
        return build(hsl[0], sat, l.light, st)
    }

    private fun build(h: Float, sat: Float, light: Int, st: LookSteps): Ladder {
        val grey = sat < GREY_SATURATION
        val dark1 = fromHsl(h, sat, st.dark1)
        val dark2 = fromHsl(h, sat, st.dark2)
        val mid = fromHsl(h, if (grey) sat else minOf(1f, sat + 0.1f), st.mid)
        val bright = fromHsl(h, if (grey) sat else minOf(1f, sat + 0.2f), st.bright)
        val dark = fromHsl(h, sat, DARK_GLYPH)
        return Ladder(
            dark1, dark2, light, mid, bright,
            icon = readable(listOf(light, WHITE, dark), dark1, dark2),
            iconFocused = readable(listOf(WHITE, dark), mid, mid),
        )
    }

    /** The first of [choices] with at least [ICON_CONTRAST] against both [a] and [b]; if none, the one with the most. */
    private fun readable(choices: List<Int>, a: Int, b: Int): Int {
        fun worst(c: Int) = minOf(contrast(c, a), contrast(c, b))
        return choices.firstOrNull { worst(it) >= ICON_CONTRAST } ?: choices.maxByOrNull { worst(it) }!!
    }

    /** WCAG relative luminance of an opaque colour. */
    fun luminance(argb: Int): Double {
        fun ch(v: Int): Double {
            val c = v / 255.0
            return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * ch((argb shr 16) and 0xFF) + 0.7152 * ch((argb shr 8) and 0xFF) + 0.0722 * ch(argb and 0xFF)
    }

    /** WCAG contrast ratio of two opaque colours, 1..21. */
    fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    /** [top] (any alpha) laid over the opaque [under]. */
    fun over(top: Int, under: Int): Int {
        val a = (top ushr 24) / 255f
        fun mix(s: Int) = Math.round(((top shr s) and 0xFF) * a + ((under shr s) and 0xFF) * (1f - a))
        return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    /** Hue 0..360, saturation 0..1, lightness 0..1. */
    fun toHsl(argb: Int): FloatArray {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val l = (max + min) / 2f
        val d = max - min
        if (d < 1e-6f) return floatArrayOf(0f, 0f, l)
        val s = d / (1f - Math.abs(2f * l - 1f))
        val h = when (max) {
            r -> ((g - b) / d) % 6f
            g -> (b - r) / d + 2f
            else -> (r - g) / d + 4f
        } * 60f
        return floatArrayOf(if (h < 0f) h + 360f else h, s.coerceIn(0f, 1f), l)
    }

    fun fromHsl(h: Float, s: Float, l: Float): Int {
        val c = (1f - Math.abs(2f * l - 1f)) * s
        val hp = (((h % 360f) + 360f) % 360f) / 60f
        val x = c * (1f - Math.abs(hp % 2f - 1f))
        val (r1, g1, b1) = when (hp.toInt()) {
            0 -> Triple(c, x, 0f)
            1 -> Triple(x, c, 0f)
            2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c)
            4 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val m = l - c / 2f
        fun ch(v: Float) = Math.round((v + m) * 255f).coerceIn(0, 255)
        return (0xFF shl 24) or (ch(r1) shl 16) or (ch(g1) shl 8) or ch(b1)
    }
}
