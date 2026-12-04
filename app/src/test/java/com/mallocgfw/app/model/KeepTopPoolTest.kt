package com.mallocgfw.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * F2 KeepTop pool selection: the fastest N by the self-learned score,
 * selected node always the head, fresh measurements only, and a single
 * node when there is nothing to balance across. Pure function, no I/O.
 */
class KeepTopPoolTest {
    @Before
    fun english() {
        AppTextLanguage.current = TextLanguage.English
    }

    private fun node(
        id: String,
        name: String,
        latency: Int = 0,
        testedAtMs: Long = if (latency > 0) NOW else 0L,
        history: NodeQualityHistory = NodeQualityHistory(),
    ) = ServerNode(
        id = id, groupId = "g", name = name, code = id, subscription = "s", region = "", latencyMs = latency,
        protocol = "VLESS", security = "tls", transport = "tcp", description = "", address = "$id.example.com", port = "443",
        flow = "", stable = latency > 0, favorite = false, rawUri = "",
        latencyTestedAtMs = testedAtMs, qualityHistory = history,
    )

    /** History from (age before NOW, latency or null for a failed test) pairs. */
    private fun history(vararg samples: Pair<Long, Int?>) = NodeQualityHistory(
        samples.map { (ageMs, ms) -> NodeQualitySample(NOW - ageMs, ms) },
    )

    private val HOUR = 3_600_000L
    private val all: (ServerNode) -> Boolean = { true }
    private fun settings(count: Int = 5) = AppStateStore.defaultSettings().copy(keepTopCount = count)

    private fun select(selected: ServerNode, servers: List<ServerNode>, settings: AppSettings = settings()) =
        KeepTopPool.select(selected, servers, settings, all, NOW)

    @Test
    fun disabledOrNoSelectionIsSingleNode() {
        val nodes = listOf(node("a", "A", 100), node("b", "B", 200))
        assertNull(select(nodes[0], nodes, settings().copy(keepTopEnabled = false)))
        assertNull(KeepTopPool.select(null, nodes, settings(), all, NOW))
    }

    @Test
    fun selectedIsHeadAndFastestFillThePool() {
        // Selected is the slowest of the measured set: it still heads the
        // pool, and the fastest others fill the remaining seats.
        val selected = node("slow", "Slow", 900)
        val nodes = listOf(
            selected,
            node("a", "A", 100),
            node("b", "B", 200),
            node("c", "C", 300),
            node("d", "D", 400),
            node("e", "E", 500),
        )
        val pool = select(selected, nodes)!!
        assertEquals(listOf("slow", "a", "b", "c", "d"), pool.members.map { it.id })
        assertEquals(LoadBalanceStrategy.RoundRobin, pool.strategy)
    }

    @Test
    fun staleStoredStrategiesFallBackToRoundRobin() {
        // User decision 2026-12-04: ConsistentHash / Sticky were removed
        // (no native Xray equivalent). A device that stored one of them —
        // e.g. Sticky tapped before the removal — must read back as
        // RoundRobin, not crash and not keep an invalid value.
        val json = AppStateStore.serializeState(
            PersistedAppState(
                serverGroups = emptyList(),
                servers = emptyList(),
                subscriptions = emptyList(),
                ruleSources = emptyList(),
                recentImports = emptyList(),
                protectedApps = emptyList(),
                selectedServerId = "",
                proxyMode = ProxyMode.Smart,
                settings = AppStateStore.defaultSettings(),
            ),
        )
        json.getJSONObject("settings").put("loadBalanceStrategy", "Sticky")
        assertEquals(LoadBalanceStrategy.RoundRobin, AppStateStore.parseState(json).settings.loadBalanceStrategy)
        json.getJSONObject("settings").put("loadBalanceStrategy", "ConsistentHash")
        assertEquals(LoadBalanceStrategy.RoundRobin, AppStateStore.parseState(json).settings.loadBalanceStrategy)
    }

    @Test
    fun countLimitsThePool() {
        val selected = node("s", "S", 100)
        val nodes = listOf(selected, node("a", "A", 120), node("b", "B", 130), node("c", "C", 140))
        assertEquals(listOf("s", "a"), select(selected, nodes, settings(count = 2))!!.members.map { it.id })
    }

    @Test
    fun oneMeasuredNodeIsSingleNode() {
        val selected = node("s", "S", 100)
        val nodes = listOf(selected, node("a", "A"), node("b", "B"))
        assertNull(select(selected, nodes))
    }

    @Test
    fun staleAndUntestedNodesNeverJoin() {
        val selected = node("s", "S", 100)
        val stale = node("old", "Old", 50, testedAtMs = NOW - 25 * HOUR)
        val fresh = node("f", "F", 200)
        val untested = node("u", "U")
        val pool = select(selected, listOf(selected, stale, fresh, untested))!!
        assertEquals(listOf("s", "f"), pool.members.map { it.id })
    }

    @Test
    fun learnedScoreBeatsALuckyLatestSample() {
        // A: latest 100 ms, but two recent failures drag its learned score
        // down (effective ~400 ms). B: steady 300 ms. B ranks first.
        val selected = node("s", "S", 100)
        val flaky = node("a", "A", 100, history = history(HOUR to null, 2 * HOUR to null, 3 * HOUR to 100))
        val steady = node("b", "B", 300, history = history(HOUR to 300, 2 * HOUR to 300))
        val pool = select(selected, listOf(selected, flaky, steady))!!
        assertEquals(listOf("s", "b", "a"), pool.members.map { it.id })
        assertTrue(KeepTopPool.effectiveLatencyMs(flaky, NOW) > KeepTopPool.effectiveLatencyMs(steady, NOW))
    }

    @Test
    fun poolFiltersFollowAutoSelect() {
        // Info nodes (provider notices) never join, even when measured.
        val selected = node("s", "S", 100)
        val info = node("i", "剩余流量：100 GB", 50)
        val good = node("g", "G", 200)
        val pool = select(selected, listOf(selected, info, good))!!
        assertEquals(listOf("s", "g"), pool.members.map { it.id })
    }

    @Test
    fun memberTagsAreStable() {
        assertEquals("keeptop-0", KeepTopPool.memberTag(0))
        assertEquals("keeptop-4", KeepTopPool.memberTag(4))
        assertEquals("proxy", KeepTopPool.BALANCER_TAG)
    }

    companion object {
        const val NOW = 1_800_000_000_000L
    }
}
