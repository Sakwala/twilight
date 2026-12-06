package dev.sakwala.twilight.apps

import android.content.Context
import android.content.SharedPreferences
import dev.sakwala.twilight.tv.TvOptions

/** The user's home-row order and hidden apps, kept in SharedPreferences. */
class AppPrefs(context: Context) {
    private val tv = TvOptions.get(context)
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /**
     * Pinned package names in the user's order. Only when no row was ever saved (the key is absent) is the
     * first-run row [firstRunRow] of the [installed] apps returned (the TV's dock_apps in place of [DEFAULT_PINNED]
     * when it has any, hidden apps left out); a saved row, even an empty one, is never touched.
     */
    fun pinned(installed: List<AppEntry>): List<String> {
        val saved = sp.getString(KEY_PINNED, null)
            ?: return firstRunRow(installed, curated = tv.dockApps.ifEmpty { DEFAULT_PINNED }, hidden = hidden())
        return if (saved.isEmpty()) emptyList() else saved.split('\n')
    }

    fun setPinned(list: List<String>) {
        sp.edit().putString(KEY_PINNED, list.joinToString("\n")).apply()
    }

    /** The user's hidden apps; before the user has hidden or unhidden any, the TV's hidden_apps. */
    fun hidden(): Set<String> = HashSet(effectiveHidden(sp.getStringSet(KEY_HIDDEN, null), tv.hiddenApps))

    fun setHidden(set: Set<String>) {
        sp.edit().putStringSet(KEY_HIDDEN, HashSet(set)).apply()
    }

    /** Package name of the app Twilight started last, or null when none was started yet. */
    fun lastOpened(): String? = sp.getString(KEY_LAST_OPENED, null)

    fun setLastOpened(pkg: String) {
        sp.edit().putString(KEY_LAST_OPENED, pkg).apply()
    }

    companion object {
        private const val KEY_LAST_OPENED = "last_opened"
        private const val FILE = "twilight_apps"
        private const val KEY_PINNED = "pinned"
        private const val KEY_HIDDEN = "hidden"

        /** Most apps the first-run row holds. */
        const val FIRST_RUN_MAX = 7

        /** Below this many curated apps the first-run row is filled up with other TV apps. */
        const val FIRST_RUN_MIN_CURATED = 4

        /** Widely used TV apps by package name, in the order the first-run row takes them. */
        val DEFAULT_PINNED = listOf(
            "com.google.android.youtube.tv",
            "com.netflix.mediaclient",
            "com.amazon.amazonvideo.livingroom",
            "com.apple.atve.androidtv.appletv",
            "com.spotify.tv.android",
            "com.disney.disneyplus",
            "com.plexapp.android",
            "org.jellyfin.androidtv",
            "org.xbmc.kodi",
            "org.videolan.vlc",
            "tv.twitch.android.app",
            "com.google.android.youtube.tvmusic",
        )

        /** [curated] ([DEFAULT_PINNED] unless given) in its order, only the installed ones. */
        fun defaultPinned(installed: Collection<String>, curated: List<String> = DEFAULT_PINNED): List<String> {
            val have = installed.toSet()
            return curated.filter { it in have }.distinct()
        }

        /**
         * The hidden apps: the user's [saved] set as soon as there is one (every hide or unhide saves the whole set,
         * so an unhide of a TV default sticks), else the TV's [tvHidden] defaults.
         */
        fun effectiveHidden(saved: Set<String>?, tvHidden: Set<String>): Set<String> = saved ?: tvHidden

        /** Settings apps, by the same name rule the tile glyph uses. */
        fun isSettingsLike(pkg: String): Boolean = pkg.endsWith(".settings") || pkg.endsWith(".tvsettings")

        /**
         * The home row before the user has saved one: the installed apps of [curated] ([DEFAULT_PINNED], or the
         * TV's dock_apps) in list order, at most [FIRST_RUN_MAX]. When that gives fewer than [FIRST_RUN_MIN_CURATED],
         * the row is filled up to [FIRST_RUN_MAX] with the other installed TV (leanback) apps by label, settings apps
         * left out. [hidden] apps are never in it.
         */
        fun firstRunRow(
            installed: List<AppEntry>,
            byLabel: Comparator<AppEntry> = Comparator { a, b -> a.label.compareTo(b.label, ignoreCase = true) },
            curated: List<String> = DEFAULT_PINNED,
            hidden: Set<String> = emptySet(),
        ): List<String> {
            val shown = installed.filter { it.packageName !in hidden }
            val head = defaultPinned(shown.map { it.packageName }, curated).take(FIRST_RUN_MAX)
            if (head.size >= FIRST_RUN_MIN_CURATED) return head
            val taken = head.toSet()
            val fill = shown
                .filter { it.isTvApp && it.packageName !in taken && !isSettingsLike(it.packageName) }
                .sortedWith(byLabel.thenBy { it.packageName })
                .map { it.packageName }
                .distinct()
            return (head + fill).take(FIRST_RUN_MAX)
        }

        /**
         * Pinned apps first in saved order (uninstalled and duplicate names dropped silently), then
         * every other app by label. [all] entries not pinned are re-sorted with [byLabel].
         */
        fun applyOrder(
            all: List<AppEntry>,
            pinned: List<String>,
            byLabel: Comparator<AppEntry> = Comparator { a, b -> a.label.compareTo(b.label, ignoreCase = true) },
        ): List<AppEntry> {
            val byPkg = all.associateBy { it.packageName }
            val head = pinned.distinct().mapNotNull { byPkg[it] }
            val pinnedSet = head.map { it.packageName }.toSet()
            val rest = all.filter { it.packageName !in pinnedSet }.sortedWith(byLabel)
            return head + rest
        }

        /** Moves [pkg] by [delta] places (negative is earlier), clamped to the ends. Unknown package: unchanged. */
        fun move(pinned: List<String>, pkg: String, delta: Int): List<String> {
            val from = pinned.indexOf(pkg)
            if (from < 0) return pinned
            val to = (from + delta).coerceIn(0, pinned.size - 1)
            if (to == from) return pinned
            val out = pinned.toMutableList()
            out.removeAt(from)
            out.add(to, pkg)
            return out
        }

        /**
         * Moves [pkg] by [delta] places among the [visible] (installed) pins only, inside the full [saved]
         * list, so saved names that are not installed right now keep their place. Unknown package: unchanged.
         */
        fun moveAmong(saved: List<String>, visible: List<String>, pkg: String, delta: Int): List<String> {
            val i = visible.indexOf(pkg)
            if (i < 0 || pkg !in saved) return saved
            val j = (i + delta).coerceIn(0, visible.size - 1)
            if (j == i) return saved
            val out = saved.filter { it != pkg }.toMutableList()
            val n = out.indexOf(visible[j])
            if (n < 0) return saved
            out.add(if (delta < 0) n else n + 1, pkg)
            return out
        }

        /** Pins [pkg] and takes it out of [hidden]: a pinned app is never hidden. */
        fun addToHome(pinned: List<String>, hidden: Set<String>, pkg: String): Pair<List<String>, Set<String>> =
            pin(pinned, pkg) to unhide(hidden, pkg)

        /** Appends [pkg] unless already pinned. */
        fun pin(pinned: List<String>, pkg: String): List<String> =
            if (pkg in pinned) pinned else pinned + pkg

        fun unpin(pinned: List<String>, pkg: String): List<String> = pinned.filter { it != pkg }

        fun hide(hidden: Set<String>, pkg: String): Set<String> = hidden + pkg

        fun unhide(hidden: Set<String>, pkg: String): Set<String> = hidden - pkg

        /** [all] without the hidden apps. */
        fun visible(all: List<AppEntry>, hidden: Set<String>): List<AppEntry> =
            all.filter { it.packageName !in hidden }
    }
}
