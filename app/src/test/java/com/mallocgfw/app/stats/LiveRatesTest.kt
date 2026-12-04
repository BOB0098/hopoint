package com.mallocgfw.app.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveRatesTest {
    private fun conn(id: Long, up: Long, down: Long) = TrackedConnection(
        id = id,
        startMs = 0,
        endMs = null,
        network = "tcp",
        source = "",
        host = "example.com",
        ip = null,
        port = 443,
        inbound = "tun-in",
        outbound = "proxy",
        rule = null,
        uid = 1000,
        up = up,
        down = down,
    )

    @Test
    fun ratesComeFromTwoSnapshots() {
        val previous = mapOf(1L to Triple(1000L, 2000L, 10_000L))
        val rates = liveConnectionRates(previous, listOf(conn(1, 3000, 6000)), 12_000L)
        assertEquals(mapOf(1L to (1000L to 2000L)), rates)
    }

    @Test
    fun firstSightAndStaleGapsHaveNoRate() {
        val previous = mapOf(1L to Triple(1000L, 2000L, 10_000L))
        // A connection with no previous sample: no rate yet.
        assertTrue(liveConnectionRates(previous, listOf(conn(2, 100, 100)), 11_000L).isEmpty())
        // Gap too long (the idle 30s poll): no rate; the next 1s poll fills it.
        assertTrue(liveConnectionRates(previous, listOf(conn(1, 3000, 6000)), 45_000L).isEmpty())
        // Same-millisecond re-poll: no rate, not a divide-by-zero.
        assertTrue(liveConnectionRates(previous, listOf(conn(1, 3000, 6000)), 10_000L).isEmpty())
    }

    @Test
    fun resetCountersNeverGoNegative() {
        val previous = mapOf(1L to Triple(1000L, 2000L, 10_000L))
        val rates = liveConnectionRates(previous, listOf(conn(1, 10, 20)), 11_000L)
        assertEquals(mapOf(1L to (0L to 0L)), rates)
    }
}
