package dev.sakwala.twilight.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyLogicTest {
    @Test
    fun hoursMapToSkies() {
        for (h in 5..10) assertEquals(Sky.DAWN, SkyLogic.forHour(h))
        for (h in 11..18) assertEquals(Sky.DUSK, SkyLogic.forHour(h))
        for (h in listOf(19, 20, 23, 0, 1, 4)) assertEquals(Sky.NIGHT, SkyLogic.forHour(h))
    }

    @Test
    fun savedChoiceOverridesHour() {
        assertEquals(Sky.DAWN, SkyLogic.resolve(SkyChoice.AUTO, 7))
        assertEquals(Sky.DARK, SkyLogic.resolve(SkyChoice.DARK, 7))
        assertEquals(Sky.NIGHT, SkyLogic.resolve(SkyChoice.NIGHT, 12))
        assertEquals(Sky.DUSK, SkyLogic.resolve(SkyChoice.DUSK, 2))
    }

    @Test
    fun steppingCyclesThroughAllFiveAndWraps() {
        var c = SkyChoice.AUTO
        val seen = mutableListOf<SkyChoice>()
        repeat(5) { c = SkyLogic.next(c); seen.add(c) }
        assertEquals(listOf(SkyChoice.DUSK, SkyChoice.NIGHT, SkyChoice.DAWN, SkyChoice.DARK, SkyChoice.AUTO), seen)
    }

    @Test
    fun parseKeepsKnownKeysAndDefaultsToAuto() {
        for (c in SkyChoice.values()) assertEquals(c, SkyChoice.parse(c.key))
        assertEquals(SkyChoice.AUTO, SkyChoice.parse(null))
        assertEquals(SkyChoice.AUTO, SkyChoice.parse("sunny"))
    }

    private fun hm(h: Int, m: Int) = h * 60 + m

    @Test
    fun skyFollowsTheSun() {
        val rise = hm(6, 12)
        val set = hm(17, 58)
        assertEquals(Sky.NIGHT, SkyLogic.forMinute(hm(0, 0), rise, set))
        assertEquals(Sky.NIGHT, SkyLogic.forMinute(rise - 46, rise, set))
        assertEquals(Sky.DAWN, SkyLogic.forMinute(rise - 45, rise, set))
        assertEquals(Sky.DAWN, SkyLogic.forMinute(hm(10, 59), rise, set))
        assertEquals(Sky.DUSK, SkyLogic.forMinute(hm(11, 0), rise, set))
        assertEquals(Sky.DUSK, SkyLogic.forMinute(set + 44, rise, set))
        assertEquals(Sky.NIGHT, SkyLogic.forMinute(set + 45, rise, set))
        assertEquals(Sky.NIGHT, SkyLogic.forMinute(hm(23, 59), rise, set))
    }

    @Test
    fun withoutSunTimesTheHourRuleApplies() {
        for (h in 0..23) {
            assertEquals(SkyLogic.forHour(h), SkyLogic.forMinute(hm(h, 30), null, null))
            assertEquals(SkyLogic.forHour(h), SkyLogic.forMinute(hm(h, 30), hm(6, 0), null))
        }
    }

    @Test
    fun onlyAutoFollowsTheSun() {
        assertEquals(Sky.NIGHT, SkyLogic.resolve(SkyChoice.AUTO, hm(5, 0), hm(6, 12), hm(17, 58)))
        assertEquals(Sky.DAWN, SkyLogic.resolve(SkyChoice.AUTO, hm(5, 0), null, null))
        assertEquals(Sky.DUSK, SkyLogic.resolve(SkyChoice.DUSK, hm(5, 0), hm(6, 12), hm(17, 58)))
        assertEquals(Sky.DARK, SkyLogic.resolve(SkyChoice.DARK, hm(12, 0), hm(6, 12), hm(17, 58)))
    }

    private fun sun(alt: Double, morning: Boolean, p: Double?) = SkyLogic.SunState(alt, morning, p)

    @Test
    fun mixFollowsTheAltitudeLimits() {
        assertEquals(SkyLogic.SkyMix.plain(Sky.NIGHT), SkyLogic.mix(sun(-30.0, true, null)))
        assertEquals(SkyLogic.SkyMix.plain(Sky.NIGHT), SkyLogic.mix(sun(-9.0, false, null)))
        assertEquals(SkyLogic.SkyMix(Sky.NIGHT, Sky.DAWN, 0.25f), SkyLogic.mix(sun(-6.0, true, null)))
        assertEquals(SkyLogic.SkyMix(Sky.NIGHT, Sky.DUSK, 0.75f), SkyLogic.mix(sun(0.0, false, 0.99)))
        assertEquals(SkyLogic.SkyMix.plain(Sky.DAWN), SkyLogic.mix(sun(3.0, true, 0.05)))
        assertEquals(SkyLogic.SkyMix.plain(Sky.DUSK), SkyLogic.mix(sun(20.0, false, 0.8)))
        assertEquals(0.75f, SkyLogic.mix(sun(-6.0, true, null)).nightShare, 1e-6f)
    }

    @Test
    fun middayBlendsDawnIntoDusk() {
        assertEquals(SkyLogic.SkyMix.plain(Sky.DAWN), SkyLogic.mix(sun(50.0, true, 0.40)))
        assertEquals(SkyLogic.SkyMix(Sky.DAWN, Sky.DUSK, 0.5f), SkyLogic.mix(sun(60.0, true, 0.50)))
        assertEquals(0.75f, SkyLogic.mix(sun(55.0, false, 0.55)).t, 1e-5f)
        assertEquals(SkyLogic.SkyMix.plain(Sky.DUSK), SkyLogic.mix(sun(50.0, false, 0.60)))
    }

    @Test
    fun aWholeDayAtHomeChangesSmoothly() {
        // 2026-12-07 00:00 at UTC+05:30 (latitude 7, longitude 80), every 5 minutes for a day.
        val start = 1_796_601_600_000L - 330 * 60_000L
        var prev: SkyLogic.SkyMix? = null
        val seen = mutableSetOf<Pair<Sky, Sky>>()
        for (i in 0..288) {
            val ms = start + i * 5 * 60_000L
            val m = SkyLogic.mix(SkyLogic.sunState(ms, (i * 5) % 1440, 7.0, 80.0))
            seen.add(m.from to m.to)
            val p = prev
            if (p != null) {
                for (s in listOf(Sky.NIGHT, Sky.DAWN, Sky.DUSK)) assertTrue("$s at $i: $p -> $m", Math.abs(m.share(s) - p.share(s)) <= 0.1f)
                if (p.from == m.from && p.to == m.to && m.from != m.to) {
                    // Rising in the morning and through noon, falling in the evening (NIGHT -> DUSK counts down).
                    if (m.to == Sky.DUSK && m.from == Sky.NIGHT) assertTrue(m.t <= p.t) else assertTrue(m.t >= p.t)
                }
            }
            prev = m
        }
        assertTrue(seen.containsAll(listOf(Sky.NIGHT to Sky.DAWN, Sky.DAWN to Sky.DUSK, Sky.NIGHT to Sky.DUSK, Sky.NIGHT to Sky.NIGHT, Sky.DAWN to Sky.DAWN, Sky.DUSK to Sky.DUSK)))
    }

    @Test
    fun withoutAPlaceTheClockGivesTheAltitude() {
        val noon = SkyLogic.sunState(0L, hm(12, 0), null, null)
        assertEquals(50.0, noon.altitude, 1e-9)
        assertEquals(0.5, noon.progress!!, 1e-9)
        assertEquals(0.0, SkyLogic.sunState(0L, hm(6, 0), null, null).altitude, 1e-9)
        assertTrue(SkyLogic.sunState(0L, hm(5, 0), null, null).let { it.morning && it.altitude < -9 && it.progress == null })
        assertEquals(SkyLogic.SkyMix.plain(Sky.NIGHT), SkyLogic.mix(SkyLogic.sunState(0L, hm(2, 0), null, null)))
        assertEquals(Sky.DAWN, SkyLogic.mix(SkyLogic.sunState(0L, hm(5, 50), null, null)).to)
        assertEquals(Sky.DUSK, SkyLogic.mix(SkyLogic.sunState(0L, hm(18, 10), null, null)).to)
        assertEquals(SkyLogic.SkyMix(Sky.DAWN, Sky.DUSK, 0.5f), SkyLogic.mix(noon))
        // Smooth too: no share moves more than 0.1 in 5 minutes.
        var prev = SkyLogic.mix(SkyLogic.sunState(0L, 0, null, null))
        for (m in 5..1440 step 5) {
            val now = SkyLogic.mix(SkyLogic.sunState(0L, m, null, null))
            for (s in listOf(Sky.NIGHT, Sky.DAWN, Sky.DUSK)) assertTrue("$s at $m", Math.abs(now.share(s) - prev.share(s)) <= 0.1f)
            prev = now
        }
    }

    @Test
    fun fixedChoicesAreTheirPlainSky() {
        val anySun = sun(-2.0, true, null)
        assertEquals(SkyLogic.SkyMix.plain(Sky.DUSK), SkyLogic.mixFor(SkyChoice.DUSK, anySun))
        assertEquals(SkyLogic.SkyMix.plain(Sky.NIGHT), SkyLogic.mixFor(SkyChoice.NIGHT, sun(40.0, true, 0.3)))
        assertEquals(SkyLogic.SkyMix.plain(Sky.DAWN), SkyLogic.mixFor(SkyChoice.DAWN, sun(40.0, false, 0.7)))
        assertEquals(SkyLogic.SkyMix.plain(Sky.DARK), SkyLogic.mixFor(SkyChoice.DARK, anySun))
        assertEquals(SkyLogic.SkyMix(Sky.NIGHT, Sky.DAWN, 7f / 12f), SkyLogic.mixFor(SkyChoice.AUTO, anySun))
    }
}
