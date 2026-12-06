package dev.sakwala.twilight.menu

/** What OK does on a settings row. */
enum class OkAction {
    /** Steps the stored choice. */
    STEP,

    /** Opens the TV's own settings screen where the access is granted (or, for the ambient screen, chosen). */
    OPEN_SCREEN,

    /** The TV has no such screen: one short line points to the README's setup over ADB. */
    SHOW_HINT,
}

/** What a settings row shows and what OK does. [shows] is the stored value; null: the access is missing and the row says so. */
data class RowPlan<T>(val shows: T?, val ok: OkAction)

/**
 * Pure decisions for the three settings rows that depend on something granted outside Twilight; runs on the JVM.
 * Inputs: whether the access exists, whether the TV has the standard screen for it, and the stored choice.
 * The stored choice is never changed here: it shows again as soon as the access exists.
 */
object AccessRows {
    /** The key of the secure setting that lists the chosen screensavers (flattened component names, comma separated). */
    const val SCREENSAVER_SETTING = "screensaver_components"

    private fun openOrHint(screenAvailable: Boolean) = if (screenAvailable) OkAction.OPEN_SCREEN else OkAction.SHOW_HINT

    /** "Now playing": the stored [choice] and stepping it with notification access; without it "Needs access" and OK leads to the grant. */
    fun <T> nowPlaying(granted: Boolean, screenAvailable: Boolean, choice: T): RowPlan<T> =
        if (granted) RowPlan(choice, OkAction.STEP) else RowPlan(null, openOrHint(screenAvailable))

    /** "Ambient screen after": the stored idle [minutes] and stepping them with the modify-system-settings permission; without it "Needs permission" and OK leads to the grant. */
    fun ambientAfter(canWrite: Boolean, screenAvailable: Boolean, minutes: Int): RowPlan<Int> =
        if (canWrite) RowPlan(minutes, OkAction.STEP) else RowPlan(null, openOrHint(screenAvailable))

    /** "Ambient screen": On when the TV's screensaver is Twilight's ([chosen]), else Off; OK always leads to the TV's screensaver settings, as Twilight cannot choose itself. */
    fun ambientScreen(chosen: Boolean, screenAvailable: Boolean): RowPlan<Boolean> =
        RowPlan(chosen, openOrHint(screenAvailable))

    /** True when [setting] (the value of [SCREENSAVER_SETTING]) names the dream [full] or [short]. */
    fun namesDream(setting: String?, full: String, short: String): Boolean =
        setting.orEmpty().split(',').any { it.isNotBlank() && (it.trim() == full || it.trim() == short) }
}
