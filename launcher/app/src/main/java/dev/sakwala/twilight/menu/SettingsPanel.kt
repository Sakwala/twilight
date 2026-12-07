package dev.sakwala.twilight.menu

import android.app.Activity
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import dev.sakwala.twilight.R
import dev.sakwala.twilight.ambient.AmbientDream
import dev.sakwala.twilight.ambient.IdleTime
import dev.sakwala.twilight.home.Accent
import dev.sakwala.twilight.home.AccentChoice
import dev.sakwala.twilight.home.GlowChoice
import dev.sakwala.twilight.home.LookChoice
import dev.sakwala.twilight.home.NowPlayingMode
import dev.sakwala.twilight.home.Sky
import dev.sakwala.twilight.home.SkyChoice
import dev.sakwala.twilight.home.SkyLogic
import dev.sakwala.twilight.home.SkyPrefs
import dev.sakwala.twilight.media.listenerAccessGranted
import dev.sakwala.twilight.weather.PlaceStore
import dev.sakwala.twilight.weather.Weather
import java.util.Calendar

/** The launcher's own settings: sky, glow and accent, each stepped with OK, the weather town found by search, and a line that opens the TV's settings. */
object SettingsPanel {
    /**
     * [onChanged] runs after a look was saved (the screen behind applies it); [onPlaceChanged] after another town was saved; [onTvSettings] after the panel closed.
     * [onLeft] runs with a row's name after OK on it opened one of the TV's grant screens: the activity stops (closing the panel) and opens it again on its next
     * start, focused on that row via [focus], so every value is read afresh.
     */
    fun show(
        activity: Activity, onChanged: () -> Unit, onPlaceChanged: () -> Unit, onTvSettings: () -> Unit,
        onLeft: (Int) -> Unit = {}, focus: Int = 0,
    ): Dialog {
        val prefs = SkyPrefs(activity)
        val dialog = Dialog(activity, R.style.Theme_Twilight_Menu)
        dialog.setContentView(R.layout.settings_panel)
        dialog.findViewById<TextView>(R.id.menu_title).setText(R.string.settings_title)
        val list = dialog.findViewById<LinearLayout>(R.id.menu_list)
        val inflater = LayoutInflater.from(activity)
        val rows = ArrayList<View>()
        val names = ArrayList<Int>()

        fun row(name: Int, value: () -> String, step: (() -> Unit)?, after: () -> Unit): View {
            val v = inflater.inflate(R.layout.item_setting_row, list as ViewGroup, false)
            v.findViewById<TextView>(R.id.row_name).setText(name)
            val valueView = v.findViewById<TextView>(R.id.row_value)
            valueView.text = value()
            v.isClickable = true
            v.setOnClickListener {
                step?.invoke()
                valueView.text = value()
                after()
            }
            list.addView(v)
            rows.add(v)
            names.add(name)
            return v
        }

        fun restyle() {
            val accent = Accent.color(activity)
            for (r in rows) Accent.styleEntry(r, accent)
        }

        /** Opens [screen] for the row [name] when [ok] says the TV has it; otherwise (or when it fails to start) the one-line hint. */
        fun lead(name: Int, screen: Intent, ok: OkAction) {
            if (ok == OkAction.OPEN_SCREEN && start(activity, screen)) {
                onLeft(name)
                return
            }
            Toast.makeText(activity, R.string.settings_not_on_tv, Toast.LENGTH_LONG).show()
        }

        val listenerScreen = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        fun nowPlayingPlan() = AccessRows.nowPlaying(listenerAccessGranted(activity), available(activity, listenerScreen), prefs.nowPlaying())

        val writeScreen = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + activity.packageName))
        fun ambientAfterPlan() = AccessRows.ambientAfter(IdleTime.canWrite(activity), available(activity, writeScreen), IdleTime.minutes(activity))
        val dreamScreen = Intent(Settings.ACTION_DREAM_SETTINGS)
        fun ambientScreenPlan() = AccessRows.ambientScreen(dreamChosen(activity), available(activity, dreamScreen))

        row(R.string.row_sky, { skyText(activity, prefs.get()) }, { prefs.set(SkyLogic.next(prefs.get())) }) { onChanged() }
        row(R.string.row_look, { activity.getString(lookName(prefs.look())) }, { prefs.setLook(LookChoice.next(prefs.look())) }) { onChanged() }
        row(R.string.row_glow, { activity.getString(glowName(prefs.glow())) }, { prefs.setGlow(GlowChoice.next(prefs.glow())) }) { onChanged() }
        row(R.string.row_accent, { activity.getString(accentName(prefs.accent())) }, { prefs.setAccent(AccentChoice.next(prefs.accent())) }) {
            restyle()
            onChanged()
        }
        row(R.string.row_motion, { activity.getString(if (prefs.motion()) R.string.motion_on else R.string.motion_off) }, { prefs.setMotion(!prefs.motion()) }) { onChanged() }
        row(R.string.row_now_playing, { activity.getString(nowPlayingPlan().shows?.let { nowPlayingName(it) } ?: R.string.settings_needs_access) }, {
            val plan = nowPlayingPlan()
            if (plan.ok == OkAction.STEP) prefs.setNowPlaying(NowPlayingMode.next(prefs.nowPlaying())) else lead(R.string.row_now_playing, listenerScreen, plan.ok)
        }) { onChanged() }
        row(R.string.row_ambient_photos, { activity.getString(if (prefs.ambientPhotos()) R.string.motion_on else R.string.motion_off) }, { prefs.setAmbientPhotos(!prefs.ambientPhotos()) }) {}
        row(R.string.row_ambient_screen, { activity.getString(if (ambientScreenPlan().shows == true) R.string.motion_on else R.string.motion_off) }, {
            lead(R.string.row_ambient_screen, dreamScreen, ambientScreenPlan().ok)
        }) {}
        row(R.string.row_ambient_after, { idleText(activity, ambientAfterPlan().shows) }, {
            val plan = ambientAfterPlan()
            if (plan.ok == OkAction.STEP) IdleTime.step(activity) else lead(R.string.row_ambient_after, writeScreen, plan.ok)
        }) {}
        var locationRow: View? = null
        locationRow = row(R.string.row_location, { PlaceStore.saved(activity)?.name ?: activity.getString(R.string.location_not_set) }, null) {
            LocationPanel.show(activity) { place ->
                locationRow?.findViewById<TextView>(R.id.row_value)?.text = place.name
                locationRow?.requestFocus()
                onPlaceChanged()
            }
        }
        row(R.string.row_tv_settings, { "" }, null) {
            dialog.dismiss()
            onTvSettings()
        }
        restyle()
        dialog.show()
        (rows.getOrNull(names.indexOf(focus)) ?: rows.first()).requestFocus()
        return dialog
    }

    /** True when an activity on this TV answers [intent]; false on any failure. */
    private fun available(activity: Activity, intent: Intent): Boolean = try {
        activity.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null
    } catch (_: RuntimeException) {
        false
    }

    /** Starts [intent]; false when the TV has no such screen or refuses it. */
    private fun start(activity: Activity, intent: Intent): Boolean = try {
        activity.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    /** True when the TV's screensaver is Twilight's ambient screen (the secure setting is only read; that needs no permission); false on any failure. */
    private fun dreamChosen(activity: Activity): Boolean = try {
        val dream = ComponentName(activity, AmbientDream::class.java)
        AccessRows.namesDream(
            Settings.Secure.getString(activity.contentResolver, AccessRows.SCREENSAVER_SETTING),
            dream.flattenToString(), dream.flattenToShortString(),
        )
    } catch (_: RuntimeException) {
        false
    }

    /** The idle time for [m] minutes; null: the permission is missing. */
    private fun idleText(activity: Activity, m: Int?): String {
        if (m == null) return activity.getString(R.string.ambient_after_no_permission)
        return if (m == 60) activity.getString(R.string.ambient_after_hour) else activity.getString(R.string.ambient_after_minutes, m)
    }

    private fun skyText(activity: Activity, c: SkyChoice): String {
        if (c == SkyChoice.AUTO) {
            val cal = Calendar.getInstance()
            val w = Weather.lastStored(activity)
            val sky = SkyLogic.resolve(c, cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE), w?.sunriseMin, w?.sunsetMin)
            return activity.getString(R.string.sky_auto_resolved, activity.getString(skyName(sky)))
        }
        return activity.getString(
            when (c) {
                SkyChoice.DUSK -> R.string.sky_dusk
                SkyChoice.NIGHT -> R.string.sky_night
                SkyChoice.DAWN -> R.string.sky_dawn
                else -> R.string.sky_dark
            },
        )
    }

    private fun skyName(s: Sky): Int = when (s) {
        Sky.DUSK -> R.string.sky_dusk
        Sky.NIGHT -> R.string.sky_night
        Sky.DAWN -> R.string.sky_dawn
        Sky.DARK -> R.string.sky_dark
        Sky.TWILIGHT -> R.string.sky_twilight
        Sky.GOLDEN -> R.string.sky_golden
    }

    private fun glowName(g: GlowChoice): Int = when (g) {
        GlowChoice.OFF -> R.string.glow_off
        GlowChoice.SOFT -> R.string.glow_soft
        GlowChoice.NORMAL -> R.string.glow_normal
        GlowChoice.STRONG -> R.string.glow_strong
    }

    private fun nowPlayingName(m: NowPlayingMode): Int = when (m) {
        NowPlayingMode.CARD -> R.string.now_playing_card
        NowPlayingMode.TILE -> R.string.now_playing_tile
        NowPlayingMode.BOTH -> R.string.now_playing_both
        NowPlayingMode.OFF -> R.string.now_playing_off
    }

    private fun lookName(l: LookChoice): Int = when (l) {
        LookChoice.DEEP -> R.string.look_deep
        LookChoice.BRIGHT -> R.string.look_bright
        LookChoice.VIVID -> R.string.look_vivid
    }

    private fun accentName(a: AccentChoice): Int = when (a) {
        AccentChoice.WARM -> R.string.accent_warm
        AccentChoice.ICE -> R.string.accent_ice
        AccentChoice.AMBER -> R.string.accent_amber
    }
}
