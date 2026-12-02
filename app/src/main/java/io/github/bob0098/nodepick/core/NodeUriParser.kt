package io.github.bob0098.nodepick.core

import java.net.URI
import java.net.URLDecoder

/**
 * 解析后的节点参数（协议无关的中间模型）。
 *
 * 两段式设计的第一段：URI → 本模型 → Xray JSON。
 * 分开的好处是每个协议可以单独单测，JSON 拼装也能单独单测（任务书 §9 可测试性要求）。
 */
data class ParsedNode(
    val protocol: String,
    val address: String,
    val port: Int,
    // vmess / vless
    val uuid: String? = null,
    val alterId: Int = 0,
    /** vmess 加密方式（auto / aes-128-gcm / none）。 */
    val security: String? = null,
    /** vless flow，如 xtls-rprx-vision。 */
    val flow: String? = null,
    // ss / trojan / socks
    val method: String? = null,
    val password: String? = null,
    val username: String? = null,
    // 传输层
    val network: String = "tcp",
    val tls: Boolean = false,
    val reality: Boolean = false,
    val sni: String? = null,
    val alpn: List<String> = emptyList(),
    val fingerprint: String? = null,
    val publicKey: String? = null,
    val shortId: String? = null,
    val wsPath: String? = null,
    val wsHost: String? = null,
    val grpcService: String? = null,
    val allowInsecure: Boolean = false,
    val remark: String? = null
)

/**
 * 节点 URI 解析器。
 *
 * 支持 vmess / vless / ss / trojan / socks5（MVP 11 项里 M9 要求的五种）。
 * Hysteria2 不在 MVP 范围，解析时明确返回 null，由上层标注"暂不支持"，不静默丢弃。
 */
object NodeUriParser {

    private val SUPPORTED = setOf("vmess", "vless", "ss", "trojan", "socks", "socks5")

    fun parse(uri: String?): ParsedNode? {
        val raw = uri?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val scheme = raw.substringBefore("://").lowercase()
        if (scheme !in SUPPORTED) return null
        return try {
            when (scheme) {
                "vmess" -> parseVmess(raw)
                "vless" -> parseVless(raw)
                "trojan" -> parseTrojan(raw)
                "ss" -> parseShadowsocks(raw)
                else -> parseSocks(raw)
            }
        } catch (e: Exception) {
            null
        }
    }

    /** 协议是否在支持范围内（Hysteria2 等返回 false，供上层提示）。 */
    fun isSupported(uri: String?): Boolean =
        uri?.substringBefore("://")?.lowercase()?.let { it in SUPPORTED } == true

    // —— vmess://base64(json) ——

    private fun parseVmess(uri: String): ParsedNode? {
        val body = uri.removePrefix("vmess://").substringBefore('#')
        val json = Base64Codec.decode(body) ?: return null

        val address = extract(json, "add") ?: return null
        val port = extract(json, "port")?.toIntOrNull() ?: return null
        val uuid = extract(json, "id") ?: return null
        val network = extract(json, "net") ?: "tcp"
        val tls = extract(json, "tls")?.equals("tls", ignoreCase = true) == true

        return ParsedNode(
            protocol = "vmess",
            address = address,
            port = port,
            uuid = uuid,
            alterId = extract(json, "aid")?.toIntOrNull() ?: 0,
            security = extract(json, "scy") ?: "auto",
            network = network,
            tls = tls,
            sni = extract(json, "sni") ?: extract(json, "host"),
            alpn = splitList(extract(json, "alpn")),
            fingerprint = extract(json, "fp"),
            wsPath = extract(json, "path"),
            wsHost = extract(json, "host"),
            grpcService = extract(json, "path"),
            remark = extract(json, "ps") ?: fragmentOf(uri)
        )
    }

    // —— vless://uuid@host:port?params#remark ——

    private fun parseVless(uri: String): ParsedNode? {
        val parsed = URI(uri)
        val address = parsed.host ?: return null
        val port = parsed.port.takeIf { it > 0 } ?: return null
        val uuid = decode(parsed.userInfo) ?: return null
        val query = parseQuery(parsed.rawQuery)

        val security = query["security"]?.lowercase()
        val isReality = security == "reality"

        return ParsedNode(
            protocol = "vless",
            address = address,
            port = port,
            uuid = uuid,
            security = "none",
            flow = query["flow"],
            network = query["type"] ?: "tcp",
            tls = security == "tls" || security == "xtls" || isReality,
            reality = isReality,
            sni = query["sni"] ?: query["peer"] ?: query["host"],
            alpn = splitList(query["alpn"]),
            fingerprint = query["fp"],
            publicKey = query["pbk"],
            shortId = query["sid"],
            wsPath = query["path"],
            wsHost = query["host"],
            grpcService = query["serviceName"],
            allowInsecure = query["allowInsecure"] == "1" || query["insecure"] == "1",
            remark = fragmentOf(uri)
        )
    }

    // —— trojan://password@host:port?params#remark ——

    private fun parseTrojan(uri: String): ParsedNode? {
        val parsed = URI(uri)
        val address = parsed.host ?: return null
        val port = parsed.port.takeIf { it > 0 } ?: return null
        val password = decode(parsed.userInfo) ?: return null
        val query = parseQuery(parsed.rawQuery)
        val security = query["security"]?.lowercase()

        return ParsedNode(
            protocol = "trojan",
            address = address,
            port = port,
            password = password,
            network = query["type"] ?: "tcp",
            tls = security != "none", // trojan 默认走 TLS
            sni = query["sni"] ?: query["peer"] ?: query["host"],
            alpn = splitList(query["alpn"]),
            fingerprint = query["fp"],
            wsPath = query["path"],
            wsHost = query["host"],
            grpcService = query["serviceName"],
            allowInsecure = query["allowInsecure"] == "1",
            remark = fragmentOf(uri)
        )
    }

    // —— ss:// 两种形态 ——

    private fun parseShadowsocks(uri: String): ParsedNode? {
        val parsed = URI(uri)
        val fragment = fragmentOf(uri)

        // 形态 A：ss://base64(method:password)@host:port#remark
        if (parsed.host != null && parsed.port > 0) {
            val userInfo = parsed.userInfo ?: return null
            val credential = Base64Codec.decode(userInfo) ?: decode(userInfo)
            val (method, password) = splitCredential(credential) ?: return null
            return ParsedNode(
                protocol = "ss",
                address = parsed.host,
                port = parsed.port,
                method = method,
                password = password,
                remark = fragment
            )
        }

        // 形态 B：ss://base64(method:password@host:port)#remark
        val body = uri.removePrefix("ss://").substringBefore('#').substringBefore('?')
        val decoded = Base64Codec.decode(body) ?: return null
        val at = decoded.lastIndexOf('@')
        if (at <= 0) return null
        val credential = decoded.substring(0, at)
        val hostPort = decoded.substring(at + 1)
        val colon = hostPort.lastIndexOf(':')
        if (colon <= 0) return null
        val address = hostPort.substring(0, colon)
        val port = hostPort.substring(colon + 1).toIntOrNull() ?: return null
        val (method, password) = splitCredential(credential) ?: return null

        return ParsedNode(
            protocol = "ss",
            address = address,
            port = port,
            method = method,
            password = password,
            remark = fragment
        )
    }

    // —— socks5://user:pass@host:port#remark ——

    private fun parseSocks(uri: String): ParsedNode? {
        val parsed = URI(uri)
        val address = parsed.host ?: return null
        val port = parsed.port.takeIf { it > 0 } ?: return null
        val userInfo = parsed.userInfo
        val username = userInfo?.substringBefore(':')?.let(::decode)?.takeIf { it.isNotBlank() }
        val password = userInfo?.substringAfter(':', "")?.let(::decode)?.takeIf { it.isNotBlank() }

        return ParsedNode(
            protocol = "socks",
            address = address,
            port = port,
            username = username,
            password = password,
            remark = fragmentOf(uri)
        )
    }

    // —— 工具 ——

    private fun splitCredential(value: String?): Pair<String, String>? {
        if (value == null) return null
        val i = value.indexOf(':')
        if (i <= 0) return null
        return value.substring(0, i) to value.substring(i + 1)
    }

    private fun decode(value: String?): String? {
        if (value == null) return null
        return try {
            URLDecoder.decode(value, "UTF-8")
        } catch (e: Exception) {
            value
        }
    }

    private fun parseQuery(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split('&').mapNotNull { pair ->
            val i = pair.indexOf('=')
            if (i <= 0) {
                null
            } else {
                val key = decode(pair.substring(0, i)) ?: return@mapNotNull null
                key to (decode(pair.substring(i + 1)) ?: "")
            }
        }.toMap()
    }

    private fun splitList(value: String?): List<String> =
        value?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()

    private fun fragmentOf(uri: String): String? {
        val index = uri.indexOf('#')
        if (index < 0 || index == uri.lastIndex) return null
        return decode(uri.substring(index + 1))?.takeIf { it.isNotBlank() }
    }

    /**
     * 从扁平的 vmess JSON 里取值。
     * vmess 链接的 json 结构固定且扁平（字段都是字符串或数字），正则足够可靠，
     * 且避免把 org.json 引入主干（它在 JVM 单测里是空实现）。
     */
    private fun extract(json: String, key: String): String? {
        Regex("\"$key\"\\s*:\\s*\"([^\"]*)\"").find(json)?.let { return it.groupValues[1] }
        Regex("\"$key\"\\s*:\\s*(-?\\d+)").find(json)?.let { return it.groupValues[1] }
        return null
    }
}
