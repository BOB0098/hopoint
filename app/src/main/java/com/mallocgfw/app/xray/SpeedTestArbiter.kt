package com.mallocgfw.app.xray

import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlin.coroutines.CoroutineContext

/**
 * B-F2: who is asking for a speed test. The arbiter keys its lease on the
 * owner so a cancellation or a skip decision can name the run it belongs
 * to, and so background owners can be told to yield instead of queueing.
 */
enum class SpeedTestOwner {
    UI,
    AUTO_SELECT,
    HEARTBEAT,
    MONITOR,
    DIAGNOSTICS,
    MCP,
    CORE_API,
    SERVICE,
}

/** B-F2: what kind of measurement a lease covers. */
enum class ArbiterKind {
    LATENCY,
    DOWNLOAD,
    MIXED,
    SERVICE_SPEED,
}

/**
 * Thrown by a background measurement that the arbiter turned away because
 * another run already holds the slot. Callers treat it as "skip this
 * round", never as a node failure: no result is recorded for it.
 */
class SpeedTestSkippedException(message: String) : IllegalStateException(message)

/**
 * The process-wide speed-test gate (B-F2).
 *
 * Before this gate, mutual exclusion lived only inside the UI composable
 * (`speedTestBlocker` in MallocGfwApp): the auto-select runner, the VPN
 * service heartbeat, the node monitor, diagnostics, the MCP tools and the
 * CoreApi all called the testers directly, so a latency round, a download
 * round and a heartbeat could pile onto the one probe core at once — the
 * probes queued behind the probe core's own lock, the wait counted against
 * their timeout budgets, and the distorted results were saved as if they
 * were measurements. Downloads additionally queued on a bare Mutex with
 * no bound.
 *
 * The gate is a *run-level* lease, not a per-probe lock: one lease covers
 * a whole entry point's run (a UI group test, one auto-select round, one
 * monitor round, one heartbeat probe, one MCP batch). Probes inside the
 * run run under the run's lease — the lease travels in the coroutine
 * context ([LeaseElement]), so the parallel workers of a batch share it
 * instead of serialising against each other, while a second entry point
 * either queues behind the run (foreground owners, bounded by the
 * caller's own cancellation/timeout) or yields (background owners:
 * heartbeat and monitor skip the round). This is also what bounds the
 * download Mutex in [NodeSpeedTester]: only one run exists at a time, so
 * a download can only ever wait behind the downloads of its own run.
 *
 * Every lease registers a cancellation handle ([attachJob]); cancelling
 * a lease cancels only the job that run attached, never a neighbour's.
 *
 * [inFlight] is the single source the runtime store mirrors (see
 * [SpeedTestArbiter.bindRuntimeStore]): it flips true when the first
 * lease is taken and false when it is released, so
 * `XrayCoreApi.statistics()` reports probe activity truthfully instead
 * of the old always-false value.
 */
class SpeedTestGate {
    /** One run's claim on the probe machinery. [startedAtMs] is when the slot was granted — the measurement's start, for freshness checks. */
    data class Lease(
        val id: Long,
        val owner: SpeedTestOwner,
        val kind: ArbiterKind,
        val startedAtMs: Long,
    )

    /** Carries the run's [Lease] in the coroutine context so nested probes share it. */
    class LeaseElement(val lease: Lease) : CoroutineContext.Element {
        override val key: CoroutineContext.Key<*> get() = Key
        companion object Key : CoroutineContext.Key<LeaseElement>
    }

    private val turnMutex = Mutex()
    private val nextId = AtomicLong(1L)

    @Volatile
    private var active: Lease? = null

    private val jobs = mutableMapOf<Long, Job>()

    private val _inFlight = MutableStateFlow(false)
    val inFlight: StateFlow<Boolean> = _inFlight.asStateFlow()

    private val _activeLease = MutableStateFlow<Lease?>(null)
    val activeLease: StateFlow<Lease?> = _activeLease.asStateFlow()

    /** Notified on every in-flight transition; the production binding mirrors it into VpnRuntimeStore. */
    @Volatile
    var onInFlightChanged: ((Boolean) -> Unit)? = null

    fun isBusy(): Boolean = active != null

    fun currentLease(): Lease? = active

    /**
     * Takes the slot, queueing behind the run in progress. The wait is
     * the caller's own coroutine: cancelling it (or timing it out)
     * leaves the queue, so no caller waits without a bound it chose.
     */
    suspend fun acquire(owner: SpeedTestOwner, kind: ArbiterKind, nowMs: Long = System.currentTimeMillis()): Lease {
        turnMutex.lock()
        val lease = Lease(nextId.getAndIncrement(), owner, kind, nowMs)
        active = lease
        publish()
        return lease
    }

    /** Takes the slot only if it is free; null means another run owns it (background yield). */
    fun tryAcquire(owner: SpeedTestOwner, kind: ArbiterKind, nowMs: Long = System.currentTimeMillis()): Lease? {
        if (!turnMutex.tryLock()) return null
        val lease = Lease(nextId.getAndIncrement(), owner, kind, nowMs)
        active = lease
        publish()
        return lease
    }

    /** Releases [lease]; releasing a lease that is not the active one is a no-op. */
    fun release(lease: Lease) {
        if (active?.id != lease.id) return
        synchronized(jobs) { jobs.remove(lease.id) }
        active = null
        publish()
        if (turnMutex.isLocked) turnMutex.unlock()
    }

    /** Registers [job] as [lease]'s cancellation handle. */
    fun attachJob(lease: Lease, job: Job) {
        synchronized(jobs) { jobs[lease.id] = job }
    }

    /** Registers [job] under the currently active lease, if any. */
    fun attachJobToActive(job: Job): Boolean {
        val lease = active ?: return false
        attachJob(lease, job)
        return true
    }

    /**
     * Cancels only the job registered for [leaseId]. Returns false when
     * no such lease/job exists — another run's job is never touched.
     */
    fun cancel(leaseId: Long): Boolean {
        val job = synchronized(jobs) { jobs[leaseId] } ?: return false
        job.cancel()
        return true
    }

    /** Cancels the active run's job, if it registered one. */
    fun cancelActive(): Boolean = active?.let { cancel(it.id) } ?: false

    private fun publish() {
        val lease = active
        _activeLease.value = lease
        val nowInFlight = lease != null
        if (_inFlight.value != nowInFlight) {
            _inFlight.value = nowInFlight
            onInFlightChanged?.invoke(nowInFlight)
        }
    }

    /**
     * Runs [block] under a lease for [owner]/[kind].
     *
     * - Already inside a run (a [LeaseElement] is in the coroutine
     *   context): [block] runs under that lease, no new claim.
     * - [background] and the slot is taken: returns null without running
     *   [block] — the caller skips its round.
     * - Otherwise queues for the slot like [acquire].
     */
    suspend fun <T> withSlot(
        owner: SpeedTestOwner,
        kind: ArbiterKind,
        background: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
        block: suspend () -> T,
    ): T? {
        if (currentCoroutineContext()[LeaseElement] != null) return block()
        // Same-owner nesting: a run that already holds the slot (a UI
        // group run, an auto-select round, a monitor round) probes many
        // nodes under its own lease; its own probes must not queue
        // behind itself. Cross-owner concurrency is what the gate
        // serialises — same-owner concurrency stays governed by the
        // owner's own existing locks (the UI blocker, the auto-select
        // round mutex, the monitor's round flag).
        val current = active
        if (current != null && current.owner == owner) return block()
        val lease = if (background) {
            tryAcquire(owner, kind, nowMs) ?: return null
        } else {
            acquire(owner, kind, nowMs)
        }
        return try {
            kotlinx.coroutines.withContext(LeaseElement(lease)) { block() }
        } finally {
            release(lease)
        }
    }
}

/**
 * The one gate every measurement entry point shares. Test seams use
 * [SpeedTestGate] instances directly; production code goes through this
 * object so the UI, auto-select, heartbeat, monitor, diagnostics, MCP
 * and CoreApi all contend on the same slot.
 */
object SpeedTestArbiter {
    private val gate = SpeedTestGate()

    val inFlight: StateFlow<Boolean> get() = gate.inFlight
    val activeLease: StateFlow<SpeedTestGate.Lease?> get() = gate.activeLease

    fun isBusy(): Boolean = gate.isBusy()
    fun currentLease(): SpeedTestGate.Lease? = gate.currentLease()

    suspend fun acquire(owner: SpeedTestOwner, kind: ArbiterKind, nowMs: Long = System.currentTimeMillis()): SpeedTestGate.Lease =
        gate.acquire(owner, kind, nowMs)

    fun tryAcquire(owner: SpeedTestOwner, kind: ArbiterKind, nowMs: Long = System.currentTimeMillis()): SpeedTestGate.Lease? =
        gate.tryAcquire(owner, kind, nowMs)

    fun release(lease: SpeedTestGate.Lease) = gate.release(lease)

    fun attachJob(lease: SpeedTestGate.Lease, job: Job) = gate.attachJob(lease, job)
    fun attachJobToActive(job: Job): Boolean = gate.attachJobToActive(job)
    fun cancel(leaseId: Long): Boolean = gate.cancel(leaseId)
    fun cancelActive(): Boolean = gate.cancelActive()

    suspend fun <T> withSlot(
        owner: SpeedTestOwner,
        kind: ArbiterKind,
        background: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
        block: suspend () -> T,
    ): T? = gate.withSlot(owner, kind, background, nowMs, block)

    /**
     * Mirrors the gate's in-flight state into [VpnRuntimeStore], so the
     * snapshot (and with it `statistics()` and the home screen's
     * "测速中" state) follows the arbiter instead of nothing. Idempotent:
     * the first context wins; later calls just re-assert the listener.
     */
    @Volatile
    private var boundContext: android.content.Context? = null

    fun bindRuntimeStore(context: android.content.Context) {
        val app = context.applicationContext ?: context
        boundContext = app
        // G (2026-12-06): the home card's "测速中" means the SERVICE's
        // own connected-node speed measurement — not "some lease exists".
        // The old mirror copied any-busy, so a nodes-page batch latency
        // run (which holds a UI lease for its whole duration) pinned the
        // home up/down cards on "测速中 · 正在刷新" for minutes. Mirror
        // only a SERVICE_SPEED lease now.
        gate.onInFlightChanged = {
            val serviceSpeed = gate.currentLease()?.kind == ArbiterKind.SERVICE_SPEED
            boundContext?.let { VpnRuntimeStore.setSpeedTestInFlight(it, inFlight = serviceSpeed, persist = false) }
        }
        // Re-assert the current value in case a lease predates the binding.
        VpnRuntimeStore.setSpeedTestInFlight(app, inFlight = gate.currentLease()?.kind == ArbiterKind.SERVICE_SPEED, persist = false)
    }
}
