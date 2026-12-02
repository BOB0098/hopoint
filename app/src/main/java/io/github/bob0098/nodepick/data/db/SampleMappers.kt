package io.github.bob0098.nodepick.data.db

import io.github.bob0098.nodepick.domain.model.Carrier
import io.github.bob0098.nodepick.domain.model.FailureType
import io.github.bob0098.nodepick.domain.model.NetworkType
import io.github.bob0098.nodepick.domain.model.QualityLevel
import io.github.bob0098.nodepick.domain.model.QualitySample
import io.github.bob0098.nodepick.domain.model.Region
import io.github.bob0098.nodepick.domain.model.SampleSource
import io.github.bob0098.nodepick.domain.model.ScopeKeys
import io.github.bob0098.nodepick.domain.model.ScoreScope
import io.github.bob0098.nodepick.domain.quality.ComponentScores
import io.github.bob0098.nodepick.domain.quality.ScoreResult

/**
 * 实体 ↔ 领域模型的双向映射。
 *
 * 单独放一个文件，是为了把"哪些字段能进领域模型"这件事集中在一处可审查的地方：
 * 领域模型里出现的每一个字段，都必须能回答"它会不会被上传、会不会泄露凭据"。
 * 目前答案是：不含地址、端口、UUID、密码、IP，只有匿名 ID 与测量值。
 */
object SampleMappers {

    /** 实体 → 领域。数据库里的字符串枚举在这里收口，非法值一律降级到 UNKNOWN，不抛异常。 */
    fun FeedbackSampleEntity.toDomain(): QualitySample = QualitySample(
        anonymousUserId = userKeyHash,
        nodeId = nodeAnonymousId,
        region = Region.fromStorage(feedbackRegion),
        networkType = NetworkType.fromStorage(networkType),
        carrier = Carrier.fromStorage(carrier),
        testTimeMillis = testTime,
        connectionSuccess = connectionSuccess,
        connectionLatencyMs = connectionLatencyMs,
        proxyLatencyMs = proxyLatencyMs,
        downloadBytesPerSec = downloadBytesPerSec,
        failureType = FailureType.fromStorage(failureType),
        source = when (dataSource) {
            "LOCAL" -> SampleSource.LOCAL
            else -> SampleSource.CROWD
        }
    )

    /** 评分结果 → 快照实体。scopeKey 决定它属于哪一套分数，绝不由调用方手写字符串。 */
    fun ScoreResult.toSnapshotEntity(nodeId: String, computedAt: Long): QualitySnapshotEntity =
        QualitySnapshotEntity(
            nodeId = nodeId,
            scopeKey = ScopeKeys.of(scope),
            score = score,
            successComponent = components.success,
            stabilityComponent = components.stability,
            latencyComponent = components.latency,
            speedComponent = components.speed,
            sampleCount = sampleCount,
            uniqueUserCount = uniqueUserCount,
            effectiveSampleCount = effectiveSampleCount,
            confidence = confidence,
            freshness = freshness,
            periodCount = periodCount,
            level = level.name,
            computedAt = computedAt,
            meanLatencyMs = meanLatencyMs,
            meanSpeedBytesPerSec = meanSpeedBytesPerSec
        )

    /**
     * 快照实体 → 评分结果（排序用）。
     *
     * scopeKey 无法识别时返回 null，而不是"猜一个最像的"：
     * 把一条海外快照当成国内分展示，是这个项目最不能犯的错误。
     */
    fun QualitySnapshotEntity.toScoreResult(): ScoreResult? {
        val scope = when {
            scopeKey == ScopeKeys.LOCAL -> ScoreScope.Local
            scopeKey == ScopeKeys.DOMESTIC -> ScoreScope.Domestic
            scopeKey.startsWith("overseas:") ->
                ScoreScope.Overseas(Region.fromStorage(scopeKey.removePrefix("overseas:")))

            else -> return null
        }
        return ScoreResult(
            scope = scope,
            score = score,
            components = ComponentScores(
                success = successComponent,
                stability = stabilityComponent,
                latency = latencyComponent,
                speed = speedComponent
            ),
            sampleCount = sampleCount,
            uniqueUserCount = uniqueUserCount,
            effectiveSampleCount = effectiveSampleCount,
            confidence = confidence,
            freshness = freshness,
            periodCount = periodCount,
            level = QualityLevel.entries.firstOrNull { it.name == level } ?: QualityLevel.UNTESTED,
            meanLatencyMs = meanLatencyMs,
            meanSpeedBytesPerSec = meanSpeedBytesPerSec
        )
    }

    /** 快照实体 → 等级（UI 只需要等级时用，避免把整个 ScoreResult 重建出来）。 */
    fun QualitySnapshotEntity.levelOrNull(): QualityLevel? =
        QualityLevel.entries.firstOrNull { it.name == level }
}
