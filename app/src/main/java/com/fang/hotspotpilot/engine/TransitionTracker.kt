package com.fang.hotspotpilot.engine

/**
 * Debounces rule-winner changes: the confirmed winner only moves after the same
 * winner has been observed [debounceCount] consecutive evaluations.
 */
class TransitionTracker(initialWinnerId: String? = null) {
    var pendingWinnerId: String? = null
        private set
    var pendingCount: Int = 0
        private set
    var confirmedWinnerId: String? = initialWinnerId
        private set

    /**
     * Feed the latest winner. Returns true when the confirmed winner changed.
     */
    fun onWinner(winnerId: String?, debounceCount: Int): Boolean {
        if (pendingWinnerId != winnerId) {
            pendingWinnerId = winnerId
            pendingCount = 1
        } else {
            pendingCount++
        }
        val before = confirmedWinnerId
        if (pendingCount >= debounceCount.coerceAtLeast(1)) {
            confirmedWinnerId = pendingWinnerId
        }
        return confirmedWinnerId != before
    }

    /**
     * Immediately confirm [winnerId] without waiting for debounce ticks.
     */
    fun forceConfirm(winnerId: String?) {
        pendingWinnerId = winnerId
        pendingCount = 1
        confirmedWinnerId = winnerId
    }

    fun reset() {
        pendingWinnerId = null
        pendingCount = 0
        confirmedWinnerId = null
    }
}

object TogglePolicy {
    fun canToggle(now: Long, lastToggleAt: Long, cooldownSec: Int): Boolean =
        now - lastToggleAt >= cooldownSec.coerceAtLeast(0) * 1000L
}
