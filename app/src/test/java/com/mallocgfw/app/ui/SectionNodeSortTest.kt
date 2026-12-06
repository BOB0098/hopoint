package com.mallocgfw.app.ui

import com.mallocgfw.app.model.ServerNode
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Nodes-sort fix batch (2026-12-06): the display order is the user's
 * rule — measured-and-working first by latency ascending across the
 * whole list, not-yet-measured (never tested or still in flight) in
 * the middle in input order, failed last in input order.
 *
 * The first test is the field screenshot as data: nodes measured this
 * run (836/869/1240/1605) interleaved with in-flight nodes carrying a
 * previous run's results. The OLD comparator (fresh/stale split over a
 * 16 h window, in-flight set never passed in) reproduced the
 * screenshot's disorder exactly when fed this input (verified on the
 * pre-fix code: output 836,869,1000(…),1240,1300(…),…,1605). The new
 * comparator must put every measured node on top, ascending, with no
 * in-flight node interleaved.
 */
class SectionNodeSortTest {

    private fun node(
        id: String,
        name: String = id,
        latency: Int = 0,
        testedAt: Long = 0L,
        downloadBps: Long = 0L,
        error: String? = null,
    ) = ServerNode(
        id = id, groupId = "g", name = name, code = id, subscription = "s", region = "",
        latencyMs = latency, protocol = "VLESS", security = "tls", transport = "tcp",
        description = "", address = "$id.example.com", port = "443", flow = "",
        stable = latency > 0 && error == null, favorite = false, rawUri = "",
        latencyTestedAtMs = testedAt, downloadBps = downloadBps, latencyError = error,
    )

    private fun ids(nodes: List<ServerNode>): List<String> = nodes.map { it.id }

    private fun sort(
        nodes: List<ServerNode>,
        testingIds: Set<String> = emptySet(),
    ): List<ServerNode> = sortSectionNodes(nodes = nodes, testingIds = testingIds)

    // ① The field screenshot, as data: measured nodes float on top in
    // ascending order; in-flight nodes (old results on file) wait in the
    // middle in input order — their stored latency buys them nothing.
    @Test
    fun screenshotInputSortsMeasuredFirstWithNoInterleaving() {
        val now = 10_000_000L
        val hourAgo = now - 3_600_000L
        val measured = listOf(
            node("m836", latency = 836, testedAt = now),
            node("m869", latency = 869, testedAt = now),
            node("m1240", latency = 1240, testedAt = now),
            node("m1605", latency = 1605, testedAt = now),
        )
        val inFlight = listOf(
            node("f1000", latency = 1000, testedAt = hourAgo),
            node("f1300", latency = 1300, testedAt = hourAgo),
            node("f1400", latency = 1400, testedAt = hourAgo),
            node("f1450", latency = 1450, testedAt = hourAgo),
            node("f1500", latency = 1500, testedAt = hourAgo),
            node("f1580", latency = 1580, testedAt = hourAgo),
        )
        val input = listOf(
            measured[0], inFlight[0], measured[1], measured[2],
            inFlight[1], inFlight[2], inFlight[3], inFlight[4], measured[3], inFlight[5],
        )
        assertEquals(
            listOf("m836", "m869", "m1240", "m1605", "f1000", "f1300", "f1400", "f1450", "f1500", "f1580"),
            ids(sort(input, testingIds = inFlight.map { it.id }.toSet())),
        )
    }

    // ② No fresh/stale split inside the measured tier (the B4 layering
    // is retired by the user's rule): an old 30 ms outranks a fresh
    // 800 ms — both are real measurements, latency decides.
    @Test
    fun measuredTierIsPureLatencyAscendingAcrossAges() {
        val fresh = node("fresh", latency = 800, testedAt = NOW)
        val old = node("old", latency = 30, testedAt = NOW - 3L * 24 * 3600_000L)
        assertEquals(listOf("old", "fresh"), ids(sort(listOf(fresh, old))))
    }

    // ③ Failed nodes sink below never-tested ones, input order kept.
    @Test
    fun failedNodesSinkBelowUntestedKeepingInputOrder() {
        val failedB = node("failed-b", latency = 0, testedAt = NOW, error = "超时")
        val untested = node("untested")
        val failedA = node("failed-a", latency = 0, testedAt = NOW, error = "超时")
        val fresh = node("fresh", latency = 120, testedAt = NOW)
        assertEquals(
            listOf("fresh", "untested", "failed-b", "failed-a"),
            ids(sort(listOf(failedB, untested, failedA, fresh))),
        )
    }

    // ④ Never-tested and in-flight nodes keep input order in the middle
    // tier (names reverse-alphabetical: a hidden name tie-break fails).
    @Test
    fun middleTierKeepsInputOrder() {
        val zulu = node("zulu", name = "Zulu")
        val mike = node("mike", name = "Mike", latency = 90, testedAt = NOW - 1000L)
        val alfa = node("alfa", name = "Alfa")
        assertEquals(
            listOf("zulu", "mike", "alfa"),
            ids(sort(listOf(zulu, mike, alfa), testingIds = setOf("mike"))),
        )
    }

    // ⑤ A failed node being re-tested leaves the bottom tier while its
    // new verdict is outstanding.
    @Test
    fun failedNodeBeingRetestedRisesToMiddle() {
        val failed = node("failed", latency = 0, testedAt = NOW, error = "超时")
        val untested = node("untested")
        val fresh = node("fresh", latency = 100, testedAt = NOW)
        assertEquals(
            listOf("fresh", "failed", "untested"),
            ids(sort(listOf(failed, untested, fresh), testingIds = setOf("failed"))),
        )
    }

    // ⑥ G interplay: a node whose last attempt failed keeps its last
    // good value on the card, but for ORDER it counts as failed and
    // sinks — the preserved value buys no front seat.
    @Test
    fun preservedValueWithFreshFailureSinks() {
        val preserved = node("preserved", latency = 60, testedAt = NOW, error = "超时")
        val untested = node("untested")
        val fresh = node("fresh", latency = 900, testedAt = NOW)
        val out = sort(listOf(preserved, untested, fresh))
        assertEquals(listOf("fresh", "untested", "preserved"), ids(out))
        assertEquals(60, out.last().latencyMs)
    }

    // ⑦ Equal latency inside the measured tier: faster download wins.
    @Test
    fun equalLatencyFasterDownloadWins() {
        val thin = node("thin", latency = 200, testedAt = NOW, downloadBps = 1_000_000L)
        val fat = node("fat", latency = 200, testedAt = NOW, downloadBps = 9_000_000L)
        assertEquals(listOf("fat", "thin"), ids(sort(listOf(thin, fat))))
    }

    private companion object {
        const val NOW = 10_000_000L
    }
}
