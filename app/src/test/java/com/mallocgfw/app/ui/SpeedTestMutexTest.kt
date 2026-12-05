package com.mallocgfw.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * T2-1: [speedTestBlocker] — the mutual-exclusion policy for speed tests.
 * The probe lock (coreServerMu) is shared, so two tests at once contend
 * and the loser times out (33 s client timeout) into a false failure.
 * Before the fix the guards only covered batch-vs-batch (B3/B6): a single
 * test could start under a batch run (and vice versa), and the group
 * download's finally could clear a single test's in-flight flag early.
 * These tests pin the policy table so a missing guard cannot come back.
 * The one deliberate asymmetry: group latency preempts a group download
 * (F-LOCKOUT) instead of being blocked by it.
 */
class SpeedTestMutexTest {

    private fun blocker(
        kind: SpeedTestKind,
        latency: Boolean = false,
        singleDownload: Boolean = false,
        groupDownload: Boolean = false,
    ): SpeedTestBlocker = speedTestBlocker(kind, latency, singleDownload, groupDownload)

    // Single download -------------------------------------------------------

    @Test
    fun `single download blocked by latency`() {
        assertEquals(SpeedTestBlocker.Latency, blocker(SpeedTestKind.SingleDownload, latency = true))
    }

    @Test
    fun `single download blocked by group download`() {
        assertEquals(SpeedTestBlocker.GroupDownload, blocker(SpeedTestKind.SingleDownload, groupDownload = true))
    }

    @Test
    fun `single download free when nothing runs`() {
        assertEquals(SpeedTestBlocker.None, blocker(SpeedTestKind.SingleDownload))
    }

    // Single latency ----------------------------------------------------------

    @Test
    fun `single latency blocked by single download`() {
        assertEquals(SpeedTestBlocker.SingleDownload, blocker(SpeedTestKind.SingleLatency, singleDownload = true))
    }

    @Test
    fun `single latency blocked by group download`() {
        assertEquals(SpeedTestBlocker.GroupDownload, blocker(SpeedTestKind.SingleLatency, groupDownload = true))
    }

    @Test
    fun `single latency free when nothing runs`() {
        assertEquals(SpeedTestBlocker.None, blocker(SpeedTestKind.SingleLatency))
    }

    // Group download ----------------------------------------------------------

    @Test
    fun `group download blocked by latency`() {
        assertEquals(SpeedTestBlocker.Latency, blocker(SpeedTestKind.GroupDownload, latency = true))
    }

    @Test
    fun `group download blocked by single download`() {
        assertEquals(SpeedTestBlocker.SingleDownload, blocker(SpeedTestKind.GroupDownload, singleDownload = true))
    }

    @Test
    fun `group download blocked by another group download`() {
        assertEquals(SpeedTestBlocker.GroupDownload, blocker(SpeedTestKind.GroupDownload, groupDownload = true))
    }

    @Test
    fun `group download free when nothing runs`() {
        assertEquals(SpeedTestBlocker.None, blocker(SpeedTestKind.GroupDownload))
    }

    // Group latency -----------------------------------------------------------

    @Test
    fun `group latency blocked by single download`() {
        assertEquals(SpeedTestBlocker.SingleDownload, blocker(SpeedTestKind.GroupLatency, singleDownload = true))
    }

    @Test
    fun `group latency NOT blocked by group download (it preempts, F-LOCKOUT)`() {
        assertEquals(SpeedTestBlocker.None, blocker(SpeedTestKind.GroupLatency, groupDownload = true))
    }

    @Test
    fun `group latency free when nothing runs`() {
        assertEquals(SpeedTestBlocker.None, blocker(SpeedTestKind.GroupLatency))
    }
}
