package dev.sakwala.twilight.ambient

import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

/** Pure choice of the permission that lets the ambient screen read pictures; runs on the JVM. */
object PhotoPermission {
    const val MEDIA_IMAGES = "android.permission.READ_MEDIA_IMAGES"
    const val EXTERNAL_STORAGE = "android.permission.READ_EXTERNAL_STORAGE"

    /** READ_MEDIA_IMAGES from Android 13 (SDK 33); READ_EXTERNAL_STORAGE before it. */
    fun forSdk(sdk: Int): String = if (sdk >= 33) MEDIA_IMAGES else EXTERNAL_STORAGE
}

/**
 * The ambient screen's pictures: every image MediaStore knows on any volume (a USB stick included), in a
 * shuffled order. [advance] decodes the next one on one background thread at reduced size (RGB_565, neither
 * side over 1920 x 1080) and hands it to [onPicture] on the main thread; a picture that fails to decode is
 * skipped. The caller owns each bitmap it receives. Created when the dream starts, [close]d when it stops.
 */
class AmbientPhotos(context: Context, private val onPicture: (Bitmap) -> Unit) {
    companion object {
        const val MAX_W = 1920
        const val MAX_H = 1080
        /** Pictures remembered at most (ids only); a larger library is cut, the rest of it never shown. */
        const val MAX_PICTURES = 5000
        /** Failed decodes skipped in one step before giving up until the next minute. */
        const val MAX_TRIES = 5

        /** Pictures may be read: [PhotoPermission.forSdk] is granted. No prompt is ever shown. */
        fun allowed(context: Context): Boolean =
            context.checkSelfPermission(PhotoPermission.forSdk(Build.VERSION.SDK_INT)) == PackageManager.PERMISSION_GRANTED
    }

    private val resolver = context.applicationContext.contentResolver
    private val main = Handler(Looper.getMainLooper())
    private val worker: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "twilight-ambient").apply { priority = Thread.MIN_PRIORITY }
    }
    private val seed = System.nanoTime()
    @Volatile private var closed = false

    // Worker thread only.
    private var pictures: List<Uri>? = null
    private var order = IntArray(0)
    private var next = 0
    private var round = 0L

    /** Decodes the next picture (the first call also looks for the pictures). Nothing happens when none is found. */
    fun advance() {
        if (closed) return
        try {
            worker.execute { step() }
        } catch (_: RejectedExecutionException) {
        }
    }

    fun close() {
        closed = true
        worker.shutdownNow()
        main.removeCallbacksAndMessages(null)
    }

    private fun step() {
        val list = pictures ?: find().also {
            pictures = it
            order = AmbientLogic.shuffle(it.size, seed)
        }
        if (list.isEmpty()) return
        repeat(minOf(list.size, MAX_TRIES)) {
            if (closed) return
            if (next >= order.size) {
                // A new shuffle for every round through the pictures.
                next = 0
                order = AmbientLogic.shuffle(list.size, seed + ++round)
            }
            val bmp = decode(list[order[next++]]) ?: return@repeat
            main.post { if (closed) bmp.recycle() else onPicture(bmp) }
            return
        }
    }

    private fun find(): List<Uri> {
        val out = ArrayList<Uri>()
        try {
            val all = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            // The volume column exists from Android 10; before that every picture is under the one external volume.
            val perVolume = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
            val cols = if (perVolume) arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.VOLUME_NAME)
            else arrayOf(MediaStore.Images.Media._ID)
            resolver.query(all, cols, null, null, null)?.use { c ->
                while (!closed && out.size < MAX_PICTURES && c.moveToNext()) {
                    val base = if (perVolume) c.getString(1)?.let { MediaStore.Images.Media.getContentUri(it) } ?: all else all
                    out.add(ContentUris.withAppendedId(base, c.getLong(0)))
                }
            }
        } catch (_: Throwable) {
        }
        return out
    }

    /** The picture at [uri] reduced to fit 1920 x 1080 in RGB_565, or null when it cannot be read. */
    private fun decode(uri: Uri): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) null else {
            val opts = BitmapFactory.Options().apply {
                inSampleSize = AmbientLogic.sampleSize(bounds.outWidth, bounds.outHeight, MAX_W, MAX_H)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        }
    } catch (_: Throwable) {
        // Unreadable, removed, or too large for memory: skipped.
        null
    }
}
