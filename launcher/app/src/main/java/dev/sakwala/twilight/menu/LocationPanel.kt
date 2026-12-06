package dev.sakwala.twilight.menu

import android.app.Activity
import android.app.Dialog
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import dev.sakwala.twilight.R
import dev.sakwala.twilight.home.Accent
import dev.sakwala.twilight.weather.Place
import dev.sakwala.twilight.weather.PlaceLogic
import dev.sakwala.twilight.weather.PlaceStore
import dev.sakwala.twilight.weather.WeatherClient
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Picks the town the weather is shown for, with the remote alone: a letter grid types a name, each
 * letter from the third on searches Open-Meteo's place index, and the matches appear underneath.
 * The last line guesses the place from the internet address instead. OK on a match saves it and
 * closes; Back closes without a change. Its own letter grid, because the TV's keyboard is a phone
 * keyboard that the remote cannot drive.
 */
object LocationPanel {
    private val KEY_ROWS = listOf("ABCDEFG", "HIJKLMN", "OPQRSTU", "VWXYZ \b")

    fun show(activity: Activity, onPicked: (Place) -> Unit): Dialog {
        val dialog = Dialog(activity, R.style.Theme_Twilight_Menu)
        dialog.setContentView(R.layout.location_panel)
        val queryView = dialog.findViewById<TextView>(R.id.location_query)
        val keys = dialog.findViewById<LinearLayout>(R.id.location_keys)
        val results = dialog.findViewById<LinearLayout>(R.id.location_results)
        val detect = dialog.findViewById<TextView>(R.id.location_detect)
        val inflater = LayoutInflater.from(activity)
        val accent = Accent.color(activity)
        val worker: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "twilight-place") }
        var query = ""
        var generation = 0
        var closed = false

        fun pick(place: Place) {
            PlaceStore.save(activity, place)
            dialog.dismiss()
            onPicked(place)
        }

        fun note(text: Int) {
            results.removeAllViews()
            val v = inflater.inflate(R.layout.item_menu_entry, results as ViewGroup, false) as TextView
            v.setText(text)
            v.isFocusable = false
            v.setTextColor(activity.resources.getColor(R.color.text_secondary, null))
            results.addView(v)
        }

        fun showResults(found: List<Place>) {
            results.removeAllViews()
            for (place in found) {
                val v = inflater.inflate(R.layout.item_menu_entry, results as ViewGroup, false) as TextView
                v.text = PlaceLogic.label(place)
                v.maxLines = 1
                v.ellipsize = android.text.TextUtils.TruncateAt.END
                Accent.styleEntry(v, accent)
                v.isClickable = true
                v.setOnClickListener { pick(place) }
                results.addView(v)
            }
        }

        /** Runs [fetch] off the main thread and hands its answer to [done] on it, unless something newer started or the panel closed. */
        fun <T> ask(fetch: () -> T, done: (T) -> Unit) {
            val mine = ++generation
            worker.execute {
                val answer = try { fetch() } catch (_: Throwable) { return@execute }
                results.post { if (!closed && mine == generation) done(answer) }
            }
        }

        fun search() {
            if (query.trim().length < PlaceLogic.MIN_QUERY) {
                generation++
                results.removeAllViews()
                return
            }
            note(R.string.location_searching)
            val url = PlaceLogic.searchUrl(query)
            ask({ WeatherClient.fetch(url, { closed }) {} }) { body ->
                when {
                    body == null -> note(R.string.location_no_answer)
                    else -> PlaceLogic.parseSearch(body).let { if (it.isEmpty()) note(R.string.location_none) else showResults(it) }
                }
            }
        }

        for (rowKeys in KEY_ROWS) {
            val row = LinearLayout(activity)
            row.orientation = LinearLayout.HORIZONTAL
            for (key in rowKeys) {
                val v = inflater.inflate(R.layout.item_location_key, row, false) as TextView
                v.text = when (key) {
                    ' ' -> activity.getString(R.string.location_key_space)
                    PlaceLogic.BACKSPACE -> activity.getString(R.string.location_key_delete)
                    else -> key.toString()
                }
                Accent.styleEntry(v, accent)
                v.setOnClickListener {
                    val next = PlaceLogic.type(query, key)
                    if (next != query) {
                        query = next
                        queryView.text = query
                        search()
                    }
                }
                row.addView(v)
            }
            keys.addView(row)
        }

        Accent.styleEntry(detect, accent)
        detect.setOnClickListener {
            note(R.string.location_searching)
            ask({ PlaceLogic.parseDetect(WeatherClient.fetch(PlaceLogic.DETECT_URL, { closed }) {}) }) { place ->
                if (place == null) note(R.string.location_no_answer) else showResults(listOf(place))
            }
        }

        dialog.setOnDismissListener {
            closed = true
            worker.shutdownNow()
        }
        dialog.show()
        (keys.getChildAt(0) as ViewGroup).getChildAt(0).requestFocus()
        return dialog
    }
}
