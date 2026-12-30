package com.fang.hotspotpilot.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

object Store {
    private const val PREFS = "hotspotpilot"
    private const val KEY_RULES = "rules"
    private const val KEY_GEOFENCES = "geofences"
    private const val KEY_LOGS = "logs"
    private const val KEY_MONITOR_ENABLED = "monitor_enabled"
    private const val KEY_FREQUENCY_MODE = "frequency_mode"
    private const val KEY_MAP_PROVIDER = "map_provider"
    private const val KEY_ACCESSIBILITY_FALLBACK = "accessibility_fallback"
    private const val KEY_LAST_WINNER = "last_winner_id"
    private const val KEY_LAST_TOGGLE_AT = "last_toggle_at"
    private const val KEY_HOLIDAY_OVERRIDES = "holiday_overrides"
    private const val KEY_QUIET_ENABLED = "quiet_enabled"
    private const val KEY_QUIET_START = "quiet_start"
    private const val KEY_QUIET_END = "quiet_end"

    const val MAX_LOGS = 200
    const val FREQ_STANDARD = 0
    const val FREQ_POWER_SAVING = 1
    const val FREQ_ULTRA_POWER_SAVING = 2
    const val TOGGLE_COOLDOWN_SEC = 60
    const val MAP_GAODE = 0
    const val MAP_OSM = 1

    private lateinit var prefs: SharedPreferences
    private var appContext: Context? = null

    fun init(context: Context) {
        val app = context.applicationContext
        if (::prefs.isInitialized && appContext === app) return
        appContext = app
        prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    // ---------- Rules ----------

    @Synchronized
    fun rules(): List<Rule> {
        val raw = prefs.getString(KEY_RULES, null) ?: return emptyList()
        return try {
            JSONArray(raw).toObjectList().map { Rule.fromJson(it) }
        } catch (t: Throwable) {
            emptyList()
        }
    }

    @Synchronized
    fun saveRules(list: List<Rule>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_RULES, arr.toString()).apply()
    }

    @Synchronized
    fun saveRule(rule: Rule) {
        val list = rules().toMutableList()
        val idx = list.indexOfFirst { it.id == rule.id }
        if (idx >= 0) list[idx] = rule else list.add(rule)
        saveRules(list)
    }

    @Synchronized
    fun deleteRule(id: String) {
        saveRules(rules().filter { it.id != id })
    }

    fun rule(id: String?): Rule? = if (id == null) null else rules().firstOrNull { it.id == id }

    // ---------- Geofences ----------

    @Synchronized
    fun geofences(): List<Geofence> {
        val raw = prefs.getString(KEY_GEOFENCES, null) ?: return emptyList()
        return try {
            JSONArray(raw).toObjectList().map { Geofence.fromJson(it) }
        } catch (t: Throwable) {
            emptyList()
        }
    }

    @Synchronized
    fun saveGeofences(list: List<Geofence>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_GEOFENCES, arr.toString()).apply()
    }

    @Synchronized
    fun saveGeofence(geofence: Geofence) {
        val list = geofences().toMutableList()
        val idx = list.indexOfFirst { it.id == geofence.id }
        if (idx >= 0) list[idx] = geofence else list.add(geofence)
        saveGeofences(list)
    }

    @Synchronized
    fun deleteGeofence(id: String) {
        saveGeofences(geofences().filter { it.id != id })
        val updated = rules().map { rule ->
            val conditions = rule.conditions.mapNotNull { c ->
                if (c is Condition.Geofence) {
                    val ids = c.geofenceIds.filter { it != id }
                    if (ids.isEmpty()) null else c.copy(geofenceIds = ids)
                } else c
            }
            rule.copy(conditions = conditions)
        }
        saveRules(updated)
    }

    fun geofence(id: String?): Geofence? = if (id == null) null else geofences().firstOrNull { it.id == id }

    // ---------- Logs ----------

    @Synchronized
    fun logs(): List<LogEntry> {
        val raw = prefs.getString(KEY_LOGS, null) ?: return emptyList()
        return try {
            JSONArray(raw).toObjectList().map { LogEntry.fromJson(it) }
        } catch (t: Throwable) {
            emptyList()
        }
    }

    @Synchronized
    fun addLog(level: String, message: String) {
        val list = logs().toMutableList()
        list.add(0, LogEntry(System.currentTimeMillis(), level, message))
        while (list.size > MAX_LOGS) list.removeAt(list.size - 1)
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_LOGS, arr.toString()).apply()
    }

    @Synchronized
    fun clearLogs() {
        prefs.edit().remove(KEY_LOGS).apply()
    }

    // ---------- Settings ----------

    var monitorEnabled: Boolean
        get() = prefs.getBoolean(KEY_MONITOR_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_MONITOR_ENABLED, value).apply()

    var frequencyMode: Int
        get() = prefs.getInt(KEY_FREQUENCY_MODE, FREQ_STANDARD)
        set(value) = prefs.edit().putInt(KEY_FREQUENCY_MODE, value).apply()

    var mapProvider: Int
        get() = prefs.getInt(KEY_MAP_PROVIDER, MAP_GAODE)
        set(value) = prefs.edit().putInt(KEY_MAP_PROVIDER, value).apply()

    var accessibilityFallback: Boolean
        get() = prefs.getBoolean(KEY_ACCESSIBILITY_FALLBACK, false)
        set(value) = prefs.edit().putBoolean(KEY_ACCESSIBILITY_FALLBACK, value).apply()

    var lastWinnerId: String?
        get() = prefs.getString(KEY_LAST_WINNER, null)
        set(value) = prefs.edit().putString(KEY_LAST_WINNER, value).apply()

    var lastToggleAt: Long
        get() = prefs.getLong(KEY_LAST_TOGGLE_AT, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_TOGGLE_AT, value).apply()

    var quietEnabled: Boolean
        get() = prefs.getBoolean(KEY_QUIET_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_QUIET_ENABLED, value).apply()

    var quietStartMinute: Int
        get() = prefs.getInt(KEY_QUIET_START, 0).coerceIn(0, 1439)
        set(value) = prefs.edit().putInt(KEY_QUIET_START, value.coerceIn(0, 1439)).apply()

    var quietEndMinute: Int
        get() = prefs.getInt(KEY_QUIET_END, 7 * 60).coerceIn(0, 1440)
        set(value) = prefs.edit().putInt(KEY_QUIET_END, value.coerceIn(0, 1440)).apply()

    var holidayOverrides: Map<String, String>
        get() {
            val raw = prefs.getString(KEY_HOLIDAY_OVERRIDES, null) ?: return emptyMap()
            return try {
                val o = JSONObject(raw)
                val out = HashMap<String, String>()
                for (k in o.keys()) out[k] = o.optString(k)
                out
            } catch (t: Throwable) {
                emptyMap()
            }
        }
        set(value) {
            val o = JSONObject()
            value.forEach { (k, v) -> o.put(k, v) }
            prefs.edit().putString(KEY_HOLIDAY_OVERRIDES, o.toString()).apply()
        }

    fun evalIntervalMs(): Long = when (frequencyMode) {
        FREQ_POWER_SAVING -> 60_000L
        FREQ_ULTRA_POWER_SAVING -> 300_000L
        else -> 30_000L
    }

    fun scanIntervalMs(): Long = when (frequencyMode) {
        FREQ_POWER_SAVING -> 120_000L
        FREQ_ULTRA_POWER_SAVING -> 360_000L
        else -> 60_000L
    }

    fun locateIntervalMs(): Long = scanIntervalMs()
}
