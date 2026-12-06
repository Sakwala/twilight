package dev.sakwala.twilight.ambient

import org.junit.Assert.assertEquals
import org.junit.Test

class IdleStepsTest {
    @Test
    fun nearestStep() {
        assertEquals(15, IdleSteps.nearest(900_000))
        assertEquals(2, IdleSteps.nearest(30_000))
        assertEquals(60, IdleSteps.nearest(10_000_000))
    }

    @Test
    fun nextWraps() {
        assertEquals(30, IdleSteps.next(900_000))
        assertEquals(2, IdleSteps.next(3_600_000))
    }
}
