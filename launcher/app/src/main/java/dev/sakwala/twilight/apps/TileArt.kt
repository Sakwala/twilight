package dev.sakwala.twilight.apps

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import dev.sakwala.twilight.R
import dev.sakwala.twilight.home.LookChoice
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** What a tile draws for one app: the glyph or letter ([look]) and its five colours ([ladder]). */
class TileStyle(val look: AppLook, val ladder: Ladder)

/**
 * Tile colours for apps. A known app's colours come from resources at once; any other app's come from the colour of its
 * icon (never its banner), read on one background thread, all drawn on the steps of [look]. Create it in onStart and call
 * [close] in onStop: that stops the thread, drops queued work and empties the cache.
 */
class TileArt(context: Context, val look: LookChoice) {
    private val appContext = context.applicationContext
    private val pm: PackageManager = appContext.packageManager
    private val main = Handler(Looper.getMainLooper())

    @Volatile private var closed = false

    private val executor = ThreadPoolExecutor(
        1, 1, 0L, TimeUnit.MILLISECONDS, LinkedBlockingQueue()
    ) { r -> Thread(r, "twilight-tileart").apply { priority = Thread.MIN_PRIORITY } }

    private val cache = LruCache<String, Ladder>(CACHE_ENTRIES)

    private val designNeutral: Ladder = ladder("neutral")
    private val neutral: Ladder = TileLadder.lift(designNeutral, look)
    private val rows: Map<KnownRow, Ladder> = mapOf(
        KnownRow.YOUTUBE to ladder("youtube"), KnownRow.NETFLIX to ladder("netflix"), KnownRow.PRIME to ladder("prime"),
        KnownRow.APPLE_TV to ladder("apple_tv"), KnownRow.SPOTIFY to ladder("spotify"), KnownRow.DIALOG to ladder("dialog"),
        KnownRow.RADIO_FM to ladder("radio_fm"),
    ).mapValues { TileLadder.lift(it.value, look) }

    private fun ladder(name: String): Ladder {
        val r = appContext.resources
        fun c(part: String) = r.getColor(r.getIdentifier("ladder_${name}_$part", "color", appContext.packageName), null)
        return Ladder(c("dark1"), c("dark2"), c("light"), c("mid"), c("bright"))
    }

    private fun look(e: AppEntry): AppLook = AppLooks.choose(e.packageName, e.category, e.label)

    /** The style with the neutral colours: what to draw until [load] has the icon's colour. */
    fun provisional(e: AppEntry): TileStyle = TileStyle(look(e), neutral)

    /** The final style if it is known already, else null. Main thread. */
    fun peek(e: AppEntry): TileStyle? {
        val l = look(e)
        l.row?.let { return TileStyle(l, rows.getValue(it)) }
        return cache.get(key(e))?.let { TileStyle(l, it) }
    }

    /** Calls [onReady] on the main thread with the final style, at once when known. Does nothing after [close]. */
    fun load(e: AppEntry, onReady: (TileStyle) -> Unit) {
        if (closed) return
        peek(e)?.let { onReady(it); return }
        try {
            executor.execute {
                if (closed) return@execute
                val ladder = try { fromIcon(e) } catch (_: Throwable) { neutral }
                if (closed) return@execute
                cache.put(key(e), ladder)
                val style = TileStyle(look(e), ladder)
                main.post { if (!closed) onReady(style) }
            }
        } catch (_: RejectedExecutionException) {
            // closed concurrently
        }
    }

    /** Forget what was read for one package (it was updated or removed). */
    fun invalidate(packageName: String) {
        val prefix = "$packageName/"
        cache.snapshot().keys.filter { it.startsWith(prefix) }.forEach { cache.remove(it) }
    }

    /** Cancels queued and running work, drops callbacks and frees the cache. Safe to call twice. */
    fun close() {
        closed = true
        executor.shutdownNow()
        main.removeCallbacksAndMessages(null)
        cache.evictAll()
    }

    private fun key(e: AppEntry) = "${e.packageName}/${e.activityClassName}"

    private fun fromIcon(e: AppEntry): Ladder {
        val icon = loadIcon(e) ?: return neutral
        val bmp = Bitmap.createBitmap(SAMPLE, SAMPLE, Bitmap.Config.ARGB_8888)
        icon.setBounds(0, 0, SAMPLE, SAMPLE)
        icon.draw(Canvas(bmp))
        val px = IntArray(SAMPLE * SAMPLE)
        bmp.getPixels(px, 0, SAMPLE, 0, 0, SAMPLE, SAMPLE)
        bmp.recycle()
        return TileLadder.of(TileMath.tileColor(px), designNeutral, look)
    }

    private fun loadIcon(e: AppEntry): Drawable? = try {
        pm.getActivityIcon(ComponentName(e.packageName, e.activityClassName))
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    private companion object {
        const val CACHE_ENTRIES = 256
        const val SAMPLE = 16
    }
}
