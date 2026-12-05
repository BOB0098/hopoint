package com.mallocgfw.app.xray

import com.mallocgfw.app.model.AppStateStore
import com.mallocgfw.app.model.PersistedAppState
import com.mallocgfw.app.model.ProxyMode
import com.mallocgfw.app.model.ServerNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * S2/F1 — pure rules of [NodeMonitor]: WorkManager clamping, freshness /
 * staleness windows, monitoring order, monitored group. The round itself
 * ([NodeMonitor.runRound]) needs a VPN, a probe process and a store, so it
 * is verified on a real device, not here.
 */
class NodeMonitorTest {
    private val now = 1_774_000_000_000L
    private val minute = 60_000L

    private fun node(
        id: String,
        group: String = "g",
        latency: Int = 0,
        testedAtMs: Long = 0L,
    ) = ServerNode(
        id = id, groupId = group, name = id, code = id, subscription = "s", region = "",
        latencyMs = latency, protocol = "VLESS", security = "tls", transport = "tcp",
        description = "", address = "$id.example.com", port = "443", flow = "",
        stable = latency > 0, favorite = false, rawUri = "",
        latencyTestedAtMs = testedAtMs,
    )

    private fun state(vararg nodes: ServerNode, selected: String = nodes.firstOrNull()?.id.orEmpty()) = PersistedAppState(
        serverGroups = emptyList(),
        servers = nodes.toList(),
        subscriptions = emptyList(),
        ruleSources = emptyList(),
        recentImports = emptyList(),
        protectedApps = emptyList(),
        selectedServerId = selected,
        proxyMode = ProxyMode.Smart,
        settings = AppStateStore.defaultSettings(),
    )

    @Test
    fun workIntervalClampsBelowFifteenMinutes() {
        // Hiddify's 10-minute default cannot tick in WorkManager.
        assertEquals(15, NodeMonitor.effectiveWorkIntervalMinutes(10))
        assertEquals(15, NodeMonitor.effectiveWorkIntervalMinutes(1))
        assertEquals(15, NodeMonitor.effectiveWorkIntervalMinutes(0))
        assertEquals(15, NodeMonitor.effectiveWorkIntervalMinutes(15))
        assertEquals(30, NodeMonitor.effectiveWorkIntervalMinutes(30))
        assertEquals(60, NodeMonitor.effectiveWorkIntervalMinutes(60))
        assertEquals(60, NodeMonitor.effectiveWorkIntervalMinutes(120))
    }

    @Test
    fun freshWithinOneInterval() {
        val fresh = node("a", latency = 120, testedAtMs = now - 5 * minute)
        assertTrue(NodeMonitor.isLatencyFresh(fresh, 10, now))
        // Exactly one interval old is not fresh anymore (strict <).
        val boundary = node("b", latency = 120, testedAtMs = now - 10 * minute)
        assertFalse(NodeMonitor.isLatencyFresh(boundary, 10, now))
        val old = node("c", latency = 120, testedAtMs = now - 11 * minute)
        assertFalse(NodeMonitor.isLatencyFresh(old, 10, now))
        // Never measured is never fresh.
        assertFalse(NodeMonitor.isLatencyFresh(node("d"), 10, now))
        // A fresh failure is still a measurement.
        val freshFailure = node("e", latency = 0, testedAtMs = now - 5 * minute)
        assertTrue(NodeMonitor.isLatencyFresh(freshFailure, 10, now))
    }

    @Test
    fun staleAfterTwoIntervals() {
        assertTrue(NodeMonitor.isLatencyStale(node("a", latency = 120, testedAtMs = now - 25 * minute), 10, now))
        // Exactly two intervals old is stale (>=).
        assertTrue(NodeMonitor.isLatencyStale(node("b", latency = 120, testedAtMs = now - 20 * minute), 10, now))
        assertFalse(NodeMonitor.isLatencyStale(node("c", latency = 120, testedAtMs = now - 19 * minute), 10, now))
        // Never measured is stale.
        assertTrue(NodeMonitor.isLatencyStale(node("d"), 10, now))
    }

    @Test
    fun monitoringOrderIsFastestFirstUntestedMiddleFailedLast() {
        val failed = node("failed", latency = 0, testedAtMs = now - minute)
        val untested = node("untested")
        val slow = node("slow", latency = 900, testedAtMs = now - minute)
        val fast = node("fast", latency = 80, testedAtMs = now - minute)
        val ordered = NodeMonitor.sortForMonitoring(listOf(failed, untested, slow, fast)).map { it.id }
        assertEquals(listOf("fast", "slow", "untested", "failed"), ordered)
    }

    @Test
    fun monitorNodesFollowTheSelectedServersGroup() {
        val a1 = node("a1", group = "a")
        val a2 = node("a2", group = "a")
        val b1 = node("b1", group = "b")
        assertEquals(listOf("a1", "a2"), NodeMonitor.monitorNodes(state(a1, a2, b1, selected = "a2")).map { it.id })
        // Nothing selected: every server.
        assertEquals(listOf("a1", "a2", "b1"), NodeMonitor.monitorNodes(state(a1, a2, b1, selected = "")).map { it.id })
        // Selected id gone (deleted node): every server.
        assertEquals(listOf("a1", "a2", "b1"), NodeMonitor.monitorNodes(state(a1, a2, b1, selected = "gone")).map { it.id })
    }

    @Test
    fun futureStampedNodeIsNeitherFreshNorUnstale() {
        // B-F4: a stamp from a faster clock must not park the node as
        // "fresh" until the clock catches up 30 days later.
        val future = node("future", latency = 100, testedAtMs = now + 30 * 24 * 60 * minute)
        assertFalse(NodeMonitor.isLatencyFresh(future, 30, now))
        assertTrue(NodeMonitor.isLatencyStale(future, 30, now))
    }

}
