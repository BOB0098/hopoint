package com.mallocgfw.app.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AutoSelectTest {
    @Before
    fun english() {
        AppTextLanguage.current = TextLanguage.English
    }

    private fun node(id: String, name: String, latency: Int = 0, group: String = "g", bps: Long = 0, favorite: Boolean = false, history: NodeQualityHistory = NodeQualityHistory()) = ServerNode(
        id = id, groupId = group, name = name, code = id, subscription = "s", region = "", latencyMs = latency,
        protocol = "VLESS", security = "tls", transport = "tcp", description = "", address = "$id.example.com", port = "443",
        flow = "", stable = latency > 0, favorite = favorite, rawUri = "",
        downloadBps = bps, downloadTestedAtMs = if (bps != 0L) NOW else 0L,
        qualityHistory = history,
    )

    /** History from (age before NOW, latency or null for a failed test) pairs. */
    private fun history(vararg samples: Pair<Long, Int?>) = NodeQualityHistory(
        samples.map { (ageMs, ms) -> NodeQualitySample(NOW - ageMs, ms) },
    )

    private val HOUR = 3_600_000L
    private val DAY = 24 * HOUR

    private fun state(vararg nodes: ServerNode) = PersistedAppState(
        serverGroups = emptyList(),
        servers = nodes.toList(),
        subscriptions = emptyList(),
        ruleSources = emptyList(),
        recentImports = emptyList(),
        protectedApps = emptyList(),
        selectedServerId = nodes.firstOrNull()?.id.orEmpty(),
        proxyMode = ProxyMode.Smart,
        settings = AppStateStore.defaultSettings(),
    )

    private val all: (ServerNode) -> Boolean = { true }

    @Test
    fun regionsComeFromFlagsNamesAndCodes() {
        assertEquals("JP", NodeRegions.detect("🇯🇵 东京 01")?.code)
        assertEquals("HK", NodeRegions.detect("香港 IEPL 02")?.code)
        assertEquals("US", NodeRegions.detect("US-LosAngeles-3")?.code)
        assertEquals("SG", NodeRegions.detect("sg01 | 1x")?.code)
        assertEquals("GB", NodeRegions.detect("🇬🇧 London")?.code)
        // Relays name the entry city too: the exit wins over mainland China.
        assertEquals("HK", NodeRegions.detect("上海 → 香港 IPLC")?.code)
        assertEquals("CN", NodeRegions.detect("上海电信")?.code)
        // Words that merely contain a code or a short word are not countries.
        assertNull(NodeRegions.detect("Plus Premium"))
        assertNull(NodeRegions.detect("NO.1 Fast"))
        assertEquals("🇯🇵", NodeRegions.flagOf("JP"))
    }

    @Test
    fun poolDropsInfoEntriesRatesAndKeywords() {
        val nodes = listOf(
            node("a", "🇯🇵 Tokyo 01"),
            node("b", "剩余流量：100 GB"),
            node("c", "🇯🇵 Tokyo x3"),
            node("d", "🇯🇵 Tokyo Game"),
            node("e", "🇭🇰 HK IEPL", favorite = true),
            node("f", "🇯🇵 Osaka", group = "other"),
        )
        val settings = AutoSelectSettings(skipInfoNodes = true, skipHighRate = true, excludeKeywords = "game")
        assertEquals(listOf("a", "e", "f"), AutoSelectEngine.pool(nodes, settings, all).map { it.id })
        assertEquals(listOf("e"), AutoSelectEngine.pool(nodes, settings.copy(favoritesOnly = true), all).map { it.id })
        assertEquals(listOf("e"), AutoSelectEngine.pool(nodes, settings.copy(includeKeywords = "IEPL 专线"), all).map { it.id })
        assertEquals(listOf("f"), AutoSelectEngine.pool(nodes, settings.copy(groupIds = listOf("other")), all).map { it.id })
        assertEquals(3.0, AutoSelectEngine.rateOf("Tokyo x3")!!, 0.0)
        assertEquals(1.5, AutoSelectEngine.rateOf("倍率:1.5 新加坡")!!, 0.0)
        assertEquals(2.0, AutoSelectEngine.rateOf("美国 2倍")!!, 0.0)
        assertNull(AutoSelectEngine.rateOf("Hysteria2 Tokyo"))
    }

    @Test
    fun exclusionsSayWhyNodesAreLeftOut() {
        val nodes = listOf(
            node("a", "🇯🇵 Tokyo 01", favorite = true),
            node("b", "🇭🇰 HK 01"),
            node("c", "剩余流量：100 GB"),
            node("d", "🇺🇸 US Game"),
        )
        val settings = AutoSelectSettings(favoritesOnly = true, excludeKeywords = "game")
        assertEquals(
            mapOf(AutoSelectEngine.Exclusion.Favorite to 3),
            AutoSelectEngine.exclusions(nodes, settings, all),
        )
        assertEquals(
            mapOf(AutoSelectEngine.Exclusion.Exclude to 1, AutoSelectEngine.Exclusion.Info to 1),
            AutoSelectEngine.exclusions(nodes, settings.copy(favoritesOnly = false), all),
        )
        assertTrue(NodeRegions.all.any { it.code == "HK" })
    }

    @Test
    fun preferredCountriesAreTriedInOrder() {
        val nodes = listOf(node("jp1", "🇯🇵 A"), node("jp2", "🇯🇵 B"), node("hk", "🇭🇰 C"), node("us", "🇺🇸 D"))
        val settings = AutoSelectSettings(regionMode = AutoRegionMode.Preferred, regions = listOf("JP", "HK"))
        val pool = AutoSelectEngine.pool(nodes, settings, all)
        val fine = AutoSelectEngine.Measurements(mapOf("jp1" to 300, "jp2" to 200, "hk" to 50, "us" to 10))
        assertEquals(listOf("jp2", "jp1"), AutoSelectEngine.rank(pool, settings, fine, NOW).map { it.node.id })
        // Japan all down: Hong Kong, never the US.
        val jpDown = AutoSelectEngine.Measurements(mapOf("jp1" to null, "jp2" to null, "hk" to 50, "us" to 10))
        assertEquals(listOf("hk"), AutoSelectEngine.rank(pool, settings, jpDown, NOW).map { it.node.id })
        val allDown = AutoSelectEngine.Measurements(mapOf("jp1" to null, "jp2" to null, "hk" to null, "us" to 10))
        assertTrue(AutoSelectEngine.rank(pool, settings, allDown, NOW).isEmpty())
        assertEquals(listOf("us"), AutoSelectEngine.rank(pool, settings.copy(leaveRegionWhenAllDown = true), allDown, NOW).map { it.node.id })
    }

    @Test
    fun keepCurrentCountryStaysInIt() {
        val nodes = listOf(node("jp1", "🇯🇵 A"), node("jp2", "🇯🇵 B"), node("us", "🇺🇸 D"))
        val settings = AutoSelectSettings(regionMode = AutoRegionMode.KeepCurrent, lockedRegion = "JP")
        val pool = AutoSelectEngine.pool(nodes, settings, all)
        val m = AutoSelectEngine.Measurements(mapOf("jp1" to null, "jp2" to 400, "us" to 20))
        val decision = AutoSelectEngine.decide(nodes[0], pool, AutoSelectEngine.rank(pool, settings, m, NOW), settings, m, initial = false, nowMs = NOW, lastSwitchAtMs = 0)
        assertEquals("jp2", (decision as AutoSelectEngine.Decision.Switch).target.id)
        assertTrue(decision.failover)
    }

    @Test
    fun switchPoliciesAndThresholds() {
        val cur = node("cur", "🇯🇵 A")
        val fast = node("fast", "🇯🇵 B")
        val pool = listOf(cur, fast)
        fun decide(settings: AutoSelectSettings, curMs: Int?, fastMs: Int, initial: Boolean = false, lastSwitch: Long = 0): AutoSelectEngine.Decision {
            val m = AutoSelectEngine.Measurements(mapOf("cur" to curMs, "fast" to fastMs))
            return AutoSelectEngine.decide(cur, pool, AutoSelectEngine.rank(pool, settings, m, NOW), settings, m, initial, NOW, lastSwitch)
        }
        val better = AutoSelectSettings(policy = AutoSwitchPolicy.WhenBetter, latencyToleranceMs = 100)
        assertTrue(decide(better, 300, 150) is AutoSelectEngine.Decision.Switch)
        // Within the threshold: stay.
        assertTrue(decide(better, 200, 150) is AutoSelectEngine.Decision.Stay)
        // Too soon after the last switch.
        assertTrue(decide(better, 300, 150, lastSwitch = NOW - 60_000L) is AutoSelectEngine.Decision.Stay)
        // Only on failure: a faster node is no reason, a failed check is.
        val onFailure = AutoSelectSettings(policy = AutoSwitchPolicy.OnFailure)
        assertTrue(decide(onFailure, 900, 50) is AutoSelectEngine.Decision.Stay)
        assertTrue(decide(onFailure, null, 50) is AutoSelectEngine.Decision.Switch)
        // Once per connection: the first look may improve, later ones may not.
        val onConnect = AutoSelectSettings(policy = AutoSwitchPolicy.OnConnect)
        assertTrue(decide(onConnect, 300, 50, initial = true) is AutoSelectEngine.Decision.Switch)
        assertTrue(decide(onConnect, 300, 50, initial = false) is AutoSelectEngine.Decision.Stay)
    }

    @Test
    fun downloadCriterionComparesSpeeds() {
        val cur = node("cur", "🇯🇵 A", bps = 2_000_000)
        val faster = node("faster", "🇯🇵 B", bps = 5_000_000)
        val slight = node("slight", "🇯🇵 C", bps = 2_200_000)
        val untested = node("untested", "🇯🇵 D")
        val settings = AutoSelectSettings(criterion = AutoSelectCriterion.Download, speedTolerancePercent = 30)
        val m = AutoSelectEngine.Measurements(mapOf("cur" to 300, "faster" to 400, "slight" to 100, "untested" to 10))
        val ranked = AutoSelectEngine.rank(listOf(cur, faster, slight, untested), settings, m, NOW)
        // Tested nodes first by speed; the untested one after, despite its latency.
        assertEquals(listOf("faster", "slight", "cur", "untested"), ranked.map { it.node.id })
        val decision = AutoSelectEngine.decide(cur, listOf(cur, faster, slight, untested), ranked, settings, m, false, NOW, 0)
        assertEquals("faster", (decision as AutoSelectEngine.Decision.Switch).target.id)
        // Only slightly faster: below the 30% threshold.
        val close = AutoSelectEngine.rank(listOf(cur, slight), settings, m, NOW)
        assertTrue(AutoSelectEngine.decide(cur, listOf(cur, slight), close, settings, m, false, NOW, 0) is AutoSelectEngine.Decision.Stay)
    }

    @Test
    fun outOfRangeNodeIsLeft() {
        val cur = node("cur", "🇺🇸 A", latency = 50)
        val jp = node("jp", "🇯🇵 B")
        val settings = AutoSelectSettings(policy = AutoSwitchPolicy.OnFailure, regionMode = AutoRegionMode.Preferred, regions = listOf("JP"))
        val pool = AutoSelectEngine.pool(listOf(cur, jp), settings, all)
        val m = AutoSelectEngine.Measurements(mapOf("cur" to 50, "jp" to 200))
        val decision = AutoSelectEngine.decide(cur, pool, AutoSelectEngine.rank(pool, settings, m, NOW), settings, m, false, NOW, 0)
        assertEquals("jp", (decision as AutoSelectEngine.Decision.Switch).target.id)
    }

    @Test
    fun beforeConnectUsesSavedResultsOnly() {
        val cur = node("cur", "🇯🇵 A", latency = 500).copy(latencyTestedAtMs = NOW)
        val fast = node("fast", "🇯🇵 B", latency = 60).copy(latencyTestedAtMs = NOW)
        val stale = node("stale", "🇯🇵 C", latency = 5).copy(latencyTestedAtMs = NOW - 3_600_000L)
        val settings = AutoSelectSettings(enabled = true)
        assertEquals("fast", AutoSelectEngine.pickBeforeConnect(cur, listOf(cur, fast, stale), settings, all, NOW, freshMs = 600_000L)?.id)
        // Nothing fresh: keep the selected node.
        assertNull(AutoSelectEngine.pickBeforeConnect(cur, listOf(cur.copy(latencyTestedAtMs = 0), stale), settings, all, NOW, freshMs = 600_000L))
    }

    @Test
    fun beforeConnectLeavesFreshlyFailedSelectedNode() {
        val settings = AutoSelectSettings(enabled = true)
        // Selected node failed its latest test (fresh): leave it for the best.
        val dead = node("dead", "🇯🇵 A", latency = 0).copy(latencyTestedAtMs = NOW)
        val fast = node("fast", "🇯🇵 B", latency = 60).copy(latencyTestedAtMs = NOW)
        assertEquals("fast", AutoSelectEngine.pickBeforeConnect(dead, listOf(dead, fast), settings, all, NOW, freshMs = 600_000L)?.id)
        // Same failure, but stale: no fresh evidence — keep the selected node.
        val staleDead = dead.copy(latencyTestedAtMs = NOW - 3_600_000L)
        assertNull(AutoSelectEngine.pickBeforeConnect(staleDead, listOf(staleDead, fast), settings, all, NOW, freshMs = 600_000L))
        // Failed selected node, nothing else works: stay put.
        assertNull(AutoSelectEngine.pickBeforeConnect(dead, listOf(dead), settings, all, NOW, freshMs = 600_000L))
    }

    @Test
    fun manualPauseStillFailsOver() {
        val cur = node("cur", "🇯🇵 A")
        val fast = node("fast", "🇯🇵 B")
        val pool = listOf(cur, fast)
        val settings = AutoSelectSettings(manualPaused = true)
        // Fresh failure of the node in use: the pause does not stop failover.
        val failed = AutoSelectEngine.Measurements(mapOf("cur" to null, "fast" to 50))
        val decision = AutoSelectEngine.decide(cur, pool, AutoSelectEngine.rank(pool, settings, failed, NOW), settings, failed, initial = false, nowMs = NOW, lastSwitchAtMs = 0)
        assertEquals("fast", (decision as AutoSelectEngine.Decision.Switch).target.id)
        assertTrue(decision.failover)
    }

    @Test
    fun manualPauseKeepsHealthyCurrentWhenBetterExists() {
        val cur = node("cur", "🇯🇵 A")
        val fast = node("fast", "🇯🇵 B")
        val pool = listOf(cur, fast)
        val settings = AutoSelectSettings(manualPaused = true)
        val m = AutoSelectEngine.Measurements(mapOf("cur" to 900, "fast" to 50))
        // Unpaused this switches (900 vs 50, tolerance 100); paused it stays.
        assertTrue(AutoSelectEngine.decide(cur, pool, AutoSelectEngine.rank(pool, settings, m, NOW), settings, m, initial = false, nowMs = NOW, lastSwitchAtMs = 0) is AutoSelectEngine.Decision.Stay)
    }

    @Test
    fun failoverSwitchClearsManualPauseButBetterSwitchKeepsIt() {
        // FlClash fallback's "a dead pin clears itself": the node the
        // user picked by hand is gone after a failover switch, so the
        // pause goes with it; a "better" switch leaves the user on the
        // node they picked, so the pause stays.
        val paused = AutoSelectSettings(manualPaused = true)
        assertFalse(AutoSelectEngine.settingsAfterSwitch(paused, failover = true).manualPaused)
        assertTrue(AutoSelectEngine.settingsAfterSwitch(paused, failover = false).manualPaused)
        assertFalse(AutoSelectEngine.settingsAfterSwitch(AutoSelectSettings(), failover = true).manualPaused)
    }

    @Test
    fun manualPausePickBeforeConnectKeepsHealthySelected() {
        val settings = AutoSelectSettings(manualPaused = true)
        // Healthy selected node, fresh results: connect uses the selected
        // node, not the fastest.
        val cur = node("cur", "🇯🇵 A", latency = 500).copy(latencyTestedAtMs = NOW)
        val fast = node("fast", "🇯🇵 B", latency = 60).copy(latencyTestedAtMs = NOW)
        assertNull(AutoSelectEngine.pickBeforeConnect(cur, listOf(cur, fast), settings, all, NOW, freshMs = 600_000L))
        // Same, but the selected node freshly failed: switch to the best.
        val dead = node("dead", "🇯🇵 A", latency = 0).copy(latencyTestedAtMs = NOW)
        assertEquals("fast", AutoSelectEngine.pickBeforeConnect(dead, listOf(dead, fast), settings, all, NOW, freshMs = 600_000L)?.id)
        // Healthy selected node outside the chosen groups, nothing fresh:
        // the manual choice still stands.
        val grouped = AutoSelectSettings(manualPaused = true, groupIds = listOf("other"))
        val staleCur = node("cur", "🇯🇵 A", latency = 500).copy(latencyTestedAtMs = NOW - 3_600_000L)
        val other = node("other", "🇯🇵 B", latency = 60, group = "other").copy(latencyTestedAtMs = NOW - 3_600_000L)
        assertNull(AutoSelectEngine.pickBeforeConnect(staleCur, listOf(staleCur, other), grouped, all, NOW, freshMs = 600_000L))
    }

    @Test
    fun settingsSurviveJsonAndFixBadValues() {
        val settings = AutoSelectSettings(
            enabled = true, manualPaused = true, groupIds = listOf("a"), regionMode = AutoRegionMode.Preferred, regions = listOf("jp", "HK"),
            criterion = AutoSelectCriterion.Balanced, policy = AutoSwitchPolicy.OnConnect, checkIntervalMinutes = 30,
        ).normalized()
        assertEquals(settings, AutoSelectSettings.fromJson(JSONObject(settings.toJson().toString())))
        assertEquals(listOf("JP", "HK"), settings.regions)
        val bad = AutoSelectSettings.fromJson(JSONObject().put("checkIntervalMinutes", 7).put("criterion", "Nope"))
        assertEquals(480, bad.checkIntervalMinutes)
        assertEquals(AutoSelectCriterion.Latency, bad.criterion)
        assertTrue(bad.enabled)
        assertFalse(bad.manualPaused)
    }

    @Test
    fun fastestFreshUsesThePickBeforeConnectAperture() {
        // A4: fresh + stable + in-pool wins; a stale "fastest", a hidden
        // node and an unmeasured node never get offered. The window is
        // 2x the check interval; this scenario pins a 5 min interval
        // (10 min window) — the built-in interval is 8 h since U8.
        val settings = AutoSelectSettings(checkIntervalMinutes = 5)
        val staleFast = node("a", "A", latency = 50).copy(latencyTestedAtMs = NOW - 11 * 60_000L)
        val freshSlow = node("b", "B", latency = 500).copy(latencyTestedAtMs = NOW - 1 * 60_000L)
        val hiddenFast = node("c", "C", latency = 40).copy(latencyTestedAtMs = NOW - 1 * 60_000L, hiddenUnsupported = true)
        val unmeasured = node("d", "D")
        assertEquals("b", AutoSelectEngine.fastestFresh(listOf(staleFast, freshSlow, hiddenFast, unmeasured), settings, all, NOW)?.id)
        assertNull(AutoSelectEngine.fastestFresh(listOf(staleFast, hiddenFast, unmeasured), settings, all, NOW))
        assertNull(AutoSelectEngine.fastestFresh(emptyList(), settings, all, NOW))
    }

    @Test
    fun freshnessWindowIsTwiceTheCheckInterval() {
        // A3: one window for every auto-select decision — evaluate, the
        // failover hooks, pickBeforeConnect and KeepTopPool all read it.
        // The window follows the interval: the built-in 8 h interval
        // (U8) gives a 16 h window, a stored 5 min interval gives 10 min.
        val settings = AutoSelectSettings()
        assertEquals(960 * 60_000L, AutoSelectEngine.freshMs(settings))
        assertEquals(20 * 60_000L, AutoSelectEngine.freshMs(settings.copy(checkIntervalMinutes = 10)))
        val fiveMin = AutoSelectSettings(checkIntervalMinutes = 5)
        val fresh = node("a", "A", latency = 100).copy(latencyTestedAtMs = NOW - 9 * 60_000L)
        val stale = node("b", "B", latency = 100).copy(latencyTestedAtMs = NOW - 11 * 60_000L)
        val never = node("c", "C")
        assertTrue(AutoSelectEngine.isFresh(fresh, fiveMin, NOW))
        assertFalse(AutoSelectEngine.isFresh(stale, fiveMin, NOW))
        assertFalse(AutoSelectEngine.isFresh(never, fiveMin, NOW))
    }

    @Test
    fun checkIntervalDefaultIsEightHoursAndStoredValuesStay() {
        // U8 (2026-12-06): the built-in cadence is 8 h, Karing's
        // auto-select default; the old 5 min re-tested far too often.
        // Parsing keeps stored values exactly as they are — moving a
        // stored 5 (the old default) to 480 is the one-time job of
        // AppStateStore.migrateSettingsSubtraction, not of fromJson.
        assertEquals(480, AutoSelectSettings().checkIntervalMinutes)
        assertEquals(5, AutoSelectSettings.fromJson(JSONObject().put("checkIntervalMinutes", 5)).checkIntervalMinutes)
        assertEquals(10, AutoSelectSettings.fromJson(JSONObject().put("checkIntervalMinutes", 10)).checkIntervalMinutes)
    }

    @Test
    fun historyScoreIsTheWeightedLatencyScale() {
        // One 100 ms sample: 1000 / (100 + 50), and the inverse gives 100 back.
        val single = history(0L to 100)
        assertEquals(1_000.0 / 150.0, single.score(NOW)!!, 0.001)
        assertEquals(100, NodeQualityHistory.effectiveLatencyMs(single.score(NOW)!!))
        // No successes, or nothing at all, means no score: the node is untested.
        assertNull(history(0L to null, HOUR to null).score(NOW))
        assertNull(NodeQualityHistory().score(NOW))
        assertNull(NodeQualityHistory.fromJson(null).score(NOW))
    }

    @Test
    fun historyScoreDecaysOldBadResults() {
        // 2000 ms six days ago, 100 ms just now: the old result counts ~1/64.
        val mixed = history(6 * DAY to 2000, 0L to 100)
        val effective = NodeQualityHistory.effectiveLatencyMs(mixed.score(NOW)!!)
        assertTrue("old bad result should have faded, got $effective", effective in 95..110)
        // Only samples older than 7 days: nothing is known any more.
        assertNull(history(8 * DAY to 50).score(NOW))
        // Recording a fresh sample drops the stale ones, and history is capped.
        val pruned = history(8 * DAY to 50).record(100, NOW)
        assertEquals(listOf(100), pruned.samples.map { it.latencyMs })
        val capped = (1..15).fold(NodeQualityHistory()) { acc, i -> acc.record(100 + i, NOW + i) }
        assertEquals(NodeQualityHistory.MAX_SAMPLES, capped.samples.size)
        assertEquals(104, capped.samples.first().latencyMs)
    }

    @Test
    fun historyScorePenalisesRepeatedFailures() {
        // Flaky: fast once (60 ms) then five failures in the last hours.
        val flaky = history(0L to 60, HOUR to null, 2 * HOUR to null, 3 * HOUR to null, 4 * HOUR to null, 5 * HOUR to null)
        // Steady: 250 ms, four times, no failures.
        val steady = history(0L to 250, HOUR to 250, 2 * HOUR to 250, 3 * HOUR to 250)
        assertTrue(steady.score(NOW)!! > flaky.score(NOW)!!)
        val flakyEffective = NodeQualityHistory.effectiveLatencyMs(flaky.score(NOW)!!)
        assertTrue("flaky node should look slow, got $flakyEffective", flakyEffective in 550..580)
        assertEquals(250, NodeQualityHistory.effectiveLatencyMs(steady.score(NOW)!!))
    }

    @Test
    fun rankPicksStableOverLucky() {
        val flaky = node("flaky", "🇯🇵 A", latency = 60, history = history(0L to 60, HOUR to null, 2 * HOUR to null, 3 * HOUR to null, 4 * HOUR to null, 5 * HOUR to null))
        val steady = node("steady", "🇯🇵 B", latency = 250, history = history(0L to 250, HOUR to 250, 2 * HOUR to 250, 3 * HOUR to 250))
        val settings = AutoSelectSettings()
        val m = AutoSelectEngine.Measurements(mapOf("flaky" to 60, "steady" to 250))
        val ranked = AutoSelectEngine.rank(listOf(flaky, steady), settings, m, NOW)
        // Latest latency says flaky (60 ms); learned history says steady.
        assertEquals(listOf("steady", "flaky"), ranked.map { it.node.id })
        assertEquals(250, ranked[0].effectiveLatencyMs)
        // And the switch follows the learned score, not the latest sample.
        val decision = AutoSelectEngine.decide(flaky, listOf(flaky, steady), ranked, settings, m, initial = false, nowMs = NOW, lastSwitchAtMs = 0)
        assertEquals("steady", (decision as AutoSelectEngine.Decision.Switch).target.id)
    }

    @Test
    fun historyDoesNotResurrectUnmeasuredNodes() {
        val ghost = node("ghost", "🇯🇵 A", latency = 50, history = history(0L to 50)).copy(latencyTestedAtMs = NOW)
        val measured = node("measured", "🇯🇵 B", latency = 400)
        val settings = AutoSelectSettings()
        // Only "measured" was checked this round: the ghost's good history
        // does not put it in the ranking. Untested still sorts last (absent).
        val m = AutoSelectEngine.Measurements(mapOf("measured" to 400))
        assertEquals(listOf("measured"), AutoSelectEngine.rank(listOf(ghost, measured), settings, m, NOW).map { it.node.id })
        // A node whose history is failures only and that failed again is out too.
        val failed = node("failed", "🇯🇵 C", history = history(0L to null, HOUR to null))
        val m2 = AutoSelectEngine.Measurements(mapOf("measured" to 400, "failed" to null))
        assertEquals(listOf("measured"), AutoSelectEngine.rank(listOf(failed, measured), settings, m2, NOW).map { it.node.id })
    }

    @Test
    fun pickBeforeConnectUsesHistoryScore() {
        val settings = AutoSelectSettings(enabled = true)
        val cur = node("cur", "🇯🇵 A", latency = 200, history = history(0L to 200, HOUR to 200, 2 * HOUR to 200)).copy(latencyTestedAtMs = NOW)
        val flaky = node("flaky", "🇯🇵 B", latency = 60, history = history(0L to 60, HOUR to null, 2 * HOUR to null, 3 * HOUR to null, 4 * HOUR to null, 5 * HOUR to null)).copy(latencyTestedAtMs = NOW)
        // The flaky node is faster right now, but it keeps failing: stay.
        assertNull(AutoSelectEngine.pickBeforeConnect(cur, listOf(cur, flaky), settings, all, NOW, freshMs = 600_000L))
        // Same latest latencies, no history: the faster node wins, as before.
        val plainCur = node("cur", "🇯🇵 A", latency = 200).copy(latencyTestedAtMs = NOW)
        val plainFast = node("flaky", "🇯🇵 B", latency = 60).copy(latencyTestedAtMs = NOW)
        assertEquals("flaky", AutoSelectEngine.pickBeforeConnect(plainCur, listOf(plainCur, plainFast), settings, all, NOW, freshMs = 600_000L)?.id)
    }

    @Test
    fun historySurvivesSavingAndOldSavesHaveNone() {
        val withHistory = node("a", "🇯🇵 A", latency = 100, history = history(0L to 100, HOUR to null))
        val restored = AppStateStore.parseState(AppStateStore.serializeState(state(withHistory))).servers.single()
        assertEquals(withHistory.qualityHistory, restored.qualityHistory)
        assertEquals(100, restored.latencyMs)
        // A save from before scoring has no qualityHistory key: empty history.
        val json = AppStateStore.serializeState(state(withHistory))
        json.getJSONArray("servers").getJSONObject(0).remove("qualityHistory")
        assertEquals(NodeQualityHistory(), AppStateStore.parseState(json).servers.single().qualityHistory)
        // Re-importing / editing keeps the learned history with the measurements.
        val fresh = node("a", "🇯🇵 A", latency = 0)
        assertEquals(NodeQualityHistory(), fresh.qualityHistory)
        assertEquals(withHistory.qualityHistory, fresh.withMeasurementsOf(withHistory).qualityHistory)
    }

    @Test
    fun manualLockOffKeepsExplicitChoice() {
        // Default-on is untouched by the new fields.
        assertTrue(AutoSelectSettings().enabled)
        // A user who turned auto-select off by picking a node by hand keeps
        // that choice through save / load, history or no history.
        val off = AutoSelectSettings(enabled = false)
        assertEquals(off, AutoSelectSettings.fromJson(JSONObject(off.toJson().toString())))
        assertFalse(AutoSelectSettings.fromJson(JSONObject().put("enabled", false)).enabled)
    }

    @Test
    fun speedTestServersBuildUrls() {
        assertEquals("https://speed.cloudflare.com/__down?bytes=1024", SpeedTestServers.url(SpeedTestServers.CLOUDFLARE, 1024))
        assertEquals("https://example.com/big.bin", SpeedTestServers.url(" https://example.com/big.bin ", 1))
        assertNull(SpeedTestServers.url("ftp://example.com/x", 1))
    }

    private companion object {
        const val NOW = 1_800_000_000_000L
    }

    @Test
    fun futureLatencyStampIsNotFresh() {
        // B-F4: a stamp 30 days ahead (restored from a faster-clock device)
        // used to count as fresh until the clock caught up with it.
        val fiveMin = AutoSelectSettings(checkIntervalMinutes = 5)
        val future = node("f", "F", latency = 100).copy(latencyTestedAtMs = NOW + 30 * DAY)
        assertFalse(AutoSelectEngine.isFresh(future, fiveMin, NOW))
    }

}
