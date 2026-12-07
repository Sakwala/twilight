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

    @Test fun arcRunsLowFromLeftToRightUnderTheText() {
        assertEquals(0.06f, SkyLifeLogic.arcX(0.0), 1e-6f)
        assertEquals(0.50f, SkyLifeLogic.arcX(0.5), 1e-6f)
        assertEquals(0.94f, SkyLifeLogic.arcX(1.0), 1e-6f)
        // The horizon line at 0.63 of the height, the top of the arc at 0.41: under the clock, date and weather
        // (the lowest of them, the weather lines, ends at 0.353) and above the tiles (about 0.65).
        assertEquals(0.63f, SkyLifeLogic.arcY(0.0), 1e-6f)
        assertEquals(0.41f, SkyLifeLogic.arcY(1.0), 1e-6f)
        assertTrue(SkyLifeLogic.arcY(0.5) in 0.41f..0.63f)
    }

    @Test fun bodiesEaseInOnlyJustAboveTheHorizon() {
        assertEquals(0f, SkyLifeLogic.riseEase(0.0), 0f)
        assertEquals(0.5f, SkyLifeLogic.riseEase(0.02), 1e-6f)
        assertEquals(1f, SkyLifeLogic.riseEase(0.04), 0f)
        assertEquals(1f, SkyLifeLogic.riseEase(0.1), 0f)
        assertEquals(0f, SkyLifeLogic.riseEase(-0.1), 0f)
    }

    /** The sky's colour at the horizon line on [look] for a sky [v]. */
    private fun horizonOf(v: Pair<IntArray, FloatArray>, look: LookChoice) =
        SkyLifeLogic.colorAt(SkyLook.stops(v.first, v.second, look), v.second, SkyLifeLogic.ARC_BASE)

    @Test fun colorAtFollowsTheGradient() {
        val c = intArrayOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFF0000FF.toInt())
        val p = floatArrayOf(0f, 0.5f, 1f)
        assertEquals(0xFF000000.toInt(), SkyLifeLogic.colorAt(c, p, 0f))
        assertEquals(0xFF808080.toInt(), SkyLifeLogic.colorAt(c, p, 0.25f))
        assertEquals(0xFF0000FF.toInt(), SkyLifeLogic.colorAt(c, p, 1f))
        assertEquals(0xFF0000FF.toInt(), SkyLifeLogic.colorAt(c, p, 1.2f))
        assertEquals(0xFF999999.toInt(), SkyLifeLogic.darken(0xFFCCCCCC.toInt(), 0.25f))
    }

    @Test fun ridgesByDayAreHazyHillsNotBlack() {
        for (look in listOf(LookChoice.BRIGHT, LookChoice.VIVID)) for ((name, v) in listOf("dawn" to dawn, "dusk" to dusk)) {
            val sky = horizonOf(v, look)
            val far = SkyLifeLogic.ridgeColor(sky, false, look, false, false)
            val near = SkyLifeLogic.ridgeColor(sky, false, look, true, false)
            assertEquals(SkyLifeLogic.darken(sky, 0.12f), far)
            assertEquals(SkyLifeLogic.darken(sky, 0.22f), near)
            val l = TileLadder.luminance(near)
            // The bottom third is the near ridge: a blue hill, clearly not near-black (Bright's dusk, the darkest, is
            // #19314C: HSL lightness 0.20, 1.6:1 against black).
            val hsl = TileLadder.toHsl(near)
            val msg = "$look $name near ${Integer.toHexString(near)} L=${hsl[2]} Y=$l sky ${Integer.toHexString(sky)}"
            assertTrue(msg, hsl[2] >= 0.19f && TileLadder.contrast(near, 0xFF000000.toInt()) >= 1.5)
            assertTrue(msg, hsl[0] in 190f..250f && hsl[1] >= 0.3f)
            assertTrue(TileLadder.luminance(far) > l && l < TileLadder.luminance(sky))
            // Not flat: each ridge gets 10 % darker towards the foot, still a blue hill there.
            for (crest in listOf(far, near)) {
                val foot = SkyLifeLogic.ridgeFoot(crest)
                assertEquals(SkyLifeLogic.darken(crest, 0.10f), foot)
                val fh = TileLadder.toHsl(foot)
                assertTrue("$msg foot ${Integer.toHexString(foot)}", TileLadder.luminance(foot) < TileLadder.luminance(crest))
                assertTrue("$msg foot ${Integer.toHexString(foot)}", fh[0] in 190f..250f && fh[1] >= 0.3f && fh[2] >= 0.15f)
            }
        }
        // The gradients start at each ridge's highest point.
        assertEquals(0.588f, SkyLifeLogic.RIDGE_FAR_TOP, 1e-6f)
        assertEquals(0.632f, SkyLifeLogic.RIDGE_NEAR_TOP, 1e-6f)
    }

    @Test fun ridgesRunAcrossTheWholeWidthAroundTheHorizonLine() {
        for (r in listOf(SkyLifeLogic.RIDGE_FAR, SkyLifeLogic.RIDGE_NEAR)) {
            assertEquals(1, r.size % 6)
            assertTrue(r.size >= 1 + 3 * 6)
            var i = 1; var lastX = 0f
            while (i < r.size) {
                assertTrue(r[i] > lastX && r[i + 2] > r[i] && r[i + 4] > r[i + 2])
                lastX = r[i + 4]; i += 6
            }
            assertEquals(1f, lastX, 0f)
            i = 0
            while (i < r.size) { assertTrue("${r[i]}", r[i] in 0.58f..0.67f); i += 2 }
        }
        // The near ridge lies lower than the far one at both ends; stars stay above the highest crest.
        assertTrue(SkyLifeLogic.RIDGE_NEAR[0] > SkyLifeLogic.RIDGE_FAR[0])
        assertTrue(SkyLifeLogic.RIDGE_NEAR.last() > SkyLifeLogic.RIDGE_FAR.last())
        assertEquals(0.588f, SkyLifeLogic.RIDGE_TOP, 1e-6f)
        // A body on the horizon line is behind the land: its centre is below the highest crest.
        assertTrue(SkyLifeLogic.arcY(0.0) > SkyLifeLogic.RIDGE_TOP)
    }

    @Test fun ridgesAtNightOnDeepAndOnTheAmbientScreenAreDarker() {
        for (near in listOf(false, true)) {
            val day = SkyLifeLogic.ridgeShare(false, LookChoice.BRIGHT, near, false)
            val deep = SkyLifeLogic.ridgeShare(false, LookChoice.DEEP, near, false)
            val night = SkyLifeLogic.ridgeShare(true, LookChoice.BRIGHT, near, false)
            assertTrue(deep > day + 0.15f && night > deep)
            assertEquals(night, SkyLifeLogic.ridgeShare(true, LookChoice.DEEP, near, false), 0f)
            for (look in LookChoice.values()) for (n in listOf(false, true))
                assertTrue(SkyLifeLogic.ridgeShare(n, look, near, true) > SkyLifeLogic.ridgeShare(n, look, near, false))
        }
        // The near ridge is always darker than the far one.
        for (look in LookChoice.values()) for (n in listOf(false, true)) for (c in listOf(false, true))
            assertTrue(SkyLifeLogic.ridgeShare(n, look, true, c) > SkyLifeLogic.ridgeShare(n, look, false, c))
    }

    @Test fun whiteTextOverTheLandReads() {
        // The tiles' labels, the input chips and the now-playing card sit over the near ridge now: checked at its crest,
        // its lightest point (the gradient only darkens towards the foot).
        for (look in LookChoice.values()) for ((name, v) in skies) for (calm in listOf(false, true)) {
            val near = SkyLifeLogic.ridgeColor(horizonOf(v, look), name == "night", look, true, calm)
            val c = TileLadder.contrast(SkyLook.TEXT, near)
            assertTrue("$look $name $calm $c", c >= SkyLook.SMALL_TEXT)
        }
    }

    @Test fun theSunWarmsTowardsTheHorizon() {
        assertEquals(1f, SkyLifeLogic.sunWarmth(0.0), 0f)
        assertEquals(0f, SkyLifeLogic.sunWarmth(SkyLifeLogic.WARM_HEIGHT), 0f)
        assertEquals(0f, SkyLifeLogic.sunWarmth(1.0), 0f)
        assertEquals(0.5f, SkyLifeLogic.sunWarmth(SkyLifeLogic.WARM_HEIGHT / 2), 1e-6f)
        // Warm white high, orange-gold low: the core's blue falls as it warms, its red stays full.
        val high = SkyLifeLogic.bodyColors(0f)[0]; val low = SkyLifeLogic.bodyColors(1f)[0]
        assertEquals(0xFFFDF0, high and 0xFFFFFF)
        assertEquals(0xFFBE6E, low and 0xFFFFFF)
        var last = 0x100
        for (i in 0..10) { val b = SkyLifeLogic.bodyColors(i / 10f)[0] and 0xFF; assertTrue(b <= last); last = b }
    }

    @Test fun theSunHasThreeSoftLayers() {
        for ((stops, colors) in listOf(
            SkyLifeLogic.HAZE_STOPS to SkyLifeLogic.hazeColors(0.5f),
            SkyLifeLogic.CORONA_STOPS to SkyLifeLogic.coronaColors(0.5f),
            SkyLifeLogic.BODY_STOPS to SkyLifeLogic.bodyColors(0.5f),
        )) {
            assertEquals(stops.size, colors.size)
            assertEquals(0f, stops.first(), 0f); assertEquals(1f, stops.last(), 0f)
            for (i in 1 until stops.size) assertTrue(stops[i] > stops[i - 1] && (colors[i] ushr 24) <= (colors[i - 1] ushr 24))
            // Every layer ends in nothing: no edge.
            assertEquals(0, colors.last() ushr 24)
        }
        assertEquals(Math.round(SkyLifeLogic.HAZE_PEAK * 255), SkyLifeLogic.hazeColors(0f)[0] ushr 24)
        assertEquals(Math.round(SkyLifeLogic.CORONA_PEAK * 255), SkyLifeLogic.coronaColors(0f)[0] ushr 24)
        assertEquals(Math.round(SkyLifeLogic.BODY_PEAK * 255), SkyLifeLogic.bodyColors(0f)[0] ushr 24)
    }

    /**
     * The haze does not count for the text zones: at its whitest point ([SkyLifeLogic.HAZE_PEAK], 0.12) over every sky
     * stop behind the text, on every look, at any warmth, white text keeps 3:1 on its own. (It is weaker than the
     * clouds' cap, 0.34 of white, and its colour is darker than white.)
     */
    @Test fun theHazeLeavesWhiteTextReadable() {
        assertTrue(SkyLifeLogic.HAZE_PEAK < SkyLifeLogic.PEAK_CAP)
        for (look in LookChoice.values()) for ((name, v) in skies) {
            val stops = SkyLook.stops(v.first, v.second, look)
            for (i in stops.indices) if (v.second[i] <= SkyLook.NAME_ZONE) for (warm in listOf(0f, 0.5f, 1f)) {
                val under = TileLadder.over(SkyLifeLogic.hazeColors(warm)[0], stops[i])
                val c = TileLadder.contrast(SkyLook.TEXT, under)
                assertTrue("$look $name $i $warm $c", c >= SkyLook.LARGE_TEXT)
            }
        }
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

    @Test fun aBodyHighOnTheArcIsNotDimmedByTheDateOrTheWeatherLines() {
        val w = 1920f; val h = 1080f
        val all = SkyLifeLogic.HOME_TEXT_ZONES
        val date = all.copyOfRange(4, 8)
        val weather = all.copyOfRange(16, 20)
        assertEquals(0.341f, date[3], 0f)
        assertEquals(0.353f, weather[3], 0f)
        for (r in listOf(SkyLifeLogic.SUN_SIZE * h, SkyLifeLogic.MOON_SIZE * h)) {
            val reach = r * SkyLifeLogic.DIM_REACH; val ease = r * SkyLifeLogic.DIM_EASE
            // At the top of the arc (progress 0.5, height 1): fully undimmed by both.
            val topX = SkyLifeLogic.arcX(0.5) * w; val topY = SkyLifeLogic.arcY(1.0) * h
            for (z in listOf(date, weather)) assertEquals(1f, SkyLifeLogic.zoneDim(topX, topY, reach, ease, w, h, z, 0.3f), 0f)
            // Straight under the date line, the arc's top is more than reach and ease below it.
            assertTrue("$r", topY - date[3] * h >= reach + ease)
            // Everywhere along the arc (height = sin(pi * progress)) neither the date line nor the weather lines dim it.
            for (i in 0..200) {
                val p = i / 200.0
                val x = SkyLifeLogic.arcX(p) * w; val y = SkyLifeLogic.arcY(Math.sin(Math.PI * p)) * h
                for (z in listOf(date, weather)) assertEquals("$r $p", 1f, SkyLifeLogic.zoneDim(x, y, reach, ease, w, h, z, 0.3f), 0f)
            }
        }
        // The moon also clears the weather lines straight under them at the arc's top height.
        val m = SkyLifeLogic.MOON_SIZE * h
        assertTrue(SkyLifeLogic.arcY(1.0) * h - weather[3] * h >= m * (SkyLifeLogic.DIM_REACH + SkyLifeLogic.DIM_EASE))
    }

    @Test fun textZonesAreTightAroundTheText() {
        val w = 1920f; val h = 1080f
        val z = SkyLifeLogic.HOME_TEXT_ZONES
        fun dim(px: Float, py: Float) = SkyLifeLogic.zoneDim(px, py, 0f, 1f, w, h, z, 0.3f)
        // A point on each text (pixels on the Vivid screenshot of 2026-12-07) is in a zone.
        val onText = listOf(
            "clock" to (300f to 190f), "date" to (250f to 342f), "network" to (1590f to 112f), "temperature" to (1520f to 250f),
            "weather lines" to (1640f to 345f),
        )
        for ((name, p) in onText) assertEquals(name, 0.3f, dim(p.first, p.second), 0f)
        // The gap between the clock and the weather block, and between the date line and "APPS", are free.
        assertEquals(1f, dim(960f, 190f), 0f)
        assertEquals(1f, dim(130f, 386f), 0f)
        // The middle of the sky below the weather and right of the app name is free.
        assertEquals(1f, dim(1200f, 500f), 0f)
    }

    @Test fun theHeroTextDimsOnlyAsWideAsItIs() {
        val w = 1920f; val h = 1080f
        val z = SkyLifeLogic.HOME_TEXT_ZONES
        val r = SkyLifeLogic.SUN_SIZE * h
        // "APPS" and "YouTube" as laid out on the 1920 x 1080 screenshot of 2026-12-07 (px in the sky view).
        val rects = floatArrayOf(99f, 416f, 164f, 431f, 99f, 483f, 557f, 591f, 0f, 0f, 0f, 0f)
        fun dim(x: Float, y: Float, n: Int = 2) = SkyLifeLogic.zoneDim(x, y, r * SkyLifeLogic.DIM_REACH, r * SkyLifeLogic.DIM_EASE, w, h, z, 0.3f, rects, n)
        // The 10:00 sun (x 0.35, y 0.42) is right of "YouTube" and is not dimmed (the old fixed allowance to 0.45 of the width dimmed it).
        assertEquals(1f, dim(0.35f * w, 0.42f * h), 0f)
        // Over the name it is at the floor; over "APPS" too.
        assertEquals(0.3f, dim(300f, 540f), 0f)
        assertEquals(0.3f, dim(130f, 423f), 0f)
        // Only the first count rectangles count: the third (empty) one and the rest are ignored.
        assertEquals(1f, dim(300f, 540f, 0), 0f)
        assertEquals(1f, SkyLifeLogic.zoneDim(1f, 1f, 0f, 1f, w, h, FloatArray(0), 0.3f, rects, 3), 0f)
        // Just clear of the name's right edge by reach plus half the ease: half way.
        val x = 557f + r * SkyLifeLogic.DIM_REACH + r * SkyLifeLogic.DIM_EASE / 2
        assertEquals(0.65f, dim(x, 540f), 1e-4f)
    }

    @Test fun theSunShrinksOverTextAndStaysUnderTheCap() {
        val floor = SkyLifeLogic.textFloor(SkyLifeLogic.BODY_PEAK, SkyLifeLogic.CORONA_PEAK)
        assertEquals(1f, SkyLifeLogic.sunScale(1f, floor), 0f)
        assertEquals(SkyLifeLogic.SUN_TEXT_SCALE, SkyLifeLogic.sunScale(floor, floor), 1e-6f)
        assertTrue(SkyLifeLogic.sunScale((1f + floor) / 2, floor) in SkyLifeLogic.SUN_TEXT_SCALE..1f)
        assertEquals(1f, SkyLifeLogic.sunScale(1f, 1f), 0f)
        // Over text the body over its corona stays under the clouds' cap.
        assertTrue(floor * (SkyLifeLogic.BODY_PEAK + SkyLifeLogic.CORONA_PEAK) <= SkyLifeLogic.PEAK_CAP + 1e-6f)
    }

    @Test fun theMoonsHaloGrowsWithTheLitFraction() {
        assertEquals(2.2f, SkyLifeLogic.haloReach(0.0), 1e-6f)
        assertEquals(4.2f, SkyLifeLogic.haloReach(1.0), 1e-6f)
        assertTrue(SkyLifeLogic.haloPeak(0.5) in SkyLifeLogic.haloPeak(0.0)..SkyLifeLogic.haloPeak(1.0))
        assertEquals(0.30f, SkyLifeLogic.haloPeak(1.0), 1e-6f)
        for (lit in listOf(0.1, 0.5, 1.0)) {
            val st = SkyLifeLogic.haloStops(lit); val c = SkyLifeLogic.haloColors(lit)
            assertEquals(st.size, c.size)
            assertTrue(st[1] > 0f && st[1] < 1f)
            assertEquals(0, c.last() ushr 24)
        }
    }

    @Test fun theMoonsLitPartIsShadedWithSoftMariaInsideTheDisc() {
        val m = SkyLifeLogic.MARIA
        assertEquals(0, m.size % 3)
        assertTrue(m.size / 3 in 3..6)
        for (i in 0 until m.size / 3) {
            val d = Math.hypot(m[i * 3].toDouble(), m[i * 3 + 1].toDouble())
            assertTrue("mare $i", d + m[i * 3 + 2] <= 1.0)
        }
        // Soft: every patch falls to nothing at its edge, and only darkens a little.
        val c = SkyLifeLogic.mareColors()
        assertEquals(0, c.last() ushr 24)
        assertTrue((c.first() ushr 24) <= 0x40)
        // The gradient reaches the far edge from its shifted centre; brightest at the upper left.
        assertTrue(SkyLifeLogic.LIT_REACH >= 1f + SkyLifeLogic.LIT_SHIFT * Math.sqrt(2.0))
        val lc = SkyLifeLogic.litColors()
        assertTrue(TileLadder.luminance(lc[0]) > TileLadder.luminance(lc.last()))
        // Over text the lit part with the fullest halo stays under the clouds' cap.
        assertTrue(SkyLifeLogic.MOON_FLOOR * (SkyLifeLogic.LIT_PEAK + SkyLifeLogic.haloPeak(1.0)) <= SkyLifeLogic.PEAK_CAP + 1e-6f)
        // By day the moon is washed to about half; the earthshine is faint.
        assertEquals(0.5f, SkyLifeLogic.DAY_MOON, 0.05f)
        assertTrue((SkyLifeLogic.EARTHSHINE ushr 24) <= 0x30)
    }

    @Test fun aDimmedSunIsAGlowWithoutADisc() {
        val floor = SkyLifeLogic.textFloor(SkyLifeLogic.BODY_PEAK, SkyLifeLogic.CORONA_PEAK)
        assertTrue(floor < 1f)
        // The body: full in free sky, gone at the floor (not at the floor's share), between in the ease.
        assertEquals(1f, SkyLifeLogic.sunBodyShare(1f, floor), 0f)
        assertEquals(0f, SkyLifeLogic.sunBodyShare(floor, floor), 0f)
        assertEquals(0.5f, SkyLifeLogic.sunBodyShare((1f + floor) / 2, floor), 1e-5f)
        assertEquals(1f, SkyLifeLogic.sunBodyShare(0.2f, 1f), 0f)
        // Over text the corona stays at the capped strength, warm, and the 3:1 cap holds with the body gone.
        val over = floor * SkyLifeLogic.CORONA_PEAK + SkyLifeLogic.sunBodyShare(floor, floor) * SkyLifeLogic.BODY_PEAK
        assertTrue(over > 0f && over <= SkyLifeLogic.PEAK_CAP + 1e-6f)
        val c = SkyLifeLogic.coronaColors(0f)[0]
        assertTrue(((c shr 16) and 0xFF) > (c and 0xFF))
    }

    @Test fun aDimmedMoonHasNoMaria() {
        assertTrue(SkyLifeLogic.mariaShown(1f))
        assertTrue(!SkyLifeLogic.mariaShown(0.99f))
        assertTrue(!SkyLifeLogic.mariaShown(SkyLifeLogic.MOON_FLOOR))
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
