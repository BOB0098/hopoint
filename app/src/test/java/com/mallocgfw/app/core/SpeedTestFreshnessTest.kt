package com.mallocgfw.app.core

import com.mallocgfw.app.model.AppStateStore
import com.mallocgfw.app.model.ConnectionStatus
import com.mallocgfw.app.model.ManualNodeFactory
import com.mallocgfw.app.model.PersistedAppState
import com.mallocgfw.app.model.ProxyMode
import com.mallocgfw.app.model.ServerGroup
import com.mallocgfw.app.model.ServerGroupType
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.model.SubscriptionItem
import com.mallocgfw.app.xray.VpnRuntimeSnapshot
import com.mallocgfw.app.xray.VpnRuntimeStore
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * B-F2 freshness (late results are rejected, judged per kind) and
 * B-F5 (session duration derived from connectedAtMs).
 */
class SpeedTestFreshnessTest {
    private val uuid = "0b4f8e8c-4c8a-4c34-9d36-0d2a5c1d7a11"

    private fun node(id: String): ServerNode =
        ManualNodeFactory.buildNodeFromShareLink("vless://$uuid@$id.example.com:443?security=tls&sni=$id.example.com#$id")
            .copy(id = id, groupId = "local", name = id)

    private val local = ServerGroup("local", "Local", ServerGroupType.Local, updatedAt = "刚刚")

    private fun state(vararg nodes: ServerNode) = PersistedAppState(
        serverGroups = listOf(local),
        servers = nodes.toList(),
        subscriptions = listOf(SubscriptionItem("sub1", "Airport", "Subscription", 2, "刚刚", nextSync = "手动", status = "已同步", autoUpdate = true, sourceUrl = "https://sub.example.com/x")),
        ruleSources = emptyList(),
        recentImports = emptyList(),
        protectedApps = emptyList(),
        selectedServerId = nodes.first().id,
        proxyMode = ProxyMode.Smart,
        settings = AppStateStore.defaultSettings(),
    )

    @Test
    fun lateLatencyResultDoesNotOverwriteFresherOne() {
        // A fresh result lands first: measured 1000..2000, latency 50.
        var s = state(node("a"))
        s = StateOps.setNodeLatency(s, "a", 50, nowMs = 2_000L, startedAtMs = 1_000L)
        assertEquals(50, s.servers.single().latencyMs)
        assertEquals(2_000L, s.servers.single().latencyTestedAtMs)
        // A late result: started at 500 (before the fresh one finished),
        // only completes now — it must be rejected, value and stamp kept.
        s = StateOps.setNodeLatency(s, "a", 999, nowMs = 5_000L, startedAtMs = 500L)
        assertEquals(50, s.servers.single().latencyMs)
        assertEquals(2_000L, s.servers.single().latencyTestedAtMs)
    }

    @Test
    fun newerLatencyResultStillLands() {
        var s = state(node("a"))
        s = StateOps.setNodeLatency(s, "a", 50, nowMs = 2_000L, startedAtMs = 1_000L)
        // Started after the stored result finished: a genuine retest.
        s = StateOps.setNodeLatency(s, "a", 80, nowMs = 3_000L, startedAtMs = 2_500L)
        assertEquals(80, s.servers.single().latencyMs)
        assertEquals(3_000L, s.servers.single().latencyTestedAtMs)
    }

    @Test
    fun lateDownloadRejectedIndependentlyOfLatency() {
        var s = state(node("a"))
        s = StateOps.setNodeDownload(s, "a", 1_000L, nowMs = 2_000L, startedAtMs = 1_000L)
        // Late download (started 500) rejected on the download stamp alone.
        s = StateOps.setNodeDownload(s, "a", 9_999L, nowMs = 6_000L, startedAtMs = 500L)
        assertEquals(1_000L, s.servers.single().downloadBps)
        assertEquals(2_000L, s.servers.single().downloadTestedAtMs)
        // A latency result is judged on the latency stamp only: the
        // download stamp at 2000 does not block a latency measured at
        // 1500..2500, and the rejected download does not block it either.
        s = StateOps.setNodeLatency(s, "a", 42, nowMs = 2_500L, startedAtMs = 1_500L)
        assertEquals(42, s.servers.single().latencyMs)
        assertEquals(2_500L, s.servers.single().latencyTestedAtMs)
    }

    @Test
    fun batchLatencyRejectsOnlyTheLateNodes() {
        var s = state(node("a"), node("b"))
        s = StateOps.setNodeLatency(s, "a", 50, nowMs = 2_000L, startedAtMs = 1_000L)
        // One batch (started 500) reports both: a is late, b is fresh ground.
        s = StateOps.setNodeLatencies(s, mapOf("a" to 999, "b" to 70), nowMs = 5_000L, startedAtMs = 500L)
        assertEquals(50, s.servers.first { it.id == "a" }.latencyMs)
        assertEquals(70, s.servers.first { it.id == "b" }.latencyMs)
        assertEquals(5_000L, s.servers.first { it.id == "b" }.latencyTestedAtMs)
    }

    // ---- B-F5 ----

    @Test
    fun sessionDurationDerivedFromConnectedAt() {
        val connected = VpnRuntimeSnapshot(
            status = ConnectionStatus.Connected,
            connectedAtMs = 10_000L,
        )
        assertEquals(15_000L, VpnRuntimeStore.sessionDurationMs(connected, nowMs = 25_000L))
        // Clock skew never yields a negative duration.
        assertEquals(0L, VpnRuntimeStore.sessionDurationMs(connected, nowMs = 5_000L))
    }

    @Test
    fun sessionDurationZeroWhenNotConnected() {
        val disconnected = VpnRuntimeSnapshot(
            status = ConnectionStatus.Disconnected,
            connectedAtMs = 10_000L,
        )
        assertEquals(0L, VpnRuntimeStore.sessionDurationMs(disconnected, nowMs = 25_000L))
        val noStart = VpnRuntimeSnapshot(status = ConnectionStatus.Connected, connectedAtMs = null)
        assertEquals(0L, VpnRuntimeStore.sessionDurationMs(noStart, nowMs = 25_000L))
    }
}
