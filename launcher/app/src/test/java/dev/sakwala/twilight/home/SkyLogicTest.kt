package dev.sakwala.twilight.home

import org.junit.Assert.assertEquals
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
}
