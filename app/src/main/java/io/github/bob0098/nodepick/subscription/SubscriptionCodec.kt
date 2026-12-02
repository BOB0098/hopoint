package io.github.bob0098.nodepick.subscription

import io.github.bob0098.nodepick.core.Base64Codec

/**
 * 订阅内容解码：把任意一份响应正文变成「一行一个分享链接」。
 *
 * 自动判别而不是信源的 format 标签，原因见 [SubscriptionSource.Format]：
 * 标注与实际不符是常态，信标签会整源漏掉。
 *
 * 判别顺序：
 * 1. 正文里已经出现 `://` → 当明文处理；
 * 2. 否则尝试 base64 解码，解出来含 `://` 才认账；
 * 3. 都不成立 → 返回空列表，由调用方记录为「无法识别」，绝不猜。
 */
object SubscriptionCodec {

    private val SCHEME = Regex("^[A-Za-z][A-Za-z0-9+.-]*://")

    fun decodeLines(payload: String?): List<String> {
        val text = payload?.trim().orEmpty()
        if (text.isEmpty()) return emptyList()

        if (text.contains("://")) return splitLines(text)

        val decoded = Base64Codec.decode(text)
        if (decoded != null && decoded.contains("://")) return splitLines(decoded)

        return emptyList()
    }

    /** 只保留真正像分享链接的行；跳过空行、注释、JSON/YAML 残留。 */
    private fun splitLines(text: String): List<String> =
        text.split('\n', '\r')
            .map { it.trim() }
            .filter { SCHEME.containsMatchIn(it) }
}
