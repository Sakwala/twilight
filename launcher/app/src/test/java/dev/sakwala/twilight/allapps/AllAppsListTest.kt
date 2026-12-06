package dev.sakwala.twilight.allapps

import dev.sakwala.twilight.apps.AppEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AllAppsListTest {
    private fun app(pkg: String, label: String) = AppEntry(pkg, "$pkg.Main", label, true)

    private val all = listOf(app("p.c", "cherry"), app("p.a", "Apple"), app("p.b", "banana"), app("p.d", "Date"))

    @Test fun sortsByLabelIgnoringCase() {
        assertEquals(listOf("Apple", "banana", "cherry", "Date"), AllAppsList.build(all, emptyList(), emptySet()).map { it.entry.label })
    }

    @Test fun hiddenLastInSameOrder() {
        val out = AllAppsList.build(all, emptyList(), setOf("p.a", "p.c"))
        assertEquals(listOf("banana", "Date", "Apple", "cherry"), out.map { it.entry.label })
        assertEquals(listOf(false, false, true, true), out.map { it.hidden })
    }

    @Test fun marksPinned() {
        val out = AllAppsList.build(all, listOf("p.b"), emptySet())
        assertTrue(out.first { it.entry.packageName == "p.b" }.pinned)
        assertFalse(out.first { it.entry.packageName == "p.a" }.pinned)
    }

    @Test fun sameLabelOrderedByPackage() {
        val out = AllAppsList.build(listOf(app("z", "X"), app("a", "X")), emptyList(), emptySet())
        assertEquals(listOf("a", "z"), out.map { it.entry.packageName })
    }

    @Test fun indexOfFindsPackage() {
        val out = AllAppsList.build(all, emptyList(), emptySet())
        assertEquals(2, AllAppsList.indexOf(out, "p.c"))
        assertEquals(-1, AllAppsList.indexOf(out, "nope"))
    }
}
