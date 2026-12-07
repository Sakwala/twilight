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
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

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
    // Index 0 paints the mix's first sky, index 1 its second (see [mix]).
    private val fills = arrayOf(Paint(Paint.DITHER_FLAG), Paint(Paint.DITHER_FLAG))
    private val glowPaints = arrayOf(Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG), Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG))
    /** Draws a ready sky bitmap scaled up to the bounds, filtered; its alpha carries the second sky's share. */
    private val layerPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val scrimPaint = Paint(Paint.DITHER_FLAG)

    // The gradients rendered once per sky and size with fine dithering (see SkyRaster), on a background
    // thread; until it is ready, and for the Dark sky, the plain gradients are drawn. At most two are kept: the
    // mix's two skies while they blend; outside a blend the one not shown is released. Each is rendered at half
    // the bounds' width and height (a quarter of the memory: 1.98 MiB instead of 7.91 MiB at 1920 x 1080) and drawn
    // scaled up with filtering; a sky's gradient is smooth, so nothing is lost but the dither's fineness, which
    // SkyRaster.DITHER_LEVELS makes up for.
    private val main = Handler(Looper.getMainLooper())
    private val rasters = arrayOfNulls<Bitmap>(2)
    private val rasterSkies = arrayOfNulls<Sky>(2)
    /** Renders queued or running, and the ones still wanted (see [SkyRenders]). */
    private val renders = SkyRenders()

    /** True when [SkyLifeView] draws (and twinkles) the night stars, so this drawable leaves them out. */
    var nightStarsElsewhere = false
        set(value) {
            field = value
            invalidateSelf()
        }

    /** The night sky's stars, positions in percent of the box. */
    internal fun nightStars(): List<Star> = spec(Sky.NIGHT).stars

    /** The skies drawn: [SkyLogic.SkyMix.from] in full and [SkyLogic.SkyMix.to] over it at opacity t. */
    var mix: SkyLogic.SkyMix = SkyLogic.SkyMix.plain(Sky.DUSK)
        set(value) {
            if (field == value) return
            val skiesChanged = value.from != field.from || value.to != field.to
            field = value
            if (skiesChanged) rebuild()
            invalidateSelf()
        }

    /** One plain sky; reads back the sky with the larger share. */
    var sky: Sky
        get() = if (mix.t >= 0.5f) mix.to else mix.from
        set(value) { mix = SkyLogic.SkyMix.plain(value) }

    /** The horizon line's move ([SkyLifeView.groundShift]) the twilight and golden-hour gradients are built for. */
    private var horizonShift = 0f

    /**
     * Moves the twilight and golden-hour skies' horizon stop with the ground ([SkyLifeView.groundShift], fraction of the
     * height). Their gradients are built and rendered again only when the line moves by more than [HORIZON_STEP] from
     * where they were built; a smaller move keeps the bitmaps as they are.
     */
    fun setHorizonShift(shift: Float) {
        if (Math.abs(shift - horizonShift) <= HORIZON_STEP) return
        horizonShift = shift
        specs.remove(Sky.TWILIGHT)
        specs.remove(Sky.GOLDEN)
        for (i in 0..1) if (rasterSkies[i] == Sky.TWILIGHT || rasterSkies[i] == Sky.GOLDEN) dropSlot(i)
        if (needed(Sky.TWILIGHT) || needed(Sky.GOLDEN)) {
            rebuild()
            invalidateSelf()
        }
    }

    /** How light the gradients are drawn; set from the saved look. */
    var look: LookChoice = LookChoice.DEEP
        set(value) {
            if (field == value) return
            field = value
            specs.clear()
            for (i in 0..1) dropSlot(i)
            rebuild()
            invalidateSelf()
        }

    private fun c(id: Int) = res.getColor(id, null)

    /** Sky [s]'s gradient colours at [positions], lifted for [look] (see [SkyLook.skyStops]). */
    private fun bg(s: Sky, positions: FloatArray) = SkyLook.skyStops(s, baseColors(res, s), positions, look)

    private fun spec(s: Sky): Spec = specs.getOrPut(s) {
        when (s) {
            Sky.DUSK -> Spec(
                bg(Sky.DUSK, DUSK_STOPS),
                DUSK_STOPS,
                SkyLook.glow(intArrayOf(c(R.color.sky_dusk_glow_0), c(R.color.sky_dusk_glow_1), c(R.color.sky_dusk_glow_2)), look),
                floatArrayOf(0f, 0.35f, 0.8f), floatArrayOf(0.80f, 1.04f, 0.60f, 0.70f),
                listOf(Star(54f, 17f, 2f, .6f), Star(66f, 29f, 1.6f, .45f), Star(80f, 25f, 2f, .5f), Star(60f, 41f, 1.6f, .3f), Star(91f, 37f, 1.8f, .4f)),
            )
            Sky.NIGHT -> Spec(
                bg(Sky.NIGHT, NIGHT_STOPS),
                NIGHT_STOPS,
                SkyLook.glow(intArrayOf(c(R.color.sky_night_glow_0), c(R.color.sky_night_glow_1), c(R.color.sky_night_glow_2)), look),
                floatArrayOf(0f, 0.45f, 0.8f), floatArrayOf(0.88f, -0.08f, 0.45f, 0.60f),
                listOf(
                    Star(48f, 14f, 2f, .6f), Star(57f, 30f, 1.6f, .5f), Star(66f, 20f, 2f, .7f), Star(74f, 38f, 1.6f, .4f),
                    Star(83f, 28f, 1.8f, .55f), Star(93f, 44f, 1.6f, .4f), Star(62f, 46f, 1.4f, .3f),
                ),
            )
            Sky.DAWN -> Spec(
                bg(Sky.DAWN, DAWN_STOPS),
                DAWN_STOPS,
                SkyLook.glow(intArrayOf(c(R.color.sky_dawn_glow_0), c(R.color.sky_dawn_glow_1), c(R.color.sky_dawn_glow_2)), look),
                floatArrayOf(0f, 0.35f, 0.8f), floatArrayOf(0.68f, 1.06f, 0.62f, 0.72f),
                listOf(Star(84f, 22f, 2.4f, .8f)),
            )
            Sky.DARK -> Spec(intArrayOf(ground, ground), floatArrayOf(0f, 1f), null, null, null, emptyList())
            // Their warmth along the horizon is SkyLifeView's band; their stars are SkyLifeView's night stars.
            Sky.TWILIGHT, Sky.GOLDEN -> SkyLook.hourStops(horizonShift).let { st -> Spec(bg(s, st), st, null, null, null, emptyList()) }
        }
    }

    override fun onBoundsChange(bounds: Rect) {
        rebuild()
    }

    private fun rebuild() {
        val b = bounds
        if (b.isEmpty) {
            renders.wanted = emptySet()
            return
        }
        val m = mix
        for (i in 0..1) {
            val s = if (i == 0) m.from else m.to
            val sp = spec(s)
            fills[i].shader = LinearGradient(0f, b.top.toFloat(), 0f, b.bottom.toFloat(), sp.bg, sp.bgStops, Shader.TileMode.CLAMP)
            glowPaints[i].shader = if (sp.glow != null) RadialGradient(0f, 0f, 1f, sp.glow, sp.glowStops, Shader.TileMode.CLAMP) else null
        }
        scrimPaint.shader = LinearGradient(0f, b.top.toFloat(), 0f, b.bottom.toFloat(), scrim, floatArrayOf(0f, 0.32f, 0.72f, 1f), Shader.TileMode.CLAMP)
        // Release what the mix no longer shows (or a wrong size), then render what it lacks.
        for (i in 0..1) {
            val s = rasterSkies[i]
            val r = rasters[i]
            if (s == null || !needed(s) || r == null || r.width != half(b.width()) || r.height != half(b.height())) dropSlot(i)
        }
        renders.wanted = SkyRenders.wantedFor(m.from, m.to, half(b.width()), half(b.height()), look, horizonShift)
        startRaster(m.from, b.width(), b.height())
        if (m.to != m.from) startRaster(m.to, b.width(), b.height())
    }

    /**
     * Empties slot [i]. Its bitmap is recycled on the next main-thread turn: the slot no longer holds it, so no later
     * [draw] reaches it, and a frame already recorded keeps its own reference to the pixels.
     */
    private fun dropSlot(i: Int) {
        val old = rasters[i]
        rasters[i] = null
        rasterSkies[i] = null
        if (old != null) {
            invalidateSelf()
            main.post { old.recycle() }
        }
    }

    /** True when the current mix draws [s]. */
    private fun needed(s: Sky): Boolean = s == mix.from || s == mix.to

    /** The ready bitmap of [s] for bounds of [w] x [h] (rendered at half of each), or null. */
    private fun rasterFor(s: Sky, w: Int, h: Int): Bitmap? {
        for (i in 0..1) {
            val r = rasters[i]
            if (rasterSkies[i] == s && r != null && r.width == half(w) && r.height == half(h)) return r
        }
        return null
    }

    private fun startRaster(forSky: Sky, w: Int, h: Int) {
        if (forSky == Sky.DARK || rasterFor(forSky, w, h) != null) return
        val sp = spec(forSky)
        val box = sp.glowBox
        val rw = half(w)
        val rh = half(h)
        val key = SkyRenders.Key(forSky, rw, rh, look, SkyRenders.shiftFor(forSky, horizonShift))
        if (!renders.tryQueue(key)) return
        renderer.execute {
            // A job no longer wanted by the time it runs allocates nothing.
            val skipped = !renders.isWanted(key)
            val bmp = if (skipped) null else try {
                val px = SkyRaster.render(
                    rw, rh, sp.bg, sp.bgStops, sp.glow, sp.glowStops,
                    (box?.get(0) ?: 0f) * rw, (box?.get(1) ?: 0f) * rh, (box?.get(2) ?: 0f) * rw, (box?.get(3) ?: 0f) * rh,
                )
                Bitmap.createBitmap(px, rw, rh, Bitmap.Config.ARGB_8888)
            } catch (_: Throwable) {
                null
            }
            main.post {
                when (renders.finish(key, rendered = bmp != null, skipped = skipped, ready = rasterFor(forSky, w, h) != null)) {
                    SkyRenders.Outcome.STORE -> store(bmp!!, forSky)
                    // Never stored in a slot, so never drawn.
                    SkyRenders.Outcome.RECYCLE -> bmp!!.recycle()
                    // Skipped, then wanted again while it still counted as queued: queue it now.
                    SkyRenders.Outcome.REQUEUE -> startRaster(forSky, w, h)
                    SkyRenders.Outcome.NOTHING -> {}
                }
            }
        }
    }

    /** Puts [bmp] of [forSky] in a free slot; the bitmap it replaces is recycled on the next main-thread turn. */
    private fun store(bmp: Bitmap, forSky: Sky) {
        // A free slot: empty, or holding a sky the mix no longer draws.
        val i = if (rasterSkies[0] == null || !needed(rasterSkies[0]!!)) 0 else 1
        val old = rasters[i]
        rasters[i] = bmp
        rasterSkies[i] = forSky
        invalidateSelf()
        if (old != null) main.post { old.recycle() }
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        val m = mix
        // The first sky opaque, the second over it at opacity t: channel by channel (1 - t) x first + t x second,
        // and each keeps its own dithering. No bitmap is rendered for a new t.
        layer(canvas, 0, m.from, 255)
        if (m.to != m.from) {
            val a = Math.round(255 * m.t.coerceIn(0f, 1f))
            if (a > 0) layer(canvas, 1, m.to, a)
        }
        if (m.from == Sky.DARK) canvas.drawRect(b, scrimPaint)
    }

    /** Sky [s] (painted with slot [i]'s fallback paints) at opacity [alpha] 0..255. */
    private fun layer(canvas: Canvas, i: Int, s: Sky, alpha: Int) {
        val b = bounds
        val sp = spec(s)
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        val ready = rasterFor(s, b.width(), b.height())
        if (ready != null) {
            layerPaint.alpha = alpha
            canvas.drawBitmap(ready, null, b, layerPaint)
        } else {
            fills[i].alpha = alpha
            canvas.drawRect(b, fills[i])
        }
        val box = sp.glowBox
        val glowPaint = glowPaints[i]
        if (ready == null && box != null && glowPaint.shader != null) {
            glowPaint.alpha = alpha
            canvas.save()
            canvas.translate(b.left + box[0] * w, b.top + box[1] * h)
            canvas.scale(box[2] * w, box[3] * h)
            canvas.drawCircle(0f, 0f, 1f, glowPaint)
            canvas.restore()
        }
        if (!(s == Sky.NIGHT && nightStarsElsewhere)) for (st in sp.stars) {
            val r = st.r * unit
            val cx = b.left + st.x / 100f * w
            val cy = b.top + st.y / 100f * h
            starPaint.shader = RadialGradient(cx, cy, r, (starColor and 0x00FFFFFF) or ((st.a * 255f).toInt() shl 24), starColor and 0x00FFFFFF, Shader.TileMode.CLAMP)
            starPaint.alpha = alpha
            canvas.drawCircle(cx, cy, r, starPaint)
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.OPAQUE

    internal companion object {
        /** The twilight and golden-hour bitmaps are rendered again only for a horizon move larger than this share of the height. */
        const val HORIZON_STEP = 0.01f

        /**
         * One render at a time for the whole process, on a low-priority daemon thread. A Drawable has no release or
         * detach hook to shut a per-drawable executor down, so the home screen and the ambient screen share this one.
         */
        private val renderer: ExecutorService by lazy {
            Executors.newSingleThreadExecutor { r -> Thread(r, "twilight-sky").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }
        }

        /** A sky bitmap's side for a bounds side of [n] pixels: half, at least 1. */
        fun half(n: Int): Int = maxOf(1, n / 2)

        /** Where each sky's gradient colours sit, top 0 to bottom 1. */
        val DUSK_STOPS = floatArrayOf(0f, 0.45f, 0.72f, 1f)
        val NIGHT_STOPS = floatArrayOf(0f, 0.5f, 1f)
        val DAWN_STOPS = floatArrayOf(0f, 0.45f, 0.72f, 1f)

        /** Where [s]'s gradient colours sit (Dark: top and foot); the hour skies' horizon stop moved by [shift]. */
        fun baseStops(s: Sky, shift: Float = 0f): FloatArray = when (s) {
            Sky.DUSK -> DUSK_STOPS
            Sky.NIGHT -> NIGHT_STOPS
            Sky.DAWN -> DAWN_STOPS
            Sky.DARK -> floatArrayOf(0f, 1f)
            Sky.TWILIGHT, Sky.GOLDEN -> SkyLook.hourStops(shift)
        }

        /** [s]'s gradient colours before any look lifts them ([SkyLook.stops]); [SkyLifeView] takes its land's colour from them. */
        fun baseColors(res: Resources, s: Sky): IntArray {
            fun c(id: Int) = res.getColor(id, null)
            return when (s) {
                Sky.DUSK -> intArrayOf(c(R.color.sky_dusk_0), c(R.color.sky_dusk_1), c(R.color.sky_dusk_2), c(R.color.sky_dusk_3))
                Sky.NIGHT -> intArrayOf(c(R.color.sky_night_0), c(R.color.sky_night_1), c(R.color.sky_night_2))
                Sky.DAWN -> intArrayOf(c(R.color.sky_dawn_0), c(R.color.sky_dawn_1), c(R.color.sky_dawn_2), c(R.color.sky_dawn_3))
                Sky.DARK -> intArrayOf(c(R.color.ground), c(R.color.ground))
                Sky.TWILIGHT -> SkyLook.TWILIGHT_COLORS
                Sky.GOLDEN -> SkyLook.GOLDEN_COLORS
            }
        }
    }
}
