package dev.sakwala.twilight.apps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppLookTest {
    private fun look(pkg: String, cat: Int = -1, label: String = "Thing") = AppLooks.choose(pkg, cat, label)

    @Test
    fun knownPackagesGetGlyphAndRow() {
        assertEquals(AppLook(Glyph.VIDEO_CAMERA, null, KnownRow.YOUTUBE), look("com.google.android.youtube.tv"))
        assertEquals(AppLook(Glyph.CLAPPER, null, KnownRow.NETFLIX), look("com.netflix.mediaclient"))
        assertEquals(AppLook(Glyph.POPCORN, null, KnownRow.PRIME), look("com.amazon.amazonvideo.livingroom"))
        assertEquals(AppLook(Glyph.MONITOR, null, KnownRow.APPLE_TV), look("com.apple.atve.androidtv.appletv"))
        assertEquals(AppLook(Glyph.MUSIC, null, KnownRow.SPOTIFY), look("com.spotify.tv.android"))
        assertEquals(AppLook(Glyph.PLAY_CIRCLE, null, KnownRow.DIALOG), look("com.dialog.app.atv"))
        assertEquals(AppLook(Glyph.RADIO, null, KnownRow.RADIO_FM), look("com.radio.fmradio"))
    }

    @Test
    fun glyphOnlyPackagesHaveNoRow() {
        for ((pkg, g) in listOf(
            "com.android.vending" to Glyph.BAG, "zeasn.open.technical.tv.store" to Glyph.BAG,
            "com.android.chrome" to Glyph.GLOBE, "com.android.settings" to Glyph.GEAR,
            "com.vendor.tvsettings" to Glyph.GEAR, "com.hisilicon.explorer" to Glyph.FOLDER,
            "com.hisilicon.higallery" to Glyph.IMAGE, "com.ionitech.airscreen" to Glyph.CAST,
            "com.hisilicon.miracast" to Glyph.CAST,
        )) {
            assertEquals(pkg, AppLook(g, null, null), look(pkg))
        }
    }

    @Test
    fun addedFirstRunAppsHaveAGlyphAndNoRow() {
        for ((pkg, g) in listOf(
            "com.disney.disneyplus" to Glyph.CLAPPER, "com.plexapp.android" to Glyph.PLAY_CIRCLE,
            "org.jellyfin.androidtv" to Glyph.PLAY_CIRCLE, "org.xbmc.kodi" to Glyph.TV,
            "org.videolan.vlc" to Glyph.PLAY_CIRCLE, "tv.twitch.android.app" to Glyph.VIDEO_CAMERA,
            "com.google.android.youtube.tvmusic" to Glyph.MUSIC,
        )) {
            assertEquals(pkg, AppLook(g, null, null), look(pkg, cat = 0))
        }
    }

    @Test
    fun packageBeatsCategory() {
        assertEquals(Glyph.GLOBE, look("com.android.chrome", cat = 0).glyph)
        assertEquals(Glyph.VIDEO_CAMERA, look("com.google.android.youtube.tv", cat = 0).glyph)
    }

    @Test
    fun categoryDecidesWhenPackageIsUnknown() {
        assertEquals(Glyph.PLAY_CIRCLE, look("a.b", cat = 2).glyph)
        assertEquals(Glyph.MUSIC, look("a.b", cat = 1).glyph)
        assertEquals(Glyph.GAMEPAD, look("a.b", cat = 0).glyph)
        assertEquals(Glyph.IMAGE, look("a.b", cat = 3).glyph)
        for (c in listOf(4, 5, 6, 7)) assertEquals(Glyph.APP, look("a.b", cat = c).glyph)
        assertNull(look("a.b", cat = 2).row)
    }

    @Test
    fun otherwiseTheFirstLetterOrDigitUpperCased() {
        assertEquals(AppLook(null, 'F', null), look("a.b", label = "fooTV"))
        assertEquals(AppLook(null, '4', null), look("a.b", label = "  4Play"))
        assertEquals(AppLook(null, 'M', null), look("a.b", label = "-- my app", cat = -1))
        assertEquals(AppLook(null, 'M', null), look("a.b", label = "my", cat = 8))
    }

    @Test
    fun noLetterAtAllGivesTheGenericGlyph() {
        assertEquals(AppLook(Glyph.APP, null, null), look("a.b", label = "***"))
        assertEquals(AppLook(Glyph.APP, null, null), look("a.b", label = ""))
    }
}
