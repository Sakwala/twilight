package dev.sakwala.twilight.allapps

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.recyclerview.widget.RecyclerView
import androidx.core.content.res.ResourcesCompat
import dev.sakwala.twilight.R
import dev.sakwala.twilight.apps.TileArt
import dev.sakwala.twilight.home.AppTileView
import dev.sakwala.twilight.home.GridHolder

class AllAppsAdapter(
    private val art: () -> TileArt?,
    private val onOpen: (GridItem) -> Unit,
    private val onMenu: (GridItem) -> Unit,
) : RecyclerView.Adapter<GridHolder>() {

    var items: List<GridItem> = emptyList()
        private set

    fun submit(list: List<GridItem>): Boolean {
        if (list == items) return false
        items = list
        notifyDataSetChanged()
        return true
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): GridHolder {
        val root = LayoutInflater.from(parent.context).inflate(R.layout.item_grid_tile, parent, false)
        val tile = AppTileView(parent.context)
        tile.id = R.id.grid_tile
        tile.wide = false
        root.findViewById<FrameLayout>(R.id.grid_tile_slot).addView(tile)
        val h = GridHolder(root, tile)
        tile.setOnClickListener {
            val p = h.bindingAdapterPosition
            if (p >= 0) onOpen(items[p])
        }
        tile.setOnLongClickListener {
            val p = h.bindingAdapterPosition
            if (p >= 0) onMenu(items[p])
            true
        }
        return h
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(h: GridHolder, position: Int) {
        val item = items[position]
        val e = item.entry
        val key = "${e.packageName}/${e.activityClassName}"
        h.key = key
        h.tile.contentDescription = e.label
        h.tile.settle()
        h.itemView.alpha = if (item.hidden) ResourcesCompat.getFloat(h.itemView.resources, R.dimen.hidden_alpha) else 1f
        h.label.text = e.label
        h.hidden.visibility = if (item.hidden) View.VISIBLE else View.GONE
        val tileArt = art() ?: return
        val known = tileArt.peek(e)
        h.tile.bind(known ?: tileArt.provisional(e))
        if (known == null) {
            tileArt.load(e) { style -> if (h.key == key) h.tile.bind(style) }
        }
    }
}
