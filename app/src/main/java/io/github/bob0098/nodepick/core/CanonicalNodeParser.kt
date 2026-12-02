package io.github.bob0098.nodepick.core

import java.io.ByteArrayOutputStream

/**
 * 节点在「节点池口径」下的规范化表示。
 *
 * 与 [ParsedNode] 的分工必须分清，两者不能互相替代：
 * - [ParsedNode] 面向 **Xray 配置生成**，关心的是"怎么连"；
 * - [CanonicalNode] 面向 **指纹与池子对账**，关心的是"池子认为这是哪个节点"。
 *
 * 之所以不复用一个模型：指纹必须逐位复刻节点池的字段口径（例如 vmess 的 `aid`
 * 写成字符串 "0" 时要参与计算、写成数字 0 时要跳过），而 Xray 配置只关心最终的
 * 整数 alterId。把两套语义塞进一个类，迟早会有一边被改坏。
 */
data class CanonicalNode(
    /** 原始分享链接，入库时作为 rawUri 保存（含凭据，仅本机）。 */
    val uri: String,
    val name: String,
    /** vmess / vless / ss / trojan / socks5 */
    val type: String,
    val server: String,
    val port: Int,
    /** 参与指纹计算的字段，键名与节点池 FP_KEYS 一致。 */
    val fields: Map<String, Any?>
) {
    val fingerprint: String by lazy { NodeFingerprint.compute(fields) }
}

/**
 * 按节点池 `nodes_parse.py` 的口径解析分享链接。
 *
 * 只做「能得到稳定指纹」这件事，因此：
 * - 不支持任何需要 YAML/JSON 结构的协议源（Clash / sing-box），那属于上层导入策略；
 * - 解析失败的链接返回 null，由调用方计入「丢弃原因」，绝不静默吞掉；
 * - 与参考实现保持一致的宽松处理：host 小写、去括号、network 归一到白名单。
 */
object CanonicalNodeParser {

    private val NET_OK = setOf(
        "tcp", "raw", "ws", "websocket", "grpc", "h2", "http",
        "httpupgrade", "xhttp", "kcp", "quic", "none"
    )
    private val NET_PREFIXES = listOf(
        "httpupgrade", "websocket", "grpc", "xhttp", "http", "quic", "kcp", "raw", "ws", "tcp"
    )

    fun parse(uri: String?): CanonicalNode? {
        val line = uri?.trim().orEmpty()
        val sep = line.indexOf("://")
        if (sep <= 0) return null
        val scheme = line.substring(0, sep).lowercase()
        val name = fragmentOf(line)
        val body = line.substring(0, line.indexOf('#').takeIf { it >= 0 } ?: line.length)

        return try {
            when (scheme) {
                "vmess" -> parseVmess(body, name, line)
                "ss" -> parseShadowsocks(body, name, line)
                "vless", "trojan", "socks5", "socks" ->
                    parseUrlStyle(normalizeScheme(scheme), body, name, line)

                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }

    // —— vmess://base64(json) ——

    private fun parseVmess(body: String, name: String, uri: String): CanonicalNode? {
        val json = Base64Codec.decode(body.removePrefix("vmess://")) ?: return null
        val server = normHost(scalar(json, "add")?.text) ?: return null
        val port = portNumber(scalar(json, "port")?.text) ?: return null
        val id = scalar(json, "id")?.text ?: return null

        val host = scalar(json, "host")?.text ?: ""
        val fields = mutableMapOf<String, Any?>(
            "type" to "vmess",
            "server" to server,
            "port" to port,
            "cred" to id,
            "alter_id" to alterIdValue(json),
            "cipher" to (scalar(json, "scy")?.text ?: "auto"),
            "network" to normNet(scalar(json, "net")?.text ?: "tcp"),
            "tls" to (scalar(json, "tls")?.text ?: ""),
            "sni" to (scalar(json, "sni")?.text ?: host),
            "host" to host,
            "path" to (scalar(json, "path")?.text ?: ""),
            "alpn" to (scalar(json, "alpn")?.text ?: "")
        )
        return CanonicalNode(uri, name.ifEmpty { scalar(json, "ps")?.text ?: "" }, "vmess", server, port, fields)
    }

    /**
     * 复刻 Python 的 `j.get("aid") or 0`。
     *
     * 关键差异（会导致指纹全错，别改）：
     * - `"aid": "0"`（字符串）→ 保留字符串 "0"，**参与**指纹
     * - `"aid": 0`（数字）→ 归为整数 0 → **不参与**指纹
     */
    private fun alterIdValue(json: String): Any {
        val raw = scalar(json, "aid") ?: return 0
        if (raw.quoted) {
            if (raw.text.isEmpty()) return 0
            return raw.text
        }
        val n = raw.text.toIntOrNull() ?: return 0
        return if (n == 0) 0 else n
    }

    // —— ss:// 两种形态 ——

    private fun parseShadowsocks(body: String, name: String, uri: String): CanonicalNode? {
        val rest = body.removePrefix("ss://")
        val at = rest.lastIndexOf('@')
        val method: String
        val password: String
        val host: String
        val port: Int

        if (at > 0) {
            // SIP002：ss://base64(method:password)@host:port
            val userInfo = rest.substring(0, at)
            val hostPort = rest.substring(at + 1)
            val decoded = Base64Codec.decode(userInfo) ?: percentDecode(userInfo, plusAsSpace = false)
            val colon = decoded.indexOf(':')
            if (colon <= 0) return null
            method = decoded.substring(0, colon)
            password = decoded.substring(colon + 1)

            val hp = splitHostPort(hostPort.substringBefore('?')) ?: return null
            host = hp.first
            port = hp.second
        } else {
            // 旧式：ss://base64(method:password@host:port)
            val decoded = Base64Codec.decode(rest.substringBefore('?')) ?: return null
            val innerAt = decoded.lastIndexOf('@')
            if (innerAt <= 0) return null
            val cred = decoded.substring(0, innerAt)
            val colon = cred.indexOf(':')
            if (colon <= 0) return null
            method = cred.substring(0, colon)
            password = cred.substring(colon + 1)
            val hp = splitHostPort(decoded.substring(innerAt + 1).substringBefore('#')) ?: return null
            host = hp.first
            port = hp.second
        }

        val fields = mapOf<String, Any?>(
            "type" to "ss",
            "server" to host,
            "port" to port,
            "cred" to password,
            "method" to method,
            // ss 没有传输层参数，但参考实现在归一化阶段会给**所有**节点补 network=tcp。
            // 漏掉这一项，全部 ss 节点的指纹都会对不上池子（症状是"ss 一个都匹配不到"）。
            "network" to normNet(null)
        )
        return CanonicalNode(uri, name, "ss", host, port, fields)
    }

    // —— vless / trojan / socks5 ——

    private fun parseUrlStyle(type: String, body: String, name: String, uri: String): CanonicalNode? {
        val authorityAndQuery = body.substringAfter("://", "")
        val queryIndex = authorityAndQuery.indexOf('?')
        val authority = if (queryIndex >= 0) authorityAndQuery.substring(0, queryIndex) else authorityAndQuery
        val rawQuery = if (queryIndex >= 0) authorityAndQuery.substring(queryIndex + 1) else ""

        val at = authority.lastIndexOf('@')
        val userInfo = if (at >= 0) authority.substring(0, at) else ""
        val hostPort = if (at >= 0) authority.substring(at + 1) else authority
        val hp = splitHostPort(hostPort) ?: return null
        val host = hp.first
        val port = hp.second

        val query = parseQuery(rawQuery)
        var cred = percentDecode(userInfo, plusAsSpace = false)

        // trojan 的 URL 里密码在 userinfo，可能带多余冒号，参考实现会截断
        if (type == "trojan" && cred.contains(':')) {
            cred = cred.substringBefore(':')
        }

        val network = normNet(query["type"] ?: "tcp")
        val fields = mutableMapOf<String, Any?>(
            "type" to type,
            "server" to host,
            "port" to port,
            "cred" to cred,
            "network" to network,
            "security" to (query["security"] ?: "")
        )
        // 字段集合与参考实现一致：vless / trojan / socks5 共用同一套键
        fields["sni"] = query["sni"] ?: query["peer"] ?: ""
        fields["path"] = query["path"] ?: ""
        fields["host"] = query["host"] ?: ""
        fields["flow"] = query["flow"] ?: ""
        fields["obfs"] = query["obfs"] ?: ""
        fields["obfs_password"] = query["obfs-password"] ?: ""
        fields["public_key"] = query["pbk"] ?: ""
        fields["short_id"] = query["sid"] ?: ""
        fields["fingerprint"] = query["fp"] ?: ""
        fields["alpn"] = query["alpn"] ?: ""
        fields["congestion"] = query["congestion_control"] ?: ""

        return CanonicalNode(uri, name, type, host, port, fields)
    }

    // —— 工具（均与参考实现逐条对齐）——

    fun normHost(value: String?): String? {
        var h = (value ?: "").trim().lowercase()
        if (h.startsWith("[") && h.endsWith("]") && h.length > 2) h = h.substring(1, h.length - 1)
        return h.ifEmpty { null }
    }

    /** 归一化传输层名称，污染值取第一个能匹配的前缀。 */
    fun normNet(value: String?): String {
        val v = (value ?: "").trim().lowercase()
        if (v in NET_OK) {
            if (v == "none") return "tcp"
            return if (v == "websocket") "ws" else v
        }
        for (prefix in NET_PREFIXES) {
            if (v.startsWith(prefix)) {
                return if (prefix == "websocket" || prefix == "ws") "ws" else prefix
            }
        }
        return "tcp"
    }

    private fun portNumber(value: String?): Int? {
        val text = value?.trim() ?: return null
        if (!text.matches(Regex("[0-9]+"))) return null
        return text.toIntOrNull()
    }

    private fun normalizeScheme(scheme: String): String = when (scheme) {
        "socks" -> "socks5"
        else -> scheme
    }

    /** 拆 host:port，支持 [IPv6]:port。 */
    private fun splitHostPort(value: String): Pair<String, Int>? {
        val text = value.trim()
        if (text.isEmpty()) return null
        if (text.startsWith("[")) {
            val close = text.indexOf(']')
            if (close <= 0) return null
            val host = normHost(text.substring(0, close + 1)) ?: return null
            val port = portNumber(text.substring(close + 1).removePrefix(":")) ?: return null
            return host to port
        }
        val colon = text.lastIndexOf(':')
        if (colon <= 0) return null
        val host = normHost(text.substring(0, colon)) ?: return null
        val port = portNumber(text.substring(colon + 1)) ?: return null
        return host to port
    }

    /**
     * 查询参数解析。
     *
     * 两处必须与 Python `urllib.parse.parse_qs` 对齐：
     * 1. `+` 视为空格；
     * 2. **空值不保留**（`security=` 等价于没有该参数）。
     *    这一条如果不做，`type=` 会被当成空网络类型而不是回退到 tcp，指纹直接错。
     */
    private fun parseQuery(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        for (pair in raw.split('&')) {
            if (pair.isEmpty()) continue
            val i = pair.indexOf('=')
            val key = percentDecode(if (i >= 0) pair.substring(0, i) else pair, plusAsSpace = true)
            if (key.isEmpty()) continue
            val value = if (i >= 0) percentDecode(pair.substring(i + 1), plusAsSpace = true) else ""
            if (value.isEmpty()) continue
            out.putIfAbsent(key, value)
        }
        return out
    }

    private fun fragmentOf(uri: String): String {
        val index = uri.indexOf('#')
        if (index < 0 || index == uri.lastIndex) return ""
        return percentDecode(uri.substring(index + 1), plusAsSpace = false).take(60)
    }

    /** 百分号解码：不依赖 java.net.URLDecoder（它会把 `+` 无条件当空格，密码里出现 + 就解错）。 */
    fun percentDecode(input: String, plusAsSpace: Boolean): String {
        if (input.indexOf('%') < 0 && (!plusAsSpace || input.indexOf('+') < 0)) return input
        val out = ByteArrayOutputStream(input.length)
        var i = 0
        var plainStart = 0
        while (i < input.length) {
            val c = input[i]
            if (c == '%' && i + 2 < input.length) {
                val hi = hexValue(input[i + 1])
                val lo = hexValue(input[i + 2])
                if (hi >= 0 && lo >= 0) {
                    if (i > plainStart) out.write(input.substring(plainStart, i).toByteArray(Charsets.UTF_8))
                    out.write((hi shl 4) or lo)
                    i += 3
                    plainStart = i
                    continue
                }
            }
            if (c == '+' && plusAsSpace) {
                if (i > plainStart) out.write(input.substring(plainStart, i).toByteArray(Charsets.UTF_8))
                out.write(' '.code)
                i++
                plainStart = i
                continue
            }
            i++
        }
        if (plainStart < input.length) out.write(input.substring(plainStart).toByteArray(Charsets.UTF_8))
        return String(out.toByteArray(), Charsets.UTF_8)
    }

    private fun hexValue(c: Char): Int = when (c) {
        in '0'..'9' -> c - '0'
        in 'a'..'f' -> c - 'a' + 10
        in 'A'..'F' -> c - 'A' + 10
        else -> -1
    }

    // —— vmess 的扁平 JSON 取值 ——

    internal data class JsonScalar(val text: String, val quoted: Boolean)

    /**
     * 取 vmess JSON 里的一个标量，并保留「是否带引号」这个信息（指纹需要）。
     * 不用 org.json：它在 JVM 单测里是空实现，测不了；也不为一层扁平 JSON 引入解析库。
     */
    internal fun scalar(json: String, key: String): JsonScalar? {
        val quoted = Regex("\"${Regex.escape(key)}\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
            .find(json)?.groupValues?.get(1)
        if (quoted != null) return JsonScalar(unescape(quoted), true)

        val number = Regex("\"${Regex.escape(key)}\"\\s*:\\s*(-?\\d+)")
            .find(json)?.groupValues?.get(1)
        if (number != null) return JsonScalar(number, false)
        return null
    }

    private fun unescape(text: String): String {
        if (text.indexOf('\\') < 0) return text
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c != '\\' || i == text.length - 1) {
                out.append(c)
                i++
                continue
            }
            when (val n = text[i + 1]) {
                '"' -> { out.append('"'); i += 2 }
                '\\' -> { out.append('\\'); i += 2 }
                '/' -> { out.append('/'); i += 2 }
                'b' -> { out.append('\b'); i += 2 }
                'f' -> { out.append('\u000C'); i += 2 }
                'n' -> { out.append('\n'); i += 2 }
                'r' -> { out.append('\r'); i += 2 }
                't' -> { out.append('\t'); i += 2 }
                'u' -> {
                    if (i + 5 < text.length) {
                        val code = text.substring(i + 2, i + 6).toIntOrNull(16)
                        if (code != null) {
                            out.append(code.toChar())
                            i += 6
                        } else {
                            out.append(n)
                            i += 2
                        }
                    } else {
                        out.append(n)
                        i += 2
                    }
                }

                else -> { out.append(n); i += 2 }
            }
        }
        return out.toString()
    }
}
