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
        assertEquals(SkyLogic.SkyMix.plain(Sky.NIGHT), SkyLogic.mix(sun(-12.0, false, null)))
        assertEquals(SkyLogic.SkyMix(Sky.NIGHT, Sky.TWILIGHT, 0.25f), SkyLogic.mix(sun(-10.0, true, null)))
        assertEquals(SkyLogic.SkyMix(Sky.TWILIGHT, Sky.GOLDEN, 0f), SkyLogic.mix(sun(-4.0, true, null)))
        assertEquals(SkyLogic.SkyMix(Sky.TWILIGHT, Sky.GOLDEN, 0.5f), SkyLogic.mix(sun(0.0, false, 0.99)))
        assertEquals(SkyLogic.SkyMix(Sky.GOLDEN, Sky.DAWN, 0f), SkyLogic.mix(sun(4.0, true, 0.02)))
        assertEquals(SkyLogic.SkyMix(Sky.GOLDEN, Sky.DAWN, 0.5f), SkyLogic.mix(sun(10.0, true, 0.06)))
        assertEquals(SkyLogic.SkyMix(Sky.GOLDEN, Sky.DUSK, 0.75f), SkyLogic.mix(sun(13.0, false, 0.92)))
        assertEquals(SkyLogic.SkyMix.plain(Sky.DAWN), SkyLogic.mix(sun(16.0, true, 0.12)))
        assertEquals(SkyLogic.SkyMix.plain(Sky.DUSK), SkyLogic.mix(sun(20.0, false, 0.8)))
        // Every step is exactly two skies.
        for (i in -200..800) {
            val m = SkyLogic.mix(sun(i / 10.0, i % 3 == 0, 0.5 + i / 2000.0))
            assertTrue("$i $m", m.t in 0f..1f)
        }
    }

    @Test
    fun theNightWeightBlendsEachSkysWeight() {
        assertEquals(listOf(0f, 1f, 0f, 1f, 0.6f, 0.15f), listOf(Sky.DUSK, Sky.NIGHT, Sky.DAWN, Sky.DARK, Sky.TWILIGHT, Sky.GOLDEN).map { it.night })
        assertEquals(1f, SkyLogic.SkyMix.plain(Sky.NIGHT).night, 0f)
        assertEquals(0.6f, SkyLogic.SkyMix.plain(Sky.TWILIGHT).night, 1e-6f)
        assertEquals(0.9f, SkyLogic.mix(sun(-10.0, true, null)).night, 1e-6f)
        assertEquals(0.375f, SkyLogic.mix(sun(0.0, true, null)).night, 1e-6f)
        assertEquals(0.075f, SkyLogic.mix(sun(10.0, false, 0.94)).night, 1e-6f)
        assertEquals(0f, SkyLogic.mix(sun(60.0, true, 0.5)).night, 0f)
    }

    @Test
    fun middayBlendsDawnIntoDusk() {
        assertEquals(SkyLogic.SkyMix.plain(Sky.DAWN), SkyLogic.mix(sun(50.0, true, 0.40)))
        assertEquals(SkyLogic.SkyMix(Sky.DAWN, Sky.DUSK, 0.5f), SkyLogic.mix(sun(60.0, true, 0.50)))
        assertEquals(0.75f, SkyLogic.mix(sun(55.0, false, 0.55)).t, 1e-5f)
        assertEquals(SkyLogic.SkyMix.plain(Sky.DUSK), SkyLogic.mix(sun(50.0, false, 0.60)))
    }

    private val all = Sky.values().toList()

    /** Rising in the morning and through noon, falling in the evening. */
    private fun ordered(p: SkyLogic.SkyMix, m: SkyLogic.SkyMix, s: SkyLogic.SunState) {
        if (p.from == m.from && p.to == m.to && m.from != m.to) {
            if (m.from == Sky.DAWN && m.to == Sky.DUSK || s.morning) assertTrue("$p -> $m", m.t >= p.t) else assertTrue("$p -> $m", m.t <= p.t)
        }
    }

    @Test
    fun aWholeDayAtHomeChangesSmoothly() {
        // 2026-12-07 00:00 at UTC+05:30 (latitude 7, longitude 80), every 5 minutes for a day.
        val start = 1_796_601_600_000L - 330 * 60_000L
        var prev: SkyLogic.SkyMix? = null
        var most = 0f
        val seen = mutableSetOf<Pair<Sky, Sky>>()
        for (i in 0..288) {
            val ms = start + i * 5 * 60_000L
            val s = SkyLogic.sunState(ms, (i * 5) % 1440, 7.0, 80.0)
            val m = SkyLogic.mix(s)
            seen.add(m.from to m.to)
            val p = prev
            if (p != null) {
                for (k in all) most = maxOf(most, Math.abs(m.share(k) - p.share(k)))
                ordered(p, m, s)
            }
            prev = m
        }
        assertTrue("largest step $most", most <= MAX_STEP)
        assertTrue(seen.toString(), seen.containsAll(listOf(
            Sky.NIGHT to Sky.TWILIGHT, Sky.TWILIGHT to Sky.GOLDEN, Sky.GOLDEN to Sky.DAWN, Sky.DAWN to Sky.DUSK, Sky.GOLDEN to Sky.DUSK,
            Sky.NIGHT to Sky.NIGHT, Sky.DAWN to Sky.DAWN, Sky.DUSK to Sky.DUSK,
        )))
    }

    @Test
    fun withoutAPlaceTheClockGivesTheAltitude() {
        val noon = SkyLogic.sunState(0L, hm(12, 0), null, null)
        assertEquals(50.0, noon.altitude, 1e-9)
        assertEquals(0.5, noon.progress!!, 1e-9)
        assertEquals(0.0, SkyLogic.sunState(0L, hm(6, 0), null, null).altitude, 1e-9)
        assertTrue(SkyLogic.sunState(0L, hm(5, 0), null, null).let { it.morning && it.altitude < -12 && it.progress == null })
        assertEquals(SkyLogic.SkyMix.plain(Sky.NIGHT), SkyLogic.mix(SkyLogic.sunState(0L, hm(2, 0), null, null)))
        assertEquals(SkyLogic.SkyMix(Sky.TWILIGHT, Sky.GOLDEN, 0.2f), SkyLogic.mix(SkyLogic.sunState(0L, hm(5, 50), null, null)).let { it.copy(t = Math.round(it.t * 10) / 10f) })
        assertEquals(Sky.GOLDEN, SkyLogic.mix(SkyLogic.sunState(0L, hm(6, 30), null, null)).from)
        assertEquals(Sky.DAWN, SkyLogic.mix(SkyLogic.sunState(0L, hm(6, 30), null, null)).to)
        assertEquals(Sky.DUSK, SkyLogic.mix(SkyLogic.sunState(0L, hm(17, 15), null, null)).to)
        assertEquals(Sky.TWILIGHT, SkyLogic.mix(SkyLogic.sunState(0L, hm(18, 30), null, null)).to)
        assertEquals(SkyLogic.SkyMix(Sky.DAWN, Sky.DUSK, 0.5f), SkyLogic.mix(noon))
        // Smooth too, and in order.
        var prev = SkyLogic.mix(SkyLogic.sunState(0L, 0, null, null))
        var most = 0f
        for (m in 5..1440 step 5) {
            val s = SkyLogic.sunState(0L, m, null, null)
            val now = SkyLogic.mix(s)
            for (k in all) most = maxOf(most, Math.abs(now.share(k) - prev.share(k)))
            ordered(prev, now, s)
            prev = now
        }
        assertTrue("largest step $most", most <= MAX_STEP)
    }

    @Test
    fun fixedChoicesAreTheirPlainSky() {
        val anySun = sun(-2.0, true, null)
        assertEquals(SkyLogic.SkyMix.plain(Sky.DUSK), SkyLogic.mixFor(SkyChoice.DUSK, anySun))
        assertEquals(SkyLogic.SkyMix.plain(Sky.NIGHT), SkyLogic.mixFor(SkyChoice.NIGHT, sun(40.0, true, 0.3)))
        assertEquals(SkyLogic.SkyMix.plain(Sky.DAWN), SkyLogic.mixFor(SkyChoice.DAWN, sun(40.0, false, 0.7)))
        assertEquals(SkyLogic.SkyMix.plain(Sky.DARK), SkyLogic.mixFor(SkyChoice.DARK, anySun))
        assertEquals(SkyLogic.SkyMix(Sky.TWILIGHT, Sky.GOLDEN, 0.25f), SkyLogic.mixFor(SkyChoice.AUTO, anySun))
        for (c in SkyChoice.values()) if (c != SkyChoice.AUTO) assertEquals(c, SkyChoice.parse(c.key))
        assertEquals(SkyChoice.AUTO, SkyChoice.parse("twilight"))
        assertEquals(SkyChoice.AUTO, SkyChoice.parse("golden"))
    }

    private companion object {
        /**
         * No sky's share moves more than this between two samples 5 minutes apart. Near the horizon the sun climbs up to
         * about 1.15 degrees in 5 minutes at latitude 7 in December (0.229 a minute), and each step of the chain round the
         * horizon spans 8 degrees: 1.15 / 8 = 0.144 (measured 0.1440), so 0.12 cannot hold; 0.15 is the bound.
         */
        const val MAX_STEP = 0.15f
    }
}
