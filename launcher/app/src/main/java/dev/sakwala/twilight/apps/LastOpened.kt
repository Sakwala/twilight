package dev.sakwala.twilight.apps

/** Which home-row tile carries the "last opened" dot. Pure, so it runs on the JVM. */
object LastOpened {
    /** Index in [row] (package names in the row's order) of the [last] opened package, or -1 when it is not on the row. */
    fun markedIndex(row: List<String>, last: String?): Int {
        if (last.isNullOrEmpty()) return -1
        return row.indexOf(last)
    }
}
