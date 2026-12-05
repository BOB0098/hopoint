package com.mallocgfw.app.ui

import com.mallocgfw.app.model.ManualNodeFactory
import com.mallocgfw.app.model.ServerNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * E8: unit tests for [computeDownloadEstimate] — the partition, the
 * per-node 18 s cap (T2-4: 8 s header + 10 s download), the 500 MB orange threshold and the all-skipped
 * Start disable. The old Paparazzi snapshot of this dialog is deleted
 * (it pinned a blank 461×1000 frame: the Dialog lives in its own window,
 * which Paparazzi never captures); this is what pins the behaviour now.
 */
class SpeedTestEstimateTest {

    private val uuid = "0b4f8e8c-4c8a-4c34-9d36-0d2a5c1d7a11"
    private val now = 1_800_000_000_000L

    private fun node(
        id: String,
        downloadBps: Long = 0L,
        downloadTestedAtMs: Long = 0L,
    ): ServerNode = ManualNodeFactory
        .buildNodeFromShareLink("vless://$uuid@$id.example.com:443?security=tls&sni=$id.example.com#$id")
        .copy(id = id, groupId = "g", name = id, downloadBps = downloadBps, downloadTestedAtMs = downloadTestedAtMs)

    private fun estimate(
        nodes: List<ServerNode>,
        sizeMb: Int = 5,
        forceRetest: Boolean = false,
        supports: (ServerNode) -> Boolean = { true },
    ) = computeDownloadEstimate(nodes, sizeMb, forceRetest, now, supports)

    @Test
    fun recentlyDownloadTestedNodesAreSkippedUnlessForceRetest() {
        val fresh = node("fresh", downloadTestedAtMs = now - 60_000L)
        val stale = node("stale", downloadTestedAtMs = now - 16 * 60_000L)
        val never = node("never")
        val run = estimate(listOf(fresh, stale, never))
        assertEquals(listOf("stale", "never"), run.toTest.map { it.id })
        assertEquals(1, run.skippedCount)
        assertTrue(run.canStart)
        val forced = estimate(listOf(fresh, stale, never), forceRetest = true)
        assertEquals(listOf("fresh", "stale", "never"), forced.toTest.map { it.id })
        assertEquals(0, forced.skippedCount)
    }

    @Test
    fun unsupportedNodesAreExcludedFromTheEstimateAndListedSeparately() {
        val ok = node("ok")
        val unsupported = node("tuic")
        val run = estimate(listOf(ok, unsupported), supports = { it.id == "ok" })
        assertEquals(listOf("ok"), run.toTest.map { it.id })
        assertEquals(1, run.unsupportedCount)
        assertEquals(5L * 1024L * 1024L, run.downloadBytes)
    }

    @Test
    fun perNodeEstimateIsCappedAtEighteenSecondsAndFlooredAtOne() {
        // T2-4: the real per-node ceiling is 18 s (8 s header + 10 s
        // download), not the 10 s download window alone.
        // 5 MB at 100 KB/s would take 50 s — capped at the 18 s ceiling.
        val slow = node("slow", downloadBps = 100L * 1024L)
        // 5 MB at 10 MB/s would take 0.5 s — floored at the 1 s handshake.
        val fast = node("fast", downloadBps = 10L * 1024L * 1024L)
        // Never measured: 18 s.
        val unmeasured = node("unmeasured")
        val run = estimate(listOf(slow, fast, unmeasured))
        assertEquals(18L + 1L + 18L, run.estimateSeconds)
    }

    @Test
    fun fiveHundredMegabytesTurnsTheEstimateOrange() {
        val hundred = (1..100).map { node("n$it") }
        assertTrue(estimate(hundred).overBudget)
        assertEquals(500L * 1024L * 1024L, estimate(hundred).downloadBytes)
        val ninetyNine = (1..99).map { node("n$it") }
        assertFalse(estimate(ninetyNine).overBudget)
    }

    @Test
    fun allSkippedDisablesStart() {
        val allFresh = listOf(
            node("a", downloadTestedAtMs = now - 60_000L),
            node("b", downloadTestedAtMs = now - 120_000L),
        )
        val run = estimate(allFresh)
        assertTrue(run.toTest.isEmpty())
        assertFalse(run.canStart)
        assertEquals(0L, run.downloadBytes)
        assertEquals(0L, run.estimateSeconds)
        // All unsupported: also nothing to run.
        val allUnsupported = estimate(allFresh, supports = { false })
        assertTrue(allUnsupported.toTest.isEmpty())
        assertFalse(allUnsupported.canStart)
        assertEquals(2, allUnsupported.unsupportedCount)
    }
}
