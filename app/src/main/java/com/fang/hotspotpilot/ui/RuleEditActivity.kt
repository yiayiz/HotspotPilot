package com.fang.hotspotpilot.ui

import android.Manifest
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.fang.hotspotpilot.R
import com.fang.hotspotpilot.data.Action
import com.fang.hotspotpilot.data.Condition
import com.fang.hotspotpilot.data.DayType
import com.fang.hotspotpilot.data.HolidayCalendar
import com.fang.hotspotpilot.data.Rule
import com.fang.hotspotpilot.data.Store
import com.fang.hotspotpilot.databinding.ActivityRuleEditBinding
import com.fang.hotspotpilot.engine.ScanEntry
import com.fang.hotspotpilot.engine.WifiParser
import com.fang.hotspotpilot.engine.WifiStatus
import com.fang.hotspotpilot.service.BluetoothHelper
import com.fang.hotspotpilot.service.MonitorService
import com.fang.hotspotpilot.service.ShizukuHelper
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.UUID

class RuleEditActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_RULE_ID = "rule_id"

        fun start(context: Context, ruleId: String?) {
            context.startActivity(
                Intent(context, RuleEditActivity::class.java).putExtra(EXTRA_RULE_ID, ruleId)
            )
        }
    }

    private lateinit var binding: ActivityRuleEditBinding
    private var ruleId: String? = null
    private var createdAt: Long = System.currentTimeMillis()
    private val conditions = mutableListOf<Condition>()
    private var editingIndex = -1

    private val bluetoothPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) pickBluetoothDevice() else toast("未授予蓝牙权限")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        binding = ActivityRuleEditBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyEdgeToEdgeWithInsets(binding.root, binding.toolbar, binding.bottomBar)
        binding.toolbar.setNavigationOnClickListener { finish() }
        ruleId = intent.getStringExtra(EXTRA_RULE_ID)
        val existing = Store.rule(ruleId)
        if (existing != null) {
            binding.toolbar.title = "编辑规则"
            binding.etName.setText(existing.name)
            binding.etPriority.setText(existing.priority.toString())
            binding.etInterval.setText(existing.intervalMinutes.toString())
            binding.switchEnabled.isChecked = existing.enabled
            if (existing.action == Action.HOTSPOT_OFF) binding.rbOff.isChecked = true else binding.rbOn.isChecked = true
            conditions.addAll(existing.conditions)
            createdAt = existing.createdAt
        } else {
            binding.toolbar.title = "新建规则"
            binding.etPriority.setText("0")
            binding.etInterval.setText("0")
            binding.switchEnabled.isChecked = true
            binding.rbOn.isChecked = true
        }
        binding.btnAddCondition.setOnClickListener { chooseConditionType() }
        binding.btnSave.setOnClickListener { save() }
        binding.btnDelete.setOnClickListener { confirmDelete() }
        renderConditions()
    }

    private fun chooseConditionType() {
        editingIndex = -1
        val items = arrayOf("已连接的 WiFi", "附近有 WiFi", "蓝牙设备", "地理围栏", "时间段")
        MaterialAlertDialogBuilder(this)
            .setTitle("添加条件")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> pickConnectedWifi()
                    1 -> pickNearbyWifi()
                    2 -> pickBluetoothDevice()
                    3 -> pickGeofence()
                    4 -> editTimeWindow(null)
                }
            }
            .show()
    }

    private fun applyCondition(condition: Condition) {
        if (editingIndex in conditions.indices) {
            conditions[editingIndex] = condition
        } else {
            conditions.add(condition)
        }
        editingIndex = -1
        renderConditions()
    }

    private fun editCondition(index: Int) {
        editingIndex = index
        when (val c = conditions[index]) {
            is Condition.WifiConnected -> pickConnectedWifi()
            is Condition.WifiNearby -> pickNearbyWifi()
            is Condition.BluetoothDevice -> pickBluetoothDevice()
            is Condition.Geofence -> pickGeofence()
            is Condition.TimeWindow -> editTimeWindow(c)
        }
    }

    private fun renderConditions() {
        val container = binding.conditionContainer
        container.removeAllViews()
        if (conditions.isEmpty()) {
            val tv = TextView(this).apply {
                text = "还没有条件，点击下方按钮添加"
                setTextColor(color(R.color.on_surface_variant))
                textSize = 13f
                setPadding(0, dp(8), 0, dp(8))
            }
            container.addView(tv)
            return
        }
        conditions.forEachIndexed { index, condition ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(8), dp(2), dp(8))
                background = outlinedBackground(color(R.color.surface), color(R.color.outline), 10)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
                isClickable = true
                setOnClickListener { editCondition(index) }
            }
            val icon = ImageView(this).apply {
                setImageResource(conditionIcon(condition))
                layoutParams = LinearLayout.LayoutParams(dp(20), dp(20))
            }
            val tv = TextView(this).apply {
                text = condition.summary()
                textSize = 14f
                setTextColor(color(R.color.on_surface))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(10)
                }
            }
            val btnEdit = ImageButton(this).apply {
                setImageResource(R.drawable.ic_edit)
                background = null
                contentDescription = "编辑条件"
                setOnClickListener { editCondition(index) }
                layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
            }
            val btnDel = ImageButton(this).apply {
                setImageResource(R.drawable.ic_delete)
                background = null
                contentDescription = "删除条件"
                setOnClickListener {
                    conditions.removeAt(index)
                    renderConditions()
                }
                layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
            }
            row.addView(icon)
            row.addView(tv)
            row.addView(btnEdit)
            row.addView(btnDel)
            container.addView(row)
        }
    }

    private fun conditionIcon(condition: Condition): Int = when (condition) {
        is Condition.WifiConnected, is Condition.WifiNearby -> R.drawable.ic_wifi
        is Condition.BluetoothDevice -> R.drawable.ic_bluetooth
        is Condition.Geofence -> R.drawable.ic_place
        is Condition.TimeWindow -> R.drawable.ic_time
    }

    // ---------- Bluetooth picker ----------

    private fun pickBluetoothDevice() {
        if (!BluetoothHelper.isSupported(this)) {
            toast("此设备不支持蓝牙")
            return
        }
        if (!BluetoothHelper.hasPermission(this)) {
            MaterialAlertDialogBuilder(this)
                .setTitle("需要蓝牙权限")
                .setMessage("读取已连接/已配对的蓝牙设备需要“附近的设备”（蓝牙连接）权限。")
                .setPositiveButton("去授权") { _, _ ->
                    if (Build.VERSION.SDK_INT >= 31) {
                        bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                    } else {
                        startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + packageName)
                            )
                        )
                    }
                }
                .setNegativeButton("取消", null)
                .show()
            return
        }
        val bonded = BluetoothHelper.bondedDevices(this)
        if (bonded.isEmpty()) {
            showManualBluetoothDialog()
            return
        }
        val names = bonded.map { it.first }
        val labels = bonded.map { (name, connected) -> if (connected) "$name（已连接）" else name }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle("选择蓝牙设备")
            .setItems(labels) { _, which -> chooseBluetoothState(names[which]) }
            .setNeutralButton("手动输入") { _, _ -> showManualBluetoothDialog() }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun chooseBluetoothState(name: String) {
        MaterialAlertDialogBuilder(this)
            .setTitle("蓝牙条件：$name")
            .setItems(arrayOf("已连接该设备", "未连接该设备")) { _, which ->
                applyCondition(Condition.BluetoothDevice(name, connected = which == 0))
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showManualBluetoothDialog() {
        val input = EditText(this).apply {
            hint = "蓝牙设备名称（如 SS.6）"
            setSingleLine(true)
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("输入蓝牙设备名称")
            .setView(input)
            .setPositiveButton("下一步") { _, _ ->
                val name = input.text?.toString()?.trim().orEmpty()
                if (name.isEmpty()) toast("名称不能为空") else chooseBluetoothState(name)
            }
            .setNegativeButton("取消", null)
            .show()
    }

    // ---------- WiFi pickers ----------

    private fun scanWifiAsync(onResult: (WifiStatus, List<ScanEntry>, String?) -> Unit) {
        val loading = MaterialAlertDialogBuilder(this)
            .setTitle("正在扫描附近 WiFi…")
            .setMessage("请稍候")
            .setCancelable(false)
            .create()
        loading.show()
        Thread {
            var status = WifiStatus(false, null, null)
            var entries: List<ScanEntry> = emptyList()
            var error: String? = null
            try {
                ShizukuHelper.ensureBound()
                val svc = ShizukuHelper.service
                if (svc == null) {
                    error = "Shizuku 未连接（${ShizukuHelper.statusText()}）"
                } else {
                    status = WifiParser.parseWifiStatus(svc.wifiStatus)
                    entries = WifiParser.parseScanResults(svc.scanWifi())
                }
            } catch (t: Throwable) {
                error = t.message ?: t.javaClass.simpleName
            }
            runOnUiThread {
                try {
                    loading.dismiss()
                } catch (_: Throwable) {
                }
                onResult(status, entries, error)
            }
        }.start()
    }

    private fun pickConnectedWifi() {
        scanWifiAsync { status, entries, error ->
            val names = LinkedHashSet<String>()
            status.connectedSsid?.let { names.add(it) }
            entries.forEach { names.add(it.ssid) }
            if (names.isEmpty()) {
                toast(error ?: "未扫描到 WiFi，请确认 Shizuku 已连接且 WiFi 已开启")
                showManualSsidDialog { ssid -> applyCondition(Condition.WifiConnected(ssid)) }
                return@scanWifiAsync
            }
            val list = names.toList()
            val labels = list.map { ssid ->
                val rssi = entries.firstOrNull { it.ssid == ssid }?.rssi
                buildString {
                    append(ssid)
                    if (ssid == status.connectedSsid) append("（当前已连接）")
                    if (rssi != null) append("  $rssi dBm")
                }
            }.toTypedArray()
            MaterialAlertDialogBuilder(this)
                .setTitle("选择已连接的 WiFi")
                .setItems(labels) { _, which -> applyCondition(Condition.WifiConnected(list[which])) }
                .setNeutralButton("手动输入") { _, _ ->
                    showManualSsidDialog { ssid -> applyCondition(Condition.WifiConnected(ssid)) }
                }
                .setNegativeButton("取消", null)
                .show()
        }
    }

    private fun pickNearbyWifi() {
        scanWifiAsync { status, entries, error ->
            val names = LinkedHashSet<String>()
            status.connectedSsid?.let { names.add(it) }
            entries.forEach { names.add(it.ssid) }
            if (names.isEmpty()) {
                toast(error ?: "未扫描到 WiFi，请确认 Shizuku 已连接且 WiFi 已开启")
                return@scanWifiAsync
            }
            val list = names.toList()
            val labels = list.map { ssid ->
                val rssi = entries.firstOrNull { it.ssid == ssid }?.rssi
                if (rssi != null) "$ssid  ($rssi dBm)" else ssid
            }.toTypedArray()
            val checked = BooleanArray(list.size) { false }
            MaterialAlertDialogBuilder(this)
                .setTitle("选择附近的 WiFi（可多选）")
                .setMultiChoiceItems(labels, checked) { _, which, isChecked -> checked[which] = isChecked }
                .setPositiveButton("下一步") { _, _ ->
                    val selected = list.filterIndexed { i, _ -> checked[i] }
                    if (selected.isEmpty()) {
                        toast("请至少选择一个 WiFi")
                    } else {
                        showMinRssiDialog { minRssi -> applyCondition(Condition.WifiNearby(selected, minRssi)) }
                    }
                }
                .setNegativeButton("取消", null)
                .show()
        }
    }

    private fun showManualSsidDialog(onOk: (String) -> Unit) {
        val input = EditText(this).apply {
            hint = "WiFi 名称（区分大小写）"
            setSingleLine(true)
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("输入 WiFi 名称")
            .setView(input)
            .setPositiveButton("确定") { _, _ ->
                val ssid = input.text?.toString()?.trim().orEmpty()
                if (ssid.isEmpty()) toast("名称不能为空") else onOk(ssid)
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showMinRssiDialog(onOk: (Int) -> Unit) {
        val input = EditText(this).apply {
            hint = "最低信号强度 dBm（-100 表示不限）"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED
            setText("-100")
            setSingleLine(true)
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("信号强度门槛")
            .setMessage("扫描到的信号强度大于等于该值才算“附近有 WiFi”。例如 -80 表示信号较好，-100 表示不限。")
            .setView(input)
            .setPositiveButton("确定") { _, _ ->
                val v = input.text?.toString()?.trim()?.toIntOrNull() ?: -100
                onOk(v.coerceIn(-100, 0))
            }
            .setNegativeButton("取消", null)
            .show()
    }

    // ---------- Geofence picker ----------

    private fun pickGeofence() {
        val geofences = Store.geofences()
        if (geofences.isEmpty()) {
            MaterialAlertDialogBuilder(this)
                .setTitle("还没有围栏")
                .setMessage("请先到「围栏」页新建至少一个地理围栏")
                .setPositiveButton("知道了", null)
                .show()
            return
        }
        val labels = geofences.map {
            "${it.name}（%.2f, %.2f · %.2f km）".format(it.lat, it.lng, it.radiusKm)
        }.toTypedArray()
        val checked = BooleanArray(geofences.size) { false }
        MaterialAlertDialogBuilder(this)
            .setTitle("选择围栏（可多选）")
            .setMultiChoiceItems(labels, checked) { _, which, isChecked -> checked[which] = isChecked }
            .setPositiveButton("下一步") { _, _ ->
                val ids = geofences.filterIndexed { i, _ -> checked[i] }.map { it.id }
                if (ids.isEmpty()) {
                    toast("请至少选择一个围栏")
                } else {
                    MaterialAlertDialogBuilder(this)
                        .setTitle("位置条件")
                        .setItems(arrayOf("位于所选围栏内（任意一个）", "位于所选围栏外（全部之外）")) { _, which ->
                            applyCondition(Condition.Geofence(ids, inside = which == 0))
                        }
                        .setNegativeButton("取消", null)
                        .show()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    // ---------- Time window ----------

    private fun editTimeWindow(existing: Condition.TimeWindow?) {
        val dayTypes = DayType.entries.toTypedArray()
        var dayType = existing?.dayType ?: DayType.EVERYDAY
        val weekdays = (existing?.weekdays ?: emptySet()).toMutableSet()
        var startMinute = existing?.startMinute ?: 0
        var endMinute = existing?.endMinute ?: 1440

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        root.addView(sectionLabel("日期类型"))
        val spinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@RuleEditActivity, android.R.layout.simple_spinner_dropdown_item, dayTypes.map { it.label })
            setSelection(dayTypes.indexOf(dayType))
        }
        root.addView(spinner)

        val weekdaysRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        for (d in 1..7) {
            val cb = CheckBox(this).apply {
                text = Condition.TimeWindow.weekdayLabel(d).removePrefix("周")
                textSize = 12f
                isChecked = d in weekdays
                setOnCheckedChangeListener { _, checked ->
                    if (checked) weekdays.add(d) else weekdays.remove(d)
                }
            }
            weekdaysRow.addView(cb, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        root.addView(weekdaysRow)

        val etDates = EditText(this).apply {
            hint = "yyyy-MM-dd，多个用逗号分隔"
            textSize = 13f
            setText((existing?.dates ?: emptyList()).joinToString(","))
        }
        root.addView(etDates)

        val allDayCheck = CheckBox(this).apply {
            text = "全天（00:00–24:00）"
            isChecked = startMinute == 0 && endMinute == 1440
        }
        root.addView(allDayCheck)

        val timeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val btnStart = android.widget.Button(this).apply {
            text = Condition.TimeWindow.fmt(startMinute)
            setOnClickListener {
                TimePickerDialog(
                    this@RuleEditActivity,
                    { _, h, m ->
                        startMinute = h * 60 + m
                        text = Condition.TimeWindow.fmt(startMinute)
                    },
                    (startMinute / 60).coerceIn(0, 23),
                    startMinute % 60,
                    true
                ).show()
            }
        }
        val btnEnd = android.widget.Button(this).apply {
            text = Condition.TimeWindow.fmt(endMinute)
            setOnClickListener {
                val base = if (endMinute >= 1440) 1439 else endMinute
                TimePickerDialog(
                    this@RuleEditActivity,
                    { _, h, m ->
                        endMinute = h * 60 + m
                        text = Condition.TimeWindow.fmt(endMinute)
                    },
                    base / 60,
                    base % 60,
                    true
                ).show()
            }
        }
        timeRow.addView(btnStart)
        timeRow.addView(TextView(this).apply { text = "  至  " })
        timeRow.addView(btnEnd)
        root.addView(timeRow)

        val hint = TextView(this).apply {
            text = "跨零点（如 22:00–06:00）按开始那天判断日期类型。"
            textSize = 12f
            setTextColor(color(R.color.on_surface_variant))
            setPadding(0, dp(6), 0, 0)
        }
        root.addView(hint)

        fun updateVisibility() {
            weekdaysRow.setVisible(dayType == DayType.CUSTOM_WEEKDAYS)
            etDates.setVisible(dayType == DayType.CUSTOM_DATES)
            timeRow.setVisible(!allDayCheck.isChecked)
            hint.setVisible(!allDayCheck.isChecked)
        }
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                dayType = dayTypes[position]
                updateVisibility()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {
            }
        }
        allDayCheck.setOnCheckedChangeListener { _, _ -> updateVisibility() }
        updateVisibility()

        val scroll = ScrollView(this).apply { addView(root) }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("时间段")
            .setView(scroll)
            .setPositiveButton("确定", null)
            .setNegativeButton("取消", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (dayType == DayType.CUSTOM_WEEKDAYS && weekdays.isEmpty()) {
                    toast("请至少选择一天")
                    return@setOnClickListener
                }
                var dates = emptyList<String>()
                if (dayType == DayType.CUSTOM_DATES) {
                    dates = parseDates(etDates.text?.toString().orEmpty())
                    if (dates.isEmpty()) {
                        toast("请输入有效日期，如 2027-01-01")
                        return@setOnClickListener
                    }
                }
                val allDay = allDayCheck.isChecked
                val condition = Condition.TimeWindow(
                    dayType = dayType,
                    weekdays = weekdays.toSet(),
                    dates = dates,
                    startMinute = if (allDay) 0 else startMinute,
                    endMinute = if (allDay) 1440 else endMinute
                )
                applyCondition(condition)
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun parseDates(text: String): List<String> =
        text.split(',', '，', ' ', '\n', ';', '；', '\t')
            .map { it.trim() }
            .filter { HolidayCalendar.parse(it) != null }
            .distinct()

    private fun sectionLabel(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 13f
        setTextColor(color(R.color.on_surface_variant))
        setTypeface(null, Typeface.BOLD)
        setPadding(0, dp(10), 0, dp(2))
    }

    // ---------- Save / delete ----------

    private fun save() {
        val name = binding.etName.text?.toString()?.trim().orEmpty()
        if (name.isEmpty()) {
            toast("请输入规则名称")
            return
        }
        val priority = binding.etPriority.text?.toString()?.trim()?.toIntOrNull() ?: 0
        if (conditions.isEmpty()) {
            toast("请至少添加一个条件")
            return
        }
        val action = if (binding.rbOff.isChecked) Action.HOTSPOT_OFF else Action.HOTSPOT_ON
        val interval = binding.etInterval.text?.toString()?.trim()?.toIntOrNull()?.coerceIn(0, 1440) ?: 0
        val rule = Rule(
            id = ruleId ?: UUID.randomUUID().toString(),
            name = name,
            enabled = binding.switchEnabled.isChecked,
            priority = priority,
            conditions = conditions.toList(),
            action = action,
            createdAt = createdAt,
            intervalMinutes = interval
        )
        Store.saveRule(rule)
        MonitorService.refresh(this)
        toast("已保存")
        finish()
    }

    private fun confirmDelete() {
        val id = ruleId
        if (id == null) {
            finish()
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("删除规则")
            .setMessage("确定删除这条规则吗？")
            .setNegativeButton("取消", null)
            .setPositiveButton("删除") { _, _ ->
                Store.deleteRule(id)
                MonitorService.refresh(this)
                finish()
            }
            .show()
    }
}
