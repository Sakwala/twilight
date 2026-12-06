package dev.sakwala.twilight.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherLogicTest {
    private fun body(cur: String) = """{"latitude":7.2,"current":{$cur}}"""

    @Test fun urlHasCoordinatesAndFields() {
        assertEquals(
            "https://api.open-meteo.com/v1/forecast?latitude=7.2083&longitude=79.8358" +
                "&current=temperature_2m,weather_code,is_day,cloud_cover" +
                "&daily=temperature_2m_max,temperature_2m_min,sunrise,sunset,precipitation_probability_max" +
                "&forecast_days=1&timezone=auto",
            WeatherLogic.url(7.2083, 79.8358),
        )
    }

    @Test fun urlUsesDotAndNegatives() {
        val u = WeatherLogic.url(-33.5, -70.25)
        assertTrue(u.contains("latitude=-33.5000&longitude=-70.2500"))
    }

    @Test fun parsesDayReading() {
        val p = WeatherLogic.parse(body(""""time":"x","temperature_2m":29.6,"weather_code":61,"is_day":1"""))
        assertEquals(WeatherLogic.Parsed(30, WeatherKind.RAIN, false), p)
    }

    @Test fun parsesNightReadingAndNegativeTemp() {
        val p = WeatherLogic.parse(body(""""temperature_2m":-4.4,"weather_code":0,"is_day":0"""))
        assertEquals(WeatherLogic.Parsed(-4, WeatherKind.CLEAR, true), p)
    }

    @Test fun malformedIsNull() {
        assertNull(WeatherLogic.parse(null))
        assertNull(WeatherLogic.parse(""))
        assertNull(WeatherLogic.parse("not json"))
        assertNull(WeatherLogic.parse("""{"current":{"temperature_2m":"""))
    }

    @Test fun missingFieldsAreNull() {
        assertNull(WeatherLogic.parse(body(""""weather_code":1,"is_day":1""")))
        assertNull(WeatherLogic.parse(body(""""temperature_2m":20.0,"is_day":1""")))
        assertNull(WeatherLogic.parse(body(""""temperature_2m":20.0,"weather_code":1""")))
        assertNull(WeatherLogic.parse("""{"temperature_2m":20.0,"weather_code":1,"is_day":1}"""))
    }

    @Test fun outOfRangeTemperatureIsNull() {
        assertNull(WeatherLogic.parse(body(""""temperature_2m":99.0,"weather_code":1,"is_day":1""")))
        assertNull(WeatherLogic.parse(body(""""temperature_2m":-120.0,"weather_code":1,"is_day":1""")))
    }

    @Test fun codeMapping() {
        val m = mapOf(
            0 to WeatherKind.CLEAR, 1 to WeatherKind.PARTLY_CLOUDY, 2 to WeatherKind.PARTLY_CLOUDY,
            3 to WeatherKind.CLOUDY, 45 to WeatherKind.FOG, 48 to WeatherKind.FOG,
            51 to WeatherKind.DRIZZLE, 55 to WeatherKind.DRIZZLE, 56 to WeatherKind.DRIZZLE, 57 to WeatherKind.DRIZZLE,
            61 to WeatherKind.RAIN, 67 to WeatherKind.RAIN, 80 to WeatherKind.RAIN, 82 to WeatherKind.RAIN,
            71 to WeatherKind.SNOW, 77 to WeatherKind.SNOW, 85 to WeatherKind.SNOW, 86 to WeatherKind.SNOW,
            95 to WeatherKind.THUNDER, 96 to WeatherKind.THUNDER, 99 to WeatherKind.THUNDER,
            4 to WeatherKind.CLOUDY, 83 to WeatherKind.CLOUDY, 100 to WeatherKind.CLOUDY, -1 to WeatherKind.CLOUDY,
        )
        for ((c, k) in m) assertEquals("code $c", k, WeatherLogic.kindOf(c))
    }

    @Test fun freshnessRule() {
        val now = 10_000_000L
        assertTrue(WeatherLogic.isFresh(now, now))
        assertTrue(WeatherLogic.isFresh(now, now - WeatherLogic.FRESH_MS + 1))
        assertFalse(WeatherLogic.isFresh(now, now - WeatherLogic.FRESH_MS))
        assertFalse(WeatherLogic.isFresh(now, now + 1))
    }

    @Test
    fun readingsOlderThanThreeHoursAreNotShown() {
        val now = 10_000_000_000L
        assertTrue(WeatherLogic.isShowable(now, now))
        assertTrue(WeatherLogic.isShowable(now, now - WeatherLogic.MAX_AGE_MS))
        assertFalse(WeatherLogic.isShowable(now, now - WeatherLogic.MAX_AGE_MS - 1))
        assertFalse(WeatherLogic.isShowable(now, now + 1))
    }

    /** Shaped like a real Open-Meteo answer for Colombo, units objects and all. */
    private val real = """{"latitude":6.9375,"longitude":79.875,"generationtime_ms":0.07,"utc_offset_seconds":19800,""" +
        """"timezone":"Asia/Colombo","timezone_abbreviation":"GMT+5:30","elevation":5.0,""" +
        """"current_units":{"time":"iso8601","interval":"seconds","temperature_2m":"°C","weather_code":"wmo code","is_day":"","cloud_cover":"%"},""" +
        """"current":{"time":"2026-12-06T14:15","interval":900,"temperature_2m":30.4,"weather_code":53,"is_day":1,"cloud_cover":76},""" +
        """"daily_units":{"time":"iso8601","temperature_2m_max":"°C","temperature_2m_min":"°C","sunrise":"iso8601","sunset":"iso8601","precipitation_probability_max":"%"},""" +
        """"daily":{"time":["2026-12-06"],"temperature_2m_max":[31.2],"temperature_2m_min":[23.6],"sunrise":["2026-12-06T06:12"],""" +
        """"sunset":["2026-12-06T17:58"],"precipitation_probability_max":[60]}}"""

    @Test fun parsesTodayExtrasFromRealShapedBody() {
        assertEquals(
            WeatherLogic.Parsed(30, WeatherKind.DRIZZLE, false, high = 31, low = 24, sunrise = 6 * 60 + 12, sunset = 17 * 60 + 58, rainPct = 60, cloudPct = 76),
            WeatherLogic.parse(real),
        )
    }

    @Test fun missingOrMalformedExtrasAreNullWithoutFailingTheReading() {
        val noDaily = WeatherLogic.parse(body(""""temperature_2m":20.0,"weather_code":3,"is_day":0"""))
        assertEquals(WeatherLogic.Parsed(20, WeatherKind.CLOUDY, true), noDaily)
        val broken = real
            .replace("[31.2]", "[null]")
            .replace("\"2026-12-06T06:12\"", "\"soon\"")
            .replace("[60]", "[140]")
            .replace("\"cloud_cover\":76", "\"cloud_cover\":null")
        val p = WeatherLogic.parse(broken)!!
        assertEquals(30, p.tempC)
        assertNull(p.high)
        assertEquals(24, p.low)
        assertNull(p.sunrise)
        assertEquals(17 * 60 + 58, p.sunset)
        assertNull(p.rainPct)
        assertNull(p.cloudPct)
    }

    @Test fun outOfRangeSunTimeIsNull() {
        assertNull(WeatherLogic.parse(real.replace("T17:58", "T25:10"))!!.sunset)
    }
}
