package dev.sakwala.twilight.home

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.StateSet
import android.view.View
import androidx.core.content.res.ResourcesCompat
import dev.sakwala.twilight.R

/** The user's accent colour and glow strength as saved, and the focus looks that use the accent. Built in code because the colour can change while the screen is up. */
object Accent {
    fun colorOf(context: Context, choice: AccentChoice): Int = context.resources.getColor(
        when (choice) {
            AccentChoice.WARM -> R.color.accent_warm
            AccentChoice.ICE -> R.color.accent_ice
            AccentChoice.AMBER -> R.color.accent_amber
        }, null,
    )

    /** The saved accent colour. */
    fun color(context: Context): Int = colorOf(context, SkyPrefs(context).accent())

    fun strengthOf(context: Context, choice: GlowChoice): Float = ResourcesCompat.getFloat(
        context.resources,
        when (choice) {
            GlowChoice.OFF -> R.dimen.glow_strength_off
            GlowChoice.SOFT -> R.dimen.glow_strength_soft
            GlowChoice.NORMAL -> R.dimen.glow_strength_normal
            GlowChoice.STRONG -> R.dimen.glow_strength_strong
        },
    )

    private fun focusedOr(focused: Drawable, idle: Drawable): Drawable = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), focused)
        addState(StateSet.WILD_CARD, idle)
    }

    private fun shape(oval: Boolean, fill: Int?, strokeWidth: Int, stroke: Int, radius: Float): Drawable = GradientDrawable().apply {
        this.shape = if (oval) GradientDrawable.OVAL else GradientDrawable.RECTANGLE
        if (!oval) cornerRadius = radius
        setColor(fill ?: 0)
        if (strokeWidth > 0) setStroke(strokeWidth, stroke)
    }

    /** Ring around a round button (the view's padding leaves the room), focused only. */
    fun styleRoundRing(v: View, accent: Int) {
        val r = v.resources
        v.background = focusedOr(shape(true, null, r.getDimensionPixelSize(R.dimen.ring_width), accent, 0f), shape(true, null, 0, 0, 0f))
    }

    /** The round button's face: accent when focused. */
    fun styleRoundFace(v: View, accent: Int) {
        val r = v.resources
        v.background = focusedOr(
            shape(true, accent, 0, 0, 0f),
            shape(true, r.getColor(R.color.round_fill, null), r.getDimensionPixelSize(R.dimen.edge_width), r.getColor(R.color.pill_edge, null), 0f),
        )
    }

    /** Ring around a chip, focused only. */
    fun styleChipRing(v: View, accent: Int) {
        val r = v.resources
        v.background = focusedOr(
            shape(false, null, r.getDimensionPixelSize(R.dimen.ring_width), accent, r.getDimension(R.dimen.chip_ring_radius)),
            shape(false, null, 0, 0, 0f),
        )
    }

    /** Ring around the now-playing card, focused only. */
    fun styleCardRing(v: View, accent: Int) {
        val r = v.resources
        v.background = focusedOr(
            shape(false, null, r.getDimensionPixelSize(R.dimen.ring_width), accent, r.getDimension(R.dimen.media_card_ring_radius)),
            shape(false, null, 0, 0, 0f),
        )
    }

    /** The now-playing card's face (and its cover): [fill] with rounded corners, optionally with the pill edge. */
    fun cardFace(v: View, fill: Int, edge: Boolean): Drawable {
        val r = v.resources
        return shape(false, fill, if (edge) r.getDimensionPixelSize(R.dimen.edge_width) else 0, r.getColor(R.color.pill_edge, null), r.getDimension(R.dimen.media_card_radius))
    }

    /** The chip's face: accent when focused. */
    fun styleChipFace(v: View, accent: Int) {
        val r = v.resources
        val radius = r.getDimension(R.dimen.chip_radius)
        v.background = focusedOr(
            shape(false, accent, 0, 0, radius),
            shape(false, r.getColor(R.color.pill_fill, null), r.getDimensionPixelSize(R.dimen.edge_width), r.getColor(R.color.pill_edge, null), radius),
        )
    }

    /** A line of a panel: accent fill and ring when focused. */
    fun styleEntry(v: View, accent: Int) {
        val r = v.resources
        v.background = focusedOr(
            shape(false, accent, r.getDimensionPixelSize(R.dimen.tile_ring_width), accent, r.getDimension(R.dimen.menu_entry_radius)),
            shape(false, null, 0, 0, 0f),
        )
    }
}
