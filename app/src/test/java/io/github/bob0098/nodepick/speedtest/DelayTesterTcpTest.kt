package io.github.bob0098.nodepick.speedtest

import io.github.bob0098.nodepick.data.ProxyNode
import io.github.bob0098.nodepick.domain.model.FailureType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ServerSocket

/**
 * TCP 预筛的集成测试：真的开一个本地端口去连，验证分类逻辑，
 * 而不是只测排序（排序是纯函数，证明不了"预筛真的在跑"）。
 *
 * 说明：代理测量阶段在 JVM 上不可用（native so 加载不了），
 * 因此这里只断言"TCP 通过后不会伪装成功"，不虚构代理延迟。
 */
class DelayTesterTcpTest {

    private fun node(host: String, port: Int) = ProxyNode(
        id = "n1",
        name = "local",
        protocol = "socks",
        address = host,
        port = port,
        rawUri = "socks5://$host:$port",
        groupId = "g"
    )

    @Test
    fun `open port passes tcp prefilter then fails honestly at proxy stage`() = runBlocking {
        val server = ServerSocket(0)
        try {
            val result = DelayTester(tcpTimeoutMs = 800).testOne(node("127.0.0.1", server.localPort))

            assertNotNull("TCP 应连通并记录耗时", result.tcpConnectMs)
            assertTrue("TCP 耗时非负", result.tcpConnectMs!! >= 0)
            // 关键断言：TCP 通 ≠ 节点可用。代理阶段失败就必须如实失败。
            assertNotEquals(DelayStatus.SUCCESS, result.status)
            assertNull(result.proxyLatencyMs)
            assertNotNull("失败必须有原因", result.failure)
        } finally {
            server.close()
        }
    }

    @Test
    fun `closed port is classified as connection refused`() = runBlocking {
        val port = freePort()
        val result = DelayTester(tcpTimeoutMs = 500).testOne(node("127.0.0.1", port))

        assertEquals(DelayStatus.FAILED, result.status)
        assertEquals(FailureType.CONNECTION_REFUSED, result.failure)
        assertNull(result.tcpConnectMs)
    }

    @Test
    fun `unresolvable host is classified as dns failure`() = runBlocking {
        val result = DelayTester(tcpTimeoutMs = 500)
            .testOne(node("this-host-does-not-exist.invalid", 443))

        assertEquals(DelayStatus.FAILED, result.status)
        assertEquals(FailureType.DNS_FAILURE, result.failure)
    }

    private fun freePort(): Int = ServerSocket(0).use { it.localPort }
}
