package dev.sakwala.twilight.home

import android.content.Context
import android.content.res.Configuration
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.view.Display

/**
 * Wraps a base context so that Twilight draws on the [DesignCanvas]: its density is the canvas density of the
 * real display and its font scale is 1.0. Used from `attachBaseContext` of every activity and of the ambient
 * dream, so every view, dialog and resource read built from them is in canvas dp.
 */
object DesignContext {
    fun wrap(base: Context): Context = try {
        wrapOrSame(base)
    } catch (e: RuntimeException) {
        // A wrong scale is better than no home screen: whatever fails, Twilight starts on the base context.
        base
    }

    private fun wrapOrSame(base: Context): Context {
        val now = base.resources.configuration
        val (w, h) = realSize(base)
        val dpi = DesignCanvas.densityDpi(w, h, now.densityDpi)
        // A 1920 x 1080 display at density 240 with font scale 1.0: nothing to change, the base context is used as is.
        if (dpi == now.densityDpi && now.fontScale == 1f) return base
        val c = Configuration(now)
        c.densityDpi = dpi
        c.fontScale = 1f
        if (w > 0 && h > 0) {
            c.screenWidthDp = w * DENSITY_BASE / dpi
            c.screenHeightDp = h * DENSITY_BASE / dpi
            c.smallestScreenWidthDp = minOf(c.screenWidthDp, c.screenHeightDp)
        }
        return base.createConfigurationContext(c)
    }

    private const val DENSITY_BASE = 160

    /**
     * The real size in pixels of the display Twilight draws on; the base metrics when the display is not known.
     * Runs inside `attachBaseContext`, before the activity (or dream) has a base: a service looked up through
     * [base] can be built on that unattached wrapper and crash. The application context is attached
     * before any activity of the process, so its DisplayManager is safe; the base's own resources are a fallback.
     */
    private fun realSize(base: Context): Pair<Int, Int> {
        val app: Context? = base.applicationContext
        val display = app?.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
        if (display != null) {
            val p = Point()
            @Suppress("DEPRECATION")
            display.getRealSize(p)
            if (p.x > 0 && p.y > 0) return p.x to p.y
        }
        val m = base.resources.displayMetrics
        return m.widthPixels to m.heightPixels
    }
}
