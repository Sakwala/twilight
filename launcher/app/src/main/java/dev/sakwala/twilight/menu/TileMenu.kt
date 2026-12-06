package dev.sakwala.twilight.menu

enum class MenuAction { PLAY, CLOSE, MOVE_LEFT, MOVE_RIGHT, REMOVE_FROM_HOME, ADD_TO_HOME, HIDE, UNHIDE, APP_INFO }

/** One line of the tile menu; a disabled line is shown dimmed and cannot be focused. */
data class MenuEntry(val action: MenuAction, val enabled: Boolean = true)

/** Which actions the tile menu offers. Pure, so it runs on the JVM. */
object TileMenu {
    /** "Play" leads the menu of an app that can start its own playback ([canPlay]). */
    private fun play(canPlay: Boolean): List<MenuEntry> = if (canPlay) listOf(MenuEntry(MenuAction.PLAY)) else emptyList()

    /**
     * "Close" ends the app (media/AppCloser.kt); offered only when it can really end it, that is when Twilight
     * holds FORCE_STOP_PACKAGES ([canClose], AppCloser.canForceStop).
     */
    private fun close(canClose: Boolean): List<MenuEntry> = if (canClose) listOf(MenuEntry(MenuAction.CLOSE)) else emptyList()

    /** Menu of a tile in the home row: [index] is its position among [count] pinned apps. */
    fun forHome(index: Int, count: Int, canPlay: Boolean = false, canClose: Boolean): List<MenuEntry> = play(canPlay) + listOf(
        MenuEntry(MenuAction.MOVE_LEFT, index > 0),
        MenuEntry(MenuAction.MOVE_RIGHT, index in 0 until count - 1),
        MenuEntry(MenuAction.REMOVE_FROM_HOME),
    ) + close(canClose) + MenuEntry(MenuAction.APP_INFO)

    /** Menu of a tile in All apps. */
    fun forAllApps(pinned: Boolean, hidden: Boolean, canPlay: Boolean = false, canClose: Boolean): List<MenuEntry> = play(canPlay) + listOf(
        MenuEntry(if (pinned) MenuAction.REMOVE_FROM_HOME else MenuAction.ADD_TO_HOME),
        MenuEntry(if (hidden) MenuAction.UNHIDE else MenuAction.HIDE),
    ) + close(canClose) + MenuEntry(MenuAction.APP_INFO)
}
