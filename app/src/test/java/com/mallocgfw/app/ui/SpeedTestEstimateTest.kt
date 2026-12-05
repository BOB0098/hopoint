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

    // --- selectSpeedTestScope (2026-12-05: defaults moved to Settings;
    // the standing default is Top10 at 5 MB, never "all" by accident) ---

    private fun latencyNode(id: String, latencyMs: Int, testedAtMs: Long = now): ServerNode =
        node(id).copy(latencyMs = latencyMs, latencyTestedAtMs = testedAtMs, stable = true)

    @Test
    fun top10PicksTheTenFastestByFreshLatency() {
        // 15 nodes, latencies 150..10 ms in list order — the run set is
        // the 10 lowest latencies, fastest first, not the first 10 rows.
        val nodes = (1..15).map { latencyNode("n$it", latencyMs = (16 - it) * 10) }
        val picked = selectSpeedTestScope(nodes, com.mallocgfw.app.model.SpeedTestScope.Top10, Long.MAX_VALUE, now)
        assertEquals((15 downTo 6).map { "n$it" }, picked.map { it.id })
    }

    @Test
    fun top10WithoutLatencyResultsTakesTheFirstTenInOrder() {
        val nodes = (1..25).map { node("n$it") }
        val picked = selectSpeedTestScope(nodes, com.mallocgfw.app.model.SpeedTestScope.Top10, Long.MAX_VALUE, now)
        assertEquals((1..10).map { "n$it" }, picked.map { it.id })
    }

    @Test
    fun staleLatencyDoesNotRank() {
        // Both results are older than the fresh window, so neither
        // counts as "fastest" — the fallback is group order.
        val freshMs = 15 * 60 * 1000L
        val nodes = listOf(
            latencyNode("a", latencyMs = 900, testedAtMs = now - 60 * 60 * 1000L),
            latencyNode("b", latencyMs = 10, testedAtMs = now - 60 * 60 * 1000L),
            node("c"),
        )
        val picked = selectSpeedTestScope(nodes, com.mallocgfw.app.model.SpeedTestScope.Top5, freshMs, now)
        assertEquals(listOf("a", "b", "c"), picked.map { it.id })
    }

    @Test
    fun allScopeReturnsEveryNode() {
        val nodes = (1..30).map { node("n$it") }
        val picked = selectSpeedTestScope(nodes, com.mallocgfw.app.model.SpeedTestScope.All, Long.MAX_VALUE, now)
        assertEquals(nodes.map { it.id }, picked.map { it.id })
    }

    @Test
    fun sizeOptionsHaveNo100MbAndDefaultStays5Mb() {
        // 2026-12-05 (user decision): 100 MB wastes too much traffic.
        // A stored 100 is out of set, so the load/save clamps fall back
        // to the 5 MB default — that only holds while 100 stays out.
        assertFalse(100 in com.mallocgfw.app.model.SpeedTestSizeOptionsMb)
        assertEquals(listOf(1, 5, 10, 25, 50), com.mallocgfw.app.model.SpeedTestSizeOptionsMb)
        assertEquals(5, com.mallocgfw.app.model.DEFAULT_SPEED_TEST_SIZE_MB)
        assertEquals(10, com.mallocgfw.app.model.SpeedTestScope.Top10.count)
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

    @Test
    fun futureDownloadStampCountsAsNotRecentlyTested() {
        // B-F4: a download stamp 30 days in the future used to sit on the
        // far side of the 15-minute skip window and park the node as
        // "recently tested" until the clock caught up.
        val future = node("future", downloadTestedAtMs = now + 30L * 24 * 60 * 60 * 1000)
        val run = estimate(listOf(future))
        assertEquals(listOf("future"), run.toTest.map { it.id })
        assertEquals(0, run.skippedCount)
    }

}
