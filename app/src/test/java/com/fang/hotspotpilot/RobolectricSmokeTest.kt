package com.fang.hotspotpilot

import android.content.Intent
import android.os.Looper
import android.view.View
import android.widget.EditText
import androidx.test.core.app.ApplicationProvider
import com.fang.hotspotpilot.data.Action
import com.fang.hotspotpilot.data.Condition
import com.fang.hotspotpilot.data.Geofence
import com.fang.hotspotpilot.data.HolidayCalendar
import com.fang.hotspotpilot.data.Rule
import com.fang.hotspotpilot.data.Store
import com.fang.hotspotpilot.ui.MainActivity
import com.fang.hotspotpilot.ui.RuleEditActivity
import com.google.android.material.bottomnavigation.BottomNavigationView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RobolectricSmokeTest {
    @Before
    fun setUp() {
        Store.init(ApplicationProvider.getApplicationContext())
        Store.saveRules(emptyList())
        Store.saveGeofences(emptyList())
        Store.clearLogs()
        Store.holidayOverrides = emptyMap()
    }

    @Test
    fun mainActivityLaunchesAndTabsSwitch() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        shadowOf(Looper.getMainLooper()).idle()
        val nav = activity.findViewById<BottomNavigationView>(R.id.bottomNav)
        assertNotNull(nav)
        assertNotNull(activity.findViewById<View>(R.id.container))
        for (id in listOf(R.id.nav_status, R.id.nav_settings, R.id.nav_geofences, R.id.nav_logs, R.id.nav_rules)) {
            nav.selectedItemId = id
            shadowOf(Looper.getMainLooper()).idle()
        }
        controller.pause().stop().destroy()
    }

    @Test
    fun ruleEditActivitySavesExistingRule() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val rule = Rule(
            id = "r1",
            name = "在家开热点",
            priority = 10,
            conditions = listOf(Condition.WifiConnected("MyHome")),
            action = Action.HOTSPOT_ON
        )
        Store.saveRules(listOf(rule))
        val intent = Intent(app, RuleEditActivity::class.java).putExtra(RuleEditActivity.EXTRA_RULE_ID, "r1")
        val controller = Robolectric.buildActivity(RuleEditActivity::class.java, intent).setup()
        val activity = controller.get()
        activity.findViewById<EditText>(R.id.etName).setText("在家开热点2")
        activity.findViewById<View>(R.id.btnSave).performClick()
        val saved = Store.rule("r1")
        assertEquals("在家开热点2", saved?.name)
        assertEquals(10, saved?.priority)
        assertEquals(1, saved?.conditions?.size)
        assertTrue(activity.isFinishing)
        controller.pause().stop().destroy()
    }

    @Test
    fun ruleEditActivityRejectsEmptyName() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val intent = Intent(app, RuleEditActivity::class.java)
        val controller = Robolectric.buildActivity(RuleEditActivity::class.java, intent).setup()
        val activity = controller.get()
        activity.findViewById<View>(R.id.btnSave).performClick()
        assertTrue(Store.rules().isEmpty())
        assertTrue(!activity.isFinishing)
        controller.pause().stop().destroy()
    }

    @Test
    fun storeRoundTripAndLogCap() {
        Store.saveRule(Rule(id = "a", name = "A", priority = 1, conditions = listOf(Condition.WifiConnected("X"))))
        assertEquals(1, Store.rules().size)
        Store.saveRule(Rule(id = "a", name = "A2", priority = 2, conditions = listOf(Condition.WifiConnected("X"))))
        assertEquals("A2", Store.rule("a")?.name)
        Store.deleteRule("a")
        assertTrue(Store.rules().isEmpty())

        repeat(250) { Store.addLog("I", "log $it") }
        assertEquals(Store.MAX_LOGS, Store.logs().size)
        assertEquals("log 249", Store.logs().first().message)
        Store.clearLogs()
        assertTrue(Store.logs().isEmpty())

        Store.saveGeofence(Geofence(id = "g", name = "家", lat = 31.8, lng = 117.2, radiusKm = 1.0))
        Store.saveRule(Rule(id = "b", name = "B", conditions = listOf(Condition.Geofence(listOf("g"), true))))
        Store.deleteGeofence("g")
        assertTrue(Store.geofences().isEmpty())
        assertTrue(Store.rule("b")!!.conditions.isEmpty())
        assertNull(Store.rule("missing"))
    }

    @Test
    fun bundledHolidayAssets() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val (holidays, workdays) = HolidayCalendar.loadBase(ctx)
        assertTrue(holidays.contains(LocalDate.of(2026, 2, 23)))
        assertTrue(workdays.contains(LocalDate.of(2026, 1, 4)))
        assertTrue(holidays.contains(LocalDate.of(2027, 2, 5)))
        assertTrue(holidays.contains(LocalDate.of(2027, 2, 13)))
        assertTrue(holidays.contains(LocalDate.of(2027, 10, 7)))
        assertTrue(workdays.contains(LocalDate.of(2027, 1, 31)))
        assertTrue(workdays.contains(LocalDate.of(2027, 10, 9)))
        assertTrue(holidays.contains(LocalDate.of(2028, 1, 26)))
        assertTrue(holidays.contains(LocalDate.of(2028, 10, 3)))
        val cal = HolidayCalendar.load(ctx)
        assertFalse(cal.isWorkday(LocalDate.of(2027, 2, 5)))
        assertTrue(cal.isWorkday(LocalDate.of(2027, 2, 14)))
        assertTrue(cal.isWorkday(LocalDate.of(2027, 3, 10)))
        assertFalse(cal.isWorkday(LocalDate.of(2027, 3, 13)))
    }

    @Test
    fun settingsPersist() {
        Store.frequencyMode = Store.FREQ_POWER_SAVING
        Store.mapProvider = Store.MAP_OSM
        Store.accessibilityFallback = true
        assertEquals(60_000L, Store.evalIntervalMs())
        assertEquals(120_000L, Store.scanIntervalMs())
        assertEquals(120_000L, Store.locateIntervalMs())
        assertEquals(Store.MAP_OSM, Store.mapProvider)
        assertTrue(Store.accessibilityFallback)
        Store.frequencyMode = Store.FREQ_ULTRA_POWER_SAVING
        assertEquals(300_000L, Store.evalIntervalMs())
        assertEquals(360_000L, Store.scanIntervalMs())
        assertEquals(360_000L, Store.locateIntervalMs())
        Store.frequencyMode = Store.FREQ_STANDARD
        assertEquals(30_000L, Store.evalIntervalMs())
        assertEquals(60_000L, Store.scanIntervalMs())
        assertEquals(60_000L, Store.locateIntervalMs())
    }
}
