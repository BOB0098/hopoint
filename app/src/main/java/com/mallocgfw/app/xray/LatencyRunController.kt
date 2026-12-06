package com.mallocgfw.app.xray

/**
 * 线1–4 同源修复 (2026-12-06): the group latency run's lifecycle controller.
 *
 * Pure, injectable state machine for one-at-a-time group latency runs —
 * the run-generation discipline the old code lacked (CoreGenerationGuard
 * and SpeedTestArbiter already had theirs; the progress line, the flush
 * loop and the in-flight marks did not):
 *
 *  - Every run gets a monotonically increasing [runId]. Progress writes go
 *    through [publish], which drops writes from any run that is no longer
 *    current — a stopped run's late flush/finally can never overwrite the
 *    next run's small elapsed/count with its own frozen large ones.
 *  - In-flight marks are OWNED by a runId ([claim]/[release]/[sweep]).
 *    Queueing a node never marks it; a worker claims a node only when it
 *    actually starts measuring it, and the mark is released only after
 *    the node's verdict has been flushed to the store (claim-on-start,
 *    release-on-land). A run's finally sweeps only its OWN marks, so it
 *    can never clear a newer run's marks — the 382→73→10 shrink came
 *    from un-swept queue marks being re-rejected as "already in flight"
 *    by the next run.
 *  - [markStopped] remembers which run the user stopped: that run's
 *    frozen frame is the stopped state (not "done"), and it must not
 *    trigger auto-connect / failover side effects.
 *  - The second pass has a wall-clock budget equal to the first pass's
 *    actual elapsed time ([secondPassBudgetMs]); the run total is frozen
 *    at the first pass's pending count and the second pass never adds
 *    to it (see LatencyBatchRun: a retest replaces a verdict).
 */
internal class LatencyRunController {

    private val lock = Any()
    private var nextRunId = 0L

    /** The run that currently owns progress publishing and in-flight marks. */
    var currentRunId: Long = 0L
        private set

    private val markOwners = mutableMapOf<String, Long>()
    private val stoppedRunIds = mutableSetOf<Long>()

    /** Starts a new run generation; every older run instantly loses publish rights. */
    fun startRun(): Long = synchronized(lock) {
        currentRunId = ++nextRunId
        currentRunId
    }

    fun isCurrent(runId: Long): Boolean = synchronized(lock) { runId != 0L && runId == currentRunId }

    /**
     * The single publish gate for run progress: [write] runs only while
     * [runId] is still the current run. Returns whether the write landed.
     */
    fun publish(runId: Long, write: () -> Unit): Boolean = synchronized(lock) {
        // QA-H-02 (2026-12-06): the check and the write must be one atomic
        // critical section. Previously isCurrent() took and RELEASED the lock
        // before write() ran; an invalidate() landing in that gap could let a
        // deleted run's frozen frame be written back after its generation had
        // already been retired. Reading currentRunId directly under the same
        // lock (re-entrant synchronized) closes the gap without changing the
        // gate semantics: runId 0 and any non-current run are still rejected.
        if (runId == 0L || runId != currentRunId) return@synchronized false
        write()
        true
    }

    /**
     * Queue-stage eligibility with NO side effects: a node is eligible
     * when no run owns its in-flight mark and it does not require a
     * disconnect to test. Nothing is marked here — marking happens in
     * [claim] when a worker actually starts the node.
     */
    fun eligible(candidateIds: List<String>, requiresDisconnectIds: Set<String>): List<String> =
        synchronized(lock) {
            candidateIds.filter { it !in markOwners && it !in requiresDisconnectIds }
        }

    /** Worker-start claim: marks [nodeId] as testing, owned by [runId]. */
    fun claim(runId: Long, nodeId: String): Boolean = synchronized(lock) {
        // QA-H-03 (2026-12-06): a late worker from a retired run must not
        // claim a node out from under the current run. Without this gate a
        // stale run's in-flight mark could occupy a node the new run needs,
        // then be swept/owned by the wrong generation. Same rule as publish:
        // runId 0 and any non-current run cannot claim.
        if (runId == 0L || runId != currentRunId) return false
        val owner = markOwners[nodeId]
        if (owner != null && owner != runId) return false
        markOwners[nodeId] = runId
        true
    }

    fun ownerOf(nodeId: String): Long? = synchronized(lock) { markOwners[nodeId] }

    /** Releases marks owned by [runId] only (called after their verdicts land). */
    fun release(runId: Long, nodeIds: Collection<String>) {
        synchronized(lock) {
            nodeIds.forEach { if (markOwners[it] == runId) markOwners.remove(it) }
        }
    }

    /**
     * Finally-sweep: removes every mark still owned by [runId] (queued
     * nodes that never started, nodes whose probe was cancelled mid-way)
     * and returns them. Marks owned by a NEWER run are untouched.
     */
    fun sweep(runId: Long): Set<String> = synchronized(lock) {
        val mine = markOwners.filterValues { it == runId }.keys.toSet()
        mine.forEach { markOwners.remove(it) }
        mine
    }

    fun testingIds(): Set<String> = synchronized(lock) { markOwners.keys.toSet() }

    fun markStopped(runId: Long) {
        synchronized(lock) { if (runId != 0L) stoppedRunIds += runId }
    }

    fun isStopped(runId: Long): Boolean = synchronized(lock) { runId in stoppedRunIds }

    // ── 生命周期批次 (2026-12-06): attach-or-start + invalidation ──
    //
    // The group latency run is started from more than one place (the
    // nodes page's one-tap effect replays an already-handled nonce on
    // page re-entry; the user can switch groups mid-run). The entry
    // must ATTACH to the in-flight run instead of opening a new
    // generation over it, and deleting the group under test must
    // invalidate the run outright. [tryStartRun] is the single
    // decision point; [invalidate] is the deletion channel.

    private var runInFlight = false
    private var inFlightPendingIds: Set<String> = emptySet()

    /**
     * Opens a new run generation over [pendingIds] and returns its
     * runId, or returns null when a run is already in flight — the
     * caller then attaches to the existing run (no new runId, no Job
     * overwrite, no first-frame reset).
     */
    fun tryStartRun(pendingIds: Set<String>): Long? = synchronized(lock) {
        if (runInFlight) return null
        runInFlight = true
        inFlightPendingIds = pendingIds
        currentRunId = ++nextRunId
        currentRunId
    }

    fun isRunInFlight(): Boolean = synchronized(lock) { runInFlight }

    /** The pending set of the in-flight run (empty when none). */
    fun inFlightPendingIds(): Set<String> = synchronized(lock) { inFlightPendingIds }

    /** Marks [runId] finished: the next [tryStartRun] may open a run. */
    fun endRun(runId: Long) {
        synchronized(lock) {
            if (runId == currentRunId) {
                runInFlight = false
                inFlightPendingIds = emptySet()
            }
        }
    }

    /**
     * Invalidates the current generation (its runId loses publish
     * rights forever), drops every in-flight mark and the stopped
     * memory, and frees the start slot — the deletion收口 for a group
     * (or node) that disappears under a run.
     */
    fun invalidate() {
        synchronized(lock) {
            // A fresh phantom generation takes over: the invalidated
            // runId can never be current again, so its late publish /
            // finally writes are dropped at the gate, and no frame it
            // produced can be resurrected.
            currentRunId = ++nextRunId
            runInFlight = false
            inFlightPendingIds = emptySet()
            markOwners.clear()
            stoppedRunIds.clear()
        }
    }

    /** Wall-clock budget for the second (retry) pass: the first pass's actual elapsed time. */
    fun secondPassBudgetMs(firstPassElapsedMs: Long): Long = firstPassElapsedMs.coerceAtLeast(0L)

    companion object {
        /**
         * The completion scroll on the nodes page fires only on a natural
         * finish transition — never for a user-stopped run and never for
         * the between-passes instant when the testing set is momentarily
         * empty.
         */
        fun shouldScrollOnFinish(previousFinished: Boolean, phase: LatencyRunPhase, finished: Boolean): Boolean =
            finished && !previousFinished && phase == LatencyRunPhase.FINISHED

        /**
         * hideTimeoutProxies display rule: a failed node is hidden only
         * when it is not selected and not currently being (re)tested — a
         * node under test stays visible so its new verdict can land in
         * view instead of the card vanishing and popping back.
         */
        fun hideTimeoutHidden(hasFailedResult: Boolean, isTesting: Boolean, isSelected: Boolean): Boolean =
            hasFailedResult && !isTesting && !isSelected
    }
}
