package com.mallocgfw.app.model

/**
 * The age of a persisted measurement stamp ([ServerNode.latencyTestedAtMs] /
 * [ServerNode.downloadTestedAtMs]) at [nowMs], or null when the stamp
 * carries no usable age: never measured (0), or dated in the future.
 *
 * A future stamp — a backup restored from a device whose clock ran ahead,
 * or a stamp left behind after the user moved the clock back — is not
 * comparable to this device's clock, so it must never read as "just
 * measured" (B-F4). Every freshness decision goes through here and treats
 * a null age as expired: the node is eligible for retesting and shows as
 * stale until a real measurement replaces the stamp. (Display-only
 * relative-time text keeps its own clamp; this is only for decisions.)
 */
fun measurementAgeMs(testedAtMs: Long, nowMs: Long): Long? =
    if (testedAtMs <= 0L || testedAtMs > nowMs) null else nowMs - testedAtMs

/**
 * The display staleness window (24 h): a measured latency older than this
 * is shown faded with a clock, never as if it were fresh. Display-only —
 * the auto-select decision window is [AutoSelectEngine.freshMs] (16 h at
 * the built-in interval) and is NOT this value; the two windows keep
 * their separate meanings and numbers (single-source latency rework,
 * 2026-12-06: what converged is the SOURCE and the STATE DECISION, not
 * the windows).
 */
const val LATENCY_DISPLAY_STALE_AFTER_MS: Long = 24L * 60L * 60L * 1000L

/** The five ways a node's latency can read on any surface. */
enum class LatencyDisplayState { Testing, Fresh, Stale, Failed, Untested }

/**
 * The ONE latency display-state decision, shared by Home's ConnectHero,
 * the nodes-page grid card and the manual-nodes row (single-source
 * latency, 2026-12-06). Before this, Home had no stale concept at all
 * (its number always rendered fresh-bright) while the cards faded a
 * result older than 24 h or carrying a failure — the same fact read two
 * ways on two screens. Every surface now classifies through here and
 * differs only in how it draws the state:
 * - [LatencyDisplayState.Testing]: a probe for this node is in flight.
 * - [LatencyDisplayState.Fresh]: a value inside the display window with
 *   no failure recorded after it.
 * - [LatencyDisplayState.Stale]: a value exists but is older than the
 *   window, has an unknown/future stamp, or its latest attempt failed
 *   ([latencyError] set — since the G fix a failure preserves the last
 *   good value, and that value must read as stale, never fresh, never
 *   "--").
 * - [LatencyDisplayState.Failed]: no value, but an attempt was stamped.
 * - [LatencyDisplayState.Untested]: never measured.
 */
fun latencyDisplayState(
    latencyMs: Int,
    latencyError: String?,
    latencyTestedAtMs: Long,
    testing: Boolean,
    nowMs: Long,
): LatencyDisplayState {
    if (testing) return LatencyDisplayState.Testing
    if (latencyMs > 0) {
        val age = measurementAgeMs(latencyTestedAtMs, nowMs)
        return if (latencyError != null || age == null || age > LATENCY_DISPLAY_STALE_AFTER_MS) {
            LatencyDisplayState.Stale
        } else {
            LatencyDisplayState.Fresh
        }
    }
    if (latencyTestedAtMs > 0L) return LatencyDisplayState.Failed
    return LatencyDisplayState.Untested
}
