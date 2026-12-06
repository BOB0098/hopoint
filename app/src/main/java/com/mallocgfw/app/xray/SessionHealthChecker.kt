package com.mallocgfw.app.xray

import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.model.tr
import kotlinx.coroutines.delay

/**
 * F3 (RC3): session health for the node carrying the tunnel — the app-layer
 * counterpart of the peer urltest/observatory session checks (peer-patterns
 * §4, calibres #9/#11/#12), shaped for Hopoint's Xray route.
 *
 * The checker is a pure state machine: the probe is injected (production:
 * real requests through the running tunnel, see
 * [XrayVpnService]'s tunnel probe), the clock is injected, and every side
 * effect goes through [Effects]. It never reads the system clock and never
 * touches the network itself, so unit tests drive it with a fake clock and
 * a fake probe, one [runRound] at a time.
 *
 * Cadence and verdicts:
 * - Round 0 runs the moment the checker starts (the connection just came
 *   up); afterwards one round every [ROUND_INTERVAL_MS] (60 s).
 * - One failed round → [SessionHealthState.Suspect], and the next round is
 *   pulled in to [SUSPECT_RETRY_MS] (15 s). A second consecutive failure →
 *   [SessionHealthState.Dead]: from first failure to the dead verdict at
 *   most ~15 s of probing cadence, far inside the 2.5-minute bound.
 * - Any successful round → Healthy again, the failure count clears
 *   (including from Suspect).
 * - A round the probe could not run at all ([SessionProbeOutcome.Skipped]:
 *   another speed test holds the arbiter slot, the local proxy entry is
 *   not ready) is no verdict: it neither counts nor clears.
 * - A failed round while the phone has no underlying network is not
 *   counted either (the old heartbeat's guard): the phone being offline
 *   is not the node being dead.
 *
 * On Dead, in this fixed order (see [onDead]):
 *  1. the failure is recorded on the node through the same chokepoint the
 *     connect-failure path uses (a null latency + error message), so the
 *     auto-select freshness/candidate logic drops it at once;
 *  2. the node joins the session dead set ([SessionHealthSession]), which
 *     automatic selection must not pick again for the rest of the session;
 *  3. a switch is triggered — auto-select on: a check request to the
 *     runner (its monitor evaluates and switches through the existing
 *     funnel); auto-select off with a configured fallback: the existing
 *     fallback switch; neither: bookkeeping and presentation only.
 *  4. Health-triggered switches are at least [MIN_SWITCH_INTERVAL_MS]
 *     (10 min) apart (anti-ping-pong): a Dead verdict inside the interval
 *     is still recorded and presented, but its switch is deferred to the
 *     moment the interval lapses, and fires then only if the node is
 *     still Dead.
 */
enum class SessionHealthState { Healthy, Suspect, Dead }

/** One probe round's verdict. */
sealed interface SessionProbeOutcome {
    /**
     * At least one target answered with an accepted status: the tunnel
     * carries traffic. [measuredMs] is that answering request's real
     * round-trip time — the same calibre as the F2 real probe (a real GET,
     * here through the running tunnel), so the checker writes it back to
     * the node's one latency field instead of discarding it (single-source
     * latency, 2026-12-06: a through-tunnel measurement IS a latency
     * measurement; before this it only flipped a boolean and the node's
     * saved value went stale until some unrelated test rewrote it).
     */
    data class Alive(val measuredMs: Int) : SessionProbeOutcome

    /** Every target failed: this round counts as a failure. */
    data class Failed(val reason: String) : SessionProbeOutcome

    /** The probe never ran (arbiter busy, proxy entry not ready): no verdict either way. */
    data object Skipped : SessionProbeOutcome
}

/**
 * State shared by every checker of one connection session: the dead set
 * and the anti-ping-pong timestamp. A hot switch creates a new checker
 * for the new node but keeps this session, so a node judged dead stays
 * excluded and the switch spacing survives the switch it caused. The VPN
 * service clears it when the session ends (disconnect).
 */
class SessionHealthSession {
    private val dead = mutableSetOf<String>()

    /** When a health-triggered switch last fired in this session (0: never). Checker-owned. */
    var lastHealthSwitchAtMs: Long = 0L

    fun markDead(nodeId: String) {
        synchronized(dead) { dead.add(nodeId) }
    }

    fun isDead(nodeId: String): Boolean = synchronized(dead) { nodeId in dead }

    fun deadNodeIds(): Set<String> = synchronized(dead) { dead.toSet() }

    fun clear() {
        synchronized(dead) { dead.clear() }
        lastHealthSwitchAtMs = 0L
    }

    companion object {
        /** The live session's state: written by the VPN service's checker, read by [AutoSelectRunner]. */
        val shared = SessionHealthSession()
    }
}

/**
 * The candidate filter automatic selection applies on top of its own
 * pool: a session-dead node is never a switch target again this session.
 * The current node stays in the list — the engine needs it in the pool
 * to judge it (and its fresh failure is what triggers the failover).
 */
fun filterSessionDeadCandidates(
    pool: List<ServerNode>,
    currentId: String?,
    deadNodeIds: Set<String>,
): List<ServerNode> {
    if (deadNodeIds.isEmpty()) return pool
    return pool.filter { it.id == currentId || it.id !in deadNodeIds }
}

/**
 * F3: the through-tunnel probe over two targets (peer calibre #2, the
 * F2 multi-target rule): [TARGETS] are tried in order, the first one to
 * answer 200/204 proves the tunnel alive, and only all of them failing
 * is a failure — one blocked endpoint must not fake a dead node.
 * [fetch] returns the HTTP status for a target (null when the request
 * itself failed) plus the attempt's elapsed time; production fetches
 * through the running tunnel's authenticated SOCKS entry. The answering
 * target's elapsed time becomes the round's measured latency.
 */
class DualTargetProbe(private val fetch: (String) -> TargetFetch) {
    /** One target attempt: the HTTP status (null when the request itself failed) and how long it took. */
    data class TargetFetch(val status: Int?, val elapsedMs: Long)

    fun probe(): SessionProbeOutcome {
        var lastStatus: Int? = null
        for (target in TARGETS) {
            val result = fetch(target)
            if (result.status == 200 || result.status == 204) {
                // The answering target's own round-trip is the round's
                // measurement (at least 1 ms: a measured value of 0 is
                // the field's "never measured" sentinel everywhere).
                return SessionProbeOutcome.Alive(result.elapsedMs.coerceIn(1L, Int.MAX_VALUE.toLong()).toInt())
            }
            if (result.status != null) lastStatus = result.status
        }
        return SessionProbeOutcome.Failed(
            if (lastStatus != null) "探活目标均无有效响应（最后状态码 $lastStatus）" else "探活目标均无响应",
        )
    }

    companion object {
        val TARGETS = listOf(
            "https://www.gstatic.com/generate_204",
            "http://cp.cloudflare.com/",
        )
    }
}

class SessionHealthChecker(
    val nodeId: String,
    val nodeName: String,
    private val session: SessionHealthSession,
    private val probe: suspend () -> SessionProbeOutcome,
    private val hasUnderlyingNetwork: () -> Boolean,
    private val autoSelectEnabled: () -> Boolean,
    private val hasFallback: () -> Boolean,
    private val effects: Effects,
    private val nowMs: () -> Long,
    private val roundIntervalMs: Long = ROUND_INTERVAL_MS,
    private val suspectRetryMs: Long = SUSPECT_RETRY_MS,
    private val minSwitchIntervalMs: Long = MIN_SWITCH_INTERVAL_MS,
) {
    /** Everything the checker does to the outside world; the service implements it, tests record it. */
    interface Effects {
        /** Record a failed result on the node (null latency + [errorMessage]), the auto-select chokepoint write. */
        fun recordFailure(nodeId: String, errorMessage: String)

        /**
         * Record a successful through-tunnel measurement on the node:
         * [measuredMs] from the answering probe target, [startedAtMs] the
         * wall-clock moment this round's probe started (the write-back
         * funnel's late-result guard judges against it). Same funnel as
         * every other latency write — StateOps.setNodeLatency with the
         * real-request tier method, never the TCP bucket.
         */
        fun recordMeasurement(nodeId: String, measuredMs: Int, startedAtMs: Long)

        /** Show [message] on the page-state channel (never a toast/snackbar). */
        fun present(message: String)

        fun log(message: String)

        /** Ask automatic selection to re-check now (its monitor evaluates and switches). */
        fun requestAutoSelectCheck()

        /** Switch to the node's configured fallback through the existing funnel. */
        suspend fun switchToFallback(nodeId: String)
    }

    var state: SessionHealthState = SessionHealthState.Healthy
        private set

    var consecutiveFailures: Int = 0
        private set

    /** This Dead episode's bookkeeping already ran (record + present + switch decision). */
    private var deadHandled = false

    /** A Dead switch deferred by the anti-ping-pong interval: when it may fire. */
    private var pendingSwitchDueAtMs: Long? = null

    /** The deferred switch still waiting for its interval to lapse, if any (for tests/presentation). */
    val pendingSwitchDue: Long? get() = pendingSwitchDueAtMs

    /** Runs rounds until cancelled: round 0 at once, then on the cadence [runRound] returns. */
    suspend fun run() {
        while (true) {
            val waitMs = runRound()
            delay(waitMs.coerceAtLeast(0L))
        }
    }

    /**
     * One round: fire a due deferred switch first, then probe once and
     * advance the state machine. Returns how long to wait before the
     * next round (the earlier of the probe cadence and a pending
     * deferred switch coming due).
     */
    suspend fun runRound(): Long {
        val now = nowMs()
        pendingSwitchDueAtMs?.let { due ->
            if (now >= due) {
                pendingSwitchDueAtMs = null
                if (state == SessionHealthState.Dead) {
                    fireSwitch(now)
                    return nextWaitMs(now)
                }
                // Recovered before the interval lapsed: the deferred
                // switch is dropped, not fired late.
            }
        }
        when (val outcome = probe()) {
            is SessionProbeOutcome.Skipped -> {
                effects.log("会话健康检测跳过一轮：$nodeName（探针未运行）")
            }
            is SessionProbeOutcome.Alive -> {
                // The round's probe really measured the tunnel: write its
                // milliseconds back through the one funnel, stamped from
                // the round's start ([now] was read before probing).
                effects.recordMeasurement(nodeId, outcome.measuredMs, now)
                if (state != SessionHealthState.Healthy) {
                    effects.log("会话健康检测：$nodeName 已恢复响应")
                }
                state = SessionHealthState.Healthy
                consecutiveFailures = 0
                deadHandled = false
                pendingSwitchDueAtMs = null
            }
            is SessionProbeOutcome.Failed -> {
                if (!hasUnderlyingNetwork()) {
                    // The phone is offline, not the node: this round
                    // does not count toward Suspect/Dead.
                    effects.log("会话健康检测失败，但当前没有可用网络，不计入判死：$nodeName")
                } else {
                    consecutiveFailures += 1
                    when {
                        consecutiveFailures >= FAILURES_TO_DEAD -> {
                            state = SessionHealthState.Dead
                            if (!deadHandled) {
                                deadHandled = true
                                onDead(now, outcome.reason)
                            }
                        }
                        else -> {
                            state = SessionHealthState.Suspect
                            effects.log("会话健康检测失败（$consecutiveFailures/$FAILURES_TO_DEAD）：$nodeName，${outcome.reason}")
                        }
                    }
                }
            }
        }
        return nextWaitMs(nowMs())
    }

    private fun nextWaitMs(now: Long): Long {
        var wait = if (state == SessionHealthState.Suspect) suspectRetryMs else roundIntervalMs
        pendingSwitchDueAtMs?.let { due -> wait = minOf(wait, (due - now).coerceAtLeast(0L)) }
        return wait
    }

    /** The fixed Dead sequence: record, mark session-dead, present, then switch (or defer it). */
    private suspend fun onDead(now: Long, reason: String) {
        val message = tr(
            "当前节点 $nodeName 已无响应（会话健康检测连续失败），已记为失效",
            "The current node $nodeName stopped responding (session health checks failed); marked as failed",
            "Текущий узел $nodeName не отвечает (проверки сессии не прошли); отмечен как недоступный",
        )
        session.markDead(nodeId)
        effects.recordFailure(nodeId, tr("会话健康检测连续失败", "Session health checks failed repeatedly", "Проверки сессии не прошли повторно"))
        effects.log("会话健康检测判死：$nodeName，$reason")
        effects.present(message)
        if (!autoSelectEnabled() && !hasFallback()) {
            // Nothing to switch to automatically: bookkeeping and
            // presentation are the whole response.
            return
        }
        val last = session.lastHealthSwitchAtMs
        if (last <= 0L || now - last >= minSwitchIntervalMs) {
            fireSwitch(now)
        } else {
            // Anti-ping-pong: the verdict stands, the switch waits for
            // the interval to lapse (runRound fires it then, if the
            // node is still Dead).
            pendingSwitchDueAtMs = last + minSwitchIntervalMs
            effects.log("会话健康触发的切换间隔未满 10 分钟，判死已记账，切换顺延到间隔届满")
            effects.present(
                tr(
                    "当前节点 $nodeName 已无响应，已记为失效；为避免频繁切换，自动切换将稍后执行",
                    "The current node $nodeName stopped responding and was marked as failed; the automatic switch is deferred briefly to avoid flapping",
                    "Текущий узел $nodeName не отвечает и отмечен как недоступный; автоматическое переключение отложено во избежание частых переключений",
                ),
            )
        }
    }

    /** Fires the (possibly deferred) health-triggered switch through the configured path. */
    private suspend fun fireSwitch(now: Long) {
        when {
            autoSelectEnabled() -> {
                session.lastHealthSwitchAtMs = now
                effects.log("会话健康判死，唤醒自动选择重新挑选节点：$nodeName")
                effects.requestAutoSelectCheck()
            }
            hasFallback() -> {
                session.lastHealthSwitchAtMs = now
                effects.log("会话健康判死，切换到备用节点：$nodeName")
                effects.switchToFallback(nodeId)
            }
            else -> Unit
        }
    }

    companion object {
        /** Steady-state probe cadence (peer calibre #12: observatory probeInterval 30–60 s). */
        const val ROUND_INTERVAL_MS = 60_000L

        /** After a first failure the confirming round comes this soon (inside the spec's 15–20 s). */
        const val SUSPECT_RETRY_MS = 15_000L

        /** Two consecutive failed rounds judge the node dead (first failure → dead in ~15 s, ≤ 2.5 min). */
        const val FAILURES_TO_DEAD = 2

        /** Minimum spacing between two health-triggered switches. Manual switches are not limited. */
        const val MIN_SWITCH_INTERVAL_MS = 10 * 60_000L
    }
}
