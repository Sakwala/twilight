package dev.sakwala.twilight.home

import dev.sakwala.twilight.weather.WeatherKind
import org.junit.Assert.assertEquals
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
}
