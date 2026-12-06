package dev.sakwala.twilight.apps

/** The five colours of one app's tile: two dark shades, a light tint, a mid fill and a bright glow. Opaque ARGB. */
data class Ladder(val dark1: Int, val dark2: Int, val light: Int, val mid: Int, val bright: Int)

/** Pure colour ladder from the colour [TileMath.tileColor] extracts; no Android calls. */
object TileLadder {
    /** Below this saturation a colour counts as grey. */
    const val GREY_SATURATION = 0.12f

    /** The ladder for [base]: hue kept, saturation and lightness set on the design's steps. Grey or missing: [neutral]. */
    fun of(base: Int?, neutral: Ladder): Ladder {
        if (base == null) return neutral
        val hsl = toHsl(base)
        if (hsl[1] < GREY_SATURATION) return neutral
        val h = hsl[0]
        val sat = hsl[1].coerceIn(0.55f, 1f)
        return Ladder(
            dark1 = fromHsl(h, sat, 0.20f),
            dark2 = fromHsl(h, sat, 0.28f),
            light = fromHsl(h, 1f, 0.78f),
            mid = fromHsl(h, sat, 0.44f),
            bright = fromHsl(h, minOf(1f, sat + 0.2f), 0.58f),
        )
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
