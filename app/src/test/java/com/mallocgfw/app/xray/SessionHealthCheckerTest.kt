package com.mallocgfw.app.xray

import com.mallocgfw.app.model.ServerNode
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * F3 (RC3): the session-health state machine over a fake clock and a
 * fake probe. Every verdict is driven one [SessionHealthChecker.runRound]
 * at a time; side effects land in [RecordingEffects] so the Dead sequence
 * (record → mark → switch) can be counted exactly.
 */
class SessionHealthCheckerTest {

    private class RecordingEffects : SessionHealthChecker.Effects {
        val recorded = mutableListOf<Pair<String, String>>()
        val measurements = mutableListOf<Triple<String, Int, Long>>()
        val presented = mutableListOf<String>()
        val logs = mutableListOf<String>()
        var checkRequests = 0
        val fallbackSwitches = mutableListOf<String>()

        override fun recordFailure(nodeId: String, errorMessage: String) {
            recorded += nodeId to errorMessage
        }

        override fun recordMeasurement(nodeId: String, measuredMs: Int, startedAtMs: Long) {
            measurements += Triple(nodeId, measuredMs, startedAtMs)
        }

        override fun present(message: String) {
            presented += message
        }

        override fun log(message: String) {
            logs += message
        }

        override fun requestAutoSelectCheck() {
            checkRequests += 1
        }

        override suspend fun switchToFallback(nodeId: String) {
            fallbackSwitches += nodeId
        }
    }

    private var now = 1_700_000_000_000L
    private var networkUp = true
    private var autoSelect = true
    private var fallbackConfigured = false
    private val outcomes = ArrayDeque<SessionProbeOutcome>()
    private val session = SessionHealthSession()
    private val effects = RecordingEffects()

    private fun checker(nodeId: String = "n1", nodeName: String = "Node 1") = SessionHealthChecker(
        nodeId = nodeId,
        nodeName = nodeName,
        session = session,
        probe = { outcomes.removeFirst() },
        hasUnderlyingNetwork = { networkUp },
        autoSelectEnabled = { autoSelect },
        hasFallback = { fallbackConfigured },
        effects = effects,
        nowMs = { now },
    )

    private fun fail(reason: String = "timeout") = SessionProbeOutcome.Failed(reason)

    @Test
    fun roundZeroFailureCountsImmediately() = runBlocking {
        val checker = checker()
        outcomes += fail()
        val wait = checker.runRound()
        // Round 0 is the first round after connecting: its failure is a
        // real first strike, not a display-only value.
        assertEquals(SessionHealthState.Suspect, checker.state)
        assertEquals(1, checker.consecutiveFailures)
        assertEquals(SessionHealthChecker.SUSPECT_RETRY_MS, wait)
        assertTrue(effects.recorded.isEmpty())
    }

    @Test
    fun twoConsecutiveFailuresJudgeDeadWellWithinLimit() = runBlocking {
        val checker = checker()
        val firstFailureAt = now
        outcomes += fail()
        checker.runRound()
        now += SessionHealthChecker.SUSPECT_RETRY_MS
        outcomes += fail()
        checker.runRound()
        assertEquals(SessionHealthState.Dead, checker.state)
        assertEquals(2, checker.consecutiveFailures)
        // First failure → dead in one suspect-retry interval, far inside 2.5 min.
        assertTrue(now - firstFailureAt <= 150_000L)
    }

    @Test
    fun suspectSuccessClearsBackToHealthy() = runBlocking {
        val checker = checker()
        outcomes += fail()
        checker.runRound()
        assertEquals(SessionHealthState.Suspect, checker.state)
        now += SessionHealthChecker.SUSPECT_RETRY_MS
        outcomes += SessionProbeOutcome.Alive(120)
        val wait = checker.runRound()
        assertEquals(SessionHealthState.Healthy, checker.state)
        assertEquals(0, checker.consecutiveFailures)
        assertEquals(SessionHealthChecker.ROUND_INTERVAL_MS, wait)
    }

    @Test
    fun healthySuccessKeepsSteadyCadence() = runBlocking {
        val checker = checker()
        outcomes += SessionProbeOutcome.Alive(120)
        val wait = checker.runRound()
        assertEquals(SessionHealthState.Healthy, checker.state)
        assertEquals(SessionHealthChecker.ROUND_INTERVAL_MS, wait)
    }

    @Test
    fun deadRecordsFailureAndRequestsCheckExactlyOnce() = runBlocking {
        val checker = checker()
        outcomes += fail()
        checker.runRound()
        now += SessionHealthChecker.SUSPECT_RETRY_MS
        outcomes += fail()
        checker.runRound()
        assertEquals(SessionHealthState.Dead, checker.state)
        // Bookkeeping: one recorded failure, node in the session dead set,
        // one presentation, one wake-up of automatic selection.
        assertEquals(1, effects.recorded.size)
        assertEquals("n1", effects.recorded.single().first)
        assertTrue(session.isDead("n1"))
        assertEquals(1, effects.presented.size)
        assertEquals(1, effects.checkRequests)
        assertTrue(effects.fallbackSwitches.isEmpty())
        assertEquals(now, session.lastHealthSwitchAtMs)
        // Further failed rounds in the same Dead episode do not repeat it.
        now += SessionHealthChecker.ROUND_INTERVAL_MS
        outcomes += fail()
        checker.runRound()
        assertEquals(1, effects.recorded.size)
        assertEquals(1, effects.checkRequests)
        assertEquals(1, effects.presented.size)
    }

    @Test
    fun deadWithoutAutoSelectSwitchesToConfiguredFallback() = runBlocking {
        autoSelect = false
        fallbackConfigured = true
        val checker = checker()
        outcomes += fail()
        checker.runRound()
        now += SessionHealthChecker.SUSPECT_RETRY_MS
        outcomes += fail()
        checker.runRound()
        assertEquals(listOf("n1"), effects.fallbackSwitches)
        assertEquals(0, effects.checkRequests)
        assertEquals(1, effects.recorded.size)
    }

    @Test
    fun deadWithNoSwitchPathOnlyRecordsAndPresents() = runBlocking {
        autoSelect = false
        fallbackConfigured = false
        val checker = checker()
        outcomes += fail()
        checker.runRound()
        now += SessionHealthChecker.SUSPECT_RETRY_MS
        outcomes += fail()
        checker.runRound()
        assertEquals(SessionHealthState.Dead, checker.state)
        assertEquals(1, effects.recorded.size)
        assertEquals(1, effects.presented.size)
        assertEquals(0, effects.checkRequests)
        assertTrue(effects.fallbackSwitches.isEmpty())
        // No switch fired, so the anti-ping-pong budget is untouched.
        assertEquals(0L, session.lastHealthSwitchAtMs)
        assertNull(checker.pendingSwitchDue)
    }

    @Test
    fun switchInsideTenMinutesIsDeferredThenFiresAtLapse() = runBlocking {
        // A health-triggered switch fired at t0 (first node died).
        val first = checker(nodeId = "n1", nodeName = "Node 1")
        outcomes += fail()
        first.runRound()
        now += SessionHealthChecker.SUSPECT_RETRY_MS
        outcomes += fail()
        first.runRound()
        assertEquals(1, effects.checkRequests)
        val switchedAt = session.lastHealthSwitchAtMs

        // Three minutes later a second node (same session) dies too: the
        // verdict is recorded and presented, but the switch is deferred.
        now = switchedAt + 3 * 60_000L
        val second = checker(nodeId = "n2", nodeName = "Node 2")
        outcomes += fail()
        second.runRound()
        now += SessionHealthChecker.SUSPECT_RETRY_MS
        outcomes += fail()
        second.runRound()
        assertEquals(SessionHealthState.Dead, second.state)
        assertTrue(session.isDead("n2"))
        assertEquals(2, effects.recorded.size)
        assertEquals(1, effects.checkRequests)
        assertEquals(switchedAt + SessionHealthChecker.MIN_SWITCH_INTERVAL_MS, second.pendingSwitchDue)

        // Before the lapse: rounds keep running, no switch fires.
        now = switchedAt + 9 * 60_000L
        outcomes += fail()
        val wait = second.runRound()
        assertEquals(1, effects.checkRequests)
        assertEquals(60_000L, wait)

        // At the lapse, still Dead: the deferred switch fires at once.
        now = switchedAt + SessionHealthChecker.MIN_SWITCH_INTERVAL_MS
        outcomes += fail()
        second.runRound()
        assertEquals(2, effects.checkRequests)
        assertEquals(now, session.lastHealthSwitchAtMs)
        assertNull(second.pendingSwitchDue)
    }

    @Test
    fun deferredSwitchIsDroppedWhenNodeRecoversBeforeLapse() = runBlocking {
        session.lastHealthSwitchAtMs = now
        val checker = checker()
        outcomes += fail()
        checker.runRound()
        now += SessionHealthChecker.SUSPECT_RETRY_MS
        outcomes += fail()
        checker.runRound()
        assertEquals(SessionHealthState.Dead, checker.state)
        assertEquals(0, effects.checkRequests)
        // The node answers again before the interval lapses.
        now += SessionHealthChecker.ROUND_INTERVAL_MS
        outcomes += SessionProbeOutcome.Alive(120)
        checker.runRound()
        assertEquals(SessionHealthState.Healthy, checker.state)
        assertNull(checker.pendingSwitchDue)
        // At the old due time nothing fires.
        now += SessionHealthChecker.MIN_SWITCH_INTERVAL_MS
        outcomes += SessionProbeOutcome.Alive(120)
        checker.runRound()
        assertEquals(0, effects.checkRequests)
    }

    @Test
    fun failureWithoutUnderlyingNetworkDoesNotCount() = runBlocking {
        networkUp = false
        val checker = checker()
        outcomes += fail()
        checker.runRound()
        outcomes += fail()
        checker.runRound()
        assertEquals(SessionHealthState.Healthy, checker.state)
        assertEquals(0, checker.consecutiveFailures)
        assertTrue(effects.recorded.isEmpty())
        assertFalse(session.isDead("n1"))
    }

    @Test
    fun skippedRoundIsNoVerdictEitherWay() = runBlocking {
        val checker = checker()
        outcomes += fail()
        checker.runRound()
        assertEquals(SessionHealthState.Suspect, checker.state)
        // A skipped round neither advances the count nor clears Suspect.
        now += SessionHealthChecker.SUSPECT_RETRY_MS
        outcomes += SessionProbeOutcome.Skipped
        checker.runRound()
        assertEquals(SessionHealthState.Suspect, checker.state)
        assertEquals(1, checker.consecutiveFailures)
    }

    @Test
    fun deadSetFilterExcludesDeadCandidatesButKeepsCurrent() {
        fun node(id: String) = ServerNode(
            id = id, groupId = "g", name = id, code = id, subscription = "s", region = "", latencyMs = 0,
            protocol = "VLESS", security = "tls", transport = "tcp", description = "", address = "203.0.113.1", port = "443",
            flow = "", stable = false, favorite = false, rawUri = "",
        )
        val pool = listOf(node("dead1"), node("ok1"), node("cur"))
        val filtered = filterSessionDeadCandidates(pool, currentId = "cur", deadNodeIds = setOf("dead1", "cur"))
        // The dead candidate is out; the current node stays even though it
        // is itself in the dead set (the engine must still judge it).
        assertEquals(listOf("ok1", "cur"), filtered.map { it.id })
        // No dead set: the pool passes through untouched.
        assertEquals(pool, filterSessionDeadCandidates(pool, currentId = "cur", deadNodeIds = emptySet()))
    }

    @Test
    fun dualTargetProbeAnyAnswerIsAlive() {
        val calls = mutableListOf<String>()
        val probe = DualTargetProbe { target ->
            calls += target
            if (target.contains("cloudflare")) DualTargetProbe.TargetFetch(200, 321L) else DualTargetProbe.TargetFetch(null, 9_999L)
        }
        // First target unreachable, second answers: alive, carrying the
        // ANSWERING target's elapsed time (not the failed first attempt's).
        assertEquals(SessionProbeOutcome.Alive(321), probe.probe())
        assertEquals(DualTargetProbe.TARGETS, calls)
    }

    @Test
    fun dualTargetProbeShortCircuitsOnFirstAnswer() {
        val calls = mutableListOf<String>()
        val probe = DualTargetProbe { target ->
            calls += target
            DualTargetProbe.TargetFetch(204, 87L)
        }
        assertEquals(SessionProbeOutcome.Alive(87), probe.probe())
        assertEquals(listOf(DualTargetProbe.TARGETS.first()), calls)
    }

    @Test
    fun dualTargetProbeAllDownIsFailure() {
        val probe = DualTargetProbe { DualTargetProbe.TargetFetch(null, 5L) }
        assertTrue(probe.probe() is SessionProbeOutcome.Failed)
        val redirectOnly = DualTargetProbe { DualTargetProbe.TargetFetch(301, 5L) }
        assertTrue(redirectOnly.probe() is SessionProbeOutcome.Failed)
    }

    @Test
    fun aliveCarriesMsAndTriggersMeasurementWrite() = runBlocking {
        // T2 (single-source latency): an Alive round must hand its
        // measured milliseconds to the write-back effect, stamped with
        // the round's start time — not just flip the state to Healthy.
        val checker = checker()
        val roundStart = now
        outcomes += SessionProbeOutcome.Alive(432)
        checker.runRound()
        assertEquals(SessionHealthState.Healthy, checker.state)
        assertEquals(listOf(Triple("n1", 432, roundStart)), effects.measurements)
        assertTrue(effects.recorded.isEmpty())
        // A suspect node that recovers also writes its recovery round's ms.
        now += SessionHealthChecker.ROUND_INTERVAL_MS
        outcomes += fail()
        checker.runRound()
        assertEquals(SessionHealthState.Suspect, checker.state)
        now += SessionHealthChecker.SUSPECT_RETRY_MS
        val recoveryStart = now
        outcomes += SessionProbeOutcome.Alive(210)
        checker.runRound()
        assertEquals(SessionHealthState.Healthy, checker.state)
        assertEquals(Triple("n1", 210, recoveryStart), effects.measurements.last())
        assertEquals(2, effects.measurements.size)
    }

    @Test
    fun failedRoundsNeverWriteAMeasurement() = runBlocking {
        // T2 counterpart: Failed keeps the existing behaviour exactly —
        // no measurement write on failure rounds; the Dead verdict still
        // records null + error through recordFailure (the checker's own
        // effect; StateOps preserves the last good value under it).
        val checker = checker()
        outcomes += fail()
        checker.runRound()
        now += SessionHealthChecker.SUSPECT_RETRY_MS
        outcomes += fail()
        checker.runRound()
        assertEquals(SessionHealthState.Dead, checker.state)
        assertTrue(effects.measurements.isEmpty())
        assertEquals(1, effects.recorded.size)
    }

    @Test
    fun dualTargetProbeClampsSubMillisecondToOne() {
        // A measured 0 would read as "never measured" in the one field.
        val probe = DualTargetProbe { DualTargetProbe.TargetFetch(204, 0L) }
        assertEquals(SessionProbeOutcome.Alive(1), probe.probe())
    }

    @Test
    fun runLoopDrivesRoundsUntilCancelled() = runBlocking {
        val fast = SessionHealthChecker(
            nodeId = "n1",
            nodeName = "Node 1",
            session = session,
            probe = { SessionProbeOutcome.Failed("down") },
            hasUnderlyingNetwork = { true },
            autoSelectEnabled = { true },
            hasFallback = { false },
            effects = effects,
            nowMs = { System.currentTimeMillis() },
            roundIntervalMs = 40L,
            suspectRetryMs = 10L,
            minSwitchIntervalMs = 60_000L,
        )
        val job = launch { fast.run() }
        // Round 0 + the suspect retry are ~10 ms apart; give it room.
        // Poll with delay(), not Thread.sleep: the checker runs on this
        // same runBlocking thread, and sleeping would starve it.
        val deadline = System.currentTimeMillis() + 5_000L
        while (effects.checkRequests == 0 && System.currentTimeMillis() < deadline) {
            kotlinx.coroutines.delay(10L)
        }
        job.cancel()
        assertEquals(SessionHealthState.Dead, fast.state)
        assertEquals(1, effects.checkRequests)
        assertEquals(1, effects.recorded.size)
    }
}
