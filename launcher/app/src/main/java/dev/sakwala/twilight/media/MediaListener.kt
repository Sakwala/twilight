package dev.sakwala.twilight.media

import android.content.ComponentName
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.service.notification.NotificationListenerService

/**
 * Does nothing with notifications. It exists so the user can give Twilight notification access, which is what
 * lets Twilight call `MediaSessionManager.getActiveSessions` and show or control what is playing.
 *
 * It also finishes the tile menu's "Play": when the app had nothing playing, Twilight opens it and leaves its
 * package name here ([expectPlay]); as soon as that app publishes a media session, this service (which
 * outlives the home screen going to the background) tells the session to play. The request is dropped
 * after [WAIT_MS] so a session appearing much later does not start playing unasked.
 */
class MediaListener : NotificationListenerService() {
    private val onSessions = MediaSessionManager.OnActiveSessionsChangedListener { sessions -> playIfExpected(sessions.orEmpty()) }
    private var manager: MediaSessionManager? = null

    override fun onListenerConnected() {
        try {
            val m = getSystemService(MediaSessionManager::class.java) ?: return
            m.addOnActiveSessionsChangedListener(onSessions, ComponentName(this, MediaListener::class.java))
            manager = m
        } catch (_: RuntimeException) {
        }
    }

    override fun onListenerDisconnected() {
        try { manager?.removeOnActiveSessionsChangedListener(onSessions) } catch (_: RuntimeException) {}
        manager = null
    }

    private fun playIfExpected(sessions: List<MediaController>) {
        val pkg = expected ?: return
        if (!PlayRules.stillWanted(SystemClock.elapsedRealtime(), expectedAt, WAIT_MS)) {
            expected = null
            return
        }
        val c = sessions.firstOrNull { it.packageName == pkg } ?: return
        expected = null
        try {
            c.transportControls.play()
            // An app that has only just started may not be ready for the first request: each time it then
            // reports a state that is not playing, ask again, up to MAX_ASKS times within WAIT_MS.
            c.registerCallback(object : MediaController.Callback() {
                private var asked = 1

                override fun onPlaybackStateChanged(state: PlaybackState?) {
                    val s = state?.state ?: return
                    if (s == PlaybackState.STATE_BUFFERING || s == PlaybackState.STATE_CONNECTING) return
                    val wanted = PlayRules.stillWanted(SystemClock.elapsedRealtime(), expectedAt, WAIT_MS)
                    if (s == PlaybackState.STATE_PLAYING || !wanted || asked >= MAX_ASKS) {
                        c.unregisterCallback(this)
                        return
                    }
                    asked++
                    try { c.transportControls.play() } catch (_: RuntimeException) {}
                }
            })
        } catch (_: RuntimeException) {
        }
    }

    companion object {
        const val WAIT_MS = 30_000L
        /** How often one request asks the app to play while it settles after starting. */
        const val MAX_ASKS = 5
        @Volatile private var expected: String? = null
        @Volatile private var expectedAt = 0L

        /** Asks for [packageName]'s session to be told to play when it appears within [WAIT_MS]. */
        fun expectPlay(packageName: String) {
            expectedAt = SystemClock.elapsedRealtime()
            expected = packageName
        }
    }
}
