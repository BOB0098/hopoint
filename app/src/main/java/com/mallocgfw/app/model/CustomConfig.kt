package com.mallocgfw.app.model

import org.json.JSONObject

/**
 * Hand-written full Xray config (a4, FlClash custom profile): the user writes
 * the whole config instead of letting the app generate it, and the runtime
 * preview shows the effective config the core is running.
 *
 * FlClash's custom profile is a full Clash config the user writes by hand
 * (profiles/custom/custom.dart), with a read-only preview of the rendered
 * effective config (profiles/preview.dart). Hopoint's equivalent is a full
 * Xray JSON config: [validate] is the gate before it can be enabled,
 * [resolve] picks what the core runs, and the preview screen shows the
 * recorded effective config.
 *
 * Safety: a custom config never bricks the app. Enabling requires [validate]
 * to pass; [resolve] re-validates at apply time and falls back to the
 * generated config when the text is missing or invalid; and
 * XrayCoreManager retries once with the generated config when the core
 * itself rejects the custom one.
 */
object CustomConfig {
    /** SharedPreferences holds the whole state as one JSON string; a config
     * bigger than this is almost certainly a paste accident. */
    const val MAX_TEXT_CHARS = 262_144

    sealed interface Check {
        data class Valid(val inbounds: Int, val outbounds: Int) : Check
        data class Invalid(val reason: String) : Check
    }

    /**
     * The structural bar for a hand-written config: real JSON object, a
     * non-empty `outbounds` array (every entry tagged with a protocol), a
     * non-empty `inbounds` array that includes a `tun` inbound (the VPN
     * tunnel has nothing to read without one), and a well-formed `routing`
     * section when present. This is structure only — whether Xray accepts
     * the semantics is decided at apply time, with a fallback.
     */
    fun validate(text: String): Check {
        if (text.isBlank()) {
            return Check.Invalid(tr("配置为空，请输入完整的 Xray JSON 配置。", "The config is empty. Paste the full Xray JSON config.", "Конфигурация пуста. Вставьте полную JSON-конфигурацию Xray."))
        }
        if (text.length > MAX_TEXT_CHARS) {
            return Check.Invalid(tr("配置过长（${text.length} 字符，上限 $MAX_TEXT_CHARS）。", "The config is too long (${text.length} chars, max $MAX_TEXT_CHARS).", "Конфигурация слишком длинная (${text.length} симв., макс. $MAX_TEXT_CHARS)."))
        }
        val json = runCatching { JSONObject(text) }.getOrElse { error ->
            return Check.Invalid(tr("不是有效的 JSON：${error.message ?: "解析失败"}", "Not valid JSON: ${error.message ?: "parse failed"}", "Недействительный JSON: ${error.message ?: "ошибка разбора"}"))
        }
        val outbounds = json.optJSONArray("outbounds")
        if (outbounds == null || outbounds.length() == 0) {
            return Check.Invalid(tr("缺少 outbounds（至少要有一个出站）。", "Missing outbounds (at least one outbound is required).", "Отсутствует outbounds (нужен хотя бы один исходящий)."))
        }
        for (i in 0 until outbounds.length()) {
            val outbound = outbounds.optJSONObject(i)
                ?: return Check.Invalid(tr("第 ${i + 1} 个出站不是 JSON 对象。", "Outbound ${i + 1} is not a JSON object.", "Исходящий ${i + 1} — не JSON-объект."))
            if (outbound.optString("tag").isBlank() || outbound.optString("protocol").isBlank()) {
                return Check.Invalid(tr("第 ${i + 1} 个出站缺少 tag 或 protocol。", "Outbound ${i + 1} is missing tag or protocol.", "У исходящего ${i + 1} нет tag или protocol."))
            }
        }
        val inbounds = json.optJSONArray("inbounds")
        if (inbounds == null || inbounds.length() == 0) {
            return Check.Invalid(tr("缺少 inbounds（至少要有一个入站）。", "Missing inbounds (at least one inbound is required).", "Отсутствует inbounds (нужен хотя бы один входящий)."))
        }
        var hasTun = false
        for (i in 0 until inbounds.length()) {
            val inbound = inbounds.optJSONObject(i)
                ?: return Check.Invalid(tr("第 ${i + 1} 个入站不是 JSON 对象。", "Inbound ${i + 1} is not a JSON object.", "Входящий ${i + 1} — не JSON-объект."))
            if (inbound.optString("protocol").isBlank()) {
                return Check.Invalid(tr("第 ${i + 1} 个入站缺少 protocol。", "Inbound ${i + 1} is missing protocol.", "У входящего ${i + 1} нет protocol."))
            }
            if (inbound.optString("protocol").equals("tun", ignoreCase = true)) hasTun = true
        }
        if (!hasTun) {
            return Check.Invalid(tr("缺少 protocol 为 tun 的入站：没有它 VPN 隧道收不到任何流量。", "Missing an inbound with protocol tun: without it the VPN tunnel carries no traffic.", "Нет входящего с protocol tun: без него VPN-туннель не пропускает трафик."))
        }
        val routing = json.optJSONObject("routing")
        if (json.has("routing") && routing == null) {
            return Check.Invalid(tr("routing 必须是 JSON 对象。", "routing must be a JSON object.", "routing должен быть JSON-объектом."))
        }
        if (routing != null && routing.has("rules") && routing.optJSONArray("rules") == null) {
            return Check.Invalid(tr("routing.rules 必须是数组。", "routing.rules must be an array.", "routing.rules должен быть массивом."))
        }
        return Check.Valid(inbounds = inbounds.length(), outbounds = outbounds.length())
    }

    /** Pretty-printed config, or the raw text when it does not parse. */
    fun prettyPrint(text: String): String =
        runCatching { JSONObject(text).toString(2) }.getOrElse { text }

    /**
     * What the core runs for [settings]: the user's text when custom mode is
     * on and the text validates, otherwise the [generatedJson]. Never returns
     * an invalid custom config — [note] says why the generated one was used.
     */
    fun resolve(settings: AppSettings, generatedJson: String): EffectiveConfig {
        if (!settings.customConfigEnabled) {
            return EffectiveConfig(generatedJson, ConfigSource.Generated)
        }
        val raw = settings.customConfigText
        if (raw.isBlank()) {
            return EffectiveConfig(
                generatedJson,
                ConfigSource.Generated,
                note = tr("已开启自定义配置，但内容为空，已使用生成配置。", "Custom config is enabled but empty, so the generated config is used.", "Пользовательская конфигурация включена, но пуста, поэтому используется сгенерированная."),
            )
        }
        return when (val check = validate(raw)) {
            is Check.Valid -> EffectiveConfig(prettyPrint(raw), ConfigSource.Custom, generatedJson)
            is Check.Invalid -> EffectiveConfig(
                generatedJson,
                ConfigSource.Generated,
                note = tr("自定义配置无效（${check.reason}），已使用生成配置。", "Custom config is invalid (${check.reason}), so the generated config is used.", "Пользовательская конфигурация недействительна (${check.reason}), поэтому используется сгенерированная."),
            )
        }
    }
}

/** Where the config the core runs came from. */
enum class ConfigSource {
    Generated,
    Custom,
    /** The custom config was rejected by the core at apply time; the generated config is running instead. */
    CustomFallback,
}

/** The config handed to the core, and where it came from. */
data class EffectiveConfig(
    val json: String,
    val source: ConfigSource,
    /** The generated config this custom config replaces; null unless [source] is [ConfigSource.Custom]. */
    val generatedJson: String? = null,
    /** Why the generated config is used although custom mode is on; null otherwise. */
    val note: String? = null,
)
