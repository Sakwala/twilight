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
        assertEquals(0.20f, SkyLifeLogic.arcX(0.0), 1e-6f)
        assertEquals(0.50f, SkyLifeLogic.arcX(0.5), 1e-6f)
        assertEquals(0.80f, SkyLifeLogic.arcX(1.0), 1e-6f)
        // The horizon line at 0.63 of the height at both ends; the top, in the free middle of the sky, at 0.165.
        assertEquals(0.63f, SkyLifeLogic.arcY(0.0), 1e-6f)
        assertEquals(0.63f, SkyLifeLogic.arcY(1.0), 1e-6f)
        assertEquals(0.165f, SkyLifeLogic.arcY(0.5), 1e-6f)
    }

    @Test fun arcIsOnePlainSymmetricArc() {
        for (i in 0..1000) {
            val p = i / 1000.0
            assertEquals("progress $p", SkyLifeLogic.arcY(p), SkyLifeLogic.arcY(1 - p), 1e-6f)
        }
        assertEquals((0.63 - 0.465 * Math.sin(Math.PI / 4)).toFloat(), SkyLifeLogic.arcY(0.25), 0.001f)
    }

    @Test fun arcStaysUnderTheClockAndTheWeatherAtItsSides() {
        // The clock and date end at about x 0.29, the weather begins at about x 0.70; both end above y 0.36.
        for (i in 0..1000) {
            val p = i / 1000.0
            val x = SkyLifeLogic.arcX(p)
            if (x < 0.30f || x > 0.70f) assertTrue("progress $p y ${SkyLifeLogic.arcY(p)}", SkyLifeLogic.arcY(p) >= 0.36f)
        }
    }

    @Test fun arcIsContinuousAndRisesToTheMiddleThenFalls() {
        for (i in 0 until 1000) {
            val a = SkyLifeLogic.arcY(i / 1000.0)
            val b = SkyLifeLogic.arcY((i + 1) / 1000.0)
            assertTrue("step at $i", Math.abs(a - b) <= 0.004f)
            if (i < 500) assertTrue("falls at $i", b < a) else assertTrue("rises at $i", b > a)
        }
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

    @Test fun ridgesByDayAreDarkNavyGround() {
        for (look in LookChoice.values()) for ((name, v) in listOf("dawn" to dawn, "dusk" to dusk)) {
            val sky = horizonOf(v, look)
            val far = SkyLifeLogic.ridgeColor(sky, false, look, false, false)
            val near = SkyLifeLogic.ridgeColor(sky, false, look, true, false)
            assertEquals(SkyLifeLogic.lerpArgb(sky or (0xFF shl 24), SkyLifeLogic.LAND_NAVY, 0.78f), far)
            assertEquals(SkyLifeLogic.lerpArgb(sky or (0xFF shl 24), SkyLifeLogic.LAND_NAVY, 0.94f), near)
            val msg = "$look $name far ${Integer.toHexString(far)} near ${Integer.toHexString(near)} sky ${Integer.toHexString(sky)}"
            // A slightly lighter far ridge, a darker near ridge, both darker than the sky, both still navy (blue the strongest).
            assertTrue(msg, TileLadder.luminance(far) > TileLadder.luminance(near))
            assertTrue(msg, TileLadder.luminance(far) < TileLadder.luminance(sky))
            for (c in listOf(far, near)) assertTrue(msg, (c and 0xFF) >= ((c shr 16) and 0xFF) && (c and 0xFF) >= ((c shr 8) and 0xFF))
            // Not flat: each ridge gets 10 % darker towards the foot.
            for (crest in listOf(far, near)) {
                val foot = SkyLifeLogic.ridgeFoot(crest)
                assertEquals(SkyLifeLogic.darken(crest, 0.10f), foot)
                assertTrue("$msg foot ${Integer.toHexString(foot)}", TileLadder.luminance(foot) < TileLadder.luminance(crest))
            }
        }
        // Crest colours of a pure sky colour 0xFF3C78C8: far 0.78 and near 0.94 towards the navy (19,36,64 and 10,18,36).
        assertEquals(0xFF132440.toInt(), SkyLifeLogic.ridgeColor(0xFF3C78C8.toInt(), false, LookChoice.BRIGHT, false, false))
        assertEquals(0xFF0A1224.toInt(), SkyLifeLogic.ridgeColor(0xFF3C78C8.toInt(), false, LookChoice.BRIGHT, true, false))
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

    private fun minY(r: FloatArray): Float { var m = r[0]; for (i in 0 until r.size step 2) m = minOf(m, r[i]); return m }
    private fun maxY(r: FloatArray): Float { var m = r[0]; for (i in 0 until r.size step 2) m = maxOf(m, r[i]); return m }

    @Test fun groundWithoutAnAnchorStaysWhereItIs() {
        assertEquals(0.664f, SkyLifeLogic.RIDGE_NEAR_LOW, 1e-6f)
        assertEquals(0.035f, SkyLifeLogic.GROUND_MARGIN, 0f)
        assertEquals(0f, SkyLifeLogic.groundShift(null, 1080f), 0f)
        assertEquals(0f, SkyLifeLogic.groundShift(700f, 0f), 0f)
        assertArrayEquals(SkyLifeLogic.RIDGE_FAR, SkyLifeLogic.shiftRidge(SkyLifeLogic.RIDGE_FAR, 0f), 0f)
        assertEquals(SkyLifeLogic.arcY(0.3), SkyLifeLogic.arcY(0.3, 0f), 0f)
        assertTrue(SkyLook.hourStops(0f) === SkyLook.HOUR_STOPS)
    }

    @Test fun groundOnTheTvStartsAMarginAboveTheFocusedTile() {
        // Chips shown: the focused tile's top at 0.659 of the height.
        val h = 1080f
        val s = SkyLifeLogic.groundShift(0.659f * h, h)
        assertEquals(-0.04f, s, 1e-5f)
        val far = SkyLifeLogic.shiftRidge(SkyLifeLogic.RIDGE_FAR, s)
        val near = SkyLifeLogic.shiftRidge(SkyLifeLogic.RIDGE_NEAR, s)
        assertEquals(0.548f, minY(far), 1e-5f)
        // The far crest's point at 0.632 with no anchor; every y moves by the same amount.
        assertEquals(0.592f, far[10], 1e-5f)
        for (i in 0 until far.size step 2) assertEquals(SkyLifeLogic.RIDGE_FAR[i] + s, far[i], 1e-6f)
        assertEquals(0.592f, minY(near), 1e-5f)
        assertEquals(0.624f, maxY(near), 1e-5f)
        // The near ridge's lowest point is the margin above the tile; x never moves.
        assertEquals(0.659f - SkyLifeLogic.GROUND_MARGIN, maxY(near), 1e-5f)
        for (i in 1 until far.size step 2) assertEquals(SkyLifeLogic.RIDGE_FAR[i], far[i], 0f)
        // The horizon line moves with the ground; the arc's top stays.
        assertEquals(0.59f, SkyLifeLogic.arcY(0.0, s), 1e-5f)
        assertEquals(0.59f, SkyLifeLogic.arcY(1.0, s), 1e-5f)
        assertEquals(0.165f, SkyLifeLogic.arcY(0.5, s), 1e-5f)
        assertEquals(0.59f, SkyLook.hourStops(s)[2], 1e-5f)
    }

    @Test fun groundOnTheEmulatorFollowsTheLowerRow() {
        // No chips: the row about 0.09 lower, so the ground moves down 0.05 from where it is with no anchor.
        val h = 720f
        val s = SkyLifeLogic.groundShift(0.749f * h, h)
        assertEquals(0.05f, s, 1e-5f)
        assertEquals(0.749f - SkyLifeLogic.GROUND_MARGIN, maxY(SkyLifeLogic.shiftRidge(SkyLifeLogic.RIDGE_NEAR, s)), 1e-5f)
        assertEquals(0.68f, SkyLifeLogic.arcY(0.0, s), 1e-5f)
        assertEquals(0.165f, SkyLifeLogic.arcY(0.5, s), 1e-5f)
    }

    @Test fun groundShiftIsClampedAndBodiesStillSetBehindTheLand() {
        val h = 1080f
        assertEquals(SkyLifeLogic.GROUND_SHIFT_MIN, SkyLifeLogic.groundShift(0.2f * h, h), 0f)
        assertEquals(SkyLifeLogic.GROUND_SHIFT_MAX, SkyLifeLogic.groundShift(1.2f * h, h), 0f)
        assertEquals(-0.08f, SkyLifeLogic.GROUND_SHIFT_MIN, 0f)
        assertEquals(0.12f, SkyLifeLogic.GROUND_SHIFT_MAX, 0f)
        for (s in listOf(SkyLifeLogic.GROUND_SHIFT_MIN, 0f, SkyLifeLogic.GROUND_SHIFT_MAX)) {
            val top = minOf(minY(SkyLifeLogic.shiftRidge(SkyLifeLogic.RIDGE_FAR, s)), minY(SkyLifeLogic.shiftRidge(SkyLifeLogic.RIDGE_NEAR, s)))
            assertEquals(SkyLifeLogic.RIDGE_TOP + s, top, 1e-5f)
            assertTrue("shift $s", SkyLifeLogic.arcY(0.0, s) > top)
            // The hour skies' stops stay in order.
            val st = SkyLook.hourStops(s)
            assertTrue("shift $s", st[1] < st[2] && st[2] < st[3])
        }
    }

    @Test fun ridgesAtNightAreDarkerAndTheAmbientScreenKeepsLess() {
        for (near in listOf(false, true)) {
            val day = SkyLifeLogic.ridgeShare(false, LookChoice.BRIGHT, near, false)
            assertEquals(day, SkyLifeLogic.ridgeShare(false, LookChoice.DEEP, near, false), 0f)
            assertEquals(day, SkyLifeLogic.ridgeShare(false, LookChoice.VIVID, near, false), 0f)
            val night = SkyLifeLogic.ridgeShare(true, LookChoice.BRIGHT, near, false)
            assertTrue(night > day)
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

    @Test fun theSunHasASoftGlowAndACrispDisc() {
        for ((stops, colors) in listOf(
            SkyLifeLogic.HAZE_STOPS to SkyLifeLogic.hazeColors(0.5f),
            SkyLifeLogic.CORONA_STOPS to SkyLifeLogic.coronaColors(0.5f),
        )) {
            assertEquals(stops.size, colors.size)
            assertEquals(0f, stops.first(), 0f); assertEquals(1f, stops.last(), 0f)
            for (i in 1 until stops.size) assertTrue(stops[i] > stops[i - 1] && (colors[i] ushr 24) <= (colors[i - 1] ushr 24))
            // The haze and the corona end in nothing: no edge.
            assertEquals(0, colors.last() ushr 24)
        }
        // The body is a disc of one radius: the same opacity from the core to the rim, nothing past it.
        val body = SkyLifeLogic.bodyColors(0.5f)
        assertEquals(SkyLifeLogic.BODY_STOPS.size, body.size)
        assertEquals(listOf(0f, 0.82f, 1f), SkyLifeLogic.BODY_STOPS.toList())
        for (c in body) assertEquals(Math.round(SkyLifeLogic.BODY_PEAK * 255), c ushr 24)
        assertEquals(0.044f, SkyLifeLogic.SUN_SIZE, 0f)
        assertEquals(0.037f, SkyLifeLogic.MOON_SIZE, 0f)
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
        // By day the moon is washed to about half; the earthshine is faint.
        assertEquals(0.5f, SkyLifeLogic.DAY_MOON, 0.05f)
        assertTrue((SkyLifeLogic.EARTHSHINE ushr 24) <= 0x30)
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

    @Test fun goldenGlowRisesAndFadesWithTheSun() {
        assertEquals(0f, SkyLifeLogic.glowStrength(-10.0), 0f)
        assertEquals(0f, SkyLifeLogic.glowStrength(-6.0), 0f)
        assertEquals(0.5f, SkyLifeLogic.glowStrength(-3.0), 1e-6f)
        assertEquals(1f, SkyLifeLogic.glowStrength(0.0), 0f)
        assertEquals(1f, SkyLifeLogic.glowStrength(4.0), 0f)
        assertEquals(0.5f, SkyLifeLogic.glowStrength(8.0), 1e-6f)
        assertEquals(0f, SkyLifeLogic.glowStrength(12.0), 0f)
        assertEquals(0f, SkyLifeLogic.glowStrength(40.0), 0f)
        assertEquals(SkyLifeLogic.glowLook(LookChoice.VIVID) / 2, SkyLifeLogic.glowLook(LookChoice.DEEP), 0f)
        // Orange at the horizon, gold above, clear at the edge.
        assertEquals(0xFF8A3D, SkyLifeLogic.glowAt(0f, 1f) and 0xFFFFFF)
        assertEquals(0xFFD27A, SkyLifeLogic.glowAt(0.45f, 1f) and 0xFFFFFF)
        assertEquals(0, SkyLifeLogic.glowAt(1f, 1f) ushr 24)
        assertEquals(SkyLifeLogic.arcX(0.0), SkyLifeLogic.glowX(null, true), 0f)
        assertEquals(SkyLifeLogic.arcX(1.0), SkyLifeLogic.glowX(null, false), 0f)
        assertEquals(SkyLifeLogic.arcX(0.1), SkyLifeLogic.glowX(0.1, true), 0f)
    }

    @Test fun theGoldenBandRunsAlongTheWholeHorizonAndIsBrightestUnderTheSun() {
        // Full under the sun, 45 % at the far side, in proportion to the distance on the near side.
        val left = SkyLifeLogic.bandMask(0.2f)
        assertEquals(1f, left[1], 0f)
        assertEquals(1f - 0.55f * 0.2f / 0.8f, left[0], 1e-6f)
        assertEquals(SkyLifeLogic.BAND_FAR, left[2], 1e-6f)
        val mid = SkyLifeLogic.bandMask(0.5f)
        assertEquals(mid[0], mid[2], 1e-6f)
        assertEquals(SkyLifeLogic.BAND_FAR, mid[0], 1e-6f)
        for (i in 0..20) for (a in SkyLifeLogic.bandMask(i / 20f)) assertTrue(a in SkyLifeLogic.BAND_FAR..1f)
        // About 0.28 of the height, centred on the horizon line: orange on the line, gold above, clear at both edges.
        assertEquals(0.28f, SkyLifeLogic.BAND_HEIGHT, 0.02f)
        val cs = SkyLifeLogic.bandColors()
        val st = SkyLifeLogic.BAND_STOPS
        assertEquals(0.5f, st[2], 0f)
        assertEquals(SkyLifeLogic.GLOW_ORANGE, cs[2])
        assertEquals(0, cs[0] ushr 24)
        assertEquals(0, cs[3] ushr 24)
        // The band above the line is the glow's profile: r 0 on the line, 1 at the top.
        for (r in listOf(0f, 0.2f, 0.45f, 0.7f, 1f)) {
            assertEquals(SkyLifeLogic.glowAt(r, 1f), SkyLifeLogic.colorAt(cs, st, 0.5f - r * 0.5f))
        }
    }
}
