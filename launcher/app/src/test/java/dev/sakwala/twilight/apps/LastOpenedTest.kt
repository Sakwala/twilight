package dev.sakwala.twilight.apps

import org.junit.Assert.assertEquals
import org.junit.Test

class LastOpenedTest {
    private val row = listOf("p.a", "p.b", "p.c")

    @Test
    fun marksTheTileOfTheLastOpenedPackage() {
        assertEquals(1, LastOpened.markedIndex(row, "p.b"))
        assertEquals(0, LastOpened.markedIndex(row, "p.a"))
        assertEquals(2, LastOpened.markedIndex(row, "p.c"))
    }

    @Test
    fun noDotWhenTheLastOpenedAppIsNotOnTheRow() {
        assertEquals(-1, LastOpened.markedIndex(row, "p.zz"))
    }

    @Test
    fun noDotWhenNothingWasOpenedYet() {
        assertEquals(-1, LastOpened.markedIndex(row, null))
        assertEquals(-1, LastOpened.markedIndex(row, ""))
        assertEquals(-1, LastOpened.markedIndex(emptyList(), "p.a"))
    }

    @Test
    fun theRowOrderIsNotChanged() {
        val copy = row.toList()
        LastOpened.markedIndex(row, "p.c")
        assertEquals(copy, row)
    }
}
