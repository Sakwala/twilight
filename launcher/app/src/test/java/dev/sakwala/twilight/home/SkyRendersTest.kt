package dev.sakwala.twilight.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyRendersTest {
    private val dusk = SkyRenders.Key(Sky.DUSK, 960, 540, LookChoice.DEEP, 0f)

    @Test
    fun aRenderAlreadyQueuedIsNotQueuedAgain() {
        val r = SkyRenders()
        assertTrue(r.tryQueue(dusk))
        assertFalse(r.tryQueue(dusk.copy()))
        assertTrue(r.isInFlight(dusk))
    }

    @Test
    fun anotherSizeLookOrShiftIsADifferentRender() {
        val r = SkyRenders()
        assertTrue(r.tryQueue(dusk))
        assertTrue(r.tryQueue(dusk.copy(width = 640)))
        assertTrue(r.tryQueue(dusk.copy(look = LookChoice.values().first { it != LookChoice.DEEP })))
        val hour = SkyRenders.Key(Sky.TWILIGHT, 960, 540, LookChoice.DEEP, 0f)
        assertTrue(r.tryQueue(hour))
        assertTrue(r.tryQueue(hour.copy(shift = 0.05f)))
    }

    @Test
    fun aFinishedRenderMayBeQueuedAgain() {
        val r = SkyRenders()
        r.tryQueue(dusk)
        r.finish(dusk, rendered = false, skipped = false, ready = false)
        assertFalse(r.isInFlight(dusk))
        assertTrue(r.tryQueue(dusk))
    }

    @Test
    fun onlyTheHourSkiesDependOnTheHorizonShift() {
        assertEquals(0f, SkyRenders.shiftFor(Sky.DUSK, 0.04f), 0f)
        assertEquals(0f, SkyRenders.shiftFor(Sky.NIGHT, 0.04f), 0f)
        assertEquals(0.04f, SkyRenders.shiftFor(Sky.TWILIGHT, 0.04f), 0f)
        assertEquals(0.04f, SkyRenders.shiftFor(Sky.GOLDEN, 0.04f), 0f)
    }

    @Test
    fun theMixWantsBothSkiesButNotDark() {
        val w = SkyRenders.wantedFor(Sky.DARK, Sky.GOLDEN, 960, 540, LookChoice.DEEP, 0.02f)
        assertEquals(setOf(SkyRenders.Key(Sky.GOLDEN, 960, 540, LookChoice.DEEP, 0.02f)), w)
        assertEquals(1, SkyRenders.wantedFor(Sky.DUSK, Sky.DUSK, 960, 540, LookChoice.DEEP, 0f).size)
        assertEquals(2, SkyRenders.wantedFor(Sky.DUSK, Sky.NIGHT, 960, 540, LookChoice.DEEP, 0f).size)
    }

    @Test
    fun aJobIsWantedOnlyWhileItsKeyIsInTheWantedSet() {
        val r = SkyRenders()
        assertFalse(r.isWanted(dusk))
        r.wanted = SkyRenders.wantedFor(Sky.DUSK, Sky.NIGHT, 960, 540, LookChoice.DEEP, 0.3f)
        assertTrue(r.isWanted(dusk))
        r.wanted = SkyRenders.wantedFor(Sky.NIGHT, Sky.DAWN, 960, 540, LookChoice.DEEP, 0f)
        assertFalse(r.isWanted(dusk))
        r.wanted = SkyRenders.wantedFor(Sky.DUSK, Sky.NIGHT, 1280, 720, LookChoice.DEEP, 0f)
        assertFalse(r.isWanted(dusk))
    }

    @Test
    fun aWantedRenderIsStoredAndAStaleOneRecycled() {
        val r = SkyRenders()
        r.wanted = setOf(dusk)
        r.tryQueue(dusk)
        assertEquals(SkyRenders.Outcome.STORE, r.finish(dusk, rendered = true, skipped = false, ready = false))
        r.tryQueue(dusk)
        assertEquals(SkyRenders.Outcome.RECYCLE, r.finish(dusk, rendered = true, skipped = false, ready = true))
        r.wanted = emptySet()
        r.tryQueue(dusk)
        assertEquals(SkyRenders.Outcome.RECYCLE, r.finish(dusk, rendered = true, skipped = false, ready = false))
    }

    @Test
    fun aSkippedJobWantedAgainIsRequeuedAndAFailedOneIsNot() {
        val r = SkyRenders()
        r.wanted = setOf(dusk)
        r.tryQueue(dusk)
        assertEquals(SkyRenders.Outcome.REQUEUE, r.finish(dusk, rendered = false, skipped = true, ready = false))
        r.tryQueue(dusk)
        assertEquals(SkyRenders.Outcome.NOTHING, r.finish(dusk, rendered = false, skipped = false, ready = false))
        r.wanted = emptySet()
        r.tryQueue(dusk)
        assertEquals(SkyRenders.Outcome.NOTHING, r.finish(dusk, rendered = false, skipped = true, ready = false))
    }
}
