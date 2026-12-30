package com.fang.hotspotpilot.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.fang.hotspotpilot.data.Geofence
import com.fang.hotspotpilot.databinding.ItemGeofenceBinding

class GeofenceAdapter(
    private val onEdit: (Geofence) -> Unit,
    private val onDelete: (Geofence) -> Unit
) : RecyclerView.Adapter<GeofenceAdapter.VH>() {
    private var items: List<Geofence> = emptyList()

    fun submit(list: List<Geofence>) {
        items = list
        notifyDataSetChanged()
    }

    class VH(val binding: ItemGeofenceBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemGeofenceBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val g = items[position]
        val b = holder.binding
        b.tvName.text = g.name.ifBlank { "未命名围栏" }
        b.tvDetail.text = "%.6f, %.6f · 半径 %.2f km".format(g.lat, g.lng, g.radiusKm)
        b.root.setOnClickListener { onEdit(g) }
        b.btnEdit.setOnClickListener { onEdit(g) }
        b.btnDelete.setOnClickListener { onDelete(g) }
    }
}
