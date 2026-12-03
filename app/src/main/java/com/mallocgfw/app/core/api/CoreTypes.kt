package com.mallocgfw.app.core.api

/**
 * Version of [CoreApi]. Bumped when a signature or a type in this package
 * changes, so a Go implementation can refuse to bind to a Kotlin side it
 * doesn't match. See docs/CORE_API_SPEC.md.
 */
const val CORE_API_VERSION: Int = 1

enum class CoreLogLevel { ERROR, WARNING, INFO, DEBUG }

/**
 * What a platform hands the core at startup.
 *
 * Paths, not platform objects: the Android adapter derives the same values
 * from its own Context, and a Go core receives them over JNI unchanged.
 */
data class CoreConfig(
    val assetDir: String,
    val workDir: String,
    val logLevel: CoreLogLevel = CoreLogLevel.WARNING,
    val apiVersion: Int = CORE_API_VERSION,
)

/** What the tunnel is doing, in the terms a user would use. */
enum class CorePhase {
    /** Nothing loaded for this node. */
    Idle,
    /** Loading the core and its assets; no traffic yet. */
    Preparing,
    /** Bringing the tunnel up. */
    Connecting,
    /** Traffic flows through the node. */
    Connected,
    /** Tearing the tunnel down. */
    Disconnecting,
    /** The last attempt failed; [CoreStatus.message] says why. */
    Failed,
}

data class CoreStatus(
    val phase: CorePhase = CorePhase.Idle,
    val nodeId: String? = null,
    val nodeName: String? = null,
    val message: String? = null,
    /** When [phase] was entered, in epoch millis. 0 before the first change. */
    val sinceMs: Long = 0L,
    val version: String? = null,
    val abi: String? = null,
    /** Local SOCKS/HTTP ports, only meaningful for a standalone instance. */
    val socksPort: Int? = null,
    val httpPort: Int? = null,
    /**
     * True when the core runs on its own (the probe instance used by speed and
     * latency tests) rather than under the VPN service. [phase] is
     * [CorePhase.Connected] in that case, but no traffic is tunnelled.
     */
    val standalone: Boolean = false,
)

/** A running connection to one node. */
data class CoreSession(
    val nodeId: String,
    val nodeName: String,
    val startedAtMs: Long,
)

data class CoreStatistics(
    val connectedAtMs: Long? = null,
    val durationMs: Long = 0L,
    val rxBytes: Long = 0L,
    val txBytes: Long = 0L,
    val rxRateBytesPerSec: Long = 0L,
    val txRateBytesPerSec: Long = 0L,
    val speedTestInFlight: Boolean = false,
)

/** One line of the core's own log. [timestamp] is display text, not parseable. */
data class CoreLogEntry(
    val timestamp: String,
    val tag: String,
    val message: String,
)

data class LatencySample(
    val nodeId: String,
    val latencyMs: Int,
    /** True when measured through the core, false for a direct TCP/TLS probe. */
    val viaCore: Boolean,
)

data class SpeedSample(
    val nodeId: String,
    val bytesPerSecond: Long,
)

/**
 * Why an operation failed, in terms both a Kotlin and a Go implementation can
 * produce. Callers switch on [code]; [message] is for the user.
 */
enum class CoreFailureCode {
    /** No node with that id in the node library. */
    NodeNotFound,
    /** The node exists but this core can't run it (see NodeCompatibility). */
    UnsupportedNode,
    /** The user hasn't granted the system VPN permission yet. */
    VpnPermissionMissing,
    /** The core refused to start with the generated config. */
    Rejected,
    /** [CoreApi.switchNode] was called with no connection up. */
    NotConnected,
    /** Always-on VPN with lockdown is on; disconnecting would cut the phone off. */
    BlockedByLockdown,
    Timeout,
    Internal,
}

class CoreFailure(
    val code: CoreFailureCode,
    message: String,
    val detail: String? = null,
    cause: Throwable? = null,
) : Exception(message, cause)

sealed interface CoreEvent {
    data class PhaseChanged(val status: CoreStatus) : CoreEvent
    data class NodeSwitched(val session: CoreSession) : CoreEvent
}
