package io.github.bob0098.nodepick.domain.ranking

import io.github.bob0098.nodepick.data.db.NodeEntity
import io.github.bob0098.nodepick.domain.model.QualityLevel
import io.github.bob0098.nodepick.domain.model.ScoreScope
import io.github.bob0098.nodepick.domain.quality.ComponentScores
import io.github.bob0098.nodepick.domain.quality.ScoreResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RegionalRecommendationTest {

    @Test
    fun `only domestically verified levels enter the recommendation`() {
        val nodes = listOf(node("n1"), node("n2"), node("n3"))
        val scores = mapOf(
            "n1" to score(QualityLevel.STABLE_RECOMMEND, score = 0.80, confidence = 0.9),
            "n2" to score(QualityLevel.PRELIMINARY, score = 0.70, confidence = 0.5),
            "n3" to score(QualityLevel.INSUFFICIENT, score = null, confidence = 0.2)
        )

        val ranked = RegionalRecommendation.rank(nodes, scores, Audience.DOMESTIC)
        assertEquals(listOf("n1", "n2"), ranked.map { it.node.nodeId })
    }

    @Test
    fun `higher level beats higher raw score`() {
        // 裸分数不能压过等级：30 样本的 0.72 比 5 样本的 0.90 更可信
        val nodes = listOf(node("trusted"), node("preliminary"))
        val scores = mapOf(
            "trusted" to score(QualityLevel.TRUSTED, score = 0.72, confidence = 0.8),
            "preliminary" to score(QualityLevel.PRELIMINARY, score = 0.90, confidence = 0.4)
        )

        val ranked = RegionalRecommendation.rank(nodes, scores, Audience.DOMESTIC)
        assertEquals("trusted", ranked.first().node.nodeId)
    }

    @Test
    fun `same level orders by score then confidence then latency`() {
        val nodes = listOf(node("a"), node("b"), node("c"))
        val scores = mapOf(
            "a" to score(QualityLevel.TRUSTED, score = 0.80, confidence = 0.7, latency = 200.0),
            "b" to score(QualityLevel.TRUSTED, score = 0.80, confidence = 0.7, latency = 120.0),
            "c" to score(QualityLevel.TRUSTED, score = 0.80, confidence = 0.9, latency = 300.0)
        )

        val ranked = RegionalRecommendation.rank(nodes, scores, Audience.DOMESTIC)
        assertEquals(listOf("c", "b", "a"), ranked.map { it.node.nodeId })
    }

    @Test
    fun `probe only nodes never enter domestic recommendation`() {
        // PROBE_OK 只代表海外探测点连得上，绝不能进国内推荐
        val nodes = listOf(node("probe-only"))
        val scores = mapOf("probe-only" to score(QualityLevel.PROBE_OK, score = null, confidence = 0.0))
        assertTrue(RegionalRecommendation.rank(nodes, scores, Audience.DOMESTIC).isEmpty())
    }

    @Test
    fun `overseas audience accepts only region verified level`() {
        val nodes = listOf(node("eu1"), node("eu2"))
        val scores = mapOf(
            "eu1" to score(QualityLevel.OVERSEAS_VERIFIED, score = 0.6, confidence = 0.4),
            "eu2" to score(QualityLevel.TRUSTED, score = 0.9, confidence = 0.9)
        )
        val ranked = RegionalRecommendation.rank(nodes, scores, Audience.OVERSEAS)
        assertEquals(listOf("eu1"), ranked.map { it.node.nodeId })
    }

    @Test
    fun `disabled nodes are excluded`() {
        val nodes = listOf(node("on"), node("off", enabled = false))
        val scores = mapOf(
            "on" to score(QualityLevel.TRUSTED, score = 0.7, confidence = 0.7),
            "off" to score(QualityLevel.TRUSTED, score = 0.99, confidence = 0.99)
        )
        val ranked = RegionalRecommendation.rank(nodes, scores, Audience.DOMESTIC)
        assertEquals(listOf("on"), ranked.map { it.node.nodeId })
    }

    @Test
    fun `nodes without any regional score are excluded`() {
        val ranked = RegionalRecommendation.rank(
            listOf(node("n1")), emptyMap(), Audience.DOMESTIC
        )
        assertTrue(ranked.isEmpty())
    }

    private fun node(nodeId: String, enabled: Boolean = true) = NodeEntity(
        nodeId = nodeId,
        anonymousId = "anon-$nodeId",
        name = nodeId,
        protocol = "vless",
        address = "example.com",
        port = 443,
        region = "SG",
        source = "SUBSCRIPTION",
        groupId = "g",
        rawUri = "vless://x",
        firstSeenAt = 0L,
        lastSeenAt = 0L,
        enabled = enabled
    )

    private fun score(
        level: QualityLevel,
        score: Double?,
        confidence: Double,
        latency: Double? = 120.0
    ) = ScoreResult(
        scope = ScoreScope.Domestic,
        score = score,
        components = ComponentScores(null, null, null, null),
        sampleCount = 10,
        uniqueUserCount = 5,
        effectiveSampleCount = 10.0,
        confidence = confidence,
        freshness = 1.0,
        periodCount = 2,
        level = level,
        meanLatencyMs = latency,
        meanSpeedBytesPerSec = null
    )
}
