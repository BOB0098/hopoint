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

/**
 * 评分体系验收测试，逐条对应任务书 §12「数据测试」的八项要求。
 */
class QualityScorerTest {

    private val scorer = QualityScorer()
    private val config = ScoringConfig()

    private fun sample(
        userId: String = "u1",
        nodeId: String = "n1",
        region: Region = Region.MAINLAND,
        success: Boolean = true,
        latencyMs: Int? = 120,
        speedBps: Long? = 2_000_000L,
        failure: FailureType? = null,
        source: SampleSource = SampleSource.CROWD,
        time: Long = NOW
    ): QualitySample = QualitySample(
        anonymousUserId = userId,
        nodeId = nodeId,
        region = region,
        networkType = NetworkType.WIFI,
        carrier = Carrier.TELECOM,
        testTimeMillis = time,
        connectionSuccess = success,
        connectionLatencyMs = if (success) latencyMs else null,
        proxyLatencyMs = if (success) latencyMs else null,
        downloadBytesPerSec = if (success) speedBps else null,
        failureType = if (success) null else (failure ?: FailureType.TIMEOUT),
        source = source
    )

    // —— 1. 海外基础检测/海外样本不能影响国内质量分 ——

    @Test
    fun `overseas samples do not change the domestic score at all`() {
        val domestic = (1..6).map { sample(userId = "d$it", latencyMs = 150) }
        val withOverseas = domestic + (1..50).map {
            sample(userId = "o$it", region = Region.EUROPE, latencyMs = 40)
        }

        val before = scorer.evaluate(domestic, ScoreScope.Domestic, NOW)
        val after = scorer.evaluate(withOverseas, ScoreScope.Domestic, NOW)

        assertNotNull(before.score)
        assertEquals(before.score!!, after.score!!, 1e-9)
        assertEquals(before.sampleCount, after.sampleCount)
        assertEquals(before.uniqueUserCount, after.uniqueUserCount)
    }

    // —— 2. 国内与海外质量分独立计算 ——

    @Test
    fun `domestic and overseas scores are computed independently`() {
        val samples =
            (1..6).map { sample(userId = "d$it", region = Region.MAINLAND, latencyMs = 300) } +
                (1..6).map { sample(userId = "e$it", region = Region.EUROPE, latencyMs = 80) }

        val domestic = scorer.evaluate(samples, ScoreScope.Domestic, NOW)
        val europe = scorer.evaluate(samples, ScoreScope.Overseas(Region.EUROPE), NOW)

        assertNotNull(domestic.score)
        assertNotNull(europe.score)
        assertEquals(6, domestic.sampleCount)
        assertEquals(6, europe.sampleCount)
        // 80ms 的样本不该被 300ms 的样本拉低
        assertTrue(europe.score!! > domestic.score!!)
    }

    // —— 3. 本机质量分独立，不污染国内分 ——

    @Test
    fun `local samples never leak into the domestic score`() {
        val crowd = (1..6).map { sample(userId = "c$it", latencyMs = 150) }
        val withLocal = crowd + (1..10).map {
            sample(userId = "l$it", latencyMs = 30, source = SampleSource.LOCAL)
        }

        val before = scorer.evaluate(crowd, ScoreScope.Domestic, NOW)
        val after = scorer.evaluate(withLocal, ScoreScope.Domestic, NOW)

        assertEquals(before.score!!, after.score!!, 1e-9)
        assertEquals(before.sampleCount, after.sampleCount)
    }

    // —— 4. 重复样本不能虚增独立用户数 ——

    @Test
    fun `one hundred submissions in one window count as a single sample`() {
        val samples = (1..100).map { sample(userId = "u1") }
        val result = scorer.evaluate(samples, ScoreScope.Domestic, NOW)

        assertEquals(1, result.sampleCount)
        assertEquals(1, result.uniqueUserCount)
    }

    @Test
    fun `same user across different windows keeps multi round samples`() {
        // 跨窗口的多轮样本是有价值的（稳定性），但独立用户数仍然只有 1
        val samples = (0..3).map { sample(userId = "u1", time = NOW - it * 7 * HOUR) }
        val result = scorer.evaluate(samples, ScoreScope.Domestic, NOW)

        assertEquals(4, result.sampleCount)
        assertEquals(1, result.uniqueUserCount)
    }

    // —— 5. 过期数据正确降权 ——

    @Test
    fun `samples older than several half lives are effectively discarded`() {
        val fresh = (1..10).map { sample(userId = "u$it") }
        val stale = (1..10).map { sample(userId = "u$it", time = NOW - 60 * DAY) }

        val f = scorer.evaluate(fresh, ScoreScope.Domestic, NOW)
        val s = scorer.evaluate(stale, ScoreScope.Domestic, NOW)

        assertTrue(
            "stale effective samples should collapse, was ${s.effectiveSampleCount}",
            s.effectiveSampleCount < f.effectiveSampleCount * 0.05
        )
        assertTrue(s.score!! < f.score!!)
    }

    // —— 6. 样本不足不生成正式分数与推荐等级 ——

    @Test
    fun `four samples produce no score and insufficient level`() {
        val samples = (1..4).map { sample(userId = "u$it") }
        val result = scorer.evaluate(samples, ScoreScope.Domestic, NOW)

        assertNull(result.score)
        assertEquals(QualityLevel.INSUFFICIENT, result.level)
        assertEquals(4, result.sampleCount)
    }

    // —— 7. 失败记录正确分类：超时 != 连接失败 ——

    @Test
    fun `timeout and connection refusal stay distinct`() {
        val timeout = sample(success = false, failure = FailureType.TIMEOUT)
        val refused = sample(success = false, failure = FailureType.CONNECTION_REFUSED)

        assertEquals(FailureType.TIMEOUT, timeout.failureType)
        assertEquals(FailureType.CONNECTION_REFUSED, refused.failureType)
        assertNull(timeout.proxyLatencyMs)
        assertNull(refused.proxyLatencyMs)
    }

    @Test
    fun `all failed samples score zero but still carry data`() {
        val samples = (1..5).map {
            sample(userId = "u$it", success = false, failure = FailureType.TIMEOUT)
        }
        val result = scorer.evaluate(samples, ScoreScope.Domestic, NOW)

        assertNotNull(result.score)
        assertEquals(0.0, result.score!!, 1e-9)
        assertNull(result.components.latency)
    }

    // —— 8. 缺失数据不能被误认为成功（也不能按 0 分算）——

    @Test
    fun `missing proxy latency is skipped instead of scored as zero`() {
        // 只测了连接、没测代理延迟：合法样本，但延迟维度必须留空
        val samples = (1..6).map { sample(userId = "u$it", latencyMs = null) }
        val result = scorer.evaluate(samples, ScoreScope.Domestic, NOW)

        assertNull(result.components.latency)
        assertNull(result.components.stability)
        assertNotNull(result.components.success)
        // 成功率和速度仍可算分，权重归一化后总分不应为 0
        assertNotNull(result.score)
        assertTrue(result.score!! > 0.5)
    }

    // —— 推荐等级随样本/用户/时段递进 ——

    @Test
    fun `level escalates only when users and periods also qualify`() {
        val twenty = (1..20).map { sample(userId = "u$it") }
        assertEquals(QualityLevel.TRUSTED, scorer.evaluate(twenty, ScoreScope.Domestic, NOW).level)

        // 30 条但都在同一天 → 时段不覆盖，最多可信评价
        val sameDay = (1..30).map { sample(userId = "s$it") }
        assertEquals(QualityLevel.TRUSTED, scorer.evaluate(sameDay, ScoreScope.Domestic, NOW).level)

        // 30 条跨两天、30 个独立用户 → 稳定推荐
        val twoDays = (1..30).map {
            sample(userId = "t$it", time = NOW - (it % 2) * DAY)
        }
        assertEquals(
            QualityLevel.STABLE_RECOMMEND,
            scorer.evaluate(twoDays, ScoreScope.Domestic, NOW).level
        )
    }

    @Test
    fun `single user with thirty samples cannot reach stable recommendation`() {
        // 一个用户跨 8 天打 30 条：样本量够、时段够，但独立用户只有 1
        val samples = (0 until 30).map { sample(userId = "solo", time = NOW - it * 7 * HOUR) }
        val result = scorer.evaluate(samples, ScoreScope.Domestic, NOW)

        assertEquals(1, result.uniqueUserCount)
        assertTrue(result.level != QualityLevel.STABLE_RECOMMEND)
        assertEquals(QualityLevel.TRUSTED, result.level)
    }

    @Test
    fun `empty input yields UNTESTED for non domestic scopes`() {
        val result = scorer.evaluate(emptyList(), ScoreScope.Overseas(Region.EUROPE), NOW)
        assertNull(result.score)
        assertEquals(QualityLevel.UNTESTED, result.level)
        assertEquals(0, result.sampleCount)
    }

    @Test
    fun `config weights must be positive`() {
        try {
            ScoringConfig(successWeight = 0.0)
            throw AssertionError("expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            assertEquals("all component weights must be positive", expected.message)
        }
    }

    private companion object {
        const val NOW = 1_800_000_000_000L
        const val HOUR = 3_600_000L
        const val DAY = 86_400_000L
    }
}
