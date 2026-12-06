package dev.sakwala.twilight.media

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings

/**
 * What the home screen shows of the session that plays. [positionMs] is -1 when unknown and was reported at
 * [positionAtMs] (elapsed-realtime clock); [durationMs] is 0 when unknown. [coverVersion] changes when [NowPlaying.cover] does.
 */
data class NowPlayingState(
    val title: String,
    val artist: String?,
    val appLabel: String?,
    val packageName: String,
    val playing: Boolean,
    val positionMs: Long = -1L,
    val positionAtMs: Long = 0L,
    val speed: Float = 1f,
    val durationMs: Long = 0L,
    val coverVersion: Int = 0,
)

/** Pure reading of the secure setting that lists the enabled notification listeners; runs on the JVM. */
object ListenerAccess {
    const val SETTING = "enabled_notification_listeners"

    /** True when [setting] (component names separated by ':') names [full] or [short]. */
    fun listed(setting: String?, full: String, short: String): Boolean =
        setting.orEmpty().split(':').any { it.isNotBlank() && (it.trim() == full || it.trim() == short) }
}

/** The largest cover picture fetched from an address a session names. */
private const val MAX_COVER_BYTES = 2 * 1024 * 1024

/**
 * Watches the TV's active media sessions while started and reports the one the chip shows (null: none). Needs the
 * notification access of [MediaListener]; without it, or on any [SecurityException], it reports null and does nothing
 * else. Everything is registered in [start] and released in [stop]; callbacks arrive on the main thread.
 */
class NowPlaying(private val context: Context, private val coverPx: Int, private val onChange: (NowPlayingState?) -> Unit) {
    private val component = ComponentName(context, MediaListener::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var manager: MediaSessionManager? = null
    private var sessions: List<MediaController> = emptyList()
    private var watched: MediaController? = null
    private var shown: NowPlayingState? = null
    private var reported = false
    private var running = false
    private var coverKey: String? = null
    private var coverVersion = 0
    private var coverLoading = false

    /**
     * The cover of the session shown, scaled down once to [coverPx] square (about 28 KB at 84 px); the session's own
     * larger picture is not kept. Null: the session has none.
     */
    var cover: Bitmap? = null
        private set

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        if (running) {
            sessions = list.orEmpty()
            evaluate()
        }
    }

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = evaluate()
        override fun onMetadataChanged(metadata: MediaMetadata?) = evaluate()
        override fun onSessionDestroyed() {
            val dead = watched
            sessions = sessions.filter { it !== dead }
            watch(null)
            evaluate()
        }
    }

    fun start() {
        if (running) return
        running = true
        reported = false
        val m = context.getSystemService(MediaSessionManager::class.java)
        if (m != null && granted()) {
            try {
                m.addOnActiveSessionsChangedListener(sessionsListener, component, handler)
                manager = m
                sessions = m.getActiveSessions(component).orEmpty()
            } catch (_: SecurityException) {
                release(m)
            } catch (_: RuntimeException) {
                release(m)
            }
        }
        evaluate()
    }

    fun stop() {
        running = false
        manager?.let { release(it) }
        watch(null)
        sessions = emptyList()
        cover = null
        coverKey = null
        coverLoading = false
    }

    /** Plays the session shown. */
    fun play() {
        try { watched?.transportControls?.play() } catch (_: RuntimeException) {}
    }

    /** Pauses the session shown. */
    fun pause() {
        try { watched?.transportControls?.pause() } catch (_: RuntimeException) {}
    }

    /** Pauses the session shown when it plays, or else plays it. */
    fun toggle() {
        val c = watched ?: return
        try {
            if (isPlaying(c.playbackState)) c.transportControls.pause() else c.transportControls.play()
        } catch (_: RuntimeException) {
        }
    }

    private fun release(m: MediaSessionManager) {
        try { m.removeOnActiveSessionsChangedListener(sessionsListener) } catch (_: RuntimeException) {}
        manager = null
        sessions = emptyList()
    }

    private fun granted(): Boolean = listenerAccessGranted(context)

    private fun evaluate() {
        if (!running) return
        val list = sessions
        val infos = list.map { c ->
            try { SessionInfo(titleOf(c.metadata), isPlaying(c.playbackState)) } catch (_: RuntimeException) { SessionInfo(null, false) }
        }
        val i = NowPlayingRules.pick(infos)
        val c = list.getOrNull(i)
        watch(c)
        publish(if (c == null) null else stateOf(c, infos[i]))
    }

    private fun stateOf(c: MediaController, info: SessionInfo): NowPlayingState? {
        val pkg = c.packageName ?: return null
        val md = try { c.metadata } catch (_: RuntimeException) { null }
        val ps = try { c.playbackState } catch (_: RuntimeException) { null }
        val artist = try {
            md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md?.description?.subtitle?.toString()
        } catch (_: RuntimeException) {
            null
        }
        val title = info.title?.trim().orEmpty()
        val duration = try { md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L } catch (_: RuntimeException) { 0L }
        updateCover("$pkg\u0000$title\u0000$artist", md)
        return NowPlayingState(
            title, artist, labelOf(pkg), pkg, info.playing,
            positionMs = ps?.position ?: -1L,
            positionAtMs = ps?.lastPositionUpdateTime ?: 0L,
            speed = ps?.playbackSpeed ?: 1f,
            durationMs = duration,
            coverVersion = coverVersion,
        )
    }

    /**
     * Finds the cover again only when the item changed, or when it had none and one arrived. A picture the
     * session names by web address (art, album art or display icon URI) comes first and is fetched on a
     * background thread: Spotify for TV hands over only its own logo as a bitmap (seen 2026-12-06) and the
     * real album cover as an address. Without an address, or when the fetch fails, the session's bitmap is used.
     */
    private fun updateCover(key: String, md: MediaMetadata?) {
        if (key == coverKey && (cover != null || coverLoading)) return
        val src = try {
            md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        } catch (_: RuntimeException) {
            null
        }
        val url = try {
            sequenceOf(MediaMetadata.METADATA_KEY_ART_URI, MediaMetadata.METADATA_KEY_ALBUM_ART_URI, MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
                .mapNotNull { md?.getString(it) }
                .firstOrNull { it.startsWith("https://") || it.startsWith("http://") }
        } catch (_: RuntimeException) {
            null
        }
        if (key == coverKey && src == null && url == null) return
        coverKey = key
        if (url == null) {
            setCover(src?.let { scaled(it) })
            return
        }
        // Keep the cover of the item before on screen until the new one is here.
        val fallback = src?.let { scaled(it) }
        coverLoading = true
        Thread({
            val fetched = fetch(url)?.let { full -> scaled(full).also { if (it !== full) full.recycle() } }
            handler.post {
                if (running && coverKey == key) {
                    coverLoading = false
                    setCover(fetched ?: fallback)
                    evaluate()
                }
            }
        }, "twilight-cover").start()
    }

    private fun setCover(bmp: Bitmap?) {
        val old = cover
        cover = bmp
        if (cover !== old) coverVersion++
    }

    /** Downloads and decodes the picture at [url], sampled down towards [coverPx]; null on any failure or above [MAX_COVER_BYTES]. */
    private fun fetch(url: String): Bitmap? {
        var c: java.net.HttpURLConnection? = null
        return try {
            c = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
            }
            if (c.responseCode != 200) return null
            val bytes = c.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > MAX_COVER_BYTES) return null
                }
                out.toByteArray()
            }
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= coverPx) sample *= 2
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
        } catch (_: java.io.IOException) {
            null
        } catch (_: RuntimeException) {
            null
        } catch (_: OutOfMemoryError) {
            null
        } finally {
            c?.disconnect()
        }
    }

    /** The middle square of [src] scaled to [coverPx]; never [src] itself. */
    private fun scaled(src: Bitmap): Bitmap? = try {
        val side = minOf(src.width, src.height)
        if (side <= 0 || coverPx <= 0) {
            null
        } else {
            val f = coverPx.toFloat() / side
            val m = Matrix().apply { setScale(f, f) }
            val out = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side, m, true)
            if (out === src) src.copy(Bitmap.Config.ARGB_8888, false) else out
        }
    } catch (_: RuntimeException) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }

    private fun watch(c: MediaController?) {
        val old = watched
        if (old === c) return
        if (old != null) try { old.unregisterCallback(callback) } catch (_: RuntimeException) {}
        watched = c
        if (c != null) try { c.registerCallback(callback, handler) } catch (_: RuntimeException) { watched = null }
    }

    private fun publish(state: NowPlayingState?) {
        if (reported && state == shown) return
        reported = true
        shown = state
        onChange(state)
    }

    private fun titleOf(md: MediaMetadata?): String? =
        md?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: md?.description?.title?.toString()

    private fun isPlaying(s: PlaybackState?): Boolean = when (s?.state) {
        PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING, PlaybackState.STATE_CONNECTING,
        PlaybackState.STATE_FAST_FORWARDING, PlaybackState.STATE_REWINDING -> true
        else -> false
    }

    private fun labelOf(pkg: String): String? = try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }
}

/** True when [MediaListener] has notification access; false on any failure. Also read by the settings panel. */
fun listenerAccessGranted(context: Context): Boolean = try {
    val component = ComponentName(context, MediaListener::class.java)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        context.getSystemService(NotificationManager::class.java)?.isNotificationListenerAccessGranted(component) == true
    } else {
        // Android 8.0 has no such call: the system's own list of enabled listeners, only read.
        ListenerAccess.listed(
            Settings.Secure.getString(context.contentResolver, ListenerAccess.SETTING),
            component.flattenToString(), component.flattenToShortString(),
        )
    }
} catch (_: RuntimeException) {
    false
}
