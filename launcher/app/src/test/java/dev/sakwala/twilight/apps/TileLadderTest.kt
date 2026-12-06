package dev.sakwala.twilight.apps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TileLadderTest {
    private val neutral = Ladder(0xFF33353B.toInt(), 0xFF474B52.toInt(), 0xFFBFC4CD.toInt(), 0xFF686D78.toInt(), 0xFF8C939E.toInt())

    @Test
    fun missingOrGreySourceGivesTheNeutralLadder() {
        assertEquals(neutral, TileLadder.of(null, neutral))
        assertEquals(neutral, TileLadder.of(0xFF2A2A2A.toInt(), neutral))
        assertEquals(neutral, TileLadder.of(TileMath.FALLBACK_TILE.let { 0xFF202020.toInt() }, neutral))
    }

    @Test
    fun hueIsKeptAndLightnessClimbs() {
        val base = 0xFF5F1B14.toInt() // the design's dark red
        val l = TileLadder.of(base, neutral)
        val h = TileLadder.toHsl(base)[0]
        for (c in listOf(l.dark1, l.dark2, l.light, l.mid, l.bright)) {
            assertEquals(h, TileLadder.toHsl(c)[0], 3f)
            assertEquals(0xFF, c ushr 24)
        }
        val lights = listOf(l.dark1, l.dark2, l.mid, l.bright, l.light).map { TileLadder.toHsl(it)[2] }
        assertEquals(lights.sorted(), lights)
    }

    @Test
    fun redLadderIsCloseToTheDesign() {
        val l = TileLadder.of(0xFF5F1B14.toInt(), neutral)
        fun near(a: Int, b: Int) = listOf(16, 8, 0).all { Math.abs(((a shr it) and 0xFF) - ((b shr it) and 0xFF)) <= 40 }
        assertTrue(near(l.dark1, 0xFF5F1B14.toInt()))
        assertTrue(near(l.light, 0xFFFFA393.toInt()))
        assertTrue(near(l.mid, 0xFFBE352A.toInt()))
    }

    @Test
    fun hslRoundTrips() {
        for (c in listOf(0xFF0076B8.toInt(), 0xFF26AD5E.toInt(), 0xFFE46A00.toInt())) {
            val h = TileLadder.toHsl(c)
            val back = TileLadder.fromHsl(h[0], h[1], h[2])
            for (s in listOf(16, 8, 0)) assertEquals(((c shr s) and 0xFF).toDouble(), ((back shr s) and 0xFF).toDouble(), 1.0)
        }
    }
}
