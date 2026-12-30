package com.fang.hotspotpilot.engine

import java.time.Duration
import java.time.LocalDateTime

/**
 * Decides when the next evaluation should run, taking per-rule intervals and
 * the optional quiet window (no evaluation, no scanning) into account.
 */
object SchedulePolicy {
    fun isQuiet(now: LocalDateTime, enabled: Boolean, startMinute: Int, endMinute: Int): Boolean {
        if (!enabled) return false
        val s = startMinute.coerceIn(0, 1440)
        val e = endMinute.coerceIn(0, 1440)
        if (s == e) return false
        val m = now.hour * 60 + now.minute
        return if (s < e) m in s until e else (m >= s || m < e)
    }

    fun quietEndAfter(now: LocalDateTime, endMinute: Int): LocalDateTime {
        val e = endMinute.coerceIn(0, 1440)
        val m = now.hour * 60 + now.minute
        var end = now.toLocalDate().atStartOfDay().plusMinutes(e.toLong())
        if (m >= e) end = end.plusDays(1)
        return end
    }

    fun nextDelayMs(
        now: LocalDateTime,
        baseDelayMs: Long,
        quietEnabled: Boolean,
        quietStartMinute: Int,
        quietEndMinute: Int
    ): Long {
        if (!quietEnabled) return baseDelayMs
        val s = quietStartMinute.coerceIn(0, 1440)
        val e = quietEndMinute.coerceIn(0, 1440)
        if (s == e) return baseDelayMs
        if (isQuiet(now, true, s, e)) {
            return Duration.between(now, quietEndAfter(now, e)).toMillis().coerceAtLeast(1000L) + 500L
        }
        val target = now.plus(Duration.ofMillis(baseDelayMs))
        if (isQuiet(target, true, s, e)) {
            return Duration.between(now, quietEndAfter(target, e)).toMillis().coerceAtLeast(1000L) + 500L
        }
        return baseDelayMs
    }

    fun baseDelayMs(intervalMinutes: Int, defaultDelayMs: Long): Long =
        if (intervalMinutes > 0) intervalMinutes * 60_000L else defaultDelayMs

    /**
     * Interval for the expensive refresh work (Wi-Fi scan and location fix) while
     * a rule with a custom evaluation interval is active. Never shorter than the
     * frequency mode's default.
     */
    fun expensiveIntervalMs(intervalMinutes: Int, defaultMs: Long): Long =
        if (intervalMinutes > 0) maxOf(intervalMinutes * 60_000L, defaultMs) else defaultMs
}
