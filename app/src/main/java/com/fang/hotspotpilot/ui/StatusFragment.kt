package com.fang.hotspotpilot.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.fang.hotspotpilot.IHotspotService
import com.fang.hotspotpilot.R
import com.fang.hotspotpilot.data.RuntimeState
import com.fang.hotspotpilot.data.StateSnapshot
import com.fang.hotspotpilot.data.Store
import com.fang.hotspotpilot.databinding.FragmentStatusBinding
import com.fang.hotspotpilot.service.BluetoothHelper
import com.fang.hotspotpilot.service.HotspotAccessibilityService
import com.fang.hotspotpilot.service.LocationHelper
import com.fang.hotspotpilot.service.MonitorService
import com.fang.hotspotpilot.service.ShizukuHelper

class StatusFragment : Fragment() {
    private var _binding: FragmentStatusBinding? = null
    private val binding get() = _binding!!

    private val stateListener: (StateSnapshot) -> Unit = { snap ->
        activity?.runOnUiThread {
            if (_binding != null) render(snap)
        }
    }
    private val shizukuListener: () -> Unit = {
        activity?.runOnUiThread {
            if (_binding != null) refresh()
        }
    }

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh() }
    private val backgroundLocationLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }
    private val notificationLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }
    private val bluetoothLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentStatusBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.btnStartStop.setOnClickListener { toggleService() }
        binding.btnEval.setOnClickListener {
            MonitorService.evaluateNow(requireContext())
            toast("已触发评估")
            binding.root.postDelayed({ refresh() }, 800)
        }
        binding.btnReset.setOnClickListener {
            MonitorService.resetState(requireContext())
            toast("已重置规则状态")
            binding.root.postDelayed({ refresh() }, 500)
        }
        binding.btnTestHotspot.setOnClickListener { testHotspot() }
        binding.btnShizuku.setOnClickListener { requestShizuku() }
        binding.btnBattery.setOnClickListener { requestBatteryWhitelist() }
        binding.btnAccessibility.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        binding.btnAppSettings.setOnClickListener {
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + requireContext().packageName)
                )
            )
        }
        binding.btnViewLogs.setOnClickListener {
            (activity as? MainActivity)?.selectTab(R.id.nav_logs)
        }
        binding.tvPermLocation.setOnClickListener {
            locationPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
        binding.tvPermBackground.setOnClickListener {
            if (Build.VERSION.SDK_INT >= 29) {
                backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            }
        }
        binding.tvPermNotification.setOnClickListener {
            if (Build.VERSION.SDK_INT >= 33) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        binding.tvPermBattery.setOnClickListener { requestBatteryWhitelist() }
        binding.tvPermShizuku.setOnClickListener { requestShizuku() }
        binding.tvPermBluetooth.setOnClickListener { requestBluetooth() }
        binding.tvPermAccessibility.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }

    override fun onResume() {
        super.onResume()
        RuntimeState.addListener(stateListener)
        ShizukuHelper.addListener(shizukuListener)
        refresh()
    }

    override fun onPause() {
        super.onPause()
        RuntimeState.removeListener(stateListener)
        ShizukuHelper.removeListener(shizukuListener)
    }

    private fun refresh() {
        render(RuntimeState.snapshot)
        renderPermissions()
        renderRecentLogs()
    }

    private fun render(snap: StateSnapshot) {
        val running = MonitorService.running
        binding.tvServiceState.text = if (running) "● 运行中" else "○ 未运行"
        binding.tvServiceState.setTextColor(color(if (running) R.color.success else R.color.on_surface_variant))
        binding.btnStartStop.text = if (running) "停止监控" else "启动监控"

        val shizukuText = ShizukuHelper.statusText()
        binding.tvShizuku.text = shizukuText
        binding.tvShizuku.setTextColor(color(if (ShizukuHelper.isReady()) R.color.success else R.color.warning))

        binding.tvHotspot.text = when (snap.hotspotOn) {
            true -> "已开启"
            false -> "已关闭"
            null -> "未知"
        }
        binding.tvWifi.text = if (snap.wifiEnabled) (snap.connectedSsid ?: "已开启，未连接") else "WiFi 已关闭"
        binding.tvBluetooth.text = bluetoothStatusText(snap)
        binding.tvLocation.text = snap.location?.let {
            "%.5f, %.5f（%s）".format(it.lat, it.lng, formatTime(snap.locationTime))
        } ?: "暂无定位"
        binding.tvWinner.text = snap.winnerRuleName ?: "无规则命中"
        binding.tvLastToggle.text = formatTime(snap.lastToggleAt)
        binding.tvLastEval.text = formatTime(snap.lastEvalAt)
        binding.tvNextEval.text = when {
            snap.quietNow -> "静默中 · 下次 " + formatTime(snap.nextEvalAt)
            snap.nextEvalAt > 0 -> {
                val remain = snap.nextEvalAt - System.currentTimeMillis()
                val mins = ((remain + 59_999L) / 60_000L).coerceAtLeast(1L)
                "${formatTime(snap.nextEvalAt)}（约 $mins 分钟后）"
            }
            else -> "—"
        }
        binding.tvError.text = snap.lastError ?: "—"
        binding.tvError.setTextColor(color(if (snap.lastError != null) R.color.error else R.color.on_surface))
    }

    private fun renderPermissions() {
        val ctx = requireContext()
        val loc = LocationHelper.hasPermission(ctx)
        val bg = LocationHelper.hasBackgroundPermission(ctx)
        val notif = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val battery = isIgnoringBatteryOptimizations(ctx)
        val shizuku = ShizukuHelper.isReady()
        val acc = HotspotAccessibilityService.isEnabled(ctx)
        val bt = Build.VERSION.SDK_INT < 31 || BluetoothHelper.hasPermission(ctx)
        setPerm(binding.tvPermLocation, loc, "定位权限（前台）")
        setPerm(binding.tvPermBackground, bg, "后台定位权限")
        setPerm(binding.tvPermNotification, notif, "通知权限")
        setPerm(binding.tvPermBattery, battery, "电池优化白名单")
        setPerm(binding.tvPermShizuku, shizuku, "Shizuku 服务")
        setPerm(binding.tvPermBluetooth, bt, "蓝牙权限（蓝牙条件需要）")
        setPerm(binding.tvPermAccessibility, acc, "无障碍兜底（可选）")
    }

    private fun bluetoothStatusText(snap: StateSnapshot): String {
        if (!BluetoothHelper.isSupported(requireContext())) return "不支持蓝牙"
        if (!BluetoothHelper.hasPermission(requireContext())) return "未授予蓝牙权限"
        if (!BluetoothHelper.isEnabled(requireContext())) return "蓝牙已关闭"
        val names = if (snap.bluetoothAvailable) snap.connectedBluetoothNames else BluetoothHelper.connectedNames(requireContext())
        return when {
            names == null -> "未知"
            names.isEmpty() -> "已开启，无连接设备"
            else -> names.joinToString("、")
        }
    }

    private fun requestBluetooth() {
        if (BluetoothHelper.isSupported(requireContext()) && BluetoothHelper.hasPermission(requireContext())) {
            toast("蓝牙权限已授予")
            refresh()
            return
        }
        if (Build.VERSION.SDK_INT >= 31) {
            bluetoothLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + requireContext().packageName)
                    )
                )
            } catch (_: Throwable) {
                toast("无法打开应用设置")
            }
        }
    }

    private fun setPerm(tv: TextView, ok: Boolean, label: String) {
        tv.text = (if (ok) "✓ " else "✗ ") + label + if (ok) "" else "（点击设置）"
        tv.setTextColor(color(if (ok) R.color.success else R.color.error))
    }

    private fun renderRecentLogs() {
        val logs = Store.logs().take(5)
        binding.tvRecentLogs.text = if (logs.isEmpty()) {
            "暂无日志"
        } else {
            logs.joinToString("\n") { "${formatTime(it.time)}  ${it.message}" }
        }
    }

    private fun isIgnoringBatteryOptimizations(ctx: Context): Boolean = try {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        pm.isIgnoringBatteryOptimizations(ctx.packageName)
    } catch (_: Throwable) {
        false
    }

    private fun toggleService() {
        if (MonitorService.running) {
            MonitorService.stop(requireContext())
            toast("正在停止监控")
        } else {
            MonitorService.start(requireContext())
            toast("监控已启动")
        }
        binding.root.postDelayed({ refresh() }, 600)
    }

    private val testingHotspot = java.util.concurrent.atomic.AtomicBoolean(false)

    private fun testHotspot() {
        if (!testingHotspot.compareAndSet(false, true)) {
            toast("正在测试中，请稍候…")
            return
        }
        toast("正在测试热点开关…")
        Thread {
            ShizukuHelper.ensureBound()
            val svc = ShizukuHelper.service
            if (svc == null) {
                runOnUiThread { toast("Shizuku 未连接：${ShizukuHelper.statusText()}") }
                return@Thread
            }
            val before = try {
                svc.isHotspotOn()
            } catch (t: Throwable) {
                null
            }
            if (before == null) {
                runOnUiThread { toast("无法读取热点状态") }
                return@Thread
            }
            val target = !before
            val ok1 = try {
                svc.setHotspot(target)
            } catch (t: Throwable) {
                false
            }
            val mid = waitForState(svc, target, 15000)
            val ok2 = try {
                svc.setHotspot(before)
            } catch (t: Throwable) {
                false
            }
            val after = waitForState(svc, before, 15000)
            val err = try {
                svc.getLastError()
            } catch (_: Throwable) {
                ""
            }
            val success = ok1 && mid == target && ok2 && after == before
            Store.addLog(
                if (success) "I" else "E",
                "测试热点开关：${if (target) "开" else "关"}→${if (before) "开" else "关"}，结果 $before→$mid→$after${if (!success && err.isNotBlank()) "，$err" else ""}"
            )
            testingHotspot.set(false)
            runOnUiThread {
                toast(
                    if (success) "热点开关正常（已恢复原状态）"
                    else "热点切换失败：${err.ifBlank { "未知错误" }}"
                )
                refresh()
            }
        }.start()
    }

    private fun waitForState(svc: IHotspotService, desired: Boolean, timeoutMs: Long): Boolean? {
        val deadline = System.currentTimeMillis() + timeoutMs
        var last: Boolean? = null
        while (System.currentTimeMillis() < deadline) {
            last = try {
                svc.isHotspotOn()
            } catch (_: Throwable) {
                null
            }
            if (last == desired) return last
            Thread.sleep(500)
        }
        return last
    }

    private fun requestShizuku() {
        if (!ShizukuHelper.isShizukuInstalled()) {
            toast("未安装 Shizuku，请先安装并激活")
            return
        }
        if (!ShizukuHelper.isBinderAlive()) {
            toast("Shizuku 未运行，请先打开 Shizuku 并激活")
            return
        }
        if (!ShizukuHelper.hasPermission()) {
            ShizukuHelper.requestPermission()
        } else {
            ShizukuHelper.ensureBound()
            toast("Shizuku 已授权")
        }
        binding.root.postDelayed({ refresh() }, 800)
    }

    private fun requestBatteryWhitelist() {
        val ctx = requireContext()
        try {
            startActivity(
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + ctx.packageName)
                )
            )
        } catch (t: Throwable) {
            try {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (_: Throwable) {
                toast("无法打开电池优化设置")
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
