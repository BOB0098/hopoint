package com.mallocgfw.app.ui

import com.mallocgfw.app.model.ManualNodeFactory
import com.mallocgfw.app.model.ServerNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 问题四 (2026-12-06, user decision): a MANUAL group latency test tests
 * the full requested set — tapping 测延迟 on the Nodes page retests
 * every node, like other clients. The old S8 behaviour (skip nodes
 * measured within 15 minutes unless the Settings "重测已测节点" switch
 * was on) made a real-device tap test one node and silently skip the
 * rest; both the skip and the switch are removed.
 *
 * These tests pin [manualLatencyTestTargets] — the pure selector
 * testGroupLatency runs on — so the target set can never shrink based
 * on a node's freshness timestamp again. There is no switch parameter
 * left to vary: the set is the full set by construction.
 */
class ManualLatencyTestTargetsTest {

    private val uuid = "0b4f8e8c-4c8a-4c34-9d36-0d2a5c1d7a11"
    private val now = 1_800_000_000_000L

    private fun node(id: String, latencyTestedAtMs: Long = 0L, latencyMs: Int = 0): ServerNode =
        ManualNodeFactory
            .buildNodeFromShareLink("vless://$uuid@$id.example.com:443?security=tls&sni=$id.example.com#$id")
            .copy(id = id, groupId = "g", name = id, latencyMs = latencyMs, latencyTestedAtMs = latencyTestedAtMs)

    @Test
    fun everyNodeIsATargetWhateverItsFreshnessStamp() {
        val nodes = listOf(
            node("just-now", latencyTestedAtMs = now, latencyMs = 42),
            node("one-minute-ago", latencyTestedAtMs = now - 60_000L, latencyMs = 42),
            node("fourteen-minutes-ago", latencyTestedAtMs = now - 14 * 60_000L, latencyMs = 42),
            node("one-day-ago", latencyTestedAtMs = now - 24 * 60 * 60_000L, latencyMs = 42),
            node("never-tested"),
        )
        assertEquals(nodes.map { it.id }, manualLatencyTestTargets(nodes).map { it.id })
    }

    @Test
    fun theSingleFreshNodeFromTheRealDeviceReportIsRetested() {
        // The reported bug: the group had exactly one node with a fresh
        // result, and a tap tested only that one (the rest were skipped
        // as "recent"). With one node in the group, it is the target.
        val only = node("only", latencyTestedAtMs = now - 60_000L, latencyMs = 87)
        assertEquals(listOf("only"), manualLatencyTestTargets(listOf(only)).map { it.id })
    }

    @Test
    fun futureDatedStampDoesNotRemoveANode() {
        // B-F4's future stamps used to park a node on the far side of
        // the skip window; a manual run must include it like any other.
        val future = node("future", latencyTestedAtMs = now + 30L * 24 * 60 * 60 * 1000, latencyMs = 42)
        val normal = node("normal", latencyTestedAtMs = now - 60_000L, latencyMs = 42)
        assertEquals(listOf("future", "normal"), manualLatencyTestTargets(listOf(future, normal)).map { it.id })
    }

    @Test
    fun aFullGroupOfFreshNodesIsTestedInFull() {
        val nodes = (1..332).map { node("n$it", latencyTestedAtMs = now - 60_000L, latencyMs = it) }
        val targets = manualLatencyTestTargets(nodes)
        assertEquals(332, targets.size)
        assertEquals(nodes.map { it.id }, targets.map { it.id })
    }

    @Test
    fun emptyGroupStaysEmpty() {
        assertTrue(manualLatencyTestTargets(emptyList()).isEmpty())
    }
}
