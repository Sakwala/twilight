package dev.sakwala.twilight.media

import dev.sakwala.twilight.home.NowPlayingMode

/** What the rules need to know about one active media session. */
data class SessionInfo(val title: String?, val playing: Boolean)

/** The three lines of the hero text. */
data class HeroText(val kicker: String, val name: String, val sub: String)

/** Rules of the now-playing card, the tile mark and the hero lines. Pure, so they run on the JVM. */
object NowPlayingRules {
    /** About how many characters of the title fit on the chip. */
    const val TITLE_MAX = 22

    private const val ELLIPSIS = "…"
    private val SPACES = Regex("\\s+")

    /**
     * The title on one line in at most [max] characters: runs of white space become one space; a longer title is cut
     * at the last word break in its second half (or else mid-word) and ends in an ellipsis.
     */
    fun shorten(title: String, max: Int = TITLE_MAX): String {
        val t = title.trim().replace(SPACES, " ")
        if (t.length <= max) return t
        var cut = t.substring(0, max - 1)
        val space = cut.lastIndexOf(' ')
        if (space >= max / 2) cut = cut.substring(0, space)
        // Never leave half of a character that takes two chars (emoji and the like).
        if (cut.isNotEmpty() && Character.isHighSurrogate(cut.last())) cut = cut.dropLast(1)
        return cut.trimEnd() + ELLIPSIS
    }

    /**
     * Which session the chip shows, by index in [sessions] (the system's order, most recent first), or -1 for none:
     * the first one that is playing and has a title, or else the first one that has a title.
     */
    fun pick(sessions: List<SessionInfo>): Int {
        val titled = sessions.indices.filter { !sessions[it].title.isNullOrBlank() }
        return titled.firstOrNull { sessions[it].playing } ?: titled.firstOrNull() ?: -1
    }

    /** The hero's sub line: the artist when the session names one, or else the label of the app that plays. */
    fun heroSub(artist: String?, appLabel: String?): String =
        artist?.trim()?.takeIf { it.isNotEmpty() } ?: appLabel?.trim().orEmpty()

    /** True: [mode] shows the card in the bottom-right corner (card and both). */
    fun showsCard(mode: NowPlayingMode): Boolean = mode == NowPlayingMode.CARD || mode == NowPlayingMode.BOTH

    /** True: [mode] marks the playing app's home-row tile (on the tile and both). */
    fun showsTile(mode: NowPlayingMode): Boolean = mode == NowPlayingMode.TILE || mode == NowPlayingMode.BOTH

    /** True: the remote's play and pause keys act on the session on the home screen (every mode but off). */
    fun keysAct(mode: NowPlayingMode): Boolean = mode != NowPlayingMode.OFF

    /**
     * How much of the progress line is drawn, 0..1, or null (hidden) when the duration or the position is unknown.
     * While playing, the position moves on from when it was reported ([reportedAtMs], same clock as [nowMs]) at [speed].
     */
    fun progress(positionMs: Long, reportedAtMs: Long, speed: Float, playing: Boolean, durationMs: Long, nowMs: Long): Float? {
        if (durationMs <= 0L || positionMs < 0L) return null
        val moved = if (playing && reportedAtMs > 0L && nowMs > reportedAtMs && speed > 0f) ((nowMs - reportedAtMs) * speed).toLong() else 0L
        return ((positionMs + moved).toDouble() / durationMs).toFloat().coerceIn(0f, 1f)
    }

    /** Index of the home-row tile (by package, in row order) that carries the equaliser mark, or -1. */
    fun markedTile(mode: NowPlayingMode, packages: List<String>, playingPackage: String?): Int =
        if (!showsTile(mode) || playingPackage == null) -1 else packages.indexOf(playingPackage)

    /** The hero while the card is focused: kicker, title, and the artist or else the app's label. */
    fun cardHero(kicker: String, media: NowPlayingState): HeroText = HeroText(kicker, media.title, heroSub(media.artist, media.appLabel))

    /** The hero while a home-row tile is focused: the now-playing lines when that tile carries the mark, or else the app's name. */
    fun tileHero(mode: NowPlayingMode, tilePackage: String?, label: String, appsKicker: String, mediaKicker: String, media: NowPlayingState?): HeroText =
        if (media != null && showsTile(mode) && tilePackage == media.packageName) cardHero(mediaKicker, media) else HeroText(appsKicker, label, "")

    /** Steps in one round of the playing equaliser. */
    const val EQ_STEPS = 12

    /** Most height changes of the equaliser a second. */
    const val EQ_MAX_PER_SECOND = 8

    /** How long one round of [EQ_STEPS] lasts: six changes a second, under [EQ_MAX_PER_SECOND]. */
    const val EQ_ROUND_MS = EQ_STEPS * 1000L / 6

    private val PAUSED = floatArrayOf(0.55f, 1f, 0.35f)
    private val PLAYING = arrayOf(
        floatArrayOf(0.55f, 1f, 0.35f), floatArrayOf(0.8f, 0.6f, 0.5f), floatArrayOf(1f, 0.4f, 0.7f),
        floatArrayOf(0.7f, 0.55f, 1f), floatArrayOf(0.45f, 0.85f, 0.75f), floatArrayOf(0.3f, 1f, 0.5f),
        floatArrayOf(0.6f, 0.75f, 0.3f), floatArrayOf(0.9f, 0.45f, 0.55f), floatArrayOf(0.65f, 0.3f, 0.9f),
        floatArrayOf(0.4f, 0.65f, 0.7f), floatArrayOf(0.5f, 0.9f, 0.4f), floatArrayOf(0.35f, 0.7f, 0.6f),
    )

    /** Heights of the three equaliser bars as fractions of the full height: fixed while paused, step [step] of the round while playing. Do not change the array. */
    fun eqBars(playing: Boolean, step: Int): FloatArray =
        if (!playing) PAUSED else PLAYING[Math.floorMod(step, EQ_STEPS)]
}
