package io.github.bob0098.nodepick.speedtest

import io.github.bob0098.nodepick.data.db.NodeEntity
import io.github.bob0098.nodepick.data.db.FeedbackDao
import io.github.bob0098.nodepick.data.db.FeedbackSampleEntity
import io.github.bob0098.nodepick.data.db.QualityDao
import io.github.bob0098.nodepick.data.db.SampleMappers.toDomain
import io.github.bob0098.nodepick.data.db.SampleMappers.toSnapshotEntity
import io.github.bob0098.nodepick.domain.model.Carrier
import io.github.bob0098.nodepick.domain.model.FailureType
import io.github.bob0098.nodepick.domain.model.NetworkType
import io.github.bob0098.nodepick.domain.model.QualitySample
import io.github.bob0098.nodepick.domain.model.Region
import io.github.bob0098.nodepick.domain.model.SampleSource
import io.github.bob0098.nodepick.domain.model.ScoreScope
import io.github.bob0098.nodepick.domain.model.UserProfile
import io.github.bob0098.nodepick.domain.privacy.AnonymousIds
import io.github.bob0098.nodepick.domain.quality.QualityScorer
import io.github.bob0098.nodepick.domain.quality.ScoreResult
import java.util.concurrent.atomic.AtomicInteger

/**
 * 一次本机测速所处的环境。全部字段都是"能安全落库"的粗粒度信息。
 */
data class LocalSampleContext(
    val region: Region,
    val networkType: NetworkType,
    /** 仅在可靠识别时非 null；识别不了就传 null，不要传 UNKNOWN 冒充。 */
    val carrier: Carrier?,
    val userKeyHash: String,
    val appVersion: String
) {
    companion object {
        /**
         * 从用户自述信息构造。
         *
         * 用户没声明地区时记为 [Region.UNKNOWN]，**绝不默认 MAINLAND** ——
         * 否则国内统计里会混进一堆来源不明的样本，比没有数据更糟。
         */
        fun of(profile: UserProfile, networkType: NetworkType, userKeyHash: String, appVersion: String) =
            LocalSampleContext(
                region = profile.region ?: Region.UNKNOWN,
                networkType = networkType,
                carrier = profile.carrier?.takeIf { it != Carrier.UNKNOWN },
                userKeyHash = userKeyHash,
                appVersion = appVersion
            )
    }
}

/**
 * 本机测速 → 样本 → 本机质量分。
 *
 * 这一步是整个"本机优选"的数据来源。三条硬规则：
 * 1. 只有**真的走了代理**的结果才算成功样本（[DelayResult.isUsable]）。
 *    TCP 端口开着但代理出不去，必须记成失败样本，否则会污染本机排序。
 * 2. 失败必须带 [FailureType]，超时与连接失败是两回事（任务书 §8）。
 * 3. 落库的样本不含地址、端口、UUID、密码 —— 这些只存在于 `nodes.rawUri`。
 */
class LocalQualityRecorder(
    private val feedbackDao: FeedbackDao,
    private val qualityDao: QualityDao,
    private val saltProvider: () -> String,
    private val scorer: QualityScorer = QualityScorer(),
    /** 本机样本保留天数。超过的不再参与评分（但也不立即删，留给详情页展示历史）。 */
    private val retentionDays: Long = 90L
) {

    private val sequence = AtomicInteger(0)

    suspend fun record(
        node: NodeEntity,
        result: DelayResult,
        context: LocalSampleContext,
        now: Long = System.currentTimeMillis()
    ): ScoreResult {
        val sample = LocalSampleMapper.toSample(result, node.anonymousId, context, now)
        val sampleId = AnonymousIds.sampleId(
            salt = saltProvider(),
            nodeAnonymousId = node.anonymousId,
            testTime = now,
            seq = sequence.incrementAndGet()
        )
        feedbackDao.insert(LocalSampleMapper.toEntity(sample, sampleId, context.appVersion))

        val since = now - retentionDays * 86_400_000L
        val samples = feedbackDao.loadForScoring(node.anonymousId, since).map { it.toDomain() }
        val score = scorer.evaluate(samples, ScoreScope.Local, now)
        qualityDao.upsertAll(listOf(score.toSnapshotEntity(node.nodeId, now)))
        return score
    }

    /** 批量记录一轮测速结果，返回每条对应的本机分数。 */
    suspend fun recordAll(
        nodeOf: (String) -> NodeEntity?,
        results: List<DelayResult>,
        context: LocalSampleContext,
        now: Long = System.currentTimeMillis()
    ): Map<String, ScoreResult> {
        val out = LinkedHashMap<String, ScoreResult>(results.size)
        for (result in results) {
            val node = nodeOf(result.nodeId) ?: continue
            out[result.nodeId] = record(node, result, context, now)
        }
        return out
    }

}

/**
 * 测速结果 → 样本 → 实体 的纯映射。
 *
 * 单独成对象而不是放在 Recorder 的 companion 里：第一，纯函数能被无关的调用方复用；
 * 第二，避免和 `SampleMappers.toEntity`（评分快照）重名，导致扩展函数解析歧义。
 */
object LocalSampleMapper {

    /**
     * [DelayResult] → 领域样本。纯函数，可单测。
         *
         * 注意 `connectionLatencyMs` 与 `proxyLatencyMs` 的区别：前者只是 TCP 握手，
         * 后者才是经代理访问目标的延迟。评分只用后者，前者仅作诊断。
         */
        fun toSample(
            result: DelayResult,
            nodeAnonymousId: String,
            context: LocalSampleContext,
            testTime: Long
        ): QualitySample {
            val usable = result.isUsable
            return QualitySample(
                anonymousUserId = context.userKeyHash,
                nodeId = nodeAnonymousId,
                region = context.region,
                networkType = context.networkType,
                carrier = context.carrier,
                testTimeMillis = testTime,
                connectionSuccess = usable,
                connectionLatencyMs = result.tcpConnectMs,
                proxyLatencyMs = result.proxyLatencyMs,
                downloadBytesPerSec = null,
                failureType = if (usable) null else (result.failure ?: FailureType.UNKNOWN),
                source = SampleSource.LOCAL
            )
        }

        /** 领域样本 → 实体。这里的每个赋值都必须能通过"会不会泄露凭据"这一问。 */
        fun toEntity(
            sample: QualitySample,
            sampleId: String,
            appVersion: String
        ): FeedbackSampleEntity =
            FeedbackSampleEntity(
                anonymousSampleId = sampleId,
                nodeAnonymousId = sample.nodeId,
                userKeyHash = sample.anonymousUserId,
                feedbackRegion = sample.region.name,
                networkType = sample.networkType.name,
                // UNKNOWN 不写库：存成 null 才能和"确实识别到了运营商"区分开
                carrier = sample.carrier?.takeIf { it != Carrier.UNKNOWN }?.name,
                testTime = sample.testTimeMillis,
                connectionSuccess = sample.connectionSuccess,
                connectionLatencyMs = sample.connectionLatencyMs,
                proxyLatencyMs = sample.proxyLatencyMs,
                downloadBytesPerSec = sample.downloadBytesPerSec,
                failureType = sample.failureType?.name,
                dataSource = SampleSource.LOCAL.name,
                appVersion = appVersion,
                uploaded = false
            )
    }
