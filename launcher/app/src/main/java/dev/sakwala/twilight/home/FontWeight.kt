package dev.sakwala.twilight.home

import android.widget.TextView

/**
 * Weights of the variable font `space_grotesk` (its default instance is the light 300), asked for in code.
 *
 * Android 8.x (API 26-27) TextView does not read the `android:fontVariationSettings` layout attribute (it is
 * honoured from API 28), so a title declared at 500 in XML drew at the font's default 300 there. The setter
 * [TextView.setFontVariationSettings] works from API 26, and on API 28+ setting the same value again is a no-op.
 */
object FontWeight {
    const val TITLE = 500

    fun set(view: TextView, wght: Int) {
        view.fontVariationSettings = "'wght' $wght"
    }
}
