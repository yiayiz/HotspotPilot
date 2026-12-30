package com.fang.hotspotpilot.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class Action(val label: String) {
    HOTSPOT_ON("打开热点"),
    HOTSPOT_OFF("关闭热点");

    companion object {
        fun fromName(name: String?): Action = entries.firstOrNull { it.name == name } ?: HOTSPOT_ON
    }
}

enum class DayType(val label: String) {
    EVERYDAY("每天"),
    WORKDAY("工作日"),
    HOLIDAY("节假日/休息日"),
    WEEKEND("周末"),
    CUSTOM_WEEKDAYS("自定义星期"),
    CUSTOM_DATES("自定义日期");

    companion object {
        fun fromName(name: String?): DayType = entries.firstOrNull { it.name == name } ?: EVERYDAY
    }
}

sealed class Condition {
    abstract fun summary(): String
    abstract fun toJson(): JSONObject

    data class WifiConnected(val ssid: String) : Condition() {
        override fun summary(): String = "已连接 WiFi：$ssid"
        override fun toJson(): JSONObject = JSONObject()
            .put("type", "wifi_connected")
            .put("ssid", ssid)
    }

    data class WifiNearby(val ssids: List<String>, val minRssi: Int = -100) : Condition() {
        override fun summary(): String {
            val names = ssids.joinToString(" / ")
            return if (minRssi > -100) "附近有 WiFi：$names（信号 ≥ $minRssi dBm）" else "附近有 WiFi：$names"
        }

        override fun toJson(): JSONObject = JSONObject()
            .put("type", "wifi_nearby")
            .put("ssids", JSONArray(ssids))
            .put("minRssi", minRssi)
    }

    data class Geofence(val geofenceIds: List<String>, val inside: Boolean = true) : Condition() {
        override fun summary(): String = (if (inside) "位于围栏内" else "位于围栏外") + "（${geofenceIds.size} 个围栏）"
        override fun toJson(): JSONObject = JSONObject()
            .put("type", "geofence")
            .put("ids", JSONArray(geofenceIds))
            .put("inside", inside)
    }

    data class BluetoothDevice(val name: String, val connected: Boolean = true) : Condition() {
        override fun summary(): String = (if (connected) "蓝牙已连接：" else "蓝牙未连接：") + name
        override fun toJson(): JSONObject = JSONObject()
            .put("type", "bluetooth")
            .put("name", name)
            .put("connected", connected)
    }

    data class TimeWindow(
        val dayType: DayType,
        val weekdays: Set<Int> = emptySet(),
        val dates: List<String> = emptyList(),
        val startMinute: Int = 0,
        val endMinute: Int = 1440
    ) : Condition() {
        override fun summary(): String {
            val day = when (dayType) {
                DayType.CUSTOM_WEEKDAYS -> "每周" + weekdays.sorted().joinToString("、") { weekdayLabel(it) }
                DayType.CUSTOM_DATES -> "日期 " + dates.joinToString("、")
                else -> dayType.label
            }
            val time = if (startMinute == 0 && endMinute == 1440) "全天" else "${fmt(startMinute)}–${fmt(endMinute)}"
            return "$day $time"
        }

        override fun toJson(): JSONObject = JSONObject()
            .put("type", "time")
            .put("dayType", dayType.name)
            .put("weekdays", JSONArray(weekdays.sorted()))
            .put("dates", JSONArray(dates))
            .put("start", startMinute)
            .put("end", endMinute)

        companion object {
            fun fmt(minute: Int): String {
                val m = minute.coerceIn(0, 1440)
                if (m == 1440) return "24:00"
                return "%02d:%02d".format(m / 60, m % 60)
            }

            fun weekdayLabel(v: Int): String = when (v) {
                1 -> "周一"
                2 -> "周二"
                3 -> "周三"
                4 -> "周四"
                5 -> "周五"
                6 -> "周六"
                7 -> "周日"
                else -> "?"
            }
        }
    }

    companion object {
        fun fromJson(o: JSONObject): Condition? = when (o.optString("type")) {
            "wifi_connected" -> WifiConnected(o.optString("ssid"))
            "wifi_nearby" -> WifiNearby(
                ssids = o.optJSONArray("ssids").toStringList(),
                minRssi = o.optInt("minRssi", -100)
            )
            "geofence" -> Geofence(
                geofenceIds = o.optJSONArray("ids").toStringList(),
                inside = o.optBoolean("inside", true)
            )
            "bluetooth" -> BluetoothDevice(
                name = o.optString("name"),
                connected = o.optBoolean("connected", true)
            )
            "time" -> TimeWindow(
                dayType = DayType.fromName(o.optString("dayType")),
                weekdays = o.optJSONArray("weekdays").toIntSet(),
                dates = o.optJSONArray("dates").toStringList(),
                startMinute = o.optInt("start", 0),
                endMinute = o.optInt("end", 1440)
            )
            else -> null
        }
    }
}

data class Rule(
    val id: String = UUID.randomUUID().toString(),
    var name: String = "",
    var enabled: Boolean = true,
    var priority: Int = 0,
    var conditions: List<Condition> = emptyList(),
    var action: Action = Action.HOTSPOT_ON,
    val createdAt: Long = System.currentTimeMillis(),
    var intervalMinutes: Int = 0
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("enabled", enabled)
        .put("priority", priority)
        .put("conditions", JSONArray().also { arr -> conditions.forEach { arr.put(it.toJson()) } })
        .put("action", action.name)
        .put("createdAt", createdAt)
        .put("intervalMinutes", intervalMinutes)

    companion object {
        fun fromJson(o: JSONObject): Rule = Rule(
            id = o.optString("id").ifEmpty { UUID.randomUUID().toString() },
            name = o.optString("name"),
            enabled = o.optBoolean("enabled", true),
            priority = o.optInt("priority", 0),
            conditions = o.optJSONArray("conditions").toObjectList().mapNotNull { Condition.fromJson(it) },
            action = Action.fromName(o.optString("action")),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            intervalMinutes = o.optInt("intervalMinutes", 0)
        )
    }
}

data class Geofence(
    val id: String = UUID.randomUUID().toString(),
    var name: String = "",
    var lat: Double = 0.0,
    var lng: Double = 0.0,
    var radiusKm: Double = 1.0
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("lat", lat)
        .put("lng", lng)
        .put("radiusKm", radiusKm)

    companion object {
        fun fromJson(o: JSONObject): Geofence = Geofence(
            id = o.optString("id").ifEmpty { UUID.randomUUID().toString() },
            name = o.optString("name"),
            lat = o.optDouble("lat", 0.0),
            lng = o.optDouble("lng", 0.0),
            radiusKm = o.optDouble("radiusKm", 1.0)
        )
    }
}

data class LogEntry(val time: Long, val level: String, val message: String) {
    fun toJson(): JSONObject = JSONObject().put("t", time).put("l", level).put("m", message)

    companion object {
        fun fromJson(o: JSONObject): LogEntry = LogEntry(
            time = o.optLong("t"),
            level = o.optString("l", "I"),
            message = o.optString("m")
        )
    }
}

data class LatLng(val lat: Double, val lng: Double)

internal fun JSONArray?.toStringList(): List<String> {
    if (this == null) return emptyList()
    val out = ArrayList<String>(length())
    for (i in 0 until length()) out.add(optString(i))
    return out
}

internal fun JSONArray?.toIntSet(): Set<Int> {
    if (this == null) return emptySet()
    val out = HashSet<Int>()
    for (i in 0 until length()) out.add(optInt(i))
    return out
}

internal fun JSONArray?.toObjectList(): List<JSONObject> {
    if (this == null) return emptyList()
    val out = ArrayList<JSONObject>(length())
    for (i in 0 until length()) optJSONObject(i)?.let { out.add(it) }
    return out
}
