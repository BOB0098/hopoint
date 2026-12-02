package io.github.bob0098.nodepick.speedtest

import io.github.bob0098.nodepick.domain.model.FailureType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 排序与状态语义测试。
 * 关键约束（任务书 §7、§8）：失败节点不得参与"低延迟"排名，超时与失败不得混为一类。
 */
class DelaySortTest {

    private val tester = DelayTester()

    @Test
    fun `usable nodes sort by proxy latency ascending`() {
        val results = listOf(
            DelayResult("c", DelayStatus.SUCCESS, 50, 300, null),
            DelayResult("a", DelayStatus.SUCCESS, 20, 120, null),
            DelayResult("b", DelayStatus.SUCCESS, 30, 200, null)
        )

        assertEquals(listOf("a", "b", "c"), tester.sort(results).map { it.nodeId })
    }

    @Test
    fun `failures sink to the bottom even with fast tcp`() {
        val results = listOf(
            // TCP 只花了 10ms，但代理出不去 —— 不能被当成"低延迟好节点"
            DelayResult("fast-tcp", DelayStatus.FAILED, 10, null, FailureType.PROXY_ACCESS_FAILED),
            DelayResult("ok", DelayStatus.SUCCESS, 80, 400, null),
            DelayResult("timeout", DelayStatus.TIMEOUT, null, null, FailureType.TIMEOUT)
        )

        val sorted = tester.sort(results)

        assertEquals("ok", sorted.first().nodeId)
        assertEquals(2, sorted.count { !it.isUsable })
        assertFalse(sorted.first().failure != null)
    }

    @Test
    fun `timeout and hard failure stay distinguishable`() {
        val timeout = DelayResult("n1", DelayStatus.TIMEOUT, null, null, FailureType.TIMEOUT)
        val refused = DelayResult("n2", DelayStatus.FAILED, null, null, FailureType.CONNECTION_REFUSED)

        assertEquals(DelayStatus.TIMEOUT, timeout.status)
        assertEquals(DelayStatus.FAILED, refused.status)
        assertTrue(timeout.failure != refused.failure)
    }

    @Test
    fun `success without proxy latency is not usable`() {
        // 只测了 TCP、没有代理延迟：不算可用节点
        val result = DelayResult("n", DelayStatus.SUCCESS, 30, null, null)
        assertFalse(result.isUsable)
    }

    @Test
    fun `tcp latency alone never becomes proxy latency`() {
        val result = DelayResult("n", DelayStatus.SUCCESS, 15, 260, null)
        assertEquals(260, result.proxyLatencyMs)
        assertEquals(15, result.tcpConnectMs)
        assertEquals(260L, result.sortKey)
    }
}
