package dev.sakwala.twilight.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeLogicTest {
    @Test fun filterKeepsOnlyResolvableInOrder() {
        val out = ShortcutFilter.filterResolvable(listOf("a", "b", "c")) { it != "b" }
        assertEquals(listOf("a", "c"), out)
    }

    @Test fun filterNoneResolvesGivesEmpty() {
        assertEquals(emptyList<String>(), ShortcutFilter.filterResolvable(listOf("a", "b")) { false })
    }

    @Test fun filterEmptyInput() {
        assertEquals(emptyList<String>(), ShortcutFilter.filterResolvable(emptyList<String>()) { true })
    }

    @Test fun resolvedButNotExportedIsDropped() {
        // target -> exported flag of what it resolved to (null = did not resolve)
        val exported = mapOf("open" to true, "private" to false, "none" to null)
        val out = ShortcutFilter.filterResolvable(listOf("open", "private", "none")) {
            ShortcutFilter.isLaunchable(exported[it])
        }
        assertEquals(listOf("open"), out)
    }

    @Test fun navMovesToNextAvailableRow() {
        assertEquals(1, HomeNav.next(listOf(true, true, true), 0, 1))
        assertEquals(2, HomeNav.next(listOf(true, true, true), 1, 1))
        assertEquals(0, HomeNav.next(listOf(true, true, true), 1, -1))
    }

    @Test fun navSkipsUnavailableRows() {
        assertEquals(2, HomeNav.next(listOf(true, false, true), 0, 1))
        assertEquals(0, HomeNav.next(listOf(true, false, true), 2, -1))
    }

    @Test fun navStopsAtEnds() {
        assertNull(HomeNav.next(listOf(true, true, true), 0, -1))
        assertNull(HomeNav.next(listOf(true, true, false), 1, 1))
        assertNull(HomeNav.next(listOf(true, true, true), 2, 1))
    }

    @Test fun indexOfPackageFindsByNameAfterReorder() {
        assertEquals(1, HomeNav.indexOfPackage(listOf("x", "p", "y"), "p"))
        assertEquals(-1, HomeNav.indexOfPackage(listOf("x", "y"), "p"))
    }
}
