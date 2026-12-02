package io.github.bob0098.nodepick.domain.quality

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 聚合值的输入校验。
 *
 * 这一层的价值不是"能解析"，而是"拒绝自相矛盾的数据"：
 * ok > n 这类值如果放进去，会把坏节点算成高分，比缺数据危害大得多。
 */
class AggregateStatTest {

    @Test
    fun `valid stat exposes success rate`() {
        val stat = stat(n = 10, ok = 8, users = 5, days = 3)
        assertEquals(0.8, stat.successRate, 1e-9)
    }

    @Test
    fun `success count above sample count is rejected`() {
        assertNull(statOrNull(n = 10, ok = 11, users = 5, days = 3))
    }

    @Test
    fun `negative success count is rejected`() {
        assertNull(statOrNull(n = 10, ok = -1, users = 5, days = 3))
    }

    @Test
    fun `zero samples is rejected`() {
        assertNull(statOrNull(n = 0, ok = 0, users = 1, days = 1))
    }

    @Test
    fun `more unique users than samples is rejected`() {
        // 每个用户至少贡献一条样本，users > n 一定意味着上游统计错了
        assertNull(statOrNull(n = 5, ok = 5, users = 6, days = 2))
    }

    @Test
    fun `zero unique users is rejected`() {
        assertNull(statOrNull(n = 5, ok = 5, users = 0, days = 2))
    }

    @Test
    fun `period count outside sample range is rejected`() {
        assertNull(statOrNull(n = 5, ok = 5, users = 5, days = 6))
        assertNull(statOrNull(n = 5, ok = 5, users = 5, days = 0))
    }

    @Test
    fun `negative measurements are rejected`() {
        assertNull(statOrNull(n = 5, ok = 5, users = 5, days = 2, latency = -1.0))
        assertNull(statOrNull(n = 5, ok = 5, users = 5, days = 2, stdDev = -0.5))
        assertNull(statOrNull(n = 5, ok = 5, users = 5, days = 2, speed = -100.0))
    }

    @Test
    fun `missing measurements are null not zero`() {
        val stat = stat(n = 5, ok = 5, users = 5, days = 2, latency = null, stdDev = null, speed = null)
        assertNull(stat.latencyMeanMs)
        assertNull(stat.latencyStdDevMs)
        assertNull(stat.speedMeanBytesPerSec)
        assertNotNull(stat)
    }

    @Test
    fun `all failures are a legal stat`() {
        val stat = stat(n = 12, ok = 0, users = 7, days = 4)
        assertEquals(0.0, stat.successRate, 1e-9)
        assertTrue(stat.successCount == 0)
    }

    private fun stat(
        n: Int,
        ok: Int,
        users: Int,
        days: Int,
        latency: Double? = 120.0,
        stdDev: Double? = 20.0,
        speed: Double? = 2_000_000.0
    ): AggregateStat = AggregateStat(
        sampleCount = n,
        successCount = ok,
        uniqueUsers = users,
        periodCount = days,
        latencyMeanMs = latency,
        latencyStdDevMs = stdDev,
        speedMeanBytesPerSec = speed,
        lastSampleAtMillis = NOW
    )

    private fun statOrNull(
        n: Int,
        ok: Int,
        users: Int,
        days: Int,
        latency: Double? = 120.0,
        stdDev: Double? = 20.0,
        speed: Double? = 2_000_000.0
    ): AggregateStat? = AggregateStat.ofOrNull(
        sampleCount = n,
        successCount = ok,
        uniqueUsers = users,
        periodCount = days,
        latencyMeanMs = latency,
        latencyStdDevMs = stdDev,
        speedMeanBytesPerSec = speed,
        lastSampleAtMillis = NOW
    )

    private companion object {
        const val NOW = 1_800_000_000_000L
    }
}
