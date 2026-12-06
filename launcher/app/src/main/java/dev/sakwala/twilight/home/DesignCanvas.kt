package dev.sakwala.twilight.home

/**
 * Twilight's fixed design canvas: every screen is laid out on 1280 x 720 dp (a 1920 x 1080 display at
 * density 240), whatever density the TV reports. Pure; runs on the JVM. [DesignContext] applies it.
 */
object DesignCanvas {
    const val WIDTH_DP = 1280
    const val HEIGHT_DP = 720
    private const val BASE_DPI = 160

    /**
     * The density (dpi) that makes a [widthPx] x [heightPx] screen [WIDTH_DP] wide, lowered when needed so that
     * it is at least [HEIGHT_DP] high (a screen narrower than 16:9 then gets a canvas wider than 1280 dp, never
     * shorter than 720 dp). Rounded down, so neither side ever falls below the canvas. [fallback] for a size
     * that is zero or negative (or too small for any density).
     */
    fun densityDpi(widthPx: Int, heightPx: Int, fallback: Int): Int {
        if (widthPx <= 0 || heightPx <= 0) return fallback
        val byWidth = widthPx.toLong() * BASE_DPI / WIDTH_DP
        val byHeight = heightPx.toLong() * BASE_DPI / HEIGHT_DP
        val dpi = minOf(byWidth, byHeight)
        return if (dpi <= 0) fallback else dpi.toInt()
    }
}
