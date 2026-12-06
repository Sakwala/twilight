package dev.sakwala.twilight.ambient

import android.content.Context
import android.provider.Settings

/** Pure choice of how long the TV sits idle before the ambient screen starts; runs on the JVM. */
object IdleSteps {
    val MINUTES = intArrayOf(2, 5, 10, 15, 30, 60)

    /** The step shown for a stored time of [ms]: the nearest one. */
    fun nearest(ms: Long): Int = MINUTES.minByOrNull { kotlin.math.abs(it * 60_000L - ms) } ?: 15

    /** The step after the one shown for [ms], wrapping to the shortest. */
    fun next(ms: Long): Int = MINUTES[(MINUTES.indexOf(nearest(ms)) + 1) % MINUTES.size]
}

/**
 * The TV's own idle time (system setting `screen_off_timeout`, in ms): after it the system starts the
 * screensaver, which on this TV is Twilight's ambient screen. Writing it needs the "modify system settings"
 * permission, which the user grants once (over ADB: `appops set dev.sakwala.twilight WRITE_SETTINGS allow`).
 */
object IdleTime {
    fun canWrite(context: Context): Boolean = Settings.System.canWrite(context)

    fun minutes(context: Context): Int =
        IdleSteps.nearest(Settings.System.getLong(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 900_000L))

    /** Moves to the next step; does nothing without the permission. */
    fun step(context: Context) {
        if (!canWrite(context)) return
        try {
            val now = Settings.System.getLong(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 900_000L)
            Settings.System.putLong(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, IdleSteps.next(now) * 60_000L)
        } catch (_: RuntimeException) {
        }
    }
}
