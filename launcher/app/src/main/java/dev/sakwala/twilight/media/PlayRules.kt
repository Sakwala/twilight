package dev.sakwala.twilight.media

import dev.sakwala.twilight.apps.Glyph

/** Pure rules of the tile menu's "Play" entry; no Android types, so they run on the JVM. */
object PlayRules {
    private val mediaGlyphs = setOf(
        Glyph.VIDEO_CAMERA, Glyph.CLAPPER, Glyph.POPCORN, Glyph.MONITOR, Glyph.MUSIC, Glyph.PLAY_CIRCLE, Glyph.RADIO, Glyph.TV,
    )

    /** "Play" is offered for apps that play music or video: those Twilight draws with a media [glyph]. */
    fun offersPlay(glyph: Glyph?): Boolean = glyph in mediaGlyphs

    /** Whether a play request made at [askedAt] is still to be honoured at [now] (both on the same clock, in ms). */
    fun stillWanted(now: Long, askedAt: Long, waitMs: Long): Boolean = (now - askedAt) in 0..waitMs
}
