package com.mallocgfw.app.xray

import android.content.Context
import android.net.ConnectivityManager
import com.mallocgfw.app.core.AppController
import com.mallocgfw.app.core.StateOps
import com.mallocgfw.app.model.AutoSelectEngine
import com.mallocgfw.app.model.ConnectionStatus
import com.mallocgfw.app.model.PersistedAppState
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.model.measurementAgeMs
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * S2/F1 — background monitoring (Hiddify `monitoring` product shape, Hopoint
 * app layer: Xray has no monitoring concept, so the app schedules the rounds
 * itself).
 *
 * Two legs, one round ([runRound]):
 * - background: [com.mallocgfw.app.sync.MonitorWorker], a WorkManager
 *   periodic worker. WorkManager cannot tick faster than 15 minutes, so the
 *   configured interval is clamped up to 15 minutes there.
 * - foreground: a timer in MallocGfwApp that ticks on the configured
 *   interval (1–60 min) while the app is resumed and the VPN is connected.
 *
 * A round only runs while the VPN is connected (latency numbers only mean
 * something against the live tunnel's network), reuses the existing
 * [NodeLatencyTester.measure] path (no new probe logic, no new probe
 * channel), and persists through the existing node store
 * ([StateOps.setNodeLatencies] — [ServerNode.latencyMs] /
 * [ServerNode.latencyTestedAtMs] survive subscription refreshes via
 * `withMeasurementsOf`). No new storage is created.
 *
 * Traffic / battery trade-off (deliberate, logged here so it isn't
 * rediscovered): a probe is one small request per node, so rounds run on
 * any network type (metered or not) and with no charging requirement —
 * the same cost as the user tapping "测延迟" once per interval. A full
 * round of hundreds of nodes still takes minutes (libXray serializes
 * `pingBatch`), so nodes measured within the interval are skipped and a
 * round already running is not started twice.
 */
object NodeMonitor {
    /**
     * WorkManager periodic work cannot tick faster than 15 minutes
     * (PeriodicWorkRequestBuilder enforces a 15-minute minimum). Hiddify's
     * default interval is 10 minutes, which the background leg therefore
     * cannot honour — the foreground leg is what makes sub-15-minute
     * intervals real.
     */
    const val WORK_MIN_INTERVAL_MINUTES = 15

    /** Same bound as the group test: libXray serializes pingBatch, so more workers only queue. */
    private const val MONITOR_WORKERS = 6

    /** Results are written back in batches of this size, like the group test. */
    private const val FLUSH_EVERY = 10

    private const val MINUTE_MS = 60_000L

    /** The interval WorkManager actually gets: the setting, clamped to 1–60 min, then to the 15-minute floor. */
    fun effectiveWorkIntervalMinutes(configuredMinutes: Int): Int =
        configuredMinutes.coerceIn(1, 60).coerceAtLeast(WORK_MIN_INTERVAL_MINUTES)

    /**
     * Fresh: measured within one interval. A fresh failure counts too — it
     * is still a measurement, and re-probing a dead node every round is
     * exactly the cost monitoring exists to avoid.
     */
    fun isLatencyFresh(node: ServerNode, intervalMinutes: Int, nowMs: Long = System.currentTimeMillis()): Boolean =
        measurementAgeMs(node.latencyTestedAtMs, nowMs)?.let { it < intervalMinutes.coerceIn(1, 60) * MINUTE_MS } == true

    /**
     * Stale: older than two intervals, never measured, or dated in the
     * future (B-F4). This is the
     * threshold the UI already uses for its stale (moon) mark.
     */
    fun isLatencyStale(node: ServerNode, intervalMinutes: Int, nowMs: Long = System.currentTimeMillis()): Boolean =
        measurementAgeMs(node.latencyTestedAtMs, nowMs)?.let { it >= intervalMinutes.coerceIn(1, 60) * MINUTE_MS * 2 } ?: true

    /**
     * Hiddify monitoring order (S5's ordering, reused here so the round and
     * the manual test agree): fastest first, untested in the middle, failed
     * last — the user sees the fastest nodes refresh first.
     */
    fun sortForMonitoring(nodes: List<ServerNode>): List<ServerNode> = nodes.sortedWith(
        compareBy<ServerNode> {
            when {
                it.latencyMs > 0 -> 0
                it.latencyTestedAtMs == 0L -> 1
                else -> 2
            }
        }.thenBy { if (it.latencyMs > 0) it.latencyMs else Int.MAX_VALUE },
    )

    /**
     * The group being monitored: the group holding the selected server
     * (the group the VPN is using). Nothing selected: every server.
     */
    fun monitorNodes(state: PersistedAppState): List<ServerNode> {
        val groupId = state.servers.firstOrNull { it.id == state.selectedServerId }?.groupId
        return if (groupId.isNullOrBlank()) state.servers else state.servers.filter { it.groupId == groupId }
    }

    data class MonitorResult(
        val tested: Int = 0,
        val succeeded: Int = 0,
        val failed: Int = 0,
        val skippedFresh: Int = 0,
        val skippedUnsupported: Int = 0,
        /** Why no round ran; null when a round ran. */
        val skippedReason: String? = null,
        val durationMs: Long = 0L,
    )

    /** A round already running (background worker vs foreground tick, or two ticks). */
    private val roundRunning = AtomicBoolean(false)

    /**
     * Failover trigger (2026-12-04): a monitoring round that finds the node
     * carrying traffic freshly failed must wake automatic selection at once
     * instead of waiting for its next tick. The failover itself
     * stays the existing machinery — this only asks for a check
     * ([AutoSelectRunner.requestCheck]): the service loop re-probes the
     * current node once and switches on a second failure, so one flaky
     * probe never flaps the live tunnel. A round only runs while connected,
     * so the check request only ever lands on a live loop; when the setting
     * is off there is no loop to wake and nothing is asked.
     * Freshness is the shared auto-select window
     * ([AutoSelectEngine.isFresh]): a failure older than that is the next
     * round's job, not this one's.
     */
    private fun maybeRequestFailoverCheck(app: Context) {
        val state = runCatching { AppController.load(app) }.getOrNull() ?: return
        if (!state.settings.autoSelect.enabled) return
        val activeId = VpnRuntimeStore.snapshot.value.activeServerId?.takeIf { it.isNotBlank() } ?: return
        val active = state.servers.firstOrNull { it.id == activeId } ?: return
        val nowMs = System.currentTimeMillis()
        if (active.latencyMs > 0 || !AutoSelectEngine.isFresh(active, state.settings.autoSelect, nowMs)) return
        AppLogManager.append(app, "AUTO", "当前节点 ${active.name} 最新延迟检测失败，请求立即复核（自动选择）")
        AutoSelectRunner.requestCheck()
    }

    /**
     * One monitoring round: current group's nodes, fastest first, skipping
     * nodes measured within the interval and nodes that need the VPN off to
     * test (same skip as the group test's `beginLatencyTest` — stamping
     * them "failed" would be a lie: the probe can't run, the node may be
     * fine). Returns the counts; never throws — callers log and move on.
     */
    suspend fun runRound(context: Context): MonitorResult {
        if (!roundRunning.compareAndSet(false, true)) {
            return MonitorResult(skippedReason = "上一轮监测还在跑")
        }
        // B-F2: monitoring is a background measurement — when any
        // speed-test run holds the arbiter slot, this round yields
        // instead of queueing probes behind it and distorting both.
        val lease = SpeedTestArbiter.tryAcquire(SpeedTestOwner.MONITOR, ArbiterKind.LATENCY)
            ?: return MonitorResult(skippedReason = "已有测速在跑，本轮监测跳过").also { roundRunning.set(false) }
        val startedAtMs = System.currentTimeMillis()
        try {
            val app = context.applicationContext
            AppController.init(app)
            // The tunnel lives in this process's XrayVpnService: refresh
            // reconciles a stale saved "connected" with the real service state.
            VpnRuntimeStore.refresh(app)
            if (VpnRuntimeStore.snapshot.value.status != ConnectionStatus.Connected) {
                AppLogManager.append(app, "MONITOR", "后台监测跳过：VPN 未连接")
                return MonitorResult(skippedReason = "VPN 未连接", durationMs = System.currentTimeMillis() - startedAtMs)
            }
            if (!hasNetwork(app)) {
                AppLogManager.append(app, "MONITOR", "后台监测跳过：当前没有可用网络")
                return MonitorResult(skippedReason = "没有可用网络", durationMs = System.currentTimeMillis() - startedAtMs)
            }
            val state = AppController.load(app)
            val interval = state.settings.monitorIntervalMinutes
            val now = System.currentTimeMillis()
            val ordered = sortForMonitoring(monitorNodes(state))
            val toTest = mutableListOf<ServerNode>()
            var skippedFresh = 0
            var skippedUnsupported = 0
            for (node in ordered) {
                when {
                    isLatencyFresh(node, interval, now) -> skippedFresh++
                    NodeLatencyTester.requiresDisconnectToTest(app, node) -> skippedUnsupported++
                    else -> toTest.add(node)
                }
            }
            if (toTest.isEmpty()) {
                AppLogManager.append(app, "MONITOR", "后台监测跳过：${ordered.size} 个节点都在间隔内测过")
                // Failover (2026-12-04): nothing to probe, but the node in
                // use may already carry a fresh failure — that is still
                // worth waking automatic selection for.
                maybeRequestFailoverCheck(app)
                return MonitorResult(
                    skippedFresh = skippedFresh,
                    skippedUnsupported = skippedUnsupported,
                    skippedReason = "全部节点都在间隔内测过",
                    durationMs = System.currentTimeMillis() - startedAtMs,
                )
            }
            // Batched write-back: per-result state edits recompose the whole
            // nodes list per result when the app is open (the 12:46 storm).
            val batched = mutableMapOf<String, Int?>()
            // B-F2 freshness: when each node's measurement started, so a
            // long round cannot overwrite fresher results with late ones.
            val batchedStartedAt = mutableMapOf<String, Long>()
            // F2 (RC1): the producing method per node, for method-aware
            // write-back (a TCP result never lands in latencyMs).
            val batchedMethods = mutableMapOf<String, String>()
            var tested = 0
            var succeeded = 0
            fun flushBatch() {
                var starts: Map<String, Long> = emptyMap()
                var methods: Map<String, String> = emptyMap()
                val batch = synchronized(batched) {
                    if (batched.isEmpty()) return
                    starts = batchedStartedAt.toMap()
                    batchedStartedAt.clear()
                    methods = batchedMethods.toMap()
                    batchedMethods.clear()
                    batched.toMap().also { batched.clear() }
                }
                AppController.edit { StateOps.setNodeLatencies(it, batch, startedAtMs = starts.values.minOrNull() ?: System.currentTimeMillis(), methods = methods) }
            }
            try {
                val work = Channel<ServerNode>(Channel.UNLIMITED)
                toTest.forEach { work.trySend(it) }
                work.close()
                coroutineScope {
                    repeat(minOf(MONITOR_WORKERS, toTest.size)) {
                        launch {
                            for (node in work) {
                                // Cancellation is not a measurement: a
                                // cancelled round must not stamp the node
                                // failed (runCatching would swallow it).
                                val nodeStartedAtMs = System.currentTimeMillis()
                                // F2: the monitor is a batch path — no TCP
                                // or temporary-core fallback, and a node
                                // that couldn't be measured (or a broken
                                // probe pipe) is skipped unstamped rather
                                // than stamped failed.
                                var skipNode = false
                                var method = ""
                                val latency = try {
                                    NodeLatencyTester.measureDetailed(
                                        app,
                                        node,
                                        allowTemporaryCore = false,
                                        testUrl = state.settings.delayTestUrl,
                                        timeoutSeconds = state.settings.delayTestTimeoutSeconds,
                                        owner = SpeedTestOwner.MONITOR,
                                        batchMode = true,
                                    ).also { method = it.method }.latencyMs
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: NodeLatencyTester.NodeUnmeasurableException) {
                                    skipNode = true
                                    null
                                } catch (_: NodeLatencyTester.BatchProbeUnavailableException) {
                                    skipNode = true
                                    null
                                } catch (_: Exception) {
                                    null
                                }
                                if (skipNode) continue
                                var flushNow = false
                                synchronized(batched) {
                                    batched[node.id] = latency
                                    batchedStartedAt[node.id] = nodeStartedAtMs
                                    if (method.isNotBlank()) batchedMethods[node.id] = method
                                    tested++
                                    if (latency != null) succeeded++
                                    flushNow = batched.size >= FLUSH_EVERY
                                }
                                if (flushNow) flushBatch()
                            }
                        }
                    }
                }
            } finally {
                // A cancelled round (foreground timer restarted, worker
                // stopped) still keeps what it measured.
                flushBatch()
            }
            val result = MonitorResult(
                tested = tested,
                succeeded = succeeded,
                failed = tested - succeeded,
                skippedFresh = skippedFresh,
                skippedUnsupported = skippedUnsupported,
                durationMs = System.currentTimeMillis() - startedAtMs,
            )
            AppLogManager.append(
                app,
                "MONITOR",
                "后台监测完成：测了 ${result.tested} 个节点，${result.succeeded} 个可用，跳过新鲜 ${result.skippedFresh} 个、需断开测 ${result.skippedUnsupported} 个，用时 ${result.durationMs / 1000} 秒",
            )
            // Failover (2026-12-04): the round just measured the nodes —
            // if the one carrying traffic failed, wake automatic selection
            // now instead of waiting for its next tick.
            maybeRequestFailoverCheck(app)
            return result
        } finally {
            SpeedTestArbiter.release(lease)
            roundRunning.set(false)
        }
    }

    private fun hasNetwork(context: Context): Boolean = runCatching {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        manager.activeNetwork != null
    }.getOrDefault(false)
}
