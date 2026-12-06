package com.mallocgfw.app.ui

import com.mallocgfw.app.model.ServerNode
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * F5 (middle route): the nodes page re-sorts *while* a group latency run
 * is still landing results — a node measured mid-run floats to the front
 * on the next published batch, with no user action. These tests pin the
 * comparator contract of [sortSectionNodes] that the streaming behaviour
 * rests on: fresh-tested first (latency ascending, download descending,
 * name), stale-tested next, never-tested after that in input order, this
 * round's failures last in input order, and the Hiddify pin holding only
 * the tapped node while everything else re-sorts around it.
 */
class SectionNodeSortTest {

    private fun node(
        id: String,
        name: String = id,
        latency: Int = 0,
        testedAt: Long = 0L,
        downloadBps: Long = 0L,
    ) = ServerNode(
        id = id, groupId = "g", name = name, code = id, subscription = "s", region = "",
        latencyMs = latency, protocol = "VLESS", security = "tls", transport = "tcp",
        description = "", address = "$id.example.com", port = "443", flow = "",
        stable = latency > 0, favorite = false, rawUri = "",
        latencyTestedAtMs = testedAt, downloadBps = downloadBps,
    )

    private fun ids(nodes: List<ServerNode>): List<String> = nodes.map { it.id }

    private fun sort(
        nodes: List<ServerNode>,
        pinnedNodeId: String? = null,
        pinnedIndex: Int? = null,
    ): List<ServerNode> = sortSectionNodes(
        nodes = nodes,
        pinnedNodeId = pinnedNodeId,
        pinnedIndex = pinnedIndex,
        nowMs = NOW,
        freshMs = FRESH_MS,
    )

    // ① Streaming rise: a node that was never tested gets a fresh low
    // latency mid-run and immediately outranks both the stale result and
    // the still-untested nodes — this is the "good nodes surface while
    // the test is still running" property, at the comparator level.
    @Test
    fun midRunFreshResultFloatsAboveStaleAndUntested() {
        val stale = node("stale", latency = 80, testedAt = NOW - FRESH_MS - 1_000L)
        val waitingA = node("waiting-a")
        val waitingB = node("waiting-b")
        // Before B's result lands: stale first, untested in input order.
        assertEquals(
            listOf("stale", "waiting-a", "waiting-b"),
            ids(sort(listOf(stale, waitingA, waitingB))),
        )
        // B's fresh 50 ms lands (a later flushBatch / warm cycle): B jumps
        // the whole list even though the stale node measured lower (80 ms
        // is old, so it ranks below any fresh result).
        val measuredB = waitingB.copy(latencyMs = 50, latencyTestedAtMs = NOW, stable = true)
        assertEquals(
            listOf("waiting-b", "stale", "waiting-a"),
            ids(sort(listOf(stale, waitingA, measuredB))),
        )
    }

    // ② Inside the fresh layer the order is strictly latency ascending.
    @Test
    fun freshLayerIsStrictlyLatencyAscending() {
        val slow = node("slow", latency = 900, testedAt = NOW)
        val mid = node("mid", latency = 300, testedAt = NOW)
        val fast = node("fast", latency = 45, testedAt = NOW)
        assertEquals(
            listOf("fast", "mid", "slow"),
            ids(sort(listOf(slow, mid, fast))),
        )
    }

    // ③ A stale (measured, but older than the fresh window) node ranks
    // below every fresh one and above every never-tested one.
    @Test
    fun staleTestedRanksBetweenFreshAndUntested() {
        val fresh = node("fresh", latency = 800, testedAt = NOW)
        val stale = node("stale", latency = 30, testedAt = NOW - FRESH_MS - 1L)
        val untested = node("untested")
        assertEquals(
            listOf("fresh", "stale", "untested"),
            ids(sort(listOf(untested, stale, fresh))),
        )
    }

    // ④ A node that failed this round (tested stamp set, no latency)
    // sinks to the very bottom — below never-tested nodes — and failed
    // nodes keep their input order among themselves.
    @Test
    fun failedNodesSinkBelowUntestedKeepingInputOrder() {
        val failedB = node("failed-b", latency = 0, testedAt = NOW)
        val untested = node("untested")
        val failedA = node("failed-a", latency = 0, testedAt = NOW)
        val fresh = node("fresh", latency = 120, testedAt = NOW)
        assertEquals(
            listOf("fresh", "untested", "failed-b", "failed-a"),
            ids(sort(listOf(failedB, untested, failedA, fresh))),
        )
    }

    // ⑤ Never-tested nodes keep their input (subscription) order: the
    // comparator returns 0 inside the tail and the sort is stable. Names
    // are deliberately reverse-alphabetical so a hidden name tie-break
    // would fail this test.
    @Test
    fun untestedNodesKeepInputOrder() {
        val zulu = node("zulu", name = "Zulu")
        val mike = node("mike", name = "Mike")
        val alfa = node("alfa", name = "Alfa")
        assertEquals(
            listOf("zulu", "mike", "alfa"),
            ids(sort(listOf(zulu, mike, alfa))),
        )
    }

    // ⑥ The pin holds only the tapped node at its recorded index; the
    // rest re-sort freely around it — a fresh fast node still floats to
    // the front, ahead of the pinned node.
    @Test
    fun pinHoldsOnlyPinnedNodeWhileOthersResortAroundIt() {
        val pinned = node("pinned")
        val waitingA = node("waiting-a")
        val waitingB = node("waiting-b")
        val fast = node("fast", latency = 25, testedAt = NOW)
        val sorted = sort(
            nodes = listOf(waitingA, waitingB, pinned, fast),
            pinnedNodeId = "pinned",
            pinnedIndex = 2,
        )
        assertEquals(listOf("fast", "waiting-a", "pinned", "waiting-b"), ids(sorted))
        assertEquals(2, sorted.indexOfFirst { it.id == "pinned" })
    }

    // ⑦ Equal latency inside the tested layers: the faster download wins.
    @Test
    fun equalLatencyFasterDownloadWins() {
        val thin = node("thin", latency = 200, testedAt = NOW, downloadBps = 1_000_000L)
        val fat = node("fat", latency = 200, testedAt = NOW, downloadBps = 9_000_000L)
        assertEquals(
            listOf("fat", "thin"),
            ids(sort(listOf(thin, fat))),
        )
    }

    private companion object {
        const val NOW = 10_000_000L
        const val FRESH_MS = 60_000L
    }
}
