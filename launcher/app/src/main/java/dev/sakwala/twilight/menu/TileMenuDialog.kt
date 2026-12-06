package dev.sakwala.twilight.menu

import android.app.Activity
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import dev.sakwala.twilight.R
import dev.sakwala.twilight.home.Accent

/** A small focusable panel listing [MenuEntry] lines. Back closes it. Styled from resources. */
object TileMenuDialog {
    fun show(activity: Activity, title: String, entries: List<MenuEntry>, onPick: (MenuAction) -> Unit): Dialog {
        val dialog = Dialog(activity, R.style.Theme_Twilight_Menu)
        dialog.setContentView(R.layout.menu_panel)
        dialog.findViewById<TextView>(R.id.menu_title).text = title
        val list = dialog.findViewById<LinearLayout>(R.id.menu_list)
        val inflater = LayoutInflater.from(activity)
        var first: View? = null
        for (entry in entries) {
            val v = inflater.inflate(R.layout.item_menu_entry, list as ViewGroup, false) as TextView
            v.setText(labelOf(entry.action))
            Accent.styleEntry(v, Accent.color(activity))
            v.isEnabled = entry.enabled
            v.isFocusable = entry.enabled
            v.isClickable = entry.enabled
            if (entry.enabled) {
                if (first == null) first = v
                v.setOnClickListener {
                    dialog.dismiss()
                    onPick(entry.action)
                }
            }
            list.addView(v)
        }
        dialog.show()
        first?.requestFocus()
        return dialog
    }

    /** Opens the system's page about [packageName]. */
    fun openAppInfo(activity: Activity, packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            activity.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
        } catch (_: SecurityException) {
        }
    }

    private fun labelOf(a: MenuAction): Int = when (a) {
        MenuAction.PLAY -> R.string.menu_play
        MenuAction.CLOSE -> R.string.menu_close
        MenuAction.MOVE_LEFT -> R.string.menu_move_left
        MenuAction.MOVE_RIGHT -> R.string.menu_move_right
        MenuAction.REMOVE_FROM_HOME -> R.string.menu_remove_from_home
        MenuAction.ADD_TO_HOME -> R.string.menu_add_to_home
        MenuAction.HIDE -> R.string.menu_hide
        MenuAction.UNHIDE -> R.string.menu_unhide
        MenuAction.APP_INFO -> R.string.menu_app_info
    }
}
