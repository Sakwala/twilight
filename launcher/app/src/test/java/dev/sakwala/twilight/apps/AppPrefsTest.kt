package dev.sakwala.twilight.apps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppPrefsTest {
    private fun e(pkg: String, label: String) = AppEntry(pkg, ".Main", label, true)
    private val all = listOf(e("p.a", "Alpha"), e("p.b", "Beta"), e("p.c", "Gamma"), e("p.d", "Delta"))

    @Test
    fun applyOrderPutsPinnedFirstInSavedOrderThenRestByLabel() {
        val out = AppPrefs.applyOrder(all, listOf("p.c", "p.a"))
        assertEquals(listOf("p.c", "p.a", "p.b", "p.d"), out.map { it.packageName })
    }

    @Test
    fun applyOrderDropsUninstalledPinned() {
        val out = AppPrefs.applyOrder(all, listOf("gone.app", "p.d", "also.gone"))
        assertEquals(listOf("p.d", "p.a", "p.b", "p.c"), out.map { it.packageName })
    }

    @Test
    fun applyOrderWithNothingPinnedSortsByLabel() {
        assertEquals(listOf("p.a", "p.b", "p.d", "p.c"), AppPrefs.applyOrder(all, emptyList()).map { it.packageName })
    }

    @Test
    fun moveAtBothEnds() {
        val l = listOf("a", "b", "c")
        assertEquals(l, AppPrefs.move(l, "a", -1))
        assertEquals(l, AppPrefs.move(l, "c", 1))
        assertEquals(listOf("b", "a", "c"), AppPrefs.move(l, "a", 1))
        assertEquals(listOf("c", "a", "b"), AppPrefs.move(l, "c", -2))
        assertEquals(listOf("b", "c", "a"), AppPrefs.move(l, "a", 5))
        assertEquals(l, AppPrefs.move(l, "zz", 1))
    }

    @Test
    fun pinAndUnpin() {
        assertEquals(listOf("a", "b"), AppPrefs.pin(listOf("a"), "b"))
        assertEquals(listOf("a"), AppPrefs.pin(listOf("a"), "a"))
        assertEquals(listOf("a"), AppPrefs.unpin(listOf("a", "b"), "b"))
        assertEquals(listOf("a"), AppPrefs.unpin(listOf("a"), "x"))
    }

    @Test
    fun hideAndUnhide() {
        val h = AppPrefs.hide(emptySet(), "p.b")
        assertTrue("p.b" in h)
        assertEquals(listOf("p.a", "p.c", "p.d"), AppPrefs.visible(all, h).map { it.packageName })
        assertTrue(AppPrefs.unhide(h, "p.b").isEmpty())
    }

    @Test
    fun defaultPinsKeepOrderAndOnlyInstalled() {
        val installed = listOf("com.spotify.tv.android", "x.y", "com.google.android.youtube.tv", "com.disney.disneyplus")
        assertEquals(
            listOf("com.google.android.youtube.tv", "com.spotify.tv.android", "com.disney.disneyplus"),
            AppPrefs.defaultPinned(installed),
        )
        assertTrue(AppPrefs.defaultPinned(emptyList()).isEmpty())
    }

    private fun tv(pkg: String, label: String) = AppEntry(pkg, ".Main", label, true)
    private fun phone(pkg: String, label: String) = AppEntry(pkg, ".Main", label, false)

    @Test
    fun firstRunManyKnownAppsTakesThemInListOrderWithoutFill() {
        val installed = listOf(
            tv("org.videolan.vlc", "VLC"), tv("com.netflix.mediaclient", "Netflix"), tv("a.other", "Aardvark"),
            tv("com.disney.disneyplus", "Disney+"), tv("com.google.android.youtube.tv", "YouTube"),
        )
        assertEquals(
            listOf("com.google.android.youtube.tv", "com.netflix.mediaclient", "com.disney.disneyplus", "org.videolan.vlc"),
            AppPrefs.firstRunRow(installed),
        )
    }

    @Test
    fun firstRunOneKnownAppIsFilledWithTvAppsByLabel() {
        val installed = listOf(
            tv("z.zed", "Zed"), tv("com.spotify.tv.android", "Spotify"), phone("p.phone", "Browser"),
            tv("com.android.tv.settings", "Settings"), tv("b.beta", "beta"), tv("a.alpha", "Alpha"),
        )
        assertEquals(listOf("com.spotify.tv.android", "a.alpha", "b.beta", "z.zed"), AppPrefs.firstRunRow(installed))
    }

    @Test
    fun firstRunNoKnownAppFillsWithTvAppsOnly() {
        val installed = listOf(tv("c.c", "Cee"), phone("a.a", "Ay"), tv("b.b", "Bee"), tv("x.settings", "Setup"))
        assertEquals(listOf("b.b", "c.c"), AppPrefs.firstRunRow(installed))
    }

    @Test
    fun firstRunNothingInstalledIsEmpty() {
        assertTrue(AppPrefs.firstRunRow(emptyList()).isEmpty())
    }

    @Test
    fun firstRunIsCappedAtSeven() {
        val known = AppPrefs.DEFAULT_PINNED.reversed().map { tv(it, it) }
        assertEquals(AppPrefs.DEFAULT_PINNED.take(7), AppPrefs.firstRunRow(known))
        val two = listOf(tv("com.netflix.mediaclient", "Netflix"), tv("org.xbmc.kodi", "Kodi"))
        val many = two + (1..12).map { tv("f.app$it", "App %02d".format(it)) }
        val row = AppPrefs.firstRunRow(many)
        assertEquals(7, row.size)
        assertEquals(listOf("com.netflix.mediaclient", "org.xbmc.kodi", "f.app1", "f.app2", "f.app3", "f.app4", "f.app5"), row)
    }

    @Test
    fun moveAmongKeepsUninstalledPinInSavedList() {
        val saved = listOf("youtube", "netflix", "spotify")
        val visible = listOf("youtube", "spotify")
        assertEquals(listOf("spotify", "youtube", "netflix"), AppPrefs.moveAmong(saved, visible, "spotify", -1))
        assertEquals(listOf("netflix", "spotify", "youtube"), AppPrefs.moveAmong(saved, visible, "youtube", 1))
    }

    @Test
    fun moveAmongAtEndOrUnknownIsUnchanged() {
        val saved = listOf("a", "gone", "b")
        assertEquals(saved, AppPrefs.moveAmong(saved, listOf("a", "b"), "a", -1))
        assertEquals(saved, AppPrefs.moveAmong(saved, listOf("a", "b"), "zzz", 1))
    }

    @Test
    fun unpinOnSavedListKeepsUninstalledPins() {
        assertEquals(listOf("youtube", "netflix"), AppPrefs.unpin(listOf("youtube", "netflix", "spotify"), "spotify"))
    }

    @Test
    fun dockAppsReplaceTheCuratedListInTheirOrder() {
        val installed = listOf(
            tv("com.google.android.youtube.tv", "YouTube"), tv("com.netflix.mediaclient", "Netflix"),
            tv("com.globo.globotv", "Globoplay"), tv("com.amazon.amazonvideo.livingroom", "Prime Video"),
            tv("org.videolan.vlc", "VLC"),
        )
        val dock = listOf("com.globo.globotv", "com.google.android.youtube.tv", "not.installed", "com.netflix.mediaclient", "com.amazon.amazonvideo.livingroom")
        assertEquals(
            listOf("com.globo.globotv", "com.google.android.youtube.tv", "com.netflix.mediaclient", "com.amazon.amazonvideo.livingroom"),
            AppPrefs.firstRunRow(installed, curated = dock),
        )
    }

    @Test
    fun dockAppsKeepTheCapAndInstalledOnly() {
        val dock = (1..10).map { "d.app$it" }
        val installed = dock.reversed().map { tv(it, it) } + tv("com.google.android.youtube.tv", "YouTube")
        assertEquals(dock.take(7), AppPrefs.firstRunRow(installed, curated = dock))
        // Fewer than four installed dock apps: filled up with other TV apps, as with the curated list.
        val few = listOf(tv("d.app2", "Two"), tv("z.z", "Zed"), tv("a.a", "Ay"), phone("p.p", "Phone"))
        assertEquals(listOf("d.app2", "a.a", "z.z"), AppPrefs.firstRunRow(few, curated = dock))
        assertTrue(AppPrefs.firstRunRow(emptyList(), curated = dock).isEmpty())
    }

    @Test
    fun firstRunLeavesHiddenAppsOut() {
        val installed = listOf(tv("com.smartdevice.livetv", "Live TV"), tv("b.b", "Bee"), tv("com.netflix.mediaclient", "Netflix"))
        assertEquals(listOf("com.netflix.mediaclient", "b.b"), AppPrefs.firstRunRow(installed, hidden = setOf("com.smartdevice.livetv")))
        assertEquals(listOf("b.b"), AppPrefs.firstRunRow(installed, curated = listOf("com.smartdevice.livetv"), hidden = setOf("com.smartdevice.livetv", "com.netflix.mediaclient")))
    }

    @Test
    fun tvHiddenAppsApplyUntilTheUserSavesOwnChoice() {
        val tvHidden = setOf("com.smartdevice.livetv", "com.mitv.gallery")
        assertEquals(tvHidden, AppPrefs.effectiveHidden(null, tvHidden))
        // The user unhides one: the saved set (the TV's minus that one) wins from then on.
        val afterUnhide = AppPrefs.unhide(AppPrefs.effectiveHidden(null, tvHidden), "com.smartdevice.livetv")
        assertEquals(setOf("com.mitv.gallery"), AppPrefs.effectiveHidden(afterUnhide, tvHidden))
        // Unhiding everything saves an empty set, which still wins over the TV's list.
        assertEquals(emptySet<String>(), AppPrefs.effectiveHidden(emptySet(), tvHidden))
        // The user's own hide of another app keeps the TV's defaults it was made on top of.
        assertEquals(tvHidden + "x.y", AppPrefs.effectiveHidden(AppPrefs.hide(AppPrefs.effectiveHidden(null, tvHidden), "x.y"), tvHidden))
        assertEquals(emptySet<String>(), AppPrefs.effectiveHidden(null, emptySet()))
    }

    @Test
    fun addToHomeUnhides() {
        val (pinned, hidden) = AppPrefs.addToHome(listOf("a"), setOf("b", "c"), "b")
        assertEquals(listOf("a", "b"), pinned)
        assertEquals(setOf("c"), hidden)
    }
}
