package com.mallocgfw.app.xray

import com.mallocgfw.app.model.NodeCompatibility
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.model.XrayNamedOutbound
import com.mallocgfw.app.model.XrayRoutingRule

/**
 * Routed outbounds (per-app, media, NODE: rule) that can't run would fail the
 * whole start and keep the main node off too. They are left out before the
 * start; their traffic then follows the rule's policy (the main node).
 */
object RoutedOutboundFallback {
    /**
     * Routed outbounds the one bundled core can't run: an unsupported protocol
     * (SSR, TUIC, a legacy cipher …), or a node saved by a build that ran a
     * second core. The reason is shown to the user, never silently swallowed.
     */
    fun unusableOutbounds(extras: List<XrayNamedOutbound>): List<Pair<XrayNamedOutbound, String>> =
        extras.mapNotNull { extra ->
            NodeCompatibility.coreIncompatibility(extra.node)?.let { extra to it }
        }

    /**
     * Routed outbounds whose pre-proxy chain can't run (a loop or an
     * over-long chain saved by an older version), with the reason.
     */
    fun brokenChains(extras: List<XrayNamedOutbound>, servers: List<ServerNode>): List<Pair<XrayNamedOutbound, String>> =
        extras.mapNotNull { extra -> XrayConfigFactory.preProxyChain(extra.node, servers).problem?.let { extra to it } }

    /** [rules] with the dropped outbounds' rules sent to their policy target instead (main node, direct, block). */
    fun withoutOutbounds(rules: List<XrayRoutingRule>, dropped: List<XrayNamedOutbound>): List<XrayRoutingRule> {
        val tags = dropped.map { it.tag }.toSet()
        return rules.map { if (it.outboundTag in tags) it.copy(outboundTag = null) else it }
    }
}
