package dev.sakwala.twilight.home

import org.junit.Assert.assertEquals
import org.junit.Test

class DesignCanvasTest {
    private fun dpi(w: Int, h: Int) = DesignCanvas.densityDpi(w, h, fallback = 999)

    @Test fun display1920x1080KeepsDensity240() = assertEquals(240, dpi(1920, 1080))

    @Test fun fourK() = assertEquals(480, dpi(3840, 2160))

    @Test fun sevenTwentyP() = assertEquals(160, dpi(1280, 720))

    // 16:10: by width 1920*160/1280 = 240, by height 1200*160/720 = 266 -> 240; canvas 1280 x 800 dp.
    @Test fun sixteenByTen() = assertEquals(240, dpi(1920, 1200))

    // 21:9: by width 2560*160/1280 = 320, by height 1080*160/720 = 240 -> 240; canvas 1706 x 720 dp.
    @Test fun twentyOneByNine() = assertEquals(240, dpi(2560, 1080))

    // 1366*160/1280 = 170.75, 768*160/720 = 170.67 -> 170 (rounded down: canvas 1285 x 722 dp, never under).
    @Test fun roundsDown() = assertEquals(170, dpi(1366, 768))

    @Test fun zeroOrNegativeGivesFallback() {
        assertEquals(999, dpi(0, 1080))
        assertEquals(999, dpi(1920, 0))
        assertEquals(999, dpi(-1920, 1080))
        assertEquals(999, dpi(1920, -1))
        assertEquals(999, dpi(4, 4))
    }
}
