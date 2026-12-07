package dev.sakwala.twilight.home

/**
 * Renders the sky's gradients pixel by pixel with dithering, as plain numbers (no Android types, so it
 * runs on the JVM). Why: the sky's colours are very dark and close together, so a gradient drawn by the
 * graphics system crosses the whole screen in a few dozen brightness steps, which shows as wide horizontal
 * bars. Here each pixel's exact (fractional) colour is known before it is rounded to one of the 256 levels,
 * and a tiny position-dependent offset decides which way it rounds. Neighbouring bars then blend into each
 * other, with a variation of about one level, far finer than a grain layer.
 */
object SkyRaster {
    /**
     * Width of the rounding offset in levels: 1 is the classic amount; a little more hides bars the panel adds itself.
     * The sky is rendered at half size and scaled up with filtering, which averages neighbouring pixels and keeps about
     * 0.6 of the offset's spread, so it is 2.4 (was 1.5 at full size): about 1.5 levels on screen.
     */
    const val DITHER_LEVELS = 2.4f

    /** A position-dependent value in 0..1 that looks even and unpatterned ("interleaved gradient noise"). */
    fun noise(x: Int, y: Int): Float {
        val f = 0.06711056f * x + 0.00583715f * y
        val g = 52.9829189f * (f - Math.floor(f.toDouble()).toFloat())
        return g - Math.floor(g.toDouble()).toFloat()
    }

    /** Where [t] falls between colour stops: fills [out] with the index of the lower stop and the fraction towards the next. */
    private fun segment(stops: FloatArray, t: Float, out: FloatArray) {
        val last = stops.size - 1
        if (t <= stops[0]) { out[0] = 0f; out[1] = 0f; return }
        if (t >= stops[last]) { out[0] = (last - 1).coerceAtLeast(0).toFloat(); out[1] = if (last == 0) 0f else 1f; return }
        var i = 0
        while (i < last - 1 && t > stops[i + 1]) i++
        val span = stops[i + 1] - stops[i]
        out[0] = i.toFloat()
        out[1] = if (span <= 0f) 0f else (t - stops[i]) / span
    }

    /**
     * [width] x [height] opaque ARGB pixels: a top-to-bottom gradient of [bg] at [bgStops], with an optional
     * elliptical glow of translucent [glow] colours at [glowStops] laid over it (centre and radii in pixels).
     */
    fun render(
        width: Int, height: Int,
        bg: IntArray, bgStops: FloatArray,
        glow: IntArray?, glowStops: FloatArray?,
        glowCx: Float, glowCy: Float, glowRx: Float, glowRy: Float,
    ): IntArray {
        val out = IntArray(width * height)
        val seg = FloatArray(2)
        val hasGlow = glow != null && glowStops != null && glowRx > 0f && glowRy > 0f
        // The glow's colour stops as separate channels, alpha as 0..1.
        val n = glow?.size ?: 0
        val ga = FloatArray(n) { ((glow!![it] ushr 24) and 0xFF) / 255f }
        val gr = FloatArray(n) { ((glow!![it] shr 16) and 0xFF).toFloat() }
        val gg = FloatArray(n) { ((glow!![it] shr 8) and 0xFF).toFloat() }
        val gb = FloatArray(n) { (glow!![it] and 0xFF).toFloat() }
        for (y in 0 until height) {
            segment(bgStops, if (height <= 1) 0f else y / (height - 1f), seg)
            val i = seg[0].toInt()
            val f = seg[1]
            val c0 = bg[i]
            val c1 = bg[minOf(i + 1, bg.size - 1)]
            val rowR = ((c0 shr 16) and 0xFF) * (1 - f) + ((c1 shr 16) and 0xFF) * f
            val rowG = ((c0 shr 8) and 0xFF) * (1 - f) + ((c1 shr 8) and 0xFF) * f
            val rowB = (c0 and 0xFF) * (1 - f) + (c1 and 0xFF) * f
            val dy = if (hasGlow) (y - glowCy) / glowRy else 0f
            val base = y * width
            for (x in 0 until width) {
                var r = rowR
                var g = rowG
                var b = rowB
                if (hasGlow) {
                    val dx = (x - glowCx) / glowRx
                    val d2 = dx * dx + dy * dy
                    if (d2 < 1f) {
                        segment(glowStops!!, Math.sqrt(d2.toDouble()).toFloat(), seg)
                        val k = seg[0].toInt()
                        val q = seg[1]
                        val k1 = minOf(k + 1, n - 1)
                        val a = ga[k] * (1 - q) + ga[k1] * q
                        if (a > 0f) {
                            r += (gr[k] * (1 - q) + gr[k1] * q - r) * a
                            g += (gg[k] * (1 - q) + gg[k1] * q - g) * a
                            b += (gb[k] * (1 - q) + gb[k1] * q - b) * a
                        }
                    }
                }
                val d = (noise(x, y) - 0.5f) * DITHER_LEVELS + 0.5f
                out[base + x] = (0xFF shl 24) or (level(r + d) shl 16) or (level(g + d) shl 8) or level(b + d)
            }
        }
        return out
    }

    private fun level(v: Float): Int = v.toInt().coerceIn(0, 255)
}
