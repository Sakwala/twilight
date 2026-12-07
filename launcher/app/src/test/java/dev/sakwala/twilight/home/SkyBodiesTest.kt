package dev.sakwala.twilight.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class SkyBodiesTest {
    private fun ms(iso: String) = Instant.parse(iso).toEpochMilli()
    private val min = 60_000L
    private val day = 86_400_000L

    /** Distance between two angles in degrees. */
    private fun apart(a: Double, b: Double): Double { val d = Math.abs(a - b) % 360.0; return minOf(d, 360.0 - d) }

    @Test fun sunDeclinationAtEquinoxAndSolstices() {
        assertEquals(0.0, SkyBodies.sunPlace(ms("2026-03-20T14:46:00Z"), 0.0, 0.0).declination, 0.5)
        assertEquals(23.44, SkyBodies.sunPlace(ms("2026-06-21T08:25:00Z"), 0.0, 0.0).declination, 0.5)
        assertEquals(-23.44, SkyBodies.sunPlace(ms("2026-12-21T20:50:00Z"), 0.0, 0.0).declination, 0.5)
    }

    private fun checkSunDay(date: String, lon: Double, shiftMin: Long) {
        val noon = ms("${date}T12:00:00Z") - shiftMin * min
        val top = SkyBodies.sun(noon, 0.0, lon)
        assertNotNull(top)
        assertEquals("$date noon at $lon", 0.5, top!!.progress, 0.02)
        assertEquals(1.0, top.height, 0.01)
        val rise = SkyBodies.sun(noon - 345 * min, 0.0, lon)
        assertNotNull("$date 06:15 at $lon", rise)
        assertTrue("$date 06:15 at $lon: ${rise!!.progress}", rise.progress < 0.05)
        assertNull("$date 05:45 at $lon", SkyBodies.sun(noon - 375 * min, 0.0, lon))
        val set = SkyBodies.sun(noon + 345 * min, 0.0, lon)
        assertNotNull("$date 17:45 at $lon", set)
        assertTrue("$date 17:45 at $lon: ${set!!.progress}", set.progress > 0.95)
        assertNull("$date 18:15 at $lon", SkyBodies.sun(noon + 375 * min, 0.0, lon))
        assertNull("$date midnight at $lon", SkyBodies.sun(noon - 720 * min, 0.0, lon))
    }

    @Test fun sunCrossesTheEquatorSkyFromSixToSix() {
        for (date in listOf("2026-03-20", "2026-06-21", "2026-12-21")) {
            checkSunDay(date, 0.0, 0)
            checkSunDay(date, 80.0, 320)
        }
    }

    @Test fun sunProgressOnlyRisesWhileUp() {
        val start = ms("2026-12-07T00:00:00Z")
        var last: Double? = null
        var seen = 0
        for (i in 0..144) {
            val b = SkyBodies.sun(start + i * 10 * min, 7.0, 80.0)
            if (b != null && last != null) assertTrue("sample $i", b.progress > last)
            if (b != null) seen++
            last = b?.progress
        }
        assertTrue(seen in 60..90)
    }

    @Test fun moonFollowsTheSunAtNewMoonAndFacesItAtFull() {
        val t = SkyLifeLogic.REF_NEW_MOON_MS
        val s = SkyBodies.sunPlace(t, 7.0, 80.0).hourAngle
        val m = SkyBodies.moonPlace(t, 7.0, 80.0).hourAngle
        assertTrue("new $s $m", apart(s, m) < 12.0)
        val f = t + (SkyLifeLogic.SYNODIC_DAYS / 2 * day).toLong()
        val sf = SkyBodies.sunPlace(f, 7.0, 80.0).hourAngle
        val mf = SkyBodies.moonPlace(f, 7.0, 80.0).hourAngle
        assertTrue("full $sf $mf", apart(sf + 180.0, mf) < 15.0)
    }

    @Test fun moonDeclinationStaysInItsBand() {
        val start = ms("2026-12-01T00:00:00Z")
        var lo = 90.0
        var hi = -90.0
        for (i in 0 until 60 * 4) {
            val d = SkyBodies.moonPlace(start + i * 6 * 3_600_000L, 7.0, 80.0).declination
            assertTrue("sample $i: $d", Math.abs(d) <= 29.5)
            lo = minOf(lo, d); hi = maxOf(hi, d)
        }
        assertTrue("swings $lo..$hi", lo < -15 && hi > 15)
    }

    @Test fun moonIsHighestLaterEachDayAndUpHalfTheTime() {
        val start = ms("2026-12-01T00:00:00Z")
        val tops = ArrayList<Double>()
        var up = 0
        var all = 0
        var prev: Double? = null
        for (i in 0..30 * 720) {
            val t = start + i * 2 * min
            val p = SkyBodies.moon(t, 7.0, 80.0)?.progress
            all++
            if (p != null) up++
            if (prev != null && p != null && prev < 0.5 && p >= 0.5) {
                tops.add(t - 2 * min * (p - 0.5) / (p - prev))
            }
            prev = p
        }
        assertTrue("tops ${tops.size}", tops.size >= 28)
        for (k in 1 until tops.size) {
            val later = (tops[k] - tops[k - 1] - day) / min
            assertTrue("day $k later by $later min", later in 35.0..70.0)
        }
        val share = up.toDouble() / all
        assertTrue("up $share", share in 0.40..0.60)
    }

    @Test fun polarSummerSunNeverSetsAndPolarWinterNeverRises() {
        val june = ms("2026-06-21T00:00:00Z")
        var drops = 0
        var lo = 1.0
        var hi = 0.0
        var prev: Double? = null
        for (i in 0..144) {
            val b = SkyBodies.sun(june + i * 10 * min, 80.0, 0.0)
            assertNotNull("june sample $i", b)
            val p = b!!.progress
            if (prev != null && p < prev) drops++
            lo = minOf(lo, p); hi = maxOf(hi, p)
            prev = p
        }
        assertTrue("drops $drops", drops <= 1)
        assertTrue("lo $lo", lo < 0.02)
        assertTrue("hi $hi", hi > 0.98)
        val dec = ms("2026-12-21T00:00:00Z")
        for (i in 0..144) assertNull("december sample $i", SkyBodies.sun(dec + i * 10 * min, 80.0, 0.0))
    }

    @Test fun byClockFallbacks() {
        assertEquals(0.5, SkyBodies.sunByClock(12 * 60)!!.progress, 1e-9)
        assertNull(SkyBodies.sunByClock(3 * 60))
        assertEquals(0.0, SkyBodies.sunByClock(6 * 60)!!.progress, 1e-9)
        assertEquals(1.0, SkyBodies.sunByClock(18 * 60)!!.progress, 1e-9)
        assertEquals(0.5, SkyBodies.moonByClock(25, 0.5)!!.progress, 1e-6)
        assertNull(SkyBodies.moonByClock(12 * 60 + 25, 0.5))
        assertEquals(0.5, SkyBodies.moonByClock(12 * 60, 0.0)!!.progress, 1e-6)
        assertNull(SkyBodies.moonByClock(0, 0.0))
        assertEquals(0.0, SkyBodies.moonByClock(12 * 60 - 372, 0.0)!!.progress, 0.01)
    }
}
