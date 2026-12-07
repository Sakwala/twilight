package dev.sakwala.twilight.home

import dev.sakwala.twilight.apps.TileLadder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyLookTest {
    private fun c(v: Long) = v.toInt()

    /** res/values/colors.xml's gradients with the positions SkyDrawable gives them. */
    private val skies = mapOf(
        "dusk" to (intArrayOf(c(0xFF0B1131), c(0xFF1C1946), c(0xFF3A1F4F), c(0xFF5A2448)) to floatArrayOf(0f, 0.45f, 0.72f, 1f)),
        "night" to (intArrayOf(c(0xFF04060E), c(0xFF081227), c(0xFF0C1C38)) to floatArrayOf(0f, 0.5f, 1f)),
        "dawn" to (intArrayOf(c(0xFF0D1736), c(0xFF232E5E), c(0xFF3F4473), c(0xFF594F7E)) to floatArrayOf(0f, 0.45f, 0.72f, 1f)),
    )

    /** The light tints that colour the large app name on [look]: design rows, the neutral one, and the tint at every hue. */
    private fun heroTints(look: LookChoice) = listOf(0xFFFFA393, 0xFFFFA2A9, 0xFF7BCFFF, 0xFFBFC4CD, 0xFF8CD9A1, 0xFFD0B2FF, 0xFFFFAD77).map { c(it) } +
        (0 until 360 step 10).map { TileLadder.fromHsl(it.toFloat(), 1f, look.steps?.tint ?: 0.78f) }

    private fun l(c: Int) = TileLadder.toHsl(c)[2]
    private fun lifted(look: LookChoice) = skies.mapValues { (_, v) -> SkyLook.stops(v.first, v.second, look) }

    @Test
    fun deepIsTheSkyAsDesigned() {
        for ((_, v) in skies) assertSame(v.first, SkyLook.stops(v.first, v.second, LookChoice.DEEP))
    }

    @Test
    fun lightnessClimbsDeepBrightVivid() {
        val levels = LookChoice.values().map { lifted(it) }
        for (name in skies.keys) for (i in skies.getValue(name).first.indices) {
            val ls = levels.map { l(it.getValue(name)[i]) }
            assertTrue("$name $i $ls", ls[0] <= ls[1] && ls[1] <= ls[2])
        }
        for (name in skies.keys) assertTrue(l(lifted(LookChoice.BRIGHT).getValue(name)[0]) > l(skies.getValue(name).first[0]))
    }

    @Test
    fun theLightestStopStaysUnderTheCap() {
        for (look in listOf(LookChoice.BRIGHT, LookChoice.VIVID)) for ((name, stops) in lifted(look)) for (s in stops) {
            assertTrue("$look $name ${l(s)}", l(s) <= look.steps!!.skyCap + 0.005f)
        }
    }

    @Test
    fun nightsTopBecomesADeepBlueNotGrey() {
        for (look in listOf(LookChoice.BRIGHT, LookChoice.VIVID)) {
            val top = lifted(look).getValue("night")[0]
            val hsl = TileLadder.toHsl(top)
            assertTrue("$look ${hsl.toList()}", hsl[2] >= 0.13f && hsl[1] >= 0.5f && hsl[0] in 200f..250f)
        }
    }

    @Test
    fun clockDateAndWeatherReadOnTheStopsBehindThem() {
        for (look in LookChoice.values()) for ((name, stops) in lifted(look)) {
            val pos = skies.getValue(name).second
            for (i in stops.indices) {
                val bg = stops[i]
                if (pos[i] <= SkyLook.TEXT_ZONE) {
                    assertTrue("$look $name $i white", TileLadder.contrast(SkyLook.TEXT, bg) >= SkyLook.SMALL_TEXT)
                    assertTrue("$look $name $i secondary", TileLadder.contrast(TileLadder.over(SkyLook.TEXT_SECONDARY, bg), bg) >= SkyLook.SMALL_TEXT)
                }
                assertTrue("$look $name $i chips", TileLadder.contrast(SkyLook.TEXT, bg) >= SkyLook.LARGE_TEXT)
            }
        }
    }

    @Test
    fun lighterSkiesHaveNoVioletToMagentaStop() {
        for (look in listOf(LookChoice.BRIGHT, LookChoice.VIVID)) for ((name, stops) in lifted(look)) for ((i, s) in stops.withIndex()) {
            val h = TileLadder.toHsl(s)[0]
            assertTrue("$look $name $i $h", h < 235f || h > 330f)
        }
    }

    @Test
    fun lighterSkiesRunFromDeeperBlueAtTheTopToCyanBlueBelow() {
        for (look in listOf(LookChoice.BRIGHT, LookChoice.VIVID)) for ((name, stops) in lifted(look)) {
            val hues = stops.map { TileLadder.toHsl(it)[0] }
            for (h in hues) assertTrue("$look $name $hues", h in 200f..232f)
            assertTrue("$look $name $hues", hues.first() > hues.last())
        }
    }

    @Test
    fun deepGlowIsAsDesignedAndWarmGlowsSoftenOnLighterLooks() {
        val warm = intArrayOf(c(0xFFFF9158), c(0x8CFF9158), c(0x00FF9158))
        val cool = intArrayOf(c(0x526FA8D8), c(0x1F6FA8D8), c(0x006FA8D8))
        assertSame(warm, SkyLook.glow(warm, LookChoice.DEEP))
        for (look in listOf(LookChoice.BRIGHT, LookChoice.VIVID)) {
            val g = SkyLook.glow(warm, look)
            assertTrue((g[0] ushr 24) < 0xFF && (g[1] ushr 24) < 0x8C)
            assertTrue(TileLadder.toHsl(g[0] or (0xFF shl 24))[1] < TileLadder.toHsl(warm[0])[1] || TileLadder.toHsl(g[0] or (0xFF shl 24))[2] > TileLadder.toHsl(warm[0])[2])
            assertTrue(SkyLook.glow(cool, look).contentEquals(cool))
        }
    }

    @Test
    fun textOnTheSkyIsWhiteWithASoftShadowOnTheLighterLooksOnly() {
        // Deep keeps the layout's dimmed secondary white and no shadow.
        assertTrue(SkyLook.secondaryText(LookChoice.DEEP) == SkyLook.TEXT_SECONDARY && SkyLook.textShadow(LookChoice.DEEP) == 0)
        for (look in listOf(LookChoice.BRIGHT, LookChoice.VIVID)) {
            assertTrue(SkyLook.secondaryText(look) == SkyLook.TEXT)
            val s = SkyLook.textShadow(look)
            val hsl = TileLadder.toHsl(s or 0xFF000000.toInt())
            // Low opacity, dark, blue: a soft navy, not a black outline.
            assertTrue("${Integer.toHexString(s)}", (s ushr 24) in 0x30..0x80 && hsl[2] < 0.2f && hsl[0] in 210f..250f)
        }
        // The hero's kicker, name and subtitle: the same navy at 60 %, stronger than the soft shadow, on every look.
        val hero = SkyLook.HERO_SHADOW
        assertEquals(Math.round(0.6f * 255), hero ushr 24)
        assertEquals(SkyLook.TEXT_SHADOW and 0xFFFFFF, hero and 0xFFFFFF)
        assertTrue((hero ushr 24) > (SkyLook.TEXT_SHADOW ushr 24))
    }

    /** The gradient's colour at height [y], mixed per channel as LinearGradient does. */
    private fun at(stops: IntArray, pos: FloatArray, y: Float): Int {
        val i = (1 until pos.size).first { y <= pos[it] }
        val t = (y - pos[i - 1]) / (pos[i] - pos[i - 1])
        fun mix(s: Int) = Math.round(((stops[i - 1] shr s) and 0xFF) * (1 - t) + ((stops[i] shr s) and 0xFF) * t)
        return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    @Test
    fun theLargeAppNameReadsOnTheSkyBehindIt() {
        // The name spans 0.44..0.62 of the height (480..590 of 1080 in raw-screenshot-deep.png; lower when the screen has no chips).
        for (look in LookChoice.values()) for ((name, stops) in lifted(look)) {
            val pos = skies.getValue(name).second
            for (y in listOf(0.44f, 0.50f, 0.56f, 0.62f)) for (t in heroTints(look)) {
                val bg = at(stops, pos, y)
                assertTrue("$look $name $y ${Integer.toHexString(t)} ${TileLadder.contrast(t, bg)}", TileLadder.contrast(t, bg) >= SkyLook.LARGE_TEXT)
            }
        }
    }
}
