package com.mallocgfw.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B-F4: samples dated in the future (restored from a device whose clock ran
 * ahead, or left behind by a clock moved backwards) must not dominate the
 * learned score or outlive real samples.
 */
class NodeQualityHistoryTest {
    private val now = 1_800_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    @Test
    fun futureSampleDoesNotDominateTheScore() {
        // The audit's scenario: one real 500 ms sample plus a +30 day,
        // 10 ms sample. The future sample used to sit at age 0 / weight
        // 1.0 and pull the effective latency to ~137 ms.
        val real = NodeQualitySample(atMs = now - 60_000L, latencyMs = 500)
        val future = NodeQualitySample(atMs = now + 30 * day, latencyMs = 10)
        val withFuture = NodeQualityHistory(listOf(real, future))
        val withoutFuture = NodeQualityHistory(listOf(real))
        assertEquals(withoutFuture.score(now)!!, withFuture.score(now)!!, 0.001)
        assertEquals(500, NodeQualityHistory.effectiveLatencyMs(withFuture.score(now)!!))
        // A history of only future samples knows nothing yet.
        assertNull(NodeQualityHistory(listOf(future)).score(now))
    }

    @Test
    fun recordingDropsFutureSamplesInsteadOfKeepingThemPastTheirDate() {
        val future = NodeQualitySample(atMs = now + 30 * day, latencyMs = 10)
        val recorded = NodeQualityHistory(listOf(future)).record(200, now)
        assertEquals(listOf(200), recorded.samples.map { it.latencyMs })
        assertTrue(recorded.samples.all { it.atMs <= now })
    }

    @Test
    fun normalSamplesStillScoreAndExpire() {
        val history = NodeQualityHistory(listOf(NodeQualitySample(atMs = now - 60_000L, latencyMs = 100)))
        assertEquals(100, NodeQualityHistory.effectiveLatencyMs(history.score(now)!!))
        // Eight days old: outside the 7-day window, nothing is known.
        val old = NodeQualityHistory(listOf(NodeQualitySample(atMs = now - 8 * day, latencyMs = 100)))
        assertNull(old.score(now))
    }
}
