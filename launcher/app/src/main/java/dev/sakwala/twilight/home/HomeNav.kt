package dev.sakwala.twilight.home

/** Vertical focus order of the home screen's rows. Pure, so it runs on the JVM. */
object HomeNav {
    /** Position of [pkg] in the current row, or -1. */
    fun indexOfPackage(packages: List<String>, pkg: String): Int = packages.indexOf(pkg)

    const val TOP = 0
    const val APPS = 1
    const val INPUTS = 2

    /** The nearest available row from [current] in direction [delta] (-1 up, +1 down), or null. */
    fun next(available: List<Boolean>, current: Int, delta: Int): Int? {
        var i = current + delta
        while (i in available.indices) {
            if (available[i]) return i
            i += delta
        }
        return null
    }
}
