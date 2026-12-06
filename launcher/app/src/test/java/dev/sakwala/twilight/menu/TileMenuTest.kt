package dev.sakwala.twilight.menu

import dev.sakwala.twilight.menu.MenuAction.*
import org.junit.Assert.assertEquals
import org.junit.Test

class TileMenuTest {
    private fun enabled(l: List<MenuEntry>) = l.filter { it.enabled }.map { it.action }

    @Test fun homeMiddle() {
        val m = TileMenu.forHome(1, 3, canClose = true)
        assertEquals(listOf(MOVE_LEFT, MOVE_RIGHT, REMOVE_FROM_HOME, CLOSE, APP_INFO), m.map { it.action })
        assertEquals(listOf(MOVE_LEFT, MOVE_RIGHT, REMOVE_FROM_HOME, CLOSE, APP_INFO), enabled(m))
    }

    @Test fun homeFirstCannotMoveLeft() {
        assertEquals(listOf(MOVE_RIGHT, REMOVE_FROM_HOME, CLOSE, APP_INFO), enabled(TileMenu.forHome(0, 3, canClose = true)))
    }

    @Test fun homeLastCannotMoveRight() {
        assertEquals(listOf(MOVE_LEFT, REMOVE_FROM_HOME, CLOSE, APP_INFO), enabled(TileMenu.forHome(2, 3, canClose = true)))
    }

    @Test fun homeSingleCannotMove() {
        assertEquals(listOf(REMOVE_FROM_HOME, CLOSE, APP_INFO), enabled(TileMenu.forHome(0, 1, canClose = true)))
    }

    @Test fun allAppsStates() {
        assertEquals(listOf(ADD_TO_HOME, HIDE, CLOSE, APP_INFO), TileMenu.forAllApps(false, false, canClose = true).map { it.action })
        assertEquals(listOf(REMOVE_FROM_HOME, HIDE, CLOSE, APP_INFO), TileMenu.forAllApps(true, false, canClose = true).map { it.action })
        assertEquals(listOf(ADD_TO_HOME, UNHIDE, CLOSE, APP_INFO), TileMenu.forAllApps(false, true, canClose = true).map { it.action })
        assertEquals(listOf(REMOVE_FROM_HOME, UNHIDE, CLOSE, APP_INFO), TileMenu.forAllApps(true, true, canClose = true).map { it.action })
    }

    @Test fun playLeadsTheMenuOfAnAppThatCanPlay() {
        assertEquals(listOf(PLAY, MOVE_RIGHT, REMOVE_FROM_HOME, CLOSE, APP_INFO), enabled(TileMenu.forHome(0, 3, canPlay = true, canClose = true)))
        assertEquals(listOf(PLAY, ADD_TO_HOME, HIDE, CLOSE, APP_INFO), TileMenu.forAllApps(false, false, canPlay = true, canClose = true).map { it.action })
    }

    @Test fun closeOnlyWhenItCanClose() {
        assertEquals(listOf(MOVE_LEFT, MOVE_RIGHT, REMOVE_FROM_HOME, APP_INFO), TileMenu.forHome(1, 3, canClose = false).map { it.action })
        assertEquals(listOf(PLAY, MOVE_RIGHT, REMOVE_FROM_HOME, APP_INFO), enabled(TileMenu.forHome(0, 3, canPlay = true, canClose = false)))
        assertEquals(listOf(ADD_TO_HOME, HIDE, APP_INFO), TileMenu.forAllApps(false, false, canClose = false).map { it.action })
        assertEquals(listOf(PLAY, REMOVE_FROM_HOME, UNHIDE, APP_INFO), TileMenu.forAllApps(true, true, canPlay = true, canClose = false).map { it.action })
    }

    @Test fun closeSitsBeforeAppInfoWhenItCanClose() {
        assertEquals(listOf(MOVE_LEFT, MOVE_RIGHT, REMOVE_FROM_HOME, CLOSE, APP_INFO), TileMenu.forHome(1, 3, canClose = true).map { it.action })
        assertEquals(listOf(REMOVE_FROM_HOME, UNHIDE, CLOSE, APP_INFO), TileMenu.forAllApps(true, true, canClose = true).map { it.action })
    }

    @Test fun allAppsAllEnabled() {
        assertEquals(4, enabled(TileMenu.forAllApps(true, true, canClose = true)).size)
    }
}
