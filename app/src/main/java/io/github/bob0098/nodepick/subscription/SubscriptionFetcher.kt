package io.github.bob0098.nodepick.subscription

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 订阅拉取（MVP 功能表 M2）：内置优选分组源 + 用户 uri/b64 订阅。
 * 要求：自动更新；更新后可自动测速（M8）；导入途径含粘贴、扫码（含图片识别）、深链接。
 */
class SubscriptionFetcher(
    private val client: OkHttpClient = defaultClient()
) {

    /** 严格版：失败即抛异常。适合用户手动点击"更新"时给出明确错误。 */
    fun fetchRaw(url: String): String {
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "订阅拉取失败：HTTP ${response.code}" }
            return response.body?.string().orEmpty()
        }
    }

    /**
     * 宽松版：任何失败返回 null。
     *
     * 批量同步十几个源时必须用这个：一个源挂了不能让整轮同步失败，
     * 否则用户会看到"同步失败"，而实际上另外九个源都成功了。
     */
    suspend fun fetchOrNull(url: String): String? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                response.body?.string()
            }
        } catch (e: Exception) {
            null
        }
    }

    companion object {
        private const val USER_AGENT = "NodePick/0.1"

        /** 订阅源多是静态文件，超时给短一点，避免批量同步时被一两个坏源拖死。 */
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}
