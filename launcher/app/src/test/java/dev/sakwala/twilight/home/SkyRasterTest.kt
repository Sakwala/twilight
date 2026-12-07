package dev.sakwala.twilight.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyRasterTest {
    private val bg = intArrayOf(0xFF04060E.toInt(), 0xFF0C1C38.toInt())
    private val stops = floatArrayOf(0f, 1f)

    @Test
    fun endsMatchTheStopColoursWithinTheDither() {
        val px = SkyRaster.render(8, 200, bg, stops, null, null, 0f, 0f, 0f, 0f)
        fun near(pixel: Int, colour: Int) {
            for (shift in intArrayOf(16, 8, 0)) {
                assertTrue(Math.abs(((pixel shr shift) and 0xFF) - ((colour shr shift) and 0xFF)) <= 1)
            }
            assertEquals(0xFF, pixel ushr 24)
        }
        near(px[0], bg[0])
        near(px[199 * 8], bg[1])
    }

    @Test
    fun aRowBetweenTwoLevelsMixesBothLevels() {
        // Blue runs 14..56 over 1080 rows: about 26 rows per level, so a row half way between two levels must hold both.
        val w = 64
        val px = SkyRaster.render(w, 1080, bg, stops, null, null, 0f, 0f, 0f, 0f)
        var mixed = 0
        for (y in 0 until 1080) {
            val blues = HashSet<Int>()
            for (x in 0 until w) blues.add(px[y * w + x] and 0xFF)
            // An offset DITHER_LEVELS wide touches at most that many levels plus one on either side of a row's colour.
            assertTrue(blues.size <= Math.ceil(SkyRaster.DITHER_LEVELS.toDouble()).toInt() + 1)
            if (blues.size >= 2) mixed++
        }
        assertTrue("rows that mix levels: $mixed", mixed > 900)
    }

    @Test
    fun glowLightensItsCentreAndLeavesTheOutsideAlone() {
        val glow = intArrayOf(0x80FFFFFF.toInt(), 0x00FFFFFF)
        val px = SkyRaster.render(100, 100, bg, stops, glow, floatArrayOf(0f, 1f), 50f, 50f, 20f, 20f)
        assertTrue((px[50 * 100 + 50] and 0xFF) > 100)
        assertTrue((px[50 * 100 + 5] and 0xFF) < 60)
    }

    @Test
    fun noiseStaysInRange() {
        for (y in 0 until 50) for (x in 0 until 50) assertTrue(SkyRaster.noise(x, y) in 0f..1f)
    }
}
