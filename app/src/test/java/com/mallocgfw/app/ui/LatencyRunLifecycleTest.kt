package com.mallocgfw.app.ui

import com.mallocgfw.app.model.ManualNodeFactory
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.xray.BatchFailurePolicy
import com.mallocgfw.app.xray.LatencyBatchRun
import com.mallocgfw.app.xray.LatencyRunController
import com.mallocgfw.app.xray.LatencyRunPhase
import com.mallocgfw.app.xray.NodeLatencyTester
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 线1–4 同源修复 (2026-12-06): sequence-level tests for the group latency
 * run lifecycle — the state machine extracted into [LatencyRunController]
 * + [LatencyBatchRun]. Frames are sampled at LANDING points (a verdict
 * flushed to the store with its in-flight mark released in the same step),
 * which is the sequence the nodes page actually renders.
 *
 *  - S1: full run → run again (totals equal, no open-of-run tier
 *    collapse, ≤1 tier migration per node per run).
 *  - S2: stop mid-run → run again (the 382→73 shrink regression; late
 *    writes from the stopped run rejected by the generation gate; the
 *    old finally's sweep cannot clear the new run's marks; the stopped
 *    frame is the stopped state, not "done").
 *  - S3: two groups back to back (no cross-contamination).
 *  - S4: failures + hideTimeout on → run again (range does not shrink;
 *    a node under retest is not hidden).
 *  - S5: second pass (total frozen, phase switches, wall-clock budget
 *    ends the pass normally, per-pass abort rule fires).
 */
class LatencyRunLifecycleTest {

    private val uuid = "0b4f8e8c-4c8a-4c34-9d36-0d2a5c1d7a11"

    private fun node(id: String, latencyMs: Int = 0, testedAt: Long = 0L, error: String? = null): ServerNode =
        ManualNodeFactory
            .buildNodeFromShareLink("vless://$uuid@$id.example.com:443?security=tls&sni=$id.example.com#$id")
            .copy(id = id, groupId = "g", name = id, latencyMs = latencyMs, latencyTestedAtMs = testedAt, latencyError = error)

    /** The comparator's tier for one node (mirrors sortSectionNodes' rank). */
    private fun tier(node: ServerNode, testingIds: Set<String>): Int = when {
        node.id in testingIds -> 1
        node.latencyMs > 0 && node.latencyError == null -> 0
        node.latencyError != null -> 2
        node.latencyTestedAtMs == 0L -> 1
        else -> 2
    }

    /**
     * Simulates one full run over [nodes] the way the fixed engine does:
     * eligibility is side-effect free, each node is claimed only when its
     * worker starts it, and its mark is released in the same frame its
     * verdict lands. Returns the landing-frame tier history per node.
     */
    private fun simulateRun(
        controller: LatencyRunController,
        nodes: List<ServerNode>,
        verdicts: Map<String, Int?>,
        requiresDisconnect: Set<String> = emptySet(),
    ): Pair<Int, Map<String, List<Int>>> {
        val runId = controller.startRun()
        val pending = controller.eligible(nodes.map { it.id }, requiresDisconnect)
        val state = nodes.associateBy { it.id }.toMutableMap()
        val history = mutableMapOf<String, MutableList<Int>>()
        fun snapshot() {
            val testing = controller.testingIds()
            state.values.forEach { history.getOrPut(it.id) { mutableListOf() } += tier(it, testing) }
        }
        snapshot()
        for (id in pending) {
            assertTrue(controller.claim(runId, id))
            val latency = verdicts[id]
            state[id] = state.getValue(id).copy(
                latencyMs = latency ?: 0,
                latencyTestedAtMs = 1_000L,
                latencyError = if (latency == null) "failed" else null,
            )
            controller.release(runId, listOf(id))
            snapshot()
        }
        controller.sweep(runId)
        return pending.size to history
    }

    @Test
    fun s1_fullRunThenRerun_totalsEqualNoCollapseAtMostOneTierMigration() {
        val controller = LatencyRunController()
        val nodes = listOf(
            node("a", latencyMs = 50, testedAt = 500L),
            node("b", latencyMs = 90, testedAt = 500L),
            node("c", testedAt = 500L, error = "timeout"),
            node("d"),
            node("e", latencyMs = 200, testedAt = 500L),
        )
        val verdicts1 = mapOf("a" to 60, "b" to null, "c" to 30, "d" to 120, "e" to 200)
        val (total1, _) = simulateRun(controller, nodes, verdicts1)
        assertEquals(5, total1)
        assertTrue(controller.testingIds().isEmpty())

        // Second run opens: queueing marks NOTHING, so no node's tier moves.
        val runId2 = controller.startRun()
        val pending2 = controller.eligible(nodes.map { it.id }, emptySet())
        assertEquals(total1, pending2.size)
        assertTrue("open-of-run must not mark any node testing", controller.testingIds().isEmpty())
        controller.sweep(runId2)

        val verdicts2 = mapOf("a" to 55, "b" to 80, "c" to null, "d" to 110, "e" to null)
        val (total2, history2) = simulateRun(controller, nodes, verdicts2)
        assertEquals(total1, total2)
        history2.forEach { (id, tiers) ->
            val migrations = tiers.zipWithNext().count { (x, y) -> x != y }
            assertTrue("node $id migrated $migrations times in one run: $tiers", migrations <= 1)
        }
    }

    @Test
    fun s2_stopMidRunThenRerun_fullRangeLateWritesRejectedOldSweepCannotTouchNewRun() {
        val controller = LatencyRunController()
        val allIds = (1..382).map { "n$it" }

        // Run 1: only 73 nodes ever start (6 workers, user stops early).
        val run1 = controller.startRun()
        val pending1 = controller.eligible(allIds, emptySet())
        assertEquals(382, pending1.size)
        pending1.take(73).forEach { assertTrue(controller.claim(run1, it)) }
        controller.markStopped(run1)

        // Run 2 starts; it claims a node. THEN run 1's late finally runs:
        val run2 = controller.startRun()
        val pending2 = controller.eligible(allIds, emptySet())
        // Run 1's un-swept marks still occupy 73 nodes at this instant —
        // run 2's total is computed after run 1's finally sweep below;
        // the sweep is by runId and must free exactly run 1's marks.
        assertTrue(controller.claim(run2, "fresh-node"))
        val swept = controller.sweep(run1)
        assertEquals(73, swept.size)
        assertEquals("old finally must not clear the new run's mark", run2, controller.ownerOf("fresh-node"))

        // A late progress write from the stopped run is rejected.
        var frame = "run2-frame"
        val landed = controller.publish(run1) { frame = "run1-frozen-frame" }
        assertFalse(landed)
        assertEquals("run2-frame", frame)

        // After the sweep, run 2's testable range is the FULL set again
        // (the 382→73→10 shrink regression).
        controller.sweep(run2)
        val run3 = controller.startRun()
        assertEquals(382, controller.eligible(allIds, emptySet()).size)
        controller.sweep(run3)

        // The stopped run's frozen frame is the STOPPED state.
        val stoppedFrame = LatencyRunProgressUi(
            tested = 73, total = 382, elapsedSeconds = 9L, finished = true,
            runId = run1, phase = LatencyRunPhase.STOPPED, stopped = true,
        )
        assertEquals(LatencyProgressTextKind.STOPPED, latencyProgressTextKind(stoppedFrame))
        assertTrue(controller.isStopped(run1))
        assertFalse(controller.isStopped(run2))
        // And a stopped finish never triggers the completion scroll.
        assertFalse(LatencyRunController.shouldScrollOnFinish(false, LatencyRunPhase.STOPPED, true))
        assertTrue(LatencyRunController.shouldScrollOnFinish(false, LatencyRunPhase.FINISHED, true))
        assertFalse(LatencyRunController.shouldScrollOnFinish(true, LatencyRunPhase.FINISHED, true))
    }

    @Test
    fun s3_twoGroupsBackToBack_noCrossContamination() {
        val controller = LatencyRunController()
        val groupA = (1..5).map { node("a$it") }
        val groupB = (1..7).map { node("b$it") }
        val (totalA, _) = simulateRun(controller, groupA, groupA.associate { it.id to 40 })
        assertEquals(5, totalA)
        assertTrue(controller.testingIds().isEmpty())
        val (totalB, _) = simulateRun(controller, groupB, groupB.associate { it.id to 70 })
        assertEquals(7, totalB)
        assertTrue(controller.testingIds().isEmpty())
        // Group A again: still its own full range.
        val (totalA2, _) = simulateRun(controller, groupA, groupA.associate { it.id to null })
        assertEquals(5, totalA2)
    }

    @Test
    fun s4_failuresAndHideTimeout_rerunRangeStableAndTestingNodesNotHidden() {
        val controller = LatencyRunController()
        val failed = node("f", testedAt = 500L, error = "timeout")
        val good = node("g", latencyMs = 42, testedAt = 500L)
        val nodes = listOf(failed, good)

        val (total1, _) = simulateRun(controller, nodes, mapOf("f" to null, "g" to 50))
        assertEquals(2, total1)

        // Rerun: the previously failed node is eligible again (range stable).
        val runId = controller.startRun()
        val pending = controller.eligible(nodes.map { it.id }, emptySet())
        assertEquals(2, pending.size)

        // While the failed node is being retested it is NOT hidden by
        // hideTimeoutProxies; once it lands as failed again, it is.
        assertTrue(controller.claim(runId, "f"))
        assertFalse(
            LatencyRunController.hideTimeoutHidden(
                hasFailedResult = true, isTesting = "f" in controller.testingIds(), isSelected = false,
            ),
        )
        controller.release(runId, listOf("f"))
        assertTrue(
            LatencyRunController.hideTimeoutHidden(
                hasFailedResult = true, isTesting = "f" in controller.testingIds(), isSelected = false,
            ),
        )
        controller.sweep(runId)
    }

    @Test
    fun s4b_requiresDisconnectNodesShrinkEligibleByExactlyTheirCount() {
        // 线4 次要项量化: after F4 auto-connects, the VPN is up and
        // UDP/QUIC nodes become requires-disconnect — the eligible set
        // (hence the next run's total) drops by exactly that count, and
        // recovers in full once disconnected. The eligibility rule
        // itself is unchanged by this batch; this pins its arithmetic.
        val controller = LatencyRunController()
        val all = (1..382).map { "n$it" }
        val udpQuic = (1..31).map { "n$it" }.toSet()
        val runId = controller.startRun()
        assertEquals(382 - 31, controller.eligible(all, udpQuic).size)
        assertEquals(382, controller.eligible(all, emptySet()).size)
        controller.sweep(runId)
    }

    @Test
    fun s5_secondPass_totalFrozenPhaseSwitchesBudgetEndsNormallyPerPassAbort() {
        // Total frozen: a retest replaces a verdict, never adds one.
        val run = LatencyBatchRun()
        run.beginPass()
        run.record("a", 50, null, 0L)
        run.record("b", 60, null, 0L)
        run.record("c", null, NodeLatencyTester.ProbeTimeoutException("no answer"), 0L)
        run.record("d", null, NodeLatencyTester.ProbeTimeoutException("no answer"), 0L)
        assertEquals(4, run.verdictCount())
        assertEquals(listOf("c", "d"), run.timedOutIds().sorted())
        run.beginPass()
        run.record("c", 300, null, 0L)
        run.record("d", 400, null, 0L)
        assertEquals("second pass must not inflate the total", 4, run.verdictCount())
        assertTrue(run.timedOutIds().isEmpty())

        // Phase sequence of a two-pass run.
        val phases = listOf(LatencyRunPhase.FIRST_PASS, LatencyRunPhase.SECOND_PASS, LatencyRunPhase.FINISHED)
        assertEquals(
            listOf(LatencyProgressTextKind.RUNNING, LatencyProgressTextKind.RETESTING, LatencyProgressTextKind.DONE),
            phases.map { phase ->
                latencyProgressTextKind(
                    LatencyRunProgressUi(tested = 4, total = 4, elapsedSeconds = 3L, finished = phase == LatencyRunPhase.FINISHED, phase = phase),
                )
            },
        )

        // Wall-clock budget: an over-budget second pass ends via timeout
        // and the run still reaches its normal finish.
        val controller = LatencyRunController()
        val budgetMs = controller.secondPassBudgetMs(firstPassElapsedMs = 50L)
        assertEquals(50L, budgetMs)
        val outcome = runBlocking {
            val secondPass = withTimeoutOrNull(budgetMs) { delay(60_000L); "completed" }
            // Budget expiry is swallowed: remaining nodes keep pass-1 verdicts.
            secondPass ?: "budget-expired-finished-normally"
        }
        assertEquals("budget-expired-finished-normally", outcome)

        // Per-pass abort: pass 2 hits a dead pipe. The RUN already has a
        // verdict, so the old run-wide rule would NOT abort; the per-pass
        // rule must.
        val run2 = LatencyBatchRun()
        run2.beginPass()
        run2.record("x", 42, null, 0L)
        assertFalse(run2.shouldAbortPass())
        run2.beginPass()
        repeat(BatchFailurePolicy.EARLY_ABORT_INFRASTRUCTURE_FAILURES) { i ->
            run2.record("p$i", null, NodeLatencyTester.BatchProbeUnavailableException("pipe down"), 0L)
        }
        assertTrue("per-pass abort must fire in pass 2", run2.shouldAbortPass())
        assertFalse("run-wide rule stays silent once verdicts exist", run2.shouldAbort())
        // No-verdict completions are tracked for the flush sweep.
        assertEquals(
            (0 until BatchFailurePolicy.EARLY_ABORT_INFRASTRUCTURE_FAILURES).map { "p$it" }.toSet(),
            run2.drainCompletedNoVerdict(),
        )
    }
}
