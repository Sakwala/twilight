package dev.sakwala.twilight.ambient

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbientLogicTest {
    @Test fun nineMinutesVisitEveryPlace() {
        for (start in listOf(0L, 7L, 29_000_123L)) {
            val seen = (start until start + AmbientLogic.POSITIONS).map { AmbientLogic.cell(it) }.toSet()
            assertEquals((0 until 9).toSet(), seen)
        }
        assertTrue(AmbientLogic.POSITIONS >= 8)
    }

    @Test fun neverTheSamePlaceTwoMinutesRunning() {
        for (m in -50L..10_000L) {
            assertNotEquals("minute $m", AmbientLogic.cell(m), AmbientLogic.cell(m + 1))
            val a = AmbientLogic.offset(m, 1200, 600)
            val b = AmbientLogic.offset(m + 1, 1200, 600)
            assertTrue("minute $m", a[0] != b[0] || a[1] != b[1])
        }
    }

    @Test fun cycleRepeats() {
        assertEquals(AmbientLogic.cell(5), AmbientLogic.cell(5 + AmbientLogic.POSITIONS.toLong()))
    }

    @Test fun offsetStaysInsideTheRoom() {
        for (m in 0L until 9L) {
            val o = AmbientLogic.offset(m, 1001, 401)
            assertTrue(o[0] in 0..1001 && o[1] in 0..401)
        }
        assertArrayEquals(intArrayOf(0, 0), AmbientLogic.offset(0, 1000, 500))
        // Cell 8 (bottom right) reaches the far corner of the room.
        val m8 = (0L until 9L).first { AmbientLogic.cell(it) == 8 }
        assertArrayEquals(intArrayOf(1000, 500), AmbientLogic.offset(m8, 1000, 500))
    }

    @Test fun shuffleIsAPermutation() {
        for (n in listOf(0, 1, 2, 7, 500)) {
            val o = AmbientLogic.shuffle(n, 42L)
            assertEquals(n, o.size)
            assertEquals((0 until n).toList(), o.sorted())
        }
        assertEquals(0, AmbientLogic.shuffle(-3, 1L).size)
    }

    @Test fun shuffleIsStableForASeedAndDiffersAcrossSeeds() {
        assertArrayEquals(AmbientLogic.shuffle(50, 7L), AmbientLogic.shuffle(50, 7L))
        assertTrue(!AmbientLogic.shuffle(50, 7L).contentEquals(AmbientLogic.shuffle(50, 8L)))
        // Actually shuffled: not the plain order.
        assertTrue(!AmbientLogic.shuffle(50, 7L).contentEquals(IntArray(50) { it }))
    }

    @Test fun shuffleSpreadsTheFirstPicture() {
        val firsts = (0L until 400L).map { AmbientLogic.shuffle(10, it)[0] }.toSet()
        assertEquals((0 until 10).toSet(), firsts)
    }

    @Test fun sampleSizeKeepsBothSidesWithinTheScreen() {
        assertEquals(1, AmbientLogic.sampleSize(1920, 1080, 1920, 1080))
        assertEquals(1, AmbientLogic.sampleSize(800, 600, 1920, 1080))
        assertEquals(2, AmbientLogic.sampleSize(1921, 1080, 1920, 1080))
        assertEquals(2, AmbientLogic.sampleSize(3840, 2160, 1920, 1080))
        assertEquals(4, AmbientLogic.sampleSize(4000, 3000, 1920, 1080))
        assertEquals(4, AmbientLogic.sampleSize(3000, 4000, 1920, 1080))
        assertEquals(1, AmbientLogic.sampleSize(0, 100, 1920, 1080))
        for (w in listOf(1, 1000, 1921, 5000, 12000)) for (h in listOf(1, 1081, 3000, 9000)) {
            val s = AmbientLogic.sampleSize(w, h, 1920, 1080)
            assertTrue((w + s - 1) / s <= 1920 && (h + s - 1) / s <= 1080)
            assertEquals(0, s and (s - 1))
            // The next smaller power of two would not fit.
            if (s > 1) assertTrue((w + s / 2 - 1) / (s / 2) > 1920 || (h + s / 2 - 1) / (s / 2) > 1080)
        }
    }

    @Test fun noRoomPinsTheBlockToTheMargin() {
        for (m in 0L until 9L) assertArrayEquals(intArrayOf(0, 0), AmbientLogic.offset(m, -40, -10))
    }
}
