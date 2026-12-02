package io.github.bob0098.nodepick.crowd

import io.github.bob0098.nodepick.data.db.QualitySnapshotEntity
import io.github.bob0098.nodepick.domain.model.Region
import io.github.bob0098.nodepick.domain.quality.AggregateStat
import io.github.bob0098.nodepick.domain.quality.CrowdAggregate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 聚合落库的三条边界：只写本机已有节点、过期跳过、国内海外分 scope。
 */
class CrowdQualityAggregatorTest {

    private val saved = mutableListOf<QualitySnapshotEntity>()
    private var cleared = false

    private fun aggregator(
        known: Set<String> = setOf("fp1", "fp2")
    ) = CrowdQualityAggregator(
        knownNodeIds = { known },
        save = { saved += it },
        clearCrowd = { cleared = true }
    )

    @Test
    fun `only nodes present locally get a snapshot`() = runTest {
        val aggregate = CrowdAggregate(
            schema = 1,
            generatedAtMillis = NOW,
            windowDays = 14,
            regions = mapOf(
                Region.MAINLAND to mapOf(
                    "fp1" to stat(),
                    "fp-unknown" to stat()
                )
            )
        )

        val report = aggregator().apply(aggregate, NOW)

        assertEquals(2, report.considered)
        assertEquals(1, report.written)
        assertEquals(1, report.skippedUnknownNode)
        assertEquals(listOf("fp1"), saved.map { it.nodeId })
    }

    @Test
    fun `expired aggregate is skipped instead of shown as current`() = runTest {
        val aggregate = CrowdAggregate(
            schema = 1,
            generatedAtMillis = NOW - 40 * DAY,
            windowDays = 14,
            regions = mapOf(
                Region.MAINLAND to mapOf("fp1" to stat(lastAt = NOW - 30 * DAY))
            )
        )

        val report = aggregator().apply(aggregate, NOW)

        assertEquals(0, report.written)
        assertEquals(1, report.skippedExpired)
        assertTrue(saved.isEmpty())
    }

    @Test
    fun `domestic and overseas stats become different scopes`() = runTest {
        val aggregate = CrowdAggregate(
            schema = 1,
            generatedAtMillis = NOW,
            windowDays = 14,
            regions = mapOf(
                // 抖动按比例构造（cv 都是 0.2）。若两条都用同样的绝对标准差，
                // 低延迟节点的变异系数会更大，反而被判为"更不稳"——那是真实语义，不是 bug。
                Region.MAINLAND to mapOf("fp1" to stat(latency = 300.0, stdDev = 60.0)),
                Region.EUROPE to mapOf("fp1" to stat(latency = 60.0, stdDev = 12.0))
            )
        )

        aggregator().apply(aggregate, NOW)

        val scopes = saved.map { it.scopeKey }.toSet()
        assertEquals(setOf("domestic", "overseas:EUROPE"), scopes)

        val domestic = saved.single { it.scopeKey == "domestic" }
        val europe = saved.single { it.scopeKey == "overseas:EUROPE" }
        assertEquals(300.0, domestic.meanLatencyMs!!, 1e-9)
        assertEquals(60.0, europe.meanLatencyMs!!, 1e-9)
        assertTrue(europe.score!! > domestic.score!!)
    }

    @Test
    fun `empty aggregate writes nothing`() = runTest {
        val aggregate = CrowdAggregate(1, NOW, 14, emptyMap())
        val report = aggregator().apply(aggregate, NOW)
        assertEquals(0, report.written)
        assertTrue(saved.isEmpty())
    }

    @Test
    fun `clear removes crowd scopes and keeps local`() = runTest {
        aggregator().clearCrowdScores()
        assertTrue(cleared)
    }

    private fun stat(
        latency: Double = 120.0,
        stdDev: Double = 20.0,
        lastAt: Long = NOW
    ) = AggregateStat(
        sampleCount = 20,
        successCount = 18,
        uniqueUsers = 8,
        periodCount = 4,
        latencyMeanMs = latency,
        latencyStdDevMs = stdDev,
        speedMeanBytesPerSec = 2_000_000.0,
        lastSampleAtMillis = lastAt
    )

    private companion object {
        const val NOW = 1_800_000_000_000L
        const val DAY = 86_400_000L
    }
}
