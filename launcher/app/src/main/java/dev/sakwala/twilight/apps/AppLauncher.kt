package dev.sakwala.twilight.apps

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent

object AppLauncher {
    /** Starts the entry's activity in its own task. Returns false when the activity is gone or refuses. */
    fun launch(context: Context, entry: AppEntry): Boolean {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(if (entry.isTvApp) Intent.CATEGORY_LEANBACK_LAUNCHER else Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(entry.packageName, entry.activityClassName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return start(context, intent, entry.packageName)
    }

    /** Starts the TV (or else phone) launch activity of [pkg]. Returns false when it has none or it refuses. */
    fun launchPackage(context: Context, pkg: String): Boolean {
        val pm = context.packageManager
        val intent = (pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg) ?: return false)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return start(context, intent, pkg)
    }

    /** Starts [intent] and, when it started, saves [pkg] as the last opened app. */
    private fun start(context: Context, intent: Intent, pkg: String): Boolean = try {
        context.startActivity(intent)
        AppPrefs(context).setLastOpened(pkg)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
