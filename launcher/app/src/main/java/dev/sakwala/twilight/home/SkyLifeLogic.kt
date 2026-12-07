package dev.sakwala.twilight.home

import dev.sakwala.twilight.apps.TileLadder
import dev.sakwala.twilight.weather.WeatherKind

/** Pure rules of the living sky layer ([SkyLifeView]): how many clouds and rain streaks, and the moon's phase. No Android types. */
object SkyLifeLogic {
    const val MAX_CLOUDS = 5
    const val MAX_STREAKS = 16
    /** Mean length of a lunar month in days. */
    const val SYNODIC_DAYS = 29.530588853
    /** A new moon: 2000-01-06 18:14 UTC, in milliseconds since the epoch. */
    const val REF_NEW_MOON_MS = 947_182_440_000L
    private const val DAY_MS = 86_400_000.0

    /**
     * Clouds to draw. The cover decides (none under 20 %, two up to 45 %, three up to 70 %, five above);
     * a cloudy or foggy sky has at least four. Without a cover it follows the kind alone.
     */
    fun clouds(kind: WeatherKind?, cloudPct: Int?): Int {
        val byKind = when (kind) {
            null, WeatherKind.CLEAR -> 0
            WeatherKind.PARTLY_CLOUDY -> 2
            WeatherKind.FOG -> MAX_CLOUDS
            else -> 4
        }
        val byCover = when {
            cloudPct == null -> return byKind
            cloudPct < 20 -> 0
            cloudPct <= 45 -> 2
            cloudPct <= 70 -> 3
            else -> MAX_CLOUDS
        }
        return if (kind == WeatherKind.CLOUDY || kind == WeatherKind.FOG) maxOf(byCover, byKind) else byCover
    }

    /**
     * The lighter looks' cloud: six soft puffs, a row of three wide flat ovals for the base and three round puffs on top
     * (centre offsets and radii as fractions of the cloud's width, y downwards), so it has a flatter base and rounded tops.
     */
    val PUFF_DX = floatArrayOf(-0.26f, 0.02f, 0.28f, -0.17f, 0.07f, 0.29f)
    val PUFF_DY = floatArrayOf(0.08f, 0.09f, 0.08f, -0.01f, -0.09f, 0.00f)
    val PUFF_RX = floatArrayOf(0.26f, 0.32f, 0.24f, 0.20f, 0.24f, 0.16f)
    val PUFF_RY = floatArrayOf(0.12f, 0.13f, 0.11f, 0.19f, 0.23f, 0.15f)

    /** A puff's radial profile on the lighter looks: a bright core, a full body, then a soft fade to nothing at the edge. */
    val PUFF_POS = floatArrayOf(0f, 0.4f, 0.75f, 1f)
    val PUFF_WEIGHT = floatArrayOf(1f, 0.95f, 0.6f, 0f)

    /** Deep's lobe profile: the colour, half its alpha at 0.55 of the radius, clear at the edge. */
    val DEEP_POS = floatArrayOf(0f, 0.55f, 1f)

    /** The clouds' colours on the lighter looks (no alpha): white by day (dawn, dusk), a cool light blue-white at night. */
    const val DAY_RGB = 0xFFFFFF
    const val NIGHT_RGB = 0xDCE5F4

    /**
     * The most opacity the whitest point of a cloud may reach on the lighter looks. White text ([SkyLook.TEXT]) must keep
     * 3:1 against white at this opacity over every lifted sky stop behind the clock, date and weather (the least of
     * [whiteCap] over those stops, rounded down; SkyLifeLogicTest.textStillReadsThroughTheClouds checks it).
     */
    const val PEAK_CAP = 0.34f

    /** The profile's weight at [d] (0 centre, 1 edge) of a puff. */
    fun puffWeight(d: Float): Float {
        if (d >= 1f) return 0f
        for (i in 1 until PUFF_POS.size) if (d <= PUFF_POS[i]) {
            val t = (d - PUFF_POS[i - 1]) / (PUFF_POS[i] - PUFF_POS[i - 1])
            return PUFF_WEIGHT[i - 1] + (PUFF_WEIGHT[i] - PUFF_WEIGHT[i - 1]) * t
        }
        return 0f
    }

    /** The cloud's opacity at ([x], [y]) (in cloud widths from its centre) when each puff's core has opacity [core]: the puffs laid over one another. */
    fun opacityAt(x: Float, y: Float, core: Float): Float {
        var clear = 1f
        for (k in PUFF_DX.indices) {
            val nx = (x - PUFF_DX[k]) / PUFF_RX[k]
            val ny = (y - PUFF_DY[k]) / PUFF_RY[k]
            clear *= 1f - core * puffWeight(Math.sqrt((nx * nx + ny * ny).toDouble()).toFloat())
        }
        return 1f - clear
    }

    /** The opacity of the cloud's whitest point for a puff core of [core], sampled every 0.01 cloud widths. */
    fun peakOpacity(core: Float): Float {
        var best = 0f
        for (i in -60..60) for (j in -35..30) best = maxOf(best, opacityAt(i / 100f, j / 100f, core))
        return best
    }

    private val coreCache = HashMap<Float, Float>()

    /** The puff core opacity whose whitest point is [peak]. */
    @Synchronized
    fun coreForPeak(peak: Float): Float = coreCache.getOrPut(peak) {
        var lo = 0f
        var hi = 1f
        repeat(20) {
            val mid = (lo + hi) / 2
            if (peakOpacity(mid) > peak) hi = mid else lo = mid
        }
        lo
    }

    /** The highest opacity of [rgb] laid over the opaque [bg] that leaves [text] at least [min] contrast, in steps of 0.005. */
    fun whiteCap(bg: Int, rgb: Int, text: Int, min: Double): Float {
        var a = 0f
        while (a < 1f) {
            val next = a + 0.005f
            val top = (Math.round(next * 255) shl 24) or (rgb and 0x00FFFFFF)
            if (TileLadder.contrast(text, TileLadder.over(top, bg)) < min) break
            a = next
        }
        return a
    }

    /** The gradient positions of one lobe or puff on [look]. */
    fun cloudStops(look: LookChoice): FloatArray = if (look.steps == null) DEEP_POS else PUFF_POS

    /**
     * One lobe's (Deep) or puff's (Bright, Vivid) radial gradient colours. Deep is the base colour [cc] exactly: the
     * colour, half its alpha at 0.55, clear. The lighter looks draw [DAY_RGB] or, at [night], [NIGHT_RGB], with the core
     * chosen so the cloud's whitest point reaches the look's cloudDay or cloudNight, never more than [PEAK_CAP].
     */
    fun cloudColors(cc: Int, look: LookChoice, night: Boolean): IntArray {
        val st = look.steps
        if (st == null) {
            val rgb = cc and 0x00FFFFFF
            val a = cc ushr 24
            return intArrayOf(cc, ((a / 2) shl 24) or rgb, rgb)
        }
        val rgb = if (night) NIGHT_RGB else DAY_RGB
        val core = coreForPeak(minOf(PEAK_CAP, if (night) st.cloudNight else st.cloudDay))
        return IntArray(PUFF_WEIGHT.size) { i -> (Math.round(core * PUFF_WEIGHT[i] * 255) shl 24) or rgb }
    }

    /** Rain streaks: a few for drizzle, more for rain, most for thunder, none otherwise. */
    fun streaks(kind: WeatherKind?): Int = when (kind) {
        WeatherKind.DRIZZLE -> 6
        WeatherKind.RAIN -> 12
        WeatherKind.THUNDER -> MAX_STREAKS
        else -> 0
    }

    /** How fast the streaks fall, relative to rain. */
    fun rainSpeed(kind: WeatherKind?): Float = when (kind) {
        WeatherKind.DRIZZLE -> 0.55f
        WeatherKind.THUNDER -> 1.25f
        else -> 1f
    }

    /** The moon's age at [epochMs] as a fraction of the lunar month: 0 new, 0.25 first quarter, 0.5 full, 0.75 last quarter. */
    fun moonPhase(epochMs: Long): Double {
        val f = ((epochMs - REF_NEW_MOON_MS) / DAY_MS / SYNODIC_DAYS) % 1.0
        return if (f < 0) f + 1.0 else f
    }

    /** The lit part of the disc for a [phase] from [moonPhase]: 0 new, 1 full. */
    fun litFraction(phase: Double): Double = (1 - Math.cos(2 * Math.PI * phase)) / 2

    // ---- the sun and the moon on their arc ([SkyBodies] gives progress and height; these place them on the view)

    /**
     * The arc in fractions of the view: x from [ARC_LEFT] at rising across [ARC_SPAN]; y from [ARC_BASE] (the horizon line,
     * behind the ridges) up by [ARC_RISE] to 0.41 at the top, so the bodies travel in the band under the clock, the date
     * and the weather and above the app tiles (which start at about 0.65).
     */
    const val ARC_LEFT = 0.06f
    const val ARC_SPAN = 0.88f
    const val ARC_BASE = 0.63f
    const val ARC_RISE = 0.22f
    /**
     * What of a body must stay clear of the text, in its own radii: the disc (1) with a pad of [DIM_PAD]. A body whose
     * padded disc overlaps a text rectangle is at its floor; it is undimmed once it is [DIM_EASE] radii clear of them all.
     */
    const val DIM_PAD = 0.25f
    const val DIM_REACH = 1f + DIM_PAD
    const val DIM_EASE = 0.5f

    /** Below this height a body eases in, so nothing pops at the exact rising minute; above it the land alone hides it. */
    const val RISE_EASE = 0.04

    /** The body's centre across the view (fraction of the width) for a [progress] 0 rising .. 1 setting. */
    fun arcX(progress: Double): Float = (ARC_LEFT + ARC_SPAN * progress).toFloat()

    /** The body's centre down the view (fraction of the height) for a [height] 0 horizon .. 1 top. */
    fun arcY(height: Double): Float = (ARC_BASE - ARC_RISE * height).toFloat()

    /** The opacity factor at rising and setting: 0 on the horizon, 1 from [RISE_EASE] up. */
    fun riseEase(height: Double): Float = (height / RISE_EASE).coerceIn(0.0, 1.0).toFloat()

    /** The moon by day is washed to this share of its night opacity, and not drawn at all with less than [DAY_MOON_MIN_LIT] lit. */
    const val DAY_MOON = 0.5f
    const val DAY_MOON_MIN_LIT = 0.02
    /** The sun on the Deep look (a dark evening look) is drawn at this share of its opacity. */
    const val DEEP_SUN = 0.5f

    /**
     * The home screen's fixed text as tight rectangles (left, top, right, bottom in fractions of the view), measured on the
     * Vivid screenshot of 2026-12-07 (1920 x 1080, text pixels in px in the comments) with about 0.01 of the view as
     * padding. Where a value can grow, the side it grows to has an allowance: the clock for four wide digits, the date
     * for a long weekday and month, the network label leftward for "Ethernet", the temperature for three digits. The
     * kicker, the large app name and its subtitle change with the focus: [HomeActivity] passes their text's own bounds
     * (see [zoneDim]'s rects). The free sky between them stays free.
     */
    val HOME_TEXT_ZONES = floatArrayOf(
        0.040f, 0.099f, 0.320f, 0.248f, // clock digits, 98..489 x 118..256
        0.046f, 0.293f, 0.270f, 0.341f, // date line, 108..409 x 327..357
        0.765f, 0.086f, 0.858f, 0.121f, // network label with its icon, 1540..1627 x 104..120
        0.699f, 0.186f, 0.850f, 0.292f, // temperature with its icon, 1362..1592 x 212..304
        0.749f, 0.284f, 0.956f, 0.353f, // the two weather lines, 1458..1816 x 318..370
    )

    /** The most text rectangles in px [zoneDim] takes besides the fixed zones: the kicker, the large name, its subtitle. */
    const val MAX_TEXT_RECTS = 3

    /** Fully dimmed over text the sun's body is drawn at this share of its size. */
    const val SUN_TEXT_SCALE = 0.85f

    /** The sun's size factor for a text dim [dim] from [zoneDim] with its [floor]: 1 in free sky, [SUN_TEXT_SCALE] at the floor. */
    fun sunScale(dim: Float, floor: Float): Float {
        if (floor >= 1f) return 1f
        val depth = ((1f - dim) / (1f - floor)).coerceIn(0f, 1f)
        return 1f - (1f - SUN_TEXT_SCALE) * depth
    }

    /**
     * The share of its opacity the sun's body keeps for a text dim [dim] with its [floor]: 1 in free sky, 0 at the floor,
     * linear between. A yellow disc at a lowered opacity over a blue sky reads as a muddy olive disc, so over text the
     * body goes and the corona alone (in its warm colour, at the floor) remains: a soft warm glow without a disc.
     */
    fun sunBodyShare(dim: Float, floor: Float): Float =
        if (floor >= 1f) 1f else ((dim - floor) / (1f - floor)).coerceIn(0f, 1f)

    // ---- the land: two soft ridges the bodies rise from and set behind

    /**
     * The share the far and near ridge darken the sky's colour at the horizon line at their crest by day on Bright and
     * Vivid: light hazy blue hills (the owner rejected a heavy dark bottom third on 2026-12-07).
     */
    const val RIDGE_FAR_DAY = 0.12f
    const val RIDGE_NEAR_DAY = 0.22f
    /** The same on Deep by day (a dark evening look). */
    const val RIDGE_FAR_DEEP = 0.45f
    const val RIDGE_NEAR_DEEP = 0.60f
    /** The same at night, any look. */
    const val RIDGE_FAR_NIGHT = 0.60f
    const val RIDGE_NEAR_NIGHT = 0.72f
    /** The ambient screen (a low-light screensaver) keeps only this share of what the home screen's land keeps. */
    const val CALM_LAND = 0.55f
    /** Every ridge is filled with a vertical gradient from its crest colour down to this share darker at the view's foot. */
    const val LAND_FOOT = 0.10f

    /**
     * The ridges' outlines as fractions of the view: the left end's height, then for each gentle hill one cubic curve
     * (first control x, y, second control x, y, end x, y). Below the outline the land is filled down to the foot.
     * The far ridge's crest runs about 0.59 to 0.63 of the height, the near ridge's about 0.63 to 0.66.
     */
    val RIDGE_FAR = floatArrayOf(
        0.622f,
        0.10f, 0.600f, 0.20f, 0.640f, 0.33f, 0.612f,
        0.46f, 0.588f, 0.58f, 0.632f, 0.70f, 0.618f,
        0.82f, 0.604f, 0.92f, 0.596f, 1.00f, 0.612f,
    )
    val RIDGE_NEAR = floatArrayOf(
        0.652f,
        0.14f, 0.638f, 0.30f, 0.664f, 0.45f, 0.648f,
        0.60f, 0.632f, 0.76f, 0.662f, 0.88f, 0.646f,
        0.95f, 0.638f, 0.98f, 0.640f, 1.00f, 0.644f,
    )

    /** The highest any part of a ridge can reach (a curve stays inside its control points): stars are drawn only above it. */
    val RIDGE_TOP: Float = minOf(ridgeTop(RIDGE_FAR), ridgeTop(RIDGE_NEAR))

    /** Each ridge's highest point (fraction of the height): where its gradient starts at its crest colour. */
    val RIDGE_FAR_TOP: Float = ridgeTop(RIDGE_FAR)
    val RIDGE_NEAR_TOP: Float = ridgeTop(RIDGE_NEAR)

    private fun ridgeTop(r: FloatArray): Float {
        var top = r[0]
        var i = 2
        while (i < r.size) { top = minOf(top, r[i]); i += 2 }
        return top
    }

    /** The share a ridge ([near] or far) darkens the sky at the horizon by, at [night], on [look], on the [calm] ambient screen. */
    fun ridgeShare(night: Boolean, look: LookChoice, near: Boolean, calm: Boolean): Float {
        val s = when {
            night -> if (near) RIDGE_NEAR_NIGHT else RIDGE_FAR_NIGHT
            look.steps == null -> if (near) RIDGE_NEAR_DEEP else RIDGE_FAR_DEEP
            else -> if (near) RIDGE_NEAR_DAY else RIDGE_FAR_DAY
        }
        return if (calm) 1f - (1f - s) * CALM_LAND else s
    }

    /** The opaque colour [rgb] darkened by [share] (each channel times 1 - share). */
    fun darken(rgb: Int, share: Float): Int {
        val k = (1f - share).coerceIn(0f, 1f)
        fun ch(s: Int) = Math.round(((rgb shr s) and 0xFF) * k)
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    /** A ridge's colour at its crest (its lightest point): the sky's [horizon] colour darkened by [ridgeShare]. */
    fun ridgeColor(horizon: Int, night: Boolean, look: LookChoice, near: Boolean, calm: Boolean): Int =
        darken(horizon, ridgeShare(night, look, near, calm))

    /** A ridge's colour at the view's foot for its [crest] colour from [ridgeColor]: [LAND_FOOT] darker. */
    fun ridgeFoot(crest: Int): Int = darken(crest, LAND_FOOT)

    /** The colour of a vertical gradient of [colors] at [stops] at [pos] (0 top, 1 foot), as a linear gradient draws it. */
    fun colorAt(colors: IntArray, stops: FloatArray, pos: Float): Int {
        if (pos <= stops.first()) return colors.first()
        for (i in 1 until stops.size) if (pos <= stops[i]) {
            val t = (pos - stops[i - 1]) / (stops[i] - stops[i - 1])
            return lerpArgb(colors[i - 1], colors[i], t)
        }
        return colors.last()
    }

    /** Channel by channel from [a] (t 0) to [b] (t 1), alpha included. */
    fun lerpArgb(a: Int, b: Int, t: Float): Int {
        var out = 0
        for (shift in intArrayOf(24, 16, 8, 0)) {
            val x = (a ushr shift) and 0xFF
            val y = (b ushr shift) and 0xFF
            out = out or (Math.round(x + (y - x) * t.coerceIn(0f, 1f)) shl shift)
        }
        return out
    }

    // ---- the sun: a wide haze, a corona and a body with a soft edge

    /** The sun's radius as a share of the view's smaller side. */
    const val SUN_SIZE = 0.038f
    /** Under this height the sun warms from white towards orange-gold (fully at the horizon). */
    const val WARM_HEIGHT = 0.4

    /** How warm the sun is at [height]: 1 on the horizon, 0 from [WARM_HEIGHT] up. */
    fun sunWarmth(height: Double): Float = (1.0 - (height / WARM_HEIGHT).coerceIn(0.0, 1.0)).toFloat()

    /** The haze reaches this share of the view's width; its whitest point is [HAZE_PEAK], too weak to count for the text zones. */
    const val HAZE_REACH = 0.34f
    const val HAZE_PEAK = 0.12f
    val HAZE_STOPS = floatArrayOf(0f, 0.45f, 1f)
    private val HAZE_HIGH = intArrayOf(0xFFDC82, 0xFFC364, 0xFFA03C)
    private val HAZE_LOW = intArrayOf(0xFF7D32, 0xFF6428, 0xFFA03C)
    private val HAZE_ALPHA = floatArrayOf(HAZE_PEAK, HAZE_PEAK / 3f, 0f)

    /** The corona reaches [CORONA_REACH] sun radii, at [CORONA_PEAK] from the centre to 0.7 radii, then falls to nothing. */
    const val CORONA_REACH = 3.4f
    const val CORONA_PEAK = 0.55f
    val CORONA_STOPS = floatArrayOf(0f, 0.7f / 3.4f, (0.7f + 2.7f * 0.5f) / 3.4f, 1f)
    private val CORONA_HIGH = intArrayOf(0xFFF5C8, 0xFFF5C8, 0xFFD778, 0xFFB450)
    private val CORONA_LOW = intArrayOf(0xFFA550, 0xFFA550, 0xFF782D, 0xFFB450)
    private val CORONA_ALPHA = floatArrayOf(CORONA_PEAK, CORONA_PEAK, 0.18f, 0f)

    /** The body is drawn to [BODY_REACH] sun radii: core, edge at 0.82, rim at 1, and a soft fall to nothing past it. */
    const val BODY_REACH = 1.15f
    const val BODY_PEAK = 0.92f
    val BODY_STOPS = floatArrayOf(0f, 0.82f / 1.15f, 1f / 1.15f, 1f)
    private val BODY_HIGH = intArrayOf(0xFFFDF0, 0xFFE082, 0xFFD76E, 0xFFD76E)
    private val BODY_LOW = intArrayOf(0xFFBE6E, 0xF96922, 0xF55F1E, 0xF55F1E)
    private val BODY_ALPHA = floatArrayOf(BODY_PEAK, BODY_PEAK, BODY_PEAK * 0.85f, 0f)

    private fun layer(high: IntArray, low: IntArray, alpha: FloatArray, warmth: Float): IntArray =
        IntArray(alpha.size) { (Math.round(alpha[it] * 255) shl 24) or (lerpArgb(high[it], low[it], warmth) and 0x00FFFFFF) }

    /** The haze's colours at [HAZE_STOPS] for a [warmth] from [sunWarmth]. */
    fun hazeColors(warmth: Float): IntArray = layer(HAZE_HIGH, HAZE_LOW, HAZE_ALPHA, warmth)

    /** The corona's colours at [CORONA_STOPS] for a [warmth]. */
    fun coronaColors(warmth: Float): IntArray = layer(CORONA_HIGH, CORONA_LOW, CORONA_ALPHA, warmth)

    /** The body's colours at [BODY_STOPS] for a [warmth]. */
    fun bodyColors(warmth: Float): IntArray = layer(BODY_HIGH, BODY_LOW, BODY_ALPHA, warmth)

    // ---- the moon: a halo, the earthshine, the lit part shaded with a few soft maria

    /** The moon's radius as a share of the view's smaller side. */
    const val MOON_SIZE = 0.032f
    /** The halo's colour; it reaches [haloReach] moon radii at the opacity [haloPeak], both growing with the lit fraction. */
    const val HALO_RGB = 0xCBE0FF
    fun haloReach(lit: Double): Float = (2.2 + 2.0 * lit.coerceIn(0.0, 1.0)).toFloat()
    fun haloPeak(lit: Double): Float = (0.12 + 0.18 * lit.coerceIn(0.0, 1.0)).toFloat()

    /** The halo's stops for [lit]: its peak from the centre to 0.8 radii (under the disc), then falling to nothing. */
    fun haloStops(lit: Double): FloatArray = floatArrayOf(0f, 0.8f / haloReach(lit), 1f)

    /** The halo's colours at [haloStops]. */
    fun haloColors(lit: Double): IntArray {
        val a = Math.round(haloPeak(lit) * 255) shl 24
        return intArrayOf(a or HALO_RGB, a or HALO_RGB, HALO_RGB)
    }

    /** The unlit side by night: a faint grey-blue disc (earthshine). By day there is none. */
    const val EARTHSHINE = 0x2994A3B8

    /**
     * The lit part: silver-ivory, brightest towards the upper left. Its gradient is centred [LIT_SHIFT] moon radii up and
     * left of the moon's centre and reaches [LIT_REACH] radii (to the far edge), at [LIT_STOPS] the colours [litColors].
     */
    const val LIT_PEAK = 0.93f
    const val LIT_SHIFT = 0.25f
    const val LIT_REACH = 1.36f
    val LIT_STOPS = floatArrayOf(0f, 0.7f, 1f)
    private val LIT_RGB = intArrayOf(0xF8FAFC, 0xE2E8F0, 0xCBD5E1)
    fun litColors(): IntArray = IntArray(LIT_RGB.size) { (Math.round(LIT_PEAK * 255) shl 24) or LIT_RGB[it] }

    /** The maria: soft dark patches on the lit part (centre x, y and radius in moon radii, y downwards), clipped to it. */
    val MARIA = floatArrayOf(
        -0.32f, -0.22f, 0.30f,
        0.08f, -0.38f, 0.24f,
        0.22f, 0.12f, 0.32f,
        -0.18f, 0.36f, 0.22f,
        0.50f, -0.08f, 0.16f,
    )
    const val MARE_RGB = 0x7F8BA0
    const val MARE_PEAK = 0.24f
    val MARE_STOPS = floatArrayOf(0f, 0.55f, 1f)
    fun mareColors(): IntArray {
        val a = Math.round(MARE_PEAK * 255)
        return intArrayOf((a shl 24) or MARE_RGB, (Math.round(a * 0.6f) shl 24) or MARE_RGB, MARE_RGB)
    }

    /** Over text the lit part with the fullest halo at most [PEAK_CAP] (the maria only darken; the earthshine is not drawn there). */
    val MOON_FLOOR: Float = textFloor(LIT_PEAK, haloPeak(1.0))

    /**
     * Whether the moon's dark disc is drawn: only at [night] and only in free sky (text [dim] from [zoneDim] at 1). Dimmed
     * over text only the lit part and the glow remain, so a dimmed full moon is a pale disc with its glow, never a grey ball.
     */
    fun moonDarkDisc(night: Boolean, dim: Float): Boolean = night && dim >= 1f

    /** Whether the maria are drawn: only in free sky (text [dim] at 1); a dimmed moon is its plain lit part with the halo. */
    fun mariaShown(dim: Float): Boolean = dim >= 1f

    /**
     * The least factor for a body whose layers have the peak opacities [alphas] (laid over each other): at that factor
     * their sum, an upper bound of the composite, is [PEAK_CAP], so white text over it keeps 3:1 as under the clouds.
     */
    fun textFloor(vararg alphas: Float): Float {
        val sum = alphas.sum()
        return if (sum <= PEAK_CAP) 1f else PEAK_CAP / sum
    }

    private val NO_RECTS = FloatArray(0)

    /**
     * The dim factor for a body centred at ([cx], [cy]) px on a [w] x [h] view whose padded disc reaches [reach] px
     * ([DIM_REACH] radii): [floor] where it overlaps one of [zones] (fractions, from [HOME_TEXT_ZONES]) or one of the first
     * [rectCount] text rectangles in [rects] (px in the view: left, top, right, bottom), 1 once it is [ease] px clear of
     * them all, linear between.
     */
    fun zoneDim(
        cx: Float, cy: Float, reach: Float, ease: Float, w: Float, h: Float, zones: FloatArray, floor: Float,
        rects: FloatArray = NO_RECTS, rectCount: Int = 0,
    ): Float {
        var k = 1f
        var i = 0
        while (i + 3 < zones.size) {
            k = minOf(k, rectDim(cx, cy, reach, ease, zones[i] * w, zones[i + 1] * h, zones[i + 2] * w, zones[i + 3] * h, floor))
            i += 4
        }
        for (j in 0 until minOf(rectCount, rects.size / 4)) {
            val o = j * 4
            k = minOf(k, rectDim(cx, cy, reach, ease, rects[o], rects[o + 1], rects[o + 2], rects[o + 3], floor))
        }
        return k
    }

    private fun rectDim(cx: Float, cy: Float, reach: Float, ease: Float, l: Float, t: Float, r: Float, b: Float, floor: Float): Float {
        val dx = maxOf(l - cx, 0f, cx - r)
        val dy = maxOf(t - cy, 0f, cy - b)
        val gap = Math.sqrt((dx * dx + dy * dy).toDouble()).toFloat() - reach
        return when {
            gap <= 0f -> floor
            gap >= ease -> 1f
            else -> floor + (1f - floor) * gap / ease
        }
    }

    /**
     * The sun and the moon at [utcMs] (local [minuteOfDay]; moon [phase]) from the stored place [lat], [lon], or from
     * the clock alone when no place is stored.
     */
    fun bodies(utcMs: Long, minuteOfDay: Int, phase: Double, lat: Double?, lon: Double?): Pair<SkyBodies.Body?, SkyBodies.Body?> =
        if (lat == null || lon == null) Pair(SkyBodies.sunByClock(minuteOfDay), SkyBodies.moonByClock(minuteOfDay, phase))
        else Pair(SkyBodies.sun(utcMs, lat, lon), SkyBodies.moon(utcMs, lat, lon))

    /**
     * A preview time `yyyy-MM-dd'T'HH:mm` (local in [tz]) as milliseconds since the epoch; null when [s] is null, empty or
     * not exactly that form. A preview aid for development only: it changes nothing stored.
     */
    fun previewTime(s: String?, tz: java.util.TimeZone): Long? {
        if (s.isNullOrBlank()) return null
        val t = s.trim()
        if (!Regex("""\d{4}-\d{2}-\d{2}T\d{2}:\d{2}""").matches(t)) return null
        val f = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm", java.util.Locale.ROOT)
        f.timeZone = tz
        f.isLenient = false
        return try { f.parse(t)?.time } catch (_: java.text.ParseException) { null }
    }
}
