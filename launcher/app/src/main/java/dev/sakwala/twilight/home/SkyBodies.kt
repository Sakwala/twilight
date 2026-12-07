package dev.sakwala.twilight.home

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure rules for where the sun and the moon stand in the sky ([SkyLifeView] draws them). No Android types.
 *
 * The screen position is not the azimuth: it is the body's progress across its own time above the horizon,
 * 0 at rising, 0.5 at its highest, 1 at setting, so both rise on the left and set on the right.
 */
object SkyBodies {
    /** A body on screen: [progress] 0 rising .. 1 setting, [height] sin(pi * progress), 0 on the horizon, 1 at the top. */
    data class Body(val progress: Double, val height: Double)

    /** Where a body is, all in degrees: [declination], local [hourAngle] in (-180, 180] (negative east of the meridian), [altitude]. */
    data class Place(val declination: Double, val hourAngle: Double, val altitude: Double)

    /** The sun's centre is on the horizon at this altitude (refraction plus the half disc), in degrees. */
    const val SUN_HORIZON = -0.833
    /** The moon's centre is on the horizon at this altitude (parallax less refraction and the half disc), in degrees. */
    const val MOON_HORIZON = 0.125

    private const val J2000_MS = 946_728_000_000L
    private const val DAY_MS = 86_400_000.0
    private const val RAD = PI / 180

    /** Days since 2000-01-01 12:00 UTC (J2000.0). */
    private fun days(utcMs: Long): Double = (utcMs - J2000_MS) / DAY_MS

    /** An angle in degrees brought into [0, 360). */
    private fun norm(deg: Double): Double { val d = deg % 360.0; return if (d < 0) d + 360.0 else d }

    /** An angle in degrees brought into (-180, 180]. */
    private fun signed(deg: Double): Double { val d = norm(deg); return if (d > 180.0) d - 360.0 else d }

    /** Greenwich mean sidereal time in degrees (IAU 1982 linear term; well under a second of time for this century). */
    private fun gmst(n: Double): Double = norm(280.46061837 + 360.98564736629 * n)

    /** Right ascension and declination (degrees) of the ecliptic point ([lambda], [beta]) for obliquity [eps]. */
    private fun equatorial(lambda: Double, beta: Double, eps: Double): Pair<Double, Double> {
        val l = lambda * RAD; val b = beta * RAD; val e = eps * RAD
        val ra = atan2(sin(l) * cos(e) - Math.tan(b) * sin(e), cos(l)) / RAD
        val dec = asin(sin(b) * cos(e) + cos(b) * sin(e) * sin(l)) / RAD
        return Pair(norm(ra), dec)
    }

    private fun place(ra: Double, dec: Double, n: Double, lat: Double, lon: Double): Place {
        val h = signed(gmst(n) + lon - ra)
        val alt = asin(sin(lat * RAD) * sin(dec * RAD) + cos(lat * RAD) * cos(dec * RAD) * cos(h * RAD)) / RAD
        return Place(dec, h, alt)
    }

    /**
     * The sun at [utcMs] seen from [lat], [lon] (degrees, east positive). The Astronomical Almanac's low-precision
     * sun (mean longitude, mean anomaly, two equation-of-centre terms): about 0.01 degree for 1950-2050.
     */
    fun sunPlace(utcMs: Long, lat: Double, lon: Double): Place {
        val n = days(utcMs)
        val l = norm(280.460 + 0.9856474 * n)
        val g = norm(357.528 + 0.9856003 * n) * RAD
        val lambda = l + 1.915 * sin(g) + 0.020 * sin(2 * g)
        val eps = 23.439 - 0.0000004 * n
        val (ra, dec) = equatorial(lambda, 0.0, eps)
        return place(ra, dec, n, lat, lon)
    }

    /**
     * The moon at [utcMs] seen from [lat], [lon]. The Astronomical Almanac's low-precision moon (mean longitude with
     * the six main periodic terms in longitude and four in latitude), geocentric: about 0.3 degree in longitude and
     * 0.2 in latitude, about 1 degree in altitude once the parallax (left out; [MOON_HORIZON] allows for it at the
     * horizon) is counted.
     */
    fun moonPlace(utcMs: Long, lat: Double, lon: Double): Place {
        val n = days(utcMs)
        val t = n / 36525.0
        fun s(a: Double, b: Double) = sin(norm(a + b * t) * RAD)
        val lambda = 218.32 + 481267.881 * t +
            6.29 * s(135.0, 477198.87) - 1.27 * s(259.3, -413335.36) + 0.66 * s(235.7, 890534.22) +
            0.21 * s(269.9, 954397.74) - 0.19 * s(357.5, 35999.05) - 0.11 * s(186.5, 966404.03)
        val beta = 5.13 * s(93.3, 483202.03) + 0.28 * s(228.2, 960400.87) -
            0.28 * s(318.3, 6003.18) - 0.17 * s(217.6, -407332.20)
        val eps = 23.439 - 0.0000004 * n
        val (ra, dec) = equatorial(norm(lambda), beta, eps)
        return place(ra, dec, n, lat, lon)
    }

    /**
     * The body at [p] on its arc for an observer at [lat], whose centre is on the horizon at altitude [h0]
     * (degrees). cos H0 = (sin h0 - sin lat sin dec) / (cos lat cos dec), which is -tan lat tan dec at h0 = 0;
     * progress = (H + H0) / (2 H0). A body that never rises is null; one that never sets takes the hour angle over
     * the full circle, so it still crosses once a day.
     */
    fun onArc(p: Place, lat: Double, h0: Double): Body? {
        val den = cos(lat * RAD) * cos(p.declination * RAD)
        val c = if (abs(den) < 1e-12) {
            if (p.altitude > h0) -2.0 else 2.0
        } else {
            (sin(h0 * RAD) - sin(lat * RAD) * sin(p.declination * RAD)) / den
        }
        if (c >= 1.0) return null
        if (c <= -1.0) return body((p.hourAngle + 180.0) / 360.0)
        val half = acos(c) / RAD
        if (abs(p.hourAngle) > half) return null
        return body((p.hourAngle + half) / (2 * half))
    }

    private fun body(progress: Double): Body {
        val q = progress.coerceIn(0.0, 1.0)
        return Body(q, sin(PI * q))
    }

    /** The sun on screen at [utcMs] from [lat], [lon]; null while it is down. */
    fun sun(utcMs: Long, lat: Double, lon: Double): Body? = onArc(sunPlace(utcMs, lat, lon), lat, SUN_HORIZON)

    /** The moon on screen at [utcMs] from [lat], [lon]; null while it is down. */
    fun moon(utcMs: Long, lat: Double, lon: Double): Body? = onArc(moonPlace(utcMs, lat, lon), lat, MOON_HORIZON)

    /** Minutes the moon's highest point falls later each day, and the length of its day (24 h 50 min). */
    const val LUNAR_DAY_MIN = 1490.0

    /** Without a place: the sun is up from 06:00 to 18:00 local, highest at 12:00. [minuteOfDay] is local. */
    fun sunByClock(minuteOfDay: Int): Body? {
        val m = ((minuteOfDay % 1440) + 1440) % 1440
        if (m < 360 || m > 1080) return null
        return body((m - 360) / 720.0)
    }

    /**
     * Without a place: the moon is highest [phase] (from [SkyLifeLogic.moonPhase]) times 24 h 50 min after noon, and up
     * for half a lunar day (12 h 25 min) around it. New moon is highest at 12:00, full moon near 00:25.
     */
    fun moonByClock(minuteOfDay: Int, phase: Double): Body? {
        val m = ((minuteOfDay % 1440) + 1440) % 1440
        val top = 720.0 + phase * LUNAR_DAY_MIN
        var d = (m - top) % 1440.0
        if (d < -720.0) d += 1440.0
        if (d >= 720.0) d -= 1440.0
        val half = LUNAR_DAY_MIN / 4
        if (abs(d) > half) return null
        return body((d + half) / (2 * half))
    }
}
