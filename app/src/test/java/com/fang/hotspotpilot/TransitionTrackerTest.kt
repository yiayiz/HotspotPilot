package com.fang.hotspotpilot

import com.fang.hotspotpilot.engine.TogglePolicy
import com.fang.hotspotpilot.engine.TransitionTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransitionTrackerTest {
    @Test
    fun debounceRequiresConsecutiveSameWinner() {
        val t = TransitionTracker(null)
        // debounce 2: first tick only arms the pending winner
        assertFalse(t.onWinner("A", 2))
        assertNull(t.confirmedWinnerId)
        assertEquals("A", t.pendingWinnerId)
        assertEquals(1, t.pendingCount)
        // second consecutive tick confirms
        assertTrue(t.onWinner("A", 2))
        assertEquals("A", t.confirmedWinnerId)
        // staying on A does not report a change
        assertFalse(t.onWinner("A", 2))
    }

    @Test
    fun flappingWinnerNeverConfirms() {
        val t = TransitionTracker("A")
        assertFalse(t.onWinner("B", 2))
        assertFalse(t.onWinner("A", 2))
        assertFalse(t.onWinner("B", 2))
        assertEquals("A", t.confirmedWinnerId)
        assertEquals(1, t.pendingCount)
    }

    @Test
    fun debounceOneConfirmsImmediately() {
        val t = TransitionTracker(null)
        assertTrue(t.onWinner("A", 1))
        assertEquals("A", t.confirmedWinnerId)
        assertTrue(t.onWinner(null, 1))
        assertNull(t.confirmedWinnerId)
    }

    @Test
    fun noMatchAfterDebounceClearsWinner() {
        val t = TransitionTracker("A")
        assertFalse(t.onWinner(null, 2))
        assertEquals("A", t.confirmedWinnerId)
        assertTrue(t.onWinner(null, 2))
        assertNull(t.confirmedWinnerId)
    }

    @Test
    fun forceConfirmAppliesImmediately() {
        val t = TransitionTracker("A")
        t.forceConfirm("B")
        assertEquals("B", t.confirmedWinnerId)
        assertEquals("B", t.pendingWinnerId)
        assertEquals(1, t.pendingCount)
        assertFalse(t.onWinner("C", 3))
        assertEquals("B", t.confirmedWinnerId)
        assertTrue(t.onWinner("C", 3) == false)
        assertEquals(2, t.pendingCount)
        assertTrue(t.onWinner("C", 3))
        assertEquals("C", t.confirmedWinnerId)
    }

    @Test
    fun resetClearsEverything() {
        val t = TransitionTracker("A")
        t.onWinner("B", 2)
        t.reset()
        assertNull(t.confirmedWinnerId)
        assertNull(t.pendingWinnerId)
        assertEquals(0, t.pendingCount)
    }

    @Test
    fun cooldownPolicy() {
        assertTrue(TogglePolicy.canToggle(now = 100_000, lastToggleAt = 0, cooldownSec = 60))
        assertFalse(TogglePolicy.canToggle(now = 100_000, lastToggleAt = 70_000, cooldownSec = 60))
        assertTrue(TogglePolicy.canToggle(now = 130_000, lastToggleAt = 70_000, cooldownSec = 60))
        assertTrue(TogglePolicy.canToggle(now = 100_000, lastToggleAt = 99_999, cooldownSec = 0))
    }
}
