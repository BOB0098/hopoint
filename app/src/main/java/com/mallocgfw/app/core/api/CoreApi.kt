package com.mallocgfw.app.core.api

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The only way the app talks to whatever runs the tunnel.
 *
 * Today [XrayCoreApi] implements this over the bundled Xray binary; a Go core
 * is expected to implement the same contract over JNI, at which point the UI
 * and the MCP tools don't change. Kept free of Android and Compose types on
 * purpose: the app's node library and settings stay above this line, and the
 * core only ever sees ids.
 *
 * Spec: docs/CORE_API_SPEC.md.
 */
interface CoreApi {

    val apiVersion: Int

    /** Current tunnel state. Never null: [CorePhase.Idle] before [initialize]. */
    val status: StateFlow<CoreStatus>

    /** Phase changes as they happen, for hosts that can't collect [status]. */
    val events: SharedFlow<CoreEvent>

    /**
     * Loads the core and its assets. Safe to call twice: the second call is a
     * no-op that returns the current status.
     *
     * @throws CoreFailure [CoreFailureCode.Internal] when the binary or the
     *   assets can't be loaded.
     */
    suspend fun initialize(config: CoreConfig): CoreStatus

    /**
     * Brings the tunnel up on [nodeId], or reconnects if it's already running
     * on another node. Idempotent: starting the node that is already up
     * returns the existing session without touching the tunnel.
     *
     * @throws CoreFailure with [CoreFailureCode.NodeNotFound],
     *   [CoreFailureCode.UnsupportedNode], [CoreFailureCode.VpnPermissionMissing]
     *   or [CoreFailureCode.Rejected].
     */
    suspend fun start(nodeId: String): Result<CoreSession>

    /**
     * Takes the tunnel down. [internal] marks the app's own disconnect (the
     * node it ran on is gone), which lockdown doesn't block.
     *
     * @throws CoreFailure [CoreFailureCode.BlockedByLockdown] when the user has
     *   to turn always-on off first.
     */
    suspend fun stop(internal: Boolean = false): Result<Unit>

    /**
     * Moves an open connection to [nodeId] without the user disconnecting.
     *
     * @throws CoreFailure [CoreFailureCode.NotConnected] when nothing is up.
     */
    suspend fun switchNode(nodeId: String): Result<CoreSession>

    /** Byte counters and rates of the current session; zeroes when idle. */
    fun statistics(): CoreStatistics

    /** Round-trip latency to [nodeId], measured without disturbing the tunnel. */
    suspend fun testLatency(nodeId: String): Result<LatencySample>

    /** Download throughput through [nodeId]. */
    suspend fun testDownload(nodeId: String): Result<SpeedSample>

    /** The newest [limit] log lines, oldest first. */
    fun logs(limit: Int = 200): List<CoreLogEntry>
}
