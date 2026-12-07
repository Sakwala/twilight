package dev.sakwala.twilight.home

import android.content.res.Resources
import android.widget.TextView
import dev.sakwala.twilight.R

/** Wears [SkyLook]'s text rule for a look on the text that sits on the sky (home screen and ambient screen). */
object SkyText {
    /**
     * [primary] (white already) and [secondary] text on [look]: on Bright and Vivid the secondary lines turn full white
     * and all of them get the soft navy shadow so they hold over a white cloud; on Deep the layout's colours, no shadow.
     */
    fun apply(res: Resources, look: LookChoice, primary: List<TextView?>, secondary: List<TextView?>) {
        val shadow = SkyLook.textShadow(look)
        val radius = res.getDimension(R.dimen.sky_text_shadow_radius)
        val dy = res.getDimension(R.dimen.sky_text_shadow_dy)
        for (v in primary + secondary) {
            if (v == null) continue
            if (shadow == 0) v.setShadowLayer(0f, 0f, 0f, 0) else v.setShadowLayer(radius, 0f, dy, shadow)
        }
        val color = if (look.steps == null) res.getColor(R.color.text_secondary, null) else SkyLook.secondaryText(look)
        for (v in secondary) v?.setTextColor(color)
    }
}
