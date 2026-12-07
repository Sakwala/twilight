package dev.sakwala.twilight.home

import dev.sakwala.twilight.apps.TileLadder
import dev.sakwala.twilight.weather.WeatherKind
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class SkyLifeLogicTest {
    /** Distance between two phases on the circle. */
    private fun gap(a: Double, b: Double): Double { val d = Math.abs(a - b) % 1.0; return minOf(d, 1 - d) }

    private fun phaseAt(iso: String) = SkyLifeLogic.moonPhase(Instant.parse(iso).toEpochMilli())

    @Test fun referenceIsNewMoon() {
        assertEquals(0.0, phaseAt("2000-01-06T18:14:00Z"), 1e-9)
    }

    @Test fun knownFullMoon() {
        // Full moon 2024-01-25 17:54 UTC; the mean month is within about a day of the true one.
        assertEquals(0.5, phaseAt("2024-01-25T17:54:00Z"), 0.035)
        assertTrue(SkyLifeLogic.litFraction(phaseAt("2024-01-25T17:54:00Z")) > 0.98)
    }

    @Test fun knownNewMoon() {
        // New moon (total solar eclipse) 2024-04-08 18:21 UTC.
        assertTrue(gap(0.0, phaseAt("2024-04-08T18:21:00Z")) < 0.035)
        assertTrue(SkyLifeLogic.litFraction(phaseAt("2024-04-08T18:21:00Z")) < 0.02)
    }

    @Test fun phaseBeforeReferenceStaysInRange() {
        val p = phaseAt("1999-12-01T00:00:00Z")
        assertTrue(p >= 0.0 && p < 1.0)
    }

    @Test fun cloudsFollowCoverAndKind() {
        assertEquals(0, SkyLifeLogic.clouds(WeatherKind.PARTLY_CLOUDY, 19))
        assertEquals(2, SkyLifeLogic.clouds(WeatherKind.PARTLY_CLOUDY, 30))
        assertEquals(3, SkyLifeLogic.clouds(WeatherKind.RAIN, 70))
        assertEquals(SkyLifeLogic.MAX_CLOUDS, SkyLifeLogic.clouds(WeatherKind.CLEAR, 71))
        assertEquals(4, SkyLifeLogic.clouds(WeatherKind.CLOUDY, 10))
        assertEquals(SkyLifeLogic.MAX_CLOUDS, SkyLifeLogic.clouds(WeatherKind.FOG, 0))
        assertEquals(0, SkyLifeLogic.clouds(null, null))
        assertEquals(0, SkyLifeLogic.clouds(WeatherKind.CLEAR, null))
        assertEquals(4, SkyLifeLogic.clouds(WeatherKind.CLOUDY, null))
    }

    @Test fun rainGrowsWithTheKind() {
        val d = SkyLifeLogic.streaks(WeatherKind.DRIZZLE)
        val r = SkyLifeLogic.streaks(WeatherKind.RAIN)
        val t = SkyLifeLogic.streaks(WeatherKind.THUNDER)
        assertTrue(d in 1 until r && r < t && t <= SkyLifeLogic.MAX_STREAKS)
        assertEquals(0, SkyLifeLogic.streaks(WeatherKind.CLOUDY))
        assertEquals(0, SkyLifeLogic.streaks(null))
        assertTrue(SkyLifeLogic.rainSpeed(WeatherKind.DRIZZLE) < SkyLifeLogic.rainSpeed(WeatherKind.RAIN))
    }

    private val day = 0x30FFEEDD
    private val night = 0x269AAECB

    @Test fun deepCloudsAreAsBefore() {
        // What SkyLifeView drew before the looks had cloud strengths: the colour, half its alpha at 0.55, clear.
        for (cc in listOf(day, night)) {
            val half = ((cc ushr 24) / 2 shl 24) or (cc and 0x00FFFFFF)
            assertArrayEquals(intArrayOf(cc, half, cc and 0x00FFFFFF), SkyLifeLogic.cloudColors(cc, LookChoice.DEEP))
        }
        assertNull(SkyLifeLogic.shadeColors(LookChoice.DEEP))
    }

    @Test fun cloudsGrowStrongerDeepBrightVivid() {
        for (cc in listOf(day, night)) {
            val a = LookChoice.values().map { SkyLifeLogic.cloudColors(cc, it)[0] ushr 24 }
            assertTrue("$a", a[0] < a[1] && a[1] < a[2])
        }
        val s = LookChoice.values().map { (SkyLifeLogic.shadeColors(it)?.get(0) ?: 0) ushr 24 }
        assertTrue("$s", s[0] == 0 && s[0] < s[1] && s[1] < s[2])
    }

    /**
     * Over the stops behind the clock, date and weather, a lighter look's cloud (light over its shade, at the centre and
     * at 0.55 of the radius) leaves the text at least the contrast SkyLookTest asks for, or at least what the Deep-strength
     * cloud left on the same sky where that was already lower; the large clock always keeps 3:1.
     */
    @Test fun textStillReadsThroughTheClouds() {
        val skies = mapOf(
            "dusk" to (intArrayOf(0xFF0B1131.toInt(), 0xFF1C1946.toInt(), 0xFF3A1F4F.toInt(), 0xFF5A2448.toInt()) to floatArrayOf(0f, 0.45f, 0.72f, 1f)),
            "night" to (intArrayOf(0xFF04060E.toInt(), 0xFF081227.toInt(), 0xFF0C1C38.toInt()) to floatArrayOf(0f, 0.5f, 1f)),
            "dawn" to (intArrayOf(0xFF0D1736.toInt(), 0xFF232E5E.toInt(), 0xFF3F4473.toInt(), 0xFF594F7E.toInt()) to floatArrayOf(0f, 0.45f, 0.72f, 1f)),
        )
        fun secondary(bg: Int) = TileLadder.contrast(TileLadder.over(SkyLook.TEXT_SECONDARY, bg), bg)
        for (look in listOf(LookChoice.BRIGHT, LookChoice.VIVID)) for ((name, v) in skies) {
            val cc = if (name == "night") night else day
            val light = SkyLifeLogic.cloudColors(cc, look)
            val shade = SkyLifeLogic.shadeColors(look)!!
            val before = SkyLifeLogic.cloudColors(cc, LookChoice.DEEP)
            val stops = SkyLook.stops(v.first, v.second, look)
            for (i in stops.indices) if (v.second[i] <= SkyLook.TEXT_ZONE) for (k in 0..1) {
                val bg = stops[i]
                val now = TileLadder.over(light[k], TileLadder.over(shade[k], bg))
                val floor = minOf(SkyLook.SMALL_TEXT, secondary(TileLadder.over(before[k], bg)))
                assertTrue("$look $name $i $k ${secondary(now)} < $floor", secondary(now) >= floor)
                assertTrue("$look $name $i $k clock", TileLadder.contrast(SkyLook.TEXT, now) >= SkyLook.LARGE_TEXT)
            }
        }
    }
}
