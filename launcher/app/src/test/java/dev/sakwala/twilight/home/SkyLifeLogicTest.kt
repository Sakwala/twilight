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
        for (cc in listOf(day, night)) for (n in listOf(false, true)) {
            val half = ((cc ushr 24) / 2 shl 24) or (cc and 0x00FFFFFF)
            assertArrayEquals(intArrayOf(cc, half, cc and 0x00FFFFFF), SkyLifeLogic.cloudColors(cc, LookChoice.DEEP, n))
        }
        assertArrayEquals(floatArrayOf(0f, 0.55f, 1f), SkyLifeLogic.cloudStops(LookChoice.DEEP), 0f)
    }

    private val dusk = intArrayOf(0xFF0B1131.toInt(), 0xFF1C1946.toInt(), 0xFF3A1F4F.toInt(), 0xFF5A2448.toInt()) to floatArrayOf(0f, 0.45f, 0.72f, 1f)
    private val nightSky = intArrayOf(0xFF04060E.toInt(), 0xFF081227.toInt(), 0xFF0C1C38.toInt()) to floatArrayOf(0f, 0.5f, 1f)
    private val dawn = intArrayOf(0xFF0D1736.toInt(), 0xFF232E5E.toInt(), 0xFF3F4473.toInt(), 0xFF594F7E.toInt()) to floatArrayOf(0f, 0.45f, 0.72f, 1f)
    private val skies = mapOf("dusk" to dusk, "night" to nightSky, "dawn" to dawn)

    /** Every sky stop a lighter look draws, with whether it is night. */
    private fun allStops() = listOf(LookChoice.BRIGHT, LookChoice.VIVID).flatMap { look ->
        skies.flatMap { (name, v) -> SkyLook.stops(v.first, v.second, look).map { Triple(look, name == "night", it) } }
    }

    @Test fun lighterCloudsHaveNoDarkShade() {
        // The smoky look of 2026-12-07 came from a dark shade under each lobe: no part of a cloud may darken the sky.
        for ((look, n, bg) in allStops()) for (c in SkyLifeLogic.cloudColors(day, look, n)) {
            assertTrue("$look $n ${Integer.toHexString(c)}", TileLadder.luminance(TileLadder.over(c, bg)) >= TileLadder.luminance(bg))
            assertTrue("$look ${Integer.toHexString(c)}", TileLadder.luminance(c or 0xFF000000.toInt()) >= TileLadder.luminance(0xFFD0D8E8.toInt()))
        }
    }

    /** Deep's three lobes (SkyLifeView's LOBE_*, 0.8 as tall as wide) laid over one another: the opacity of the whitest point. */
    private fun deepPeak(cc: Int): Float {
        val dx = floatArrayOf(-0.30f, 0f, 0.32f); val dy = floatArrayOf(0.05f, -0.07f, 0.06f); val r = floatArrayOf(0.30f, 0.40f, 0.28f)
        val core = (cc ushr 24) / 255f
        var best = 0f
        for (i in -70..70) for (j in -40..40) {
            var clear = 1f
            for (k in 0..2) {
                val nx = (i / 100f - dx[k]) / r[k]; val ny = (j / 100f - dy[k]) / (r[k] * 0.8f)
                val d = Math.sqrt((nx * nx + ny * ny).toDouble()).toFloat()
                val w = if (d >= 1f) 0f else if (d <= 0.55f) 1f - 0.5f * d / 0.55f else 0.5f * (1f - d) / 0.45f
                clear *= 1f - core * w
            }
            best = maxOf(best, 1f - clear)
        }
        return best
    }

    /** The whitest point's colour over [bg] on [look]. */
    private fun peakOver(look: LookChoice, n: Boolean, bg: Int): Int {
        val c = SkyLifeLogic.cloudColors(day, look, n)[0]
        val core = (c ushr 24) / 255f
        val a = Math.round(SkyLifeLogic.peakOpacity(core) * 255)
        return TileLadder.over((a shl 24) or (c and 0x00FFFFFF), bg)
    }

    @Test fun daytimeCloudsGrowWhiterDeepBrightVivid() {
        for ((_, v) in listOf("dusk" to dusk, "dawn" to dawn)) for (bg in v.first) {
            val deep = TileLadder.luminance(TileLadder.over((Math.round(deepPeak(day) * 255) shl 24) or (day and 0xFFFFFF), bg))
            val bright = TileLadder.luminance(peakOver(LookChoice.BRIGHT, false, bg))
            val vivid = TileLadder.luminance(peakOver(LookChoice.VIVID, false, bg))
            assertTrue("$deep $bright $vivid", deep <= bright && bright <= vivid)
        }
        for (look in listOf(LookChoice.BRIGHT, LookChoice.VIVID)) {
            val d = SkyLifeLogic.peakOpacity((SkyLifeLogic.cloudColors(day, look, false)[0] ushr 24) / 255f)
            val n = SkyLifeLogic.peakOpacity((SkyLifeLogic.cloudColors(night, look, true)[0] ushr 24) / 255f)
            assertTrue("$look $d $n", n < d && d <= SkyLifeLogic.PEAK_CAP + 0.01f)
        }
    }

    /**
     * The contrast rule over clouds (conductor, 2026-12-07; replaces the old limit, which held the secondary text at
     * 4.5:1 or at what a Deep-strength cloud left, with a dark shade under the light): on plain sky the limits stay
     * (SkyLookTest), and under the whitest point of a cloud white text keeps at least 3:1 against cloud-over-sky for
     * every lifted sky stop behind the text zones, at dawn, dusk and night. [SkyLifeLogic.PEAK_CAP] is the least
     * [SkyLifeLogic.whiteCap] over those stops.
     */
    @Test fun textStillReadsThroughTheClouds() {
        var least = 1f
        for (look in listOf(LookChoice.BRIGHT, LookChoice.VIVID)) for ((name, v) in skies) {
            val stops = SkyLook.stops(v.first, v.second, look)
            for (i in stops.indices) if (v.second[i] <= SkyLook.TEXT_ZONE) {
                val bg = stops[i]
                least = minOf(least, SkyLifeLogic.whiteCap(bg, SkyLifeLogic.DAY_RGB, SkyLook.TEXT, SkyLook.LARGE_TEXT))
                val under = peakOver(look, name == "night", bg)
                assertTrue("$look $name $i ${TileLadder.contrast(SkyLook.TEXT, under)}", TileLadder.contrast(SkyLook.TEXT, under) >= SkyLook.LARGE_TEXT)
            }
        }
        assertTrue("cap ${SkyLifeLogic.PEAK_CAP} > $least", SkyLifeLogic.PEAK_CAP <= least)
    }

    @Test fun arcRunsFromLeftOverTheTopToRight() {
        assertEquals(0.06f, SkyLifeLogic.arcX(0.0), 1e-6f)
        assertEquals(0.50f, SkyLifeLogic.arcX(0.5), 1e-6f)
        assertEquals(0.94f, SkyLifeLogic.arcX(1.0), 1e-6f)
        assertEquals(0.60f, SkyLifeLogic.arcY(0.0), 1e-6f)
        assertEquals(0.10f, SkyLifeLogic.arcY(1.0), 1e-6f)
        assertTrue(SkyLifeLogic.arcY(0.5) in 0.10f..0.60f)
    }

    @Test fun bodiesFadeNearTheHorizon() {
        assertEquals(0f, SkyLifeLogic.horizonFade(0.0), 0f)
        assertEquals(0.5f, SkyLifeLogic.horizonFade(0.125), 1e-6f)
        assertEquals(1f, SkyLifeLogic.horizonFade(0.25), 0f)
        assertEquals(1f, SkyLifeLogic.horizonFade(1.0), 0f)
        assertEquals(0f, SkyLifeLogic.horizonFade(-0.1), 0f)
    }

    @Test fun textFloorKeepsTheBodyUnderTheCloudCap() {
        val f = SkyLifeLogic.textFloor(0.96f, 0.28f)
        assertTrue(f * (0.96f + 0.28f) <= SkyLifeLogic.PEAK_CAP + 1e-6f)
        // The composite of the dimmed layers never exceeds their dimmed sum.
        val composite = 1 - (1 - f * 0.96f) * (1 - f * 0.28f)
        assertTrue(composite <= SkyLifeLogic.PEAK_CAP + 1e-6f)
        assertEquals(1f, SkyLifeLogic.textFloor(0.1f, 0.1f), 0f)
    }

    @Test fun bodiesOverTextAreDimmedAndEaseAtTheEdge() {
        val w = 1920f; val h = 1080f
        val z = SkyLifeLogic.HOME_TEXT_ZONES
        // In the middle of the clock zone: the floor.
        assertEquals(0.3f, SkyLifeLogic.zoneDim(0.15f * w, 0.2f * h, 40f, 40f, w, h, z, 0.3f), 1e-6f)
        // At the top of the arc in the middle: clear of every zone.
        assertEquals(1f, SkyLifeLogic.zoneDim(SkyLifeLogic.arcX(0.5) * w, SkyLifeLogic.arcY(1.0) * h, 40f, 40f, w, h, z, 0.3f), 0f)
        // Half an ease clear of the clock zone's right edge: half way.
        val x = 0.32f * w + 40f + 20f
        assertEquals(0.65f, SkyLifeLogic.zoneDim(x, 0.2f * h, 40f, 40f, w, h, z, 0.3f), 1e-4f)
        // The ambient screen has no zones.
        assertEquals(1f, SkyLifeLogic.zoneDim(0.15f * w, 0.2f * h, 40f, 40f, w, h, FloatArray(0), 0.3f), 0f)
    }

    @Test fun textZonesAreTightAroundTheText() {
        val w = 1920f; val h = 1080f
        val z = SkyLifeLogic.HOME_TEXT_ZONES
        fun dim(px: Float, py: Float) = SkyLifeLogic.zoneDim(px, py, 0f, 1f, w, h, z, 0.3f)
        // A point on each text (pixels on the Vivid screenshot of 2026-12-07) is in a zone.
        val onText = listOf(
            "clock" to (300f to 190f), "date" to (250f to 342f), "network" to (1590f to 112f), "temperature" to (1520f to 250f),
            "weather lines" to (1640f to 345f), "APPS" to (130f to 423f), "app name" to (300f to 540f), "long app name" to (840f to 540f),
        )
        for ((name, p) in onText) assertEquals(name, 0.3f, dim(p.first, p.second), 0f)
        // The gap between the clock and the weather block, and between the date line and "APPS", are free.
        assertEquals(1f, dim(960f, 190f), 0f)
        assertEquals(1f, dim(130f, 386f), 0f)
        // The middle of the sky below the weather and right of the app name is free.
        assertEquals(1f, dim(1200f, 500f), 0f)
    }

    @Test fun theSunIsOneSoftBodyWithoutAnEdge() {
        val s = SkyLifeLogic.SUN_STOPS; val a = SkyLifeLogic.SUN_SHARES
        assertEquals(s.size, a.size)
        assertEquals(0f, s.first(), 0f); assertEquals(1f, s.last(), 0f)
        assertEquals(1f, a.first(), 0f); assertEquals(0f, a.last(), 0f)
        for (i in 1 until s.size) {
            assertTrue(s[i] > s[i - 1] && a[i] <= a[i - 1])
            // No hard edge: never more than the whole core opacity lost over one sun radius.
            val perRadius = (a[i - 1] - a[i]) / ((s[i] - s[i - 1]) * SkyLifeLogic.SUN_REACH)
            assertTrue("stop $i falls $perRadius per radius", perRadius <= 1f)
        }
        // In free sky it still reads as a bright body: at least 0.7 of the core to 0.9 sun radii.
        val at09 = 0.9f / SkyLifeLogic.SUN_REACH
        assertTrue(s.indices.all { s[it] > at09 || a[it] >= 0.7f })
        // One hue: only the alpha falls, so a dimmed sun is a warm glow, not a grey disc.
        val c = SkyLifeLogic.sunColors(0xFFF9EC, 0xF5)
        assertTrue(c.all { (it and 0xFFFFFF) == 0xFFF9EC })
        assertEquals(0xF5, c.first() ushr 24)
        assertEquals(0, c.last() ushr 24)
    }

    @Test fun theSunWarmsNearTheHorizonAndShrinksOverText() {
        val high = 0xFFFFF9EC.toInt(); val low = 0xFFFFB27A.toInt()
        assertEquals(0xFFF9EC, SkyLifeLogic.sunTint(high, low, 1f))
        assertEquals(0xFFB27A, SkyLifeLogic.sunTint(high, low, 0f))
        val mid = SkyLifeLogic.sunTint(high, low, 0.5f)
        assertTrue((mid and 0xFF) in 0x7A..0xEC && (mid shr 16) == 0xFF)
        // Warmer as it fades: blue falls monotonically toward the horizon.
        var last = 0x100
        for (i in 10 downTo 0) { val b = SkyLifeLogic.sunTint(high, low, i / 10f) and 0xFF; assertTrue(b <= last); last = b }
        val floor = SkyLifeLogic.textFloor(0xF5 / 255f)
        assertEquals(1f, SkyLifeLogic.sunScale(1f, floor), 0f)
        assertEquals(SkyLifeLogic.SUN_TEXT_SCALE, SkyLifeLogic.sunScale(floor, floor), 1e-6f)
        assertTrue(SkyLifeLogic.sunScale((1f + floor) / 2, floor) in SkyLifeLogic.SUN_TEXT_SCALE..1f)
        assertEquals(1f, SkyLifeLogic.sunScale(1f, 1f), 0f)
        // Over text the sun's whitest point (its core) stays under the clouds' cap.
        assertTrue(floor * 0xF5 / 255f <= SkyLifeLogic.PEAK_CAP + 1e-6f)
    }

    @Test fun theMoonOverTextHasNoDarkDisc() {
        assertTrue(SkyLifeLogic.moonDarkDisc(true, 1f))
        assertTrue(!SkyLifeLogic.moonDarkDisc(true, 0.99f))
        assertTrue(!SkyLifeLogic.moonDarkDisc(true, 0.3f))
        assertTrue(!SkyLifeLogic.moonDarkDisc(false, 1f))
    }

    @Test fun withoutAPlaceTheBodiesFollowTheClock() {
        val (sun, moon) = SkyLifeLogic.bodies(0L, 12 * 60, 0.5, null, null)
        assertEquals(0.5, sun!!.progress, 1e-9)
        assertNull(moon)
        val (sun2, _) = SkyLifeLogic.bodies(Instant.parse("2026-12-07T06:45:00Z").toEpochMilli(), 0, 0.5, 6.9, 79.9)
        assertTrue(sun2 != null && sun2.progress in 0.4..0.6)
    }

    @Test fun previewTimeParsesOnlyTheExactForm() {
        val tz = java.util.TimeZone.getTimeZone("Asia/Colombo")
        assertEquals(Instant.parse("2026-12-24T15:30:00Z").toEpochMilli(), SkyLifeLogic.previewTime("2026-12-24T21:00", tz))
        assertNull(SkyLifeLogic.previewTime("", tz))
        assertNull(SkyLifeLogic.previewTime(null, tz))
        assertNull(SkyLifeLogic.previewTime("2026-12-24 21:00", tz))
        assertNull(SkyLifeLogic.previewTime("2026-13-24T21:00", tz))
        assertNull(SkyLifeLogic.previewTime("2026-12-24T25:00", tz))
        assertNull(SkyLifeLogic.previewTime("tomorrow", tz))
    }
}
