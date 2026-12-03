package com.mallocgfw.app.model

import java.net.InetAddress
import java.util.Locale
import org.json.JSONObject

/**
 * Whether Xray (the only bundled core) can run a node, and why not.
 *
 * NodePick ships a single core. Protocols Xray lacks (SSR, TUIC, AnyTLS,
 * Hysteria v1, Snell, Shadowsocks plugins) and configs Xray 26 refuses
 * (HTTP/2, plain VLESS/Trojan to public hosts, legacy flows and ciphers) are
 * reported as unsupported rather than handed to a second core.
 */
object NodeCompatibility {
    private val XRAY_SS_METHODS = setOf(
        "aes-128-gcm", "aead_aes_128_gcm",
        "aes-256-gcm", "aead_aes_256_gcm",
        "chacha20-poly1305", "aead_chacha20_poly1305", "chacha20-ietf-poly1305",
        "xchacha20-poly1305", "aead_xchacha20_poly1305", "xchacha20-ietf-poly1305",
        "2022-blake3-aes-128-gcm", "2022-blake3-aes-256-gcm", "2022-blake3-chacha20-poly1305",
    )
    private val VLESS_FLOWS = setOf("", "xtls-rprx-vision", "xtls-rprx-vision-udp443")
    private val REMOVED_TRANSPORTS = setOf("http", "h2", "h3", "quic")

    /** Shown for nodes saved by a build that ran a second core. */
    const val LEGACY_NODE_REASON = "该节点使用 NodePick 已移除的兼容内核，当前版本仅支持 Xray 原生协议"

    private val PRIVATE_DOMAIN_SUFFIXES = listOf("lan", "localdomain", "example", "invalid", "localhost", "test", "local", "home.arpa", "internal")

    /** Why the bundled core can't run this node, or null when it can. */
    fun coreIncompatibility(server: ServerNode): String? {
        // A node that builds an outbound runs, whatever its stored protocol says
        // (an `ssr://` link carrying a Shadowsocks 2022 cipher is a plain SS node).
        // The raw outbound is used, not the migrated one: migration swaps
        // allowInsecure for a pinned certificate, and the check below needs to
        // see that the node asked to skip verification at all.
        val outbound = runCatching { ManualNodeFactory.inspectOutbound(server) }.getOrNull()
        if (outbound != null) return reasonFor(outbound, server)
        // Data written by an older build: kept, listed, and explained — never dropped.
        if (server.mihomoProxyJson.isNotBlank()) {
            val type = runCatching { JSONObject(server.mihomoProxyJson).optString("type") }.getOrNull()
            val label = ProxyFormats.normalizedType(type)?.let(ProxyFormats::protocolLabel)
            return if (label != null) "暂不支持 $label 协议" else LEGACY_NODE_REASON
        }
        if (ManualNodeFactory.isSsrNode(server)) return "暂不支持 SSR 协议"
        return null
    }

    /** Why Xray 26 refuses this outbound, or null when it accepts it. */
    internal fun reasonFor(outbound: JSONObject, server: ServerNode? = null): String? {
        val protocol = outbound.optString("protocol").lowercase(Locale.ROOT)
        val stream = outbound.optJSONObject("streamSettings")
        val network = stream?.optString("network").orEmpty().lowercase(Locale.ROOT)
        val security = stream?.optString("security").orEmpty().lowercase(Locale.ROOT)
        if (network in REMOVED_TRANSPORTS) {
            return if (network == "quic") "QUIC 传输已被 Xray 内核移除" else "HTTP/2 传输已被 Xray 内核移除，请改用 XHTTP"
        }
        val settings = outbound.optJSONObject("settings") ?: JSONObject()
        val endpoint = firstEndpoint(settings)
        val user = endpoint?.optJSONArray("users")?.optJSONObject(0) ?: endpoint ?: settings
        if (security == "xtls") return "旧版 XTLS 已被 Xray 内核移除"
        val transportSecured = security == "tls" || security == "reality"
        when (protocol) {
            "vless" -> {
                val flow = user.optString("flow").lowercase(Locale.ROOT)
                if (flow !in VLESS_FLOWS) return "旧版 XTLS 流控（$flow）已被 Xray 内核移除"
                val encryption = user.optString("encryption").ifBlank { "none" }
                if (!transportSecured && encryption == "none" && isPublicHost(endpoint?.optString("address").orEmpty())) {
                    return "未加密的 VLESS 不能连接公网服务器（Xray 安全限制）"
                }
            }
            "trojan" -> {
                if (user.optString("flow").isNotBlank()) return "Trojan 的 flow 已被 Xray 内核移除"
                if (!transportSecured && isPublicHost(endpoint?.optString("address").orEmpty())) {
                    return "未加密的 Trojan 不能连接公网服务器（Xray 安全限制）"
                }
            }
            "hysteria" -> {
                // Xray refuses allowInsecure and replaces it with a pinned certificate.
                // QUIC can't be reached over TCP to fetch one, so a node that asked to
                // skip verification has no way to run.
                val tls = stream?.optJSONObject("tlsSettings")
                val pinned = !tls?.optString("pinnedPeerCertSha256").isNullOrBlank() ||
                    !tls?.optString("verifyPeerCertByName").isNullOrBlank()
                if (!pinned && tls?.optBoolean("allowInsecure") == true) {
                    return "Hysteria2 节点未校验证书，且该传输无法固定证书"
                }
            }
            "shadowsocks" -> {
                val method = user.optString("method").ifBlank { settings.optString("method") }.lowercase(Locale.ROOT)
                if (method.isNotBlank() && method !in XRAY_SS_METHODS) {
                    return "Xray 内核不支持 Shadowsocks 加密方式 $method"
                }
            }
        }
        return null
    }

    private fun firstEndpoint(settings: JSONObject): JSONObject? {
        if (settings.has("address")) return settings
        return settings.optJSONArray("vnext")?.optJSONObject(0)
            ?: settings.optJSONArray("servers")?.optJSONObject(0)
    }

    /** Mirrors Xray's requiresTransportSecurity(): private IPs and private domains are allowed. */
    internal fun isPublicHost(host: String): Boolean {
        val h = host.trim().trim('[', ']').trimEnd('.').lowercase(Locale.ROOT)
        if (h.isBlank()) return true
        val isIpLiteral = h.all { it.isDigit() || it == '.' } || ':' in h
        if (isIpLiteral) {
            val ip = runCatching { InetAddress.getByName(h) }.getOrNull() ?: return true
            return !(ip.isSiteLocalAddress || ip.isLoopbackAddress || ip.isLinkLocalAddress || isUniqueLocalV6(ip))
        }
        if ('.' !in h) return false // dotless names count as private
        return PRIVATE_DOMAIN_SUFFIXES.none { h == it || h.endsWith(".$it") }
    }

    private fun isUniqueLocalV6(ip: InetAddress): Boolean {
        val bytes = ip.address
        return bytes.size == 16 && (bytes[0].toInt() and 0xFE) == 0xFC
    }
}
