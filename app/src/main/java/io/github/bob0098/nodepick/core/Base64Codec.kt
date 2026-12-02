package io.github.bob0098.nodepick.core

/**
 * 极简 Base64 解码器（纯 Kotlin，无 Android 依赖，可单元测试）。
 *
 * 为什么不用 android.util.Base64：它在 JVM 单元测试里是空实现，测不了；
 * java.util.Base64 需要 API 26，而本项目 minSdk 是 24。
 *
 * 同时兼容标准字母表与 URL-safe 字母表（vmess / ss 链接两种都出现过）。
 */
object Base64Codec {

    private const val ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    fun decode(input: String): String? {
        val normalized = input.trim()
            .replace('-', '+')
            .replace('_', '/')
            .filter { it != '=' && !it.isWhitespace() }
        if (normalized.isEmpty()) return null

        val out = ByteArray(normalized.length * 3 / 4)
        var outIndex = 0
        var buffer = 0
        var bits = 0

        for (c in normalized) {
            val value = ALPHABET.indexOf(c)
            if (value < 0) return null // 非法字符，宁可失败也不产出乱码
            buffer = (buffer shl 6) or value
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out[outIndex++] = ((buffer shr bits) and 0xFF).toByte()
            }
        }
        return String(out, 0, outIndex, Charsets.UTF_8)
    }
}
