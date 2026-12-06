package com.mallocgfw.app.model

/**
 * F4 (middle route): the user's canonical first-run flow is
 * "import subscription → tap speed test → during the FIRST speed test
 * the app connects to the best-signal node on its own". This is the
 * pure decision behind that last step: given how a group latency run
 * ended, which node — if any — should the app connect to now?
 *
 * It is the disconnected counterpart of the connected-state failover
 * hook (`maybeFailoverAfterLatencyFailure`): that one wakes automatic
 * selection when the node in use fails; this one connects the best
 * node when a run finishes while nothing is connected. It never
 * preempts a live or forming connection.
 *
 * The pick itself is [AutoSelectEngine.pickBeforeConnect] with the
 * exact aperture the service uses at connect time (same usable
 * predicate, same freshness window), so the node chosen here is the
 * node a connect would have chosen anyway.
 *
 * Deliberately NOT gated on `AutoSelectSettings.enabled`: the spec
 * makes "first test connects the best node" the default product flow,
 * not a feature of the auto-select switch (which governs switching
 * *while connected*). [settings] is used only for what it also means
 * at connect time — ranking and region preference.
 */
object FirstTestAutoConnect {

    /**
     * The node to auto-connect after a group latency run, or null to
     * leave the app disconnected.
     *
     * [realSuccessCount]: nodes this run measured with a real latency
     * (> 0) — a run that produced no genuine success has nothing to
     * connect to, however the saved results look. [batchLevelFailure]:
     * the probe pipe ate the whole run (see LatencyBatchRun), so no
     * verdict in it can be trusted. [runCancelled]: the user stopped
     * the run — a cancelled test must not end in a connection the user
     * never asked to complete.
     */
    fun decide(
        status: ConnectionStatus,
        runCancelled: Boolean,
        realSuccessCount: Int,
        batchLevelFailure: Boolean,
        servers: List<ServerNode>,
        selected: ServerNode?,
        settings: AutoSelectSettings,
        usable: (ServerNode) -> Boolean,
        nowMs: Long,
        freshMs: Long,
        /**
         * D (2026-12-06): when given, ONLY nodes measured successfully in
         * THIS run are candidates. Without it, pickBeforeConnect roams the
         * whole saved list inside the (16 h) freshness window — a node in
         * another group with an hours-old good result could outrank this
         * run's real best and get connected as if it had won this run.
         * Null keeps the legacy aperture for non-run callers.
         */
        runMeasuredIds: Set<String>? = null,
    ): ServerNode? {
        // Never preempt: a connection exists, is forming, or is going
        // down — the run's results still inform it (the failover hook
        // handles the connected case), but F4 connects nothing.
        if (status != ConnectionStatus.Disconnected) return null
        if (runCancelled) return null
        if (batchLevelFailure) return null
        if (realSuccessCount <= 0) return null
        val candidates = if (runMeasuredIds != null) {
            servers.filter { it.id in runMeasuredIds }
        } else {
            servers
        }
        val pick = AutoSelectEngine.pickBeforeConnect(
            selected = selected,
            servers = candidates,
            settings = settings,
            usable = usable,
            nowMs = nowMs,
            freshMs = freshMs,
        )
        if (pick != null) return pick
        // pickBeforeConnect returning null means "keep the selected
        // node". Keeping it is only a connection worth making when
        // this run just proved it works: a fresh, real success on the
        // selected node itself, and the node must be runnable at all.
        if (runMeasuredIds != null && selected?.id !in runMeasuredIds) return null
        if (selected == null || selected.hiddenUnsupported || !usable(selected)) return null
        if (selected.latencyMs <= 0 || selected.latencyError != null) return null
        val age = measurementAgeMs(selected.latencyTestedAtMs, nowMs)
        return if (AutoSelectEngine.isFreshAge(age, freshMs)) selected else null
    }
}
