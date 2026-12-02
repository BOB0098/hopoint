package io.github.bob0098.nodepick.core

import java.security.MessageDigest

/**
 * 节点指纹：与节点池 `BOB0098/nodes` 的 `nodes_parse.make_fp()` 逐位一致。
 *
 * 为什么需要它：
 * 节点池的海外检测结果（`data/nodecheck.json`）以指纹为键，不发布节点 URI。
 * 本地只有算出同一个指纹，才能把「本机这个节点」和「池子里那条检测记录」对上，
 * 从而在不下载任何凭据的前提下拿到第一层基础检测结论。
 *
 * 算法（复刻自参考实现）：
 * 1. 取 [KEYS] 里所有**非空**字段，按 `k=v` 拼装；
 * 2. 按字符串排序后以 `|` 连接；
 * 3. `sha256` 十六进制取前 32 位。
 *
 * 「非空」的判定必须与 Python 的 `if v in (None, "", 0, False)` 完全一致：
 * - 空串、整数 0、布尔 false 一律跳过；
 * - **字符串 "0" 不跳过**（这是 vmess `aid` 常见写法，漏掉会导致指纹全错）。
 */
object NodeFingerprint {

    /** 与参考实现的 FP_KEYS 保持同一集合；顺序无关（最终会排序）。 */
    private val KEYS = listOf(
        "type", "server", "port", "cred", "method", "cipher", "uuid",
        "network", "security", "tls", "sni", "alpn", "path", "host",
        "flow", "obfs", "obfs_password", "plugin", "plugin_opts",
        "alter_id", "public_key", "short_id", "fingerprint", "congestion",
        "insecure"
    )

    fun compute(fields: Map<String, Any?>): String {
        val parts = ArrayList<String>(KEYS.size)
        for (key in KEYS) {
            val value = fields[key] ?: continue
            val text = when (value) {
                is Boolean -> if (value) "True" else "False"
                is Int -> value.toString()
                is Long -> value.toString()
                is String -> value
                else -> value.toString()
            }
            // 与 Python 的 (None, "", 0, False) 判定对齐
            if (text.isEmpty()) continue
            if (value is Int && value == 0) continue
            if (value is Boolean && !value) continue
            parts.add("$key=$text")
        }
        parts.sort()
        return sha256Hex(parts.joinToString("|")).take(32)
    }

    fun sha256Hex(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(text.toByteArray(Charsets.UTF_8)).toHex()
    }

    private fun ByteArray.toHex(): String {
        val out = StringBuilder(size * 2)
        for (b in this) {
            val v = b.toInt() and 0xFF
            out.append(HEX[v ushr 4]).append(HEX[v and 0x0F])
        }
        return out.toString()
    }

    private const val HEX = "0123456789abcdef"
}
