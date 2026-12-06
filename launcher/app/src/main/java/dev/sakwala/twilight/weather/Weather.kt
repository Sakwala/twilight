package dev.sakwala.twilight.weather

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.net.HttpURLConnection

/** What the sky is doing, reduced from the weather service's condition codes. */
enum class WeatherKind { CLEAR, PARTLY_CLOUDY, CLOUDY, FOG, DRIZZLE, RAIN, SNOW, THUNDER }

/** One reading for the home screen. [place] is the name of the town chosen in Twilight settings (or guessed on first start). */
data class WeatherNow(
    val tempC: Int,
    val kind: WeatherKind,
    val isNight: Boolean,
    val place: String,
    val fetchedAtMs: Long,
    /** Today's high and low, whole degrees C. */
    val highC: Int? = null,
    val lowC: Int? = null,
    /** Today's sunrise and sunset, minutes after local midnight. */
    val sunriseMin: Int? = null,
    val sunsetMin: Int? = null,
    /** Today's highest chance of rain, percent. */
    val rainPct: Int? = null,
    /** Cloud cover now, percent. */
    val cloudPct: Int? = null,
)

/**
 * The home screen's only view of weather. All three calls are made on the main thread.
 * [cached] never blocks and never touches the network. [refresh] may fetch on a background
 * thread and calls back on the main thread, at most once, with the newest reading (null when
 * there is none); after [close] it never calls back. A source is created in onStart and closed
 * in onStop.
 */
interface WeatherSource {
    fun cached(): WeatherNow?
    fun refresh(onResult: (WeatherNow?) -> Unit)
    fun close()
}

object Weather {
    fun source(context: Context): WeatherSource = OpenMeteoSource(context.applicationContext)

    /** The last stored reading for the saved town, however old (sunrise and sunset change little from day to day). Never touches the network. */
    fun lastStored(context: Context): WeatherNow? = PlaceStore.saved(context)?.let { WeatherStore(context).read(it.name) }
}

private class OpenMeteoSource(private val context: Context) : WeatherSource {
    private val store = WeatherStore(context)
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var closed = false
    private var thread: Thread? = null
    @Volatile private var conn: HttpURLConnection? = null

    override fun cached(): WeatherNow? = PlaceStore.saved(context)?.let { showable(store.read(it.name)) }

    private fun showable(w: WeatherNow?): WeatherNow? =
        w?.takeIf { WeatherLogic.isShowable(System.currentTimeMillis(), it.fetchedAtMs) }

    override fun refresh(onResult: (WeatherNow?) -> Unit) {
        if (closed || thread != null) return
        val saved = PlaceStore.saved(context)
        val stored = saved?.let { showable(store.read(it.name)) }
        if (stored != null && WeatherLogic.isFresh(System.currentTimeMillis(), stored.fetchedAtMs)) {
            onResult(stored)
            return
        }
        // No place and no yes to the first-run question: nothing to fetch, and nothing is sent.
        val mayDetect = PlaceLogic.mayDetect(saved != null, PlaceStore.detectAnswer(context))
        if (saved == null && !mayDetect) {
            onResult(null)
            return
        }
        val t = Thread {
            try {
                // No place chosen yet and the user said yes: guess it from the internet address and keep the guess.
                val place = saved ?: PlaceLogic.parseDetect(WeatherClient.fetch(PlaceLogic.DETECT_URL, { closed }) { conn = it })
                    ?.also { if (!closed) PlaceStore.save(context, it) }
                val p = if (place == null) null else
                    WeatherLogic.parse(WeatherClient.fetch(WeatherLogic.url(place.lat, place.lon), { closed }) { conn = it })
                val fresh = if (p == null || place == null || closed) null else
                    WeatherNow(p.tempC, p.kind, p.isNight, place.name, System.currentTimeMillis(), p.high, p.low, p.sunrise, p.sunset, p.rainPct, p.cloudPct)
                if (fresh != null) store.write(fresh)
                main.post { if (!closed) onResult(fresh ?: stored) }
            } catch (_: Throwable) {
                main.post { if (!closed) onResult(stored) }
            }
        }
        thread = t
        t.name = "weather"
        t.start()
    }

    override fun close() {
        closed = true
        conn?.disconnect()
        thread?.interrupt()
        main.removeCallbacksAndMessages(null)
    }
}
