package io.github.bob0098.nodepick.domain.quality

import io.github.bob0098.nodepick.domain.model.Carrier
import io.github.bob0098.nodepick.domain.model.FailureType
import io.github.bob0098.nodepick.domain.model.NetworkType
import io.github.bob0098.nodepick.domain.model.QualityLevel
import io.github.bob0098.nodepick.domain.model.QualitySample
import io.github.bob0098.nodepick.domain.model.Region
import io.github.bob0098.nodepick.domain.model.SampleSource
import io.github.bob0098.nodepick.domain.model.ScoreScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/**
 * 聚合路径与逐条样本路径的**一致性**测试。
 *
 * 这是阶段 3 最关键的一组断言：客户端本机算分、服务端聚合后再算分，
 * 如果两条路得出不同结果，同一个节点在两台手机上就是两个分数，且无法判断谁对。
 */
class QualityScorerAggregateTest {

    private val scorer = QualityScorer()

    @Test
    fun `aggregate path equals raw sample path for the same data`() {
        val latencies = listOf(100, 140, 120, 160, 110, 130)
        val samples = latencies.mapIndexed { i, ms ->
            sample(userId = "u$i", latencyMs = ms, speedBps = 2_000_000L)
        }
        val mean = latencies.average()
        val variance = latencies.sumOf { (it - mean) * (it - mean) } / latencies.size

        val raw = scorer.evaluate(samples, ScoreScope.Domestic, NOW)
        val agg = scorer.evaluateAggregate(
            AggregateStat(
                sampleCount = latencies.size,
                successCount = latencies.size,
                uniqueUsers = latencies.size,
                periodCount = 1,
                latencyMeanMs = mean,
                latencyStdDevMs = sqrt(variance),
                speedMeanBytesPerSec = 2_000_000.0,
                lastSampleAtMillis = NOW
            ),
            ScoreScope.Domestic,
            NOW
        )

        assertEquals(raw.score!!, agg.score!!, 1e-9)
        assertEquals(raw.components.success!!, agg.components.success!!, 1e-9)
        assertEquals(raw.components.stability!!, agg.components.stability!!, 1e-9)
        assertEquals(raw.components.latency!!, agg.components.latency!!, 1e-9)
        assertEquals(raw.components.speed!!, agg.components.speed!!, 1e-9)
        assertEquals(raw.confidence, agg.confidence, 1e-9)
        assertEquals(raw.level, agg.level)
        assertEquals(raw.meanLatencyMs!!, agg.meanLatencyMs!!, 1e-9)
    }

    @Test
    fun `aggregate path with failures matches raw path`() {
        val samples = listOf(
            sample(userId = "u1", success = true, latencyMs = 100),
            sample(userId = "u2", success = true, latencyMs = 120),
            sample(userId = "u3", success = false),
            sample(userId = "u4", success = false),
            sample(userId = "u5", success = true, latencyMs = 140),
            sample(userId = "u6", success = true, latencyMs = 110)
        )
        // 失败样本没有代理延迟，因此延迟均值只由 4 条成功样本决定
        val successful = listOf(100.0, 120.0, 140.0, 110.0)
        val mean = successful.average()
        val variance = successful.sumOf { (it - mean) * (it - mean) } / successful.size

        val raw = scorer.evaluate(samples, ScoreScope.Domestic, NOW)
        val agg = scorer.evaluateAggregate(
            AggregateStat(
                sampleCount = 6,
                successCount = 4,
                uniqueUsers = 6,
                periodCount = 1,
                latencyMeanMs = mean,
                latencyStdDevMs = sqrt(variance),
                speedMeanBytesPerSec = 2_000_000.0,
                lastSampleAtMillis = NOW
            ),
            ScoreScope.Domestic,
            NOW
        )

        assertEquals(raw.score!!, agg.score!!, 1e-9)
        assertEquals(raw.components.success!!, agg.components.success!!, 1e-9)
    }

    @Test
    fun `domestic aggregate never mixes overseas regions`() {
        val mainland = scorer.evaluateAggregate(
            aggregate(n = 20, ok = 18, users = 8, days = 4, latency = 300.0),
            ScoreScope.Domestic, NOW
        )
        val europe = scorer.evaluateAggregate(
            aggregate(n = 20, ok = 20, users = 8, days = 4, latency = 60.0),
            ScoreScope.Overseas(Region.EUROPE), NOW
        )

        assertEquals(ScoreScope.Domestic, mainland.scope)
        assertEquals(ScoreScope.Overseas(Region.EUROPE), europe.scope)
        assertTrue(europe.score!! > mainland.score!!)
        // 两套分数的样本量各自独立，不因对方存在而变化
        assertEquals(20, mainland.sampleCount)
        assertEquals(20, europe.sampleCount)
    }

    @Test
    fun `stale aggregate loses weight and confidence`() {
        val fresh = scorer.evaluateAggregate(aggregate(lastAt = NOW), ScoreScope.Domestic, NOW)
        val stale = scorer.evaluateAggregate(
            aggregate(lastAt = NOW - 21 * DAY), ScoreScope.Domestic, NOW
        )

        assertTrue(stale.effectiveSampleCount < fresh.effectiveSampleCount * 0.2)
        assertTrue(stale.confidence < fresh.confidence)
        assertTrue(stale.score!! < fresh.score!!)
    }

    @Test
    fun `four samples still produce no score`() {
        val result = scorer.evaluateAggregate(
            aggregate(n = 4, ok = 4, users = 4, days = 2),
            ScoreScope.Domestic, NOW
        )
        assertNull(result.score)
        assertEquals(QualityLevel.INSUFFICIENT, result.level)
    }

    @Test
    fun `missing latency is skipped instead of scored zero`() {
        val result = scorer.evaluateAggregate(
            aggregate(n = 10, ok = 10, users = 6, days = 3, latency = null, stdDev = null),
            ScoreScope.Domestic, NOW
        )
        assertNull(result.components.latency)
        assertNull(result.components.stability)
        assertNotNull(result.score)
        assertTrue(result.score!! > 0.5)
    }

    @Test
    fun `single user with many samples cannot reach stable recommendation`() {
        val result = scorer.evaluateAggregate(
            aggregate(n = 40, ok = 40, users = 1, days = 6),
            ScoreScope.Domestic, NOW
        )
        assertEquals(1, result.uniqueUserCount)
        assertTrue(result.level != QualityLevel.STABLE_RECOMMEND)
    }

    @Test
    fun `aggregate over thirty samples across days and users is stable recommendation`() {
        val result = scorer.evaluateAggregate(
            aggregate(n = 32, ok = 30, users = 9, days = 3),
            ScoreScope.Domestic, NOW
        )
        assertEquals(QualityLevel.STABLE_RECOMMEND, result.level)
    }

    @Test
    fun `aggregate result carries the scope it was evaluated under`() {
        // 聚合值本身不带地区（地区是外层的键），因此结果必须原样带上调用方给的 scope。
        // 如果这里能"自动变成国内分"，就说明隔离键失效了。
        val europe = scorer.evaluateAggregate(
            aggregate(), ScoreScope.Overseas(Region.EUROPE), NOW
        )
        assertEquals(20, europe.sampleCount)
        assertEquals(ScoreScope.Overseas(Region.EUROPE), europe.scope)
    }

    // —— helpers ——

    private fun aggregate(
        n: Int = 20,
        ok: Int = 18,
        users: Int = 8,
        days: Int = 4,
        latency: Double? = 120.0,
        stdDev: Double? = 20.0,
        lastAt: Long = NOW
    ): AggregateStat = AggregateStat(
        sampleCount = n,
        successCount = ok,
        uniqueUsers = users,
        periodCount = days,
        latencyMeanMs = latency,
        latencyStdDevMs = stdDev,
        speedMeanBytesPerSec = 2_000_000.0,
        lastSampleAtMillis = lastAt
    )

    private fun sample(
        userId: String,
        success: Boolean = true,
        latencyMs: Int? = 120,
        speedBps: Long? = 2_000_000L,
        region: Region = Region.MAINLAND,
        source: SampleSource = SampleSource.CROWD
    ) = QualitySample(
        anonymousUserId = userId,
        nodeId = "n1",
        region = region,
        networkType = NetworkType.WIFI,
        carrier = Carrier.TELECOM,
        testTimeMillis = NOW,
        connectionSuccess = success,
        connectionLatencyMs = if (success) latencyMs else null,
        proxyLatencyMs = if (success) latencyMs else null,
        downloadBytesPerSec = if (success) speedBps else null,
        failureType = if (success) null else FailureType.TIMEOUT,
        source = source
    )

    private companion object {
        const val NOW = 1_800_000_000_000L
        const val DAY = 86_400_000L
    }
}
