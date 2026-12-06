package dev.sakwala.twilight.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvOptionsTest {
    private val parseFails: (String) -> Map<String, Any?> = { throw IllegalArgumentException("not JSON") }

    @Test
    fun noFileGivesNoOptions() {
        assertEquals(TvOptions.NONE, TvOptions.load(null) { error("not called") })
    }

    @Test
    fun malformedFileGivesNoOptions() {
        assertEquals(TvOptions.NONE, TvOptions.load("{\"dock_apps\": [", parseFails))
        assertEquals(TvOptions.NONE, TvOptions.load("{}") { throw RuntimeException("Stub!") })
    }

    @Test
    fun wrongTypesAreDroppedOneValueAtATime() {
        val o = TvOptions.from(
            mapOf(
                "dock_apps" to "com.netflix.mediaclient",
                "hidden_apps" to listOf(42, null, true, listOf("a.b"), "com.ok.app"),
                "live_tv_package" to listOf("com.tv.live"),
                "source_panel_service" to 7,
            ),
        )
        assertEquals(emptyList<String>(), o.dockApps)
        assertEquals(setOf("com.ok.app"), o.hiddenApps)
        assertNull(o.liveTvPackage)
        assertNull(o.sourcePanel)
    }

    @Test
    fun unknownKeysAreIgnored() {
        val o = TvOptions.from(
            mapOf(
                "columns" to 4, "rows_below_dock" to 0, "coocaa_sources" to true, "settings_key_keycodes" to listOf(83),
                "app_keys" to mapOf("x" to "y"), "live_tv_package" to "com.smartdevice.livetv",
            ),
        )
        assertEquals(TvOptions.Options(liveTvPackage = "com.smartdevice.livetv"), o)
        assertEquals(TvOptions.NONE, TvOptions.from(mapOf("columns" to 4)))
    }

    @Test
    fun noblexExampleReadsAsExpected() {
        val o = TvOptions.from(
            mapOf(
                "hidden_apps" to listOf("com.smartdevice.livetv"),
                "live_tv_package" to "com.smartdevice.livetv",
                "settings_key_keycodes" to listOf(83),
            ),
        )
        assertEquals(setOf("com.smartdevice.livetv"), o.hiddenApps)
        assertEquals("com.smartdevice.livetv", o.liveTvPackage)
        assertTrue(o.dockApps.isEmpty())
        assertNull(o.sourcePanel)
    }

    @Test
    fun invalidPackageNamesAreDropped() {
        val o = TvOptions.from(
            mapOf(
                "dock_apps" to listOf(
                    "com.google.android.youtube.tv", "nodots", "com.bad name", "com.x;rm -rf /", "", " com.trim.me ",
                    "1com.digit.start", "com..empty", "com.google.android.youtube.tv", "com.netflix.mediaclient",
                    "a." + "b".repeat(300),
                ),
                "live_tv_package" to "com.tv/../evil",
            ),
        )
        assertEquals(listOf("com.google.android.youtube.tv", "com.trim.me", "com.netflix.mediaclient"), o.dockApps)
        assertNull(o.liveTvPackage)
        assertFalse(TvOptions.isPackage("\$(reboot).x"))
        assertTrue(TvOptions.isPackage("com.mediatek.wwtv.tvcenter"))
    }

    @Test
    fun sourcePanelPresent() {
        val activity = TvOptions.from(mapOf("source_panel_service" to "com.sdt.app.skysettings/.entry.activity.QuickSourceActivity"))
        assertEquals(TvOptions.SourcePanel("com.sdt.app.skysettings/.entry.activity.QuickSourceActivity", null), activity.sourcePanel)
        val full = TvOptions.from(
            mapOf(
                "source_panel_service" to "com.coocaa.os.ccosservice/com.coocaa.os.centerintegration.service.CenterService",
                "source_panel_action" to "com.coocaa.intent.action.CONTROL_CENTER",
                "source_panel_extra" to "control_center_command=100",
            ),
        )
        assertEquals(
            TvOptions.SourcePanel(
                "com.coocaa.os.ccosservice/com.coocaa.os.centerintegration.service.CenterService",
                "com.coocaa.intent.action.CONTROL_CENTER", "control_center_command", 100,
            ),
            full.sourcePanel,
        )
        val actionOnly = TvOptions.sourcePanel(null, "com.tcl.action.SOURCE", "")
        assertEquals(TvOptions.SourcePanel(null, "com.tcl.action.SOURCE"), actionOnly)
    }

    @Test
    fun sourcePanelAbsent() {
        assertNull(TvOptions.from(emptyMap()).sourcePanel)
        assertNull(TvOptions.sourcePanel(null, null, null))
        assertNull(TvOptions.sourcePanel("", "  ", null))
        // An extra alone names nothing to start.
        assertNull(TvOptions.sourcePanel(null, null, "control_center_command=100"))
    }

    @Test
    fun anyInvalidSourcePanelPartDropsThePanel() {
        val action = "com.coocaa.intent.action.CONTROL_CENTER"
        assertNull(TvOptions.sourcePanel("not a component", action, null))
        assertNull(TvOptions.sourcePanel("com.a/b/c", action, null))
        assertNull(TvOptions.sourcePanel("com.a/", action, null))
        assertNull(TvOptions.sourcePanel("com.a/.Cls;x", action, null))
        assertNull(TvOptions.sourcePanel("com.a/.Cls", "bad action", null))
        assertNull(TvOptions.sourcePanel("com.a/.Cls", action, "control_center_command=abc"))
        assertNull(TvOptions.sourcePanel("com.a/.Cls", action, "=100"))
        assertNull(TvOptions.sourcePanel("com.a/.Cls", action, "bad name=1"))
        assertNull(TvOptions.sourcePanel("com.a/.Cls", listOf(action), null))
    }

    @Test
    fun componentAndExtraShapes() {
        assertEquals("com.a/.Main", TvOptions.component(" com.a/.Main "))
        assertEquals("com.a/com.a.ui.Main\$Inner", TvOptions.component("com.a/com.a.ui.Main\$Inner"))
        assertNull(TvOptions.component("com.a"))
        assertEquals("n" to -3, TvOptions.extra("n=-3"))
        assertNull(TvOptions.extra("n"))
    }
}
