package dev.sakwala.twilight.home

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import dev.sakwala.twilight.R

/**
 * The home screen's sky: a vertical gradient, one large radial glow and a few soft stars, per [Sky].
 * Geometry is computed here; every colour and the star unit come from resources.
 */
class SkyDrawable(context: Context) : Drawable() {
    internal class Star(val x: Float, val y: Float, val r: Float, val a: Float)

    /** Gradient colours with their stops; glow colours and stops with centre and radii as fractions of the box. */
    private class Spec(
        val bg: IntArray, val bgStops: FloatArray,
        val glow: IntArray?, val glowStops: FloatArray?, val glowBox: FloatArray?,
        val stars: List<Star>,
    )

    private val res = context.resources
    private val unit = res.getDimension(R.dimen.star_unit)
    private val starColor = res.getColor(R.color.sky_star, null)
    private val ground = res.getColor(R.color.ground, null)
    private val scrim = intArrayOf(res.getColor(R.color.scrim_top, null), res.getColor(R.color.scrim_clear, null), res.getColor(R.color.scrim_clear, null), res.getColor(R.color.scrim_bottom, null))
    private val specs = HashMap<Sky, Spec>()

    // Dark gradients have only a few of the 256 levels to cross a whole screen, which shows as large
    // blocks and rings on this TV's panel. Dithering the gradients softens those edges. (A grain layer
    // over the sky was tried on 2026-12-06 and removed: it looked like noise on a TV screen.)
    private val fill = Paint(Paint.DITHER_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val scrimPaint = Paint(Paint.DITHER_FLAG)

    // The gradients rendered once per sky and size with fine dithering (see SkyRaster), on a background
    // thread; until it is ready, and for the Dark sky, the plain gradients are drawn.
    private val main = Handler(Looper.getMainLooper())
    private var raster: Bitmap? = null
    private var rasterSky: Sky? = null
    private var rasterJob = 0

    /** True when [SkyLifeView] draws (and twinkles) the night stars, so this drawable leaves them out. */
    var nightStarsElsewhere = false
        set(value) {
            field = value
            invalidateSelf()
        }

    /** The night sky's stars, positions in percent of the box. */
    internal fun nightStars(): List<Star> = spec(Sky.NIGHT).stars

    var sky: Sky = Sky.DUSK
        set(value) {
            if (field == value) return
            field = value
            rebuild()
            invalidateSelf()
        }

    /** How light the gradients are drawn; set from the saved look. */
    var look: LookChoice = LookChoice.DEEP
        set(value) {
            if (field == value) return
            field = value
            specs.clear()
            raster = null
            rebuild()
            invalidateSelf()
        }

    private fun c(id: Int) = res.getColor(id, null)

    /** A sky's gradient colours at [positions], lifted for [look]. */
    private fun bg(colors: IntArray, positions: FloatArray) = SkyLook.stops(colors, positions, look)

    private fun spec(s: Sky): Spec = specs.getOrPut(s) {
        when (s) {
            Sky.DUSK -> Spec(
                bg(baseColors(res, Sky.DUSK), DUSK_STOPS),
                DUSK_STOPS,
                SkyLook.glow(intArrayOf(c(R.color.sky_dusk_glow_0), c(R.color.sky_dusk_glow_1), c(R.color.sky_dusk_glow_2)), look),
                floatArrayOf(0f, 0.35f, 0.8f), floatArrayOf(0.80f, 1.04f, 0.60f, 0.70f),
                listOf(Star(54f, 17f, 2f, .6f), Star(66f, 29f, 1.6f, .45f), Star(80f, 25f, 2f, .5f), Star(60f, 41f, 1.6f, .3f), Star(91f, 37f, 1.8f, .4f)),
            )
            Sky.NIGHT -> Spec(
                bg(baseColors(res, Sky.NIGHT), NIGHT_STOPS),
                NIGHT_STOPS,
                SkyLook.glow(intArrayOf(c(R.color.sky_night_glow_0), c(R.color.sky_night_glow_1), c(R.color.sky_night_glow_2)), look),
                floatArrayOf(0f, 0.45f, 0.8f), floatArrayOf(0.88f, -0.08f, 0.45f, 0.60f),
                listOf(
                    Star(48f, 14f, 2f, .6f), Star(57f, 30f, 1.6f, .5f), Star(66f, 20f, 2f, .7f), Star(74f, 38f, 1.6f, .4f),
                    Star(83f, 28f, 1.8f, .55f), Star(93f, 44f, 1.6f, .4f), Star(62f, 46f, 1.4f, .3f),
                ),
            )
            Sky.DAWN -> Spec(
                bg(baseColors(res, Sky.DAWN), DAWN_STOPS),
                DAWN_STOPS,
                SkyLook.glow(intArrayOf(c(R.color.sky_dawn_glow_0), c(R.color.sky_dawn_glow_1), c(R.color.sky_dawn_glow_2)), look),
                floatArrayOf(0f, 0.35f, 0.8f), floatArrayOf(0.68f, 1.06f, 0.62f, 0.72f),
                listOf(Star(84f, 22f, 2.4f, .8f)),
            )
            Sky.DARK -> Spec(intArrayOf(ground, ground), floatArrayOf(0f, 1f), null, null, null, emptyList())
        }
    }

    override fun onBoundsChange(bounds: Rect) {
        rebuild()
    }

    private fun rebuild() {
        val b = bounds
        if (b.isEmpty) return
        val sp = spec(sky)
        fill.shader = LinearGradient(0f, b.top.toFloat(), 0f, b.bottom.toFloat(), sp.bg, sp.bgStops, Shader.TileMode.CLAMP)
        glowPaint.shader = if (sp.glow != null) RadialGradient(0f, 0f, 1f, sp.glow, sp.glowStops, Shader.TileMode.CLAMP) else null
        scrimPaint.shader = LinearGradient(0f, b.top.toFloat(), 0f, b.bottom.toFloat(), scrim, floatArrayOf(0f, 0.32f, 0.72f, 1f), Shader.TileMode.CLAMP)
        startRaster(sp, sky, b.width(), b.height())
    }

    private fun startRaster(sp: Spec, forSky: Sky, w: Int, h: Int) {
        val job = ++rasterJob
        val old = raster
        if (old != null && rasterSky == forSky && old.width == w && old.height == h) return
        if (forSky == Sky.DARK) return
        val box = sp.glowBox
        Thread {
            val bmp = try {
                val px = SkyRaster.render(
                    w, h, sp.bg, sp.bgStops, sp.glow, sp.glowStops,
                    (box?.get(0) ?: 0f) * w, (box?.get(1) ?: 0f) * h, (box?.get(2) ?: 0f) * w, (box?.get(3) ?: 0f) * h,
                )
                Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
            } catch (_: Throwable) {
                null
            }
            main.post {
                if (bmp != null && job == rasterJob) {
                    raster = bmp
                    rasterSky = forSky
                    invalidateSelf()
                }
            }
        }.apply { name = "twilight-sky"; priority = Thread.MIN_PRIORITY }.start()
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        val sp = spec(sky)
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        val ready = raster?.takeIf { rasterSky == sky && it.width == b.width() && it.height == b.height() }
        if (ready != null) canvas.drawBitmap(ready, b.left.toFloat(), b.top.toFloat(), null) else canvas.drawRect(b, fill)
        val box = sp.glowBox
        if (ready == null && box != null && glowPaint.shader != null) {
            canvas.save()
            canvas.translate(b.left + box[0] * w, b.top + box[1] * h)
            canvas.scale(box[2] * w, box[3] * h)
            canvas.drawCircle(0f, 0f, 1f, glowPaint)
            canvas.restore()
        }
        if (!(sky == Sky.NIGHT && nightStarsElsewhere)) for (s in sp.stars) {
            val r = s.r * unit
            val cx = b.left + s.x / 100f * w
            val cy = b.top + s.y / 100f * h
            starPaint.shader = RadialGradient(cx, cy, r, (starColor and 0x00FFFFFF) or ((s.a * 255f).toInt() shl 24), starColor and 0x00FFFFFF, Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, r, starPaint)
        }
        if (sky == Sky.DARK) canvas.drawRect(b, scrimPaint)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.OPAQUE

    internal companion object {
        /** Where each sky's gradient colours sit, top 0 to bottom 1. */
        val DUSK_STOPS = floatArrayOf(0f, 0.45f, 0.72f, 1f)
        val NIGHT_STOPS = floatArrayOf(0f, 0.5f, 1f)
        val DAWN_STOPS = floatArrayOf(0f, 0.45f, 0.72f, 1f)

        /** Where [s]'s gradient colours sit (Dark: top and foot). */
        fun baseStops(s: Sky): FloatArray = when (s) {
            Sky.DUSK -> DUSK_STOPS
            Sky.NIGHT -> NIGHT_STOPS
            Sky.DAWN -> DAWN_STOPS
            Sky.DARK -> floatArrayOf(0f, 1f)
        }

        /** [s]'s gradient colours before any look lifts them ([SkyLook.stops]); [SkyLifeView] takes its land's colour from them. */
        fun baseColors(res: Resources, s: Sky): IntArray {
            fun c(id: Int) = res.getColor(id, null)
            return when (s) {
                Sky.DUSK -> intArrayOf(c(R.color.sky_dusk_0), c(R.color.sky_dusk_1), c(R.color.sky_dusk_2), c(R.color.sky_dusk_3))
                Sky.NIGHT -> intArrayOf(c(R.color.sky_night_0), c(R.color.sky_night_1), c(R.color.sky_night_2))
                Sky.DAWN -> intArrayOf(c(R.color.sky_dawn_0), c(R.color.sky_dawn_1), c(R.color.sky_dawn_2), c(R.color.sky_dawn_3))
                Sky.DARK -> intArrayOf(c(R.color.ground), c(R.color.ground))
            }
        }
    }
}
