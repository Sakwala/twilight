package dev.sakwala.twilight.home

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.app.Activity
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewTreeObserver
import android.view.animation.PathInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.core.content.res.ResourcesCompat
import dev.sakwala.twilight.R
import dev.sakwala.twilight.allapps.AllAppsActivity
import dev.sakwala.twilight.apps.AppCatalog
import dev.sakwala.twilight.apps.AppEntry
import dev.sakwala.twilight.apps.AppLauncher
import dev.sakwala.twilight.apps.AppLooks
import dev.sakwala.twilight.apps.AppPrefs
import dev.sakwala.twilight.apps.LastOpened
import dev.sakwala.twilight.apps.PackageWatcher
import dev.sakwala.twilight.apps.TileArt
import dev.sakwala.twilight.media.HeroText
import dev.sakwala.twilight.media.NowPlaying
import dev.sakwala.twilight.media.NowPlayingRules
import dev.sakwala.twilight.media.NowPlayingState
import dev.sakwala.twilight.menu.MenuAction
import dev.sakwala.twilight.menu.SettingsPanel
import dev.sakwala.twilight.media.AppCloser
import dev.sakwala.twilight.media.PlayRules
import dev.sakwala.twilight.media.PlayStarter
import dev.sakwala.twilight.menu.PlaceAskDialog
import dev.sakwala.twilight.menu.TileMenu
import dev.sakwala.twilight.menu.TileMenuDialog
import dev.sakwala.twilight.net.NetworkKind
import dev.sakwala.twilight.net.NetworkLabel
import dev.sakwala.twilight.weather.PlaceLogic
import dev.sakwala.twilight.weather.PlaceStore
import dev.sakwala.twilight.weather.Weather
import dev.sakwala.twilight.weather.WeatherKind
import dev.sakwala.twilight.weather.TodayLine
import dev.sakwala.twilight.weather.WeatherLogic
import dev.sakwala.twilight.weather.WeatherNow
import dev.sakwala.twilight.weather.WeatherSource
import java.util.Calendar
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

class HomeActivity : Activity() {
    private lateinit var homeRoot: View
    private lateinit var glow: GlowView
    private lateinit var appsRow: RecyclerView
    private lateinit var chipsRow: LinearLayout
    private lateinit var appsEmpty: View
    private lateinit var topButtons: View
    private lateinit var settingsButton: View
    private lateinit var allAppsButton: View
    private lateinit var heroKicker: TextView
    private lateinit var heroName: TextView
    private lateinit var heroSub: TextView
    private lateinit var weatherBlock: View
    private lateinit var weatherGlyph: ImageView
    private lateinit var weatherTemp: TextView
    private lateinit var weatherLine: TextView
    private lateinit var weatherToday: TextView
    private var shownWeather: WeatherNow? = null
    private lateinit var networkGlyph: View
    private lateinit var networkButton: View
    private lateinit var networkName: TextView

    private lateinit var sky: SkyDrawable
    private lateinit var life: SkyLifeView
    private lateinit var skyPrefs: SkyPrefs

    private val appsAdapter = AppRowAdapter(
        art = { tileArt },
        onFocused = { lastApps = it },
        onOpen = { openApp(it) },
        onMenu = { openMenu(it) },
        onArt = { if (it.isFocused) renderFocus(it) },
    )

    private var tileArt: TileArt? = null
    /** The look the text on the sky last wore (see [SkyText]); null before the first. */
    private var textLook: LookChoice? = null
    private var watcher: PackageWatcher? = null
    private var weather: WeatherSource? = null
    private var started = false
    private var loaded = false
    private var generation = 0
    private var pendingFocusFirst = true
    private var lastApps = 0
    private var pendingRefocus = false
    private var menu: Dialog? = null
    private var settingsPanel: Dialog? = null
    private var placeAsk: Dialog? = null

    /** The settings row whose OK opened one of the TV's grant screens (0: none): the panel opens again on it at the next start. */
    private var reopenSettingsAt = 0
    private var loader: ExecutorService? = null
    private var shortcuts: List<Shortcut> = emptyList()
    private var lastHour = -1
    /**
     * The preview time from the starting intent's `preview_time` extra (yyyy-MM-dd'T'HH:mm, local), or null for now. A
     * preview aid for development, to see other days on an emulator whose clock cannot be set: it moves only the sky,
     * the sun, the moon and its phase (the clock and the date are TextClocks and keep the real time), and changes
     * nothing stored. An empty or unparsable value clears it.
     */
    private var previewMs: Long? = null
    /** The hero text's bounds for the sky layer, reused (see [pushTextRects]). */
    private val textRects = FloatArray(SkyLifeLogic.MAX_TEXT_RECTS * 4)
    private val lifeAt = IntArray(2)
    private val textAt = IntArray(2)
    private val pushTextRectsNow = Runnable { pushTextRects() }
    private val heroLayout = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> pushTextRects() }
    private var nowPlaying: NowPlaying? = null
    private var media: NowPlayingState? = null
    private var mode = NowPlayingMode.BOTH
    private lateinit var mediaCard: View
    private lateinit var mediaCover: ImageView
    private lateinit var mediaTitle: TextView
    private lateinit var mediaSub: TextView
    private lateinit var mediaState: ImageView
    private lateinit var mediaProgress: View

    private var glowAnim: ValueAnimator? = null
    private var heroAnim: ValueAnimator? = null
    private var glowPlaced = false
    private var focusedView: View? = null
    private val focusAnimators = ArrayList<View>()

    private val easeOut = PathInterpolator(0.2f, 0.7f, 0.2f, 1f)

    private val focusListener = ViewTreeObserver.OnGlobalFocusChangeListener { _, new ->
        if (new != null) renderFocus(new)
    }
    private val scrollListener = object : RecyclerView.OnScrollListener() {
        override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
            if (newState == RecyclerView.SCROLL_STATE_IDLE) focusedView?.let { if (it is AppTileView) placeGlow(it) }
        }
    }
    private val tickReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            applySky(onlyIfHourChanged = true)
            showToday()
            showNetwork()
            showProgress()
        }
    }

    /** Every TV shows the 1280 x 720 dp design canvas ([DesignCanvas]). */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(DesignContext.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        previewMs = SkyLifeLogic.previewTime(intent?.getStringExtra(PREVIEW_TIME), java.util.TimeZone.getDefault())
        setContentView(R.layout.activity_home)
        homeRoot = findViewById(R.id.home_root)
        glow = findViewById(R.id.glow)
        appsRow = findViewById(R.id.apps_row)
        chipsRow = findViewById(R.id.chips_row)
        appsEmpty = findViewById(R.id.apps_empty)
        topButtons = findViewById(R.id.top_buttons)
        settingsButton = findViewById(R.id.btn_settings)
        allAppsButton = findViewById(R.id.btn_all_apps)
        heroKicker = findViewById(R.id.hero_kicker)
        heroName = findViewById(R.id.hero_name)
        FontWeight.set(heroName, FontWeight.TITLE)
        heroSub = findViewById(R.id.hero_sub)
        // The sky layer dims the sun and the moon only over the hero's real text: its bounds after every layout.
        for (tv in listOf(heroKicker, heroName, heroSub)) tv.addOnLayoutChangeListener(heroLayout)
        weatherBlock = findViewById(R.id.weather_block)
        weatherGlyph = findViewById(R.id.weather_glyph)
        weatherTemp = findViewById(R.id.weather_temp)
        weatherLine = findViewById(R.id.weather_line)
        weatherToday = findViewById(R.id.weather_today)
        networkGlyph = findViewById(R.id.network_glyph)
        networkButton = findViewById(R.id.btn_network)
        networkName = findViewById(R.id.network_name)
        mediaCard = findViewById(R.id.media_card)
        mediaCover = findViewById(R.id.media_cover)
        mediaTitle = findViewById(R.id.media_title)
        mediaSub = findViewById(R.id.media_sub)
        mediaState = findViewById(R.id.media_state)
        mediaProgress = findViewById(R.id.media_progress)
        val face = findViewById<View>(R.id.media_card_face)
        face.background = Accent.cardFace(face, getColor(R.color.pill_fill), edge = true)
        face.clipToOutline = true
        mediaCover.background = Accent.cardFace(mediaCover, getColor(R.color.tile_focused), edge = false)
        mediaCover.clipToOutline = true
        mediaCard.setOnClickListener { nowPlaying?.toggle() }
        mediaCard.setOnLongClickListener {
            media?.let { AppLauncher.launchPackage(this, it.packageName) }
            true
        }

        skyPrefs = SkyPrefs(this)
        mode = skyPrefs.nowPlaying()
        sky = SkyDrawable(this)
        homeRoot.background = sky
        life = findViewById(R.id.sky_life)
        life.setNightStars(sky.nightStars())
        sky.nightStarsElsewhere = true

        appsRow.layoutManager = LinearLayoutManager(this, RecyclerView.HORIZONTAL, false)
        appsRow.adapter = appsAdapter
        appsRow.itemAnimator = null

        val roundScale = ResourcesCompat.getFloat(resources, R.dimen.round_scale)
        settingsButton.onFocusChangeListener = View.OnFocusChangeListener { v, f -> scaleOnFocus(v, f, roundScale) }
        allAppsButton.onFocusChangeListener = View.OnFocusChangeListener { v, f -> scaleOnFocus(v, f, roundScale) }
        focusAnimators.add(settingsButton)
        focusAnimators.add(allAppsButton)
        settingsButton.setOnClickListener { openLauncherSettings() }
        networkButton.setOnClickListener { openNetworkSettings() }
        if (resources.getBoolean(R.bool.show_all_apps)) {
            allAppsButton.setOnClickListener {
                startActivity(Intent(this, AllAppsActivity::class.java))
            }
        } else {
            allAppsButton.visibility = View.GONE
        }
        applySky(onlyIfHourChanged = false)
        applyLooks()
    }

    override fun onStart() {
        super.onStart()
        started = true
        loader = Executors.newSingleThreadExecutor { r -> Thread(r, "twilight-load") }
        tileArt = TileArt(this, skyPrefs.look())
        // The previous TileArt dropped its queued decodes on stop: rebind so those tiles ask the new one.
        // Rebinding detaches the focused tile and focus would fall to the first button of the screen:
        // remember that focus was on the app row so it is put back once the list is shown.
        if (loaded && appsRow.hasFocus()) pendingRefocus = true
        if (appsAdapter.itemCount > 0) appsAdapter.notifyDataSetChanged()
        watcher = PackageWatcher(this) { pkg ->
            if (pkg != null) {
                tileArt?.invalidate(pkg)
                appsAdapter.items.forEachIndexed { i, e -> if (e.packageName == pkg) appsAdapter.notifyItemChanged(i) }
            }
            reload()
        }.also { it.start() }

        homeRoot.viewTreeObserver.addOnGlobalFocusChangeListener(focusListener)
        appsRow.addOnScrollListener(scrollListener)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        registerReceiver(tickReceiver, filter)

        applySky(onlyIfHourChanged = false)
        life.start()
        applyLooks()
        showNetwork()
        startWeather()
        askPlace()
        nowPlaying = NowPlaying(this, resources.getDimensionPixelSize(R.dimen.media_cover)) { if (started) showMedia(it) }.also { it.start() }
        reload()
        // Back from a grant screen opened in the settings panel: show the panel again, its values read afresh.
        if (reopenSettingsAt != 0) {
            val row = reopenSettingsAt
            reopenSettingsAt = 0
            openLauncherSettings(row)
        }
    }

    override fun onStop() {
        started = false
        menu?.dismiss()
        menu = null
        settingsPanel?.dismiss()
        settingsPanel = null
        placeAsk?.dismiss()
        placeAsk = null
        generation++
        loader?.shutdownNow()
        loader = null
        homeRoot.viewTreeObserver.removeOnGlobalFocusChangeListener(focusListener)
        appsRow.removeOnScrollListener(scrollListener)
        try { unregisterReceiver(tickReceiver) } catch (_: IllegalArgumentException) {}
        weather?.close()
        weather = null
        nowPlaying?.stop()
        nowPlaying = null
        life.stop()
        glowAnim?.cancel()
        glow.animate().cancel()
        appsRow.stopScroll()
        heroAnim?.cancel()
        for (v in focusAnimators) {
            v.animate().cancel()
            v.scaleX = scaleTarget(v)
            v.scaleY = scaleTarget(v)
        }
        for (i in 0 until appsRow.childCount) (appsRow.getChildAt(i) as? AppTileView)?.settle()
        // The equaliser's animator exists only while the screen is started; the next start publishes again.
        appsAdapter.markPlaying(appsRow, -1, false)
        watcher?.stop()
        watcher = null
        tileArt?.close()
        tileArt = null
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasExtra(PREVIEW_TIME)) {
            previewMs = SkyLifeLogic.previewTime(intent.getStringExtra(PREVIEW_TIME), java.util.TimeZone.getDefault())
            lastHour = -1
            applySky(onlyIfHourChanged = false)
        }
        // Home key while already running: back to the first tile.
        menu?.dismiss()
        menu = null
        settingsPanel?.dismiss()
        settingsPanel = null
        pendingFocusFirst = true
        applyPendingFocus()
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        // The home screen has nowhere to go back to, so Back returns the selection to the first app tile.
        pendingFocusFirst = true
        applyPendingFocus()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        when (event.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                val np = nowPlaying
                if (np != null && media != null && NowPlayingRules.keysAct(mode)) {
                    if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                        when (event.keyCode) {
                            KeyEvent.KEYCODE_MEDIA_PLAY -> np.play()
                            KeyEvent.KEYCODE_MEDIA_PAUSE -> np.pause()
                            else -> np.toggle()
                        }
                    }
                    return true
                }
            }
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
            val f = currentFocus
            // The card ends the Inputs row: Right from the last chip reaches it, Left from it returns.
            if (event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && f != null && f.parent === chipsRow && cardShown() &&
                f === chipsRow.getChildAt(chipsRow.childCount - 1)
            ) {
                mediaCard.requestFocus()
                return true
            }
            if (f === mediaCard && (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                if (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT && chipsRow.childCount > 0) chipsRow.getChildAt(chipsRow.childCount - 1).requestFocus()
                return true
            }
        }
        val up = event.keyCode == KeyEvent.KEYCODE_DPAD_UP
        if (event.action == KeyEvent.ACTION_DOWN && (up || event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN)) {
            val current = rowOf(currentFocus)
            if (current >= 0) {
                HomeNav.next(available(), current, if (up) -1 else 1)?.let { focusRow(it, currentFocus) }
                return true
            }
        }
        val dir = when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> View.FOCUS_LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> View.FOCUS_RIGHT
            else -> 0
        }
        if (dir != 0) {
            val from = currentFocus
            val current = rowOf(from)
            // Left and right stay inside the row they start in; the end of a row does not jump to another.
            if (from != null && current >= 0 && rowOf(from.focusSearch(dir)) != current) return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun available() = listOf(true, appsAdapter.itemCount > 0, chipsRow.childCount > 0 || cardShown())

    private fun cardShown() = mediaCard.visibility == View.VISIBLE

    private fun rowOf(v: View?): Int {
        var p: View? = v
        while (p != null) {
            when {
                p === topButtons -> return HomeNav.TOP
                p === appsRow -> return HomeNav.APPS
                p === chipsRow || p === mediaCard -> return HomeNav.INPUTS
            }
            p = p.parent as? View
        }
        return -1
    }

    private fun topDefault(): View = if (allAppsButton.visibility == View.VISIBLE) allAppsButton else settingsButton

    private fun focusRow(row: Int, from: View? = null) {
        when (row) {
            HomeNav.TOP -> topDefault().requestFocus()
            HomeNav.APPS -> focusPosition(appsRow, lastApps)
            HomeNav.INPUTS -> nearestChip(from)?.requestFocus()
        }
    }

    private fun nearestChip(from: View?): View? {
        val candidates = (0 until chipsRow.childCount).map { chipsRow.getChildAt(it) } + listOfNotNull(mediaCard.takeIf { cardShown() })
        if (candidates.isEmpty()) return null
        val fx = from?.let { centerOnScreen(it).first } ?: 0f
        var best: View? = null
        var bestD = Float.MAX_VALUE
        for (c in candidates) {
            val d = Math.abs(centerOnScreen(c).first - fx)
            if (d < bestD) { bestD = d; best = c }
        }
        return best
    }

    private fun centerOnScreen(v: View): Pair<Float, Float> {
        val loc = IntArray(2)
        v.getLocationOnScreen(loc)
        return (loc[0] + v.width / 2f) to (loc[1] + v.height / 2f)
    }

    private fun focusPosition(rv: RecyclerView, wanted: Int) {
        val count = rv.adapter?.itemCount ?: 0
        if (count == 0) return
        val pos = wanted.coerceIn(0, count - 1)
        val holder = rv.findViewHolderForAdapterPosition(pos)
        if (holder != null) {
            holder.itemView.requestFocus()
        } else {
            // The tile does not exist until the list's next layout pass; a plain post can run before it.
            rv.scrollToPosition(pos)
            rv.addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
                override fun onLayoutChange(v: View, l: Int, t: Int, r: Int, b: Int, ol: Int, ot: Int, or: Int, ob: Int) {
                    rv.removeOnLayoutChangeListener(this)
                    if (started) rv.findViewHolderForAdapterPosition(pos)?.itemView?.requestFocus()
                }
            })
            rv.requestLayout()
        }
    }

    private fun applyPendingFocus() {
        if (!started || !loaded) return
        if (pendingFocusFirst) {
            // The Home key (or first start) wins over putting focus back where it was.
            pendingFocusFirst = false
            pendingRefocus = false
            lastApps = 0
            if (appsAdapter.itemCount > 0) {
                appsRow.scrollToPosition(0)
                appsRow.post { focusPosition(appsRow, 0) }
            } else {
                topDefault().requestFocus()
            }
        } else if (pendingRefocus) {
            pendingRefocus = false
            appsRow.post { focusRow(if (appsAdapter.itemCount > 0) HomeNav.APPS else HomeNav.TOP) }
        } else if (currentFocus == null) {
            appsRow.post { focusRow(HomeNav.next(available(), -1, 1) ?: HomeNav.TOP) }
        } else if (currentFocus === appsRow) {
            // Focus fell back to the list itself after a reload: put it on a tile of the same row.
            appsRow.post { focusRow(HomeNav.APPS) }
        }
    }

    // ---- focus look: hero line and glow wash

    private fun scaleTarget(v: View): Float = if (v.isFocused) {
        ResourcesCompat.getFloat(resources, if (v.parent === chipsRow) R.dimen.chip_scale else R.dimen.round_scale)
    } else 1f

    private fun scaleOnFocus(v: View, focused: Boolean, scale: Float) {
        val s = if (focused) scale else 1f
        v.animate().scaleX(s).scaleY(s).setDuration(resources.getInteger(R.integer.focus_anim_ms).toLong()).setInterpolator(easeOut).start()
    }

    private fun renderFocus(v: View) {
        focusedView = v
        val r = resources
        val accent = Accent.color(this)
        val white = r.getColor(R.color.text, null)
        when {
            v is AppTileView -> {
                showTileHero(v)
                placeGlow(v)
            }
            v === mediaCard -> {
                val m = media ?: return
                setHero(NowPlayingRules.cardHero(r.getString(R.string.media_kicker), m), accent)
                placeGlow(v)
            }
            v.parent === chipsRow -> {
                val s = v.tag as? Shortcut ?: return
                setHero(r.getString(R.string.label_inputs), s.title ?: r.getString(s.heroName), r.getString(s.heroSub), accent)
                placeGlow(v)
            }
            v === allAppsButton || v === settingsButton || v === networkButton -> {
                val name = when {
                    v === settingsButton -> R.string.button_settings
                    v === networkButton -> R.string.button_network
                    else -> R.string.button_all_apps
                }
                setHero("", r.getString(name), "", white)
                placeGlow(v)
            }
        }
    }

    /** The hero of a focused home-row tile: what plays when this tile carries the now-playing mark, or else the app's name. */
    private fun showTileHero(v: AppTileView) {
        val entry = appsAdapter.items.getOrNull(appsRow.getChildAdapterPosition(v))
        val h = NowPlayingRules.tileHero(mode, entry?.packageName, entry?.label ?: "", getString(R.string.label_apps), getString(R.string.media_kicker), media)
        setHero(h, v.ladder.light)
    }

    private fun setHero(h: HeroText, color: Int) = setHero(h.kicker, h.name, h.sub, color)

    private fun setHero(kicker: String, name: String, sub: String, color: Int) {
        heroKicker.text = kicker
        heroName.text = name
        heroSub.text = sub
        // After the layout pass the new text gets (a text of the same width does not move the view's bounds).
        life.removeCallbacks(pushTextRectsNow)
        life.post(pushTextRectsNow)
        val from = heroName.currentTextColor
        heroAnim?.cancel()
        if (from == color) return
        val a = ValueAnimator.ofObject(ArgbEvaluator(), from, color)
        a.duration = resources.getInteger(R.integer.hero_color_ms).toLong()
        a.addUpdateListener { heroName.setTextColor(it.animatedValue as Int) }
        heroAnim = a
        a.start()
    }

    private fun placeGlow(v: View) {
        val r = resources
        val d = r.displayMetrics.density
        val accent = Accent.color(this)
        val cx: Float
        val cy: Float
        val color: Int
        when {
            v is AppTileView -> {
                val pos = appsRow.getChildAdapterPosition(v)
                if (pos < 0) return
                val loc = IntArray(2)
                v.getLocationOnScreen(loc)
                cx = loc[0] / d + (r.getDimension(R.dimen.app_cell_pad) + r.getDimension(R.dimen.app_tile_width_focused) / 2f) / d
                cy = r.getDimension(R.dimen.glow_y_apps) / d
                color = v.ladder.bright
            }
            v.parent === chipsRow || v === mediaCard -> {
                cx = centerOnScreen(v).first / d
                cy = r.getDimension(R.dimen.glow_y_chips) / d
                color = accent
            }
            else -> {
                cx = centerOnScreen(v).first / d
                cy = r.getDimension(R.dimen.glow_y_buttons) / d
                color = accent
            }
        }
        val tx = (cx * d) - glow.width / 2f
        val ty = (cy * d) - glow.height / 2f
        glowAnim?.cancel()
        if (!glowPlaced || glow.width == 0) {
            glowPlaced = true
            glow.translationX = tx
            glow.translationY = ty
            glow.color = color
            return
        }
        val ms = r.getInteger(R.integer.glow_anim_ms).toLong()
        glow.animate().translationX(tx).translationY(ty).setDuration(ms).setInterpolator(easeOut).start()
        val a = ValueAnimator.ofObject(ArgbEvaluator(), glow.color, color)
        a.duration = ms
        a.interpolator = easeOut
        a.addUpdateListener { glow.color = it.animatedValue as Int }
        glowAnim = a
        a.start()
    }

    // ---- sky, weather, network

    private fun applySky(onlyIfHourChanged: Boolean) {
        // Re-evaluated on every minute tick: Auto follows sunrise and sunset of the last stored reading.
        val cal = Calendar.getInstance()
        previewMs?.let { cal.timeInMillis = it }
        val minute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        if (onlyIfHourChanged && minute == lastHour) return
        lastHour = minute
        val w = Weather.lastStored(this)
        sky.look = skyPrefs.look()
        life.look = sky.look
        if (textLook != sky.look) {
            textLook = sky.look
            SkyText.apply(
                resources, sky.look,
                listOf(findViewById(R.id.clock), weatherTemp, heroName),
                listOf(findViewById(R.id.date), weatherLine, weatherToday, heroKicker, heroSub, networkName, findViewById(R.id.apps_empty)),
            )
        }
        sky.sky = SkyLogic.resolve(skyPrefs.get(), minute, w?.sunriseMin, w?.sunsetMin)
        val nowMs = System.currentTimeMillis()
        val fresh = w?.takeIf { WeatherLogic.isShowable(nowMs, it.fetchedAtMs) }
        val atMs = cal.timeInMillis
        val phase = SkyLifeLogic.moonPhase(atMs)
        val place = PlaceStore.saved(this)
        val (sun, moon) = SkyLifeLogic.bodies(atMs, minute, phase, place?.lat, place?.lon)
        life.set(sky.sky, fresh?.kind, fresh?.cloudPct, phase, sun, moon, skyPrefs.motion())
    }

    /**
     * Passes the bounds of the hero's text (kicker, large name, subtitle) to the sky layer, in its own px: each
     * TextView's laid-out lines (from the leftmost line start to the rightmost line end, not the view's width), shown
     * views with text only. Allocates nothing.
     */
    private fun pushTextRects() {
        life.getLocationInWindow(lifeAt)
        var n = 0
        n = textRect(heroKicker, n)
        n = textRect(heroName, n)
        n = textRect(heroSub, n)
        life.setTextRects(textRects, n)
    }

    private fun textRect(tv: TextView, n: Int): Int {
        val l = tv.layout
        if (n >= SkyLifeLogic.MAX_TEXT_RECTS || l == null || tv.text.isEmpty() || !tv.isShown || l.lineCount == 0) return n
        tv.getLocationInWindow(textAt)
        var lo = Float.MAX_VALUE
        var hi = -Float.MAX_VALUE
        for (i in 0 until l.lineCount) {
            lo = minOf(lo, l.getLineLeft(i))
            hi = maxOf(hi, l.getLineRight(i))
        }
        val ox = (textAt[0] - lifeAt[0] + tv.totalPaddingLeft - tv.scrollX).toFloat()
        val oy = (textAt[1] - lifeAt[1] + tv.totalPaddingTop - tv.scrollY).toFloat()
        val o = n * 4
        textRects[o] = ox + lo
        textRects[o + 1] = oy + l.getLineTop(0)
        textRects[o + 2] = ox + hi
        textRects[o + 3] = oy + l.getLineBottom(l.lineCount - 1)
        return n + 1
    }

    /** Applies the saved glow strength and accent to the views that wear them. */
    private fun applyLooks() {
        val accent = Accent.color(this)
        glow.strength = Accent.strengthOf(this, skyPrefs.glow())
        glow.visibility = if (glow.strength <= 0f) View.INVISIBLE else View.VISIBLE
        for (b in listOf(settingsButton, allAppsButton)) {
            Accent.styleRoundRing(b, accent)
            Accent.styleRoundFace((b as android.view.ViewGroup).getChildAt(0), accent)
        }
        Accent.styleChipRing(networkButton, accent)
        Accent.styleCardRing(mediaCard, accent)
        for (i in 0 until chipsRow.childCount) styleChip(chipsRow.getChildAt(i), accent)
        for (i in 0 until appsRow.childCount) (appsRow.getChildAt(i) as? AppTileView)?.refreshAccent()
    }

    private fun styleChip(chip: View, accent: Int) {
        Accent.styleChipRing(chip, accent)
        Accent.styleChipFace(chip.findViewById(R.id.chip_face), accent)
    }

    /** A choice in the settings panel changed: show it on the screen behind at once. */
    private fun onSettingsChanged() {
        lastHour = -1
        applySky(onlyIfHourChanged = false)
        applyLooks()
        mode = skyPrefs.nowPlaying()
        val art = tileArt
        if (art != null && art.look != skyPrefs.look()) {
            // Another look: new tile colours for every app. Rebinding in place (no item animator) keeps focus where it is.
            art.close()
            tileArt = TileArt(this, skyPrefs.look())
            appsAdapter.notifyItemRangeChanged(0, appsAdapter.itemCount)
        }
        showCard()
        showTileMark()
        focusedView?.let { if (it.isFocused) renderFocus(it) }
    }

    /** Opens a weather source for the saved town (closing the one before), shows what is stored and asks for a fresh reading. */
    private fun startWeather() {
        weather?.close()
        val src = Weather.source(this)
        weather = src
        showWeather(src.cached())
        src.refresh { now -> if (started && weather === src) showWeather(now) }
    }

    /** No place saved and the first-run question never answered: ask once before the place is looked up from the internet address. */
    private fun askPlace() {
        if (!PlaceLogic.shouldAskDetect(PlaceStore.saved(this) != null, PlaceStore.detectAnswer(this))) return
        placeAsk?.dismiss()
        placeAsk = PlaceAskDialog.show(this) { yes ->
            placeAsk = null
            PlaceStore.answerDetect(this, yes)
            if (yes && started) startWeather()
        }
    }

    private fun openLauncherSettings(focus: Int = 0) {
        settingsPanel?.dismiss()
        settingsPanel = SettingsPanel.show(this, { onSettingsChanged() }, { if (started) startWeather() }, { openSettings() }, { reopenSettingsAt = it }, focus)
    }

    private fun showNetwork() {
        val st = NetworkLabel.current(this)
        networkName.text = when (st.kind) {
            NetworkKind.WIFI -> st.name?.takeIf { it.isNotBlank() } ?: getString(R.string.network_wifi)
            NetworkKind.ETHERNET -> getString(R.string.network_ethernet)
            NetworkKind.OFFLINE -> getString(R.string.network_offline)
        }
        networkGlyph.alpha = if (st.kind == NetworkKind.OFFLINE) 0.4f else 1f
    }

    /** The today line under the weather; hidden when nothing of it is known. Sunset turns into sunrise on the minute tick. */
    private fun showToday() {
        val w = shownWeather
        val cal = Calendar.getInstance()
        val text = if (w == null) null else TodayLine.build(
            w.highC, w.lowC, w.rainPct, w.sunriseMin, w.sunsetMin, cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE),
            getString(R.string.today_high_low), getString(R.string.today_rain), getString(R.string.today_sunset), getString(R.string.today_sunrise),
        )
        weatherToday.text = text ?: ""
        weatherToday.visibility = if (text == null) View.GONE else View.VISIBLE
    }

    private fun showWeather(now: WeatherNow?) {
        shownWeather = now
        showToday()
        if (now == null) {
            weatherBlock.visibility = View.GONE
            return
        }
        weatherGlyph.setImageResource(weatherIcon(now.kind, now.isNight))
        weatherTemp.text = getString(R.string.weather_temp, now.tempC)
        weatherLine.text = getString(R.string.weather_line, getString(weatherName(now.kind)), now.place)
        weatherBlock.visibility = View.VISIBLE
        applySky(onlyIfHourChanged = false)
    }

    private fun weatherIcon(kind: WeatherKind, night: Boolean): Int = when (kind) {
        WeatherKind.CLEAR -> if (night) R.drawable.ic_wx_clear_night else R.drawable.ic_wx_clear_day
        WeatherKind.PARTLY_CLOUDY -> if (night) R.drawable.ic_wx_partly_night else R.drawable.ic_wx_partly_day
        WeatherKind.CLOUDY -> R.drawable.ic_wx_cloudy
        WeatherKind.FOG -> R.drawable.ic_wx_fog
        WeatherKind.DRIZZLE -> R.drawable.ic_wx_drizzle
        WeatherKind.RAIN -> R.drawable.ic_wx_rain
        WeatherKind.SNOW -> R.drawable.ic_wx_snow
        WeatherKind.THUNDER -> R.drawable.ic_wx_thunder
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

    // ---- data

    /** Loads the catalog and the shortcuts off the main thread, then updates the row and the chips. */
    private fun reload() {
        val gen = ++generation
        // One loader thread: a reload that is still queued when a newer one arrives is skipped.
        val ex = loader ?: return
        try { ex.execute {
            if (gen != generation) return@execute
            var pinned: List<AppEntry> = emptyList()
            var found: List<Shortcut> = emptyList()
            var ok = true
            try {
                val all = AppCatalog(this).load()
                val byPkg = all.associateBy { it.packageName }
                pinned = AppPrefs(this).pinned(all).distinct().mapNotNull { byPkg[it] }
                found = HomeShortcuts.available(this)
            } catch (_: Throwable) {
                ok = false
            }
            runOnUiThread {
                if (gen != generation || !started || isDestroyed) return@runOnUiThread
                // A failed reload keeps the list the row had; only a first load that failed shows the empty row.
                if (ok) show(pinned, found) else if (!loaded) show(emptyList(), shortcuts)
            }
        } } catch (_: RejectedExecutionException) {
        }
    }

    private fun show(apps: List<AppEntry>, found: List<Shortcut>) {
        // A reload rebuilds the tiles; if focus was on one, put it back on the app row afterwards
        // instead of letting it fall to the chips.
        if (loaded && appsRow.hasFocus()) pendingRefocus = true
        appsAdapter.submit(apps)
        appsAdapter.mark(appsRow, LastOpened.markedIndex(apps.map { it.packageName }, AppPrefs(this).lastOpened()))
        showTileMark()
        appsRow.visibility = if (apps.isEmpty()) View.GONE else View.VISIBLE
        appsEmpty.visibility = if (apps.isEmpty()) View.VISIBLE else View.GONE
        showChips(found)
        loaded = true
        applyPendingFocus()
    }

    private fun showChips(found: List<Shortcut>) {
        if (found == shortcuts && chipsRow.childCount == found.size) return
        shortcuts = found
        for (i in 0 until chipsRow.childCount) focusAnimators.remove(chipsRow.getChildAt(i))
        chipsRow.removeAllViews()
        val inflater = LayoutInflater.from(this)
        val scale = ResourcesCompat.getFloat(resources, R.dimen.chip_scale)
        for (s in found) {
            val chip = inflater.inflate(R.layout.item_chip, chipsRow, false)
            chip.tag = s
            styleChip(chip, Accent.color(this))
            chip.contentDescription = s.title ?: getString(s.description)
            chip.findViewById<ImageView>(R.id.chip_icon).setImageResource(s.icon)
            chip.onFocusChangeListener = View.OnFocusChangeListener { v, f -> scaleOnFocus(v, f, scale) }
            chip.setOnClickListener { openShortcut(s) }
            focusAnimators.add(chip)
            chipsRow.addView(chip)
        }
        chipsRow.visibility = if (chipsRow.childCount == 0) View.GONE else View.VISIBLE
    }

    /** What is playing changed ([state] null: nothing with a title). */
    private fun showMedia(state: NowPlayingState?) {
        media = state
        showCard()
        showTileMark()
        (focusedView as? AppTileView)?.takeIf { it.isFocused }?.let { showTileHero(it) }
    }

    /** Puts the equaliser mark on the home-row tile of the app that plays (modes On the tile and Both), or on none. */
    private fun showTileMark() {
        val m = media
        val index = if (started) NowPlayingRules.markedTile(mode, appsAdapter.items.map { it.packageName }, m?.packageName) else -1
        appsAdapter.markPlaying(appsRow, index, m?.playing == true)
    }

    /** Shows the card for what is playing when the mode has one, or takes it away (focus on it moves to the first chip). */
    private fun showCard() {
        val m = media
        if (m == null || !NowPlayingRules.showsCard(mode)) {
            if (mediaCard.visibility == View.GONE) return
            val hadFocus = mediaCard.hasFocus()
            mediaCard.visibility = View.GONE
            mediaCover.setImageDrawable(null)
            if (hadFocus) {
                if (chipsRow.childCount > 0) chipsRow.getChildAt(0).requestFocus()
                else focusRow(HomeNav.next(available(), HomeNav.INPUTS, -1) ?: HomeNav.TOP)
            }
            return
        }
        val cover = nowPlaying?.cover
        if (cover != null) {
            mediaCover.imageTintList = null
            mediaCover.scaleType = ImageView.ScaleType.CENTER_CROP
            mediaCover.setPadding(0, 0, 0, 0)
            mediaCover.setImageBitmap(cover)
        } else {
            val pad = resources.getDimensionPixelSize(R.dimen.media_cover_glyph_pad)
            mediaCover.imageTintList = ColorStateList.valueOf(getColor(R.color.text_secondary))
            mediaCover.scaleType = ImageView.ScaleType.FIT_CENTER
            mediaCover.setPadding(pad, pad, pad, pad)
            mediaCover.setImageResource(R.drawable.ic_glyph_music)
        }
        mediaTitle.text = m.title
        mediaSub.text = NowPlayingRules.heroSub(m.artist, m.appLabel)
        // The glyph shows the state: play while playing, pause while paused.
        mediaState.setImageResource(if (m.playing) R.drawable.ic_media_play else R.drawable.ic_media_pause)
        mediaCard.contentDescription = getString(if (m.playing) R.string.desc_media_playing else R.string.desc_media_paused, m.title)
        mediaCard.visibility = View.VISIBLE
        showProgress()
        if (mediaCard.isFocused) renderFocus(mediaCard)
    }

    /** The card's progress line, from the last reported position (moved on to now while playing); hidden when the length is unknown. */
    private fun showProgress() {
        val m = media ?: return
        if (mediaCard.visibility != View.VISIBLE) return
        val f = NowPlayingRules.progress(m.positionMs, m.positionAtMs, m.speed, m.playing, m.durationMs, SystemClock.elapsedRealtime())
        if (f == null) {
            mediaProgress.visibility = View.INVISIBLE
        } else {
            mediaProgress.scaleX = f
            mediaProgress.visibility = View.VISIBLE
        }
    }

    /** The system's Wi-Fi and network page. */
    private fun openNetworkSettings() {
        try {
            startActivity(Intent(android.provider.Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: android.content.ActivityNotFoundException) {
        } catch (_: SecurityException) {
        }
    }

    private fun openApp(entry: AppEntry) {
        if (!AppLauncher.launch(this, entry)) reload()
    }

    private fun openMenu(entry: AppEntry) {
        val menuIndex = appsAdapter.items.indexOf(entry)
        if (menuIndex < 0) return
        menu?.dismiss()
        menu = TileMenuDialog.show(this, entry.label, TileMenu.forHome(menuIndex, appsAdapter.itemCount, PlayRules.offersPlay(AppLooks.choose(entry.packageName, entry.category, entry.label).glyph), AppCloser.canForceStop(this))) { action ->
            val prefs = AppPrefs(this)
            val current = appsAdapter.items.map { it.packageName }
            val pkg = entry.packageName
            val index = HomeNav.indexOfPackage(current, pkg)
            if (index < 0) return@show
            val saved = prefs.pinned(appsAdapter.items)
            when (action) {
                MenuAction.MOVE_LEFT, MenuAction.MOVE_RIGHT -> {
                    val delta = if (action == MenuAction.MOVE_LEFT) -1 else 1
                    prefs.setPinned(AppPrefs.moveAmong(saved, current, pkg, delta))
                    lastApps = (index + delta).coerceIn(0, current.size - 1)
                }
                MenuAction.REMOVE_FROM_HOME -> {
                    prefs.setPinned(AppPrefs.unpin(saved, pkg))
                    lastApps = index.coerceAtMost(current.size - 2).coerceAtLeast(0)
                }
                MenuAction.PLAY -> {
                    if (!PlayStarter.play(this, pkg)) reload()
                    return@show
                }
                MenuAction.CLOSE -> {
                    AppCloser.close(this, pkg)
                    return@show
                }
                MenuAction.APP_INFO -> {
                    TileMenuDialog.openAppInfo(this, pkg)
                    return@show
                }
                else -> return@show
            }
            pendingRefocus = true
            reload()
        }
    }

    private fun openShortcut(s: Shortcut) {
        try {
            startActivity(s.intent)
        } catch (_: ActivityNotFoundException) {
            reload()
        } catch (_: SecurityException) {
            reload()
        }
    }

    private fun openSettings() {
        try {
            startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
        } catch (_: SecurityException) {
        }
    }

    private companion object {
        /** The intent extra of the development preview time (see previewMs). */
        const val PREVIEW_TIME = "preview_time"
    }
}
