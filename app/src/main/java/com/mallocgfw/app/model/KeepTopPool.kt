package com.mallocgfw.app.model

/**
 * KeepTop (F2, Hiddify parity): instead of running only the selected node,
 * the running config balances across the fastest N nodes. [members] is the
 * pool in order, head first — the head is always the selected node, so the
 * user's (or auto-select's) choice stays in the running config even when
 * it is not one of the fastest N by measurement.
 *
 * The pool is computed from the measurements already saved on the nodes
 * (latency + self-learned quality history) — nothing here measures anything.
 * AutoSelectRunner stays the one component that measures and refreshes the
 * data; this only reads what it saved, so a pool refresh never repeats a
 * probe. The pool is rebuilt on every connect / switch, when the core
 * restarts with a fresh config; a running core keeps the pool it started
 * with. A7 (updated, baseline §3): runtime health is now the core's job —
 * the generated config carries an observatory probing every member and a
 * leastPing balancer that skips members whose probes fail, with a
 * fallback to the pool head when all of them fail (see
 * XrayConfigFactory.keepTopBalancers). A member that dies mid-connection
 * is therefore dropped from new picks within one probe interval instead
 * of keeping its share until the next rebuild.
 */
data class KeepTopConfig(
    val members: List<ServerNode>,
    val strategy: LoadBalanceStrategy,
)

object KeepTopPool {
    /** The balancer owns this tag in routing.balancers; no outbound carries it when the pool runs. */
    const val BALANCER_TAG = "proxy"

    /** Tag of pool member [index] (head = 0 = the selected node). */
    fun memberTag(index: Int): String = "keeptop-$index"

    /**
     * The pool for the next connect, or null for the single-node config
     * (KeepTop off, no node selected, or fewer than two usable measured
     * nodes — a balancer with one member balances nothing, so the plain
     * config runs instead and the user is told why on the nodes page).
     *
     * Ranking reuses the self-learned score ([NodeQualityHistory], the same
     * one [AutoSelectEngine.rank] ranks by for the Latency criterion): a
     * node's effective latency is its history score inverted, falling back
     * to its latest saved latency when it has no usable history. Only nodes
     * with a fresh, stable measurement rank at all — untested nodes never
     * join the pool on a guess, and the selected node is always the head.
     * Candidates are the auto-select pool ([AutoSelectEngine.pool]: groups,
     * keywords, favourites, info nodes), so the pool never pulls in a node
     * the user's own filters rule out.
     *
     * Freshness uses the shared auto-select window
     * ([AutoSelectEngine.freshMs]), same as [AutoSelectEngine.pickBeforeConnect].
     */
    fun select(
        selected: ServerNode?,
        servers: List<ServerNode>,
        settings: AppSettings,
        usable: (ServerNode) -> Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ): KeepTopConfig? {
        if (!settings.keepTopEnabled) return null
        val selectedNode = selected ?: return null
        val freshMs = AutoSelectEngine.freshMs(settings.autoSelect)
        val ranked = AutoSelectEngine.pool(servers, settings.autoSelect, usable)
            .filter { it.latencyMs > 0 && it.stable && measurementAgeMs(it.latencyTestedAtMs, nowMs)?.let { age -> age <= freshMs } == true }
            .map { it to effectiveLatencyMs(it, nowMs) }
            .sortedWith(compareBy({ it.second }, { it.first.name.lowercase() }))
            .map { it.first }
            .filter { it.id != selectedNode.id }
        val members = listOf(selectedNode) + ranked.take((settings.keepTopCount.coerceIn(1, 10)) - 1)
        if (members.size < 2) return null
        return KeepTopConfig(members = members, strategy = settings.loadBalanceStrategy)
    }

    /** Learned (effective) latency, or the latest saved latency with no usable history. */
    fun effectiveLatencyMs(node: ServerNode, nowMs: Long): Int =
        node.qualityHistory.score(nowMs)?.let(NodeQualityHistory::effectiveLatencyMs) ?: node.latencyMs
}
