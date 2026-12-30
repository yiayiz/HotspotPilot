package com.fang.hotspotpilot.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.fang.hotspotpilot.R
import com.fang.hotspotpilot.data.LogEntry
import com.fang.hotspotpilot.databinding.ItemLogBinding

class LogAdapter : RecyclerView.Adapter<LogAdapter.VH>() {
    private var items: List<LogEntry> = emptyList()

    fun submit(list: List<LogEntry>) {
        items = list
        notifyDataSetChanged()
    }

    class VH(val binding: ItemLogBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemLogBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val entry = items[position]
        val b = holder.binding
        val ctx = b.root.context
        b.tvTime.text = formatTime(entry.time)
        val (label, colorRes) = when (entry.level) {
            "E" -> "错误" to R.color.error
            "W" -> "警告" to R.color.warning
            else -> "信息" to R.color.on_surface_variant
        }
        b.tvLevel.text = label
        b.tvLevel.setTextColor(ctx.color(colorRes))
        b.tvMessage.text = entry.message
    }
}
