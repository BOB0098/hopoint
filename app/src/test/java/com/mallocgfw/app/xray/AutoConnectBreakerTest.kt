package com.mallocgfw.app.xray

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Baseline §6 / A-F7: the global automatic-connect circuit breaker.
 * Pure logic over an in-memory storage backend and a fake clock: the
 * window limit, window expiry, the manual-takeover reset, persistence
 * across instances (a process restart rebuilds the breaker over the
 * same stored state), and the persisted backoff budget.
 */
class AutoConnectBreakerTest {

    private class MapStorage : AutoConnectBreakerStorage {
        val map = mutableMapOf<String, String>()
        override fun get(key: String): String? = map[key]
        override fun put(key: String, value: String?) {
            if (value == null) map.remove(key) else map[key] = value
        }
    }

    private var now = 1_700_000_000_000L
    private val storage = MapStorage()
    private fun breaker(limit: Int = 3) = AutoConnectBreaker(
        storage = storage,
        nowMs = { now },
        windowMs = 10 * 60_000L,
        limit = limit,
    )

    @Test
    fun attemptsBelowLimitAreAllowed() {
        val breaker = breaker()
        assertTrue(breaker.tryRecordAutoAttempt())
        assertTrue(breaker.tryRecordAutoAttempt())
        assertEquals(2, breaker.autoAttemptsInWindow())
    }

    @Test
    fun attemptAtLimitIsRejected() {
        val breaker = breaker()
        repeat(3) { assertTrue(breaker.tryRecordAutoAttempt()) }
        assertFalse(breaker.tryRecordAutoAttempt())
        // A rejected attempt is not recorded, so it cannot extend the window.
        assertEquals(3, breaker.autoAttemptsInWindow())
    }

    @Test
    fun windowExpiryRestoresAttempts() {
        val breaker = breaker()
        repeat(3) { assertTrue(breaker.tryRecordAutoAttempt()) }
        assertFalse(breaker.tryRecordAutoAttempt())
        now += 10 * 60_000L + 1
        assertEquals(0, breaker.autoAttemptsInWindow())
        assertTrue(breaker.tryRecordAutoAttempt())
    }

    @Test
    fun partialWindowExpirySlides() {
        val breaker = breaker()
        assertTrue(breaker.tryRecordAutoAttempt())
        now += 6 * 60_000L
        assertTrue(breaker.tryRecordAutoAttempt())
        assertTrue(breaker.tryRecordAutoAttempt())
        assertFalse(breaker.tryRecordAutoAttempt())
        // Only the first attempt has aged out after 4 more minutes.
        now += 4 * 60_000L + 1
        assertTrue(breaker.tryRecordAutoAttempt())
    }

    @Test
    fun manualResetClearsWindowAndBudget() {
        val breaker = breaker()
        repeat(3) { assertTrue(breaker.tryRecordAutoAttempt()) }
        breaker.recordReconnectAttempt()
        breaker.reset()
        assertEquals(0, breaker.autoAttemptsInWindow())
        assertEquals(0, breaker.reconnectAttempts())
        assertTrue(breaker.tryRecordAutoAttempt())
    }

    @Test
    fun countsSurviveAcrossInstances() {
        // Simulated process restart: a new breaker over the same storage.
        repeat(3) { assertTrue(breaker().tryRecordAutoAttempt()) }
        val restarted = breaker()
        assertEquals(3, restarted.autoAttemptsInWindow())
        assertFalse(restarted.tryRecordAutoAttempt())
    }

    @Test
    fun reconnectBudgetPersistsAcrossInstances() {
        val first = breaker()
        assertEquals(1, first.recordReconnectAttempt())
        assertEquals(2, first.recordReconnectAttempt())
        val restarted = breaker()
        assertEquals(2, restarted.reconnectAttempts())
        assertEquals(3, restarted.recordReconnectAttempt())
    }

    @Test
    fun reconnectBudgetClearsExplicitly() {
        val breaker = breaker()
        breaker.recordReconnectAttempt()
        breaker.recordReconnectAttempt()
        breaker.clearReconnectBudget()
        assertEquals(0, breaker.reconnectAttempts())
        // After clearing, the next spend starts a fresh window at 1.
        assertEquals(1, breaker.recordReconnectAttempt())
    }

    @Test
    fun reconnectBudgetExpiresWithItsWindow() {
        val breaker = breaker()
        breaker.recordReconnectAttempt()
        breaker.recordReconnectAttempt()
        now += 10 * 60_000L + 1
        assertEquals(0, breaker.reconnectAttempts())
        assertEquals(1, breaker.recordReconnectAttempt())
    }

    @Test
    fun settingsChangeAttemptsAreExemptButFaultAttemptsStillTrip() {
        val breaker = breaker(limit = 3)
        // Settings-change reconnects far beyond the limit: all allowed,
        // none recorded — they cannot trip the breaker or eat its budget.
        repeat(10) { assertTrue(breaker.tryRecordAutoAttempt(exempt = true)) }
        assertEquals(0, breaker.autoAttemptsInWindow())
        // Ordinary (fault) automatic attempts still fill the window and trip.
        repeat(3) { assertTrue(breaker.tryRecordAutoAttempt()) }
        assertEquals(3, breaker.autoAttemptsInWindow())
        assertFalse(breaker.tryRecordAutoAttempt())
    }

    @Test
    fun productionDefaultsAreTenMinutesAndEightAttempts() {
        assertEquals(10 * 60_000L, AutoConnectBreaker.WINDOW_MS)
        assertEquals(8, AutoConnectBreaker.LIMIT)
    }
}
