// Portions of this file are translated to Kotlin from cleanyourtv
// (https://github.com/Gathin23/cleanyourtv), AppAdapter.java (isBannerShaped), MIT licence,
// Copyright (c) 2026 Gathin. See THIRD_PARTY_NOTICES.md for the full licence text.
package dev.sakwala.twilight.apps

/** Pure helpers for tile art; no Android calls so they run on the JVM. */
object TileMath {
    /** Colour used when an icon has no opaque pixel to average. */
    const val FALLBACK_TILE = 0xFF1E2A36.toInt()

    /** Highest perceived brightness (0..1, gamma-encoded) the tile colour may have. */
    private const val MAX_LUMA = 0.18f

    /** Average colour (opaque ARGB) of the pixels whose alpha is at least 128, or null when there are none. */
    fun averageOpaque(pixels: IntArray): Int? {
        var r = 0L; var g = 0L; var b = 0L; var n = 0L
        for (p in pixels) {
            if ((p ushr 24) < 128) continue
            r += (p shr 16) and 0xFF
            g += (p shr 8) and 0xFF
            b += p and 0xFF
            n++
        }
        if (n == 0L) return null
        return pack((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
    }

    /**
     * Darkens [argb] so white text and the icon stay readable on it: the colour keeps its hue but its
     * perceived brightness is capped at [MAX_LUMA]. Always returns an opaque colour; pure black becomes
     * [FALLBACK_TILE] so the tile stays distinguishable from the background.
     */
    fun darken(argb: Int): Int {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        val luma = (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f
        if (luma <= 0.02f) return FALLBACK_TILE
        val f = if (luma > MAX_LUMA) MAX_LUMA / luma else 1f
        return pack((r * f).toInt(), (g * f).toInt(), (b * f).toInt())
    }

    /** Tile colour for an icon's sampled pixels. */
    fun tileColor(pixels: IntArray): Int = averageOpaque(pixels)?.let { darken(it) } ?: FALLBACK_TILE

    private fun pack(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
}
