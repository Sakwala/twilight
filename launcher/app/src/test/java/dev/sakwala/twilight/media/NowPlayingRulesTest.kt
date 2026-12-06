package dev.sakwala.twilight.media

import dev.sakwala.twilight.home.NowPlayingMode
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NowPlayingRulesTest {
    @Test
    fun shortTitlesStayWhole() {
        assertEquals("Lofi beats", NowPlayingRules.shorten("Lofi beats"))
        assertEquals("1234567890123456789012", NowPlayingRules.shorten("1234567890123456789012"))
    }

    @Test
    fun whiteSpaceIsFoldedToOneLine() {
        assertEquals("Live at the Lionel Wendt", NowPlayingRules.shorten("  Live at\nthe   Lionel\tWendt ", 30))
    }

    @Test
    fun longTitlesAreCutAtAWordBreakWithAnEllipsis() {
        val out = NowPlayingRules.shorten("The Long and Winding Road to Kandy")
        assertEquals("The Long and Winding…", out)
        assertTrue(out.length <= NowPlayingRules.TITLE_MAX)
    }

    @Test
    fun aLongWordIsCutMidWord() {
        val out = NowPlayingRules.shorten("Supercalifragilisticexpialidocious")
        assertEquals("Supercalifragilistice\u2026", out)
        assertEquals(NowPlayingRules.TITLE_MAX, out.length)
    }

    @Test
    fun anEmojiIsNeverCutInHalf() {
        val title = "a".repeat(20) + "🎵" + "tail"
        val out = NowPlayingRules.shorten(title)
        assertEquals("a".repeat(20) + "…", out)
    }

    @Test
    fun aPlayingSessionWithATitleWins() {
        val s = listOf(SessionInfo("Paused show", false), SessionInfo(null, true), SessionInfo("Song", true))
        assertEquals(2, NowPlayingRules.pick(s))
    }

    @Test
    fun withNothingPlayingTheFirstTitledSessionWins() {
        val s = listOf(SessionInfo("  ", false), SessionInfo("Show", false), SessionInfo("Other", false))
        assertEquals(1, NowPlayingRules.pick(s))
    }

    @Test
    fun noSessionWithATitleShowsNothing() {
        assertEquals(-1, NowPlayingRules.pick(emptyList()))
        assertEquals(-1, NowPlayingRules.pick(listOf(SessionInfo(null, true), SessionInfo("", false))))
    }

    @Test
    fun heroSubIsTheArtistOrElseTheAppLabel() {
        assertEquals("Bathiya and Santhush", NowPlayingRules.heroSub(" Bathiya and Santhush ", "Spotify"))
        assertEquals("Spotify", NowPlayingRules.heroSub(null, "Spotify"))
        assertEquals("Spotify", NowPlayingRules.heroSub("  ", "Spotify"))
        assertEquals("", NowPlayingRules.heroSub(null, null))
    }

    private fun state(pkg: String = "com.spotify.tv.android", artist: String? = "Bathiya", playing: Boolean = true) =
        NowPlayingState("Song", artist, "Spotify", pkg, playing)

    @Test
    fun whichModeShowsWhat() {
        assertTrue(NowPlayingRules.showsCard(NowPlayingMode.CARD))
        assertTrue(NowPlayingRules.showsCard(NowPlayingMode.BOTH))
        assertFalse(NowPlayingRules.showsCard(NowPlayingMode.TILE))
        assertFalse(NowPlayingRules.showsCard(NowPlayingMode.OFF))
        assertTrue(NowPlayingRules.showsTile(NowPlayingMode.TILE))
        assertTrue(NowPlayingRules.showsTile(NowPlayingMode.BOTH))
        assertFalse(NowPlayingRules.showsTile(NowPlayingMode.CARD))
        assertFalse(NowPlayingRules.showsTile(NowPlayingMode.OFF))
        for (m in NowPlayingMode.values()) assertEquals(m != NowPlayingMode.OFF, NowPlayingRules.keysAct(m))
    }

    @Test
    fun progressIsPositionOverDuration() {
        assertEquals(0.25f, NowPlayingRules.progress(30_000, 1_000, 1f, false, 120_000, 99_000)!!, 1e-6f)
        assertEquals(0f, NowPlayingRules.progress(0, 0, 1f, false, 120_000, 0)!!, 1e-6f)
    }

    @Test
    fun whilePlayingProgressMovesOnFromTheReport() {
        // Reported at 10 s on the clock; one minute later at normal speed it is 60 s further.
        assertEquals(0.75f, NowPlayingRules.progress(30_000, 10_000, 1f, true, 120_000, 70_000)!!, 1e-6f)
        // Paused: it does not move.
        assertEquals(0.25f, NowPlayingRules.progress(30_000, 10_000, 1f, false, 120_000, 70_000)!!, 1e-6f)
        // Never past the end.
        assertEquals(1f, NowPlayingRules.progress(100_000, 10_000, 1f, true, 120_000, 900_000)!!, 1e-6f)
    }

    @Test
    fun progressIsHiddenWhenDurationOrPositionIsUnknown() {
        assertNull(NowPlayingRules.progress(30_000, 0, 1f, true, 0, 0))
        assertNull(NowPlayingRules.progress(30_000, 0, 1f, true, -1, 0))
        assertNull(NowPlayingRules.progress(-1, 0, 1f, true, 120_000, 0))
    }

    @Test
    fun theMarkGoesOnThePlayingAppsTileOnly() {
        val row = listOf("com.netflix", "com.spotify.tv.android", "com.youtube")
        assertEquals(1, NowPlayingRules.markedTile(NowPlayingMode.TILE, row, "com.spotify.tv.android"))
        assertEquals(1, NowPlayingRules.markedTile(NowPlayingMode.BOTH, row, "com.spotify.tv.android"))
        assertEquals(-1, NowPlayingRules.markedTile(NowPlayingMode.CARD, row, "com.spotify.tv.android"))
        assertEquals(-1, NowPlayingRules.markedTile(NowPlayingMode.OFF, row, "com.spotify.tv.android"))
        assertEquals(-1, NowPlayingRules.markedTile(NowPlayingMode.BOTH, row, "com.vlc"))
        assertEquals(-1, NowPlayingRules.markedTile(NowPlayingMode.BOTH, row, null))
    }

    @Test
    fun cardHeroIsKickerTitleAndArtistOrApp() {
        assertEquals(HeroText("NOW PLAYING", "Song", "Bathiya"), NowPlayingRules.cardHero("NOW PLAYING", state()))
        assertEquals(HeroText("NOW PLAYING", "Song", "Spotify"), NowPlayingRules.cardHero("NOW PLAYING", state(artist = null)))
    }

    @Test
    fun tileHeroShowsWhatPlaysOnlyOnTheMarkedTile() {
        val pkg = "com.spotify.tv.android"
        val playing = HeroText("NOW PLAYING", "Song", "Bathiya")
        val plain = HeroText("APPS", "Spotify", "")
        assertEquals(playing, NowPlayingRules.tileHero(NowPlayingMode.TILE, pkg, "Spotify", "APPS", "NOW PLAYING", state()))
        assertEquals(playing, NowPlayingRules.tileHero(NowPlayingMode.BOTH, pkg, "Spotify", "APPS", "NOW PLAYING", state()))
        assertEquals(plain, NowPlayingRules.tileHero(NowPlayingMode.CARD, pkg, "Spotify", "APPS", "NOW PLAYING", state()))
        assertEquals(plain, NowPlayingRules.tileHero(NowPlayingMode.BOTH, pkg, "Spotify", "APPS", "NOW PLAYING", null))
        assertEquals(HeroText("APPS", "Netflix", ""), NowPlayingRules.tileHero(NowPlayingMode.BOTH, "com.netflix", "Netflix", "APPS", "NOW PLAYING", state()))
    }

    @Test
    fun equaliserIsFixedWhilePausedAndMovesWhilePlaying() {
        assertArrayEquals(NowPlayingRules.eqBars(false, 0), NowPlayingRules.eqBars(false, 7), 0f)
        val paused = NowPlayingRules.eqBars(false, 0)
        assertTrue(paused.toSet().size == 3) // uneven
        var changes = 0
        for (s in 0 until NowPlayingRules.EQ_STEPS) {
            val bars = NowPlayingRules.eqBars(true, s)
            assertEquals(3, bars.size)
            for (b in bars) assertTrue(b > 0f && b <= 1f)
            if (!NowPlayingRules.eqBars(true, s + 1).contentEquals(bars)) changes++
        }
        assertEquals(NowPlayingRules.EQ_STEPS, changes)
        assertArrayEquals(NowPlayingRules.eqBars(true, 0), NowPlayingRules.eqBars(true, NowPlayingRules.EQ_STEPS), 0f)
        assertArrayEquals(NowPlayingRules.eqBars(true, NowPlayingRules.EQ_STEPS - 1), NowPlayingRules.eqBars(true, -1), 0f)
    }

    @Test
    fun equaliserChangesAtMostEightTimesASecond() {
        val perSecond = NowPlayingRules.EQ_STEPS * 1000.0 / NowPlayingRules.EQ_ROUND_MS
        assertTrue(perSecond <= NowPlayingRules.EQ_MAX_PER_SECOND)
    }
}
