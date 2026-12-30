package com.fang.hotspotpilot

import com.fang.hotspotpilot.data.Action
import com.fang.hotspotpilot.data.Condition
import com.fang.hotspotpilot.data.CoordTransform
import com.fang.hotspotpilot.data.DayType
import com.fang.hotspotpilot.data.Geo
import com.fang.hotspotpilot.data.Geofence
import com.fang.hotspotpilot.data.HolidayCalendar
import com.fang.hotspotpilot.data.LatLng
import com.fang.hotspotpilot.data.Rule
import com.fang.hotspotpilot.engine.EvalContext
import com.fang.hotspotpilot.engine.RuleEngine
import com.fang.hotspotpilot.engine.WifiParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RuleEngineTest {
    private val calendar = HolidayCalendar(
        holidays = setOf(LocalDate.of(2027, 2, 5), LocalDate.of(2027, 2, 6), LocalDate.of(2027, 10, 1)),
        workdays = setOf(LocalDate.of(2027, 1, 31), LocalDate.of(2027, 2, 14))
    )
    private val home = Geofence(id = "home", name = "家", lat = 31.8206, lng = 117.2272, radiusKm = 1.0)
    private val office = Geofence(id = "office", name = "公司", lat = 31.9000, lng = 117.3000, radiusKm = 0.5)

    private fun ctx(
        wifiEnabled: Boolean = true,
        connectedSsid: String? = null,
        nearby: Map<String, Int> = emptyMap(),
        location: LatLng? = null,
        now: LocalDateTime = LocalDateTime.of(2027, 3, 10, 12, 0),
        geofences: List<Geofence> = listOf(home, office)
    ) = EvalContext(wifiEnabled, connectedSsid, nearby, location, now, calendar, geofences)

    @Test
    fun wifiConnectedMatchesOnlyWhenWifiEnabled() {
        val c = Condition.WifiConnected("MyHome")
        assertTrue(RuleEngine.conditionMatches(c, ctx(connectedSsid = "MyHome")))
        assertFalse(RuleEngine.conditionMatches(c, ctx(connectedSsid = "Other")))
        assertFalse(RuleEngine.conditionMatches(c, ctx(connectedSsid = null)))
        assertFalse(RuleEngine.conditionMatches(c, ctx(wifiEnabled = false, connectedSsid = "MyHome")))
    }

    @Test
    fun wifiNearbyRespectsRssiAndWifiOff() {
        val c = Condition.WifiNearby(listOf("OfficeAP", "Cafe"), minRssi = -80)
        assertTrue(RuleEngine.conditionMatches(c, ctx(nearby = mapOf("OfficeAP" to -70))))
        assertTrue(RuleEngine.conditionMatches(c, ctx(nearby = mapOf("Cafe" to -80))))
        assertFalse(RuleEngine.conditionMatches(c, ctx(nearby = mapOf("OfficeAP" to -81))))
        assertFalse(RuleEngine.conditionMatches(c, ctx(nearby = mapOf("Other" to -40))))
        assertFalse(RuleEngine.conditionMatches(c, ctx(wifiEnabled = false, nearby = mapOf("OfficeAP" to -40))))
        assertFalse(RuleEngine.conditionMatches(Condition.WifiNearby(emptyList()), ctx(nearby = mapOf("A" to -40))))
    }

    @Test
    fun wifiNearbyTreatsConnectedSsidAsPresent() {
        val c = Condition.WifiNearby(listOf("MyHome"), minRssi = -80)
        assertTrue(RuleEngine.conditionMatches(c, ctx(connectedSsid = "MyHome")))
    }

    @Test
    fun bluetoothConditionConnectedAndDisconnected() {
        val connected = Condition.BluetoothDevice("SS.6", connected = true)
        val disconnected = Condition.BluetoothDevice("SS.6", connected = false)
        val withBt = ctx().copy(bluetoothAvailable = true, connectedBluetoothNames = setOf("SS.6"))
        val withoutBt = ctx().copy(bluetoothAvailable = true, connectedBluetoothNames = emptySet())
        val unavailable = ctx().copy(bluetoothAvailable = false)
        assertTrue(RuleEngine.conditionMatches(connected, withBt))
        assertFalse(RuleEngine.conditionMatches(connected, withoutBt))
        assertFalse(RuleEngine.conditionMatches(connected, unavailable))
        assertFalse(RuleEngine.conditionMatches(disconnected, withBt))
        assertTrue(RuleEngine.conditionMatches(disconnected, withoutBt))
        assertFalse(RuleEngine.conditionMatches(disconnected, unavailable))
    }

    @Test
    fun geofenceInsideOutsideAndNoLocation() {
        val inside = Condition.Geofence(listOf("home"), inside = true)
        val outside = Condition.Geofence(listOf("home", "office"), inside = false)
        val atHome = LatLng(31.8206, 117.2272)
        val farAway = LatLng(31.5000, 117.0000)
        assertTrue(RuleEngine.conditionMatches(inside, ctx(location = atHome)))
        assertFalse(RuleEngine.conditionMatches(inside, ctx(location = farAway)))
        assertFalse(RuleEngine.conditionMatches(inside, ctx(location = null)))
        assertTrue(RuleEngine.conditionMatches(outside, ctx(location = farAway)))
        assertFalse(RuleEngine.conditionMatches(outside, ctx(location = atHome)))
        assertFalse(RuleEngine.conditionMatches(outside, ctx(location = null)))
        assertFalse(RuleEngine.conditionMatches(Condition.Geofence(listOf("missing"), inside = false), ctx(location = farAway)))
    }

    @Test
    fun timeWindowSameDayAndBoundaries() {
        val c = Condition.TimeWindow(DayType.EVERYDAY, startMinute = 9 * 60, endMinute = 18 * 60)
        assertFalse(RuleEngine.conditionMatches(c, ctx(now = LocalDateTime.of(2027, 3, 10, 8, 59))))
        assertTrue(RuleEngine.conditionMatches(c, ctx(now = LocalDateTime.of(2027, 3, 10, 9, 0))))
        assertTrue(RuleEngine.conditionMatches(c, ctx(now = LocalDateTime.of(2027, 3, 10, 17, 59))))
        assertFalse(RuleEngine.conditionMatches(c, ctx(now = LocalDateTime.of(2027, 3, 10, 18, 0))))
        val fullDay = Condition.TimeWindow(DayType.EVERYDAY, startMinute = 0, endMinute = 1440)
        assertTrue(RuleEngine.conditionMatches(fullDay, ctx(now = LocalDateTime.of(2027, 3, 10, 0, 0))))
        assertTrue(RuleEngine.conditionMatches(fullDay, ctx(now = LocalDateTime.of(2027, 3, 10, 23, 59))))
    }

    @Test
    fun timeWindowCrossMidnightUsesStartDay() {
        val c = Condition.TimeWindow(DayType.WORKDAY, startMinute = 22 * 60, endMinute = 6 * 60)
        // 2027-03-10 is Wednesday (workday), 2027-03-13 is Saturday
        assertTrue(RuleEngine.conditionMatches(c, ctx(now = LocalDateTime.of(2027, 3, 10, 23, 0))))
        assertTrue(RuleEngine.conditionMatches(c, ctx(now = LocalDateTime.of(2027, 3, 11, 5, 59))))
        assertFalse(RuleEngine.conditionMatches(c, ctx(now = LocalDateTime.of(2027, 3, 11, 6, 0))))
        assertFalse(RuleEngine.conditionMatches(c, ctx(now = LocalDateTime.of(2027, 3, 10, 12, 0))))
        // Saturday 23:00 is not a workday start
        assertFalse(RuleEngine.conditionMatches(c, ctx(now = LocalDateTime.of(2027, 3, 13, 23, 0))))
        // Friday 23:00 starts a workday window, so Saturday 02:00 still matches
        assertTrue(RuleEngine.conditionMatches(c, ctx(now = LocalDateTime.of(2027, 3, 13, 2, 0))))
    }

    @Test
    fun timeWindowDayTypes() {
        val workday = Condition.TimeWindow(DayType.WORKDAY, startMinute = 0, endMinute = 1440)
        val holiday = Condition.TimeWindow(DayType.HOLIDAY, startMinute = 0, endMinute = 1440)
        val weekend = Condition.TimeWindow(DayType.WEEKEND, startMinute = 0, endMinute = 1440)
        val customWeekdays = Condition.TimeWindow(DayType.CUSTOM_WEEKDAYS, weekdays = setOf(1, 3, 5), startMinute = 0, endMinute = 1440)
        val customDates = Condition.TimeWindow(DayType.CUSTOM_DATES, dates = listOf("2027-03-10"), startMinute = 0, endMinute = 1440)

        // 2027-03-10 Wednesday
        assertTrue(RuleEngine.conditionMatches(workday, ctx(now = LocalDateTime.of(2027, 3, 10, 10, 0))))
        assertFalse(RuleEngine.conditionMatches(holiday, ctx(now = LocalDateTime.of(2027, 3, 10, 10, 0))))
        assertTrue(RuleEngine.conditionMatches(customWeekdays, ctx(now = LocalDateTime.of(2027, 3, 10, 10, 0))))
        assertTrue(RuleEngine.conditionMatches(customDates, ctx(now = LocalDateTime.of(2027, 3, 10, 10, 0))))
        assertFalse(RuleEngine.conditionMatches(customDates, ctx(now = LocalDateTime.of(2027, 3, 11, 10, 0))))

        // 2027-01-31 Sunday but makeup workday
        assertTrue(RuleEngine.conditionMatches(workday, ctx(now = LocalDateTime.of(2027, 1, 31, 10, 0))))
        assertFalse(RuleEngine.conditionMatches(holiday, ctx(now = LocalDateTime.of(2027, 1, 31, 10, 0))))
        assertTrue(RuleEngine.conditionMatches(weekend, ctx(now = LocalDateTime.of(2027, 1, 31, 10, 0))))

        // 2027-02-05 Friday but statutory holiday
        assertFalse(RuleEngine.conditionMatches(workday, ctx(now = LocalDateTime.of(2027, 2, 5, 10, 0))))
        assertTrue(RuleEngine.conditionMatches(holiday, ctx(now = LocalDateTime.of(2027, 2, 5, 10, 0))))

        // 2027-03-13 Saturday
        assertFalse(RuleEngine.conditionMatches(workday, ctx(now = LocalDateTime.of(2027, 3, 13, 10, 0))))
        assertTrue(RuleEngine.conditionMatches(holiday, ctx(now = LocalDateTime.of(2027, 3, 13, 10, 0))))
        assertTrue(RuleEngine.conditionMatches(weekend, ctx(now = LocalDateTime.of(2027, 3, 13, 10, 0))))
    }

    @Test
    fun priorityHigherWinsAndTieKeepsListOrder() {
        val low = Rule(id = "low", name = "低", priority = 1, conditions = listOf(Condition.WifiConnected("A")), action = Action.HOTSPOT_ON)
        val high = Rule(id = "high", name = "高", priority = 5, conditions = listOf(Condition.WifiConnected("A")), action = Action.HOTSPOT_OFF)
        val tie1 = Rule(id = "tie1", name = "先", priority = 5, conditions = listOf(Condition.WifiConnected("A")), action = Action.HOTSPOT_ON)
        val tie2 = Rule(id = "tie2", name = "后", priority = 5, conditions = listOf(Condition.WifiConnected("A")), action = Action.HOTSPOT_OFF)
        val c = ctx(connectedSsid = "A")
        assertEquals("high", RuleEngine.findWinner(listOf(low, high), c)?.id)
        assertEquals("tie1", RuleEngine.findWinner(listOf(low, tie1, tie2), c)?.id)
        assertEquals("tie2", RuleEngine.findWinner(listOf(low, tie2, tie1), c)?.id)
    }

    @Test
    fun disabledAndEmptyRulesNeverMatch() {
        val disabled = Rule(id = "d", name = "停用", enabled = false, priority = 9, conditions = listOf(Condition.WifiConnected("A")))
        val empty = Rule(id = "e", name = "空", priority = 9, conditions = emptyList())
        val ok = Rule(id = "ok", name = "正常", priority = 1, conditions = listOf(Condition.WifiConnected("A")))
        val c = ctx(connectedSsid = "A")
        assertEquals("ok", RuleEngine.findWinner(listOf(disabled, empty, ok), c)?.id)
        assertNull(RuleEngine.findWinner(listOf(disabled, empty), c))
    }

    @Test
    fun andConditionsRequireAll() {
        val rule = Rule(
            id = "r",
            name = "在家且晚上",
            priority = 1,
            conditions = listOf(
                Condition.WifiConnected("MyHome"),
                Condition.TimeWindow(DayType.EVERYDAY, startMinute = 18 * 60, endMinute = 23 * 60)
            )
        )
        assertTrue(RuleEngine.ruleMatches(rule, ctx(connectedSsid = "MyHome", now = LocalDateTime.of(2027, 3, 10, 19, 0))))
        assertFalse(RuleEngine.ruleMatches(rule, ctx(connectedSsid = "MyHome", now = LocalDateTime.of(2027, 3, 10, 12, 0))))
        assertFalse(RuleEngine.ruleMatches(rule, ctx(connectedSsid = "Other", now = LocalDateTime.of(2027, 3, 10, 19, 0))))
    }

    @Test
    fun holidayCalendar2027Official() {
        val (holidays, workdays) = HolidayCalendar.loadBaseFromJson(
            """
            {"2027":{"holidays":["2027-01-01","2027-02-05","2027-02-06"],"workdays":["2027-01-31","2027-02-14"]}}
            """.trimIndent()
        )
        val cal = HolidayCalendar(holidays, workdays)
        assertTrue(cal.isHoliday(LocalDate.of(2027, 2, 5)))
        assertTrue(cal.isWorkday(LocalDate.of(2027, 1, 31)))
        assertTrue(cal.isWorkday(LocalDate.of(2027, 2, 14)))
        assertFalse(cal.isWorkday(LocalDate.of(2027, 2, 6)))
        assertTrue(cal.isWorkday(LocalDate.of(2027, 3, 10)))
        assertFalse(cal.isWorkday(LocalDate.of(2027, 3, 13)))
    }

    @Test
    fun geoDistanceAndCircle() {
        val d = Geo.distanceKm(31.8206, 117.2272, 31.8206, 117.2272)
        assertEquals(0.0, d, 1e-6)
        val oneDegree = Geo.distanceKm(0.0, 0.0, 1.0, 0.0)
        assertEquals(111.19, oneDegree, 0.5)
        val pts = Geo.circlePoints(31.8206, 117.2272, 1.0, 36)
        assertEquals(36, pts.size)
        for (p in pts) {
            assertEquals(1.0, Geo.distanceKm(31.8206, 117.2272, p.lat, p.lng), 0.02)
        }
    }

    @Test
    fun coordTransformRoundTrip() {
        val gcj = CoordTransform.wgs84ToGcj02(31.8206, 117.2272)
        // Hefei should shift noticeably (hundreds of meters)
        assertTrue(Geo.distanceKm(31.8206, 117.2272, gcj.lat, gcj.lng) > 0.1)
        val back = CoordTransform.gcj02ToWgs84(gcj.lat, gcj.lng)
        assertEquals(31.8206, back.lat, 1e-5)
        assertEquals(117.2272, back.lng, 1e-5)
        val outside = CoordTransform.wgs84ToGcj02(48.8566, 2.3522)
        assertEquals(48.8566, outside.lat, 1e-9)
        assertEquals(2.3522, outside.lng, 1e-9)
    }

    @Test
    fun wifiParserStatusAndScan() {
        val status = WifiParser.parseWifiStatus(
            """
            Wifi is enabled
            Wifi scanning is enabled
            Wifi is connected to "MyHome"
            WifiInfo: SSID: "MyHome", BSSID: aa:bb:cc:dd:ee:ff, MAC: 11:22:33:44:55:66, Supplicant state: COMPLETED, RSSI: -55, Link speed: 433Mbps, Frequency: 5180MHz
            """.trimIndent()
        )
        assertTrue(status.wifiEnabled)
        assertEquals("MyHome", status.connectedSsid)
        assertEquals(-55, status.rssi)

        val disabled = WifiParser.parseWifiStatus("Wifi is disabled\nWifi scanning is disabled")
        assertFalse(disabled.wifiEnabled)
        assertNull(disabled.connectedSsid)

        val disconnected = WifiParser.parseWifiStatus("Wifi is enabled\nWifi is not connected to any network")
        assertTrue(disconnected.wifiEnabled)
        assertNull(disconnected.connectedSsid)

        val scan = WifiParser.parseScanResults(
            """
            BSSID               Frequency      RSSI           Age(sec)     SSID
            aa:bb:cc:dd:ee:01     2412          -70              1.234      Cafe Free
            aa:bb:cc:dd:ee:02     5180          -45              0.500      OfficeAP
            aa:bb:cc:dd:ee:03     5180          -52              0.700      OfficeAP
            aa:bb:cc:dd:ee:04     2412          -80              2.000      <unknown ssid>
            """.trimIndent()
        )
        assertEquals(2, scan.size)
        assertEquals("OfficeAP", scan[0].ssid)
        assertEquals(-45, scan[0].rssi)
        assertEquals("Cafe Free", scan[1].ssid)
    }

    @Test
    fun ruleJsonRoundTrip() {
        val rule = Rule(
            id = "r1",
            name = "测试规则",
            enabled = true,
            priority = 7,
            conditions = listOf(
                Condition.WifiConnected("MyHome"),
                Condition.WifiNearby(listOf("A", "B"), -75),
                Condition.Geofence(listOf("g1", "g2"), inside = false),
                Condition.BluetoothDevice("SS.6", connected = true),
                Condition.TimeWindow(DayType.CUSTOM_WEEKDAYS, weekdays = setOf(1, 3, 5), startMinute = 22 * 60, endMinute = 6 * 60),
                Condition.TimeWindow(DayType.CUSTOM_DATES, dates = listOf("2027-01-01"), startMinute = 0, endMinute = 1440)
            ),
            action = Action.HOTSPOT_OFF,
            intervalMinutes = 30
        )
        val restored = Rule.fromJson(rule.toJson())
        assertEquals(rule.id, restored.id)
        assertEquals(rule.name, restored.name)
        assertEquals(rule.priority, restored.priority)
        assertEquals(rule.action, restored.action)
        assertEquals(rule.conditions, restored.conditions)
        assertEquals(30, restored.intervalMinutes)
        assertNotNull(restored.conditions[4].summary())
        assertEquals("22:00–06:00", (restored.conditions[4] as Condition.TimeWindow).let {
            Condition.TimeWindow.fmt(it.startMinute) + "–" + Condition.TimeWindow.fmt(it.endMinute)
        })
        assertEquals("蓝牙已连接：SS.6", (restored.conditions[3] as Condition.BluetoothDevice).summary())
    }
}
