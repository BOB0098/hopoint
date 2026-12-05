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
