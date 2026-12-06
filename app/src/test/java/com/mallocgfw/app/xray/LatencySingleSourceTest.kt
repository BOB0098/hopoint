package com.mallocgfw.app.xray

import com.mallocgfw.app.core.StateOps
import com.mallocgfw.app.model.ManualNodeFactory
import com.mallocgfw.app.model.PersistedAppState
import com.mallocgfw.app.model.ProxyMode
import com.mallocgfw.app.model.ServerGroup
import com.mallocgfw.app.model.ServerGroupType
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.model.SubscriptionItem
import com.mallocgfw.app.model.AppStateStore
import com.mallocgfw.app.ui.groupedServers
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Single-source latency (2026-12-06, user: "延迟数据源用同一个且要精准的"):
 * one node has exactly ONE latency fact — ServerNode.latencyMs, written
 * only through StateOps.setNodeLatency/setNodeLatencies by real-request
 * probes (real / tempCore / tunnel tiers). Home reads the live state;
 * the nodes page derives its sections from that same live state via
 * groupedServers (the exact function MallocGfwApp's derivedStateOf calls
 * — the frozen warm snapshot it used to prefer is deleted, so there is
 * no second copy left to diverge).
 */
class LatencySingleSourceTest {
    private val uuid = "0b4f8e8c-4c8a-4c34-9d36-0d2a5c1d7a11"

    private fun node(id: String): ServerNode =
        ManualNodeFactory.buildNodeFromShareLink("vless://$uuid@$id.example.com:443?security=tls&sni=$id.example.com#$id")
            .copy(id = id, groupId = "sub1")

    private fun state(vararg nodes: ServerNode) = PersistedAppState(
        serverGroups = listOf(ServerGroup("sub1", "Airport", ServerGroupType.Subscription, sourceUrl = "https://sub.example.com/x", updatedAt = "刚刚")),
        servers = nodes.toList(),
        subscriptions = listOf(
            SubscriptionItem("sub1", "Airport", "Subscription", nodes.size, "刚刚", nextSync = "手动", status = "已同步", autoUpdate = true, sourceUrl = "https://sub.example.com/x"),
        ),
        ruleSources = emptyList(),
        recentImports = emptyList(),
        protectedApps = emptyList(),
        selectedServerId = nodes.first().id,
        proxyMode = ProxyMode.Smart,
        settings = AppStateStore.defaultSettings(),
    )

    /** The Home reader path: the live state's node, as ConnectHero receives it. */
    private fun homeValue(state: PersistedAppState, id: String): Int =
        state.servers.first { it.id == id }.latencyMs

    /** The card reader path: the derived sections, exactly as the nodes page computes them from live state. */
    private fun cardValue(state: PersistedAppState, id: String): Int =
        groupedServers(state.serverGroups, state.servers, "all", "")
            .flatMap { it.servers }
            .first { it.id == id }.latencyMs

    @Test
    fun t1BatchThenTunnelWriteBothReadersSeeTheTunnelValue() {
        var s = state(node("a"))
        // A batch run's flush lands 1000 ms (real tier), as testGroupLatency's flushBatch does.
        s = StateOps.setNodeLatencies(
            s,
            mapOf("a" to 1000),
            nowMs = 10_000L,
            startedAtMs = 9_000L,
            methods = mapOf("a" to NodeLatencyTester.METHOD_REAL),
        )
        assertEquals(1000, homeValue(s, "a"))
        assertEquals(1000, cardValue(s, "a"))
        // A service-side through-tunnel measurement lands 400 ms. There is
        // NO warm/refresh call anywhere in this sequence — the old code
        // needed one and the service writers never made it, which is
        // exactly how the card froze on the old value. The derivation is a
        // pure function of the state, so the write alone moves both
        // readers to the same new fact.
        s = StateOps.setNodeLatency(
            s,
            "a",
            400,
            nowMs = 20_000L,
            startedAtMs = 19_500L,
            method = NodeLatencyTester.METHOD_TUNNEL,
        )
        assertEquals(400, homeValue(s, "a"))
        assertEquals(400, cardValue(s, "a"))
        val written = s.servers.single()
        assertEquals("tunnel", written.latencyProbeMethod)
        assertTrue(written.stable)
        assertNull(written.latencyError)
        assertNull(written.tcpLatencyMs)
    }

    @Test
    fun t1TunnelWriteObeysTheLateResultGuard() {
        var s = state(node("a"))
        s = StateOps.setNodeLatency(s, "a", 400, nowMs = 20_000L, startedAtMs = 19_500L, method = NodeLatencyTester.METHOD_TUNNEL)
        // An older round's measurement finishing late must not overwrite.
        s = StateOps.setNodeLatency(s, "a", 999, nowMs = 21_000L, startedAtMs = 19_000L, method = NodeLatencyTester.METHOD_TUNNEL)
        assertEquals(400, homeValue(s, "a"))
        assertEquals(400, cardValue(s, "a"))
    }

    @Test
    fun t4TcpWriteProducesNoLatencyValueAnywhere() {
        val base = node("a").copy(latencyMs = 120, stable = true, latencyTestedAtMs = 1_000L, tcpLatencyMs = 33, latencyProbeMethod = "tcp")
        val s = state(base)
        val next = StateOps.setNodeLatencies(
            s,
            mapOf("a" to 45),
            nowMs = 2_000L,
            startedAtMs = 1_500L,
            methods = mapOf("a" to "tcp"),
        )
        val written = next.servers.single()
        // No new value in the one field, no new value in the legacy field,
        // no stamp, no history: the write is discarded whole. The stored
        // legacy 33 stays untouched (存量不清) — it is simply never updated.
        assertEquals(120, written.latencyMs)
        assertEquals(33, written.tcpLatencyMs)
        assertEquals(1_000L, written.latencyTestedAtMs)
        assertTrue(written.qualityHistory.samples.isEmpty())
        // A tcp FAILURE records nothing either (no error, no stamp).
        val afterFailure = StateOps.setNodeLatencies(
            s,
            mapOf("a" to null),
            errors = mapOf("a" to "connect failed"),
            nowMs = 3_000L,
            startedAtMs = 2_500L,
            methods = mapOf("a" to "tcp"),
        ).servers.single()
        assertEquals(base, afterFailure)
    }

    @Test
    fun t4NoBareTcpProducerRemainsInMainSources() {
        // The fallback's implementation and its entry points are gone
        // from the tester (source-level pin, same pattern as
        // NoSnackbarInvariantTest): nothing in main sources may measure
        // a bare TCP connect as a latency again.
        val tester = File(locateMainSourceRoot(), "com/mallocgfw/app/xray/NodeLatencyTester.kt")
        assertTrue(tester.isFile)
        val text = tester.readText()
        assertFalse("the direct-port TCP probe must stay deleted", text.contains("measureViaDirectPort"))
        assertFalse("no outcome may be produced with a tcp method", text.contains("METHOD_TCP)") || text.contains("METHOD_TCP,"))
        assertFalse(text.contains("fun beginDnsRound"))
    }

    private fun locateMainSourceRoot(): File {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        repeat(8) {
            val current = dir ?: return@repeat
            listOf(
                File(current, "src/main/java"),
                File(current, "app/src/main/java"),
            ).firstOrNull { it.isDirectory }?.let { return it }
            dir = current.parentFile
        }
        fail("Could not locate main source root from ${System.getProperty("user.dir")}")
        throw AssertionError("unreachable")
    }
}
