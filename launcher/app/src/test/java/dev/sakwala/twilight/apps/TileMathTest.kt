package dev.sakwala.twilight.apps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TileMathTest {
    private fun luma(c: Int): Float =
        (0.2126f * ((c shr 16) and 0xFF) + 0.7152f * ((c shr 8) and 0xFF) + 0.0722f * (c and 0xFF)) / 255f

    @Test
    fun darkenCapsBrightColoursAndKeepsHue() {
        val out = TileMath.darken(0xFFFFFF00.toInt()) // yellow
        assertTrue(luma(out) <= 0.1801f)
        assertEquals(0xFF, out ushr 24)
        assertEquals((out shr 16) and 0xFF, (out shr 8) and 0xFF) // r == g stays
        assertEquals(0, out and 0xFF)
    }

    @Test
    fun darkenLeavesDarkColoursAlone() {
        assertEquals(0xFF102030.toInt(), TileMath.darken(0xFF102030.toInt()))
    }

    @Test
    fun darkenWhiteIsReadable() {
        assertTrue(luma(TileMath.darken(0xFFFFFFFF.toInt())) <= 0.1801f)
    }

    @Test
    fun darkenBlackFallsBack() {
        assertEquals(TileMath.FALLBACK_TILE, TileMath.darken(0xFF000000.toInt()))
    }

    @Test
    fun averageIgnoresTransparentPixels() {
        val px = intArrayOf(0xFFFF0000.toInt(), 0xFF0000FF.toInt(), 0x00FFFFFF, 0x10123456)
        assertEquals(0xFF7F007F.toInt(), TileMath.averageOpaque(px))
    }

    @Test
    fun averageOfNothingOpaqueIsNull() {
        assertNull(TileMath.averageOpaque(intArrayOf(0x00112233, 0x20FFFFFF)))
        assertEquals(TileMath.FALLBACK_TILE, TileMath.tileColor(intArrayOf(0)))
    }
}
