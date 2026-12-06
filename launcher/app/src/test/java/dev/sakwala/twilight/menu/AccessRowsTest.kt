package dev.sakwala.twilight.menu

import dev.sakwala.twilight.home.NowPlayingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessRowsTest {
    private val bools = listOf(true, false)

    @Test
    fun nowPlayingEveryCombination() {
        for (choice in NowPlayingMode.values()) {
            assertEquals(RowPlan(choice, OkAction.STEP), AccessRows.nowPlaying(granted = true, screenAvailable = true, choice = choice))
            assertEquals(RowPlan(choice, OkAction.STEP), AccessRows.nowPlaying(granted = true, screenAvailable = false, choice = choice))
            assertEquals(RowPlan<NowPlayingMode>(null, OkAction.OPEN_SCREEN), AccessRows.nowPlaying(granted = false, screenAvailable = true, choice = choice))
            assertEquals(RowPlan<NowPlayingMode>(null, OkAction.SHOW_HINT), AccessRows.nowPlaying(granted = false, screenAvailable = false, choice = choice))
        }
    }

    @Test
    fun ambientAfterEveryCombination() {
        for (m in intArrayOf(2, 5, 10, 15, 30, 60)) {
            assertEquals(RowPlan(m, OkAction.STEP), AccessRows.ambientAfter(canWrite = true, screenAvailable = true, minutes = m))
            assertEquals(RowPlan(m, OkAction.STEP), AccessRows.ambientAfter(canWrite = true, screenAvailable = false, minutes = m))
            assertEquals(RowPlan<Int>(null, OkAction.OPEN_SCREEN), AccessRows.ambientAfter(canWrite = false, screenAvailable = true, minutes = m))
            assertEquals(RowPlan<Int>(null, OkAction.SHOW_HINT), AccessRows.ambientAfter(canWrite = false, screenAvailable = false, minutes = m))
        }
    }

    @Test
    fun ambientScreenEveryCombination() {
        for (chosen in bools) {
            assertEquals(RowPlan(chosen, OkAction.OPEN_SCREEN), AccessRows.ambientScreen(chosen = chosen, screenAvailable = true))
            assertEquals(RowPlan(chosen, OkAction.SHOW_HINT), AccessRows.ambientScreen(chosen = chosen, screenAvailable = false))
        }
    }

    @Test
    fun okNeverStepsWithoutAccess() {
        for (screen in bools) {
            assertTrue(AccessRows.nowPlaying(false, screen, NowPlayingMode.BOTH).ok != OkAction.STEP)
            assertTrue(AccessRows.ambientAfter(false, screen, 15).ok != OkAction.STEP)
            for (chosen in bools) assertTrue(AccessRows.ambientScreen(chosen, screen).ok != OkAction.STEP)
        }
    }

    private val full = "dev.sakwala.twilight/dev.sakwala.twilight.ambient.AmbientDream"
    private val short = "dev.sakwala.twilight/.ambient.AmbientDream"

    @Test
    fun screensaverNamesTwilightByFullOrShortName() {
        assertTrue(AccessRows.namesDream(full, full, short))
        assertTrue(AccessRows.namesDream(short, full, short))
        assertTrue(AccessRows.namesDream("com.other/.Dream, $short", full, short))
        assertTrue(AccessRows.namesDream("$full,com.other/.Dream", full, short))
    }

    @Test
    fun screensaverNotTwilight() {
        assertFalse(AccessRows.namesDream(null, full, short))
        assertFalse(AccessRows.namesDream("", full, short))
        assertFalse(AccessRows.namesDream(",", full, short))
        assertFalse(AccessRows.namesDream("com.google.android.backdrop/.Backdrop", full, short))
        assertFalse(AccessRows.namesDream("dev.sakwala.twilight/.ambient.Other", full, short))
    }
}
