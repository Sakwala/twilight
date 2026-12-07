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

    /** The arc in fractions of the view: x from [ARC_LEFT] at rising across [ARC_SPAN]; y from [ARC_BASE] down by [ARC_RISE] at the top. */
    const val ARC_LEFT = 0.06f
    const val ARC_SPAN = 0.88f
    const val ARC_BASE = 0.60f
    const val ARC_RISE = 0.50f
    /** Below this height a body fades toward the horizon, so rising and setting are soft. */
    const val HORIZON_FADE = 0.25

    /** The body's centre across the view (fraction of the width) for a [progress] 0 rising .. 1 setting. */
    fun arcX(progress: Double): Float = (ARC_LEFT + ARC_SPAN * progress).toFloat()

    /** The body's centre down the view (fraction of the height) for a [height] 0 horizon .. 1 top. */
    fun arcY(height: Double): Float = (ARC_BASE - ARC_RISE * height).toFloat()

    /** The opacity factor near the horizon: 0 on it, 1 from [HORIZON_FADE] up. */
    fun horizonFade(height: Double): Float = (height / HORIZON_FADE).coerceIn(0.0, 1.0).toFloat()

    /** The moon by day is pale: this share of its night opacity, and not drawn at all with less than [DAY_MOON_MIN_LIT] lit. */
    const val DAY_MOON = 0.45f
    const val DAY_MOON_MIN_LIT = 0.02
    /** The sun on the Deep look (a dark evening look) is drawn at this share of its opacity. */
    const val DEEP_SUN = 0.5f

    /**
     * The home screen's text as tight rectangles (left, top, right, bottom in fractions of the view), measured on the
     * Vivid screenshot of 2026-12-07 (1920 x 1080, text pixels in px in the comments) with about 0.01 of the view as
     * padding. Where a value can grow, the side it grows to has an allowance: the clock for four wide digits, the date
     * for a long weekday and month, the network label leftward for "Ethernet", the temperature for three digits, and the
     * large app name to 0.45 of the width. The free sky between them stays free.
     */
    val HOME_TEXT_ZONES = floatArrayOf(
        0.040f, 0.099f, 0.320f, 0.248f, // clock digits, 98..489 x 118..256
        0.046f, 0.293f, 0.270f, 0.341f, // date line, 108..409 x 327..357
        0.765f, 0.086f, 0.858f, 0.121f, // network label with its icon, 1540..1627 x 104..120
        0.699f, 0.186f, 0.850f, 0.292f, // temperature with its icon, 1362..1592 x 212..304
        0.749f, 0.284f, 0.956f, 0.353f, // the two weather lines, 1458..1816 x 318..370
        0.042f, 0.375f, 0.096f, 0.409f, // "APPS", 99..164 x 416..431
        0.042f, 0.437f, 0.450f, 0.557f, // the large app name, 99..496 x 483..591; fixed width allowance to 0.45
    )

    /**
     * The sun is one soft radial body, [SUN_REACH] sun radii across from its centre: at each of [SUN_STOPS] (fractions of
     * that reach) the share [SUN_SHARES] of its core opacity. A bright core to about 0.9 radii falls off smoothly to
     * nothing, with no step anywhere, so a lower strength is a soft warm glow rather than a flat disc.
     */
    const val SUN_REACH = 5f
    val SUN_STOPS = floatArrayOf(0f, 0.10f, 0.18f, 0.26f, 0.40f, 0.60f, 1f)
    val SUN_SHARES = floatArrayOf(1f, 0.95f, 0.70f, 0.35f, 0.13f, 0.045f, 0f)
    /** Fully dimmed over text the sun is drawn at this share of its size. */
    const val SUN_TEXT_SCALE = 0.85f

    /** The sun's colour (rgb) at a [fade] from [horizonFade]: [high] in open sky, turning to [low] (a soft orange) at the horizon. */
    fun sunTint(high: Int, low: Int, fade: Float): Int {
        val f = fade.coerceIn(0f, 1f)
        var rgb = 0
        for (shift in intArrayOf(16, 8, 0)) {
            val a = (high shr shift) and 0xFF
            val b = (low shr shift) and 0xFF
            rgb = rgb or (Math.round(b + (a - b) * f) shl shift)
        }
        return rgb
    }

    /** The colours at [SUN_STOPS] for a sun of colour [rgb] and core opacity [coreAlpha] (0..255): one hue, only the alpha falls. */
    fun sunColors(rgb: Int, coreAlpha: Int): IntArray =
        IntArray(SUN_SHARES.size) { (Math.round(coreAlpha * SUN_SHARES[it]) shl 24) or (rgb and 0x00FFFFFF) }

    /** The sun's size factor for a text dim [dim] from [zoneDim] with its [floor]: 1 in free sky, [SUN_TEXT_SCALE] at the floor. */
    fun sunScale(dim: Float, floor: Float): Float {
        if (floor >= 1f) return 1f
        val depth = ((1f - dim) / (1f - floor)).coerceIn(0f, 1f)
        return 1f - (1f - SUN_TEXT_SCALE) * depth
    }

    /**
     * Whether the moon's dark disc is drawn: only at [night] and only in free sky (text [dim] from [zoneDim] at 1). Dimmed
     * over text only the lit part and the glow remain, so a dimmed full moon is a pale disc with its glow, never a grey ball.
     */
    fun moonDarkDisc(night: Boolean, dim: Float): Boolean = night && dim >= 1f

    /**
     * The least factor for a body whose layers have the peak opacities [alphas] (laid over each other): at that factor
     * their sum, an upper bound of the composite, is [PEAK_CAP], so white text over it keeps 3:1 as under the clouds.
     */
    fun textFloor(vararg alphas: Float): Float {
        val sum = alphas.sum()
        return if (sum <= PEAK_CAP) 1f else PEAK_CAP / sum
    }

    /**
     * The dim factor for a body centred at ([cx], [cy]) px on a [w] x [h] view whose disc or inner halo reaches [reach] px:
     * [floor] where it overlaps one of [zones] (from [HOME_TEXT_ZONES]), 1 once it is [ease] px clear of them all, linear between.
     */
    fun zoneDim(cx: Float, cy: Float, reach: Float, ease: Float, w: Float, h: Float, zones: FloatArray, floor: Float): Float {
        var k = 1f
        var i = 0
        while (i + 3 < zones.size) {
            val dx = maxOf(zones[i] * w - cx, 0f, cx - zones[i + 2] * w)
            val dy = maxOf(zones[i + 1] * h - cy, 0f, cy - zones[i + 3] * h)
            val gap = Math.sqrt((dx * dx + dy * dy).toDouble()).toFloat() - reach
            val z = when {
                gap <= 0f -> floor
                gap >= ease -> 1f
                else -> floor + (1f - floor) * gap / ease
            }
            k = minOf(k, z)
            i += 4
        }
        return k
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
