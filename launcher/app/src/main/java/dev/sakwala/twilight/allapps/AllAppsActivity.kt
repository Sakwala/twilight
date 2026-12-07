package dev.sakwala.twilight.allapps

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.os.Bundle
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dev.sakwala.twilight.R
import dev.sakwala.twilight.apps.AppCatalog
import dev.sakwala.twilight.apps.AppLauncher
import dev.sakwala.twilight.apps.AppLooks
import dev.sakwala.twilight.apps.AppPrefs
import dev.sakwala.twilight.apps.PackageWatcher
import dev.sakwala.twilight.apps.TileArt
import dev.sakwala.twilight.home.DesignContext
import dev.sakwala.twilight.home.SkyPrefs
import dev.sakwala.twilight.menu.MenuAction
import dev.sakwala.twilight.media.AppCloser
import dev.sakwala.twilight.media.PlayRules
import dev.sakwala.twilight.media.PlayStarter
import dev.sakwala.twilight.menu.TileMenu
import dev.sakwala.twilight.menu.TileMenuDialog

/** Every installed app in a grid, sorted by label; hidden apps last and dimmed. */
class AllAppsActivity : Activity() {
    private lateinit var grid: RecyclerView

    private val adapter = AllAppsAdapter(
        art = { tileArt },
        onOpen = { open(it) },
        onMenu = { openMenu(it) },
    )

    private var tileArt: TileArt? = null
    private var watcher: PackageWatcher? = null
    private var started = false
    private var generation = 0
    private var focusFirst = true
    private var focusPackage: String? = null
    private var menu: Dialog? = null
    private var loader: ExecutorService? = null

    /** Every TV shows the 1280 x 720 dp design canvas ([DesignContext]). */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(DesignContext.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_all_apps)
        grid = findViewById(R.id.all_apps_grid)
        grid.layoutManager = GridLayoutManager(this, resources.getInteger(R.integer.all_apps_columns))
        grid.adapter = adapter
        grid.itemAnimator = null
    }

    override fun onStart() {
        super.onStart()
        started = true
        loader = Executors.newSingleThreadExecutor { r -> Thread(r, "twilight-load") }
        tileArt = TileArt(this, SkyPrefs(this).look())
        // The previous TileArt dropped its queued decodes on stop: rebind so those tiles ask the new one.
        if (adapter.itemCount > 0) adapter.notifyDataSetChanged()
        watcher = PackageWatcher(this) { pkg ->
            if (pkg != null) {
                tileArt?.invalidate(pkg)
                adapter.items.forEachIndexed { i, g -> if (g.entry.packageName == pkg) adapter.notifyItemChanged(i) }
            }
            reload()
        }.also { it.start() }
        reload()
    }

    override fun onStop() {
        started = false
        generation++
        loader?.shutdownNow()
        loader = null
        menu?.dismiss()
        menu = null
        watcher?.stop()
        watcher = null
        tileArt?.close()
        tileArt = null
        super.onStop()
    }

    private fun reload() {
        val gen = ++generation
        // One loader thread: a reload that is still queued when a newer one arrives is skipped.
        val ex = loader ?: return
        try { ex.execute {
            if (gen != generation) return@execute
            val items = try {
                val all = AppCatalog(this).load()
                val prefs = AppPrefs(this)
                AllAppsList.build(all, prefs.pinned(all), prefs.hidden())
            } catch (_: Throwable) {
                emptyList()
            }
            runOnUiThread {
                if (gen == generation && started && !isDestroyed) show(items)
            }
        } } catch (_: RejectedExecutionException) {
        }
    }

    private fun show(items: List<GridItem>) {
        adapter.submit(items)
        val pkg = focusPackage
        when {
            pkg != null -> {
                focusPackage = null
                focusPosition(AllAppsList.indexOf(items, pkg).coerceAtLeast(0))
            }
            focusFirst -> {
                focusFirst = false
                focusPosition(0)
            }
            currentFocus == null -> focusPosition(0)
        }
    }

    private fun focusPosition(pos: Int) {
        if (adapter.itemCount == 0) return
        val p = pos.coerceIn(0, adapter.itemCount - 1)
        grid.scrollToPosition(p)
        grid.post {
            grid.findViewHolderForAdapterPosition(p)?.itemView?.findViewById<android.view.View>(R.id.grid_tile)?.requestFocus()
        }
    }

    private fun open(item: GridItem) {
        if (!AppLauncher.launch(this, item.entry)) reload()
    }

    private fun openMenu(item: GridItem) {
        val pkg = item.entry.packageName
        menu?.dismiss()
        menu = TileMenuDialog.show(this, item.entry.label, TileMenu.forAllApps(item.pinned, item.hidden, PlayRules.offersPlay(AppLooks.choose(pkg, item.entry.category, item.entry.label).glyph), AppCloser.canForceStop(this))) { action ->
            val prefs = AppPrefs(this)
            val installed = adapter.items.map { it.entry }
            when (action) {
                MenuAction.ADD_TO_HOME -> {
                    val (pinned, hidden) = AppPrefs.addToHome(prefs.pinned(installed), prefs.hidden(), pkg)
                    prefs.setPinned(pinned)
                    prefs.setHidden(hidden)
                }
                MenuAction.REMOVE_FROM_HOME -> prefs.setPinned(AppPrefs.unpin(prefs.pinned(installed), pkg))
                MenuAction.HIDE -> {
                    // A hidden app leaves the home row too.
                    prefs.setPinned(AppPrefs.unpin(prefs.pinned(installed), pkg))
                    prefs.setHidden(AppPrefs.hide(prefs.hidden(), pkg))
                }
                MenuAction.UNHIDE -> prefs.setHidden(AppPrefs.unhide(prefs.hidden(), pkg))
                MenuAction.PLAY -> {
                    PlayStarter.play(this, pkg)
                    return@show
                }
                MenuAction.CLOSE -> {
                    AppCloser.close(this, pkg)
                    return@show
                }
                MenuAction.APP_INFO -> {
                    TileMenuDialog.openAppInfo(this, pkg)
                    return@show
                }
                else -> return@show
            }
            focusPackage = pkg
            reload()
        }
    }
}
