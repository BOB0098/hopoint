package com.mallocgfw.app.core.api

import android.content.Context
import com.mallocgfw.app.core.AppController
import com.mallocgfw.app.model.ConnectionStatus
import com.mallocgfw.app.model.NodeCompatibility
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.model.tr
import com.mallocgfw.app.xray.AppLogManager
import com.mallocgfw.app.xray.CoreFailure as XrayCoreFailure
import com.mallocgfw.app.xray.NodeLatencyTester
import com.mallocgfw.app.xray.NodeSpeedTester
import com.mallocgfw.app.xray.SpeedTestOwner
import com.mallocgfw.app.xray.VpnRuntimeSnapshot
import com.mallocgfw.app.xray.VpnRuntimeStore
import com.mallocgfw.app.xray.VpnServiceController
import com.mallocgfw.app.xray.XrayCoreManager
import com.mallocgfw.app.xray.XrayCoreSnapshot
import com.mallocgfw.app.xray.XrayCoreStatus
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * [CoreApi] over the bundled Xray binary.
 *
 * A thin adapter, deliberately: every call lands on the object that already
 * did the work before this interface existed ([AppController] for the tunnel,
 * [XrayCoreManager] for the standalone instance, the testers for measurement).
 * Nothing here re-implements a policy; the point is to give the rest of the app
 * one seam to depend on, so a Go core can take this place later without the UI
 * or the MCP tools changing.
 *
 * Status is derived from two existing sources rather than owned: the tunnel
 * state in [VpnRuntimeStore] (what the user sees) and the core state in
 * [XrayCoreManager] (what the binary reports). The tunnel wins, because a core
 * that reports Running while the service is down is the standalone probe
 * instance, not a connection.
 */
class XrayCoreApi(context: Context) : CoreApi {

    private val appContext: Context = context.applicationContext ?: context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _status = MutableStateFlow(CoreStatus())
    override val status: StateFlow<CoreStatus> = _status.asStateFlow()

    private val _events = MutableSharedFlow<CoreEvent>(extraBufferCapacity = 32)
    override val events: SharedFlow<CoreEvent> = _events.asSharedFlow()

    override val apiVersion: Int = CORE_API_VERSION

    @Volatile
    private var initialized = false

    private var phaseSinceMs = 0L

    init {
        scope.launch {
            combine(VpnRuntimeStore.snapshot, XrayCoreManager.snapshot) { vpn, core -> vpn to core }
                .collect { (vpn, core) -> publish(vpn, core) }
        }
    }

    override suspend fun initialize(config: CoreConfig): CoreStatus {
        if (initialized) return status.value
        try {
            XrayCoreManager.initialize(appContext)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            throw CoreFailure(
                CoreFailureCode.Internal,
                error.message ?: tr("Xray 内核加载失败。", "The Xray core failed to load.", "Не удалось загрузить ядро Xray."),
                cause = error,
            )
        }
        checkConfigPaths(config)
        initialized = true
        return status.value
    }

    override suspend fun start(nodeId: String): Result<CoreSession> = core {
        ensureInitialized()
        val node = findNode(nodeId)
        NodeCompatibility.coreIncompatibility(node)?.let { reason ->
            throw CoreFailure(CoreFailureCode.UnsupportedNode, reason, detail = node.protocol)
        }
        val snapshot = VpnRuntimeStore.snapshot.value
        if (snapshot.status == ConnectionStatus.Connected && snapshot.activeServerId == nodeId) {
            return@core sessionOf(node, snapshot.connectedAtMs)
        }
        if (!AppController.vpnPermissionGranted()) {
            throw CoreFailure(
                CoreFailureCode.VpnPermissionMissing,
                tr(
                    "尚未授予 VPN 权限，请先在手机上手动连接一次。",
                    "VPN permission hasn't been granted. Connect once on the phone first.",
                    "Разрешение VPN не выдано. Подключитесь на телефоне один раз.",
                ),
            )
        }
        AppController.connect(nodeId).getOrElse { error ->
            throw CoreFailure(
                CoreFailureCode.Rejected,
                error.message ?: tr("连接失败。", "Couldn't connect.", "Не удалось подключиться."),
                cause = error,
            )
        }
        sessionOf(node, System.currentTimeMillis())
    }

    override suspend fun stop(internal: Boolean): Result<Unit> = core {
        // No core loaded means nothing to take down; loading it here would be
        // the opposite of stopping.
        if (!AppController.disconnect(internal)) {
            throw CoreFailure(
                CoreFailureCode.BlockedByLockdown,
                VpnServiceController.lockdownDisconnectMessage(),
            )
        }
    }

    override suspend fun switchNode(nodeId: String): Result<CoreSession> {
        val snapshot = VpnRuntimeStore.snapshot.value
        if (snapshot.status == ConnectionStatus.Disconnected) {
            return Result.failure(
                CoreFailure(
                    CoreFailureCode.NotConnected,
                    tr("当前未连接，无法切换节点。", "Nothing is connected, so there is nothing to switch.", "Нет подключения: переключать нечего."),
                ),
            )
        }
        if (snapshot.status == ConnectionStatus.Connected && snapshot.activeServerId == nodeId) {
            return core { sessionOf(findNode(nodeId), snapshot.connectedAtMs) }
        }
        return start(nodeId)
    }

    override fun statistics(): CoreStatistics {
        val snapshot = VpnRuntimeStore.snapshot.value
        return CoreStatistics(
            connectedAtMs = snapshot.connectedAtMs,
            // B-F5: derived from connectedAtMs (the stored field was never written and always read 0).
            durationMs = VpnRuntimeStore.sessionDurationMs(snapshot),
            rxBytes = snapshot.rxBytes,
            txBytes = snapshot.txBytes,
            rxRateBytesPerSec = snapshot.rxRateBytesPerSec,
            txRateBytesPerSec = snapshot.txRateBytesPerSec,
            speedTestInFlight = snapshot.speedTestInFlight,
        )
    }

    override suspend fun testLatency(nodeId: String): Result<LatencySample> = core {
        ensureInitialized()
        val node = findNode(nodeId)
        val latency = try {
            NodeLatencyTester.measure(appContext, node, owner = SpeedTestOwner.CORE_API)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            throw CoreFailure(
                CoreFailureCode.Rejected,
                error.message ?: tr("延迟测试失败。", "The latency test failed.", "Проверка задержки не удалась."),
                cause = error,
            )
        }
        LatencySample(nodeId = nodeId, latencyMs = latency, viaCore = NodeLatencyTester.requiresCoreProbe(node))
    }

    override suspend fun testDownload(nodeId: String): Result<SpeedSample> = core {
        ensureInitialized()
        val node = findNode(nodeId)
        if (!NodeSpeedTester.supports(appContext, node)) {
            throw CoreFailure(CoreFailureCode.UnsupportedNode, NodeSpeedTester.unsupportedMessage())
        }
        val settings = AppController.current().settings
        val bytesPerSecond = try {
            NodeSpeedTester.measure(appContext, node, settings, owner = SpeedTestOwner.CORE_API)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            throw CoreFailure(
                CoreFailureCode.Rejected,
                error.message ?: tr("下载测速失败。", "The download test failed.", "Проверка скорости не удалась."),
                cause = error,
            )
        }
        SpeedSample(nodeId = nodeId, bytesPerSecond = bytesPerSecond)
    }

    override fun logs(limit: Int): List<CoreLogEntry> {
        if (limit <= 0) return emptyList()
        return AppLogManager.readLastLines(appContext, errorLog = false, lines = limit).map(::parseLogLine)
    }

    // --- internals -------------------------------------------------------

    /**
     * Loads the core on first use. Callers may also call [initialize] early to
     * warm it up, but nothing depends on that: an MCP request can arrive with
     * no UI ever having opened.
     */
    private suspend fun ensureInitialized() {
        if (initialized) return
        initialize(androidCoreConfig(appContext))
    }

    private fun findNode(nodeId: String): ServerNode =
        AppController.current().servers.firstOrNull { it.id == nodeId }
            ?: throw CoreFailure(
                CoreFailureCode.NodeNotFound,
                tr("找不到节点：$nodeId", "No node with id $nodeId.", "Узел $nodeId не найден."),
                detail = nodeId,
            )

    private fun sessionOf(node: ServerNode, startedAtMs: Long?): CoreSession = CoreSession(
        nodeId = node.id,
        nodeName = node.name,
        startedAtMs = startedAtMs ?: System.currentTimeMillis(),
    )

    /**
     * The adapter derives its own paths from the Context; [config] is recorded,
     * not obeyed. A mismatch means the caller believes the core works in a
     * directory it doesn't, which is worth a log line and nothing more until a
     * Go core actually takes [config] at face value.
     */
    private suspend fun checkConfigPaths(config: CoreConfig) {
        if (config.apiVersion != CORE_API_VERSION) {
            withContext(Dispatchers.IO) {
                AppLogManager.append(
                    appContext,
                    TAG,
                    "core api version ${config.apiVersion} != $CORE_API_VERSION",
                )
            }
        }
        val expectedRoot = File(appContext.filesDir, RUNTIME_ROOT).absolutePath
        if (config.workDir.isNotBlank() && !config.workDir.startsWith(expectedRoot)) {
            withContext(Dispatchers.IO) {
                AppLogManager.append(
                    appContext,
                    TAG,
                    "core workDir ${config.workDir} ignored; the bundled core runs under $expectedRoot",
                )
            }
        }
    }

    private fun publish(vpn: VpnRuntimeSnapshot, core: XrayCoreSnapshot) {
        val mapped = CoreStatusMapping.of(vpn.status, core.status)
        val phase = mapped.phase
        val now = System.currentTimeMillis()
        val previous = _status.value
        if (phase != previous.phase) phaseSinceMs = now
        val nodeId = vpn.activeServerId?.takeIf { it.isNotBlank() }
        val next = CoreStatus(
            phase = phase,
            nodeId = nodeId,
            nodeName = nodeId?.let(::nameOf),
            message = when (phase) {
                // A failed phase publishes only the mapped user-facing
                // wording, never a snapshot's raw core text.
                CorePhase.Failed -> XrayCoreFailure.displayMessage(core.failureCategory, core.message)
                    ?: XrayCoreFailure.displayMessage(vpn.failureCategory, vpn.message)
                CorePhase.Connecting, CorePhase.Disconnecting -> vpn.message ?: core.message
                else -> core.message ?: vpn.message
            },
            sinceMs = phaseSinceMs,
            version = core.version,
            abi = core.abi,
            socksPort = core.localSocksPort,
            httpPort = core.localHttpPort,
            standalone = mapped.standalone,
        )
        _status.value = next
        if (phase != previous.phase || nodeId != previous.nodeId) {
            _events.tryEmit(CoreEvent.PhaseChanged(next))
        }
    }

    /** Best effort: the status stream must not fail because the library isn't ready. */
    private fun nameOf(nodeId: String): String? =
        runCatching { AppController.current().servers.firstOrNull { it.id == nodeId }?.name }.getOrNull()

    private fun parseLogLine(line: String): CoreLogEntry = CoreLogParser.parse(line)

    private companion object {
        const val TAG = "CoreApi"
        const val RUNTIME_ROOT = "xray-runtime"
    }
}

/**
 * Runs [block], keeping [CoreFailure] as-is and turning anything else into an
 * [CoreFailureCode.Internal] failure. Cancellation is never swallowed.
 */
private inline fun <T> core(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (error: CancellationException) {
        throw error
    } catch (error: CoreFailure) {
        Result.failure(error)
    } catch (error: Throwable) {
        Result.failure(
            CoreFailure(
                CoreFailureCode.Internal,
                error.message ?: "core call failed",
                cause = error,
            ),
        )
    }
