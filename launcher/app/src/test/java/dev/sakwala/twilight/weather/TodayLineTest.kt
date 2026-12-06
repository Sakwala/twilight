package dev.sakwala.twilight.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TodayLineTest {
    private val rise = 6 * 60 + 12
    private val set = 17 * 60 + 58

    @Test fun allPartsInOrderBeforeSunset() {
        assertEquals("31° / 24° · Rain 60% · Sunset 17:58", TodayLine.build(31, 24, 60, rise, set, 14 * 60))
    }

    @Test fun afterSunsetShowsSunrise() {
        assertEquals("31° / 24° · Sunrise 06:12", TodayLine.build(31, 24, 10, rise, set, set))
        assertEquals("Sunrise 06:12", TodayLine.build(null, null, null, rise, set, 23 * 60))
    }

    @Test fun rainOnlyFromTwentyPercent() {
        assertEquals("Rain 20%", TodayLine.build(null, null, 20, null, null, 0))
        assertNull(TodayLine.build(null, null, 19, null, null, 0))
    }

    @Test fun highLowNeedsBoth() {
        assertNull(TodayLine.build(31, null, null, null, null, 0))
        assertEquals("-3° / -9°", TodayLine.build(-3, -9, null, null, null, 0))
    }

    @Test fun nothingKnownHidesTheLine() {
        assertNull(TodayLine.build(null, null, null, null, null, 600))
        // After sunset with no sunrise known there is no sun part.
        assertNull(TodayLine.build(null, null, null, null, set, set + 1))
    }

    @Test fun templatesComeFromTheCaller() {
        assertEquals("Max 31 Min 24 | Regen 60 | Unter 17:58",
            TodayLine.build(31, 24, 60, rise, set, 0, "Max %1\$d Min %2\$d", "Regen %1\$d", "Unter %1\$s", "Auf %1\$s")!!.replace(" · ", " | "))
    }

    @Test fun clockIsTwentyFourHour() {
        assertEquals("00:05", TodayLine.clock(5))
        assertEquals("23:59", TodayLine.clock(23 * 60 + 59))
    }
}
