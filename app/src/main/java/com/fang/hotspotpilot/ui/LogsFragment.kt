package com.fang.hotspotpilot.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.fang.hotspotpilot.data.Store
import com.fang.hotspotpilot.databinding.FragmentLogsBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class LogsFragment : Fragment() {
    private var _binding: FragmentLogsBinding? = null
    private val binding get() = _binding!!
    private val adapter = LogAdapter()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentLogsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.recycler.layoutManager = LinearLayoutManager(requireContext())
        binding.recycler.adapter = adapter
        binding.btnClear.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("清空日志")
                .setMessage("确定清空全部日志吗？")
                .setNegativeButton("取消", null)
                .setPositiveButton("清空") { _, _ ->
                    Store.clearLogs()
                    refresh()
                }
                .show()
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val logs = Store.logs()
        adapter.submit(logs)
        binding.tvCount.text = "共 ${logs.size} 条（最多保留 ${Store.MAX_LOGS} 条）"
        binding.empty.setVisible(logs.isEmpty())
        binding.recycler.setVisible(logs.isNotEmpty())
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
