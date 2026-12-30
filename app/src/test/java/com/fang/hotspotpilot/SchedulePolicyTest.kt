package com.fang.hotspotpilot

import com.fang.hotspotpilot.engine.SchedulePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class SchedulePolicyTest {
    private val minute = 60_000L

    @Test
    fun quietWindowSameDayAndCrossMidnight() {
        val noon = LocalDateTime.of(2027, 3, 10, 12, 0)
        assertFalse(SchedulePolicy.isQuiet(noon, false, 0, 420))
        assertFalse(SchedulePolicy.isQuiet(noon, true, 0, 420))
        assertTrue(SchedulePolicy.isQuiet(LocalDateTime.of(2027, 3, 10, 0, 0), true, 0, 420))
        assertTrue(SchedulePolicy.isQuiet(LocalDateTime.of(2027, 3, 10, 6, 59), true, 0, 420))
        assertFalse(SchedulePolicy.isQuiet(LocalDateTime.of(2027, 3, 10, 7, 0), true, 0, 420))

        // cross-midnight 23:00 - 07:00
        assertTrue(SchedulePolicy.isQuiet(LocalDateTime.of(2027, 3, 10, 23, 30), true, 23 * 60, 7 * 60))
        assertTrue(SchedulePolicy.isQuiet(LocalDateTime.of(2027, 3, 10, 3, 0), true, 23 * 60, 7 * 60))
        assertFalse(SchedulePolicy.isQuiet(LocalDateTime.of(2027, 3, 10, 12, 0), true, 23 * 60, 7 * 60))

        // same-day window 12:00 - 14:00
        assertTrue(SchedulePolicy.isQuiet(LocalDateTime.of(2027, 3, 10, 12, 0), true, 12 * 60, 14 * 60))
        assertFalse(SchedulePolicy.isQuiet(LocalDateTime.of(2027, 3, 10, 14, 0), true, 12 * 60, 14 * 60))

        // disabled / empty
        assertFalse(SchedulePolicy.isQuiet(LocalDateTime.of(2027, 3, 10, 1, 0), true, 0, 0))
    }

    @Test
    fun nextDelayWithoutQuietUsesBase() {
        val now = LocalDateTime.of(2027, 3, 10, 12, 0)
        assertEquals(30 * minute, SchedulePolicy.nextDelayMs(now, 30 * minute, false, 0, 420))
    }

    @Test
    fun nextDelayDuringQuietWaitsUntilQuietEnd() {
        val now = LocalDateTime.of(2027, 3, 10, 1, 0)
        val delay = SchedulePolicy.nextDelayMs(now, 30 * minute, true, 0, 420)
        assertEquals(6 * 60 * minute + 500, delay)
    }

    @Test
    fun nextDelayClampsTargetInsideQuiet() {
        // 23:50 + 30min = 00:20, which falls into 00:00-07:00 -> next run at 07:00
        val now = LocalDateTime.of(2027, 3, 10, 23, 50)
        val delay = SchedulePolicy.nextDelayMs(now, 30 * minute, true, 0, 420)
        assertEquals((7 * 60 + 10) * minute + 500, delay)
    }

    @Test
    fun nextDelayCrossMidnightQuiet() {
        // 22:30 + 30min = 23:00 which is in 23:00-07:00 -> next run at 07:00 next day
        val now = LocalDateTime.of(2027, 3, 10, 22, 30)
        val delay = SchedulePolicy.nextDelayMs(now, 30 * minute, true, 23 * 60, 7 * 60)
        assertEquals((8 * 60 + 30) * minute + 500, delay)
        // 08:00 + 30min = 08:30, not in quiet -> base
        val morning = LocalDateTime.of(2027, 3, 10, 8, 0)
        assertEquals(30 * minute, SchedulePolicy.nextDelayMs(morning, 30 * minute, true, 23 * 60, 7 * 60))
    }

    @Test
    fun baseDelayUsesRuleIntervalWhenSet() {
        assertEquals(30 * minute, SchedulePolicy.baseDelayMs(30, 60_000L))
        assertEquals(60 * minute, SchedulePolicy.baseDelayMs(60, 60_000L))
        assertEquals(60_000L, SchedulePolicy.baseDelayMs(0, 60_000L))
        assertEquals(60_000L, SchedulePolicy.baseDelayMs(-5, 60_000L))
    }

    @Test
    fun expensiveIntervalUsesRuleIntervalWhenLongerThanDefault() {
        assertEquals(60_000L, SchedulePolicy.expensiveIntervalMs(0, 60_000L))
        assertEquals(60_000L, SchedulePolicy.expensiveIntervalMs(1, 60_000L))
        assertEquals(30 * minute, SchedulePolicy.expensiveIntervalMs(30, 60_000L))
        assertEquals(120_000L, SchedulePolicy.expensiveIntervalMs(1, 120_000L))
        assertEquals(300_000L, SchedulePolicy.expensiveIntervalMs(5, 300_000L))
        assertEquals(60 * minute, SchedulePolicy.expensiveIntervalMs(60, 120_000L))
    }
}
