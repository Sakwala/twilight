package dev.sakwala.twilight.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceLogicTest {
    private val search = """{"results":[{"id":3413829,"name":"Reykjavik","latitude":64.1466,"longitude":-21.9426,"elevation":14.0,"country_code":"IS","timezone":"Atlantic/Reykjavik","country":"Iceland","admin1":"Capital Region"},{"id":2,"name":"Saint-Étienne","latitude":45.43,"longitude":4.39,"country":"France"},{"id":3,"name":"Broken","latitude":123.0,"longitude":4.0}],"generationtime_ms":0.1}"""

    @Test
    fun searchAnswerGivesTownsWithRegionAndCountry() {
        val r = PlaceLogic.parseSearch(search)
        assertEquals(2, r.size)
        assertEquals(Place("Reykjavik", 64.1466, -21.9426, "Capital Region, Iceland"), r[0])
        assertEquals("Saint-Étienne", r[1].name)
        assertEquals("Saint-Étienne · France", PlaceLogic.label(r[1]))
    }

    @Test
    fun noMatchOrRubbishGivesNothing() {
        assertTrue(PlaceLogic.parseSearch("""{"generationtime_ms":0.13}""").isEmpty())
        assertTrue(PlaceLogic.parseSearch(null).isEmpty())
        assertTrue(PlaceLogic.parseSearch("<html>").isEmpty())
    }

    @Test
    fun detectAnswer() {
        val p = PlaceLogic.parseDetect("""{"success":true,"country":"United States","region":"California","city":"San Jose","latitude":37.3393939,"longitude":-121.8949553}""")
        assertEquals("San Jose", p?.name)
        assertEquals(37.3393939, p!!.lat, 1e-6)
        assertEquals("California, United States", p.detail)
        assertNull(PlaceLogic.parseDetect("""{"success":false,"message":"Reserved range"}"""))
        assertNull(PlaceLogic.parseDetect(null))
    }

    @Test
    fun searchUrlEncodesTheQuery() {
        assertTrue(PlaceLogic.searchUrl(" nuwara eliya ").contains("name=nuwara+eliya&"))
    }

    @Test
    fun typing() {
        assertEquals("KA", PlaceLogic.type("K", 'a'))
        assertEquals("K", PlaceLogic.type("KA", PlaceLogic.BACKSPACE))
        assertEquals("", PlaceLogic.type("", PlaceLogic.BACKSPACE))
        assertEquals("", PlaceLogic.type("", ' '))
        assertEquals("K ", PlaceLogic.type("K ", ' '))
        assertEquals("K A", PlaceLogic.type("K ", 'a'))
    }

    @Test
    fun firstRunAsksOnlyWithoutPlaceAndBeforeAnyAnswer() {
        assertTrue(PlaceLogic.shouldAskDetect(hasPlace = false, answer = null))
        assertFalse(PlaceLogic.shouldAskDetect(hasPlace = true, answer = null))
        assertFalse(PlaceLogic.shouldAskDetect(hasPlace = false, answer = true))
        assertFalse(PlaceLogic.shouldAskDetect(hasPlace = false, answer = false))
        assertFalse(PlaceLogic.shouldAskDetect(hasPlace = true, answer = false))
    }

    @Test
    fun lookupRunsOnlyAfterYesAndWithoutPlace() {
        assertTrue(PlaceLogic.mayDetect(hasPlace = false, answer = true))
        assertFalse(PlaceLogic.mayDetect(hasPlace = false, answer = null))
        assertFalse(PlaceLogic.mayDetect(hasPlace = false, answer = false))
        assertFalse(PlaceLogic.mayDetect(hasPlace = true, answer = true))
    }
}
