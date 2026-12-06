package com.mallocgfw.app.xray

import com.mallocgfw.app.model.ImportParser
import com.mallocgfw.app.model.NodeCompatibility
import com.mallocgfw.app.model.ServerNode
import java.util.Base64
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Regression for the 1.0.3 field failure "batch latency test fails every
 * node": a 192-node subscription was batch-tested and every node came
 * back stamped "failed" except the connected one (whose fresher
 * service-side result the freshness guard protected).
 *
 * The fixture is a synthetic subscription in the real one's shape
 * (100+ nodes, mostly unreachable documentation-range addresses, a block
 * of well-formed REALITY nodes, and the problem-1 shape — REALITY over
 * an unsupported transport — as known-bad members). It pins the batch
 * chain's four invariants:
 *
 *  1. a batch run finishes in bounded steps even when the probe pipe is
 *     down (the run aborts instead of grinding through every node);
 *  2. a reachable node is measured and stamped with its latency;
 *  3. one bad member never poisons the batch — REALITY×WS members are
 *     excluded when probe configs are generated, before any batching;
 *  4. an infrastructure-level failure (the probe process couldn't run)
 *     is a batch-level failure: nodes that were never probed are NOT
 *     stamped "failed".
 */
class BatchProbeChainTest {
    private val uuid = "11111111-2222-3333-4444-555555555555"

    /** A syntactically valid 32-byte REALITY public key (base64url of bytes 0..31). */
    private val realityKey = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8"

    private fun b64(text: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(text.toByteArray(Charsets.UTF_8))

    /** The fixture links; members are identified by their #name after import. */
    private class Fixture(val links: List<String>)

    private fun fixture(): Fixture {
        val links = mutableListOf<String>()
        // Bulk: unreachable VLESS/TLS/TCP nodes on documentation addresses.
        repeat(90) { i ->
            links += "vless://$uuid@192.0.2.${(i % 250) + 1}:443?encryption=none&security=tls&sni=node$i.example.com&fp=chrome&type=tcp#bulk-$i"
        }
        // Well-formed REALITY over TCP (the shape that must measure fine).
        repeat(10) { i ->
            links += "vless://$uuid@198.51.100.${10 + i}:443?encryption=none&security=reality&pbk=$realityKey&fp=chrome&sni=cdn.example.com&sid=0123abcd&type=tcp&flow=xtls-rprx-vision#reality-tcp-$i"
        }
        // Well-formed REALITY over gRPC.
        repeat(2) { i ->
            links += "vless://$uuid@198.51.100.${30 + i}:443?encryption=none&security=reality&pbk=$realityKey&fp=chrome&sni=cdn.example.com&sid=0123abcd&type=grpc&serviceName=svc#reality-grpc-$i"
        }
        // The problem-1 shape: REALITY over WebSocket — the core refuses
        // the combination outright, so these members must never reach a
        // probe batch.
        repeat(3) { i ->
            links += "vless://$uuid@203.0.113.${40 + i}:443?encryption=none&security=reality&pbk=$realityKey&fp=chrome&sni=cdn.example.com&sid=0123abcd&type=ws&path=%2Fws#reality-ws-bad-$i"
        }
        // Assorted other protocols, all unreachable.
        repeat(5) { i ->
            links += "vless://$uuid@192.0.2.${60 + i}:443?encryption=none&security=tls&sni=ws$i.example.com&fp=chrome&type=ws&host=ws$i.example.com&path=%2F#tls-ws-$i"
        }
        repeat(5) { i ->
            links += "ss://${b64("aes-256-gcm:password-$i")}@192.0.2.${70 + i}:8388#ss-$i"
        }
        repeat(3) { i ->
            val vmess = """{"v":"2","ps":"vmess-$i","add":"192.0.2.${80 + i}","port":"443","id":"$uuid","aid":"0","scy":"auto","net":"ws","type":"none","host":"vm$i.example.com","path":"/","tls":"tls","sni":"vm$i.example.com"}"""
            links += "vmess://${b64(vmess)}"
        }
        repeat(2) { i ->
            links += "trojan://password-$i@192.0.2.${90 + i}:443?security=tls&sni=tr$i.example.com&type=tcp#trojan-$i"
        }
        repeat(2) { i ->
            links += "hy2://password-$i@192.0.2.${100 + i}:443?sni=hy$i.example.com#hy2-$i"
        }
        return Fixture(links)
    }

    /**
     * Parses the fixture through the app's real import path
     * (ImportParser.buildPreview, the subscription/paste entry point) —
     * not the manual-node factory, whose draft validation rejects the
     * bad members outright. Subscription import keeps them (its vless
     * parser never runs the draft gate), which is exactly how the real
     * subscription's REALITY×WS members reached the nodes page.
     */
    private fun parsedNodes(fixture: Fixture): List<ServerNode> =
        runBlocking { ImportParser.buildPreview(fixture.links.joinToString("\n")) }.nodes

    // ---- invariant 3: bad members are excluded at config generation ----

    @Test
    fun badRealityMembersNeverEnterAProbeBatch() {
        val fixture = fixture()
        val nodes = parsedNodes(fixture)
        assertTrue("fixture must be subscription-scale, was ${nodes.size}", nodes.size >= 100)
        val badNodes = nodes.filter { it.name.contains("reality-ws-bad") }
        assertEquals("all three bad members survive subscription import", 3, badNodes.size)
        var probeEligible = 0
        nodes.forEach { node ->
            val config = XrayConfigFactory.buildProbeOutbounds(node, nodes)
            if (node in badNodes) {
                assertNotNull("bad member ${node.name} must be flagged incompatible", NodeCompatibility.coreIncompatibility(node))
                assertNull("bad member ${node.name} must not produce a probe config", config)
            } else if (config != null) {
                probeEligible++
            }
        }
        // The batch input is the eligible majority — the bad members are
        // out before coalescing/batching ever sees them.
        assertTrue("most of the subscription stays probe-eligible, was $probeEligible", probeEligible >= 100)
    }

    @Test
    fun wellFormedRealityNodesProduceRealityProbeConfigs() {
        val fixture = fixture()
        val nodes = parsedNodes(fixture)
        val realityTcpNodes = nodes.filter { it.name.contains("reality-tcp") }
        assertEquals(10, realityTcpNodes.size)
        realityTcpNodes.forEach { node ->
            val config = XrayConfigFactory.buildProbeOutbounds(node, nodes)
            assertNotNull("well-formed REALITY/TCP node ${node.name} must be probe-eligible", config)
            val stream = JSONObject(config!!).getJSONArray("outbounds").getJSONObject(0).getJSONObject("streamSettings")
            assertEquals("reality", stream.getString("security"))
            assertEquals("tcp", stream.getString("network"))
        }
    }

    // ---- invariants 2 + 4: verdict accounting ----

    @Test
    fun measuredNodesAreStampedAndInfrastructureFailuresAreNot() {
        val run = LatencyBatchRun()
        // One reachable node, one genuinely dead node (the probe ran and
        // timed out), and a run of nodes the pipe never reached.
        run.record("reachable", 265, null, startedAtMs = 1_000L)
        run.record("dead", null, NodeLatencyTester.ProbeTimeoutException("no answer"), startedAtMs = 1_001L)
        repeat(20) { i ->
            run.record("unprobed-$i", null, NodeLatencyTester.BatchProbeUnavailableException("pipe down"), startedAtMs = 1_002L + i)
        }
        val stamps = run.drainStamps()
        assertEquals(265, stamps.results["reachable"])
        assertTrue("dead node is a real verdict and is stamped failed", stamps.results.containsKey("dead"))
        assertNull(stamps.results["dead"])
        assertEquals("only real verdicts are stamped", 2, stamps.results.size)
        assertEquals(2, run.verdictCount())
        assertEquals(1, run.failedCount())
        assertEquals(20, run.infrastructureFailures)
        // Real verdicts exist, so this is not a batch-level failure.
        assertFalse(run.isBatchLevelFailure())
        assertEquals(listOf("dead"), run.timedOutIds())
    }

    @Test
    fun aSecondPassSuccessClearsTheTimeoutMark() {
        val run = LatencyBatchRun()
        run.record("slow", null, NodeLatencyTester.ProbeTimeoutException("no answer"), startedAtMs = 1_000L)
        assertEquals(listOf("slow"), run.timedOutIds())
        run.record("slow", 480, null, startedAtMs = 2_000L)
        assertTrue(run.timedOutIds().isEmpty())
        assertEquals(480, run.drainStamps().results["slow"])
        assertEquals(0, run.failedCount())
    }

    // ---- invariants 1 + 4: a dead pipe aborts the run, batch-level ----

    @Test
    fun aDeadProbePipeAbortsTheRunWithoutStampingAnyNode() {
        val fixture = fixture()
        val nodes = parsedNodes(fixture)
        val run = LatencyBatchRun()
        // Simulate the group run's worker loop over the whole fixture
        // with a permanently unavailable probe pipe: every measurement
        // comes back as an infrastructure failure.
        var attempted = 0
        for (node in nodes) {
            if (run.shouldAbort()) break
            attempted++
            run.record(node.id, null, NodeLatencyTester.BatchProbeUnavailableException("pipe down"), startedAtMs = 1_000L + attempted)
        }
        assertTrue("the run must abort early, attempted $attempted of ${nodes.size}", attempted < nodes.size)
        assertEquals(BatchFailurePolicy.EARLY_ABORT_INFRASTRUCTURE_FAILURES, attempted)
        assertTrue("no verdicts were produced", run.verdictCount() == 0)
        assertTrue("nothing may be stamped onto nodes", run.drainStamps().isEmpty)
        assertTrue("the failure is the batch's, not the nodes'", run.isBatchLevelFailure())
    }

    @Test
    fun aWholeBatchTransportFailureIsAnInfrastructureFailure() {
        // libXray refusing the whole pingBatch call (merged core couldn't
        // start, probe process died, …) surfaces as ProbeUnavailable from
        // the client's parse — the transport-level signal the tester
        // converts into BatchProbeUnavailableException in batch mode.
        try {
            LatencyProbeClient.parse("""{"success":false,"error":"failed to start ping batch instance"}""", 3)
            fail("a whole-batch refusal must not parse as per-node results")
        } catch (expected: LatencyProbeClient.ProbeUnavailable) {
            assertNotNull(expected.message)
        }
        // And the policy only treats the batch-typed failure as
        // infrastructure: ordinary probe verdicts are not.
        assertTrue(BatchFailurePolicy.isInfrastructureFailure(NodeLatencyTester.BatchProbeUnavailableException("pipe down")))
        assertFalse(BatchFailurePolicy.isInfrastructureFailure(NodeLatencyTester.ProbeTimeoutException("no answer")))
        assertFalse(BatchFailurePolicy.isInfrastructureFailure(IllegalStateException("request through the node failed")))
        assertFalse(BatchFailurePolicy.isInfrastructureFailure(null))
    }
}
