package dev.sakwala.twilight.home

import org.junit.Assert.assertEquals
import org.junit.Test

class ChoicesTest {
    @Test
    fun skyStepsAutoDuskNightDawnDarkAuto() {
        var c = SkyChoice.AUTO
        val seen = ArrayList<SkyChoice>()
        repeat(5) { c = SkyLogic.next(c); seen.add(c) }
        assertEquals(listOf(SkyChoice.DUSK, SkyChoice.NIGHT, SkyChoice.DAWN, SkyChoice.DARK, SkyChoice.AUTO), seen)
    }

    @Test
    fun glowStepsOffSoftNormalStrongOff() {
        var c = GlowChoice.OFF
        val seen = ArrayList<GlowChoice>()
        repeat(4) { c = GlowChoice.next(c); seen.add(c) }
        assertEquals(listOf(GlowChoice.SOFT, GlowChoice.NORMAL, GlowChoice.STRONG, GlowChoice.OFF), seen)
    }

    @Test
    fun accentStepsWarmIceAmberWarm() {
        var c = AccentChoice.WARM
        val seen = ArrayList<AccentChoice>()
        repeat(3) { c = AccentChoice.next(c); seen.add(c) }
        assertEquals(listOf(AccentChoice.ICE, AccentChoice.AMBER, AccentChoice.WARM), seen)
    }

    @Test
    fun defaultsAndUnknownKeys() {
        assertEquals(GlowChoice.NORMAL, GlowChoice.parse(null))
        assertEquals(GlowChoice.NORMAL, GlowChoice.parse("zzz"))
        assertEquals(AccentChoice.WARM, AccentChoice.parse(null))
        assertEquals(AccentChoice.WARM, AccentChoice.parse("zzz"))
        for (g in GlowChoice.values()) assertEquals(g, GlowChoice.parse(g.key))
        for (a in AccentChoice.values()) assertEquals(a, AccentChoice.parse(a.key))
    }

    @Test
    fun nowPlayingStepsCardTileBothOffCard() {
        var c = NowPlayingMode.CARD
        val seen = ArrayList<NowPlayingMode>()
        repeat(4) { c = NowPlayingMode.next(c); seen.add(c) }
        assertEquals(listOf(NowPlayingMode.TILE, NowPlayingMode.BOTH, NowPlayingMode.OFF, NowPlayingMode.CARD), seen)
    }

    @Test
    fun nowPlayingDefaultsToBoth() {
        assertEquals(NowPlayingMode.BOTH, NowPlayingMode.parse(null))
        assertEquals(NowPlayingMode.BOTH, NowPlayingMode.parse("zzz"))
        for (m in NowPlayingMode.values()) assertEquals(m, NowPlayingMode.parse(m.key))
    }

    @Test
    fun lookStepsDeepBrightVividDeepAndDefaultsToBright() {
        var c = LookChoice.DEEP
        val seen = ArrayList<LookChoice>()
        repeat(3) { c = LookChoice.next(c); seen.add(c) }
        assertEquals(listOf(LookChoice.BRIGHT, LookChoice.VIVID, LookChoice.DEEP), seen)
        assertEquals(LookChoice.BRIGHT, LookChoice.parse(null))
        assertEquals(LookChoice.BRIGHT, LookChoice.parse("zzz"))
        for (l in LookChoice.values()) assertEquals(l, LookChoice.parse(l.key))
        assertEquals(null, LookChoice.DEEP.steps)
    }
}
