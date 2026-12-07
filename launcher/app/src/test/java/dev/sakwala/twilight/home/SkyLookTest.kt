package dev.sakwala.twilight.home

import dev.sakwala.twilight.apps.TileLadder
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

    /** The light tints that colour the large app name (design rows and the neutral one) and a light tint at every hue. */
    private val heroTints = listOf(0xFFFFA393, 0xFFFFA2A9, 0xFF7BCFFF, 0xFFBFC4CD, 0xFF8CD9A1, 0xFFD0B2FF, 0xFFFFAD77).map { c(it) } +
        (0 until 360 step 10).map { TileLadder.fromHsl(it.toFloat(), 1f, 0.78f) }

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
    fun theLargeAppNameReadsOnTheSkyAroundIt() {
        // The name sits about half-way down: the stops at or above 0.72 frame it.
        val worst = HashMap<String, Double>()
        for (look in LookChoice.values()) for ((name, stops) in lifted(look)) {
            val pos = skies.getValue(name).second
            for (i in stops.indices) if (pos[i] in 0.4f..0.72f) for (t in heroTints) {
                val k = "$look $name $i"
                worst[k] = minOf(worst[k] ?: 99.0, TileLadder.contrast(t, stops[i]))
            }
        }
        for ((k, v) in worst) assertTrue("$k $v", v >= SkyLook.LARGE_TEXT)
    }
}
