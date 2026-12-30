package com.fang.hotspotpilot.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.fang.hotspotpilot.data.Rule
import com.fang.hotspotpilot.data.RuntimeState
import com.fang.hotspotpilot.data.StateSnapshot
import com.fang.hotspotpilot.data.Store
import com.fang.hotspotpilot.databinding.FragmentRulesBinding
import com.fang.hotspotpilot.service.MonitorService
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class RulesFragment : Fragment() {
    private var _binding: FragmentRulesBinding? = null
    private val binding get() = _binding!!
    private lateinit var adapter: RuleAdapter

    private val stateListener: (StateSnapshot) -> Unit = { snap ->
        activity?.runOnUiThread {
            if (_binding != null) adapter.setActive(snap.winnerRuleId, MonitorService.running)
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentRulesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        adapter = RuleAdapter(
            onClick = { rule -> RuleEditActivity.start(requireContext(), rule.id) },
            onToggle = { rule, enabled ->
                rule.enabled = enabled
                Store.saveRule(rule)
                MonitorService.refresh(requireContext())
                refresh()
            },
            onLongClick = { rule -> confirmDelete(rule) }
        )
        binding.recycler.layoutManager = LinearLayoutManager(requireContext())
        binding.recycler.adapter = adapter
        binding.fab.setOnClickListener { RuleEditActivity.start(requireContext(), null) }
    }

    override fun onResume() {
        super.onResume()
        RuntimeState.addListener(stateListener)
        refresh()
        adapter.setActive(RuntimeState.snapshot.winnerRuleId, MonitorService.running)
    }

    override fun onPause() {
        super.onPause()
        RuntimeState.removeListener(stateListener)
    }

    private fun refresh() {
        val rules = Store.rules().sortedWith(compareByDescending<Rule> { it.priority })
        adapter.submit(rules)
        binding.empty.setVisible(rules.isEmpty())
        binding.recycler.setVisible(rules.isNotEmpty())
    }

    private fun confirmDelete(rule: Rule) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("删除规则")
            .setMessage("确定删除「${rule.name}」吗？")
            .setNegativeButton("取消", null)
            .setPositiveButton("删除") { _, _ ->
                Store.deleteRule(rule.id)
                MonitorService.refresh(requireContext())
                refresh()
            }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
