package dev.sakwala.twilight.ambient

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.service.dreams.DreamService
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import dev.sakwala.twilight.R
import dev.sakwala.twilight.home.DesignContext
import dev.sakwala.twilight.home.SkyChoice
import dev.sakwala.twilight.home.SkyDrawable
import dev.sakwala.twilight.home.SkyLifeLogic
import dev.sakwala.twilight.home.SkyLifeView
import dev.sakwala.twilight.home.SkyLogic
import dev.sakwala.twilight.home.SkyPrefs
import dev.sakwala.twilight.home.SkyText
import dev.sakwala.twilight.media.NowPlaying
import dev.sakwala.twilight.media.NowPlayingState
import dev.sakwala.twilight.weather.PlaceStore
import dev.sakwala.twilight.weather.TodayLine
import dev.sakwala.twilight.weather.Weather
import dev.sakwala.twilight.weather.WeatherKind
import dev.sakwala.twilight.weather.WeatherLogic
import dev.sakwala.twilight.weather.WeatherNow
import dev.sakwala.twilight.weather.WeatherSource
import java.util.Calendar

/**
 * Twilight's ambient screen (screensaver): the home screen's sky and living layer and, small in the bottom right
 * corner, the clock, the date, the weather and, while something plays, its cover, title and artist. The block
 * drifts a short step every minute against image retention. Not interactive: any key
 * ends it. Cheaper than the home screen: the living layer is calm (no rain, at most 10 frames a second) and
 * everything else changes only on the system's minute tick. Everything is released in [onDreamingStopped].
 *
 * With "Ambient photos" On and READ_MEDIA_IMAGES (READ_EXTERNAL_STORAGE before Android 13) granted, the family's pictures are shown one at a time over the
 * sky, a new one each minute ([AmbientPhotos]); only one decoded picture is held (the one before is recycled
 * shortly after the new one is shown), and while a picture covers the sky the living layer is hidden and still.
 */
class AmbientDream : DreamService() {
    private var root: View? = null
    private var block: View? = null
    private var clock: TextView? = null
    private var date: TextView? = null
    private var weatherLine: TextView? = null
    private var todayLine: TextView? = null
    private var photoView: ImageView? = null
    private var media: View? = null
    private var mediaCover: ImageView? = null
    private var mediaTitle: TextView? = null
    private var mediaArtist: TextView? = null
    private var nowPlaying: NowPlaying? = null
    private var photos: AmbientPhotos? = null
    private var picture: Bitmap? = null
    private var oldPicture: Bitmap? = null
    private var sky: SkyDrawable? = null
    private var life: SkyLifeView? = null
    private var weather: WeatherSource? = null
    private var shownWeather: WeatherNow? = null
    private var dreaming = false
    private var ticking = false

    private val tickReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (dreaming) onMinute()
        }
    }

    /** Recycles the picture shown before, once the new one has been drawn in its place. */
    private val recycleOld = Runnable {
        oldPicture?.recycle()
        oldPicture = null
    }

    /** The block was laid out (first time or new text size): put it where this minute wants it. */
    private val relayout = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> place() }

    /**
     * The dream's own context draws on the 1280 x 720 dp design canvas ([DesignContext]): every resource read
     * here (drift, cover size) and every view built from `this` (the sky) is in canvas dp. The window is not
     * enough: from Android 11 the system hosts a dream's window in its DreamActivity, whose context keeps the
     * device density, so [onAttachedToWindow] inflates the layout itself with this context.
     */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(DesignContext.wrap(newBase))
    }

    @SuppressLint("InflateParams") // the dream window's content: no parent exists to inflate into
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = true
        // Not setContentView(layout id): that inflates with the window's context, the system DreamActivity's
        // from Android 11, at the device density. Inflated here, the views take the canvas context on every version.
        setContentView(LayoutInflater.from(this).inflate(R.layout.ambient_dream, null))
        val r = findViewById<View>(R.id.ambient_root)
        val s = SkyDrawable(this)
        val l = findViewById<SkyLifeView>(R.id.ambient_life)
        l.calm = true
        l.setNightStars(s.nightStars())
        s.nightStarsElsewhere = true
        r.background = s
        root = r
        sky = s
        life = l
        block = findViewById(R.id.ambient_block)
        clock = findViewById(R.id.ambient_clock)
        date = findViewById(R.id.ambient_date)
        weatherLine = findViewById(R.id.ambient_weather)
        todayLine = findViewById(R.id.ambient_today)
        photoView = findViewById(R.id.ambient_photo)
        media = findViewById(R.id.ambient_media)
        mediaCover = findViewById(R.id.ambient_media_cover)
        mediaTitle = findViewById(R.id.ambient_media_title)
        mediaArtist = findViewById(R.id.ambient_media_artist)
        block?.addOnLayoutChangeListener(relayout)
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        dreaming = true
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        registerReceiver(tickReceiver, filter)
        ticking = true
        life?.start()
        startWeather()
        nowPlaying = NowPlaying(this, resources.getDimensionPixelSize(R.dimen.ambient_cover)) { if (dreaming) showMedia(it) }.also { it.start() }
        if (SkyPrefs(this).ambientPhotos() && AmbientPhotos.allowed(this)) photos = AmbientPhotos(this) { showPicture(it) }
        onMinute()
    }

    override fun onDreamingStopped() {
        stopAll()
        super.onDreamingStopped()
    }

    override fun onDetachedFromWindow() {
        stopAll()
        block?.removeOnLayoutChangeListener(relayout)
        photoView = null
        media = null
        mediaCover = null
        mediaTitle = null
        mediaArtist = null
        // The window is gone: nothing can draw the pictures any more.
        picture?.recycle()
        picture = null
        oldPicture?.recycle()
        oldPicture = null
        root?.background = null
        root = null
        sky = null
        life = null
        block = null
        super.onDetachedFromWindow()
    }

    private fun stopAll() {
        dreaming = false
        if (ticking) {
            ticking = false
            try { unregisterReceiver(tickReceiver) } catch (_: IllegalArgumentException) {}
        }
        weather?.close()
        weather = null
        life?.stop()
        nowPlaying?.stop()
        nowPlaying = null
        mediaCover?.setImageDrawable(null)
        media?.visibility = View.GONE
        photos?.close()
        photos = null
        // Stop drawing the picture; its memory is recycled once the window is detached.
        photoView?.let {
            it.removeCallbacks(recycleOld)
            it.setImageDrawable(null)
            it.visibility = View.GONE
        }
    }

    /** Every minute: the time, the sky for it, the today line and a new place for the block. */
    private fun onMinute() {
        val cal = Calendar.getInstance()
        clock?.text = DateFormat.format(getString(R.string.clock_format_24), cal)
        date?.text = DateFormat.format(getString(R.string.date_format), cal)
        applySky(cal)
        showToday(cal)
        place()
        photos?.advance()
    }

    /** A newly decoded picture: shown fitted over the sky, the text on a soft dark panel, the previous picture recycled. */
    private fun showPicture(bmp: Bitmap) {
        val v = photoView
        if (!dreaming || v == null) {
            bmp.recycle()
            return
        }
        v.removeCallbacks(recycleOld)
        oldPicture?.recycle()
        oldPicture = picture
        picture = bmp
        v.setImageBitmap(bmp)
        v.visibility = View.VISIBLE
        block?.setBackgroundResource(R.drawable.ambient_scrim)
        // The sky behind a picture is mostly covered: no frames spent on clouds and stars.
        life?.visibility = View.INVISIBLE
        if (oldPicture != null) v.postDelayed(recycleOld, RECYCLE_DELAY_MS)
    }

    private companion object {
        /** Long enough for the new picture to have been drawn in place of the old one. */
        const val RECYCLE_DELAY_MS = 1000L
    }

    /** Same rule as the home screen: the saved choice, Auto following the sun of the last stored reading. */
    private fun applySky(cal: Calendar) {
        val s = sky ?: return
        val prefs = SkyPrefs(this)
        val minute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val stored = Weather.lastStored(this)
        s.look = prefs.look()
        life?.look = s.look
        SkyText.apply(resources, s.look, listOf(clock, weatherLine, mediaTitle), listOf(date, todayLine, mediaArtist))
        val nowMs = System.currentTimeMillis()
        val fresh = stored?.takeIf { WeatherLogic.isShowable(nowMs, it.fetchedAtMs) }
        val atMs = cal.timeInMillis
        val phase = SkyLifeLogic.moonPhase(atMs)
        val place = PlaceStore.saved(this)
        val (sun, moon) = SkyLifeLogic.bodies(atMs, minute, phase, place?.lat, place?.lon)
        val choice = prefs.get()
        val sunState = SkyLogic.sunState(atMs, minute, place?.lat, place?.lon)
        s.mix = SkyLogic.mixFor(choice, sunState)
        life?.set(s.mix, sunState.takeIf { choice == SkyChoice.AUTO }, fresh?.kind, fresh?.cloudPct, phase, sun, moon, prefs.motion())
    }

    /** Shifts the block, anchored in the bottom right corner, to this minute's place in its small drift box (translation only: no new layout pass). */
    private fun place() {
        val b = block ?: return
        val o = AmbientLogic.offset(
            System.currentTimeMillis() / 60_000L,
            resources.getDimensionPixelSize(R.dimen.ambient_drift_x),
            resources.getDimensionPixelSize(R.dimen.ambient_drift_y),
        )
        b.translationX = -o[0].toFloat()
        b.translationY = -o[1].toFloat()
    }

    /** The playing session's cover, title and artist under the weather; hidden when nothing plays. */
    private fun showMedia(state: NowPlayingState?) {
        val m = media ?: return
        if (state == null || !state.playing || state.title.isEmpty()) {
            m.visibility = View.GONE
            return
        }
        mediaTitle?.text = state.title
        mediaArtist?.let {
            it.text = state.artist.orEmpty()
            it.visibility = if (state.artist.isNullOrEmpty()) View.GONE else View.VISIBLE
        }
        mediaCover?.let {
            val c = nowPlaying?.cover
            it.setImageBitmap(c)
            it.visibility = if (c == null) View.GONE else View.VISIBLE
        }
        m.visibility = View.VISIBLE
    }

    /** The cached reading at once, then a fresh one if the source's own 30-minute rule asks for it. */
    private fun startWeather() {
        weather?.close()
        val src = Weather.source(this)
        weather = src
        showWeather(src.cached())
        src.refresh { now -> if (dreaming && weather === src) showWeather(now) }
    }

    private fun showWeather(now: WeatherNow?) {
        shownWeather = now
        val line = weatherLine ?: return
        if (now == null) {
            line.visibility = View.GONE
        } else {
            line.text = getString(R.string.ambient_weather, getString(R.string.weather_temp, now.tempC), getString(weatherName(now.kind)), now.place)
            line.visibility = View.VISIBLE
        }
        val cal = Calendar.getInstance()
        applySky(cal)
        showToday(cal)
    }

    private fun showToday(cal: Calendar) {
        val v = todayLine ?: return
        val w = shownWeather
        val text = if (w == null) null else TodayLine.build(
            w.highC, w.lowC, w.rainPct, w.sunriseMin, w.sunsetMin, cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE),
            getString(R.string.today_high_low), getString(R.string.today_rain), getString(R.string.today_sunset), getString(R.string.today_sunrise),
        )
        v.text = text ?: ""
        v.visibility = if (text == null) View.GONE else View.VISIBLE
    }

    private fun weatherName(kind: WeatherKind): Int = when (kind) {
        WeatherKind.CLEAR -> R.string.weather_clear
        WeatherKind.PARTLY_CLOUDY -> R.string.weather_partly_cloudy
        WeatherKind.CLOUDY -> R.string.weather_cloudy
        WeatherKind.FOG -> R.string.weather_fog
        WeatherKind.DRIZZLE -> R.string.weather_drizzle
        WeatherKind.RAIN -> R.string.weather_rain
        WeatherKind.SNOW -> R.string.weather_snow
        WeatherKind.THUNDER -> R.string.weather_thunder
    }
}
