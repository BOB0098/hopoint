package com.mallocgfw.app.xray

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.util.Log
import com.mallocgfw.app.model.ServerNode
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.net.URL
import java.net.HttpURLConnection
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withContext
import com.mallocgfw.app.model.tr

object NodeLatencyTester {
    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val TOTAL_TIMEOUT_MS = 10_000L
    private const val MAX_TARGET_ATTEMPTS = 3
    private const val MAX_PARALLEL_DIRECT_PROBES = 8

    /** F2 (peer §7 #1): the ecosystem-wide probe target, over HTTPS. */
    private const val PROBE_URL = "https://www.gstatic.com/generate_204"
    /** F2 (peer §7 #3): one probe request waits 5 s; the settings layer's own 5 s default rules when it provides one. */
    private const val PROBE_TIMEOUT_SECONDS = 5

    /** F2 (RC1): probe methods, recorded on the node as ServerNode.latencyProbeMethod. */
    const val METHOD_REAL = "real"
    const val METHOD_TEMP_CORE = "tempCore"
    const val METHOD_TCP = "tcp"

    /** A measured latency plus the method that produced it (F2, RC1: the tiers are no longer invisible). */
    data class MeasureOutcome(val latencyMs: Int, val method: String)

    /**
     * F2: this one node cannot be measured at all right now (its probe
     * config can't be generated, or the final-config gate refused it), so
     * it gets no verdict — unlike [BatchProbeUnavailableException], which
     * is the whole probe pipe failing. Batch callers leave the node
     * unstamped ("unmeasured"); single-test callers surface the reason.
     */
    class NodeUnmeasurableException(message: String, cause: Throwable? = null) : Exception(message, cause)

    /**
     * F2 (peer §7 #2): the ordered probe targets for one run — the user's
     * configured URL first, then the fixed fallbacks, duplicates removed
     * with order kept. The Go probe tries them in order inside one shared
     * budget; the first answer wins and only all of them failing is a
     * failure, so one blocked endpoint can't fake a dead pool.
     */
    internal fun buildProbeUrls(testUrl: String): List<String> =
        (listOf(testUrl, "https://www.gstatic.com/generate_204", "https://www.google.com/generate_204", "http://cp.cloudflare.com/"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    /**
     * S1: a probe that burned its whole timeout without answering. Typed
     * (not a message string) so the batch path can tell "timed out, worth
     * one retry with a longer timeout" apart from "failed fast" — a
     * refused connection or DNS failure fails in milliseconds no matter
     * how long the timeout is, so retesting those only burns time.
     */
    class ProbeTimeoutException(message: String) : IllegalStateException(message)

    /**
     * Batch runs only: the probe pipe itself failed (the probe process
     * couldn't run the measurement, or the pipe is in its failure
     * cooldown), so this node was never actually probed. Deliberately not
     * a [LatencyProbeClient.ProbeUnavailable]: [measureProbed] would
     * swallow that into the per-node fallback and the batch would stamp
     * a "failed" verdict on a node it never measured. Batch callers
     * surface this as one batch-level failure instead (see
     * [LatencyBatchRun]).
     */
    class BatchProbeUnavailableException(message: String, cause: Throwable? = null) : Exception(message, cause)

    /** S1: timeouts are the only failures a longer second pass can rescue. */
    fun isTimeoutFailure(error: Throwable?): Boolean =
        error is ProbeTimeoutException || error is TimeoutCancellationException

    /** See [probeFailureStreak]. */
    private const val PROBE_COOLDOWN_MS = 30_000L
    private const val PROBE_COALESCE_MS = 40L
    private const val DIRECT_NETWORK_WAIT_MS = 1_500L
    private const val TAG = "NodeLatencyTester"
    private val processBindingLock = Any()

    /** UDP-based protocols: a TCP connect to their port proves nothing. */
    private val UDP_PROTOCOLS = setOf("HYSTERIA", "HYSTERIA2", "TUIC", "WIREGUARD", "SHADOWQUIC", "MASQUE")

    /**
     * One temporary core at a time: there is a single Xray instance, so two
     * probes at once would stop each other's core and read each other's
     * latency (testing a whole group starts them together).
     */
    private val temporaryCoreMutex = Mutex()

    /** Direct TCP probes at once; a whole group no longer opens hundreds of connections together. */
    private val directProbePermits = Semaphore(MAX_PARALLEL_DIRECT_PROBES)

    /**
     * S7: one DNS answer per hostname per batch round. A subscription
     * full of dead domains used to re-resolve the same hostname for every
     * node and every attempt; inside a round the first lookup answers
     * every repeat. Keyed by hostname + whether the direct network does
     * the resolving (the two paths can answer differently). Only
     * successful lookups are cached, and the cache never outlives the
     * round — [beginDnsRound]/[endDnsRound] bracket one group test — so
     * no stale answer can leak into a later test. Single tests and the
     * heartbeat never open a round and resolve fresh, as before.
     */
    private data class DnsCacheKey(val host: String, val direct: Boolean)
    private val dnsRoundCache = mutableMapOf<DnsCacheKey, List<InetAddress>>()
    private var dnsRoundActive = false

    /** S7: opens one batch round for [resolveTargets]. */
    fun beginDnsRound() {
        synchronized(dnsRoundCache) {
            dnsRoundCache.clear()
            dnsRoundActive = true
        }
    }

    /** S7: closes the round opened by [beginDnsRound]. */
    fun endDnsRound() {
        synchronized(dnsRoundCache) {
            dnsRoundCache.clear()
            dnsRoundActive = false
        }
    }

    /** S3: a probe that hasn't answered after this long is "no result yet", not silent. */
    private const val PROVISIONAL_AFTER_MS = 1_000L

    /**
     * A user-started test.
     *
     * Nodes Xray runs are timed for real: one request through the node (and
     * its pre-proxy chain) in a separate core ([realProbe]), so a node that
     * accepts connections but no longer works shows as failed, and it works
     * while the VPN is connected, UDP-based nodes included.
     *
     * Nodes the compatibility core runs, and any node when the probe can't be
     * run, use the older tests: a TCP connection to the server, or a
     * temporary core for UDP-like nodes (which needs the VPN off). Those are
     * queued (see above); the time limit only counts once the probe starts.
     *
     * [allowTemporaryCore] is false for a whole group: starting and stopping
     * the core once per failing UDP node takes ten seconds each and a group
     * has hundreds of them, so the batch reports "failed" instead of hanging
     * for an hour.
     */
    suspend fun measure(
        context: Context,
        node: ServerNode,
        allowTemporaryCore: Boolean = true,
        /** a8: the probe address + per-request timeout, from settings (defaults = the old constants). */
        testUrl: String = PROBE_URL,
        timeoutSeconds: Int = PROBE_TIMEOUT_SECONDS,
        /** B-F2: which entry point is measuring; the probe runs under that owner's arbiter lease. */
        owner: SpeedTestOwner = SpeedTestOwner.UI,
        /** Batch runs: a probe-pipe failure aborts as [BatchProbeUnavailableException] instead of falling back per node. */
        batchMode: Boolean = false,
    ): Int = measureDetailed(context, node, allowTemporaryCore, testUrl, timeoutSeconds, owner, batchMode).latencyMs

    /** [measure] plus the method that produced the number, for method-aware write-back (F2, RC1). */
    suspend fun measureDetailed(
        context: Context,
        node: ServerNode,
        allowTemporaryCore: Boolean = true,
        testUrl: String = PROBE_URL,
        timeoutSeconds: Int = PROBE_TIMEOUT_SECONDS,
        owner: SpeedTestOwner = SpeedTestOwner.UI,
        batchMode: Boolean = false,
    ): MeasureOutcome {
        SpeedTestArbiter.bindRuntimeStore(context)
        return SpeedTestArbiter.withSlot(owner, ArbiterKind.LATENCY) {
            measureProbed(context, node, allowTemporaryCore, testUrl, timeoutSeconds, batchMode)
        }!!
    }

    private suspend fun measureProbed(
        context: Context,
        node: ServerNode,
        allowTemporaryCore: Boolean = true,
        testUrl: String = PROBE_URL,
        timeoutSeconds: Int = PROBE_TIMEOUT_SECONDS,
        batchMode: Boolean = false,
    ): MeasureOutcome = withContext(Dispatchers.IO) {
        // F2 (RC4): the probe config comes from the same generator as the
        // connection config. A config that can't be generated, or that
        // the final-config gate refuses, is not a verdict on the node:
        // in batch mode the node is simply unmeasurable this round; a
        // single test falls back to the older tests below, as it did
        // when the probe couldn't run.
        var gateRefused = false
        val config = try {
            probeConfig(context, node)
        } catch (error: LatencyProbeClient.ProbeUnavailable) {
            gateRefused = true
            null
        }
        if (config == null && batchMode) {
            throw NodeUnmeasurableException(
                tr("该节点的探测配置无法生成，本轮未测", "This node's probe config couldn't be generated; it wasn't measured this round", "Не удалось создать конфигурацию проверки этого узла; в этом проходе он не измерялся"),
            )
        }
        if (config != null) {
            if (probePipeCoolingDown()) {
                // The pipe is known-broken for a while. A single test
                // falls back as before; a batch must not stamp every
                // remaining node "failed" for a measurement that never
                // ran, so it reports the pipe failure as a batch failure.
                if (batchMode) {
                    throw BatchProbeUnavailableException(
                        tr("测速服务暂时不可用（探测进程连续失败，正在冷却）", "The speed-test service is briefly unavailable (the probe process failed repeatedly and is cooling down)", "Служба проверки скорости временно недоступна (процесс проверки несколько раз завершался ошибкой и находится в паузе)"),
                    )
                }
            } else {
                try {
                    val latency = realProbe(context, config, testUrl, timeoutSeconds)
                    probeFailureStreak = 0
                    return@withContext MeasureOutcome(latency, METHOD_REAL)
                } catch (error: LatencyProbeClient.ProbeUnavailable) {
                    noteProbePipeFailure()
                    if (batchMode) {
                        throw BatchProbeUnavailableException(
                            tr("测速服务暂时不可用（探测进程未能完成测速）", "The speed-test service is temporarily unavailable (the probe process couldn't complete the test)", "Служба проверки скорости временно недоступна (процесс проверки не смог завершить проверку)"),
                            error,
                        )
                    }
                    Log.w(TAG, "Real probe unavailable for ${node.name}, using the fallback test", error)
                }
            }
        }
        // F2 (RC1): batch runs get no weaker fallback — neither the TCP
        // connect nor a temporary core. A node the real probe couldn't
        // measure is unmeasured this round, never stamped from a weaker
        // signal. (The cooling-down single-test path above reaches here
        // only outside batch mode.)
        if (batchMode) {
            throw NodeUnmeasurableException(
                tr("真探针不可用，本轮未测", "The real probe was unavailable; this node wasn't measured this round", "Настоящая проверка недоступна; в этом проходе узел не измерялся"),
            )
        }
        if (gateRefused) {
            // The gate refusal is a probe-pipe fact, not a node verdict:
            // don't let a fallback tier turn it into a latency either.
            throw NodeUnmeasurableException(tr("最终配置校验未通过，探测未执行", "The final config check refused the probe config; the probe didn't run", "Итоговая проверка отклонила конфигурацию проверки; проверка не выполнялась"))
        }
        if (requiresCoreProbe(node)) {
            if (!allowTemporaryCore) {
                throw IllegalStateException(
                    tr("临时内核探测已跳过（批量测速）", "The temporary-core probe was skipped (batch test)", "Проверка временным ядром пропущена (пакетная проверка)"),
                )
            }
            // The outer bound follows the timeout (+12s slack, same rule as
            // the real probe's wait), never below the old 10s.
            val totalTimeoutMs = maxOf(TOTAL_TIMEOUT_MS, (timeoutSeconds + 12) * 1_000L)
            MeasureOutcome(
                temporaryCoreMutex.withLock { withTimeout(totalTimeoutMs) { measureViaTemporaryXray(context, node, testUrl, timeoutSeconds) } },
                METHOD_TEMP_CORE,
            )
        } else {
            MeasureOutcome(
                directProbePermits.withPermit { withTimeout(TOTAL_TIMEOUT_MS) { measureViaDirectPort(context, node) } },
                METHOD_TCP,
            )
        }
    }

    /**
     * S3: staged reporting (Hiddify `on_demand_timeouts` 1s/3s/10s, product
     * shape only — the probe itself is unchanged). Runs the same real probe
     * as [measure]; if it hasn't answered after [provisionalAfterMs],
     * [onProvisional] fires once so the UI can show a "no result yet"
     * placeholder instead of leaving the row on its pre-test state, and
     * the real result (or failure) still comes through the return value /
     * exception. A probe that answers fast never fires the callback.
     */
    suspend fun measureStaged(
        context: Context,
        node: ServerNode,
        allowTemporaryCore: Boolean = true,
        testUrl: String = PROBE_URL,
        timeoutSeconds: Int = PROBE_TIMEOUT_SECONDS,
        provisionalAfterMs: Long = PROVISIONAL_AFTER_MS,
        onProvisional: () -> Unit = {},
        owner: SpeedTestOwner = SpeedTestOwner.UI,
        batchMode: Boolean = false,
    ): Int = measureStagedDetailed(context, node, allowTemporaryCore, testUrl, timeoutSeconds, provisionalAfterMs, onProvisional, owner, batchMode).latencyMs

    /** [measureStaged] plus the producing method, for method-aware write-back (F2, RC1). */
    suspend fun measureStagedDetailed(
        context: Context,
        node: ServerNode,
        allowTemporaryCore: Boolean = true,
        testUrl: String = PROBE_URL,
        timeoutSeconds: Int = PROBE_TIMEOUT_SECONDS,
        provisionalAfterMs: Long = PROVISIONAL_AFTER_MS,
        onProvisional: () -> Unit = {},
        owner: SpeedTestOwner = SpeedTestOwner.UI,
        batchMode: Boolean = false,
    ): MeasureOutcome = coroutineScope {
        val deferred = async { measureDetailed(context, node, allowTemporaryCore, testUrl, timeoutSeconds, owner = owner, batchMode = batchMode) }
        val answeredQuickly = withTimeoutOrNull(provisionalAfterMs) { deferred.join() } != null
        if (!answeredQuickly) onProvisional()
        deferred.await()
    }

    /**
     * When the probe process itself is broken (it can't start, it died, it
     * never answers), every node would wait out the bind and batch timeouts
     * before falling back. Three such failures in a row skip it for a while.
     */
    @Volatile
    private var probeFailureStreak = 0

    @Volatile
    private var probeCoolDownUntilMs = 0L

    private fun probePipeCoolingDown(): Boolean = System.currentTimeMillis() < probeCoolDownUntilMs

    private fun noteProbePipeFailure() {
        if (++probeFailureStreak >= 3) {
            probeFailureStreak = 0
            probeCoolDownUntilMs = System.currentTimeMillis() + PROBE_COOLDOWN_MS
            Log.w(TAG, "The probe process failed three times in a row; falling back for ${PROBE_COOLDOWN_MS / 1000}s")
        }
    }

    /**
     * The VPN service's heartbeat: a background measurement (B-F2) — it
     * never queues behind a user-started test and never delays one.
     * When any speed-test run holds the arbiter slot it throws
     * [SpeedTestSkippedException] and the heartbeat skips this round.
     */
    suspend fun measureHeartbeat(context: Context, node: ServerNode): Int {
        SpeedTestArbiter.bindRuntimeStore(context)
        return SpeedTestArbiter.withSlot(SpeedTestOwner.HEARTBEAT, ArbiterKind.LATENCY, background = true) {
            measureHeartbeatProbed(context, node)
        } ?: throw SpeedTestSkippedException("a speed test is already running; heartbeat skipped this round")
    }

    private suspend fun measureHeartbeatProbed(context: Context, node: ServerNode): Int = withContext(Dispatchers.IO) {
        // UDP-like nodes still can't be heartbeat-checked reliably while
        // connected (the pre-F2 limitation, kept verbatim).
        if (requiresUdpLikeProbe(node) && VpnServiceController.isActuallyRunning(context)) {
            throw UnsupportedOperationException(heartbeatFallbackUnsupportedMessage(node))
        }
        // F2: the heartbeat measures the same way a manual test does —
        // the real probe over the same-source config. The old direct-TCP
        // fallback is gone: a bare connect said nothing about whether
        // traffic flows, yet its number fed failover. When the real
        // probe can't run, this round is skipped, not faked.
        val state = com.mallocgfw.app.core.AppController.load(context)
        val config = try {
            probeConfig(context, node)
        } catch (error: LatencyProbeClient.ProbeUnavailable) {
            throw SpeedTestSkippedException("heartbeat skipped: the probe config was refused (${error.message})")
        } ?: throw SpeedTestSkippedException("heartbeat skipped: no probe config for this node")
        if (probePipeCoolingDown()) {
            throw SpeedTestSkippedException("heartbeat skipped: the probe pipe is cooling down")
        }
        try {
            val latency = realProbe(context, config, state.settings.delayTestUrl, state.settings.delayTestTimeoutSeconds)
            probeFailureStreak = 0
            latency
        } catch (error: LatencyProbeClient.ProbeUnavailable) {
            noteProbePipeFailure()
            throw SpeedTestSkippedException("heartbeat skipped: the real probe was unavailable (${error.message})")
        }
    }

    /**
     * Whether testing [node] needs the VPN off: only UDP-like nodes that the
     * real probe can't cover (they run in the compatibility core).
     */
    fun requiresDisconnectToTest(context: Context, node: ServerNode): Boolean =
        requiresCoreProbe(node) && VpnServiceController.isActuallyRunning(context) && runCatching { probeConfig(context, node) }.getOrNull() == null

    /**
     * F2 (RC4): the probe config is a full VPN config from the same
     * generator the connection path uses ([XrayConfigFactory.buildVpn]),
     * with the production argument shape of XrayCoreManager.startVpn —
     * the same settings resolution and the node's own subscription
     * ConfigOverride, single-node (keepTop = null). The old minimal
     * probe-only generation path drifted from the running config, which
     * is where "tests fine, connects dead" came from. The generated
     * config passes [FinalConfigGate] before it is used; a refusal is a
     * [LatencyProbeClient.ProbeUnavailable] (the probe didn't run), not
     * a verdict on the node. Null when the config can't be generated at
     * all. Only state the :probe process already reads is used here
     * (AppController.load), nothing main-process-only.
     */
    internal fun probeConfig(context: Context, node: ServerNode): String? =
        buildProbeConfig(com.mallocgfw.app.core.AppController.load(context), node)

    /** [probeConfig] over an already-loaded state (split out for tests). */
    internal fun buildProbeConfig(state: com.mallocgfw.app.model.PersistedAppState, node: ServerNode): String? {
        val config = runCatching {
            val settings = state.settings
            val byId = state.servers.associateBy { it.id }
            val runNode = byId[node.id] ?: node
            // Per-subscription override (a3), exactly as startVpn: only
            // the subscription holding this node contributes a fragment.
            val overrideJson = state.subscriptions.firstOrNull { it.id == runNode.groupId }?.configOverrideJson.orEmpty()
            XrayConfigFactory.buildVpn(
                node = runNode,
                availableServers = state.servers,
                logLevel = settings.logLevel.wireValue,
                globalProxyEnabled = settings.globalProxyEnabled,
                geoRoutingRegion = settings.geoRoutingRegion,
                homeSitesDirect = com.mallocgfw.app.model.RuleSourceManager.homeSitesDirect(state.ruleSources),
                proxyQuicEnabled = settings.proxyQuicEnabled,
                fallbackDirect = settings.fallbackDirect,
                keepTop = null,
                overrideJson = overrideJson,
            )
        }.getOrNull() ?: return null
        FinalConfigGate.incompatibility(config)?.let { reason ->
            throw LatencyProbeClient.ProbeUnavailable(FinalConfigGate.failureMessage(reason))
        }
        return config
    }

    // ---- real probe: requests coalesced into batches of LatencyProbeClient.MAX_BATCH ----

    // The URL + timeout ride with the request: a batch is coalesced from
    // one test run (one settings value), and the batch uses the first
    // request's values for the whole pingBatch call.
    private class ProbeRequest(val config: String, val result: CompletableDeferred<Int>, val testUrl: String, val timeoutSeconds: Int) {
        /** F2: the ordered multi-target list derived from [testUrl] (see [buildProbeUrls]). */
        val urls: List<String> get() = buildProbeUrls(testUrl)
    }

    private val probeQueue = Channel<ProbeRequest>(Channel.UNLIMITED)
    private val probeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val probeWorkerStarted = AtomicBoolean(false)

    private suspend fun realProbe(context: Context, config: String, testUrl: String, timeoutSeconds: Int): Int {
        val request = ProbeRequest(config, CompletableDeferred(), testUrl, timeoutSeconds)
        startProbeWorker(context.applicationContext)
        probeQueue.send(request)
        return try {
            // A probe request never waits forever: the worker could die
            // between the queue and the answer (a process that didn't
            // start, an aborted batch), and a caller blocked on
            // [CompletableDeferred.await] would then keep the UI's
            // "testing" state for the rest of the session. The bound must
            // cover the queue as well as the probe: callers run a bounded
            // number of probes at once (the group test has 6 workers for
            // batches of 5), so a request waits behind at most one batch
            // whose binder call may itself run to its own bound
            // (timeout + 10s) — two binder bounds plus the worker's 12s
            // start-up slack. The old single-batch bound converted
            // requests queued behind one slow batch into probe-pipe
            // failures, which then tripped the pipe cooldown and the
            // per-node fallbacks behind it.
            withTimeout((2 * (timeoutSeconds + 10) + 12) * 1_000L) { request.result.await() }
        } catch (error: kotlinx.coroutines.TimeoutCancellationException) {
            throw LatencyProbeClient.ProbeUnavailable("the probe didn't answer in time", error)
        }
    }

    private fun startProbeWorker(context: Context) {
        if (!probeWorkerStarted.compareAndSet(false, true)) return
        probeScope.launch {
            try {
                for (first in probeQueue) {
                    // Testing a group asks for all its nodes at once: let them arrive.
                    delay(PROBE_COALESCE_MS)
                    val batch = mutableListOf(first)
                    while (batch.size < LatencyProbeClient.MAX_BATCH) {
                        batch += probeQueue.tryReceive().getOrNull() ?: break
                    }
                    answerBatch(context, batch)
                }
            } finally {
                // One batch that blew up must not take every later test with it:
                // without this the queue would fill up and no answer ever come.
                probeWorkerStarted.set(false)
            }
        }
    }

    private suspend fun answerBatch(context: Context, batch: List<ProbeRequest>) {
        val testUrl = batch.first().testUrl
        val timeoutSeconds = batch.first().timeoutSeconds
        val results = runCatching {
            LatencyProbeClient.pingBatch(
                context,
                batch.map { LatencyProbeClient.Item(it.config) },
                timeoutSeconds,
                testUrl,
                batch.first().urls,
            )
        }
        batch.forEachIndexed { index, request ->
            runCatching {
                val outcome = results.map { it[index] }
                val result = outcome.getOrNull()
                when {
                    result == null -> request.result.completeExceptionally(
                        outcome.exceptionOrNull() as? LatencyProbeClient.ProbeUnavailable
                            ?: LatencyProbeClient.ProbeUnavailable("probe failed", outcome.exceptionOrNull()),
                    )
                    result.delayMs != null -> request.result.complete(result.delayMs)
                    result.timedOut -> request.result.completeExceptionally(
                        ProbeTimeoutException(tr("节点在 $timeoutSeconds 秒内没有响应。", "The node didn't answer within $timeoutSeconds s.", "Узел не ответил за $timeoutSeconds с.")),
                    )
                    // The outbound couldn't even be built in the probe core:
                    // not a verdict on the node, so the fallback test decides.
                    isProbeSetupError(result.error) -> request.result.completeExceptionally(
                        LatencyProbeClient.ProbeUnavailable(result.error.orEmpty()),
                    )
                    else -> request.result.completeExceptionally(
                        IllegalStateException(
                            tr("经节点访问测试地址失败", "The test request through the node failed", "Тестовый запрос через узел не прошёл") +
                                // Go puts the request in front: Head "http://…": <the reason>.
                                result.error?.replace(Regex("^[A-Za-z]+ \"[^\"]*\": "), "")
                                    ?.takeIf { it.isNotBlank() }?.let { "：${it.take(120)}" }.orEmpty(),
                        ),
                    )
                }
            }.onFailure { error ->
                request.result.completeExceptionally(
                    error as? LatencyProbeClient.ProbeUnavailable
                        ?: LatencyProbeClient.ProbeUnavailable(error.message ?: "probe failed", error),
                )
            }
        }
    }

    /** libXray's messages for a config it couldn't prepare (xray/ping_batch.go). */
    internal fun isProbeSetupError(error: String?): Boolean {
        val text = error?.lowercase().orEmpty()
        return listOf("failed to build outbound", "ping config", "ping xray json", "outbound tag", "depends on", "dependency cycle")
            .any { it in text }
    }

    fun requiresCoreProbe(node: ServerNode): Boolean {
        val protocol = node.protocol.trim().uppercase()
        val transport = node.transport.trim().uppercase()
        if (protocol in UDP_PROTOCOLS) return true
        if (transport in setOf("GRPC", "KCP", "MKCP")) return true
        if ("HYSTERIA" in transport || "QUIC" in transport) return true
        return false
    }

    fun supportsHeartbeatFallback(node: ServerNode): Boolean = !requiresUdpLikeProbe(node)

    fun heartbeatFallbackUnsupportedMessage(node: ServerNode): String {
        return tr("当前 ${node.protocol}/${node.transport} 节点无法在连接中后台做可靠心跳，因此不支持自动切备用节点。", "${node.protocol}/${node.transport} nodes can't be checked reliably in the background while connected, so automatic fallback isn't supported.", "Узлы ${node.protocol}/${node.transport} нельзя надёжно проверять в фоне во время подключения, поэтому автоматическое переключение на резервный узел не поддерживается.")
    }

    private fun requiresUdpLikeProbe(node: ServerNode): Boolean {
        val protocol = node.protocol.trim().uppercase()
        val transport = node.transport.trim().uppercase()
        return protocol in UDP_PROTOCOLS ||
            transport in setOf("KCP", "MKCP") ||
            "HYSTERIA" in transport ||
            "QUIC" in transport
    }

    private suspend fun measureViaTemporaryXray(context: Context, node: ServerNode, testUrl: String = PROBE_URL, timeoutSeconds: Int = PROBE_TIMEOUT_SECONDS): Int {
        if (VpnServiceController.isActuallyRunning(context)) {
            error(tr("当前已连接 VPN，这类节点请先断开当前连接后再检测。", "VPN is connected. Disconnect first to test this kind of node.", "VPN подключён. Чтобы проверить такой узел, сначала отключитесь."))
        }
        val startedAt = System.nanoTime()
        XrayCoreManager.start(context, node).getOrElse { throw it }
        // A2: the generation this start produced. The finally below may
        // stop the core only while that generation is still the running
        // instance — if a VPN connect started its own core meanwhile,
        // the generation has moved on and this probe must not stop it.
        val myGeneration = XrayCoreManager.standaloneGeneration()
        return try {
            // Authenticated SOCKS inbound of the temporary core; the JDK SOCKS
            // client gets credentials from LocalProxyRuntime's scoped Authenticator.
            // HttpURLConnection (not Https): the configured probe URL may be
            // plain http (the default is), and https URLs are HttpURLConnections too.
            val proxy = LocalProxyRuntime.current()?.socks?.socksProxy()
                ?: error(tr("临时 Xray 的本地代理未就绪。", "The temporary Xray local proxy isn't ready.", "Локальный прокси временного Xray не готов."))
            val connection = (URL(testUrl).openConnection(proxy) as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutSeconds * 1_000
                readTimeout = timeoutSeconds * 1_000
                instanceFollowRedirects = true
            }
            try {
                val responseCode = connection.responseCode
                if (responseCode !in 200..399) {
                    error(tr("代理探测返回异常状态码：$responseCode", "The proxy probe returned an unexpected status code: $responseCode", "Проверка прокси вернула неожиданный код: $responseCode"))
                }
            } finally {
                connection.disconnect()
            }
            ((System.nanoTime() - startedAt) / 1_000_000L).toInt().coerceAtLeast(1)
        } finally {
            // A2: guarded stop — a no-op when the running core is no
            // longer the instance this probe started.
            XrayCoreManager.stopIfOwner(myGeneration)
        }
    }

    private suspend fun measureViaDirectPort(context: Context, node: ServerNode): Int {
        val startedAt = System.nanoTime()
        val host = node.address.trim().trim('[', ']')
        val port = node.port.trim().toIntOrNull()?.takeIf { it in 1..65535 }
            ?: error(tr("节点端口无效：${node.port}", "Invalid node port: ${node.port}", "Неверный порт узла: ${node.port}"))
        val vpnRunning = VpnServiceController.isActuallyRunning(context)
        val directNetwork = if (vpnRunning) findDirectNetwork(context) else null
        val targets = resolveTargets(context, host, directNetwork, vpnRunning)
        var lastError: Throwable? = null

        for (target in targets.take(MAX_TARGET_ATTEMPTS)) {
            runCatching {
                Log.d(
                    TAG,
                    "Testing ${node.name} via ${target.hostAddress}:$port, " +
                        "directNetwork=${directNetwork != null}, vpnRunning=$vpnRunning",
                )
                val socket = if (vpnRunning && directNetwork != null) {
                    directNetwork.socketFactory.createSocket()
                } else {
                    Socket().apply {
                        if (vpnRunning && !VpnServiceController.protectSocket(this)) {
                            error(tr("无法绕过当前 VPN 进行节点检测。", "Couldn't bypass the current VPN to test the node.", "Не удалось обойти текущий VPN для проверки узла."))
                        }
                    }
                }
                socket.use {
                    socket.connect(
                        InetSocketAddress(target, port),
                        CONNECT_TIMEOUT_MS,
                    )
                }
            }.onSuccess {
                val elapsedMs = ((System.nanoTime() - startedAt) / 1_000_000L).toInt()
                Log.d(TAG, "Latency success for ${node.name}: ${elapsedMs}ms")
                return elapsedMs.coerceAtLeast(1)
            }.onFailure {
                Log.w(TAG, "Latency attempt failed for ${node.name} via ${target.hostAddress}:${node.port}", it)
                lastError = it
            }
        }
        throw (lastError ?: IllegalStateException(tr("无法建立到节点的 TCP 连接。", "Couldn't open a TCP connection to the node.", "Не удалось установить TCP-соединение с узлом.")))
    }

    private suspend fun findDirectNetwork(context: Context): Network? {
        val connectivityManager = context.getSystemService(ConnectivityManager::class.java) ?: return null
        return snapshotDirectNetworks(connectivityManager, DIRECT_NETWORK_WAIT_MS).firstOrNull()
    }

    private fun resolveTargets(
        context: Context,
        address: String,
        directNetwork: Network?,
        vpnRunning: Boolean,
    ): List<InetAddress> {
        if (looksLikeIpLiteral(address)) {
            return listOf(InetAddress.getByName(address))
        }
        if (vpnRunning && directNetwork == null) {
            error(tr("当前未找到可用于直连的底层网络，无法在 VPN 开启时直连解析节点域名。", "No underlying network for direct connections, so the node domain can't be resolved while VPN is on.", "Нет базовой сети для прямого подключения: при включённом VPN домен узла разрешить нельзя."))
        }
        // S7: inside a batch round, a hostname resolved once answers
        // every repeat from the cache.
        val dnsKey = DnsCacheKey(address, directNetwork != null)
        synchronized(dnsRoundCache) {
            if (dnsRoundActive) dnsRoundCache[dnsKey]?.let { return it }
        }
        val resolved = runCatching {
            (directNetwork?.getAllByName(address) ?: InetAddress.getAllByName(address)).toList()
        }.recoverCatching { error ->
            if (!vpnRunning || directNetwork == null) throw error
            Log.w(TAG, "Direct network DNS lookup failed for $address, retrying with process binding", error)
            resolveByTemporarilyBindingProcess(context, directNetwork, address)
        }.getOrThrow()
        if (resolved.isEmpty()) error(tr("无法解析节点域名。", "Couldn't resolve the node domain.", "Не удалось разрешить домен узла."))
        return resolved.sortedByDescending { it is Inet4Address }.also { sorted ->
            synchronized(dnsRoundCache) {
                if (dnsRoundActive) dnsRoundCache[dnsKey] = sorted
            }
        }
    }

    private fun resolveByTemporarilyBindingProcess(
        context: Context,
        network: Network,
        address: String,
    ): List<InetAddress> {
        val connectivityManager = context.getSystemService(ConnectivityManager::class.java)
            ?: error(tr("无法访问系统网络服务。", "Couldn't access the system network service.", "Нет доступа к сетевой службе системы."))
        synchronized(processBindingLock) {
            val originalNetwork = connectivityManager.boundNetworkForProcess
            val changed = originalNetwork != network
            try {
                if (changed && !connectivityManager.bindProcessToNetwork(network)) {
                    error(tr("无法切换到直连网络进行域名解析。", "Couldn't switch to the direct network to resolve the domain.", "Не удалось переключиться на прямую сеть для разрешения домена."))
                }
                return InetAddress.getAllByName(address).toList()
            } finally {
                if (changed) {
                    connectivityManager.bindProcessToNetwork(originalNetwork)
                }
            }
        }
    }

    private fun looksLikeIpLiteral(value: String): Boolean {
        return value.contains(':') || value.all { it.isDigit() || it == '.' }
    }
}
