package dev.sakwala.twilight.apps

import dev.sakwala.twilight.R

/** The vector drawable of each glyph. */
object GlyphRes {
    fun of(g: Glyph): Int = when (g) {
        Glyph.VIDEO_CAMERA -> R.drawable.ic_glyph_video_camera
        Glyph.CLAPPER -> R.drawable.ic_glyph_clapper
        Glyph.POPCORN -> R.drawable.ic_glyph_popcorn
        Glyph.MONITOR -> R.drawable.ic_glyph_monitor
        Glyph.MUSIC -> R.drawable.ic_glyph_music
        Glyph.PLAY_CIRCLE -> R.drawable.ic_glyph_play_circle
        Glyph.RADIO -> R.drawable.ic_glyph_radio
        Glyph.GAMEPAD -> R.drawable.ic_glyph_gamepad
        Glyph.GLOBE -> R.drawable.ic_glyph_globe
        Glyph.BAG -> R.drawable.ic_glyph_bag
        Glyph.GEAR -> R.drawable.ic_glyph_gear
        Glyph.TV -> R.drawable.ic_glyph_tv
        Glyph.FOLDER -> R.drawable.ic_glyph_folder
        Glyph.IMAGE -> R.drawable.ic_glyph_image
        Glyph.CAST -> R.drawable.ic_glyph_cast
        Glyph.APP -> R.drawable.ic_glyph_app
    }
}
