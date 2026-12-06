package com.mallocgfw.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/**
 * F4: the first group latency test auto-connects the best node when
 * the run finishes disconnected — and does nothing in every other
 * circumstance. The decision is pure; the connect itself goes through
 * the app's manual connect entry and is not covered here.
 */
class FirstTestAutoConnectTest {
    @Before
    fun english() {
        AppTextLanguage.current = TextLanguage.English
    }

    private fun node(id: String, name: String, latency: Int = 0, testedAt: Long = 0L) = ServerNode(
        id = id, groupId = "g", name = name, code = id, subscription = "s", region = "", latencyMs = latency,
        protocol = "VLESS", security = "tls", transport = "tcp", description = "", address = "$id.example.com", port = "443",
        flow = "", stable = latency > 0, favorite = false, rawUri = "",
        latencyTestedAtMs = testedAt,
    )

    private val all: (ServerNode) -> Boolean = { true }

    private fun decide(
        status: ConnectionStatus = ConnectionStatus.Disconnected,
        runCancelled: Boolean = false,
        realSuccessCount: Int = 2,
        batchLevelFailure: Boolean = false,
        servers: List<ServerNode>,
        selected: ServerNode?,
        settings: AutoSelectSettings = AutoSelectSettings(),
        usable: (ServerNode) -> Boolean = all,
    ): ServerNode? = FirstTestAutoConnect.decide(
        status = status,
        runCancelled = runCancelled,
        realSuccessCount = realSuccessCount,
        batchLevelFailure = batchLevelFailure,
        servers = servers,
        selected = selected,
        settings = settings,
        usable = usable,
        nowMs = NOW,
        freshMs = FRESH_MS,
    )

    // ① Disconnected with real successes: the pickBeforeConnect target.
    // Settings carry enabled = false on purpose: F4 is the default
    // first-run flow and must not be gated on the auto-select switch.
    @Test
    fun disconnectedWithSuccessConnectsPickBeforeConnectTarget() {
        val cur = node("cur", "🇯🇵 A", latency = 500, testedAt = NOW)
        val fast = node("fast", "🇯🇵 B", latency = 60, testedAt = NOW)
        val target = decide(
            servers = listOf(cur, fast),
            selected = cur,
            settings = AutoSelectSettings(enabled = false),
        )
        assertEquals("fast", target?.id)
    }

    // ② Already connected: never preempt.
    @Test
    fun connectedReturnsNull() {
        val cur = node("cur", "🇯🇵 A", latency = 500, testedAt = NOW)
        val fast = node("fast", "🇯🇵 B", latency = 60, testedAt = NOW)
        assertNull(decide(status = ConnectionStatus.Connected, servers = listOf(cur, fast), selected = cur))
    }

    // ③ A connection is forming (or going down): never preempt.
    @Test
    fun connectingReturnsNull() {
        val cur = node("cur", "🇯🇵 A", latency = 500, testedAt = NOW)
        val fast = node("fast", "🇯🇵 B", latency = 60, testedAt = NOW)
        assertNull(decide(status = ConnectionStatus.Connecting, servers = listOf(cur, fast), selected = cur))
        assertNull(decide(status = ConnectionStatus.Disconnecting, servers = listOf(cur, fast), selected = cur))
    }

    // ④ The user cancelled the run: no connection they didn't ask for.
    @Test
    fun cancelledRunReturnsNull() {
        val cur = node("cur", "🇯🇵 A", latency = 500, testedAt = NOW)
        val fast = node("fast", "🇯🇵 B", latency = 60, testedAt = NOW)
        assertNull(decide(runCancelled = true, servers = listOf(cur, fast), selected = cur))
    }

    // ⑤ Batch-level failure: no verdict in the run can be trusted.
    @Test
    fun batchLevelFailureReturnsNull() {
        val cur = node("cur", "🇯🇵 A", latency = 500, testedAt = NOW)
        val fast = node("fast", "🇯🇵 B", latency = 60, testedAt = NOW)
        assertNull(decide(batchLevelFailure = true, servers = listOf(cur, fast), selected = cur))
    }

    // ⑥ Zero real successes this run: nothing proven to connect to,
    // even if the saved results look fresh.
    @Test
    fun zeroRealSuccessReturnsNull() {
        val cur = node("cur", "🇯🇵 A", latency = 500, testedAt = NOW)
        val fast = node("fast", "🇯🇵 B", latency = 60, testedAt = NOW)
        assertNull(decide(realSuccessCount = 0, servers = listOf(cur, fast), selected = cur))
    }

    // ⑦ pickBeforeConnect says "keep selected" (manual pause, healthy
    // selected): connect the selected node — this run just proved it.
    @Test
    fun keepSelectedConnectsFreshSuccessfulSelected() {
        val cur = node("cur", "🇯🇵 A", latency = 500, testedAt = NOW)
        val fast = node("fast", "🇯🇵 B", latency = 60, testedAt = NOW)
        val settings = AutoSelectSettings(manualPaused = true)
        // Premise: the pick itself keeps the selected node here.
        assertNull(AutoSelectEngine.pickBeforeConnect(cur, listOf(cur, fast), settings, all, NOW, FRESH_MS))
        val target = decide(servers = listOf(cur, fast), selected = cur, settings = settings)
        assertEquals("cur", target?.id)
    }

    // ⑧ pickBeforeConnect says "keep selected" but the selected node
    // has no fresh success of its own: stay disconnected.
    @Test
    fun keepSelectedWithStaleSelectedReturnsNull() {
        val cur = node("cur", "🇯🇵 A", latency = 500, testedAt = NOW - 3_600_000L)
        val untested = node("untested", "🇯🇵 B")
        assertNull(AutoSelectEngine.pickBeforeConnect(cur, listOf(cur, untested), AutoSelectSettings(), all, NOW, FRESH_MS))
        assertNull(decide(realSuccessCount = 1, servers = listOf(cur, untested), selected = cur))
    }

    // ⑨ The usable predicate rules at pick time: the fastest node is
    // unusable, so it is never the target — the usable selected node
    // (fresh success this run) is connected instead.
    @Test
    fun unusableFastestNodeIsNotPicked() {
        val bad = node("bad", "🇯🇵 A", latency = 10, testedAt = NOW)
        val good = node("good", "🇯🇵 B", latency = 100, testedAt = NOW)
        val target = decide(
            servers = listOf(bad, good),
            selected = good,
            usable = { it.id != "bad" },
        )
        assertEquals("good", target?.id)
    }

    // ⑩ D: with runMeasuredIds, an hours-old fresh-window winner from
    // OUTSIDE this run (another group, never measured now) cannot be
    // picked — this run's own best wins instead.
    @Test
    fun runMeasuredIdsExcludeStaleWindowWinner() {
        val runBest = node("run-best", "🇯🇵 A", latency = 836, testedAt = NOW)
        // 5 minutes old: outside this run, but inside the test's
        // freshness window (production's window is 16 h — same shape).
        val outsider = node("outsider", "🇯🇵 B", latency = 60, testedAt = NOW - 300_000L)
        // Premise: without the restriction the outsider would win.
        assertEquals("outsider", decide(servers = listOf(runBest, outsider), selected = runBest)?.id)
        val target = FirstTestAutoConnect.decide(
            status = ConnectionStatus.Disconnected,
            runCancelled = false,
            realSuccessCount = 1,
            batchLevelFailure = false,
            servers = listOf(runBest, outsider),
            selected = runBest,
            settings = AutoSelectSettings(),
            usable = all,
            nowMs = NOW,
            freshMs = FRESH_MS,
            runMeasuredIds = setOf("run-best"),
        )
        assertEquals("run-best", target?.id)
    }

    // ⑪ D: an empty run-measured set leaves nothing to connect to, even
    // with fresh saved results everywhere.
    @Test
    fun runMeasuredIdsEmptyReturnsNull() {
        val cur = node("cur", "🇯🇵 A", latency = 500, testedAt = NOW)
        val fast = node("fast", "🇯🇵 B", latency = 60, testedAt = NOW)
        val target = FirstTestAutoConnect.decide(
            status = ConnectionStatus.Disconnected,
            runCancelled = false,
            realSuccessCount = 1,
            batchLevelFailure = false,
            servers = listOf(cur, fast),
            selected = cur,
            settings = AutoSelectSettings(),
            usable = all,
            nowMs = NOW,
            freshMs = FRESH_MS,
            runMeasuredIds = emptySet(),
        )
        assertNull(target)
    }

    // ⑫ D: the keep-selected fallback also stays inside the run set —
    // a selected node this run did not measure is not connected, and a
    // run candidate with no success of its own yields nothing either.
    @Test
    fun keepSelectedFallbackStaysInsideRunSet() {
        val cur = node("cur", "🇯🇵 A", latency = 500, testedAt = NOW)
        val failed = node("failed", "🇯🇵 B", latency = 0, testedAt = NOW)
        val target = FirstTestAutoConnect.decide(
            status = ConnectionStatus.Disconnected,
            runCancelled = false,
            realSuccessCount = 1,
            batchLevelFailure = false,
            servers = listOf(cur, failed),
            selected = cur,
            settings = AutoSelectSettings(manualPaused = true),
            usable = all,
            nowMs = NOW,
            freshMs = FRESH_MS,
            runMeasuredIds = setOf("failed"),
        )
        assertNull(target)
    }

    private companion object {
        const val NOW = 1_800_000_000_000L
        const val FRESH_MS = 600_000L
    }
}
