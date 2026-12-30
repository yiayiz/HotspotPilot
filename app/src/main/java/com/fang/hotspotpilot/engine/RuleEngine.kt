package com.fang.hotspotpilot.engine

import com.fang.hotspotpilot.data.Condition
import com.fang.hotspotpilot.data.DayType
import com.fang.hotspotpilot.data.Geo
import com.fang.hotspotpilot.data.Geofence
import com.fang.hotspotpilot.data.HolidayCalendar
import com.fang.hotspotpilot.data.LatLng
import com.fang.hotspotpilot.data.Rule
import java.time.LocalDate
import java.time.LocalDateTime

data class EvalContext(
    val wifiEnabled: Boolean,
    val connectedSsid: String?,
    val nearbySsids: Map<String, Int>,
    val location: LatLng?,
    val now: LocalDateTime,
    val calendar: HolidayCalendar,
    val geofences: List<Geofence>,
    val bluetoothAvailable: Boolean = false,
    val connectedBluetoothNames: Set<String> = emptySet()
)

object RuleEngine {
    fun conditionMatches(condition: Condition, ctx: EvalContext): Boolean = when (condition) {
        is Condition.WifiConnected ->
            ctx.wifiEnabled && ctx.connectedSsid != null && ctx.connectedSsid == condition.ssid

        is Condition.WifiNearby -> {
            if (!ctx.wifiEnabled || condition.ssids.isEmpty()) {
                false
            } else {
                condition.ssids.any { ssid ->
                    val rssi = ctx.nearbySsids[ssid] ?: if (ctx.connectedSsid == ssid) -40 else null
                    rssi != null && rssi >= condition.minRssi
                }
            }
        }

        is Condition.BluetoothDevice -> {
            if (!ctx.bluetoothAvailable) {
                false
            } else {
                val connected = condition.name in ctx.connectedBluetoothNames
                if (condition.connected) connected else !connected
            }
        }

        is Condition.Geofence -> {
            val loc = ctx.location
            val existing = condition.geofenceIds.mapNotNull { id -> ctx.geofences.firstOrNull { it.id == id } }
            if (loc == null || existing.isEmpty()) {
                false
            } else {
                val insideAny = existing.any { g -> Geo.distanceKm(loc.lat, loc.lng, g.lat, g.lng) <= g.radiusKm }
                if (condition.inside) insideAny else !insideAny
            }
        }

        is Condition.TimeWindow -> timeWindowMatches(condition, ctx.now, ctx.calendar)
    }

    fun timeWindowMatches(condition: Condition.TimeWindow, now: LocalDateTime, calendar: HolidayCalendar): Boolean {
        val minute = now.hour * 60 + now.minute
        val start = condition.startMinute.coerceIn(0, 1440)
        val end = condition.endMinute.coerceIn(0, 1440)
        val date: LocalDate
        val inTime: Boolean
        when {
            start == end -> {
                date = now.toLocalDate()
                inTime = true
            }
            start < end -> {
                date = now.toLocalDate()
                inTime = minute >= start && minute < end
            }
            else -> {
                if (minute >= start) {
                    date = now.toLocalDate()
                    inTime = true
                } else if (minute < end) {
                    date = now.toLocalDate().minusDays(1)
                    inTime = true
                } else {
                    date = now.toLocalDate()
                    inTime = false
                }
            }
        }
        if (!inTime) return false
        return dayTypeMatches(condition, date, calendar)
    }

    fun dayTypeMatches(condition: Condition.TimeWindow, date: LocalDate, calendar: HolidayCalendar): Boolean =
        when (condition.dayType) {
            DayType.EVERYDAY -> true
            DayType.WORKDAY -> calendar.isWorkday(date)
            DayType.HOLIDAY -> calendar.isHoliday(date)
            DayType.WEEKEND -> calendar.isWeekend(date)
            DayType.CUSTOM_WEEKDAYS -> date.dayOfWeek.value in condition.weekdays
            DayType.CUSTOM_DATES -> condition.dates.any { it.trim() == date.toString() }
        }

    fun ruleMatches(rule: Rule, ctx: EvalContext): Boolean {
        if (!rule.enabled || rule.conditions.isEmpty()) return false
        return rule.conditions.all { conditionMatches(it, ctx) }
    }

    /**
     * Highest priority among matching enabled rules. Ties keep list order (first wins).
     * Rules with no conditions never match.
     */
    fun findWinner(rules: List<Rule>, ctx: EvalContext): Rule? {
        var best: Rule? = null
        for (rule in rules) {
            if (!ruleMatches(rule, ctx)) continue
            if (best == null || rule.priority > best.priority) best = rule
        }
        return best
    }
}
