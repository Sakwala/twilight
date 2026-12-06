package dev.sakwala.twilight.apps

/** One launchable app: the activity to start, its label, and whether it is a TV (leanback) activity. */
data class AppEntry(
    val packageName: String,
    val activityClassName: String,
    val label: String,
    val isTvApp: Boolean,
    /** android.content.pm.ApplicationInfo.category; -1 when undefined. */
    val category: Int = -1,
)
