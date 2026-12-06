package dev.sakwala.twilight.home

/** Keeps the shortcuts whose target exists on this device. Pure, so it runs on the JVM. */
object ShortcutFilter {
    /** A resolved target is launchable only when its activity is exported (null: did not resolve). */
    fun isLaunchable(exported: Boolean?): Boolean = exported == true

    fun <T> filterResolvable(items: List<T>, resolves: (T) -> Boolean): List<T> = items.filter(resolves)
}
