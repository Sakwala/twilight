package dev.sakwala.twilight.media

import dev.sakwala.twilight.apps.AppLooks
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayRulesTest {
    private fun offers(pkg: String, category: Int = -1, label: String = "X") =
        PlayRules.offersPlay(AppLooks.choose(pkg, category, label).glyph)

    @Test
    fun mediaAppsOfferPlay() {
        assertTrue(offers("com.spotify.tv.android"))
        assertTrue(offers("com.google.android.youtube.tvmusic"))
        assertTrue(offers("com.google.android.youtube.tv"))
        assertTrue(offers("some.unknown.player", category = 1))
    }

    @Test
    fun otherAppsDoNot() {
        assertFalse(offers("com.android.vending"))
        assertFalse(offers("com.android.tv.settings"))
        assertFalse(offers("some.unknown.tool", label = "Tool"))
    }

    @Test
    fun aPlayRequestExpires() {
        assertTrue(PlayRules.stillWanted(10_000, 5_000, 30_000))
        assertFalse(PlayRules.stillWanted(40_001, 10_000, 30_000))
        assertFalse(PlayRules.stillWanted(1_000, 5_000, 30_000))
    }
}
