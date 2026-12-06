package dev.sakwala.twilight.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import java.text.Collator
import java.util.Locale

/** Lists the apps installed on the TV. */
class AppCatalog(private val context: Context) {

    /** Queries the package manager; call off the main thread if the list is long. */
    fun load(): List<AppEntry> {
        val pm = context.packageManager
        val tv = query(pm, Intent.CATEGORY_LEANBACK_LAUNCHER, true)
        val phone = query(pm, Intent.CATEGORY_LAUNCHER, false)
        return merge(tv, phone, context.packageName, Collator.getInstance(Locale.getDefault()))
    }

    private fun query(pm: PackageManager, category: String, isTv: Boolean): List<AppEntry> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
        return pm.queryIntentActivities(intent, 0).mapNotNull { ri ->
            val ai = ri.activityInfo ?: return@mapNotNull null
            AppEntry(ai.packageName, ai.name, ri.loadLabel(pm).toString(), isTv, ai.applicationInfo.category)
        }
    }

    companion object {
        /**
         * One entry per package; the leanback activity wins over a launcher one.
         * [selfPackage] is dropped. Sorted by label with [collator], then package name.
         */
        fun merge(
            leanback: List<AppEntry>,
            launcher: List<AppEntry>,
            selfPackage: String,
            collator: Comparator<Any>,
        ): List<AppEntry> {
            val byPackage = LinkedHashMap<String, AppEntry>()
            for (e in leanback) byPackage.putIfAbsent(e.packageName, e.copy(isTvApp = true))
            for (e in launcher) byPackage.putIfAbsent(e.packageName, e.copy(isTvApp = false))
            byPackage.remove(selfPackage)
            return byPackage.values.sortedWith(
                Comparator<AppEntry> { a, b -> collator.compare(a.label, b.label) }
                    .thenBy { it.packageName }
            )
        }
    }
}
