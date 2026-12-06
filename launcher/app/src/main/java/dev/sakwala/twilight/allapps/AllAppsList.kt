package dev.sakwala.twilight.allapps

import dev.sakwala.twilight.apps.AppEntry

/** One tile of the All-apps grid. */
data class GridItem(val entry: AppEntry, val pinned: Boolean, val hidden: Boolean)

/** Builds the grid order. Pure, so it runs on the JVM. */
object AllAppsList {
    /**
     * [all] sorted by label (case-insensitive, then package name), the visible apps first and the
     * hidden ones after them in the same order.
     */
    fun build(all: List<AppEntry>, pinned: Collection<String>, hidden: Set<String>): List<GridItem> {
        val sorted = all.sortedWith(
            compareBy<AppEntry, String>(String.CASE_INSENSITIVE_ORDER) { it.label }.thenBy { it.packageName }
        )
        val items = sorted.map { GridItem(it, it.packageName in pinned, it.packageName in hidden) }
        return items.filter { !it.hidden } + items.filter { it.hidden }
    }

    /** Position of [pkg] in [items], or -1. */
    fun indexOf(items: List<GridItem>, pkg: String): Int = items.indexOfFirst { it.entry.packageName == pkg }
}
