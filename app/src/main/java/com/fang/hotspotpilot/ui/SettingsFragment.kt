package com.fang.hotspotpilot.ui

import android.app.TimePickerDialog
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.fang.hotspotpilot.R
import com.fang.hotspotpilot.data.Condition
import com.fang.hotspotpilot.data.HolidayCalendar
import com.fang.hotspotpilot.data.Store
import com.fang.hotspotpilot.databinding.FragmentSettingsBinding
import com.fang.hotspotpilot.service.MonitorService
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class SettingsFragment : Fragment() {
    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        load()
        binding.rgFrequency.setOnCheckedChangeListener { _, id ->
            Store.frequencyMode = when (id) {
                R.id.rbStandard -> Store.FREQ_STANDARD
                R.id.rbPower -> Store.FREQ_POWER_SAVING
                else -> Store.FREQ_ULTRA_POWER_SAVING
            }
            MonitorService.refresh(requireContext())
        }
        binding.rgMap.setOnCheckedChangeListener { _, id ->
            Store.mapProvider = if (id == R.id.rbOsm) Store.MAP_OSM else Store.MAP_GAODE
        }
        binding.swAccessibility.setOnCheckedChangeListener { _, checked ->
            Store.accessibilityFallback = checked
        }
        binding.swQuiet.isChecked = Store.quietEnabled
        updateQuietButtons()
        binding.swQuiet.setOnCheckedChangeListener { _, checked ->
            Store.quietEnabled = checked
            MonitorService.refresh(requireContext())
        }
        binding.btnQuietStart.setOnClickListener {
            val m = Store.quietStartMinute
            TimePickerDialog(
                requireContext(),
                { _, h, min ->
                    Store.quietStartMinute = h * 60 + min
                    updateQuietButtons()
                    MonitorService.refresh(requireContext())
                },
                m / 60,
                m % 60,
                true
            ).show()
        }
        binding.btnQuietEnd.setOnClickListener {
            val m = Store.quietEndMinute.coerceAtMost(1439)
            TimePickerDialog(
                requireContext(),
                { _, h, min ->
                    Store.quietEndMinute = h * 60 + min
                    updateQuietButtons()
                    MonitorService.refresh(requireContext())
                },
                m / 60,
                m % 60,
                true
            ).show()
        }
        binding.btnEditHolidays.setOnClickListener { showHolidayDialog() }
        binding.btnResetHolidays.setOnClickListener {
            Store.holidayOverrides = emptyMap()
            updateHolidayInfo()
            toast("已恢复默认节假日")
        }
    }

    private fun load() {
        binding.rgFrequency.check(
            when (Store.frequencyMode) {
                Store.FREQ_STANDARD -> R.id.rbStandard
                Store.FREQ_POWER_SAVING -> R.id.rbPower
                else -> R.id.rbUltra
            }
        )
        binding.rgMap.check(if (Store.mapProvider == Store.MAP_OSM) R.id.rbOsm else R.id.rbGaode)
        binding.swAccessibility.isChecked = Store.accessibilityFallback
        updateHolidayInfo()
    }

    private fun updateQuietButtons() {
        binding.btnQuietStart.text = Condition.TimeWindow.fmt(Store.quietStartMinute)
        binding.btnQuietEnd.text = Condition.TimeWindow.fmt(Store.quietEndMinute)
    }

    private fun updateHolidayInfo() {
        val overrides = Store.holidayOverrides
        binding.tvHolidayInfo.text = buildString {
            append("内置 2026、2027 年官方放假安排，以及 2028 年推算值（官方通常 2027 年 11 月公布）。")
            if (overrides.isNotEmpty()) {
                append("\n当前已自定义覆盖 ${overrides.size} 天。")
            } else {
                append("\n当前使用内置数据。")
            }
        }
    }

    private fun showHolidayDialog() {
        val ctx = requireContext()
        val (baseHolidays, baseWorkdays) = HolidayCalendar.loadBase(ctx)
        val overrides = Store.holidayOverrides.toMutableMap()
        val years = listOf(2026, 2027, 2028)
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        val holidayFields = HashMap<Int, EditText>()
        val workdayFields = HashMap<Int, EditText>()
        for (year in years) {
            val effectiveHolidays = baseHolidays.filter { it.year == year }.map { it.toString() }.toMutableSet()
            val effectiveWorkdays = baseWorkdays.filter { it.year == year }.map { it.toString() }.toMutableSet()
            for ((k, v) in overrides) {
                val d = HolidayCalendar.parse(k) ?: continue
                if (d.year != year) continue
                when (v) {
                    "holiday" -> {
                        effectiveHolidays.add(k)
                        effectiveWorkdays.remove(k)
                    }
                    "workday" -> {
                        effectiveWorkdays.add(k)
                        effectiveHolidays.remove(k)
                    }
                    "normal" -> {
                        effectiveHolidays.remove(k)
                        effectiveWorkdays.remove(k)
                    }
                }
            }
            root.addView(TextView(ctx).apply {
                text = "${year} 年" + if (year >= 2028) "（估计值，可修改）" else "（官方）"
                textSize = 15f
                setTypeface(null, Typeface.BOLD)
                setTextColor(color(R.color.on_surface))
                setPadding(0, dp(12), 0, dp(4))
            })
            root.addView(TextView(ctx).apply {
                text = "节假日（yyyy-MM-dd，逗号或换行分隔）"
                textSize = 12f
                setTextColor(color(R.color.on_surface_variant))
            })
            val etH = EditText(ctx).apply {
                textSize = 12f
                setText(effectiveHolidays.sorted().joinToString(","))
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                minLines = 2
            }
            root.addView(etH)
            holidayFields[year] = etH
            root.addView(TextView(ctx).apply {
                text = "调休上班日"
                textSize = 12f
                setTextColor(color(R.color.on_surface_variant))
                setPadding(0, dp(8), 0, 0)
            })
            val etW = EditText(ctx).apply {
                textSize = 12f
                setText(effectiveWorkdays.sorted().joinToString(","))
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                minLines = 1
            }
            root.addView(etW)
            workdayFields[year] = etW
        }
        val dialog = MaterialAlertDialogBuilder(ctx)
            .setTitle("编辑节假日")
            .setView(ScrollView(ctx).apply { addView(root) })
            .setPositiveButton("保存", null)
            .setNegativeButton("取消", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                for (year in years) {
                    val newHolidays = parseDateSet(holidayFields[year]?.text?.toString().orEmpty())
                    val newWorkdays = parseDateSet(workdayFields[year]?.text?.toString().orEmpty())
                    val baseH = baseHolidays.filter { it.year == year }.map { it.toString() }.toSet()
                    val baseW = baseWorkdays.filter { it.year == year }.map { it.toString() }.toSet()
                    val allDates = baseH + baseW + newHolidays + newWorkdays
                    for (d in allDates) {
                        val desired = when {
                            d in newHolidays -> "holiday"
                            d in newWorkdays -> "workday"
                            else -> "normal"
                        }
                        val baseState = when {
                            d in baseH -> "holiday"
                            d in baseW -> "workday"
                            else -> "normal"
                        }
                        if (desired == baseState) overrides.remove(d) else overrides[d] = desired
                    }
                }
                Store.holidayOverrides = overrides
                updateHolidayInfo()
                dialog.dismiss()
                toast("节假日已保存")
            }
        }
        dialog.show()
    }

    private fun parseDateSet(text: String): Set<String> =
        text.split(',', '，', ' ', '\n', ';', '；', '\t')
            .map { it.trim() }
            .filter { HolidayCalendar.parse(it) != null }
            .toSet()

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
