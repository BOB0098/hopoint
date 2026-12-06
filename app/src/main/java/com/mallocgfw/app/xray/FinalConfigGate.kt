package com.mallocgfw.app.xray

import com.mallocgfw.app.model.NodeCompatibility
import com.mallocgfw.app.model.tr
import org.json.JSONObject

/**
 * The final-config semantic gate: the last app-side check before a config
 * is handed to the core, judging the config itself rather than the nodes
 * it was built from.
 *
 * Why this exists (1.0.3 real-device incident, problem 1): the node-level
 * gates — import marking, KeepTop membership, the generation-layer
 * coreIncompatibility check in XrayConfigFactory.proxyOutbound — all judge
 * ServerNodes. A producer that assembles or rewrites outbounds AFTER
 * those gates bypasses every one of them: a per-subscription override
 * fragment (ConfigOverride, a3) merges into the generated config by tag
 * and may replace a generated outbound (keeptop-0 included) with a
 * combination the core refuses, and ConfigOverride only shape-checks
 * fragments (its own KDoc: semantic rejection is covered one layer down
 * by the core rejecting the config once). On the device that first core
 * rejection is what surfaced: failed to build outbound config with tag
 * keeptop-0 ... REALITY only supports RAW, XHTTP and gRPC for now.
 *
 * This gate closes the class, for every producer (generated, override,
 * custom config, and any future one): each outbound of the exact final
 * config is run through the same combination rules the node gates use
 * ([NodeCompatibility.reasonFor]). A hit is a deterministic
 * [CoreFailureCategory.Config] failure with a Chinese page-state reason,
 * and the config never reaches testXray / runXray. The native preflight
 * stays as the layer below for everything this rule set does not model.
 */
object FinalConfigGate {

    /**
     * Why the core would refuse [configJson], as tag plus reason for the
     * first offending outbound, or null when no outbound trips a rule.
     * Unparseable input returns null: shape errors belong to the native
     * preflight and to the producers, not to this gate.
     */
    fun incompatibility(configJson: String): String? {
        val root = runCatching { JSONObject(configJson) }.getOrNull() ?: return null
        val outbounds = root.optJSONArray("outbounds") ?: return null
        for (index in 0 until outbounds.length()) {
            val outbound = outbounds.optJSONObject(index) ?: continue
            val reason = NodeCompatibility.reasonFor(outbound) ?: continue
            val tag = outbound.optString("tag").ifBlank { "#$index" }
            return "$tag：$reason"
        }
        return null
    }

    /** The page-state wording for a refusal: the fixed prefix plus the offending outbound and its reason. */
    fun failureMessage(detail: String): String = tr(
        "最终配置校验未通过：$detail",
        "Final config check failed: $detail",
        "Итоговая проверка конфигурации не пройдена: $detail",
    )
}
