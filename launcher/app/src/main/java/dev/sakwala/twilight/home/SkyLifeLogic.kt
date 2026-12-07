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
     * behind the ridges) up by [ARC_RISE] along one plain sine, so the top, in the middle, is at 0.63 - 0.465 = 0.165 of
     * the height. Rising at x 0.20 and setting at x 0.80, so it climbs between the clock and the weather: the clock and the
     * date end at about x 0.29 and y 0.33, the weather begins at about x 0.70 and ends at y 0.345, and the arc is at y 0.41
     * where it passes x 0.30 and x 0.70, below both blocks. In the middle it passes behind the top text; that is intended
     * (the sun and the moon are never dimmed, the text carries its own shadow).
     */
    const val ARC_LEFT = 0.20f
    const val ARC_SPAN = 0.60f
    const val ARC_BASE = 0.63f
    const val ARC_RISE = 0.465f

    /** Below this height a body eases in, so nothing pops at the exact rising minute; above it the land alone hides it. */
    const val RISE_EASE = 0.04

    /** The body's centre across the view (fraction of the width) for a [progress] 0 rising .. 1 setting. */
    fun arcX(progress: Double): Float = (ARC_LEFT + ARC_SPAN * progress).toFloat()

    /**
     * The body's centre down the view (fraction of the height) for a [progress] 0 rising .. 1 setting, with the ground
     * moved down by [shift] ([groundShift]): the horizon line moves with it, the arc's top stays at 0.165 (the rise grows
     * or shrinks by the same amount).
     */
    fun arcY(progress: Double, shift: Float = 0f): Float =
        (ARC_BASE + shift - (ARC_RISE + shift) * Math.sin(Math.PI * progress)).toFloat()

    // ---- the golden hour: a warm band along the whole horizon, brightest under the sun (Auto only)

    /** The band's height as a fraction of the view's, centred on the horizon line [ARC_BASE]; it spans the full width. */
    const val BAND_HEIGHT = 0.28f
    /** The band's strength at the far side of the view from the sun, as a share of its strength under the sun. */
    const val BAND_FAR = 0.45f
    /** Orange at the horizon line (alpha 0.45), soft gold above (alpha 0.22 at 0.45 of the half-height), clear at the edge. */
    const val GLOW_ORANGE = 0x73FF8A3D
    const val GLOW_GOLD = 0x38FFD27A
    const val GLOW_CLEAR = 0x00FFD27A
    val GLOW_STOPS = floatArrayOf(0f, 0.45f, 1f)

    fun glowColors(): IntArray = intArrayOf(GLOW_ORANGE, GLOW_GOLD, GLOW_CLEAR)

    /**
     * The band's colours from its top (clear) down through gold to orange on the horizon line (the middle) and clear again
     * at its foot, at [BAND_STOPS]: [glowColors] mirrored about the line.
     */
    fun bandColors(): IntArray = intArrayOf(GLOW_CLEAR, GLOW_GOLD, GLOW_ORANGE, GLOW_CLEAR)
    val BAND_STOPS = floatArrayOf(0f, 0.5f * (1f - GLOW_STOPS[1]), 0.5f, 1f)

    /**
     * The band's strength across the view for the sun at [sunX] (fraction of the width): at the left edge, under the sun and
     * at the right edge. Full under the sun, falling linearly with distance to [BAND_FAR] at the farther edge.
     */
    fun bandMask(sunX: Float): FloatArray {
        val x = sunX.coerceIn(0f, 1f)
        val far = maxOf(x, 1f - x)
        return floatArrayOf(1f - (1f - BAND_FAR) * x / far, 1f, 1f - (1f - BAND_FAR) * (1f - x) / far)
    }

    /** The glow's strength for the sun's [altitude] (degrees): 0 at -6, rising to 1 at 0, full to +4, back to 0 at +12. */
    fun glowStrength(altitude: Double): Float = when {
        altitude <= -6.0 || altitude >= 12.0 -> 0f
        altitude < 0.0 -> ((altitude + 6.0) / 6.0).toFloat()
        altitude <= 4.0 -> 1f
        else -> ((12.0 - altitude) / 8.0).toFloat()
    }

    /** The glow's strength on [look]: Vivid in full, Bright three quarters, Deep half. */
    fun glowLook(look: LookChoice): Float = when (look) {
        LookChoice.VIVID -> 1f
        LookChoice.BRIGHT -> 0.75f
        LookChoice.DEEP -> 0.5f
    }

    /** The band's colour [r] of its half-height above the horizon line (0 on the line, 1 its top), under the sun, at strength [k], as drawn with alpha k. */
    fun glowAt(r: Float, k: Float): Int {
        val c = colorAt(glowColors(), GLOW_STOPS, r.coerceIn(0f, 1f))
        return (Math.round((c ushr 24) * k.coerceIn(0f, 1f)) shl 24) or (c and 0x00FFFFFF)
    }

    /** The glow's centre across the view: the sun's place on the arc while up, else where it rises ([morning]) or sets. */
    fun glowX(progress: Double?, morning: Boolean): Float = arcX(progress ?: if (morning) 0.0 else 1.0)

    /** The opacity factor at rising and setting: 0 on the horizon, 1 from [RISE_EASE] up. */
    fun riseEase(height: Double): Float = (height / RISE_EASE).coerceIn(0.0, 1.0).toFloat()

    /** The moon by day is washed to this share of its night opacity, and not drawn at all with less than [DAY_MOON_MIN_LIT] lit. */
    const val DAY_MOON = 0.5f
    const val DAY_MOON_MIN_LIT = 0.02
    /** The sun on the Deep look (a dark evening look) is drawn at this share of its opacity. */
    const val DEEP_SUN = 0.5f

    // ---- the land: two soft ridges the bodies rise from and set behind

    /**
     * The share the far and near ridge's crest colour moves from the sky's colour at the horizon line towards [LAND_NAVY]
     * by day (any look): a dark navy ground at every hour, the far ridge a little lighter than the near one.
     */
    const val RIDGE_FAR_DAY = 0.78f
    const val RIDGE_NEAR_DAY = 0.94f
    /** The same at night, any look. */
    const val RIDGE_FAR_NIGHT = 0.86f
    const val RIDGE_NEAR_NIGHT = 0.96f
    /** The dark navy the ground is blended towards. */
    const val LAND_NAVY = 0xFF070C1A.toInt()
    /** The ambient screen (a low-light screensaver) keeps only this share of what the home screen's land keeps. */
    const val CALM_LAND = 0.55f
    /** Every ridge is filled with a vertical gradient from its crest colour down to this share darker at the view's foot. */
    const val LAND_FOOT = 0.10f

    /**
     * The ridges' outlines as fractions of the view: the left end's height, then for each gentle hill one cubic curve
     * (first control x, y, second control x, y, end x, y). Below the outline the land is filled down to the foot.
     * The far ridge's crest runs about 0.588 to 0.632 of the height, the near ridge's about 0.632 to 0.664. These are the
     * places with no anchor; on the home screen every y moves by [groundShift] so the ground starts [GROUND_MARGIN] above
     * the focused tile on every screen (on the TV: far 0.548 to 0.592, near 0.592 to 0.624).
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

    // ---- the ground anchored to the tiles

    /** The near ridge's lowest crest point as placed above (fraction of the height): 0.664. */
    val RIDGE_NEAR_LOW: Float = ridgeLow(RIDGE_NEAR)

    /** The gap kept between the near ridge's lowest crest point and the top of a focused app tile, as a share of the height. */
    const val GROUND_MARGIN = 0.035f

    /** The ground moves by at most this much up ([GROUND_SHIFT_MIN]) or down ([GROUND_SHIFT_MAX]), as a share of the height. */
    const val GROUND_SHIFT_MIN = -0.08f
    const val GROUND_SHIFT_MAX = 0.12f

    /**
     * How far (fraction of the height, positive down) every ridge y and the horizon line [ARC_BASE] move so the near ridge's
     * lowest crest point sits [GROUND_MARGIN] above [anchorPx], the top of a focused app tile in the sky view's own pixels
     * on a view [heightPx] high: (anchor / height - margin) - [RIDGE_NEAR_LOW], within [GROUND_SHIFT_MIN] ..
     * [GROUND_SHIFT_MAX]. No anchor (the ambient screen, the first-run screen, an empty app row) or no height: 0, the
     * places above. On the TV, the chips shown, a focused tile's top is at 0.659 of the height: -0.04.
     */
    fun groundShift(anchorPx: Float?, heightPx: Float): Float {
        if (anchorPx == null || heightPx <= 0f) return 0f
        return (anchorPx / heightPx - GROUND_MARGIN - RIDGE_NEAR_LOW).coerceIn(GROUND_SHIFT_MIN, GROUND_SHIFT_MAX)
    }

    /** A ridge outline [r] (see [RIDGE_FAR]) with every y moved down by [shift]; x unchanged. Writes into [out] and returns it. */
    fun shiftRidge(r: FloatArray, shift: Float, out: FloatArray = FloatArray(r.size)): FloatArray {
        for (i in r.indices) out[i] = if (i % 2 == 0) r[i] + shift else r[i]
        return out
    }

    private fun ridgeLow(r: FloatArray): Float {
        var low = r[0]
        var i = 2
        while (i < r.size) { low = maxOf(low, r[i]); i += 2 }
        return low
    }

    /** The share a ridge ([near] or far) moves the sky's colour at the horizon towards [LAND_NAVY] by, at [night], on [look], on the [calm] ambient screen. */
    fun ridgeShare(night: Boolean, look: LookChoice, near: Boolean, calm: Boolean): Float {
        val s = when {
            night -> if (near) RIDGE_NEAR_NIGHT else RIDGE_FAR_NIGHT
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

    /** A ridge's colour at its crest (its lightest point): the sky's [horizon] colour blended towards [LAND_NAVY] by [ridgeShare]. */
    fun ridgeColor(horizon: Int, night: Boolean, look: LookChoice, near: Boolean, calm: Boolean): Int =
        lerpArgb(horizon or (0xFF shl 24), LAND_NAVY, ridgeShare(night, look, near, calm))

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

    // ---- the sun: a wide haze, a corona and a body with a crisp edge

    /** The sun's radius as a share of the view's smaller side. */
    const val SUN_SIZE = 0.044f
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

    /** The body is a disc of exactly one sun radius at [BODY_PEAK] opacity right up to the rim: core, edge at 0.82, rim at 1; no fall-off past it. */
    const val BODY_PEAK = 0.92f
    val BODY_STOPS = floatArrayOf(0f, 0.82f, 1f)
    private val BODY_HIGH = intArrayOf(0xFFFDF0, 0xFFE082, 0xFFD76E)
    private val BODY_LOW = intArrayOf(0xFFBE6E, 0xF96922, 0xF55F1E)
    private val BODY_ALPHA = floatArrayOf(BODY_PEAK, BODY_PEAK, BODY_PEAK)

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
    const val MOON_SIZE = 0.037f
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
