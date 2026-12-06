package com.mallocgfw.app.xray

import com.mallocgfw.app.core.StateOps
import com.mallocgfw.app.model.AppStateStore
import com.mallocgfw.app.model.DEFAULT_DELAY_TEST_URL
import com.mallocgfw.app.model.LEGACY_DEFAULT_DELAY_TEST_URL
import com.mallocgfw.app.model.ManualNodeFactory
import com.mallocgfw.app.model.PersistedAppState
import com.mallocgfw.app.model.ProxyMode
import com.mallocgfw.app.model.ServerGroup
import com.mallocgfw.app.model.ServerGroupType
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.model.SubscriptionItem
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * F2 (RC1 + RC4): probe truth — the probe config comes from the same
 * generator as the connection config and passes the final-config gate;
 * a bare-TCP result is a separate, weaker signal that never lands in
 * latencyMs; a node that can't be measured in a batch is skipped, not
 * stamped; the probe target list is multi-URL with the user's first.
 */
class F2ProbeTruthTest {
    private val uuid = "0b4f8e8c-4c8a-4c34-9d36-0d2a5c1d7a11"

    private fun node(id: String, group: String = "sub1"): ServerNode =
        ManualNodeFactory.buildNodeFromShareLink("vless://$uuid@$id.example.com:443?security=tls&sni=$id.example.com#$id")
            .copy(id = id, groupId = group)

    private fun state(vararg nodes: ServerNode, overrideJson: String = "") = PersistedAppState(
        serverGroups = listOf(ServerGroup("sub1", "Airport", ServerGroupType.Subscription, sourceUrl = "https://sub.example.com/x", updatedAt = "刚刚")),
        servers = nodes.toList(),
        subscriptions = listOf(
            SubscriptionItem("sub1", "Airport", "Subscription", nodes.size, "刚刚", nextSync = "手动", status = "已同步", autoUpdate = true, sourceUrl = "https://sub.example.com/x", configOverrideJson = overrideJson),
        ),
        ruleSources = emptyList(),
        recentImports = emptyList(),
        protectedApps = emptyList(),
        selectedServerId = nodes.first().id,
        proxyMode = ProxyMode.Smart,
        settings = AppStateStore.defaultSettings(),
    )

    @Test
    fun probeConfigIsAFullVpnConfigWithDnsAndPassesTheGate() {
        val target = node("a")
        val config = NodeLatencyTester.buildProbeConfig(state(target, node("b")), target)
        assertNotNull(config)
        val json = JSONObject(config!!)
        // Same generator as the connection path: a full config, not a
        // bare outbounds fragment — the core DNS module (F1) is in it.
        assertTrue("probe config must carry the dns section", json.has("dns"))
        assertTrue(json.getJSONObject("dns").has("servers"))
        assertTrue("probe config must carry inbounds like a VPN config", json.has("inbounds"))
        val outbounds = json.getJSONArray("outbounds")
        assertEquals("proxy", outbounds.getJSONObject(0).getString("tag"))
        assertNull(FinalConfigGate.incompatibility(config))
    }

    @Test
    fun probeConfigRefusedByTheGateIsAProbeUnavailableNotANodeVerdict() {
        val target = node("a")
        // The 1.0.3 poison shape: a subscription override replaces the
        // proxy outbound after generation (here: mux switched on, which
        // the gate refuses). The probe must surface ProbeUnavailable.
        // (The fragment must re-state the required built-in tags —
        // ConfigOverride refuses a partial built-in replacement, which
        // would leave the base config untouched instead.)
        val poisoned = state(target, overrideJson = """{"outbounds":[{"tag":"proxy","protocol":"vless","settings":{},"mux":{"enabled":true}},{"tag":"direct","protocol":"freedom"},{"tag":"block","protocol":"blackhole"}]}""")
        try {
            NodeLatencyTester.buildProbeConfig(poisoned, target)
            fail("a gate-refused probe config must not be handed to the probe")
        } catch (expected: LatencyProbeClient.ProbeUnavailable) {
            assertTrue(expected.message.orEmpty().isNotBlank())
        }
    }

    @Test
    fun tcpResultIsDiscardedEntirely() {
        // Adjusted for the single-source rework (2026-12-06): this test
        // used to pin the F2 RC1 rule "a tcp result lands ONLY in
        // tcpLatencyMs". TCP write-back has now stopped altogether — the
        // bare-TCP producer is deleted and StateOps discards a "tcp"
        // write completely, so neither field moves and nothing is
        // stamped. (Stored legacy tcp values still parse; see the
        // round-trip test below.)
        val base = node("a").copy(latencyMs = 120, stable = true, latencyTestedAtMs = 1_000L)
        val s = state(base)
        val next = StateOps.setNodeLatencies(
            s,
            mapOf("a" to 45),
            nowMs = 2_000L,
            startedAtMs = 1_500L,
            methods = mapOf("a" to "tcp"),
        )
        val written = next.servers.single()
        assertEquals(120, written.latencyMs)
        assertTrue(written.stable)
        assertEquals(1_000L, written.latencyTestedAtMs)
        assertTrue("a TCP result must not feed the learned quality history", written.qualityHistory.samples.isEmpty())
        assertNull(written.tcpLatencyMs)
        assertEquals("", written.latencyProbeMethod)
    }

    @Test
    fun realAndTempCoreResultsWriteLatencyMsAndTheirMethod() {
        val base = node("a")
        val s = state(base)
        val real = StateOps.setNodeLatencies(s, mapOf("a" to 45), nowMs = 2_000L, startedAtMs = 1_500L, methods = mapOf("a" to NodeLatencyTester.METHOD_REAL))
            .servers.single()
        assertEquals(45, real.latencyMs)
        assertTrue(real.stable)
        assertEquals("real", real.latencyProbeMethod)
        assertEquals(1, real.qualityHistory.samples.size)
        assertNull(real.tcpLatencyMs)
        val temp = StateOps.setNodeLatency(s, "a", 60, nowMs = 2_000L, startedAtMs = 1_500L, method = NodeLatencyTester.METHOD_TEMP_CORE)
            .servers.single()
        assertEquals(60, temp.latencyMs)
        assertEquals("tempCore", temp.latencyProbeMethod)
    }

    @Test
    fun unmeasurableBatchNodeGetsNoStampAndNoVerdict() {
        val run = LatencyBatchRun()
        run.record("a", null, NodeLatencyTester.NodeUnmeasurableException("no config"), startedAtMs = 100L)
        run.record("b", 50, null, startedAtMs = 100L, method = NodeLatencyTester.METHOD_REAL)
        assertEquals(1, run.unmeasurableCount)
        assertEquals(0, run.infrastructureFailures)
        assertEquals(1, run.verdictCount())
        val stamps = run.drainStamps()
        assertEquals(setOf("b"), stamps.results.keys)
        assertEquals(mapOf("b" to "real"), stamps.methods)
        assertTrue(!run.isBatchLevelFailure())
    }

    @Test
    fun serverNodeProbeFieldsRoundTripThroughPersistence() {
        val original = node("a").copy(latencyProbeMethod = "tcp", tcpLatencyMs = 33)
        val restored = AppStateStore.parseState(AppStateStore.serializeState(state(original)))
        val node = restored.servers.single()
        assertEquals("tcp", node.latencyProbeMethod)
        assertEquals(33, node.tcpLatencyMs)
        // A save from before F2 has neither field: defaults, no loss.
        val legacyJson = AppStateStore.serializeState(state(node("a")))
        legacyJson.getJSONArray("servers").getJSONObject(0).remove("latencyProbeMethod")
        legacyJson.getJSONArray("servers").getJSONObject(0).remove("tcpLatencyMs")
        val legacy = AppStateStore.parseState(legacyJson).servers.single()
        assertEquals("", legacy.latencyProbeMethod)
        assertNull(legacy.tcpLatencyMs)
    }

    @Test
    fun probeUrlListPutsTheUserUrlFirstAndDeduplicates() {
        assertEquals(
            listOf("https://example.com/204", "http://cp.cloudflare.com/generate_204", "https://www.gstatic.com/generate_204", "https://www.google.com/generate_204", "http://cp.cloudflare.com/"),
            NodeLatencyTester.buildProbeUrls("https://example.com/204"),
        )
        // The default itself is in the fallback list: it appears once, first.
        assertEquals(
            listOf(DEFAULT_DELAY_TEST_URL, "https://www.gstatic.com/generate_204", "https://www.google.com/generate_204", "http://cp.cloudflare.com/"),
            NodeLatencyTester.buildProbeUrls(DEFAULT_DELAY_TEST_URL),
        )
    }

    @Test
    fun storedLegacyHttpDefaultMigratesToTheCurrentDefault() {
        val json = AppStateStore.serializeState(state(node("a")))
        json.getJSONObject("settings").put("delayTestUrl", LEGACY_DEFAULT_DELAY_TEST_URL)
        assertEquals(DEFAULT_DELAY_TEST_URL, AppStateStore.parseState(json).settings.delayTestUrl)
        // A genuinely custom stored URL is a user choice and stays.
        json.getJSONObject("settings").put("delayTestUrl", "https://example.com/generate_204")
        assertEquals("https://example.com/generate_204", AppStateStore.parseState(json).settings.delayTestUrl)
    }
}
