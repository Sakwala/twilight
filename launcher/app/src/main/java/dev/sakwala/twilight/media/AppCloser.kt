package dev.sakwala.twilight.media

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.media.session.MediaSessionManager
import android.os.Handler
import android.os.Looper

/**
 * The tile menu's "Close": ends an app that runs in the background. Playback is stopped through the app's
 * media session first (a playing app holds itself up and cannot be ended otherwise), then the system is
 * asked to end the app's background processes, at once and again [AGAIN_MS] later, when the app has had
 * time to let go of its playback service.
 *
 * That gentle way is the fallback. An ordinary app may only end processes the system counts as
 * background, and Spotify for TV keeps its playback service in the foreground even when paused, so it
 * survived (seen 2026-12-06). Installed as a privileged system app, Twilight force-stops the app instead.
 */
object AppCloser {
    private const val AGAIN_MS = 1_500L
    private const val FORCE_STOP = "android.permission.FORCE_STOP_PACKAGES"

    /** Whether Twilight holds [FORCE_STOP], so that Close really ends an app; the tile menu offers Close only then. */
    fun canForceStop(context: Context): Boolean =
        context.checkSelfPermission(FORCE_STOP) == PackageManager.PERMISSION_GRANTED

    /**
     * The complete close, as the TV's settings do it. Works only when Twilight is a privileged system app
     * holding [FORCE_STOP]; returns false otherwise.
     */
    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    private fun forceStop(context: Context, am: ActivityManager, packageName: String): Boolean {
        if (!canForceStop(context)) return false
        return try {
            ActivityManager::class.java.getMethod("forceStopPackage", String::class.java).invoke(am, packageName)
            true
        } catch (_: ReflectiveOperationException) {
            false
        } catch (_: RuntimeException) {
            false
        }
    }

    fun close(context: Context, packageName: String) {
        val app = context.applicationContext
        try {
            val m = app.getSystemService(MediaSessionManager::class.java)
            m?.getActiveSessions(ComponentName(app, MediaListener::class.java))
                ?.filter { it.packageName == packageName }
                ?.forEach {
                    it.transportControls.pause()
                    it.transportControls.stop()
                }
        } catch (_: RuntimeException) {
        }
        val am = app.getSystemService(ActivityManager::class.java) ?: return
        if (forceStop(app, am, packageName)) return
        val kill = Runnable { try { am.killBackgroundProcesses(packageName) } catch (_: RuntimeException) {} }
        kill.run()
        Handler(Looper.getMainLooper()).postDelayed(kill, AGAIN_MS)
    }
}
