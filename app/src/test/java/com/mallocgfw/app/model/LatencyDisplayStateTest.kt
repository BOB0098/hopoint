package com.mallocgfw.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T3 (single-source latency, 2026-12-06): the ONE display-state decision
 * every surface shares — Home's ConnectHero, the nodes-page grid card and
 * the manual-nodes row all classify through [latencyDisplayState], so the
 * same node fields must yield the same state for every reader; and the
 * ONE freshness boundary ([AutoSelectEngine.isFreshAge], <=) that
 * replaced the split `<` (isFresh) vs `<=` (pickBeforeConnect et al.)
 * definitions.
 */
class LatencyDisplayStateTest {
    private val now = 1_700_000_000_000L
    private val hour = 3_600_000L

    private fun state(
        latencyMs: Int = 0,
        error: String? = null,
        testedAt: Long = 0L,
        testing: Boolean = false,
    ) = latencyDisplayState(latencyMs, error, testedAt, testing, now)

    @Test
    fun fiveStatesClassify() {
        // Testing wins over everything, even over an existing value.
        assertEquals(LatencyDisplayState.Testing, state(latencyMs = 300, testedAt = now - hour, testing = true))
        assertEquals(LatencyDisplayState.Testing, state(testing = true))
        // Fresh: a value inside the 24 h display window, no failure after it.
        assertEquals(LatencyDisplayState.Fresh, state(latencyMs = 300, testedAt = now - hour))
        assertEquals(LatencyDisplayState.Fresh, state(latencyMs = 300, testedAt = now - 23 * hour))
        // Stale by age: older than the display window.
        assertEquals(LatencyDisplayState.Stale, state(latencyMs = 300, testedAt = now - 25 * hour))
        // Failed: an attempt was stamped but no value ever landed.
        assertEquals(LatencyDisplayState.Failed, state(latencyMs = 0, error = "连接超时", testedAt = now - hour))
        assertEquals(LatencyDisplayState.Failed, state(latencyMs = 0, testedAt = now - hour))
        // Untested: nothing measured, nothing stamped.
        assertEquals(LatencyDisplayState.Untested, state())
    }

    @Test
    fun errorSetReadsStaleOnBothSurfacesInputs() {
        // The G shape: a failure preserved the last good value and set
        // latencyError. The shared decision must call it Stale — this is
        // the exact input Home and the card both feed in, so both ends
        // render the faded value + clock, never a fresh-bright number.
        val s = state(latencyMs = 265, error = "连接超时", testedAt = now - 60_000L)
        assertEquals(LatencyDisplayState.Stale, s)
        // And once a success clears the error, the same value is Fresh again.
        assertEquals(LatencyDisplayState.Fresh, state(latencyMs = 265, error = null, testedAt = now - 60_000L))
    }

    @Test
    fun unknownOrFutureStampReadsStale() {
        // A value with no stamp (legacy save) has no usable age: stale.
        assertEquals(LatencyDisplayState.Stale, state(latencyMs = 300, testedAt = 0L))
        // A stamp dated in the future (clock moved) is not "just measured".
        assertEquals(LatencyDisplayState.Stale, state(latencyMs = 300, testedAt = now + hour))
    }

    @Test
    fun displayWindowBoundaryIsStrictlyGreater() {
        // Exactly 24 h old is still inside the window (stale only when >).
        assertEquals(LatencyDisplayState.Fresh, state(latencyMs = 300, testedAt = now - LATENCY_DISPLAY_STALE_AFTER_MS))
        assertEquals(LatencyDisplayState.Stale, state(latencyMs = 300, testedAt = now - LATENCY_DISPLAY_STALE_AFTER_MS - 1))
    }

    @Test
    fun freshBoundaryIsInclusiveEverywhere() {
        val freshMs = 16 * hour
        // The one definition: exactly at the window edge still counts.
        assertTrue(AutoSelectEngine.isFreshAge(freshMs, freshMs))
        assertTrue(AutoSelectEngine.isFreshAge(freshMs - 1, freshMs))
        assertFalse(AutoSelectEngine.isFreshAge(freshMs + 1, freshMs))
        assertFalse(AutoSelectEngine.isFreshAge(null, freshMs))
        // isFresh (the node form) follows the same boundary — it used to
        // be the lone `<` holdout.
        val settings = AutoSelectSettings(checkIntervalMinutes = 8 * 60)
        assertEquals(freshMs, AutoSelectEngine.freshMs(settings))
        val node = ServerNode(
            id = "a", groupId = "g", name = "a", code = "a", subscription = "s", region = "",
            latencyMs = 100, protocol = "VLESS", security = "tls", transport = "tcp", description = "",
            address = "203.0.113.1", port = "443", flow = "", stable = true, favorite = false, rawUri = "",
            latencyTestedAtMs = now - freshMs,
        )
        assertTrue(AutoSelectEngine.isFresh(node, settings, now))
        assertFalse(AutoSelectEngine.isFresh(node.copy(latencyTestedAtMs = now - freshMs - 1), settings, now))
    }
}
