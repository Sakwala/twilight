package dev.sakwala.twilight.apps

import dev.sakwala.twilight.home.LookChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TileLadderLookTest {
    private fun c(v: Long) = v.toInt()
    private val neutral = Ladder(c(0xFF33353B), c(0xFF474B52), c(0xFFBFC4CD), c(0xFF686D78), c(0xFF8C939E))

    /** The design rows of res/values/colors.xml (youtube, netflix, prime, spotify, dialog, radio_fm) and the neutral one. */
    private val designRows = listOf(
        Ladder(c(0xFF5F1B14), c(0xFF82241C), c(0xFFFFA393), c(0xFFBE352A), c(0xFFF05848)),
        Ladder(c(0xFF5C1B24), c(0xFF802533), c(0xFFFFA2A9), c(0xFFB9374B), c(0xFFEB596C)),
        Ladder(c(0xFF003A5B), c(0xFF00507E), c(0xFF7BCFFF), c(0xFF0076B8), c(0xFF009DE8)),
        Ladder(c(0xFF02411E), c(0xFF005A2A), c(0xFF8CD9A1), c(0xFF00843E), c(0xFF26AD5E)),
        Ladder(c(0xFF3E275E), c(0xFF563682), c(0xFFD0B2FF), c(0xFF7E50BD), c(0xFFA573EE)),
        Ladder(c(0xFF592300), c(0xFF7B3000), c(0xFFFFAD77), c(0xFFB44700), c(0xFFE46A00)),
        neutral,
    )

    /** Every hue around the wheel at a few saturations, as the icon reader would find them, plus grey. */
    private val sources = (0 until 360 step 10).flatMap { h -> listOf(0.3f, 0.6f, 1f).map { s -> TileLadder.fromHsl(h.toFloat(), s, 0.4f) } } + c(0xFF2A2A2A)

    private fun ladders(look: LookChoice) = sources.map { TileLadder.of(it, neutral, look) } + designRows.map { TileLadder.lift(it, look) }

    private fun l(c: Int) = TileLadder.toHsl(c)[2]
    private fun s(c: Int) = TileLadder.toHsl(c)[1]

    @Test
    fun deepIsTheDesignBitForBit() {
        for (src in sources) assertEquals(TileLadder.of(src, neutral), TileLadder.of(src, neutral, LookChoice.DEEP))
        for (row in designRows) assertSame(row, TileLadder.lift(row, LookChoice.DEEP))
        val red = TileLadder.of(c(0xFF5F1B14), neutral, LookChoice.DEEP)
        assertEquals(red.light, red.icon)
        assertEquals(null, red.iconFocused)
    }

    @Test
    fun lighterLooksClimbInOrderAndTheFocusedFillLeads() {
        for (look in listOf(LookChoice.BRIGHT, LookChoice.VIVID)) for (x in ladders(look)) {
            val steps = listOf(x.dark1, x.dark2, x.mid, x.bright).map { l(it) }
            assertEquals("$look order", steps.sorted(), steps)
            assertTrue("$look focused brighter", TileLadder.luminance(x.mid) > TileLadder.luminance(x.dark2))
            assertTrue("$look focused at least as saturated", s(x.mid) >= s(x.dark2) - 0.02f && s(x.bright) >= s(x.dark2) - 0.02f)
        }
    }

    @Test
    fun eachLevelIsLighterThanTheOneBefore() {
        for (src in sources + c(0xFF5F1B14)) {
            val levels = LookChoice.values().map { TileLadder.of(src, neutral, it) }
            for (i in 1 until levels.size) {
                assertTrue(l(levels[i].dark2) > l(levels[i - 1].dark2))
                assertTrue(l(levels[i].mid) > l(levels[i - 1].mid))
            }
        }
    }

    @Test
    fun colouredTilesKeepTheirSaturation() {
        for (look in listOf(LookChoice.BRIGHT, LookChoice.VIVID)) {
            val min = look.steps!!.minSat - 0.03f
            for (src in sources.dropLast(1)) {
                val x = TileLadder.of(src, neutral, look)
                assertTrue("$look ${Integer.toHexString(src)}", s(x.dark1) >= min && s(x.dark2) >= min)
            }
        }
    }

    @Test
    fun theGlyphIsReadableOnEveryFill() {
        for (look in listOf(LookChoice.BRIGHT, LookChoice.VIVID)) for (x in ladders(look)) {
            for (fill in listOf(x.dark1, x.dark2)) {
                assertTrue("$look idle ${Integer.toHexString(x.icon)} on ${Integer.toHexString(fill)}", TileLadder.contrast(x.icon, fill) >= TileLadder.ICON_CONTRAST)
            }
            val f = x.iconFocused ?: TileLadder.WHITE
            assertTrue("$look focused ${Integer.toHexString(f)} on ${Integer.toHexString(x.mid)}", TileLadder.contrast(f, x.mid) >= TileLadder.ICON_CONTRAST)
        }
    }
}
