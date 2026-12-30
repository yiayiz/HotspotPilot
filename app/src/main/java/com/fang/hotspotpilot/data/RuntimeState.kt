package com.fang.hotspotpilot.data

import java.util.concurrent.CopyOnWriteArrayList

data class StateSnapshot(
    val serviceRunning: Boolean = false,
    val shizukuStatus: String = "未连接",
    val hotspotOn: Boolean? = null,
    val wifiEnabled: Boolean = false,
    val connectedSsid: String? = null,
    val location: LatLng? = null,
    val locationTime: Long = 0L,
    val winnerRuleId: String? = null,
    val winnerRuleName: String? = null,
    val pendingRuleName: String? = null,
    val pendingCount: Int = 0,
    val lastToggleAt: Long = 0L,
    val lastEvalAt: Long = 0L,
    val nextEvalAt: Long = 0L,
    val quietNow: Boolean = false,
    val connectedBluetoothNames: Set<String> = emptySet(),
    val bluetoothAvailable: Boolean = false,
    val lastError: String? = null
)

object RuntimeState {
    @Volatile
    var snapshot: StateSnapshot = StateSnapshot()
        private set

    private val listeners = CopyOnWriteArrayList<(StateSnapshot) -> Unit>()

    fun update(snapshot: StateSnapshot) {
        this.snapshot = snapshot
        for (listener in listeners) {
            try {
                listener(snapshot)
            } catch (_: Throwable) {
            }
        }
    }

    fun addListener(listener: (StateSnapshot) -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: (StateSnapshot) -> Unit) {
        listeners.remove(listener)
    }
}
