package dev.sakwala.twilight.home

import android.content.Context
import android.graphics.Canvas
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.Choreographer
import android.view.View
import dev.sakwala.twilight.R
import dev.sakwala.twilight.weather.WeatherKind

/**
 * The living layer between the sky and the content: soft clouds drifting sideways, thin rain streaks, the
 * night stars twinkling (alpha only), and the sun and the moon on their day's arc (rising on the left, setting on the
 * right; see [SkyLifeLogic.arcX]). The sun shows whenever it is up and any day sky shows; the moon whenever it is up, in
 * its night form by the night share and pale by day. On Auto the sky is a mix of two skies ([SkyLogic.SkyMix]): the
 * stars, the clouds' colours, the ridges and the moon follow it. Two soft ridges of land stand on the horizon line; the bodies are drawn before them, so
 * they rise from behind the land and set behind it. Text never dims them: the text carries its own shadow (see
 * [SkyText]). Clouds and rain pass in front of them and of the land. The Dark sky draws nothing.
 *
 * One Choreographer frame callback drives the motion. It exists only between [start] and [stop], while the
 * view is shown, Motion is on and something moves; it redraws at most 20 times a second in rain, 12 with clouds only
 * and 5 when only stars twinkle. Every paint, shader and path is built in [configure] when the sky, the weather or the size
 * changes; [onDraw] allocates nothing and issues at most about 40 draw calls (5 clouds x 3 lobes on Deep or 6 puffs on
 * Bright and Vivid, 7 stars, 3 for the sun, up to 8 for the moon (halo, earthshine, lit part, 5 maria), 2 ridges, one drawLines for up to 16 streaks). The bodies' positions
 * change only through [set] (on the minute tick and on a settings change), never per frame.
 */
class SkyLifeView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs), Choreographer.FrameCallback {

    private companion object {
        // Redraw intervals, measured on the TV on 2026-12-06: at 30 redraws a second the home screen took
        // about a third of one processor core. Rain needs the most to read as falling; clouds drift so
        // slowly that 12 a second moves them about a pixel a time; a twinkle needs very few.
        const val RAIN_MS = 50L
        const val CLOUD_MS = 83L
        const val STAR_MS = 200L
        const val CALM_MS = 100L
        const val MAX_STARS = 12
        const val NANOS = 1_000_000_000.0
        const val TWO_PI = 2 * Math.PI
        /** One cloud is three soft ovals: centre offsets and radii as fractions of the cloud's width. */
        val LOBE_DX = floatArrayOf(-0.30f, 0f, 0.32f)
        val LOBE_DY = floatArrayOf(0.05f, -0.07f, 0.06f)
        val LOBE_R = floatArrayOf(0.30f, 0.40f, 0.28f)
        const val CLOUD_MARGIN = 0.7f
        const val RAIN_SLANT = 0.26f
    }

    private val res = context.resources
    private val unit = res.getDimension(R.dimen.star_unit)
    private val starColor = res.getColor(R.color.sky_star, null) and 0x00FFFFFF
    private val cloudW = res.getDimension(R.dimen.life_cloud_width)
    private val cloudSpeed = res.getDimension(R.dimen.life_cloud_speed)
    private val rainLen = res.getDimension(R.dimen.life_rain_length)
    private val rainSpeed = res.getDimension(R.dimen.life_rain_speed)

    private var sky = Sky.DARK
    /** The skies behind this view (see [SkyDrawable.mix]); [sky] is its first. */
    private var mix = SkyLogic.SkyMix.plain(Sky.DARK)
    /** How much of a night the sky is ([SkyLogic.SkyMix.night]): the stars' opacity, the clouds' night colour, the moon's night form. */
    private var nightShare = 0f
    /** The sun for the golden glow; null on a fixed sky choice. */
    private var glowSun: SkyLogic.SunState? = null
    private var kind: WeatherKind? = null
    private var cloudPct: Int? = null
    private var phase = -1.0
    private var motion = true
    private var started = false
    private var shown = false
    private var running = false
    private var startNs = 0L
    /** Seconds of motion so far; stands still while nothing runs. */
    private var t = 0.0

    private var starCount = 0
    private val starX = FloatArray(MAX_STARS)
    private val starY = FloatArray(MAX_STARS)
    private val starR = FloatArray(MAX_STARS)
    private val starA = FloatArray(MAX_STARS)
    private val starPeriod = FloatArray(MAX_STARS)
    private val starOffset = FloatArray(MAX_STARS)
    private val starPaints = Array(MAX_STARS) { Paint(Paint.ANTI_ALIAS_FLAG) }

    private var clouds = 0
    private var flat = 0.4f
    private val cloudX = FloatArray(SkyLifeLogic.MAX_CLOUDS)
    private val cloudY = FloatArray(SkyLifeLogic.MAX_CLOUDS)
    private val cloudS = FloatArray(SkyLifeLogic.MAX_CLOUDS)
    private val cloudV = FloatArray(SkyLifeLogic.MAX_CLOUDS)
    private val cloudPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    /** Bright and Vivid draw [SkyLifeLogic]'s white puffs; Deep its three lobes. */
    private var puffs = false

    private var streaks = 0
    private val rainX = FloatArray(SkyLifeLogic.MAX_STREAKS)
    private val rainY = FloatArray(SkyLifeLogic.MAX_STREAKS)
    private val rainV = FloatArray(SkyLifeLogic.MAX_STREAKS)
    private val rainPts = FloatArray(SkyLifeLogic.MAX_STREAKS * 4)
    private val rainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = res.getDimension(R.dimen.life_rain_width)
        color = res.getColor(R.color.life_rain, null)
    }

    /** The land: the far and the near ridge, built per size; their colours per sky, look and calm. */
    private val farPath = Path()
    private val nearPath = Path()
    private var pathW = 0f
    private var pathH = 0f
    private var pathShift = 0f
    /** The ridges' outlines moved by [shift]; filled in [configure]. */
    private val farShifted = FloatArray(SkyLifeLogic.RIDGE_FAR.size)
    private val nearShifted = FloatArray(SkyLifeLogic.RIDGE_NEAR.size)
    private val farPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val nearPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    /** The crest colours and the height the ridges' gradients were last built for. */
    private var farCrest = 0
    private var nearCrest = 0
    private var landH = 0f
    private var landShift = 0f

    /** The top of a focused app tile in this view's pixels, or null (see [setGroundAnchor]). */
    private var anchor: Float? = null
    /** How far the ground and the horizon line are moved down, fraction of the height ([SkyLifeLogic.groundShift]). */
    var groundShift = 0f
        private set
    /** Stars are drawn only above this (fraction of the height): the highest crest, moved by [groundShift]. */
    private var starLimit = SkyLifeLogic.RIDGE_TOP

    private val moonPath = Path()
    private val moonBox = RectF()
    private var moonLit = false
    /** The moon: a halo, the earthshine disc by night, the shaded lit part and its maria; radius per size. */
    private var moonR = 0f
    private var haloR = 0f
    private val moonLitPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val moonDarkPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val moonGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val mareCount = SkyLifeLogic.MARIA.size / 3
    private val marePaints = Array(mareCount) { Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG) }
    private val mareX = FloatArray(mareCount)
    private val mareY = FloatArray(mareCount)
    private val mareR = FloatArray(mareCount)

    /** The sun in three layers: a wide haze, a corona and the body with a soft edge; radius per size. */
    private var sunR = 0f
    private val hazePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val coronaPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private var hazeR = 0f
    private var coronaR = 0f

    /**
     * The golden band along the horizon: one shader (its colours top to bottom, times its strength across the view),
     * rebuilt only when the sun's x or the size changes; the paint's alpha carries the strength by altitude and look.
     */
    private val glowPaint = Paint(Paint.DITHER_FLAG)
    private var glowShown = false
    private var glowSx = Float.NaN
    private var glowW = 0f
    private var glowH = 0f
    private var glowShift = 0f
    private var bandTop = 0f
    private var bandBottom = 0f
    private val bandAlpha = IntArray(3)
    private val bandX = FloatArray(3)

    private var sunBody: SkyBodies.Body? = null
    private var moonBody: SkyBodies.Body? = null
    private var sunShown = false
    private var moonShown = false
    private var moonNight = false
    private var sunX = 0f
    private var sunY = 0f
    private var moonX = 0f
    private var moonY = 0f

    /**
     * Calm mode for the ambient screen: no rain streaks (too fast to read well at a low frame rate) and at most
     * 10 frames a second for everything. Set before [start].
     */
    /** How light the home screen draws: the clouds' strength follows it (see [SkyLifeLogic.cloudColors]). */
    var look: LookChoice = LookChoice.DEEP
        set(value) {
            if (field == value) return
            field = value
            configure()
            invalidate()
        }

    var calm = false
        set(value) {
            if (field == value) return
            field = value
            configure()
            invalidate()
        }

    init {
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /**
     * Anchors the ground to the tiles: [yPx] is the top of a focused app tile in this view's own pixels. Every ridge, the
     * horizon line, the golden band and the stars' lower limit move by [SkyLifeLogic.groundShift] so the ground starts a
     * set margin above the tiles on every screen size. Null keeps the places with no anchor (the ambient screen, the
     * first-run screen, an empty app row).
     */
    fun setGroundAnchor(yPx: Float?) {
        if (yPx == anchor) return
        anchor = yPx
        if (updateShift()) {
            configure()
            invalidate()
        }
    }

    /** Recomputes [groundShift] for the anchor and the height; true when it changed. */
    private fun updateShift(): Boolean {
        val s = SkyLifeLogic.groundShift(anchor, height.toFloat())
        if (s == groundShift) return false
        groundShift = s
        return true
    }

    /** The night sky's stars (positions in percent of the box, as [SkyDrawable] has them); this view draws them at night. */
    internal fun setNightStars(stars: List<SkyDrawable.Star>) {
        starCount = minOf(stars.size, MAX_STARS)
        for (i in 0 until starCount) {
            val s = stars[i]
            starX[i] = s.x
            starY[i] = s.y
            starR[i] = s.r
            starA[i] = s.a
        }
        configure()
    }

    /**
     * What to show: the sky [mix], the sun's state for the golden glow ([glowSun], null on a fixed choice), the weather
     * (null when unknown or stale), the moon's [phase], the [sun] and the [moon] on their arc (null while below the horizon)
     * and whether things move.
     */
    fun set(
        mix: SkyLogic.SkyMix, glowSun: SkyLogic.SunState?, kind: WeatherKind?, cloudPct: Int?, phase: Double,
        sun: SkyBodies.Body?, moon: SkyBodies.Body?, motion: Boolean,
    ) {
        val changed = mix != this.mix || glowSun != this.glowSun || kind != this.kind || cloudPct != this.cloudPct || Math.abs(phase - this.phase) > 0.001
        val moved = sun != sunBody || moon != moonBody
        sunBody = sun
        moonBody = moon
        val motionChanged = motion != this.motion
        this.mix = mix
        this.sky = mix.from
        this.nightShare = mix.night
        this.glowSun = glowSun
        this.kind = kind
        this.cloudPct = cloudPct
        this.phase = phase
        this.motion = motion
        if (changed) configure() else if (moved) placeBodies()
        if (changed || moved || motionChanged) invalidate()
        update()
    }

    /** From the activity's onStart: motion may run. */
    fun start() {
        started = true
        update()
    }

    /** From the activity's onStop: the frame callback is removed. */
    fun stop() {
        started = false
        update()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        shown = isVisible
        update()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        update()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        update()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        updateShift()
        configure()
    }

    private fun moving(): Boolean = sky != Sky.DARK && (clouds > 0 || streaks > 0 || (nightShare > 0f && starCount > 0))

    /** Starts or removes the one frame callback so it exists exactly while something is to move on screen. */
    private fun update() {
        val want = started && shown && motion && isAttachedToWindow && moving()
        if (want == running) return
        running = want
        val ch = Choreographer.getInstance()
        if (want) {
            startNs = 0L
            ch.postFrameCallback(this)
        } else {
            ch.removeFrameCallback(this)
        }
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        // Resume where the motion stopped, so nothing jumps after the screen comes back.
        if (startNs == 0L) startNs = frameTimeNanos - (t * NANOS).toLong()
        t = (frameTimeNanos - startNs) / NANOS
        invalidate()
        val wait = if (streaks > 0) RAIN_MS else if (clouds > 0) CLOUD_MS else STAR_MS
        // Calm (the ambient screen): never more than 10 redraws a second.
        Choreographer.getInstance().postFrameCallbackDelayed(this, if (calm) maxOf(wait, CALM_MS) else wait)
    }

    /** Builds everything [onDraw] needs for the current sky, weather and size. */
    private fun configure() {
        val dark = sky == Sky.DARK
        clouds = if (dark) 0 else SkyLifeLogic.clouds(kind, cloudPct)
        streaks = if (dark || calm) 0 else SkyLifeLogic.streaks(kind)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f || dark) return
        val rnd = java.util.Random(11L)
        val night = nightShare > 0f

        val fog = kind == WeatherKind.FOG
        flat = if (fog) 0.22f else 0.4f
        for (i in 0 until clouds) {
            cloudS[i] = 0.8f + rnd.nextFloat() * 0.5f
            cloudX[i] = (i + rnd.nextFloat() * 0.6f) / clouds * w
            cloudY[i] = h * (if (fog) 0.30f + rnd.nextFloat() * 0.35f else 0.06f + rnd.nextFloat() * 0.30f)
            cloudV[i] = cloudSpeed * (0.6f + rnd.nextFloat() * 0.8f)
        }
        puffs = look.steps != null
        // Day and night cloud colours blended by the night share.
        cloudPaint.shader = if (clouds == 0) null else {
            val dayC = SkyLifeLogic.cloudColors(res.getColor(R.color.life_cloud_day, null), look, false)
            val nightC = SkyLifeLogic.cloudColors(res.getColor(R.color.life_cloud_night, null), look, true)
            val cs = IntArray(dayC.size) { SkyLifeLogic.lerpArgb(dayC[it], nightC[it], nightShare) }
            RadialGradient(0f, 0f, 1f, cs, SkyLifeLogic.cloudStops(look), Shader.TileMode.CLAMP)
        }

        val fall = SkyLifeLogic.rainSpeed(kind)
        for (i in 0 until streaks) {
            rainX[i] = rnd.nextFloat() * w
            rainY[i] = rnd.nextFloat() * (h + rainLen)
            rainV[i] = rainSpeed * fall * (0.8f + rnd.nextFloat() * 0.4f)
        }

        for (i in 0 until starCount) {
            starPeriod[i] = 5f + rnd.nextFloat() * 4f
            starOffset[i] = (rnd.nextFloat() * TWO_PI).toFloat()
            val r = starR[i] * unit
            starPaints[i].shader = if (!night) null else RadialGradient(
                starX[i] / 100f * w, starY[i] / 100f * h, r,
                starColor or ((starA[i] * 255f).toInt() shl 24), starColor, Shader.TileMode.CLAMP,
            )
        }

        val shift = groundShift
        starLimit = SkyLifeLogic.RIDGE_TOP + shift
        if (w != pathW || h != pathH || shift != pathShift) {
            pathW = w
            pathH = h
            pathShift = shift
            ridge(farPath, SkyLifeLogic.shiftRidge(SkyLifeLogic.RIDGE_FAR, shift, farShifted), w, h)
            ridge(nearPath, SkyLifeLogic.shiftRidge(SkyLifeLogic.RIDGE_NEAR, shift, nearShifted), w, h)
        }
        // The land takes the sky's own colour at the horizon line, darkened (more at night, on Deep and when calm); in a
        // mix the two skies' ridge colours are blended by t.
        // Each ridge from its crest colour at its highest point to a little darker at the view's foot; rebuilt only when
        // the size or a colour changes.
        val t = if (mix.to == mix.from) 0f else mix.t
        val far = SkyLifeLogic.lerpArgb(crest(mix.from, false), crest(mix.to, false), t)
        val near = SkyLifeLogic.lerpArgb(crest(mix.from, true), crest(mix.to, true), t)
        if (far != farCrest || near != nearCrest || h != landH || shift != landShift || farPaint.shader == null) {
            farCrest = far
            nearCrest = near
            landH = h
            landShift = shift
            farPaint.shader = LinearGradient(0f, (SkyLifeLogic.RIDGE_FAR_TOP + shift) * h, 0f, h, far, SkyLifeLogic.ridgeFoot(far), Shader.TileMode.CLAMP)
            nearPaint.shader = LinearGradient(0f, (SkyLifeLogic.RIDGE_NEAR_TOP + shift) * h, 0f, h, near, SkyLifeLogic.ridgeFoot(near), Shader.TileMode.CLAMP)
        }

        placeBodies()
    }

    /** The [near] or far ridge's crest colour on the plain sky [s]: from the sky's colour at the (moved) horizon line. */
    private fun crest(s: Sky, near: Boolean): Int {
        val stops = SkyDrawable.baseStops(s, groundShift)
        val horizon = SkyLifeLogic.colorAt(SkyLook.skyStops(s, SkyDrawable.baseColors(res, s), stops, look), stops, SkyLifeLogic.ARC_BASE + groundShift)
        // The land's night shade for a sky that is mostly night (Night, Twilight).
        return SkyLifeLogic.ridgeColor(horizon, s.night >= 0.5f, look, near, calm)
    }

    /** [path] as the ridge [r] (see [SkyLifeLogic.RIDGE_FAR]) on a [w] x [h] view, filled down to the foot. */
    private fun ridge(path: Path, r: FloatArray, w: Float, h: Float) {
        path.reset()
        path.moveTo(0f, h)
        path.lineTo(0f, r[0] * h)
        var i = 1
        while (i + 5 < r.size) {
            path.cubicTo(r[i] * w, r[i + 1] * h, r[i + 2] * w, r[i + 3] * h, r[i + 4] * w, r[i + 5] * h)
            i += 6
        }
        path.lineTo(w, h)
        path.close()
    }

    /**
     * Places the sun and the moon for the current sky, bodies, look and size: their centres, opacities (horizon fade,
     * day or Deep share) and shaders. Called only when one of those changes.
     */
    private fun placeBodies() {
        val w = width.toFloat()
        val h = height.toFloat()
        sunShown = false
        moonShown = false
        glowShown = false
        if (w <= 0f || h <= 0f || sky == Sky.DARK) return
        val night = nightShare > 0f

        // The golden hour, on Auto only: strength by the sun's altitude and the look.
        val gs = glowSun
        val strength = if (gs == null) 0f else SkyLifeLogic.glowStrength(gs.altitude) * SkyLifeLogic.glowLook(look)
        if (gs != null && strength > 0.004f) {
            glowShown = true
            val sx = SkyLifeLogic.glowX(sunBody?.progress, gs.morning).coerceIn(0.001f, 0.999f)
            if (sx != glowSx || w != glowW || h != glowH || groundShift != glowShift || glowPaint.shader == null) {
                glowSx = sx
                glowW = w
                glowH = h
                glowShift = groundShift
                bandTop = (SkyLifeLogic.ARC_BASE + groundShift - SkyLifeLogic.BAND_HEIGHT / 2) * h
                bandBottom = (SkyLifeLogic.ARC_BASE + groundShift + SkyLifeLogic.BAND_HEIGHT / 2) * h
                val colours = LinearGradient(0f, bandTop, 0f, bandBottom, SkyLifeLogic.bandColors(), SkyLifeLogic.BAND_STOPS, Shader.TileMode.CLAMP)
                val k = SkyLifeLogic.bandMask(sx)
                for (i in 0..2) bandAlpha[i] = Math.round(255 * k[i]) shl 24
                bandX[0] = 0f
                bandX[1] = sx
                bandX[2] = 1f
                val across = LinearGradient(0f, 0f, w, 0f, bandAlpha, bandX, Shader.TileMode.CLAMP)
                // The colours kept where the strength across is: the colours' alpha times the mask's.
                glowPaint.shader = ComposeShader(colours, across, PorterDuff.Mode.DST_IN)
            }
            glowPaint.alpha = Math.round(255 * strength)
        }

        val sun = sunBody
        sunR = SkyLifeLogic.SUN_SIZE * minOf(w, h)
        // The sun whenever it is up and any day sky shows (a plain Night choice keeps it hidden).
        if (nightShare < 1f && sun != null) {
            sunX = SkyLifeLogic.arcX(sun.progress) * w
            sunY = SkyLifeLogic.arcY(sun.progress, groundShift) * h
            val ease = SkyLifeLogic.riseEase(sun.height) * (if (look == LookChoice.DEEP) SkyLifeLogic.DEEP_SUN else 1f)
            if (ease > 0.004f) {
                sunShown = true
                val warm = SkyLifeLogic.sunWarmth(sun.height)
                hazeR = maxOf(w * SkyLifeLogic.HAZE_REACH, sunR * 9f)
                hazePaint.shader = RadialGradient(sunX, sunY, hazeR, SkyLifeLogic.hazeColors(warm), SkyLifeLogic.HAZE_STOPS, Shader.TileMode.CLAMP)
                hazePaint.alpha = Math.round(255 * ease)
                coronaR = sunR * SkyLifeLogic.CORONA_REACH
                coronaPaint.shader = RadialGradient(sunX, sunY, coronaR, SkyLifeLogic.coronaColors(warm), SkyLifeLogic.CORONA_STOPS, Shader.TileMode.CLAMP)
                coronaPaint.alpha = Math.round(255 * ease)
                sunPaint.shader = RadialGradient(sunX, sunY, sunR, SkyLifeLogic.bodyColors(warm), SkyLifeLogic.BODY_STOPS, Shader.TileMode.CLAMP)
                sunPaint.alpha = Math.round(255 * ease)
            }
        }

        val moon = moonBody
        val lit = SkyLifeLogic.litFraction(phase)
        moonR = SkyLifeLogic.MOON_SIZE * minOf(w, h)
        if (moon != null && (night || lit >= SkyLifeLogic.DAY_MOON_MIN_LIT)) {
            moonX = SkyLifeLogic.arcX(moon.progress) * w
            moonY = SkyLifeLogic.arcY(moon.progress, groundShift) * h
            // By day the whole moon is washed to about half strength; in a mix it moves between the two by the night
            // share, and a moon too thin for the day fades out with the night.
            val share = if (lit >= SkyLifeLogic.DAY_MOON_MIN_LIT) SkyLifeLogic.DAY_MOON + (1f - SkyLifeLogic.DAY_MOON) * nightShare else nightShare
            val k = SkyLifeLogic.riseEase(moon.height) * share
            if (k > 0.004f) {
                moonShown = true
                moonNight = night
                haloR = moonR * SkyLifeLogic.haloReach(lit)
                moonGlowPaint.shader = RadialGradient(moonX, moonY, haloR, SkyLifeLogic.haloColors(lit), SkyLifeLogic.haloStops(lit), Shader.TileMode.CLAMP)
                moonGlowPaint.alpha = Math.round(255 * k)
                moonDarkPaint.color = SkyLifeLogic.EARTHSHINE
                // The earthshine by the night share.
                moonDarkPaint.alpha = Math.round((SkyLifeLogic.EARTHSHINE ushr 24) * k * nightShare)
                val shift = SkyLifeLogic.LIT_SHIFT * moonR
                moonLitPaint.shader = RadialGradient(
                    moonX - shift, moonY - shift, moonR * SkyLifeLogic.LIT_REACH,
                    SkyLifeLogic.litColors(), SkyLifeLogic.LIT_STOPS, Shader.TileMode.CLAMP,
                )
                moonLitPaint.alpha = Math.round(255 * k)
                val mare = SkyLifeLogic.mareColors()
                for (i in 0 until mareCount) {
                    mareX[i] = moonX + SkyLifeLogic.MARIA[i * 3] * moonR
                    mareY[i] = moonY + SkyLifeLogic.MARIA[i * 3 + 1] * moonR
                    mareR[i] = SkyLifeLogic.MARIA[i * 3 + 2] * moonR
                    marePaints[i].shader = RadialGradient(mareX[i], mareY[i], mareR[i], mare, SkyLifeLogic.MARE_STOPS, Shader.TileMode.CLAMP)
                    marePaints[i].alpha = Math.round(255 * k)
                }
                buildMoon(moonX, moonY, moonR)
            }
        }
    }

    /** The lit part of the moon for [phase]: the bright half-disc on the sun's side closed by the terminator ellipse. */
    private fun buildMoon(cx: Float, cy: Float, r: Float) {
        moonPath.reset()
        val lit = SkyLifeLogic.litFraction(phase)
        moonLit = lit > 0.02
        if (!moonLit) return
        if (lit > 0.98) {
            moonPath.addCircle(cx, cy, r, Path.Direction.CW)
            return
        }
        val waxing = phase < 0.5
        val crescent = lit < 0.5
        val rx = (r * Math.abs(Math.cos(TWO_PI * phase))).toFloat()
        moonBox.set(cx - r, cy - r, cx + r, cy + r)
        moonPath.moveTo(cx, cy - r)
        // Waxing is lit on the right, waning on the left (as seen from the northern tropics).
        moonPath.arcTo(moonBox, -90f, if (waxing) 180f else -180f, false)
        moonBox.set(cx - rx, cy - r, cx + rx, cy + r)
        // Back from the bottom to the top along the terminator: a crescent's bulges toward the lit side.
        moonPath.arcTo(moonBox, 90f, if (waxing == crescent) -180f else 180f, false)
        moonPath.close()
    }

    override fun onDraw(canvas: Canvas) {
        if (sky == Sky.DARK) return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        if (nightShare > 0f) {
            for (i in 0 until starCount) {
                // Only above the far ridge's crest (moved with the ground).
                if (starY[i] / 100f >= starLimit) continue
                val k = 0.6 + 0.4 * Math.sin(TWO_PI * t / starPeriod[i] + starOffset[i])
                val p = starPaints[i]
                p.alpha = (255 * k * nightShare).toInt()
                canvas.drawCircle(starX[i] / 100f * w, starY[i] / 100f * h, starR[i] * unit, p)
            }
        }
        // The golden band under the bodies and the land; the sky's own horizon glow stays in the sky bitmap.
        if (glowShown) canvas.drawRect(0f, bandTop, w, bandBottom, glowPaint)
        if (sunShown) {
            canvas.drawCircle(sunX, sunY, hazeR, hazePaint)
            canvas.drawCircle(sunX, sunY, coronaR, coronaPaint)
            canvas.drawCircle(sunX, sunY, sunR, sunPaint)
        }
        if (moonShown) {
            canvas.drawCircle(moonX, moonY, haloR, moonGlowPaint)
            // The earthshine only by night; by day the lit part and the halo alone.
            if (moonNight) canvas.drawCircle(moonX, moonY, moonR, moonDarkPaint)
            if (moonLit) {
                canvas.drawPath(moonPath, moonLitPaint)
                canvas.save()
                canvas.clipPath(moonPath)
                for (i in 0 until mareCount) canvas.drawCircle(mareX[i], mareY[i], mareR[i], marePaints[i])
                canvas.restore()
            }
        }
        // The land after the bodies, so they rise from behind it and set behind it; clouds and rain pass over it.
        canvas.drawPath(farPath, farPaint)
        canvas.drawPath(nearPath, nearPaint)

        for (i in 0 until clouds) {
            val span = cloudW * cloudS[i]
            val travel = w + 2 * CLOUD_MARGIN * span
            val x = ((cloudX[i] + cloudV[i] * t) % travel).toFloat() - CLOUD_MARGIN * span
            if (puffs) {
                // Fog flattens the puffs as it flattens Deep's lobes (0.4 is the usual flatness).
                val squash = flat / 0.4f
                for (k in SkyLifeLogic.PUFF_DX.indices) {
                    canvas.save()
                    canvas.translate(x + SkyLifeLogic.PUFF_DX[k] * span, cloudY[i] + SkyLifeLogic.PUFF_DY[k] * span * squash)
                    canvas.scale(SkyLifeLogic.PUFF_RX[k] * span, SkyLifeLogic.PUFF_RY[k] * span * squash)
                    canvas.drawCircle(0f, 0f, 1f, cloudPaint)
                    canvas.restore()
                }
            } else for (k in LOBE_R.indices) {
                val r = LOBE_R[k] * span
                canvas.save()
                canvas.translate(x + LOBE_DX[k] * span, cloudY[i] + LOBE_DY[k] * span)
                canvas.scale(r, r * flat * 2f)
                canvas.drawCircle(0f, 0f, 1f, cloudPaint)
                canvas.restore()
            }
        }

        // Rain only falls while things move; standing streaks would read as scratches.
        if (streaks > 0 && motion) {
            val dx = rainLen * RAIN_SLANT
            for (i in 0 until streaks) {
                val y = ((rainY[i] + rainV[i] * t) % (h + rainLen)).toFloat() - rainLen
                val x = (((rainX[i] - y * RAIN_SLANT) % w) + w) % w
                val j = i * 4
                rainPts[j] = x
                rainPts[j + 1] = y
                rainPts[j + 2] = x - dx
                rainPts[j + 3] = y + rainLen
            }
            canvas.drawLines(rainPts, 0, streaks * 4, rainPaint)
        }
    }
}
