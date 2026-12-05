package com.mallocgfw.app.xray

import android.content.Context

/**
 * Storage backend for [AutoConnectBreaker]: a thin key/value seam so the
 * breaker logic is unit-testable without an Android [Context]. The
 * production backend is [SharedPrefsAutoConnectBreakerStorage].
 */
interface AutoConnectBreakerStorage {
    fun get(key: String): String?
    fun put(key: String, value: String?)
}

/** SharedPreferences backend: its own prefs file, synchronous commits —
 * a breaker decision must survive the process being killed right after
 * it was made, which `apply()` does not promise. */
class SharedPrefsAutoConnectBreakerStorage(context: Context) : AutoConnectBreakerStorage {
    private val prefs = context.applicationContext.getSharedPreferences(
        AutoConnectBreaker.PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    override fun get(key: String): String? = prefs.getString(key, null)

    override fun put(key: String, value: String?) {
        val editor = prefs.edit()
        if (value == null) editor.remove(key) else editor.putString(key, value)
        editor.commit()
    }
}

/**
 * The global circuit breaker for automatic connects (baseline §6, audit
 * A-F7). Generalises the one time-window limit the Tailscale recovery
 * already had (3 per 10 minutes) to every automatic trigger source:
 * backoff reconnects, system redelivery / Always-on starts, system-DNS
 * change reconnects, Tailscale recovery reconnects, auto-select
 * switches and heartbeat failovers all funnel through
 * `XrayVpnService.beginConnect`'s automatic entry, which is the single
 * accounting point — so no source can stack its own retries on top of
 * another's into an unbounded core-restart loop.
 *
 * State lives in [storage], not in memory: a service process restarted
 * by the system (Always-on / START_REDELIVER_INTENT) restores the same
 * counts instead of starting from zero, which is what made the old
 * in-memory counters unbounded across restarts.
 *
 * Manual connects are never blocked; a manual connect (issued, whether
 * or not it succeeds) resets the breaker — the user taking over is the
 * reset. The backoff reconnect budget (the service's 3 attempts) lives
 * here too, with its window anchor, for the same cross-process reason.
 *
 * Settings-change reconnects are exempt (see [tryRecordAutoAttempt]):
 * they are the user changing a setting and the app re-applying it, not
 * a retry loop, so they are neither counted nor blocked here. Fault
 * reconnects (backoff, failover, recovery) get no exemption.
 */
class AutoConnectBreaker(
    private val storage: AutoConnectBreakerStorage,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val windowMs: Long = WINDOW_MS,
    private val limit: Int = LIMIT,
) {

    /**
     * Records one automatic connect attempt. Returns false when the
     * window is already full: the caller must stand down (a rejected
     * attempt is not itself recorded, so the window slides from the
     * last real attempt instead of being extended by every refusal).
     *
     * [exempt]: a settings-change reconnect — always allowed and never
     * recorded, so repeated settings changes cannot trip the breaker
     * or eat the budget fault reconnects need.
     */
    @Synchronized
    fun tryRecordAutoAttempt(exempt: Boolean = false): Boolean {
        if (exempt) return true
        val now = nowMs()
        val attempts = loadAttempts(now)
        if (attempts.size >= limit) return false
        saveAttempts(attempts + now)
        return true
    }

    /** Automatic attempts still inside the window. */
    @Synchronized
    fun autoAttemptsInWindow(): Int = loadAttempts(nowMs()).size

    /** The user took over (a manual connect was issued): clear everything. */
    @Synchronized
    fun reset() {
        storage.put(KEY_ATTEMPTS, null)
        clearReconnectBudget()
    }

    // ---- backoff reconnect budget (persisted) ----

    /** Attempts already spent in the current budget window (0 once the anchor ages out). */
    @Synchronized
    fun reconnectAttempts(): Int {
        val anchor = storage.get(KEY_RECONNECT_ANCHOR)?.toLongOrNull() ?: return 0
        if (nowMs() - anchor > windowMs) {
            clearReconnectBudget()
            return 0
        }
        return storage.get(KEY_RECONNECT_COUNT)?.toIntOrNull() ?: 0
    }

    /** Spends one budget attempt and returns the new count (1-based). */
    @Synchronized
    fun recordReconnectAttempt(): Int {
        val current = reconnectAttempts()
        if (current == 0) {
            storage.put(KEY_RECONNECT_ANCHOR, nowMs().toString())
        }
        val next = current + 1
        storage.put(KEY_RECONNECT_COUNT, next.toString())
        return next
    }

    /** A connect succeeded (or the session ended by hand): budget restored. */
    @Synchronized
    fun clearReconnectBudget() {
        storage.put(KEY_RECONNECT_COUNT, null)
        storage.put(KEY_RECONNECT_ANCHOR, null)
    }

    private fun loadAttempts(now: Long): List<Long> {
        val raw = storage.get(KEY_ATTEMPTS) ?: return emptyList()
        val kept = raw.split(',')
            .mapNotNull { it.trim().toLongOrNull() }
            .filter { now - it <= windowMs }
            .sorted()
        if (kept.joinToString(",") != raw) {
            saveAttempts(kept)
        }
        return kept
    }

    private fun saveAttempts(attempts: List<Long>) {
        storage.put(KEY_ATTEMPTS, attempts.takeIf { it.isNotEmpty() }?.joinToString(","))
    }

    companion object {
        const val PREFS_NAME = "hopoint_auto_connect_breaker"

        /** Same window as the Tailscale recovery limit it generalises. */
        const val WINDOW_MS = 10 * 60_000L

        /**
         * Attempts per window. One genuine accident chain costs: up to 3
         * backoff reconnects + 1–2 system redeliveries + 1 DNS-change
         * reconnect + 1 Tailscale recovery + 1 auto-select / heartbeat
         * failover reconnect ≈ 7–8, so 8 lets a real incident play out
         * without tripping, while a deterministic failure loop (which
         * cycles in seconds) is cut off inside the first window instead
         * of restarting the core forever.
         */
        const val LIMIT = 8

        private const val KEY_ATTEMPTS = "auto_attempt_timestamps"
        private const val KEY_RECONNECT_COUNT = "reconnect_attempt_count"
        private const val KEY_RECONNECT_ANCHOR = "reconnect_window_anchor_ms"
    }
}
