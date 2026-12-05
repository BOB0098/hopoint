package com.mallocgfw.app.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * Per-subscription config override (a3; FlClash "override" + "extend",
 * lib/views/config/override.dart + lib/views/profiles/extend/extend.dart).
 *
 * What it is: a user-supplied JSON fragment, stored on one subscription,
 * merged into the Xray config XrayConfigFactory generates for that
 * subscription's nodes — the subscription itself is never modified, and
 * the generated config stays the base. Only the currently active
 * subscription's fragment applies (XrayCoreManager passes it when it
 * builds the config); every other subscription keeps the pure generated
 * config. Clearing the fragment restores the pure generated config.
 *
 * What FlClash does, mapped onto Xray (not a literal port):
 * - FlClash "override" is a typed per-profile patch of config sections
 *   (rules, DNS, scripts, providers): each section's values replace the
 *   profile's, except map-like sections, which merge per key
 *   (mergeDnsOverride merges one section shallowly;
 *   mergeSnifferOverride merges protocol entries by name).
 * - FlClash "extend" is added rules (and a script) layered on top of the
 *   profile's own rules.
 * Hopoint has no Clash profile and no scripts/providers subsystems, so
 * the fragment is a JSON patch of the generated Xray config, with the
 * same two ideas: per-key merge where a key names the entry, and added
 * rules on top.
 *
 * Merge rule ([applyTo], applied after the base config is built):
 * - Objects merge recursively; a scalar replaces the base value.
 * - Arrays replace — except:
 *   - `routing.rules`: the fragment's rules are PREPENDED ahead of the
 *     generated rules. Xray matches first-match, so override rules win,
 *     and the generated rules (including the final catch-all) still run
 *     after them. This is the FlClash "extend" behaviour: added rules go
 *     on top. Replacing the whole list would also silently drop the
 *     generated rules, which is never what "add one rule" means.
 *   - `outbounds`: merged BY TAG — an entry whose tag matches a generated
 *     outbound replaces it, a new tag is appended. Dropping the whole
 *     list would orphan the routing rules that reference `proxy` /
 *     `direct` / `block` (and `tailscale` when it is on), so wholesale
 *     replacement is not offered; this is the FlClash per-key merge
 *     applied to Xray's tag-keyed arrays.
 * - `inbounds` is NOT an allowed key: the TUN / SOCKS / HTTP inbounds
 *   are the app's own listeners (local proxy ports, speed-test inbound).
 *   Replacing them would break the app, so the fragment cannot touch
 *   them at all.
 *
 * Safety: [validate] runs before anything is stored or applied. A
 * fragment that is not a JSON object, names a key outside the allowlist,
 * or fails a shape check is refused with a reason and the previous good
 * fragment (or none) stays in effect. [applyTo] itself never throws:
 * a bad fragment at merge time leaves the base config untouched, so a
 * stored override can never brick a connection — the worst case is the
 * generated config running without the patch.
 *
 * D3: that promise holds for what [validateFragment] can check
 * (shape, routing tags, log level). It does NOT cover Xray-level
 * semantic rejection — a dns.servers value or a policy value that is
 * shaped right but means nothing to Xray can still be refused by the
 * core at start time. That case is covered one layer down (A-F6):
 * XrayCoreManager keeps the same generated config built without the
 * override (EffectiveConfig.overrideFreeJson) and retries once with
 * it when the core rejects the override-carrying config, so a bad
 * fragment costs the override for that connection, not the connection
 * itself.
 */
object ConfigOverride {
    /** Top-level Xray sections a fragment may touch. */
    val ALLOWED_KEYS = setOf("log", "dns", "routing", "outbounds", "policy")

    /** Routing rules reference these; an `outbounds` fragment must keep them. */
    private val REQUIRED_OUTBOUND_TAGS = setOf("proxy", "direct", "block")

    /** Xray's log levels; anything else makes Xray reject the whole config. */
    private val LOG_LEVELS = setOf("debug", "info", "warning", "error", "none")

    /** Refuse fragments larger than this (a config patch, not a config). */
    const val MAX_FRAGMENT_CHARS = 64 * 1024

    sealed interface Validation {
        /** Blank input clears the override; [normalizedJson] is "" then. */
        data class Valid(val normalizedJson: String, val warning: String? = null) : Validation
        data class Invalid(val reason: String) : Validation
    }

    /**
     * Parses and shape-checks [raw]. Blank is valid (it clears the
     * override). A valid non-blank fragment is returned normalized
     * (pretty-printed, 2-space) so what is stored is what was checked.
     */
    fun validate(raw: String): Validation {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return Validation.Valid("")
        if (trimmed.length > MAX_FRAGMENT_CHARS) {
            return Validation.Invalid(
                tr(
                    "覆写内容太长（超过 ${MAX_FRAGMENT_CHARS / 1024}KB），请精简。",
                    "The override is too long (over ${MAX_FRAGMENT_CHARS / 1024}KB). Please shorten it.",
                    "Переопределение слишком длинное (больше ${MAX_FRAGMENT_CHARS / 1024} КБ). Сократите его.",
                ),
            )
        }
        val fragment = try {
            JSONObject(trimmed)
        } catch (error: Exception) {
            return Validation.Invalid(
                tr(
                    "不是有效的 JSON 对象：${error.message ?: "解析失败"}。",
                    "Not a valid JSON object: ${error.message ?: "parse failed"}.",
                    "Недопустимый объект JSON: ${error.message ?: "не удалось разобрать"}.",
                ),
            )
        }
        return validateFragment(fragment)
    }

    /** Shape checks on an already-parsed fragment object. */
    fun validateFragment(fragment: JSONObject): Validation {
        val keys = fragment.keys().asSequence().toList()
        val unknown = keys.firstOrNull { it !in ALLOWED_KEYS }
        if (unknown != null) {
            return Validation.Invalid(
                tr(
                    "不支持的顶层字段「$unknown」。可用：${ALLOWED_KEYS.sorted().joinToString("、")}。",
                    "Unsupported top-level key “$unknown”. Allowed: ${ALLOWED_KEYS.sorted().joinToString(", ")}.",
                    "Неподдерживаемый ключ верхнего уровня «$unknown». Допустимо: ${ALLOWED_KEYS.sorted().joinToString(", ")}.",
                ),
            )
        }
        fragment.optJSONObject("log")?.let { log ->
            if (log.has("loglevel") && log.opt("loglevel") !is String) {
                return Validation.Invalid(
                    tr("log.loglevel 必须是字符串。", "log.loglevel must be a string.", "log.loglevel должен быть строкой."),
                )
            }
            // D3: a string is not enough — Xray rejects an unknown level
            // and the whole config with it. Xray's levels are
            // debug/info/warning/error/none.
            val level = log.optString("loglevel")
            if (level.isNotBlank() && level.lowercase() !in LOG_LEVELS) {
                return Validation.Invalid(
                    tr(
                        "log.loglevel 只能是 ${LOG_LEVELS.joinToString("、")}，现在是「$level」，Xray 会拒收整份配置。",
                        "log.loglevel must be one of ${LOG_LEVELS.joinToString(", ")}; “$level” makes Xray reject the whole config.",
                        "log.loglevel должен быть одним из ${LOG_LEVELS.joinToString(", ")}; «$level» заставит Xray отклонить всю конфигурацию.",
                    ),
                )
            }
        }
        if (fragment.has("log") && fragment.opt("log") !is JSONObject) {
            return Validation.Invalid(
                tr("log 必须是 JSON 对象。", "log must be a JSON object.", "log должен быть объектом JSON."),
            )
        }
        if (fragment.has("dns") && fragment.opt("dns") !is JSONObject) {
            return Validation.Invalid(
                tr("dns 必须是 JSON 对象。", "dns must be a JSON object.", "dns должен быть объектом JSON."),
            )
        }
        fragment.optJSONObject("dns")?.optJSONArray("servers")?.let { servers ->
            if ((0 until servers.length()).any { servers.opt(it) !is JSONObject && servers.opt(it) !is String }) {
                return Validation.Invalid(
                    tr("dns.servers 里的每一项必须是对象或字符串。", "Every dns.servers entry must be an object or a string.", "Каждая запись dns.servers должна быть объектом или строкой."),
                )
            }
        }
        // A-F6 (semantic spot check): a dns.servers entry's port is the
        // one field the audit proved bricks the whole config — shaped
        // right (a number) but outside the range Xray accepts, so the
        // core refuses the merged config outright. Cheap to refuse here
        // with a reason the user can act on; the general semantic safety
        // net is the core-rejection fallback in XrayCoreManager, not an
        // ever-growing checklist here.
        fragment.optJSONObject("dns")?.optJSONArray("servers")?.let { servers ->
            for (i in 0 until servers.length()) {
                val entry = servers.optJSONObject(i) ?: continue
                if (!entry.has("port")) continue
                val port = entry.opt("port")
                val portNumber = (port as? Number)?.toInt()
                if (portNumber == null || portNumber !in 1..65535 || (port as Number).toDouble() != portNumber.toDouble()) {
                    return Validation.Invalid(
                        tr(
                            "dns.servers 第 ${i + 1} 项的 port「$port」无效：必须是 1–65535 之间的整数，否则 Xray 会拒收整份配置。",
                            "dns.servers entry ${i + 1} has an invalid port “$port”: it must be an integer between 1 and 65535, otherwise Xray rejects the whole config.",
                            "У записи dns.servers ${i + 1} недопустимый port «$port»: нужно целое число от 1 до 65535, иначе Xray отклонит всю конфигурацию.",
                        ),
                    )
                }
            }
        }
        if (fragment.optJSONObject("dns")?.has("servers") == true && fragment.optJSONObject("dns")?.opt("servers") !is JSONArray) {
            return Validation.Invalid(
                tr("dns.servers 必须是数组。", "dns.servers must be an array.", "dns.servers должен быть массивом."),
            )
        }
        if (fragment.has("policy") && fragment.opt("policy") !is JSONObject) {
            return Validation.Invalid(
                tr("policy 必须是 JSON 对象。", "policy must be a JSON object.", "policy должен быть объектом JSON."),
            )
        }
        // D3: the tags a routing rule may point at — the built-ins, the
        // tags this same fragment defines in its outbounds, and
        // "tailscale" (a generated outbound when Tailscale routes all
        // traffic). Anything else is a typo or a tag from another config,
        // and Xray would reject the whole config for it. Collected
        // leniently here; the outbounds block below still does the strict
        // shape checks, so a rule pointing at a malformed entry is
        // refused there anyway. (keeptop-N and routed-node tags are
        // per-run internals, not something a fragment rule should target.)
        val fragmentOutboundTags = fragment.optJSONArray("outbounds")?.let { outbounds ->
            (0 until outbounds.length()).mapNotNull { (outbounds.opt(it) as? JSONObject)?.optString("tag")?.takeIf { tag -> tag.isNotBlank() } }.toSet()
        }.orEmpty()
        val knownOutboundTags = REQUIRED_OUTBOUND_TAGS + fragmentOutboundTags + "tailscale"
        fragment.optJSONObject("routing")?.let { routing ->
            routing.opt("domainStrategy")?.let { strategy ->
                if (strategy !is String) {
                    return Validation.Invalid(
                        tr("routing.domainStrategy 必须是字符串。", "routing.domainStrategy must be a string.", "routing.domainStrategy должен быть строкой."),
                    )
                }
            }
            routing.optJSONArray("rules")?.let { rules ->
                for (i in 0 until rules.length()) {
                    val rule = rules.opt(i)
                    if (rule !is JSONObject) {
                        return Validation.Invalid(
                            tr("routing.rules 里的每一项必须是对象。", "Every routing.rules entry must be an object.", "Каждая запись routing.rules должна быть объектом."),
                        )
                    }
                    val outboundTag = rule.optString("outboundTag")
                    if (outboundTag.isBlank()) {
                        return Validation.Invalid(
                            tr("routing.rules 里的每条规则都要写 outboundTag（发往哪个出站）。", "Every routing.rules entry needs an outboundTag (which outbound it sends traffic to).", "У каждого правила routing.rules должен быть outboundTag (куда направлять трафик)."),
                        )
                    }
                    if (outboundTag !in knownOutboundTags) {
                        return Validation.Invalid(
                            tr(
                                "routing.rules 里的 outboundTag「$outboundTag」不存在。可用：${knownOutboundTags.sorted().joinToString("、")}（想发往自己的新出站，先在 outbounds 里定义它）。",
                                "routing.rules outboundTag “$outboundTag” doesn't exist. Available: ${knownOutboundTags.sorted().joinToString(", ")} (to send traffic to your own new outbound, define it in outbounds first).",
                                "outboundTag «$outboundTag» в routing.rules не существует. Доступно: ${knownOutboundTags.sorted().joinToString(", ")} (чтобы направлять трафик в свой новый исходящий, сначала определите его в outbounds).",
                            ),
                        )
                    }
                }
            }
            if (routing.has("rules") && routing.opt("rules") !is JSONArray) {
                return Validation.Invalid(
                    tr("routing.rules 必须是数组。", "routing.rules must be an array.", "routing.rules должен быть массивом."),
                )
            }
        }
        if (fragment.has("routing") && fragment.opt("routing") !is JSONObject) {
            return Validation.Invalid(
                tr("routing 必须是 JSON 对象。", "routing must be a JSON object.", "routing должен быть объектом JSON."),
            )
        }
        if (fragment.has("outbounds") && fragment.opt("outbounds") !is JSONArray) {
            return Validation.Invalid(
                tr("outbounds 必须是数组。", "outbounds must be an array.", "outbounds должен быть массивом."),
            )
        }
        var warning: String? = null
        fragment.optJSONArray("outbounds")?.let { outbounds ->
            val seenTags = mutableSetOf<String>()
            for (i in 0 until outbounds.length()) {
                val outbound = outbounds.opt(i)
                if (outbound !is JSONObject) {
                    return Validation.Invalid(
                        tr("outbounds 里的每一项必须是对象。", "Every outbounds entry must be an object.", "Каждая запись outbounds должна быть объектом."),
                    )
                }
                val tag = outbound.optString("tag")
                if (tag.isBlank()) {
                    return Validation.Invalid(
                        tr("outbounds 里的每个出站都要写 tag。", "Every outbounds entry needs a tag.", "У каждой записи outbounds должен быть tag."),
                    )
                }
                if (!seenTags.add(tag)) {
                    return Validation.Invalid(
                        tr("outbounds 里 tag「$tag」重复了。", "Duplicate outbounds tag “$tag”.", "Дублирующийся tag «$tag» в outbounds."),
                    )
                }
                if (outbound.optString("protocol").isBlank()) {
                    return Validation.Invalid(
                        tr("出站「$tag」要写 protocol。", "Outbound “$tag” needs a protocol.", "У исходящего «$tag» должен быть protocol."),
                    )
                }
            }
            // D3: adding only new tags never has to re-copy the three
            // built-ins (merge is by tag; unmentioned generated outbounds
            // stay). The three are only required when the fragment
            // replaces a built-in — and then the user gets a warning:
            // swapping a built-in's protocol reroutes traffic silently.
            val replacedBuiltIns = seenTags intersect REQUIRED_OUTBOUND_TAGS
            val missing = REQUIRED_OUTBOUND_TAGS - seenTags
            if (replacedBuiltIns.isNotEmpty() && missing.isNotEmpty()) {
                return Validation.Invalid(
                    tr(
                        "outbounds 覆写必须保留 ${missing.sorted().joinToString("、")} 出站（路由规则要用到它们）。",
                        "An outbounds override must keep the ${missing.sorted().joinToString(", ")} outbound(s) (the routing rules use them).",
                        "Переопределение outbounds должно сохранять исходящие ${missing.sorted().joinToString(", ")} (они нужны правилам маршрутизации).",
                    ),
                )
            }
            if (replacedBuiltIns.isNotEmpty()) {
                warning = tr(
                    "出站 ${replacedBuiltIns.sorted().joinToString("、")} 会替换内置出站，流量可能改道。请确认这就是你要的；只加新出站不需要重抄内置出站。",
                    "Outbound(s) ${replacedBuiltIns.sorted().joinToString(", ")} replace built-in outbound(s); traffic may be rerouted. Make sure this is what you want — adding a new outbound doesn't need the built-ins re-copied.",
                    "Исходящие ${replacedBuiltIns.sorted().joinToString(", ")} заменяют встроенные; трафик может пойти иначе. Убедитесь, что это то, что нужно; для нового исходящего встроенные копировать не надо.",
                )
            }
        }
        return Validation.Valid(fragment.toString(2), warning)
    }

    /**
     * Merges [fragmentJson] into [base] and returns the merged object.
     * Never throws and never mutates [base]: blank or invalid input
     * returns [base] unchanged (fail closed to the generated config).
     */
    fun applyTo(base: JSONObject, fragmentJson: String): JSONObject {
        if (fragmentJson.isBlank()) return base
        return runCatching {
            val fragment = JSONObject(fragmentJson)
            if (validateFragment(fragment) !is Validation.Valid) return base
            val merged = JSONObject(base.toString())
            mergeInto(merged, fragment)
            merged
        }.getOrElse { base }
    }

    /** Deep merge of [fragment] into [base]: objects recurse, scalars replace. */
    private fun mergeInto(base: JSONObject, fragment: JSONObject) {
        val keys = fragment.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val fragmentValue = fragment.opt(key)
            val baseValue = base.opt(key)
            when {
                key == "routing" && baseValue is JSONObject && fragmentValue is JSONObject -> {
                    mergeRouting(baseValue, fragmentValue)
                }
                key == "outbounds" && baseValue is JSONArray && fragmentValue is JSONArray -> {
                    base.put(key, mergeOutboundsByTag(baseValue, fragmentValue))
                }
                baseValue is JSONObject && fragmentValue is JSONObject -> {
                    val mergedChild = JSONObject(baseValue.toString())
                    mergeInto(mergedChild, fragmentValue)
                    base.put(key, mergedChild)
                }
                else -> base.put(key, fragmentValue)
            }
        }
    }

    /**
     * Routing merges like any object, except `rules`: the fragment's rules
     * go FIRST (Xray matches first-match), ahead of the generated rules.
     */
    private fun mergeRouting(base: JSONObject, fragment: JSONObject) {
        val fragmentRules = fragment.optJSONArray("rules")
        val baseRules = base.optJSONArray("rules")
        val keys = fragment.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (key == "rules") continue
            val fragmentValue = fragment.opt(key)
            val baseValue = base.opt(key)
            if (baseValue is JSONObject && fragmentValue is JSONObject) {
                val mergedChild = JSONObject(baseValue.toString())
                mergeInto(mergedChild, fragmentValue)
                base.put(key, mergedChild)
            } else {
                base.put(key, fragmentValue)
            }
        }
        if (fragmentRules != null && baseRules != null) {
            val merged = JSONArray()
            for (i in 0 until fragmentRules.length()) merged.put(fragmentRules.opt(i))
            for (i in 0 until baseRules.length()) merged.put(baseRules.opt(i))
            base.put("rules", merged)
        } else if (fragmentRules != null) {
            base.put("rules", fragmentRules)
        }
    }

    /**
     * Outbounds merge by tag: a fragment entry replaces the generated
     * outbound with the same tag, a new tag is appended. Order of the
     * generated outbounds is kept (the first one stays the default).
     */
    private fun mergeOutboundsByTag(base: JSONArray, fragment: JSONArray): JSONArray {
        val merged = JSONArray()
        val fragmentByTag = LinkedHashMap<String, JSONObject>()
        for (i in 0 until fragment.length()) {
            val entry = fragment.opt(i)
            if (entry is JSONObject) fragmentByTag[entry.optString("tag")] = entry
        }
        for (i in 0 until base.length()) {
            val entry = base.opt(i)
            if (entry is JSONObject) {
                merged.put(fragmentByTag.remove(entry.optString("tag")) ?: entry)
            } else {
                merged.put(entry)
            }
        }
        fragmentByTag.values.forEach { merged.put(it) }
        return merged
    }
}
