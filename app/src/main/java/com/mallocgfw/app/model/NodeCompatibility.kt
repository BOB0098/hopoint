package com.mallocgfw.app.model

import java.net.InetAddress
import java.util.Base64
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
    private val VISION_FLOWS = setOf("xtls-rprx-vision", "xtls-rprx-vision-udp443")

    /** Networks REALITY may sit on (Xray-core StreamConfig.Build: RAW, XHTTP, gRPC). */
    private val REALITY_NETWORKS = setOf("tcp", "xhttp", "grpc")
    private val KNOWN_SECURITY = setOf("none", "tls", "reality")

    /** uTLS fingerprints Xray accepts (the common ClientHelloID names, lower-cased). */
    private val UTLS_FINGERPRINTS = setOf(
        "chrome", "firefox", "safari", "ios", "android", "edge", "random", "randomized",
    )

    /** Shadowsocks 2022 methods and the key length (bytes) each password segment must decode to. */
    private val SS2022_KEY_LENGTHS = mapOf(
        "2022-blake3-aes-128-gcm" to 16,
        "2022-blake3-aes-256-gcm" to 32,
        "2022-blake3-chacha20-poly1305" to 32,
    )

    /** Shown for nodes saved by a build that ran a second core. */
    const val LEGACY_NODE_REASON = "该节点使用 NodePick 已移除的兼容内核，当前版本仅支持 Xray 原生协议"

    /** Xray has no AnyTLS outbound at all ("unknown config id: anytls"). */
    const val ANYTLS_REASON = "暂不支持 AnyTLS 协议（当前核心 Xray 不支持）"

    /** Xray's hysteria outbound is v2 only; a v1 config is refused ("version!= 2"). */
    const val HYSTERIA_V1_REASON = "暂不支持 Hysteria v1 协议（Xray 仅支持 Hysteria2）"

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
            // mihomo's "hysteria" type is v1 (v2 is the separate "hysteria2").
            val normalized = ProxyFormats.normalizedType(type)
            return when (normalized) {
                "anytls" -> ANYTLS_REASON
                "hysteria" -> HYSTERIA_V1_REASON
                null -> LEGACY_NODE_REASON
                else -> "暂不支持 ${ProxyFormats.protocolLabel(normalized)} 协议"
            }
        }
        // No outbound could be built: fall back to the node's own protocol
        // identity (stored protocol field / share-link scheme), so an AnyTLS
        // or Hysteria v1 node is still named instead of looking runnable.
        if (server.protocol.equals("ANYTLS", ignoreCase = true) ||
            server.rawUri.trim().startsWith("anytls://", ignoreCase = true)
        ) {
            return ANYTLS_REASON
        }
        val rawUri = server.rawUri.trim()
        if (rawUri.startsWith("hysteria://", ignoreCase = true) || rawUri.startsWith("hy://", ignoreCase = true)) {
            return HYSTERIA_V1_REASON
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
        // Mux is a top-level outbound field, not part of streamSettings. A stored
        // outbound that enables it is refused, matching ImportParser's full-config
        // rule (only mux.enabled=false is allowed there).
        if (outbound.optJSONObject("mux")?.optBoolean("enabled") == true) {
            return "该节点启用了 Mux 多路复用，Xray 客户端出站无法运行，请关闭 mux"
        }
        if (network in REMOVED_TRANSPORTS) {
            return if (network == "quic") "QUIC 传输已被 Xray 内核移除" else "HTTP/2 传输已被 Xray 内核移除，请改用 XHTTP"
        }
        val settings = outbound.optJSONObject("settings") ?: JSONObject()
        val endpoint = firstEndpoint(settings)
        val user = endpoint?.optJSONArray("users")?.optJSONObject(0) ?: endpoint ?: settings
        if (security == "xtls") return "旧版 XTLS 已被 Xray 内核移除"
        // No Xray outbound builder exists for AnyTLS: a stored outbound that
        // names it is refused at load time ("unknown config id: anytls").
        if (protocol == "anytls") return ANYTLS_REASON
        combinationReasonFor(outbound)?.let { return it }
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
                // Xray's hysteria outbound is v2 only: an explicit version other
                // than 2 (in settings or hysteriaSettings) is a v1 config, which
                // the core refuses at load time ("version!= 2"). Hopoint's own
                // builder always writes 2; no version at all is left alone.
                val settingsVersion = if (settings.has("version")) settings.optInt("version") else null
                val streamVersion = stream?.optJSONObject("hysteriaSettings")
                    ?.let { if (it.has("version")) it.optInt("version") else null }
                if ((settingsVersion != null && settingsVersion != 2) ||
                    (streamVersion != null && streamVersion != 2)
                ) {
                    return HYSTERIA_V1_REASON
                }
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
                // A-F4: 2022 methods take a base64 key of a fixed length as the
                // password; anything else is refused by the core at load time.
                SS2022_KEY_LENGTHS[method]?.let { keyLength ->
                    val password = user.optString("password").ifBlank { settings.optString("password") }
                    if (!isValidSs2022Password(password, keyLength)) {
                        return "Shadowsocks 2022 密码不是合法的 $keyLength 字节密钥（需为 Base64 编码）"
                    }
                }
            }
            "wireguard" -> {
                // A-F5: WireGuard keys are 32-byte base64; a malformed key is
                // refused by the core when the outbound is created.
                if (!isBase64Key32(settings.optString("secretKey"))) {
                    return "WireGuard 私钥格式不正确（需为 32 字节 Base64 密钥）"
                }
                val peers = settings.optJSONArray("peers")
                if (peers != null) {
                    for (index in 0 until peers.length()) {
                        val publicKey = peers.optJSONObject(index)?.optString("publicKey").orEmpty()
                        if (publicKey.isNotBlank() && !isBase64Key32(publicKey)) {
                            return "WireGuard 对端公钥格式不正确（需为 32 字节 Base64 密钥）"
                        }
                    }
                }
            }
        }
        return null
    }

    /**
     * Combination rules that span fields (security × network × flow × key
     * material). Shared by [reasonFor] and the manual-draft gate in
     * ManualNodeFactory.validateDraft — one implementation for both entry
     * points. Only the combination/format rules live here; single-field rules
     * stay in [reasonFor].
     */
    internal fun combinationReasonFor(outbound: JSONObject): String? {
        val protocol = outbound.optString("protocol").lowercase(Locale.ROOT)
        val stream = outbound.optJSONObject("streamSettings")
        val network = normalizeNetwork(stream?.optString("network").orEmpty())
        val security = stream?.optString("security").orEmpty().lowercase(Locale.ROOT)
        // A-F3: an unknown security value is refused by the core at load time
        // ("Unknown security"); xtls keeps its own message in reasonFor.
        if (security.isNotBlank() && security !in KNOWN_SECURITY) {
            return "不支持的传输安全类型 security=$security"
        }
        // R15: Hysteria / MASQUE transports only exist over TLS.
        if (network in setOf("hysteria", "masque") && security != "tls") {
            return "Hysteria / MASQUE 传输必须搭配 TLS 安全层"
        }
        if (security == "reality") {
            // Baseline §5.3 ③: in the stored path REALITY belongs to VLESS only.
            if (protocol != "vless") return "REALITY 只能用于 VLESS 协议节点"
            // R14: the core refuses REALITY on any other transport outright
            // ("REALITY only supports RAW, XHTTP and gRPC for now").
            if (network !in REALITY_NETWORKS) {
                return "REALITY 只能搭配 TCP / XHTTP / gRPC 传输"
            }
            realitySettingsReason(stream?.optJSONObject("realitySettings"))?.let { return it }
        }
        if (protocol == "vless") {
            val settings = outbound.optJSONObject("settings") ?: JSONObject()
            val endpoint = firstEndpoint(settings)
            val user = endpoint?.optJSONArray("users")?.optJSONObject(0) ?: endpoint ?: settings
            val encryption = user.optString("encryption").trim().ifBlank { "none" }
            // R26: hopoint has no VLESS Encryption support — ManualNodeFactory
            // passes the value through as free text and nothing validates or
            // generates it — so a non-"none" value must not silently count as
            // "encryption enabled" and bypass the unencrypted/Vision gates.
            if (!encryption.equals("none", ignoreCase = true)) {
                return "暂不支持 VLESS Encryption（encryption=$encryption），请使用 encryption=none 的节点"
            }
            val flow = user.optString("flow").lowercase(Locale.ROOT)
            if (flow in VISION_FLOWS) {
                // R20: without VLESS Encryption, Vision only runs on raw TCP
                // with a direct TLS/REALITY layer ("XTLS only supports TLS
                // and REALITY directly for now").
                if (network != "tcp" || security !in setOf("tls", "reality")) {
                    return "Vision 流控（xtls-rprx-vision）只能搭配 TCP 传输 + TLS / REALITY 安全层"
                }
            }
        }
        return null
    }

    /** A-F2: REALITY parameters are format-checked, not just non-blank. */
    private fun realitySettingsReason(reality: JSONObject?): String? {
        val publicKey = reality?.optString("publicKey").orEmpty().trim()
        if (publicKey.isBlank() || decodeBase64Url(publicKey)?.size != 32) {
            return "REALITY 公钥格式不正确（需为 32 字节的 Base64 公钥）"
        }
        val shortId = reality?.optString("shortId").orEmpty().trim()
        if (shortId.isNotBlank() &&
            (shortId.length > 16 || shortId.length % 2 != 0 ||
                !shortId.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' })
        ) {
            return "REALITY shortId 格式不正确（需为不超过 16 字符的偶数长度十六进制字符串）"
        }
        val fingerprint = reality?.optString("fingerprint").orEmpty().trim().lowercase(Locale.ROOT)
        if (fingerprint.isNotBlank() && fingerprint !in UTLS_FINGERPRINTS) {
            return "REALITY fingerprint 不受支持（$fingerprint）"
        }
        return null
    }

    /** Stored JSON may still use the old splithttp name, or the new raw name for tcp. */
    private fun normalizeNetwork(network: String): String {
        return when (val value = network.trim().lowercase(Locale.ROOT)) {
            "splithttp" -> "xhttp"
            "raw" -> "tcp"
            else -> value
        }
    }

    /** Decodes base64url (padded or not), as used by REALITY public keys; null when undecodable. */
    private fun decodeBase64Url(value: String): ByteArray? {
        val cleaned = value.trim().filterNot { it.isWhitespace() }
        if (cleaned.isEmpty()) return null
        val padded = cleaned + "=".repeat((4 - cleaned.length % 4) % 4)
        return runCatching { Base64.getUrlDecoder().decode(padded) }.getOrNull()
    }

    /** Decodes base64 or base64url, padded or not; null when undecodable. */
    private fun decodeBase64(value: String): ByteArray? {
        val cleaned = value.trim().filterNot { it.isWhitespace() }
        if (cleaned.isEmpty()) return null
        val padded = cleaned + "=".repeat((4 - cleaned.length % 4) % 4)
        return runCatching { Base64.getUrlDecoder().decode(padded) }
            .recoverCatching { Base64.getDecoder().decode(padded) }
            .getOrNull()
    }

    private fun isBase64Key32(value: String): Boolean = decodeBase64(value)?.size == 32

    /**
     * SS2022 passwords are base64 keys. The multi-key (iPSK) form joins several
     * keys with ':' and Xray requires every segment to decode to the method's
     * key length, so every segment is checked.
     */
    private fun isValidSs2022Password(password: String, keyLength: Int): Boolean {
        if (password.isBlank()) return false
        return password.split(":").all { segment -> decodeBase64(segment)?.size == keyLength }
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
