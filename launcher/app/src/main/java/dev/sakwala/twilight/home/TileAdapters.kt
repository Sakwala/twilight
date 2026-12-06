package dev.sakwala.twilight.home

import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import dev.sakwala.twilight.R

class GridHolder(v: View, val tile: AppTileView) : RecyclerView.ViewHolder(v) {
    val label: TextView = v.findViewById(R.id.grid_label)
    val hidden: View = v.findViewById(R.id.grid_hidden)
    var key: String? = null
}
