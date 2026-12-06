package dev.sakwala.twilight.menu

import android.app.Activity
import android.app.Dialog
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import dev.sakwala.twilight.R
import dev.sakwala.twilight.home.Accent

/**
 * The first-run question before the place is looked up from the internet address, in the tile
 * menu's panel: a title, one sentence, "Find my town" (focused) and "Not now". [onAnswer] gets true
 * for "Find my town", false for "Not now" or Back. Dismissing it without an answer (the screen
 * stopping) calls nothing.
 */
object PlaceAskDialog {
    fun show(activity: Activity, onAnswer: (Boolean) -> Unit): Dialog {
        val dialog = Dialog(activity, R.style.Theme_Twilight_Menu)
        dialog.setContentView(R.layout.menu_panel)
        dialog.findViewById<TextView>(R.id.menu_title).setText(R.string.place_ask_title)
        val list = dialog.findViewById<LinearLayout>(R.id.menu_list)
        val inflater = LayoutInflater.from(activity)
        val accent = Accent.color(activity)

        val body = inflater.inflate(R.layout.item_menu_entry, list as ViewGroup, false) as TextView
        body.setText(R.string.place_ask_body)
        body.isFocusable = false
        body.setTextColor(activity.resources.getColor(R.color.text_secondary, null))
        list.addView(body)

        var first: TextView? = null
        for ((label, yes) in listOf(R.string.place_ask_yes to true, R.string.place_ask_no to false)) {
            val v = inflater.inflate(R.layout.item_menu_entry, list, false) as TextView
            v.setText(label)
            Accent.styleEntry(v, accent)
            v.setOnClickListener {
                dialog.dismiss()
                onAnswer(yes)
            }
            if (first == null) first = v
            list.addView(v)
        }
        dialog.setOnCancelListener { onAnswer(false) }
        dialog.show()
        first?.requestFocus()
        return dialog
    }
}
