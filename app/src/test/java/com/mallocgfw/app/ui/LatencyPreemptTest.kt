package com.mallocgfw.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * F-LOCKOUT (2026-12-05): a latency run preempts a download run in
 * progress instead of refusing it. The old guard in testGroupLatency
 * turned the tap away with "正在测下载速度，请等它完成或先停止。"
 * while the serial download run held both speed-test buttons for its
 * whole duration (up to ~11 min for 20 nodes) — the user read it as
 * "speed test can never be tapped again". These tests pin the decision
 * (and the bounded preempt wait) so the refusal cannot come back.
 */
class LatencyPreemptTest {

    @Test
    fun latencyPreemptsRunningDownloadInsteadOfRefusing() {
        assertEquals(
            LatencyStartAction.PREEMPT_DOWNLOAD,
            latencyStartAction(downloadJobActive = true),
        )
    }

    @Test
    fun latencyStartsAtOnceWhenNoDownloadRuns() {
        assertEquals(
            LatencyStartAction.START,
            latencyStartAction(downloadJobActive = false),
        )
    }

    @Test
    fun preemptWaitCoversOneNodeButStaysBounded() {
        // One node finishes within ~20 s (the Go download context:
        // 8 s header + 10 s duration + 2 s); the wait must cover that,
        // and must stay bounded so a wedged probe cannot stall the
        // latency run forever.
        assertTrue(DOWNLOAD_PREEMPT_WAIT_MS >= 20_000L)
        assertTrue(DOWNLOAD_PREEMPT_WAIT_MS <= 60_000L)
    }
}
