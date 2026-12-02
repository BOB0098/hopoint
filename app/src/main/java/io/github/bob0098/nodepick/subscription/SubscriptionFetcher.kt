package io.github.bob0098.nodepick.subscription

import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * 订阅拉取（MVP 功能表 M2）：内置优选分组源 + 用户 uri/b64 订阅。
 * 要求：自动更新；更新后可自动测速（M8）；导入途径含粘贴、扫码（含图片识别）、深链接。
 * 骨架：先跑通“拉取一条内置优选分组”这一条通路。
 */
class SubscriptionFetcher(
    private val client: OkHttpClient = OkHttpClient()
) {
    fun fetchRaw(url: String): String {
        val request = Request.Builder().url(url).header("User-Agent", "NodePick/0.1").build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "订阅拉取失败：HTTP ${response.code}" }
            return response.body?.string().orEmpty()
        }
    }

    // TODO(M2): parseUris / parseBase64 把订阅文本解析为 List<ProxyNode>（Hysteria2 标注不支持）
}
