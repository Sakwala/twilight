package dev.sakwala.twilight.media

import android.content.ComponentName
import android.content.Context
import android.media.session.MediaSessionManager
import dev.sakwala.twilight.apps.AppLauncher

/**
 * The tile menu's "Play". An app that already has a media session (for example paused in the background)
 * is told to play through that session and stays in the background. Otherwise the app is opened and
 * [MediaListener] tells its session to play as soon as it appears; an app that never publishes a session
 * (most video apps) is simply opened.
 *
 * Tried on 2026-12-06 and dropped, both against Spotify for TV on one Android 14 TV:
 * - Sending a play key to the app's media-button receiver: no reaction, running or stopped.
 * - Starting the closed app without its screen by connecting to its media browser service
 *   (`.service.SpotifyMediaBrowseService`): the service was bound but never answered, so nothing played
 *   and nothing opened. Spotify for TV plays from a web page inside its own screen, so it cannot play
 *   until that screen has been opened.
 */
object PlayStarter {
    /** Returns false only when the app could neither be told to play nor opened. */
    fun play(context: Context, packageName: String): Boolean {
        try {
            val m = context.getSystemService(MediaSessionManager::class.java)
            val session = m?.getActiveSessions(ComponentName(context, MediaListener::class.java))?.firstOrNull { it.packageName == packageName }
            if (session != null) {
                session.transportControls.play()
                return true
            }
        } catch (_: RuntimeException) {
            // No notification access, or the session went away: open the app instead.
        }
        MediaListener.expectPlay(packageName)
        return AppLauncher.launchPackage(context, packageName)
    }
}
