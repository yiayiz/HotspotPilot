package com.fang.hotspotpilot.service

import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.fang.hotspotpilot.IHotspotService
import com.fang.hotspotpilot.data.Action
import com.fang.hotspotpilot.data.Condition
import com.fang.hotspotpilot.data.HolidayCalendar
import com.fang.hotspotpilot.data.LatLng
import com.fang.hotspotpilot.data.RuntimeState
import com.fang.hotspotpilot.data.StateSnapshot
import com.fang.hotspotpilot.data.Store
import com.fang.hotspotpilot.engine.EvalContext
import com.fang.hotspotpilot.engine.RuleEngine
import com.fang.hotspotpilot.engine.SchedulePolicy
import com.fang.hotspotpilot.engine.TogglePolicy
import com.fang.hotspotpilot.engine.TransitionTracker
import com.fang.hotspotpilot.engine.WifiParser
import com.fang.hotspotpilot.engine.WifiStatus
import java.time.LocalDateTime
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class MonitorService : Service() {
    companion object {
        const val ACTION_START = "com.fang.hotspotpilot.action.START"
        const val ACTION_STOP = "com.fang.hotspotpilot.action.STOP"
        const val ACTION_EVAL = "com.fang.hotspotpilot.action.EVAL"
        const val ACTION_REFRESH = "com.fang.hotspotpilot.action.REFRESH"
        const val ACTION_RESET = "com.fang.hotspotpilot.action.RESET"

        @Volatile
        var running: Boolean = false
            private set

        fun start(context: Context) {
            val intent = Intent(context, MonitorService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            try {
                context.startService(Intent(context, MonitorService::class.java).setAction(ACTION_STOP))
            } catch (_: Throwable) {
            }
        }

        fun evaluateNow(context: Context) {
            try {
                context.startService(Intent(context, MonitorService::class.java).setAction(ACTION_EVAL))
            } catch (_: Throwable) {
            }
        }

        fun refresh(context: Context) {
            if (!running) return
            try {
                context.startService(Intent(context, MonitorService::class.java).setAction(ACTION_REFRESH))
            } catch (_: Throwable) {
            }
        }

        fun resetState(context: Context) {
            Store.lastWinnerId = null
            if (running) {
                try {
                    context.startService(Intent(context, MonitorService::class.java).setAction(ACTION_RESET))
                } catch (_: Throwable) {
                }
            }
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val evaluating = AtomicBoolean(false)
    private var nextRunnable: Runnable? = null

    @Volatile
    private var nearbySsids: Map<String, Int> = emptyMap()

    @Volatile
    private var lastScanAt: Long = 0L

    @Volatile
    private var lastLocation: LatLng? = null

    @Volatile
    private var lastLocationAt: Long = 0L

    private var tracker = TransitionTracker(null)
    private val lastLogAt = HashMap<String, Long>()
    private var lastNotifText: String = ""
    private var lastShizukuNotified: Boolean = false
    private var dozeChecked: Boolean = false

    @Volatile
    private var forceNext: Boolean = false

    @Volatile
    private var forceRefreshNext: Boolean = false

    @Volatile
    private var rerunRequested: Boolean = false

    @Volatile
    private var activeRuleIntervalMinutes: Int = 0

    private val wakeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (!running) return
            forceRefreshNext = when (intent?.action) {
                Intent.ACTION_USER_PRESENT -> activeRuleIntervalMinutes > 0
                else -> true
            }
            evaluateNow()
        }
    }

    private fun registerWakeReceiver() {
        try {
            val filter = IntentFilter().apply {
                addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
                addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION)
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            ContextCompat.registerReceiver(this, wakeReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        } catch (_: Throwable) {
        }
    }

    private fun unregisterWakeReceiver() {
        try {
            unregisterReceiver(wakeReceiver)
        } catch (_: Throwable) {
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        ShizukuHelper.init(this)
        Notifier.createChannels(this)
        tracker = TransitionTracker(Store.lastWinnerId)
        startForegroundCompat(
            RuntimeState.snapshot.copy(
                serviceRunning = true,
                shizukuStatus = ShizukuHelper.statusText()
            )
        )
        registerWakeReceiver()
    }

    private fun startForegroundCompat(snapshot: StateSnapshot) {
        val notification = Notifier.buildMonitorNotification(this, snapshot)
        val type = if (LocationHelper.hasPermission(this)) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        }
        try {
            ServiceCompat.startForeground(this, Notifier.NOTIF_MONITOR, notification, type)
        } catch (t: Throwable) {
            try {
                ServiceCompat.startForeground(
                    this,
                    Notifier.NOTIF_MONITOR,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } catch (_: Throwable) {
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                Store.monitorEnabled = false
                stopLoop()
                WatchdogReceiver.cancel(this)
                RuntimeState.update(RuntimeState.snapshot.copy(serviceRunning = false))
                try {
                    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                } catch (_: Throwable) {
                }
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_RESET -> {
                Store.lastWinnerId = null
                tracker.reset()
                Store.addLog("I", "已重置规则状态，立即按当前命中规则执行")
                if (running) {
                    forceNext = true
                    evaluateNow()
                    return START_STICKY
                }
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_EVAL -> {
                if (!running) {
                    Store.monitorEnabled = true
                    running = true
                    WatchdogReceiver.schedule(this)
                }
                forceNext = true
                evaluateNow()
                return START_STICKY
            }

            ACTION_REFRESH -> {
                if (running) {
                    evaluateNow()
                    return START_STICKY
                }
                return START_NOT_STICKY
            }

            else -> {
                Store.monitorEnabled = true
                running = true
                WatchdogReceiver.schedule(this)
                startLoop(300L)
                return START_STICKY
            }
        }
    }

    private fun startLoop(initialDelayMs: Long) {
        nextRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable { evaluateNow() }
        nextRunnable = r
        mainHandler.postDelayed(r, initialDelayMs)
    }

    private fun stopLoop() {
        nextRunnable?.let { mainHandler.removeCallbacks(it) }
        nextRunnable = null
        running = false
    }

    private fun evaluateNow() {
        if (!evaluating.compareAndSet(false, true)) {
            rerunRequested = true
            return
        }
        val force = forceNext
        forceNext = false
        val nowLdt = LocalDateTime.now()
        val quiet = !force && SchedulePolicy.isQuiet(
            nowLdt, Store.quietEnabled, Store.quietStartMinute, Store.quietEndMinute
        )
        worker.execute {
            if (quiet) {
                try {
                    logThrottled(
                        "quiet",
                        "I",
                        "静默时段（${Condition.TimeWindow.fmt(Store.quietStartMinute)}–${Condition.TimeWindow.fmt(Store.quietEndMinute)}），暂停评估与扫描"
                    )
                    val delay = SchedulePolicy.nextDelayMs(
                        nowLdt, Store.evalIntervalMs(), Store.quietEnabled, Store.quietStartMinute, Store.quietEndMinute
                    )
                    val snap = RuntimeState.snapshot.copy(
                        serviceRunning = running,
                        shizukuStatus = ShizukuHelper.statusText(),
                        quietNow = true,
                        nextEvalAt = System.currentTimeMillis() + delay
                    )
                    RuntimeState.update(snap)
                    mainHandler.post {
                        evaluating.set(false)
                        if (running) {
                            if (rerunRequested) {
                                rerunRequested = false
                                evaluateNow()
                            } else {
                                updateNotification(snap)
                                startLoop(delay)
                            }
                        }
                    }
                } catch (_: Throwable) {
                    mainHandler.post {
                        evaluating.set(false)
                        if (running) startLoop(Store.evalIntervalMs())
                    }
                }
                return@execute
            }
            try {
                val result = evaluateOnce(force, nowLdt)
                mainHandler.post {
                    evaluating.set(false)
                    if (running) {
                        if (rerunRequested) {
                            rerunRequested = false
                            evaluateNow()
                        } else {
                            updateNotification(result.first)
                            startLoop(result.second)
                        }
                    }
                }
            } catch (t: Throwable) {
                mainHandler.post {
                    evaluating.set(false)
                    Store.addLog("E", "评估异常：${t.javaClass.simpleName}: ${t.message}")
                    if (running) startLoop(Store.evalIntervalMs())
                }
            }
        }
    }

    private fun evaluateOnce(force: Boolean, nowLdt: LocalDateTime): Pair<StateSnapshot, Long> {
        val now = System.currentTimeMillis()
        val rules = Store.rules()
        val geofences = Store.geofences()
        val enabledRules = rules.filter { it.enabled }
        val needNearby = enabledRules.any { r -> r.conditions.any { it is Condition.WifiNearby } }
        val needLocation = enabledRules.any { r -> r.conditions.any { it is Condition.Geofence } }
        val needBluetooth = enabledRules.any { r -> r.conditions.any { it is Condition.BluetoothDevice } }
        val refreshNow = force || forceRefreshNext
        forceRefreshNext = false
        val prevWinner = rules.firstOrNull { it.id == tracker.confirmedWinnerId && it.enabled }
        val prevIntervalMin = prevWinner?.intervalMinutes ?: 0
        val scanInterval = SchedulePolicy.expensiveIntervalMs(prevIntervalMin, Store.scanIntervalMs())
        val locateInterval = SchedulePolicy.expensiveIntervalMs(prevIntervalMin, Store.locateIntervalMs())

        ShizukuHelper.ensureBound()
        val svc = ShizukuHelper.service
        val shizukuStatus = ShizukuHelper.statusText()
        if (svc == null) {
            logThrottled("shizuku", "W", "Shizuku 不可用（$shizukuStatus），跳过本次评估")
            if (!lastShizukuNotified) {
                lastShizukuNotified = true
                Notifier.notifyEvent(
                    this,
                    "热点哨兵需要 Shizuku",
                    "请打开 Shizuku 并授权热点哨兵，否则无法切换热点"
                )
            }
            val delay = SchedulePolicy.nextDelayMs(
                nowLdt, Store.evalIntervalMs(), Store.quietEnabled, Store.quietStartMinute, Store.quietEndMinute
            )
            val snap = RuntimeState.snapshot.copy(
                serviceRunning = running,
                shizukuStatus = shizukuStatus,
                hotspotOn = null,
                lastEvalAt = now,
                nextEvalAt = now + delay,
                quietNow = false,
                lastError = "Shizuku: $shizukuStatus"
            )
            RuntimeState.update(snap)
            return snap to delay
        }
        lastShizukuNotified = false

        if (!dozeChecked) {
            dozeChecked = true
            try {
                if (svc.addDozeWhitelist(packageName)) {
                    Store.addLog("I", "已加入系统 Doze 白名单")
                }
            } catch (_: Throwable) {
            }
        }

        var hotspotOn: Boolean? = null
        try {
            hotspotOn = svc.isHotspotOn()
        } catch (t: Throwable) {
            logThrottled("hotspotState", "W", "读取热点状态失败：${t.message}")
        }

        var wifiStatus = WifiStatus(false, null, null)
        try {
            wifiStatus = WifiParser.parseWifiStatus(svc.getWifiStatus())
        } catch (t: Throwable) {
            logThrottled("wifiStatus", "W", "读取 WiFi 状态失败：${t.message}")
        }

        if (!wifiStatus.wifiEnabled) {
            nearbySsids = emptyMap()
            lastScanAt = 0L
        } else if (needNearby && (refreshNow || now - lastScanAt >= scanInterval)) {
            try {
                val entries = WifiParser.parseScanResults(svc.scanWifi())
                nearbySsids = entries.associate { it.ssid to it.rssi }
                lastScanAt = now
            } catch (t: Throwable) {
                logThrottled("scan", "W", "扫描附近 WiFi 失败：${t.message}")
            }
        }

        var location: LatLng? = lastLocation
        var locationAt = lastLocationAt
        if (needLocation && (location == null || refreshNow || now - locationAt >= locateInterval)) {
            val fresh = LocationHelper.requestSingle(this, 5000)
            if (fresh != null) {
                location = fresh.first
                locationAt = fresh.second
                lastLocation = location
                lastLocationAt = locationAt
            } else {
                val lastKnown = LocationHelper.lastKnown(this)
                if (lastKnown != null && (location == null || lastKnown.second > locationAt)) {
                    location = lastKnown.first
                    locationAt = lastKnown.second
                    lastLocation = location
                    lastLocationAt = locationAt
                }
            }
        }

        var bluetoothAvailable = false
        var connectedBluetooth: Set<String> = emptySet()
        if (needBluetooth) {
            val names = BluetoothHelper.connectedNames(this)
            if (names == null) {
                logThrottled("bluetooth", "W", "无法读取蓝牙状态（未授予蓝牙权限或设备不支持）")
            } else {
                bluetoothAvailable = true
                connectedBluetooth = names
            }
        }

        val calendar = HolidayCalendar.load(this)
        val ctx = EvalContext(
            wifiEnabled = wifiStatus.wifiEnabled,
            connectedSsid = wifiStatus.connectedSsid,
            nearbySsids = nearbySsids,
            location = location,
            now = nowLdt,
            calendar = calendar,
            geofences = geofences,
            bluetoothAvailable = bluetoothAvailable,
            connectedBluetoothNames = connectedBluetooth
        )
        val winner = RuleEngine.findWinner(rules, ctx)

        if (force) {
            Store.lastWinnerId = null
            tracker.forceConfirm(winner?.id)
        } else {
            tracker.onWinner(winner?.id, 1)
        }
        val confirmedWinnerId = tracker.confirmedWinnerId

        var lastError: String? = null
        var retrySoon = false
        if (confirmedWinnerId != Store.lastWinnerId) {
            if (confirmedWinnerId == null) {
                Store.lastWinnerId = null
                Store.addLog("I", "无规则命中，保持当前热点状态")
            } else {
                val rule = rules.firstOrNull { it.id == confirmedWinnerId }
                if (rule == null) {
                    Store.lastWinnerId = null
                } else {
                    val desiredOn = rule.action == Action.HOTSPOT_ON
                    if (hotspotOn == desiredOn) {
                        Store.lastWinnerId = rule.id
                        Store.addLog(
                            "I",
                            "规则「${rule.name}」命中，热点已是${if (desiredOn) "开启" else "关闭"}状态，无需操作"
                        )
                    } else {
                        if (!force && !TogglePolicy.canToggle(now, Store.lastToggleAt, Store.TOGGLE_COOLDOWN_SEC)) {
                            retrySoon = true
                            logThrottled(
                                "cooldown",
                                "I",
                                "规则「${rule.name}」命中，处于冷却期（${Store.TOGGLE_COOLDOWN_SEC} 秒），稍后重试"
                            )
                        } else {
                            val ok = performToggle(svc, desiredOn)
                            if (ok) {
                                Store.lastWinnerId = rule.id
                                Store.lastToggleAt = System.currentTimeMillis()
                                hotspotOn = desiredOn
                                Store.addLog(
                                    "I",
                                    "规则「${rule.name}」命中 → 已${if (desiredOn) "打开" else "关闭"}热点"
                                )
                                Notifier.notifyEvent(
                                    this,
                                    if (desiredOn) "热点已打开" else "热点已关闭",
                                    "规则：${rule.name}"
                                )
                            } else {
                                val err = try {
                                    svc.getLastError()
                                } catch (_: Throwable) {
                                    ""
                                }
                                lastError = err.ifBlank { "热点切换失败" }
                                retrySoon = true
                                Store.lastToggleAt = System.currentTimeMillis()
                                Store.addLog(
                                    "E",
                                    "规则「${rule.name}」命中，但${if (desiredOn) "打开" else "关闭"}热点失败：$lastError"
                                )
                            }
                        }
                    }
                }
            }
        }

        val winnerRule = rules.firstOrNull { it.id == confirmedWinnerId }
        val pendingRule = rules.firstOrNull { it.id == tracker.pendingWinnerId }
        val pendingDifferent = pendingRule != null && pendingRule.id != confirmedWinnerId
        val effectiveIntervalMin = winnerRule?.takeIf { it.enabled }?.intervalMinutes ?: 0
        activeRuleIntervalMinutes = effectiveIntervalMin
        val baseDelay = if (retrySoon || pendingDifferent) {
            Store.evalIntervalMs()
        } else {
            SchedulePolicy.baseDelayMs(effectiveIntervalMin, Store.evalIntervalMs())
        }
        val delay = SchedulePolicy.nextDelayMs(
            nowLdt, baseDelay, Store.quietEnabled, Store.quietStartMinute, Store.quietEndMinute
        )
        val snap = StateSnapshot(
            serviceRunning = running,
            shizukuStatus = shizukuStatus,
            hotspotOn = hotspotOn,
            wifiEnabled = wifiStatus.wifiEnabled,
            connectedSsid = wifiStatus.connectedSsid,
            location = location,
            locationTime = locationAt,
            winnerRuleId = confirmedWinnerId,
            winnerRuleName = winnerRule?.name,
            pendingRuleName = if (pendingRule != null && pendingRule.id != confirmedWinnerId) pendingRule.name else null,
            pendingCount = tracker.pendingCount,
            lastToggleAt = Store.lastToggleAt,
            lastEvalAt = now,
            nextEvalAt = now + delay,
            quietNow = false,
            connectedBluetoothNames = connectedBluetooth,
            bluetoothAvailable = bluetoothAvailable,
            lastError = lastError
        )
        RuntimeState.update(snap)
        return snap to delay
    }

    private fun performToggle(svc: IHotspotService, desiredOn: Boolean): Boolean {
        val ok = try {
            svc.setHotspot(desiredOn)
        } catch (_: Throwable) {
            false
        }
        if (ok) return true
        if (Store.accessibilityFallback && HotspotAccessibilityService.isEnabled(this)) {
            Store.addLog("W", "Shizuku 切换热点失败，尝试无障碍兜底")
            val clicked = HotspotAccessibilityService.toggle()
            if (clicked) {
                try {
                    Thread.sleep(1500)
                } catch (_: InterruptedException) {
                }
                val state = try {
                    svc.isHotspotOn()
                } catch (_: Throwable) {
                    null
                }
                if (state == desiredOn) return true
            }
        }
        return false
    }

    private fun logThrottled(key: String, level: String, message: String) {
        val now = System.currentTimeMillis()
        val last = lastLogAt[key] ?: 0L
        if (now - last >= 5 * 60_000L) {
            lastLogAt[key] = now
            Store.addLog(level, message)
        }
    }

    private fun updateNotification(snapshot: StateSnapshot) {
        val text = "${snapshot.hotspotOn}|${snapshot.connectedSsid}|${snapshot.winnerRuleName}|${snapshot.shizukuStatus}|${snapshot.quietNow}|${snapshot.nextEvalAt / 60000}"
        if (text == lastNotifText) return
        lastNotifText = text
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(Notifier.NOTIF_MONITOR, Notifier.buildMonitorNotification(this, snapshot))
        } catch (_: Throwable) {
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (Store.monitorEnabled) WatchdogReceiver.schedule(this)
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        running = false
        stopLoop()
        unregisterWakeReceiver()
        worker.shutdownNow()
        if (Store.monitorEnabled) WatchdogReceiver.schedule(this)
        RuntimeState.update(RuntimeState.snapshot.copy(serviceRunning = false))
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Throwable) {
        }
        super.onDestroy()
    }
}
