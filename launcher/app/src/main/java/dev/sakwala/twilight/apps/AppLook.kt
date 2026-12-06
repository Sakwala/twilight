package dev.sakwala.twilight.apps

/** The one-colour line glyphs a tile can show. */
enum class Glyph { VIDEO_CAMERA, CLAPPER, POPCORN, MONITOR, MUSIC, PLAY_CIRCLE, RADIO, GAMEPAD, GLOBE, BAG, GEAR, TV, FOLDER, IMAGE, CAST, APP }

/** The design's colour rows for the apps it names; their colours live in resources. */
enum class KnownRow { YOUTUBE, NETFLIX, PRIME, APPLE_TV, SPOTIFY, DIALOG, RADIO_FM }

/**
 * What a tile draws for one app: a [glyph], or when that is null the [letter]; and the colour [row] when the app is one
 * the design names (null: the colours come from the app's icon).
 */
data class AppLook(val glyph: Glyph?, val letter: Char?, val row: KnownRow?)

/** Pure choice of glyph and colour row; no Android calls so it runs on the JVM. */
object AppLooks {
    // Values of android.content.pm.ApplicationInfo.CATEGORY_*; -1 is undefined.
    private const val CAT_GAME = 0
    private const val CAT_AUDIO = 1
    private const val CAT_VIDEO = 2
    private const val CAT_IMAGE = 3
    private const val CAT_SOCIAL = 4
    private const val CAT_NEWS = 5
    private const val CAT_MAPS = 6
    private const val CAT_PRODUCTIVITY = 7

    private val known: Map<String, Pair<Glyph, KnownRow>> = mapOf(
        "com.google.android.youtube.tv" to (Glyph.VIDEO_CAMERA to KnownRow.YOUTUBE),
        "com.netflix.mediaclient" to (Glyph.CLAPPER to KnownRow.NETFLIX),
        "com.amazon.amazonvideo.livingroom" to (Glyph.POPCORN to KnownRow.PRIME),
        "com.apple.atve.androidtv.appletv" to (Glyph.MONITOR to KnownRow.APPLE_TV),
        "com.spotify.tv.android" to (Glyph.MUSIC to KnownRow.SPOTIFY),
        "com.dialog.app.atv" to (Glyph.PLAY_CIRCLE to KnownRow.DIALOG),
        "com.radio.fmradio" to (Glyph.RADIO to KnownRow.RADIO_FM),
    )

    private val glyphOnly: Map<String, Glyph> = mapOf(
        "com.google.android.youtube.tvmusic" to Glyph.MUSIC,
        "com.android.vending" to Glyph.BAG,
        "zeasn.open.technical.tv.store" to Glyph.BAG,
        "com.android.chrome" to Glyph.GLOBE,
        "com.hisilicon.explorer" to Glyph.FOLDER,
        "com.hisilicon.higallery" to Glyph.IMAGE,
        "com.ionitech.airscreen" to Glyph.CAST,
        "com.hisilicon.miracast" to Glyph.CAST,
        "com.disney.disneyplus" to Glyph.CLAPPER,
        "com.plexapp.android" to Glyph.PLAY_CIRCLE,
        "org.jellyfin.androidtv" to Glyph.PLAY_CIRCLE,
        "org.xbmc.kodi" to Glyph.TV,
        "org.videolan.vlc" to Glyph.PLAY_CIRCLE,
        "tv.twitch.android.app" to Glyph.VIDEO_CAMERA,
    )

    /** First match wins: known package, then declared [category], then the first letter of [label]. */
    fun choose(packageName: String, category: Int, label: String): AppLook {
        known[packageName]?.let { return AppLook(it.first, null, it.second) }
        glyphOnly[packageName]?.let { return AppLook(it, null, null) }
        if (packageName.endsWith(".settings") || packageName.endsWith(".tvsettings")) return AppLook(Glyph.GEAR, null, null)
        val byCategory = when (category) {
            CAT_VIDEO -> Glyph.PLAY_CIRCLE
            CAT_AUDIO -> Glyph.MUSIC
            CAT_GAME -> Glyph.GAMEPAD
            CAT_IMAGE -> Glyph.IMAGE
            CAT_NEWS, CAT_SOCIAL, CAT_PRODUCTIVITY, CAT_MAPS -> Glyph.APP
            else -> null
        }
        if (byCategory != null) return AppLook(byCategory, null, null)
        val letter = label.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()
        return if (letter != null) AppLook(null, letter, null) else AppLook(Glyph.APP, null, null)
    }
}
