package com.mallocgfw.app.xray

/**
 * When a batch latency run stops being a set of node verdicts and becomes
 * a failure of the measurement infrastructure itself.
 *
 * The probe pipe (the :probe process and its libXray batch call) either
 * works or it doesn't: if it fails, EVERY node in the run fails the same
 * way without ever being probed. Recording those as per-node "failed"
 * results poisons the node list (and the learned quality history) with
 * verdicts that were never measured — the 1.0.3 field report: one tap on
 * a 192-node subscription, every node stamped failed except the connected
 * one, whose fresher service-side result the B-F2 freshness guard
 * happened to protect. These rules keep infrastructure failures out of
 * the per-node results: the run aborts early and surfaces one
 * batch-level failure instead.
 */
internal object BatchFailurePolicy {
    /**
     * Infrastructure failures tolerated before the sweep gives up: with
     * zero real verdicts after this many, the pipe is not coming back
     * within this run, and grinding through the remaining nodes would
     * only waste their per-request deadlines.
     */
    const val EARLY_ABORT_INFRASTRUCTURE_FAILURES = 8

    /** A failure that says nothing about the node: the probe never ran. */
    fun isInfrastructureFailure(error: Throwable?): Boolean =
        error is NodeLatencyTester.BatchProbeUnavailableException

    /**
     * F2: this one node couldn't be measured at all (no probe config,
     * gate refusal, no real probe) — it is skipped, not failed, and it
     * does not count towards the batch-level pipe failure either: other
     * nodes may still measure fine.
     */
    fun isUnmeasurable(error: Throwable?): Boolean =
        error is NodeLatencyTester.NodeUnmeasurableException

    /** Stop starting new probes: the pipe is down and nothing has been measured yet. */
    fun shouldAbort(infrastructureFailures: Int, realVerdicts: Int): Boolean =
        realVerdicts == 0 && infrastructureFailures >= EARLY_ABORT_INFRASTRUCTURE_FAILURES

    /**
     * 线1 fix (2026-12-06): the abort rule is PER PASS. The old run-wide
     * form required the whole run to have zero verdicts, so in the second
     * pass (entered only when pass 1 produced timeouts, i.e. verdicts
     * exist) it could never fire and a dead pipe dragged the retry pass
     * for minutes. A pass aborts when IT has produced no new verdict and
     * IT has eaten [EARLY_ABORT_INFRASTRUCTURE_FAILURES] pipe failures.
     */
    fun shouldAbortPass(passInfrastructureFailures: Int, passNewVerdicts: Int): Boolean =
        passNewVerdicts == 0 && passInfrastructureFailures >= EARLY_ABORT_INFRASTRUCTURE_FAILURES

    /** The run as a whole failed: probes were attempted, infrastructure ate all of them. */
    fun isBatchLevelFailure(infrastructureFailures: Int, realVerdicts: Int): Boolean =
        infrastructureFailures > 0 && realVerdicts == 0
}

/**
 * The bookkeeping of one group latency run: which nodes got a real
 * verdict (a latency, or a failure the probe actually produced), which
 * are still owed a state stamp, and which probes never ran because the
 * probe pipe failed.
 *
 * Only real verdicts are ever stamped onto nodes ([drainStamps]);
 * infrastructure failures are counted, never stamped — a node whose
 * probe never ran keeps its previous state instead of being marked
 * "failed". All methods are safe to call from the run's worker
 * coroutines and its flush coroutine at once.
 */
/** Which stage of a group latency run the progress line is describing. */
internal enum class LatencyRunPhase { FIRST_PASS, SECOND_PASS, FINISHED, STOPPED }

internal class LatencyBatchRun {
    /** Results waiting to be written to the node store. */
    data class Stamps(
        val results: Map<String, Int?>,
        val errors: Map<String, String?>,
        val startedAtMs: Map<String, Long>,
        /** F2 (RC1): the probe method per node id, for method-aware write-back in StateOps. */
        val methods: Map<String, String> = emptyMap(),
    ) {
        val isEmpty: Boolean get() = results.isEmpty()
    }

    private val lock = Any()

    // Latest real verdict per node (never cleared during the run).
    private val latest = mutableMapOf<String, Int?>()
    private val timedOut = mutableSetOf<String>()

    // Verdicts not yet flushed to the store.
    private val pendingResults = mutableMapOf<String, Int?>()
    private val pendingErrors = mutableMapOf<String, String?>()
    private val pendingStartedAt = mutableMapOf<String, Long>()
    private val pendingMethods = mutableMapOf<String, String>()

    var infrastructureFailures: Int = 0
        private set

    // 线1/线4 fix: per-pass accounting (reset by [beginPass]) and the set
    // of nodes whose probe FINISHED this run without a stampable verdict
    // (infrastructure failure / unmeasurable). Their in-flight marks are
    // released by the flush sweep ([drainCompleted]) — without this set
    // a no-verdict completion had no release point at all.
    private var passInfrastructureFailures = 0
    private var passNewVerdicts = 0
    private val completedNoVerdict = mutableSetOf<String>()

    /** Starts a new pass: per-pass abort accounting resets. */
    fun beginPass() {
        synchronized(lock) {
            passInfrastructureFailures = 0
            passNewVerdicts = 0
        }
    }

    /** This pass alone should stop starting probes (see [BatchFailurePolicy.shouldAbortPass]). */
    fun shouldAbortPass(): Boolean = synchronized(lock) {
        BatchFailurePolicy.shouldAbortPass(passInfrastructureFailures, passNewVerdicts)
    }

    /** Nodes whose probe finished without a verdict since the last drain. */
    fun drainCompletedNoVerdict(): Set<String> = synchronized(lock) {
        val done = completedNoVerdict.toSet()
        completedNoVerdict.clear()
        done
    }

    /** F2: nodes skipped as unmeasurable this run (no verdict, no stamp). */
    var unmeasurableCount: Int = 0
        private set

    /**
     * Records one node's outcome. [latency] non-null is a measured
     * latency; a null latency with a real probe error is a measured
     * failure; an infrastructure failure (see [BatchFailurePolicy]) is
     * counted and otherwise ignored — no verdict, no stamp.
     */
    fun record(nodeId: String, latency: Int?, error: Throwable?, startedAtMs: Long, method: String = "") {
        synchronized(lock) {
            if (BatchFailurePolicy.isInfrastructureFailure(error)) {
                infrastructureFailures++
                passInfrastructureFailures++
                completedNoVerdict += nodeId
                return
            }
            if (BatchFailurePolicy.isUnmeasurable(error)) {
                unmeasurableCount++
                completedNoVerdict += nodeId
                return
            }
            passNewVerdicts++
            latest[nodeId] = latency
            pendingResults[nodeId] = latency
            pendingStartedAt[nodeId] = startedAtMs
            if (method.isNotBlank()) pendingMethods[nodeId] = method else pendingMethods.remove(nodeId)
            if (latency != null) {
                pendingErrors.remove(nodeId)
                timedOut.remove(nodeId)
            } else {
                val reason = error?.message?.take(200)
                if (reason != null) pendingErrors[nodeId] = reason
                if (NodeLatencyTester.isTimeoutFailure(error)) timedOut += nodeId else timedOut.remove(nodeId)
            }
        }
    }

    /** Takes the stamps accumulated since the last drain (for one batched state edit). */
    fun drainStamps(): Stamps = synchronized(lock) {
        val stamps = Stamps(pendingResults.toMap(), pendingErrors.toMap(), pendingStartedAt.toMap(), pendingMethods.toMap())
        pendingResults.clear()
        pendingErrors.clear()
        pendingStartedAt.clear()
        pendingMethods.clear()
        stamps
    }

    /** Stamps still waiting for a flush. */
    fun pendingCount(): Int = synchronized(lock) { pendingResults.size }

    /** Nodes with a real verdict so far (measured or genuinely failed). */
    fun verdictCount(): Int = synchronized(lock) { latest.size }

    /** Nodes this run measured with a real latency (> 0), latest verdict per node. */
    fun successfulIds(): Set<String> = synchronized(lock) {
        latest.filterValues { it != null && it > 0 }.keys.toSet()
    }

    /** Nodes whose latest verdict is a failure. */
    fun failedCount(): Int = synchronized(lock) { latest.count { it.value == null } }

    /** Ids whose latest verdict is a timeout failure (worth one longer retry pass). */
    fun timedOutIds(): List<String> = synchronized(lock) { timedOut.toList() }

    /** True when the sweep should stop starting new probes (see [BatchFailurePolicy.shouldAbort]). */
    fun shouldAbort(): Boolean =
        BatchFailurePolicy.shouldAbort(infrastructureFailures, verdictCount())

    /** True when the run produced no verdict at all because the probe pipe failed. */
    fun isBatchLevelFailure(): Boolean =
        BatchFailurePolicy.isBatchLevelFailure(infrastructureFailures, verdictCount())
}
