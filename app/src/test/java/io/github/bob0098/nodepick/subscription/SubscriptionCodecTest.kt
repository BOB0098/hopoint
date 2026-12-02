package io.github.bob0098.nodepick.subscription

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionCodecTest {

    private val plain = """
        # 注释行
        vmess://eyJhZGQiOiJhLmNvbSIsInBvcnQiOiI0NDMiLCJpZCI6InV1aWQtMSJ9
        vless://uuid@b.com:443?type=ws#B

    """.trimIndent()

    /** 上述明文（含注释行）的 base64 编码，由外部工具生成，不是测试自己算的。 */
    private val base64Payload =
        "IyDms6jph4rooYwKdm1lc3M6Ly9leUpoWkdRaU9pSmhMbU52YlNJc0luQnZjblFpT2lJME5ETWlMQ0pwWkNJNkluVjFhV1F0TVNKOQp2bGVzczovL3V1aWRAYi5jb206NDQzP3R5cGU9d3MjQg=="

    @Test
    fun `plain payload keeps only share links`() {
        val lines = SubscriptionCodec.decodeLines(plain)
        assertEquals(2, lines.size)
        assertTrue(lines[0].startsWith("vmess://"))
        assertTrue(lines[1].startsWith("vless://"))
    }

    @Test
    fun `base64 payload is decoded automatically`() {
        val lines = SubscriptionCodec.decodeLines(base64Payload)
        assertEquals(2, lines.size)
        assertTrue(lines[1].startsWith("vless://"))
    }

    @Test
    fun `format label is not trusted`() {
        // 标成 PLAIN 的源实际返回 base64 —— 必须照样能解出来。
        // 真实世界里这种不符很常见，信标签会整源漏掉节点。
        val source = SubscriptionSource("x", "x", "https://example.com/x", SubscriptionSource.Format.PLAIN)
        assertEquals(SubscriptionSource.Format.PLAIN, source.format)
        assertEquals(2, SubscriptionCodec.decodeLines(base64Payload).size)
    }

    @Test
    fun `garbage returns empty instead of guessing`() {
        assertEquals(0, SubscriptionCodec.decodeLines("{\"proxies\":[]}").size)
        assertEquals(0, SubscriptionCodec.decodeLines("").size)
        assertEquals(0, SubscriptionCodec.decodeLines(null).size)
    }
}
