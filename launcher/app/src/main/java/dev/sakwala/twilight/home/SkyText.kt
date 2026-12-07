package dev.sakwala.twilight.home

import android.content.res.Resources
import android.widget.TextView
import dev.sakwala.twilight.R

/** Wears [SkyLook]'s text rule for a look on the text that sits on the sky (home screen and ambient screen). */
object SkyText {
    /**
     * [primary] (white already) and [secondary] text on [look]: on Bright and Vivid the secondary lines turn full white
     * and all of them get the soft navy shadow so they hold over a white cloud; on Deep the layout's colours, no shadow.
     * The [hero] texts (also in [primary] or [secondary]) get the stronger [SkyLook.HERO_SHADOW] on every look instead.
     */
    fun apply(res: Resources, look: LookChoice, primary: List<TextView?>, secondary: List<TextView?>, hero: List<TextView?> = emptyList()) {
        val shadow = SkyLook.textShadow(look)
        val radius = res.getDimension(R.dimen.sky_text_shadow_radius)
        val dy = res.getDimension(R.dimen.sky_text_shadow_dy)
        val heroRadius = res.getDimension(R.dimen.sky_hero_shadow_radius)
        val heroDy = res.getDimension(R.dimen.sky_hero_shadow_dy)
        for (v in primary + secondary) {
            if (v == null) continue
            when {
                v in hero -> v.setShadowLayer(heroRadius, 0f, heroDy, SkyLook.HERO_SHADOW)
                shadow == 0 -> v.setShadowLayer(0f, 0f, 0f, 0)
                else -> v.setShadowLayer(radius, 0f, dy, shadow)
            }
        }
        val color = if (look.steps == null) res.getColor(R.color.text_secondary, null) else SkyLook.secondaryText(look)
        for (v in secondary) v?.setTextColor(color)
    }
}
