package io.github.bob0098.nodepick.core

import io.github.bob0098.nodepick.data.ProxyNode

/**
 * 两段式转换的第二段：ParsedNode → Xray JSON。
 *
 * 产出两种配置：
 * - [toXrayJson]：带 TUN inbound 的完整配置，用于 VPN 连接（M1）
 * - [toSpeedtestJson]：只有 outbounds 的精简配置，用于单节点真实延迟测试（M3）
 *
 * **为什么测速配置不含 inbounds**：`Libv2ray.measureOutboundDelay` 只需要 outbound 定义，
 * 不需要监听端口、不需要 TUN，也就不需要 VPN 权限。这样测速可以在未授权 VPN 时进行。
 */
object ConfigConverter {

    data class Options(
        val socksPort: Int = 10808,
        val tunName: String = "nodepick0",
        val mtu: Int = 1500,
        /**
         * 物理网卡名（wlan0 / rmnet0 …）。
         * **Android 上必须指定**，否则 Xray 自己的出站会绕回 TUN 形成死循环。
         * 为空时退回 "auto"（不推荐，仅在没有 ConnectivityManager 的场景兜底）。
         */
        val interfaceName: String? = null,
        val logLevel: String = "warning"
    )

    /** 完整连接配置（含 TUN inbound）。 */
    fun toXrayJson(node: ProxyNode, options: Options = Options()): String {
        val parsed = parseOrFallback(node) ?: error("无法解析节点配置：${node.name}")
        val inbounds = buildList {
            add(socksInbound(options.socksPort))
            add(tunInbound(options))
        }
        return rootConfig(parsed, inbounds, includeRouting = true, options.logLevel)
    }

    /** 测速专用配置：只有 outbounds，可离线/无 VPN 权限执行。 */
    fun toSpeedtestJson(node: ProxyNode): String {
        val parsed = parseOrFallback(node) ?: error("无法解析节点配置：${node.name}")
        return rootConfig(parsed, emptyList(), includeRouting = false, "warning")
    }

    /** 供 UI 层判断节点能否转换（Hysteria2 等返回 false）。 */
    fun canConvert(uri: String?): Boolean {
        val parsed = NodeUriParser.parse(uri) ?: return false
        return parsed.address.isNotBlank() && parsed.port in 1..65535
    }

    // —— 内部 ——

    private fun parseOrFallback(node: ProxyNode): ParsedNode? {
        NodeUriParser.parse(node.rawUri)?.let { return it }
        // 兜底：没有可解析的 URI 时，用模型里的 address/port 构造一个最小节点。
        if (node.address.isBlank() || node.port !in 1..65535) return null
        return ParsedNode(
            protocol = node.protocol.lowercase(),
            address = node.address,
            port = node.port
        )
    }

    private fun rootConfig(
        node: ParsedNode,
        inbounds: List<String>,
        includeRouting: Boolean,
        logLevel: String
    ): String {
        val root = JsonObj()
        root.raw("log", JsonObj().str("loglevel", logLevel).toString())
        if (inbounds.isNotEmpty()) root.raw("inbounds", inbounds.joinToString(",", "[", "]"))
        root.raw(
            "outbounds",
            listOf(proxyOutbound(node), directOutbound(), blockOutbound())
                .joinToString(",", "[", "]")
        )
        if (includeRouting) {
            val routing = JsonObj()
                .str("domainStrategy", "AsIs")
                .raw(
                    "rules",
                    """[{"type":"field","ip":["geoip:private"],"outboundTag":"direct"}]"""
                )
            root.raw("routing", routing.toString())
        }
        return root.toString()
    }

    private fun socksInbound(port: Int): String =
        JsonObj()
            .str("tag", "socks")
            .str("listen", "127.0.0.1")
            .num("port", port)
            .str("protocol", "socks")
            .raw("settings", """{"auth":"noauth","udp":true}""")
            .toString()

    private fun tunInbound(options: Options): String {
        // 结构依据 Xray-core infra/conf/tun.go 的 TunConfig（字段名 mtu / autoOutboundsInterface）
        val settings = JsonObj()
            .str("name", options.tunName)
            .num("mtu", options.mtu)
            .str("autoOutboundsInterface", options.interfaceName ?: "auto")
        return JsonObj()
            .str("tag", "tun")
            .str("protocol", "tun")
            .raw("settings", settings.toString())
            .raw("sniffing", """{"enabled":true,"destOverride":["http","tls","quic"]}""")
            .toString()
    }

    private fun proxyOutbound(node: ParsedNode): String {
        val obj = JsonObj()
            .str("tag", "proxy")
            .str("protocol", node.protocol)
            .raw("settings", settingsFor(node))
        streamSettings(node)?.let { obj.raw("streamSettings", it) }
        obj.raw("mux", """{"enabled":false}""")
        return obj.toString()
    }

    private fun settingsFor(node: ParsedNode): String = when (node.protocol) {
        "vmess" -> {
            val user = JsonObj()
                .str("id", node.uuid.orEmpty())
                .num("alterId", node.alterId)
                .str("security", node.security ?: "auto")
                .num("level", 8)
            val server = JsonObj()
                .str("address", node.address)
                .num("port", node.port)
                .raw("users", "[$user]")
            """{"vnext":[$server]}"""
        }

        "vless" -> {
            val user = JsonObj()
                .str("id", node.uuid.orEmpty())
                .str("encryption", "none")
                .num("level", 8)
            node.flow?.takeIf { it.isNotBlank() }?.let { user.str("flow", it) }
            val server = JsonObj()
                .str("address", node.address)
                .num("port", node.port)
                .raw("users", "[$user]")
            """{"vnext":[$server]}"""
        }

        "trojan" -> {
            val server = JsonObj()
                .str("address", node.address)
                .num("port", node.port)
                .str("password", node.password.orEmpty())
                .num("level", 8)
            """{"servers":[$server]}"""
        }

        "ss" -> {
            val server = JsonObj()
                .str("address", node.address)
                .num("port", node.port)
                .str("method", node.method.orEmpty())
                .str("password", node.password.orEmpty())
                .num("level", 8)
            """{"servers":[$server]}"""
        }

        else -> {
            val server = JsonObj()
                .str("address", node.address)
                .num("port", node.port)
            if (!node.username.isNullOrBlank()) {
                server.raw(
                    "users",
                    "[${JsonObj().str("user", node.username.orEmpty())
                        .str("pass", node.password.orEmpty()).num("level", 8)}]"
                )
            }
            """{"servers":[$server]}"""
        }
    }

    private fun streamSettings(node: ParsedNode): String? {
        val network = node.network.lowercase()
        val hasTransport = network != "tcp"
        if (!hasTransport && !node.tls && !node.reality) return null

        val obj = JsonObj().str("network", network)

        if (node.reality) {
            val reality = JsonObj()
                .str("serverName", node.sni ?: node.address)
                .str("fingerprint", node.fingerprint ?: "chrome")
                .str("publicKey", node.publicKey.orEmpty())
                .str("shortId", node.shortId ?: "")
            obj.str("security", "reality").raw("realitySettings", reality.toString())
        } else if (node.tls) {
            val tls = JsonObj().str("serverName", node.sni ?: node.address)
            if (node.alpn.isNotEmpty()) {
                tls.raw("alpn", node.alpn.joinToString(",", "[", "]") { quote(it) })
            }
            node.fingerprint?.takeIf { it.isNotBlank() }?.let { tls.str("fingerprint", it) }
            if (node.allowInsecure) tls.bool("allowInsecure", true)
            obj.str("security", "tls").raw("tlsSettings", tls.toString())
        } else {
            obj.str("security", "none")
        }

        when (network) {
            "ws" -> {
                val ws = JsonObj().str("path", node.wsPath ?: "/")
                node.wsHost?.takeIf { it.isNotBlank() }?.let {
                    ws.raw("headers", JsonObj().str("Host", it).toString())
                }
                obj.raw("wsSettings", ws.toString())
            }

            "grpc" -> obj.raw(
                "grpcSettings",
                JsonObj().str("serviceName", node.grpcService ?: "").toString()
            )

            "h2", "http" -> obj.raw(
                "httpSettings",
                JsonObj()
                    .str("path", node.wsPath ?: "/")
                    .raw("host", "[${quote(node.wsHost ?: node.sni ?: "")}]")
                    .toString()
            )
        }
        return obj.toString()
    }

    private fun directOutbound(): String =
        JsonObj()
            .str("tag", "direct")
            .str("protocol", "freedom")
            .raw("settings", """{"domainStrategy":"UseIP"}""")
            .toString()

    private fun blockOutbound(): String =
        JsonObj()
            .str("tag", "block")
            .str("protocol", "blackhole")
            .raw("settings", """{"response":{"type":"http"}}""")
            .toString()
}

/**
 * 极简 JSON 对象构造器：只负责拼接与转义，不做解析。
 * 好处是零依赖、可单元测试，且字段顺序稳定（便于快照测试）。
 */
internal class JsonObj {
    private val parts = ArrayList<String>()

    fun str(key: String, value: String): JsonObj = apply {
        parts += "${quote(key)}:${quote(value)}"
    }

    fun num(key: String, value: Number): JsonObj = apply {
        parts += "${quote(key)}:$value"
    }

    fun bool(key: String, value: Boolean): JsonObj = apply {
        parts += "${quote(key)}:$value"
    }

    fun raw(key: String, value: String): JsonObj = apply {
        parts += "${quote(key)}:$value"
    }

    override fun toString(): String = parts.joinToString(",", "{", "}")
}

internal fun quote(value: String): String = buildString {
    append('"')
    for (c in value) {
        when (c) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (c < ' ') append("\\u%04x".format(c.code)) else append(c)
        }
    }
    append('"')
}
