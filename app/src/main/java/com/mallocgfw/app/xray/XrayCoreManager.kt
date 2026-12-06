package com.mallocgfw.app.xray

import com.mallocgfw.app.model.RuleSourceManager
import com.mallocgfw.app.model.AppDnsMode
import com.mallocgfw.app.model.AppSettings
import com.mallocgfw.app.model.ConfigSource
import com.mallocgfw.app.model.CustomConfig
import com.mallocgfw.app.model.DnsInput
import com.mallocgfw.app.model.EffectiveConfig
import com.mallocgfw.app.model.KeepTopConfig
import com.mallocgfw.app.model.KeepTopPool
import com.mallocgfw.app.model.PerAppRouting
import com.mallocgfw.app.model.StreamingMediaManager
import com.mallocgfw.app.model.StreamingRoutingSetup
import com.mallocgfw.app.model.normalizedAppVpnMtu

import android.content.Context
import android.os.Build
import android.util.Log
import com.mallocgfw.app.core.AppController
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.model.XrayNamedOutbound
import com.mallocgfw.app.model.XrayRoutingRule
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import libXray.LibXray
import org.json.JSONObject
import com.mallocgfw.app.model.tr

enum class XrayCoreStatus {
    Idle,
    Preparing,
    Ready,
    Starting,
    Running,
    Failed,
}

data class XrayCoreSnapshot(
    val status: XrayCoreStatus = XrayCoreStatus.Idle,
    val abi: String? = null,
    val version: String? = null,
    val message: String? = null,
    val localSocksPort: Int? = null,
    val localHttpPort: Int? = null,
    val activeServerName: String? = null,
    /**
     * Structured category of the failure that put the core in
     * [XrayCoreStatus.Failed] (see [CoreFailure]); null unless Failed.
     * Consumers (the VPN service's retry logic, the UI fallback) must
     * branch on this, never on the message text.
     */
    val failureCategory: CoreFailureCategory? = null,
)

/** What the runtime preview shows: the config text, where it came from, and
 * whether it is the config the core is running right now (Running), the
 * last one it ran (LastRun), or the one the next connect will use
 * (WouldBe). */
enum class PreviewOrigin {
    Running,
    LastRun,
    WouldBe,
}

data class ConfigPreview(
    val json: String,
    val source: ConfigSource,
    val origin: PreviewOrigin,
    val note: String? = null,
)

object XrayCoreManager {
    private const val TAG = "XrayCoreManager"
    private const val LIBXRAY_API_VERSION = 3
    private const val ENV_ASSET_LOCATION = "xray.location.asset"
    private const val ENV_TUN_FD = "xray.tun.fd"
    private val coreLock = Any()

    /**
     * U2: the whole final config is handed to the core for validation
     * (libXray `testXray`) before any start attempt runs it. The native call
     * goes through the same [invoke] envelope as every other libXray method;
     * [PreflightConfigChecker] owns the result type and the user-facing
     * wording, this lambda is only the native seam.
     */
    private val preflightChecker = PreflightConfigChecker { configJson ->
        val response = invoke(
            method = "testXray",
            payload = JSONObject().put("xrayJson", configJson),
        )
        PreflightNativeResponse(success = response.success, error = response.error)
    }
    private val _snapshot = MutableStateFlow(XrayCoreSnapshot())
    val snapshot: StateFlow<XrayCoreSnapshot> = _snapshot.asStateFlow()

    /**
     * A2: ownership generations for the one libXray instance. Every
     * successful start (VPN or standalone) takes the next generation;
     * [stopNow] retires the current one. A temporary-core probe stops
     * the core only through [stopIfOwner] with the generation its own
     * start produced, so it can never kill a VPN core that started
     * after its check-then-act window opened.
     */
    private val generationGuard = CoreGenerationGuard()

    /** The generation of the most recent standalone (tunFd == null) start; what a temporary-core probe owns. */
    @Volatile
    private var lastStandaloneGeneration = 0L

    /** A2: the generation of the latest standalone start (see [generationGuard]). */
    fun standaloneGeneration(): Long = lastStandaloneGeneration

    /** A2: the generation of the instance currently believed to be running. */
    fun currentGeneration(): Long = generationGuard.current()

    /**
     * A2: stops the core only if [generation] is still the running
     * instance's generation. Returns false (and touches nothing) when
     * another start or stop has superseded it.
     */
    fun stopIfOwner(generation: Long): Boolean {
        if (!generationGuard.mayStop(generation)) {
            Log.w(TAG, "stopIfOwner: generation $generation superseded (current ${generationGuard.current()}); not stopping")
            return false
        }
        stopNow()
        return true
    }
    /**
     * The config the core was last started with (a4): the runtime preview
     * reads this, so it shows exactly what the core is running, custom or
     * generated. Kept after disconnect (the preview then says "last run").
     */
    private val _lastEffectiveConfig = MutableStateFlow<EffectiveConfig?>(null)
    val lastEffectiveConfig: StateFlow<EffectiveConfig?> = _lastEffectiveConfig.asStateFlow()

    suspend fun initialize(context: Context) {
        withContext(Dispatchers.IO) {
            XrayNativeLoader.ensureLoaded()
            val prepared = prepareRuntime(context)
            val version = xrayVersion()
            _snapshot.value = XrayCoreSnapshot(
                status = XrayCoreStatus.Ready,
                abi = prepared.assetAbi,
                version = version,
                message = "官方 Xray 内核已就绪",
            )
        }
    }

    suspend fun start(
        context: Context,
        server: ServerNode,
        routingRules: List<XrayRoutingRule> = emptyList(),
        additionalOutbounds: List<XrayNamedOutbound> = emptyList(),
    ): Result<XrayCoreSnapshot> {
        // Hard guard: a standalone Xray instance and the VpnService share the
        // same global libXray singleton. Starting one while the other is alive
        // would `stopInternal()` the active VPN's core mid-tunnel.
        if (XrayVpnService.isRunning()) {
            return Result.failure(
                IllegalStateException(tr("当前已连接 VPN，请先断开后再启动独立 Xray 实例。", "VPN is connected. Disconnect before starting a separate Xray instance.", "VPN подключён. Отключитесь, прежде чем запускать отдельный экземпляр Xray.")),
            )
        }
        return startWithConfig(
            context = context,
            server = server,
            message = tr("正在启动 Xray 内核…", "Starting the Xray core…", "Запуск ядра Xray…"),
            tunFd = null,
            additionalOutbounds = additionalOutbounds,
        ) { run, localProxy ->
            val state = run.state
            val settings = state.settings
            val keepTop = selectKeepTop(context, state, run.server, run.servers) { AppLogManager.append(context, "KEEPTOP", it) }
            // The standalone core (latency probes) always runs the generated
            // config: a probe must measure the node through the real config,
            // and a hand-written VPN config cannot serve as a probe. Custom
            // config applies to the VPN tunnel only (startVpn).
            // Per-subscription override (a3): only the subscription
            // holding the node being started contributes a fragment.
            val overrideJson = state.subscriptions.firstOrNull { it.id == run.server.groupId }?.configOverrideJson.orEmpty()
            fun buildOnce(override: String): String = XrayConfigFactory.build(
                node = run.server,
                availableServers = run.servers,
                routingRules = routingRules,
                additionalOutbounds = run.outbounds,
                logLevel = settings.logLevel.wireValue,
                errorLogPath = AppLogManager.xrayErrorLogFile(context).absolutePath,
                accessLogPath = AppLogManager.xrayAccessLogTarget(context, settings.logLevel),
                globalProxyEnabled = settings.globalProxyEnabled,
                geoRoutingRegion = settings.geoRoutingRegion,
                homeSitesDirect = RuleSourceManager.homeSitesDirect(state.ruleSources),
                tailscale = TailscaleRuntimeManager.snapshot.value.routing(settings),
                fallbackDirect = settings.fallbackDirect,
                localProxy = localProxy,
                keepTop = keepTop,
                overrideJson = override,
            )
            val withOverride = buildOnce(overrideJson)
            EffectiveConfig(
                withOverride,
                ConfigSource.Generated,
                // A-F6: the same config without the override, kept as the
                // one core-rejection fallback (see EffectiveConfig).
                overrideFreeJson = overrideFreeVariant(overrideJson, withOverride) { buildOnce("") },
            )
        }
    }

    suspend fun startVpn(
        context: Context,
        server: ServerNode,
        tunFd: Int,
        routingRules: List<XrayRoutingRule> = emptyList(),
        additionalOutbounds: List<XrayNamedOutbound> = emptyList(),
        vpnMtu: Int = XrayConfigFactory.DEFAULT_VPN_MTU,
        magicDnsUpstream: String? = null,
        dnsServer: String? = null,
        dnsOverProxy: Boolean = false,
        encryptedDns: com.mallocgfw.app.model.DnsInput.EncryptedDns? = null,
        /** F1: Custom mode with a plain user-chosen DNS server (see XrayConfigFactory.buildVpn). */
        dnsCustomPlain: Boolean = false,
        /** The node list the caller decided with (routed outbounds, chain checks); read here if null. */
        servers: List<ServerNode>? = null,
    ): Result<XrayCoreSnapshot> {
        return startWithConfig(
            context = context,
            server = server,
            message = tr("正在建立系统 VPN 隧道…", "Setting up the system VPN tunnel…", "Создание системного VPN-туннеля…"),
            tunFd = tunFd,
            additionalOutbounds = additionalOutbounds,
            servers = servers,
        ) { run, localProxy ->
            val state = run.state
            val settings = state.settings
            val keepTop = selectKeepTop(context, state, run.server, run.servers) { AppLogManager.append(context, "KEEPTOP", it) }
            // Per-subscription override (a3): only the subscription
            // holding the node being started contributes a fragment.
            val overrideJson = state.subscriptions.firstOrNull { it.id == run.server.groupId }?.configOverrideJson.orEmpty()
            fun buildOnce(override: String): String = XrayConfigFactory.buildVpn(
                node = run.server,
                availableServers = run.servers,
                routingRules = routingRules,
                additionalOutbounds = run.outbounds,
                logLevel = settings.logLevel.wireValue,
                errorLogPath = AppLogManager.xrayErrorLogFile(context).absolutePath,
                accessLogPath = AppLogManager.xrayAccessLogTarget(context, settings.logLevel),
                vpnMtu = vpnMtu,
                magicDnsUpstream = magicDnsUpstream,
                globalProxyEnabled = settings.globalProxyEnabled,
                geoRoutingRegion = settings.geoRoutingRegion,
                homeSitesDirect = RuleSourceManager.homeSitesDirect(state.ruleSources),
                tailscale = TailscaleRuntimeManager.snapshot.value.routing(settings),
                fallbackDirect = settings.fallbackDirect,
                proxyQuicEnabled = settings.proxyQuicEnabled,
                dnsServer = dnsServer,
                dnsOverProxy = dnsOverProxy,
                encryptedDns = encryptedDns,
                dnsCustomPlain = dnsCustomPlain,
                localProxy = localProxy,
                keepTop = keepTop,
                overrideJson = override,
            )
            val generated = buildOnce(overrideJson)
            // A-F6: the same generated config without the override, kept
            // as the one core-rejection fallback (see EffectiveConfig).
            val overrideFree = overrideFreeVariant(overrideJson, generated) { buildOnce("") }
            // Custom config (a4): the user's hand-written JSON replaces the
            // generated one when enabled and valid; otherwise the generated
            // config runs and the note says why.
            val resolved = CustomConfig.resolve(settings, generated)
            // The override fallback belongs to the Generated source: when
            // a custom config runs, its own fallback is the generated
            // config (override included), exactly as before.
            if (resolved.source == ConfigSource.Generated && overrideFree != null) {
                resolved.copy(overrideFreeJson = overrideFree)
            } else {
                resolved
            }
        }
    }

    /**
     * The KeepTop pool for this start, from the measurements already saved
     * on the nodes — no new probes: AutoSelectRunner is the one component
     * that measures, this only reads what it saved, so a pool rebuild never
     * repeats a probe. Null means the single-node config (KeepTop off, or
     * fewer than two usable measured nodes): build()/buildVpn() then output
     * exactly today's config. [log] records the pool and, when the chosen
     * strategy has no native Xray equivalent, the approximation — never
     * silently presented as the real thing.
     */
    private fun selectKeepTop(
        context: Context,
        state: com.mallocgfw.app.model.PersistedAppState,
        server: ServerNode,
        /** The node list the config is built from ([StartRun.servers]) — the pool must come from it, not from a second load. */
        servers: List<ServerNode>,
        log: ((String) -> Unit)? = null,
    ): KeepTopConfig? {
        val settings = state.settings
        val keepTop = KeepTopPool.select(
            selected = server,
            servers = servers,
            settings = settings,
            // A9: the same membership test evaluate() uses, so the pool
            // the tunnel balances across is the pool auto-select would
            // pick from after connecting.
            usable = AutoSelectRunner.usable(context),
        )
        log?.let { emit ->
            if (!settings.keepTopEnabled) return@let
            if (keepTop == null) {
                emit(tr("KeepTop 开着，但只有 1 个可用已测节点，暂用单节点连接（先测一轮延迟，凑够 2 个就开始分流）。", "KeepTop is on, but only one usable measured node exists, so this runs as a single node for now (run a latency round; balancing starts once two nodes are measured).", "KeepTop включён, но измерен только один рабочий узел — пока одиночное подключение (запустите проверку задержки; балансировка начнётся, когда будет измерено два узла)."))
            } else {
                val names = keepTop.members.joinToString("、") { it.name }
                emit(tr("KeepTop：最快的 ${keepTop.members.size} 个节点轮流分流（$names）。", "KeepTop: balancing across the fastest ${keepTop.members.size} nodes in turn ($names).", "KeepTop: балансировка по ${keepTop.members.size} самым быстрым узлам по очереди ($names)."))
            }
        }
        return keepTop
    }

    /** A node that may need a pinned certificate, and the node it dials through. */
    private data class PinCandidate(val node: ServerNode, val front: ServerNode?)

    /**
     * The node, any extra routed outbounds, and each one's pre-proxy chain,
     * nodes nearest the device first (a front must be pinned before the node
     * behind it can be reached through it).
     */
    private fun pinCandidates(
        server: ServerNode,
        additionalOutbounds: List<XrayNamedOutbound>,
        servers: List<ServerNode>,
    ): List<PinCandidate> {
        return (listOf(server) + additionalOutbounds.map { it.node }).flatMap { root ->
            // A chain that can't run is refused before anything is dialed:
            // its partial fronts never get a handshake of their own.
            val chain = XrayConfigFactory.preProxyChain(root, servers)
            if (chain.problem != null) return@flatMap emptyList()
            val nodes = listOf(root) + chain.fronts
            nodes.mapIndexed { index, node -> PinCandidate(node, nodes.getOrNull(index + 1)) }.asReversed()
        }.distinctBy { it.node.id to it.front?.id }
    }

    /**
     * Fetches certificates of skip-verify nodes that sit behind a pre-proxy:
     * runs only the pre-proxy chain for a moment and handshakes through it.
     */
    private suspend fun fetchChainedPins(
        context: Context,
        chained: List<PinCandidate>,
        localProxy: LocalProxyAllocation,
        datDir: String,
        servers: List<ServerNode>,
    ) {
        if (chained.isEmpty() || !InsecureTlsPinner.hasPending(context, chained.map { it.node })) return
        for (candidate in chained) {
            val front = candidate.front ?: continue
            if (!InsecureTlsPinner.hasPending(context, listOf(candidate.node))) continue
            val config = runCatching { XrayConfigFactory.buildPinFetchConfig(front, servers, localProxy) }
                .onFailure { Log.w(TAG, "Unable to build pin fetch config", it) }
                .getOrNull() ?: continue
            val runtimePinConfig = withRuntimeEnv(config, datDir, null)
            // Same final-config gate as the start path: this invoke is the
            // one runXray call outside startWithConfig, so it checks its
            // config itself instead of handing the core a refused one.
            FinalConfigGate.incompatibility(runtimePinConfig)?.let { reason ->
                Log.w(TAG, "Pin fetch config refused by the final gate: $reason")
                continue
            }
            val response = synchronized(coreLock) {
                stopInternal()
                invoke(
                    method = "runXray",
                    payload = JSONObject().put("xrayJson", runtimePinConfig),
                )
            }
            try {
                if (response.success) {
                    InsecureTlsPinner.refreshThrough(context, listOf(candidate.node), localProxy.socks.socksProxy())
                } else {
                    Log.w(TAG, "Pin fetch core did not start: ${response.error}")
                }
            } finally {
                synchronized(coreLock) { stopInternal() }
            }
        }
    }

    /**
     * What one start runs on, read once: the saved state, and the node and
     * routed outbounds as that state has them. The chain check, pin fetch and
     * the Xray config all use it, so a pre-proxy changed mid-start can't have
     * the config built from one front and the outbound from another.
     */
    class StartRun(
        val state: com.mallocgfw.app.model.PersistedAppState,
        val servers: List<ServerNode>,
        val server: ServerNode,
        val outbounds: List<XrayNamedOutbound>,
    )

    private suspend fun startWithConfig(
        context: Context,
        server: ServerNode,
        message: String,
        tunFd: Int?,
        additionalOutbounds: List<XrayNamedOutbound> = emptyList(),
        servers: List<ServerNode>? = null,
        buildConfigJson: (StartRun, LocalProxyAllocation) -> EffectiveConfig,
    ): Result<XrayCoreSnapshot> {
        return withContext(Dispatchers.IO) {
            try {
                XrayNativeLoader.ensureLoaded()
                val state = AppController.load(context)
                val nodes = servers ?: state.servers
                val byId = nodes.associateBy { it.id }
                val run = StartRun(
                    state = state,
                    servers = nodes,
                    server = byId[server.id] ?: server,
                    outbounds = additionalOutbounds.map { it.copy(node = byId[it.node.id] ?: it.node) },
                )
                // A chain that can't run fails here, before any handshake (pin
                // fetch included) reaches one of its nodes.
                (listOf(run.server) + run.outbounds.map { it.node }).forEach { root ->
                    XrayConfigFactory.preProxyChain(root, run.servers).problem?.let { error("${root.name}：$it") }
                }
                // Nodes that skip certificate verification need a pinned
                // certificate before the config is built (Xray rejects allowInsecure).
                val pinCandidates = pinCandidates(run.server, run.outbounds, run.servers)
                InsecureTlsPinner.refresh(context, pinCandidates.filter { it.front == null }.map { it.node })
                val prepared = prepareRuntime(context)
                val datDir = prepared.runtimeDir.absolutePath
                // Fresh random ports and credentials for every run; see LocalProxyRuntime.
                val localProxy = LocalProxyRuntime.allocate(::freePortsFromCore)
                fetchChainedPins(context, pinCandidates.filter { it.front != null }, localProxy, datDir, run.servers)
                val effective = buildConfigJson(run, localProxy)
                _lastEffectiveConfig.value = effective

                suspend fun attempt(configJson: String): Result<XrayCoreSnapshot> {
                    _snapshot.value = _snapshot.value.copy(
                        status = XrayCoreStatus.Starting,
                        message = message,
                        activeServerName = server.name,
                        failureCategory = null,
                    )
                    val runtimeConfigJson = withRuntimeEnv(configJson, datDir, tunFd)
                    // Final-config gate: the exact config about to run is
                    // checked semantically on the app side (FinalConfigGate),
                    // so a producer that rewrote outbounds after the node
                    // gates (a subscription override replacing keeptop-0, a
                    // custom config) cannot hand the core a combination it
                    // refuses. A hit takes the preflight failure path: a
                    // deterministic Config failure, core never invoked.
                    val gateReason = FinalConfigGate.incompatibility(runtimeConfigJson)
                    // The preflight rejection's raw core text, kept only
                    // for the log line below: response.error carries the
                    // user-facing (already mapped) wording instead.
                    var preflightRawMessage: String? = null
                    val response = synchronized(coreLock) {
                        stopInternal()
                        if (gateReason != null) {
                            return@synchronized LibXrayCallResponse(
                                success = false,
                                error = FinalConfigGate.failureMessage(gateReason),
                                preflightFailed = true,
                            )
                        }
                        // U2 preflight: testXray refuses to run while a
                        // managed instance is alive, so it must sit inside
                        // this stop-then-start lock hold, after stopInternal
                        // and before runXray. A rejection never reaches
                        // runXray: the failure below reports it as a
                        // preflight failure, not a start failure.
                        when (val preflight = preflightChecker.check(runtimeConfigJson)) {
                            is PreflightResult.Rejected -> {
                                preflightRawMessage = preflight.coreMessage
                                LibXrayCallResponse(
                                    success = false,
                                    error = PreflightConfigChecker.failureMessage(preflight),
                                    preflightFailed = true,
                                )
                            }
                            PreflightResult.Passed -> invoke(
                                method = "runXray",
                                payload = JSONObject().put("xrayJson", runtimeConfigJson),
                            )
                        }
                    }
                    if (!response.success) {
                        // The core rejected this config: a deterministic
                        // Config failure (baseline §6 / A-F7). The snapshot
                        // carries the category and a user-readable message;
                        // the core's raw text stays in the logs only.
                        val failureMessage = response.error ?: tr("Xray 启动失败。", "Xray failed to start.", "Не удалось запустить Xray.")
                        Log.e(TAG, if (response.preflightFailed) "Xray preflight rejected the config: $failureMessage" else "Unable to start Xray: $failureMessage")
                        AppLogManager.append(context, TAG, "${if (response.preflightFailed) "配置预检拒绝" else "核心拒绝配置"} [failureCategory=${CoreFailureCategory.Config.name}]，原始信息：${preflightRawMessage ?: failureMessage}")
                        LocalProxyRuntime.clear()
                        _snapshot.value = _snapshot.value.copy(
                            status = XrayCoreStatus.Failed,
                            abi = prepared.assetAbi,
                            version = xrayVersion(),
                            message = CoreFailure.userFacingMessage(CoreFailureCategory.Config, failureMessage),
                            activeServerName = null,
                            failureCategory = CoreFailureCategory.Config,
                        )
                        return Result.failure(IllegalStateException(failureMessage))
                    }

                    // libXray's runXray returns after core.Start(); still verify outside
                    // of coreLock that the core reports running and its local HTTP inbound
                    // is accepting connections. The HTTP inbound is also the safe egress path for app-level
                    // resource refreshes while PurpleBear itself is excluded from the VPN.
                    val isRunning = waitForRunningState()
                    if (!isRunning) {
                        val failureMessage = tr("Xray 启动后未进入运行状态，本地 HTTP 代理不可用。", "Xray didn't reach the running state after starting; the local HTTP proxy is unavailable.", "После запуска Xray не перешёл в рабочее состояние, локальный HTTP-прокси недоступен.")
                        Log.e(TAG, failureMessage)
                        synchronized(coreLock) {
                            stopInternal()
                        }
                        LocalProxyRuntime.clear()
                        AppLogManager.append(context, TAG, "核心启动后未进入运行状态 [failureCategory=${CoreFailureCategory.Local.name}]：$failureMessage")
                        _snapshot.value = _snapshot.value.copy(
                            status = XrayCoreStatus.Failed,
                            abi = prepared.assetAbi,
                            version = xrayVersion(),
                            message = failureMessage,
                            activeServerName = null,
                            failureCategory = CoreFailureCategory.Local,
                        )
                        return Result.failure(IllegalStateException(failureMessage))
                    }

                    // A2: this start is the newest instance; record its
                    // generation (standalone starts are what temporary
                    // probes later guard their stop on).
                    val instanceGeneration = generationGuard.beginInstance()
                    if (tunFd == null) lastStandaloneGeneration = instanceGeneration
                    val snapshot = XrayCoreSnapshot(
                        status = XrayCoreStatus.Running,
                        abi = prepared.assetAbi,
                        version = xrayVersion(),
                        message = if (tunFd == null) {
                            tr("Xray 已启动，本地 SOCKS ${localProxy.socks.port} / HTTP ${localProxy.http.port}（需认证）", "Xray started, local SOCKS ${localProxy.socks.port} / HTTP ${localProxy.http.port} (auth required)", "Xray запущен, локальный SOCKS ${localProxy.socks.port} / HTTP ${localProxy.http.port} (с аутентификацией)")
                        } else {
                            tr("系统 VPN 已建立，Xray 正在运行", "System VPN is up and Xray is running", "Системный VPN установлен, Xray работает")
                        },
                        localSocksPort = localProxy.socks.port,
                        localHttpPort = localProxy.http.port,
                        activeServerName = server.name,
                    )
                    _snapshot.value = snapshot
                    return Result.success(snapshot)
                }

                var result = attempt(effective.json)
                // One core-rejection fallback for every source (A-F6
                // generalizes the a4 custom-config rule): a hand-written
                // custom config falls back to the generated config, and a
                // generated config carrying a subscription override falls
                // back to the same config without the override. The
                // decision and the user-facing note live on
                // EffectiveConfig.fallbackAfterCoreRejection; a fallback
                // config itself has no further fallback, so this retries
                // exactly once — if the retry also fails, that attempt's
                // own failure (its CoreFailure category included) is what
                // surfaces, through the same classification path as any
                // other start failure.
                val fallback = if (result.isFailure) {
                    effective.fallbackAfterCoreRejection(result.exceptionOrNull()?.message)
                } else {
                    null
                }
                if (fallback != null) {
                    val reason = result.exceptionOrNull()?.message
                    when (fallback.source) {
                        ConfigSource.CustomFallback -> {
                            Log.w(TAG, "Custom config rejected by the core; falling back to generated config: $reason")
                            AppLogManager.append(context, TAG, "自定义配置被核心拒绝，已回退到生成配置：${reason ?: "未知原因"}")
                        }
                        else -> {
                            Log.w(TAG, "Config override rejected by the core; falling back to the config without the override: $reason")
                            AppLogManager.append(context, TAG, "配置覆写被核心拒绝，已回退到无覆写配置：${reason ?: "未知原因"}")
                        }
                    }
                    _lastEffectiveConfig.value = fallback
                    // The failed attempt cleared the allocation; the retry
                    // runs on the same ports, so re-register it.
                    LocalProxyRuntime.restore(localProxy)
                    result = attempt(fallback.json)
                    if (result.isSuccess) {
                        // Say the fallback happened on the page state, not
                        // only in the preview: the running snapshot's
                        // message is what the status channel carries (the
                        // VPN service adds the same note to its runtime
                        // store message from lastEffectiveConfig).
                        fallback.note?.let { note ->
                            _snapshot.value = _snapshot.value.copy(message = note)
                        }
                    }
                }
                return@withContext result
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                Log.e(TAG, "Unable to start Xray", error)
                LocalProxyRuntime.clear()
                // Failures raised before attempt() ran (config generation,
                // chain checks, pin fetch): classify here — a
                // NodeIncompatibleException from the generation layer is
                // Config, the rest follow CoreFailure's local reading.
                val category = CoreFailure.classify(error)
                AppLogManager.append(context, TAG, "核心启动失败 [failureCategory=${category.name}]：${error.message.orEmpty()}")
                _snapshot.value = _snapshot.value.copy(
                    status = XrayCoreStatus.Failed,
                    message = CoreFailure.userFacingMessage(
                        category,
                        error.message ?: tr("Xray 启动失败。", "Xray failed to start.", "Не удалось запустить Xray."),
                    ),
                    activeServerName = null,
                    failureCategory = category,
                )
                Result.failure(error)
            }
        }
    }

    /**
     * A-F6: builds the no-override variant of a generated config for the
     * core-rejection fallback. Null when there is no override (nothing to
     * fall back from) or when dropping it changes nothing (a retry would
     * hand the core the identical config). [buildWithoutOverride] runs
     * only when an override is actually present, so override-free starts
     * pay nothing for this.
     */
    private fun overrideFreeVariant(
        overrideJson: String,
        withOverrideJson: String,
        buildWithoutOverride: () -> String,
    ): String? {
        if (overrideJson.isBlank()) return null
        return buildWithoutOverride().takeIf { it != withOverrideJson }
    }

    suspend fun stop() {
        withContext(Dispatchers.IO) {
            stopNow()
        }
    }

    fun stopNow() {
        // A2: an explicit stop retires the running instance's
        // generation, so a temporary probe's guarded stop afterwards
        // is a no-op.
        generationGuard.invalidate()
        synchronized(coreLock) {
            stopInternal()
        }
        LocalProxyRuntime.clear()
        _snapshot.value = _snapshot.value.copy(
            status = if (_snapshot.value.version == null) XrayCoreStatus.Idle else XrayCoreStatus.Ready,
            message = tr("Xray 已停止", "Xray stopped", "Xray остановлен"),
            activeServerName = null,
            failureCategory = null,
        )
    }

    fun updateActiveServer(serverName: String, message: String? = null) {
        _snapshot.value = _snapshot.value.copy(
            status = XrayCoreStatus.Running,
            activeServerName = serverName,
            message = message ?: _snapshot.value.message,
        )
    }

    /**
     * The runtime preview (a4): the config the core is running, or the last
     * one it ran, or — when it never started — the config the next connect
     * will use, built by the same assembly as the VPN service's connect
     * path (same rule / per-app / media setups, same broken-outbound
     * filter, same factory call). The preview is honest about what it
     * cannot know before connect: the system DNS is resolved off the live
     * network then, and Tailscale MagicDNS attaches then, so both are
     * noted, not guessed. Null when there is no node to build a config for.
     */
    suspend fun previewVpnConfig(context: Context): ConfigPreview? {
        _lastEffectiveConfig.value?.let { recorded ->
            val status = _snapshot.value.status
            val failureNote = if (status == XrayCoreStatus.Failed) {
                tr(
                    "上次启动失败：${_snapshot.value.message ?: "未知原因"}",
                    "Last start failed: ${_snapshot.value.message ?: "unknown reason"}",
                    "Последний запуск не удался: ${_snapshot.value.message ?: "неизвестная причина"}",
                )
            } else {
                null
            }
            return ConfigPreview(
                json = recorded.json,
                source = recorded.source,
                origin = if (status == XrayCoreStatus.Running) PreviewOrigin.Running else PreviewOrigin.LastRun,
                note = listOfNotNull(failureNote, recorded.note).takeIf { it.isNotEmpty() }?.joinToString("\n"),
            )
        }
        return withContext(Dispatchers.IO) { buildWouldBePreview(context) }
    }

    private suspend fun buildWouldBePreview(context: Context): ConfigPreview? {
        val state = AppController.load(context)
        val settings = state.settings
        val server = state.servers.firstOrNull { it.id == state.selectedServerId }
            ?: state.servers.firstOrNull()
            ?: return null
        val servers = state.servers
        val globalProxyEnabled = settings.globalProxyEnabled
        val ruleRouting = RuleSourceManager.buildRoutingSetup(
            context = context,
            sources = state.ruleSources,
            servers = servers,
            region = settings.geoRoutingRegion,
            globalMode = globalProxyEnabled,
        )
        val streamingRouting = if (globalProxyEnabled) {
            StreamingRoutingSetup()
        } else {
            StreamingMediaManager.buildRoutingSetup(
                context = context,
                settings = settings,
                selectedServerId = server.id,
                servers = servers,
            )
        }
        val perAppRouting = PerAppRouting.buildSetup(context, state, server.id)
        val extras = perAppRouting.outbounds + streamingRouting.outbounds + ruleRouting.outbounds
        val rules = perAppRouting.routingRules + streamingRouting.routingRules + ruleRouting.routingRules
        // Same broken-outbound filter as the VPN service's startCore.
        val broken = RoutedOutboundFallback.brokenChains(extras, servers) +
            RoutedOutboundFallback.unusableOutbounds(extras)
        val brokenTags = broken.map { it.first.tag }.toSet()
        val usable = extras.filter { it.tag !in brokenTags }
        val usableRules = RoutedOutboundFallback.withoutOutbounds(rules, broken.map { it.first })
        val dnsServer = previewDnsServer(settings)
        val encryptedDns = DnsInput.selectedEncryptedDns(settings.dnsMode, settings.customDnsValue)
        val generated = XrayConfigFactory.buildVpn(
            node = server,
            availableServers = servers,
            routingRules = usableRules,
            additionalOutbounds = usable,
            logLevel = settings.logLevel.wireValue,
            errorLogPath = AppLogManager.xrayErrorLogFile(context).absolutePath,
            accessLogPath = AppLogManager.xrayAccessLogTarget(context, settings.logLevel),
            vpnMtu = normalizedAppVpnMtu(settings.vpnMtu),
            magicDnsUpstream = null,
            globalProxyEnabled = globalProxyEnabled,
            geoRoutingRegion = settings.geoRoutingRegion,
            homeSitesDirect = RuleSourceManager.homeSitesDirect(state.ruleSources),
            tailscale = TailscaleRuntimeManager.snapshot.value.routing(settings),
            fallbackDirect = settings.fallbackDirect,
            proxyQuicEnabled = settings.proxyQuicEnabled,
            dnsServer = dnsServer,
            dnsOverProxy = dnsServer != null && encryptedDns == null &&
                DnsInput.needsProxy(dnsServer, settings.geoRoutingRegion),
            encryptedDns = encryptedDns,
            dnsCustomPlain = settings.dnsMode == AppDnsMode.Custom && encryptedDns == null,
            localProxy = LocalProxyRuntime.current() ?: LocalProxyAllocation.ephemeral(),
            // Same pool the next connect would run (a4 preview is honest
            // about the config, KeepTop included); no log line here — the
            // preview opens often, the connect is where it is recorded.
            keepTop = selectKeepTop(context, state, server, servers),
        )
        val effective = CustomConfig.resolve(settings, generated)
        val notes = buildList {
            effective.note?.let(::add)
            if (settings.dnsMode == AppDnsMode.System) {
                add(tr("系统 DNS 在连接时解析；此处未指定。", "The system DNS is resolved at connect time; it is not set here.", "Системный DNS определяется при подключении; здесь он не задан."))
            }
            if (settings.tailscaleEnabled) {
                add(tr("Tailscale MagicDNS 在连接时接入；此处未包含。", "Tailscale MagicDNS is attached at connect time; it is not included here.", "Tailscale MagicDNS подключается при соединении; здесь он не включён."))
            }
        }
        return ConfigPreview(
            json = effective.json,
            source = effective.source,
            origin = PreviewOrigin.WouldBe,
            note = notes.takeIf { it.isNotEmpty() }?.joinToString("\n"),
        )
    }

    /**
     * The DNS server the connect path would use, from settings alone. The
     * system DNS is read off the live network at connect time, so a
     * not-yet-connected preview cannot know it and shows none.
     */
    private fun previewDnsServer(settings: AppSettings): String? = when (settings.dnsMode) {
        AppDnsMode.System -> null
        // Remote runs the built-in Cloudflare DoH, answered inside the
        // tunnel at the DNS module address (like a custom encrypted value).
        AppDnsMode.Remote -> XrayConfigFactory.ENCRYPTED_DNS_ADDRESS
        AppDnsMode.Custom -> DnsInput.hostOf(settings.customDnsValue)
            ?: XrayConfigFactory.ENCRYPTED_DNS_ADDRESS.takeIf { DnsInput.encryptedOf(settings.customDnsValue) != null }
    }

    private suspend fun prepareRuntime(context: Context): PreparedRuntime {
        _snapshot.value = _snapshot.value.copy(status = XrayCoreStatus.Preparing, message = tr("正在准备官方 Xray 资产…", "Preparing the official Xray assets…", "Подготовка официальных ресурсов Xray…"))
        val assetAbi = resolveAssetAbi()
        val runtimeDir = File(context.filesDir, "xray-runtime/$assetAbi").apply { mkdirs() }
        GeoDataManager.installIntoRuntime(
            context = context,
            runtimeDir = runtimeDir,
            assetAbi = assetAbi,
        )

        return PreparedRuntime(
            assetAbi = assetAbi,
            runtimeDir = runtimeDir,
        )
    }

    private fun resolveAssetAbi(): String {
        // The release ABI filter and shipped assets are arm64-v8a only.
        // If/when more ABIs are packaged this list and the build.gradle
        // abiFilters need to grow together.
        return Build.SUPPORTED_ABIS.firstNotNullOfOrNull { abi ->
            when (abi) {
                "arm64-v8a" -> "arm64-v8a"
                else -> null
            }
        } ?: error(tr("当前设备 ABI 暂未打包官方 Xray 资产。", "No official Xray assets are bundled for this device's ABI.", "Для ABI этого устройства официальные ресурсы Xray не включены."))
    }

    private suspend fun waitForRunningState(
        attempts: Int = 4,
        intervalMs: Long = 60L,
    ): Boolean {
        repeat(attempts) {
            val running = synchronized(coreLock) { isXrayRunning() }
            if (running && ResourceFetchClient.isLocalHttpProxyAvailable()) return true
            delay(intervalMs)
        }
        val running = synchronized(coreLock) { isXrayRunning() }
        return running && ResourceFetchClient.isLocalHttpProxyAvailable()
    }

    private fun stopInternal() {
        val startedAt = System.currentTimeMillis()
        val response = invoke("stopXray")
        Log.d(TAG, "libXray stopXray finished in ${System.currentTimeMillis() - startedAt} ms")
        if (!response.success && !response.error.isNullOrBlank()) {
            Log.w(TAG, "StopXray returned error: ${response.error}")
        }
    }

    /** libXray API v3 getFreePorts, falling back to a JVM probe if it fails. */
    private fun freePortsFromCore(count: Int, excluded: List<Int>): List<Int> {
        val response = invoke(
            method = "getFreePorts",
            payload = JSONObject().apply {
                put("count", count)
                put("excludePorts", org.json.JSONArray(excluded))
            },
        )
        val ports = response.data?.optJSONArray("ports")
            ?.let { array -> List(array.length()) { array.optInt(it) } }
            .orEmpty()
        if (response.success && ports.size == count) return ports
        Log.w(TAG, "getFreePorts failed (${response.error}); using JVM port probe")
        return LocalProxyRuntime.pickFreePorts(count, excluded)
    }

    private fun isXrayRunning(): Boolean {
        return invoke("getXrayState").data?.optBoolean("running", false) == true
    }

    private fun xrayVersion(): String {
        return invoke("xrayVersion").data
            ?.optString("version")
            ?.takeIf { it.isNotBlank() }
            ?.let { "Xray $it" }
            ?: "Xray"
    }

    /**
     * libXray (API v3) no longer takes datDir / TUN fd as call arguments.
     * Xray-core applies the top-level `env` map before building inbounds, so
     * the geo asset directory and the Android TUN descriptor travel inside
     * the config itself.
     */
    internal fun withRuntimeEnv(configJson: String, datDir: String, tunFd: Int?): String {
        val config = JSONObject(configJson)
        val env = config.optJSONObject("env") ?: JSONObject()
        env.put(ENV_ASSET_LOCATION, datDir)
        if (tunFd != null) {
            env.put(ENV_TUN_FD, tunFd.toString())
        }
        config.put("env", env)
        return config.toString()
    }

    private fun invoke(method: String, payload: JSONObject? = null): LibXrayCallResponse {
        val request = JSONObject().apply {
            put("apiVersion", LIBXRAY_API_VERSION)
            put("method", method)
            payload?.let { put("payload", it) }
        }
        return runCatching {
            val json = JSONObject(LibXray.invoke(request.toString()))
            LibXrayCallResponse(
                success = json.optBoolean("success", false),
                data = json.optJSONObject("data"),
                error = json.optString("error").takeIf { it.isNotBlank() },
            )
        }.getOrElse { error ->
            LibXrayCallResponse(success = false, error = error.message ?: tr("libXray 响应解析失败", "Couldn't parse the libXray response", "Не удалось разобрать ответ libXray"))
        }
    }

    private data class PreparedRuntime(
        val assetAbi: String,
        val runtimeDir: File,
    )

    private data class LibXrayCallResponse(
        val success: Boolean,
        val data: JSONObject? = null,
        val error: String? = null,
        /** True when [error] is a U2 preflight rejection, not a start failure. */
        val preflightFailed: Boolean = false,
    )
}
