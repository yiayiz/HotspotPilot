package com.fang.hotspotpilot.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.fang.hotspotpilot.R
import com.fang.hotspotpilot.data.Action
import com.fang.hotspotpilot.data.Rule
import com.fang.hotspotpilot.databinding.ItemRuleBinding

class RuleAdapter(
    private val onClick: (Rule) -> Unit,
    private val onToggle: (Rule, Boolean) -> Unit,
    private val onLongClick: (Rule) -> Unit
) : RecyclerView.Adapter<RuleAdapter.VH>() {
    private var items: List<Rule> = emptyList()
    private var activeId: String? = null
    private var serviceRunning: Boolean = false

    fun submit(list: List<Rule>) {
        items = list
        notifyDataSetChanged()
    }

    fun setActive(winnerId: String?, running: Boolean) {
        if (winnerId == activeId && running == serviceRunning) return
        activeId = winnerId
        serviceRunning = running
        notifyDataSetChanged()
    }

    class VH(val binding: ItemRuleBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemRuleBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val rule = items[position]
        val b = holder.binding
        val ctx = b.root.context
        b.tvName.text = rule.name.ifBlank { "未命名规则" }
        b.tvPriority.text = "优先级 ${rule.priority}"
        b.tvPriority.background = ctx.pillBackground(ctx.color(R.color.primary_container))
        val active = serviceRunning && rule.id == activeId
        b.tvActiveBadge.setVisible(active)
        if (active) {
            b.tvActiveBadge.background = ctx.pillBackground(ctx.color(R.color.success_container))
            b.tvActiveBadge.setTextColor(ctx.color(R.color.success))
        }
        b.switchEnabled.setOnCheckedChangeListener(null)
        b.switchEnabled.isChecked = rule.enabled
        b.switchEnabled.setOnCheckedChangeListener { _, checked -> onToggle(rule, checked) }
        b.tvAction.text = rule.action.label
        val on = rule.action == Action.HOTSPOT_ON
        b.tvAction.background = ctx.pillBackground(ctx.color(if (on) R.color.primary_container else R.color.secondary_container))
        b.tvAction.setTextColor(ctx.color(if (on) R.color.on_primary_container else R.color.on_secondary_container))
        if (rule.intervalMinutes > 0) {
            b.tvInterval.setVisible(true)
            b.tvInterval.text = "命中后每 ${rule.intervalMinutes} 分钟评估"
            b.tvInterval.background = ctx.pillBackground(ctx.color(R.color.secondary_container))
        } else {
            b.tvInterval.setVisible(false)
        }
        b.tvDisabled.setVisible(!rule.enabled)
        b.tvConditions.text = if (rule.conditions.isEmpty()) {
            "未设置条件（不会命中）"
        } else {
            rule.conditions.joinToString("\n") { "• " + it.summary() }
        }
        b.tvConditions.setTextColor(ctx.color(if (rule.conditions.isEmpty()) R.color.error else R.color.on_surface_variant))
        b.root.alpha = if (rule.enabled) 1f else 0.6f
        b.root.setOnClickListener { onClick(rule) }
        b.root.setOnLongClickListener {
            onLongClick(rule)
            true
        }
    }
}
