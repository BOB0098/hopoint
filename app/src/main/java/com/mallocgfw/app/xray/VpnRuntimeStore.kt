package com.mallocgfw.app.xray

import android.content.Context
import com.mallocgfw.app.model.ConnectionStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import com.mallocgfw.app.model.tr

data class VpnRuntimeSnapshot(
    val status: ConnectionStatus = ConnectionStatus.Disconnected,
    val activeServerId: String? = null,
    val message: String? = null,
    val connectedAtMs: Long? = null,
    val speedTestInFlight: Boolean = false,
    val speedTestTimedOut: Boolean = false,
    val sessionDurationMs: Long = 0L,
    val rxBytes: Long = 0L,
    val txBytes: Long = 0L,
    val rxRateBytesPerSec: Long = 0L,
    val txRateBytesPerSec: Long = 0L,
    val interfaceName: String? = null,
    /**
     * Category of the failure [message] describes, when it is a failure
     * (see [CoreFailure]); null for progress / status messages and for
     * state persisted before this field existed. Renderers must show the
     * message through [CoreFailure.displayMessage] with this category,
     * never verbatim.
     */
    val failureCategory: CoreFailureCategory? = null,
)

object VpnRuntimeStore {
    private const val PREFS_NAME = "mallocgfw_runtime"
    private const val STATE_KEY = "vpn_runtime_state_v1"

    private val _snapshot = MutableStateFlow(VpnRuntimeSnapshot())
    val snapshot: StateFlow<VpnRuntimeSnapshot> = _snapshot.asStateFlow()

    private fun prefs(context: Context) = context.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    /**
     * True until this process has done its cold-start load. The store is
     * a process-wide singleton, so this flag is exactly "is this the
     * first load in a fresh process": activity recreation and returns
     * from the background within the same process keep it false.
     */
    @Volatile
    private var coldStartPending = true

    /**
     * Cold-start entry (app composition start, tile service create).
     * The first load in a process must NOT resurrect the previous
     * session's state: a persisted snapshot was written by a process
     * that may be dead, so unless the VPN service is actually running
     * in THIS process, the store starts from the neutral disconnected
     * snapshot — no stale failure message, no stale active node (the
     * failure itself stays in the app log). Later loads in the same
     * process are plain [refresh] reconciliations, so a failure that
     * happens while the app is backgrounded still shows when the user
     * comes back.
     */
    fun initialize(context: Context) {
        if (!coldStartPending) {
            refresh(context)
            return
        }
        coldStartPending = false
        val prefs = prefs(context)
        val persisted = prefs.getString(STATE_KEY, null)?.let(::parseSnapshot) ?: VpnRuntimeSnapshot()
        val restored = coldStartSnapshot(persisted, XrayVpnService.isRunning())
        _snapshot.value = restored
        if (restored != persisted) {
            val editor = prefs.edit()
            editor.putString(STATE_KEY, serializeSnapshot(restored).toString())
            editor.apply()
        }
    }

    /**
     * The cold-start decision, pure for unit tests: with the service
     * running in this process the persisted snapshot is the live state
     * and is reconciled as usual; without it, everything persisted is
     * a previous session's leftover and the neutral snapshot wins.
     */
    internal fun coldStartSnapshot(
        persisted: VpnRuntimeSnapshot,
        serviceRunning: Boolean,
    ): VpnRuntimeSnapshot =
        if (serviceRunning) {
            reconcileWithSystemState(persisted, serviceRunning = true)
        } else {
            VpnRuntimeSnapshot()
        }

    fun refresh(context: Context) {
        val prefs = prefs(context)
        val raw = prefs.getString(STATE_KEY, null)
        val persisted = raw?.let(::parseSnapshot) ?: VpnRuntimeSnapshot()
        val reconciled = reconcileWithSystemState(persisted, XrayVpnService.isRunning())
        _snapshot.value = reconciled
        if (reconciled != persisted) {
            val editor = prefs.edit()
            editor.putString(STATE_KEY, serializeSnapshot(reconciled).toString())
            editor.apply()
        }
    }

    fun updateConnection(
        context: Context,
        status: ConnectionStatus,
        activeServerId: String? = null,
        message: String? = null,
        connectedAtMs: Long? = _snapshot.value.connectedAtMs,
        interfaceName: String? = _snapshot.value.interfaceName,
        persist: Boolean = true,
        failureCategory: CoreFailureCategory? = null,
    ) {
        write(
            context = context,
            next = _snapshot.value.copy(
                status = status,
                activeServerId = activeServerId,
                message = message,
                connectedAtMs = connectedAtMs,
                speedTestInFlight = false,
                speedTestTimedOut = false,
                interfaceName = interfaceName,
                failureCategory = failureCategory,
            ),
            persist = persist,
        )
    }

    fun updateTraffic(
        context: Context,
        rxBytes: Long,
        txBytes: Long,
        rxRateBytesPerSec: Long,
        txRateBytesPerSec: Long,
        interfaceName: String? = _snapshot.value.interfaceName,
        persist: Boolean = false,
    ) {
        write(
            context = context,
            next = _snapshot.value.copy(
                speedTestTimedOut = false,
                sessionDurationMs = sessionDurationMs(_snapshot.value),
                rxBytes = rxBytes,
                txBytes = txBytes,
                rxRateBytesPerSec = rxRateBytesPerSec,
                txRateBytesPerSec = txRateBytesPerSec,
                interfaceName = interfaceName,
            ),
            persist = persist,
        )
    }

    /**
     * B-F5: the session duration, derived rather than stored. The stored
     * [VpnRuntimeSnapshot.sessionDurationMs] field was never written by
     * anyone (it sat at its 0 initial value forever), so API consumers
     * always read a duration of 0. Computed from
     * [VpnRuntimeSnapshot.connectedAtMs] exactly like the home screen
     * does, so both surfaces agree: connected = now - connectedAt,
     * anything else = 0.
     */
    fun sessionDurationMs(snapshot: VpnRuntimeSnapshot, nowMs: Long = System.currentTimeMillis()): Long {
        val connectedAt = snapshot.connectedAtMs ?: return 0L
        if (snapshot.status != ConnectionStatus.Connected) return 0L
        return (nowMs - connectedAt).coerceAtLeast(0L)
    }

    fun setSpeedTestInFlight(
        context: Context,
        inFlight: Boolean,
        persist: Boolean = false,
    ) {
        write(
            context = context,
            next = _snapshot.value.copy(
                speedTestInFlight = inFlight,
                speedTestTimedOut = if (inFlight) false else _snapshot.value.speedTestTimedOut,
            ),
            persist = persist,
        )
    }

    fun setSpeedTestTimedOut(
        context: Context,
        timedOut: Boolean,
        persist: Boolean = false,
    ) {
        write(
            context = context,
            next = _snapshot.value.copy(
                speedTestInFlight = false,
                speedTestTimedOut = timedOut,
            ),
            persist = persist,
        )
    }

    fun reset(
        context: Context,
        status: ConnectionStatus = ConnectionStatus.Disconnected,
        activeServerId: String? = null,
        message: String? = null,
        persist: Boolean = true,
        failureCategory: CoreFailureCategory? = null,
    ) {
        write(
            context = context,
            next = VpnRuntimeSnapshot(
                status = status,
                activeServerId = activeServerId,
                message = message,
                speedTestInFlight = false,
                speedTestTimedOut = false,
                failureCategory = failureCategory,
            ),
            persist = persist,
        )
    }

    private fun write(
        context: Context,
        next: VpnRuntimeSnapshot,
        persist: Boolean,
    ) {
        _snapshot.value = next
        if (!persist) return
        val editor = prefs(context).edit()
        editor.putString(STATE_KEY, serializeSnapshot(next).toString())
        editor.apply()
    }

    private fun parseSnapshot(raw: String): VpnRuntimeSnapshot {
        return runCatching {
            val json = JSONObject(raw)
            VpnRuntimeSnapshot(
                status = runCatching {
                    enumValueOf<ConnectionStatus>(json.optString("status"))
                }.getOrDefault(ConnectionStatus.Disconnected),
                activeServerId = json.optString("activeServerId").takeIf { it.isNotBlank() },
                message = json.optString("message").takeIf { it.isNotBlank() },
                connectedAtMs = json.optLong("connectedAtMs").takeIf { it > 0L },
                speedTestInFlight = json.optBoolean("speedTestInFlight", false),
                speedTestTimedOut = json.optBoolean("speedTestTimedOut", false),
                sessionDurationMs = json.optLong("sessionDurationMs", 0L),
                rxBytes = json.optLong("rxBytes", 0L),
                txBytes = json.optLong("txBytes", 0L),
                rxRateBytesPerSec = json.optLong("rxRateBytesPerSec", 0L),
                txRateBytesPerSec = json.optLong("txRateBytesPerSec", 0L),
                interfaceName = json.optString("interfaceName").takeIf { it.isNotBlank() },
                failureCategory = runCatching {
                    enumValueOf<CoreFailureCategory>(json.optString("failureCategory"))
                }.getOrNull(),
            )
        }.getOrDefault(VpnRuntimeSnapshot())
    }

    private fun reconcileWithSystemState(
        snapshot: VpnRuntimeSnapshot,
        serviceRunning: Boolean,
    ): VpnRuntimeSnapshot {
        if (snapshot.status == ConnectionStatus.Disconnected) return snapshot
        // The tunnel lives in this process's XrayVpnService: a saved
        // "connected" without it is left over from a process that died.
        // Asking the system whether "a VPN" is up isn't enough, since that
        // can be another app's VPN, which took ours down.
        if (serviceRunning) return snapshot
        return VpnRuntimeSnapshot(
            status = ConnectionStatus.Disconnected,
            activeServerId = null,
            message = tr("检测到系统 VPN 当前未连接，已同步为未连接状态。", "The system VPN isn't connected; status updated to disconnected.", "Системный VPN не подключён, статус обновлён на «отключено»."),
            speedTestInFlight = false,
            speedTestTimedOut = false,
        )
    }

    private fun serializeSnapshot(snapshot: VpnRuntimeSnapshot): JSONObject {
        return JSONObject().apply {
            put("status", snapshot.status.name)
            putOpt("activeServerId", snapshot.activeServerId)
            putOpt("message", snapshot.message)
            putOpt("connectedAtMs", snapshot.connectedAtMs)
            put("speedTestInFlight", snapshot.speedTestInFlight)
            put("speedTestTimedOut", snapshot.speedTestTimedOut)
            put("sessionDurationMs", snapshot.sessionDurationMs)
            put("rxBytes", snapshot.rxBytes)
            put("txBytes", snapshot.txBytes)
            put("rxRateBytesPerSec", snapshot.rxRateBytesPerSec)
            put("txRateBytesPerSec", snapshot.txRateBytesPerSec)
            putOpt("interfaceName", snapshot.interfaceName)
            putOpt("failureCategory", snapshot.failureCategory?.name)
        }
    }
}
