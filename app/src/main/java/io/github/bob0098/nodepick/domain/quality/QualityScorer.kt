package io.github.bob0098.nodepick.domain.quality

import io.github.bob0098.nodepick.domain.model.QualityLevel
import io.github.bob0098.nodepick.domain.model.QualitySample
import io.github.bob0098.nodepick.domain.model.SampleSource
import io.github.bob0098.nodepick.domain.model.ScoreScope

/**
 * 评分参数。全部可配置，便于"实施前通过测试确定是否合理"（任务书 §6 要求）。
 */
data class ScoringConfig(
    // —— 国内质量分权重（任务书 §5.1 初始权重）——
    val successWeight: Double = 0.40,
    val stabilityWeight: Double = 0.30,
    val latencyWeight: Double = 0.20,
    val speedWeight: Double = 0.10,

    /** 时间衰减半衰期（天）。节点质量变化快，默认 7 天。 */
    val halfLifeDays: Double = 7.0,

    /** 同一用户的去重窗口（小时）。窗口内同一用户对同一节点只算一条样本。 */
    val dedupWindowHours: Long = 6,

    /** 低于该样本数不生成正式分数（任务书 §6：样本不足不生成正式国内质量分）。 */
    val minSamplesForScore: Int = 5,

    // —— 推荐等级阈值（任务书 §6 初始建议，可调）——
    val preliminaryMinSamples: Int = 5,
    val trustedMinSamples: Int = 20,
    val stableMinSamples: Int = 30,
    val stableMinPeriods: Int = 2,
    /** "稳定推荐"还要求至少这么多独立用户：一个人测 30 次不算稳定。 */
    val stableMinUsers: Int = 3,

    // —— 置信度参照值 ——
    val referenceSamples: Double = 30.0,
    val referenceUsers: Double = 10.0,

    // —— 归一化参照 ——
    /** 好延迟：100ms 及以下记满分。 */
    val goodLatencyMs: Double = 100.0,
    /** 坏延迟：1000ms 及以上记 0 分。 */
    val badLatencyMs: Double = 1000.0,
    /** 速度为 0 分线（字节/秒）。 */
    val zeroSpeedBytesPerSec: Double = 200_000.0,
    /** 速度满分线（字节/秒）。 */
    val fullSpeedBytesPerSec: Double = 5_000_000.0
) {
    init {
        require(successWeight > 0 && stabilityWeight > 0 && latencyWeight > 0 && speedWeight > 0) {
            "all component weights must be positive"
        }
        require(halfLifeDays > 0) { "halfLifeDays must be positive" }
        require(dedupWindowHours > 0) { "dedupWindowHours must be positive" }
        require(badLatencyMs > goodLatencyMs) { "badLatencyMs must exceed goodLatencyMs" }
        require(fullSpeedBytesPerSec > zeroSpeedBytesPerSec) {
            "fullSpeedBytesPerSec must exceed zeroSpeedBytesPerSec"
        }
    }
}

/** 各维度得分，范围 0..1；null 表示"该维度无数据"，不是 0 分。 */
data class ComponentScores(
    /** 成功率下界（Wilson）。 */
    val success: Double?,
    /** 稳定性：1 / (1 + 变异系数)。 */
    val stability: Double?,
    /** 代理延迟得分。 */
    val latency: Double?,
    /** 下载速度得分。 */
    val speed: Double?
)

/**
 * 一次质量评估结果。
 *
 * [score] 为 null 时表示**样本不足，不生成正式分数**——UI 必须显示"数据不足"，
 * 不得显示 0 分或任何看似精确的数值。
 */
data class ScoreResult(
    val scope: ScoreScope,
    val score: Double?,
    val components: ComponentScores,
    /** 去重后的有效样本条数。 */
    val sampleCount: Int,
    /** 独立用户数。同一用户重复提交不会增加此值。 */
    val uniqueUserCount: Int,
    /** 经过时间衰减折算后的有效样本数。 */
    val effectiveSampleCount: Double,
    /** 可信度 0..1。 */
    val confidence: Double,
    /** 平均新鲜度 0..1。 */
    val freshness: Double,
    /** 覆盖的不同日期数（用于判定"多个时间段"）。 */
    val periodCount: Int,
    val level: QualityLevel,
    /**
     * 加权平均代理延迟（ms）。null = 没有代理延迟样本。
     *
     * 排序要用它，而不是 [score]：样本不足 5 条时 score 为 null，
     * 但"本机测过一次、延迟 80ms"依然是有效的排序依据。
     */
    val meanLatencyMs: Double? = null,
    /** 加权平均下载速度（字节/秒）。null = 没有测速样本。 */
    val meanSpeedBytesPerSec: Double? = null
) {
    val hasEnoughData: Boolean get() = score != null
}

/**
 * 归约后的统计量。**原始样本与分析服务端下发的聚合值是两种输入，一种计算。**
 *
 * 为什么要有这一层：如果"客户端逐条算"和"服务端聚合后客户端再算"各写一套公式，
 * 两边一定会漂移，同一个节点在两台手机上得出不同分数，且无法判断谁对。
 * 归约到这七个量之后，下游（Wilson / 归一化 / 等级 / 置信度）只有一条代码路径。
 */
internal data class ReducedStats(
    val sampleCount: Int,
    val successCount: Int,
    val uniqueUserCount: Int,
    /** 成功次数（可为小数，时间衰减后仍是实数）。 */
    val successWeighted: Double,
    /** 有效样本总数（时间衰减后）。 */
    val totalWeight: Double,
    val freshness: Double,
    val periodCount: Int,
    val latencyMeanMs: Double? = null,
    val latencyVarianceMs2: Double? = null,
    val speedMeanBytesPerSec: Double? = null
)

/**
 * 三套质量分的统一计算入口。
 *
 * 铁律（任务书 §5、§12 数据测试项）：
 * 1. 海外探测数据**不能**出现在这里的任何输入中 —— 本类只接受用户样本或用户样本的聚合值。
 * 2. Domestic 只吃 MAINLAND 样本；Overseas 只吃指定海外地区样本；两者互不影响。
 * 3. Local 只吃本机样本，结果不得外推为其他用户的结论。
 * 4. 某维度缺失时权重重归一化，绝不以 0 分顶替（否则好节点被冤枉）。
 * 5. 未声明地区（Region.UNKNOWN）的样本不进任何地区分，也不进地区聚合。
 */
class QualityScorer(private val config: ScoringConfig = ScoringConfig()) {

    fun evaluate(
        samples: List<QualitySample>,
        scope: ScoreScope,
        nowMillis: Long
    ): ScoreResult {
        val scoped = samples.filter { matches(it, scope) }
        val deduped = dedupe(scoped)
        if (deduped.isEmpty()) return emptyResult(scope)

        val halfLifeMillis = (config.halfLifeDays * DAY_MILLIS).toLong()
        val weights = deduped.map { Freshness.weight(nowMillis - it.testTimeMillis, halfLifeMillis) }

        val latencyPairs = deduped.indices
            .mapNotNull { i -> deduped[i].proxyLatencyMs?.let { it.toDouble() to weights[i] } }
        val meanLatency = weightedMean(latencyPairs)
        // 稳定性需要至少 2 个代理延迟样本才能算离散度。
        val variance = if (latencyPairs.size >= 2 && meanLatency != null) {
            weightedVariance(latencyPairs, meanLatency)
        } else null

        val speedPairs = deduped.indices
            .mapNotNull { i -> deduped[i].downloadBytesPerSec?.let { it.toDouble() to weights[i] } }

        val nEff = weights.sum()
        val stats = ReducedStats(
            sampleCount = deduped.size,
            successCount = deduped.count { it.connectionSuccess },
            uniqueUserCount = deduped.map { it.anonymousUserId }.distinct().size,
            successWeighted = deduped.indices.sumOf { if (deduped[it].connectionSuccess) weights[it] else 0.0 },
            totalWeight = nEff,
            freshness = if (nEff > 0.0) weights.sumOf { it * it } / nEff else 0.0,
            periodCount = deduped.map { it.testTimeMillis / DAY_MILLIS }.distinct().size,
            latencyMeanMs = meanLatency,
            latencyVarianceMs2 = variance,
            speedMeanBytesPerSec = weightedMean(speedPairs)
        )
        return finish(stats, scope)
    }

    /**
     * 从服务端聚合值计算分数（国内 / 海外分的主要来源）。
     *
     * 与 [evaluate] 走完全相同的下游计算，区别只在"如何归约"：
     * 这里没有逐条样本，只有服务端已经统计好的 n / ok / users / 方差。
     *
     * 时间衰减用 [AggregateStat.lastSampleAtMillis]：聚合值只有一个时间戳，
     * 无法像逐条样本那样各自衰减。这也意味着"很久没有新样本"的聚合会整体降权，
     * 这正是我们要的行为——过期的地区统计不该继续支撑"当前推荐"。
     */
    fun evaluateAggregate(
        stat: AggregateStat,
        scope: ScoreScope,
        nowMillis: Long
    ): ScoreResult {
        val halfLifeMillis = (config.halfLifeDays * DAY_MILLIS).toLong()
        val weight = Freshness.weight(nowMillis - stat.lastSampleAtMillis, halfLifeMillis)

        val stats = ReducedStats(
            sampleCount = stat.sampleCount,
            successCount = stat.successCount,
            uniqueUserCount = stat.uniqueUsers,
            successWeighted = stat.successCount * weight,
            totalWeight = stat.sampleCount * weight,
            // 聚合值只有一个时间点，平均新鲜度就是它自身的衰减权重
            freshness = weight,
            periodCount = stat.periodCount,
            latencyMeanMs = stat.latencyMeanMs,
            latencyVarianceMs2 = stat.latencyStdDevMs?.let { it * it },
            speedMeanBytesPerSec = stat.speedMeanBytesPerSec
        )
        return finish(stats, scope)
    }

    // —— 内部 ——

    private fun finish(stats: ReducedStats, scope: ScoreScope): ScoreResult {
        val success = if (stats.totalWeight > 0.0) {
            Wilson.lowerBound(stats.successWeighted, stats.totalWeight)
        } else null

        val meanLatency = stats.latencyMeanMs
        val latency = meanLatency?.let { normalizeLatency(it) }

        val stability = if (
            stats.latencyVarianceMs2 != null && meanLatency != null && meanLatency > 0.0
        ) {
            val cv = Math.sqrt(stats.latencyVarianceMs2) / meanLatency
            1.0 / (1.0 + cv)
        } else null

        val speed = stats.speedMeanBytesPerSec?.let { normalizeSpeed(it) }
        val components = ComponentScores(success, stability, latency, speed)

        val score = if (stats.sampleCount >= config.minSamplesForScore) {
            val available = listOfNotNull(
                success?.let { it to config.successWeight },
                stability?.let { it to config.stabilityWeight },
                latency?.let { it to config.latencyWeight },
                speed?.let { it to config.speedWeight }
            )
            val totalWeight = available.sumOf { it.second }
            if (totalWeight <= 0.0) null
            else available.sumOf { it.first * it.second } / totalWeight
        } else null

        val confidence = (
            0.6 * (stats.totalWeight / config.referenceSamples).coerceIn(0.0, 1.0) +
                0.3 * (stats.uniqueUserCount.toDouble() / config.referenceUsers).coerceIn(0.0, 1.0) +
                0.1 * stats.freshness
            ).coerceIn(0.0, 1.0)

        return ScoreResult(
            scope = scope,
            score = score,
            components = components,
            sampleCount = stats.sampleCount,
            uniqueUserCount = stats.uniqueUserCount,
            effectiveSampleCount = stats.totalWeight,
            confidence = confidence,
            freshness = stats.freshness,
            periodCount = stats.periodCount,
            level = QualityLevelResolver.resolve(
                scope = scope,
                sampleCount = stats.sampleCount,
                uniqueUserCount = stats.uniqueUserCount,
                periodCount = stats.periodCount,
                successCount = stats.successCount,
                config = config
            ),
            meanLatencyMs = meanLatency,
            meanSpeedBytesPerSec = stats.speedMeanBytesPerSec
        )
    }

    private fun emptyResult(scope: ScoreScope): ScoreResult = ScoreResult(
        scope = scope,
        score = null,
        components = ComponentScores(null, null, null, null),
        sampleCount = 0,
        uniqueUserCount = 0,
        effectiveSampleCount = 0.0,
        confidence = 0.0,
        freshness = 0.0,
        periodCount = 0,
        level = emptyLevel(scope)
    )

    private fun matches(sample: QualitySample, scope: ScoreScope): Boolean = when (scope) {
        is ScoreScope.Domestic ->
            sample.source == SampleSource.CROWD && sample.region.isDomestic

        is ScoreScope.Overseas ->
            sample.source == SampleSource.CROWD &&
                sample.region.isDeclared &&
                !sample.region.isDomestic &&
                sample.region == scope.region

        is ScoreScope.Local ->
            sample.source == SampleSource.LOCAL
    }

    /**
     * 去重：同一用户在同一时间窗口内只保留最新一条。
     *
     * 这解决任务书 §6 的"同一用户短时间内重复提交大量结果，不能被视为大量独立用户"。
     * 注意跨窗口的多轮样本会被保留，用于稳定性计算。
     */
    private fun dedupe(samples: List<QualitySample>): List<QualitySample> {
        val windowMillis = config.dedupWindowHours * 3_600_000L
        return samples
            .groupBy { it.anonymousUserId to it.testTimeMillis / windowMillis }
            .mapNotNull { (_, group) -> group.maxByOrNull { it.testTimeMillis } }
            .sortedBy { it.testTimeMillis }
    }

    private fun weightedMean(pairs: List<Pair<Double, Double>>): Double? {
        val totalWeight = pairs.sumOf { it.second }
        if (pairs.isEmpty() || totalWeight <= 0.0) return null
        return pairs.sumOf { it.first * it.second } / totalWeight
    }

    private fun weightedVariance(pairs: List<Pair<Double, Double>>, mean: Double): Double {
        val totalWeight = pairs.sumOf { it.second }
        if (totalWeight <= 0.0) return 0.0
        return pairs.sumOf { it.second * (it.first - mean) * (it.first - mean) } / totalWeight
    }

    /** 100ms 及以下 = 1 分；1000ms 及以上 = 0 分；中间线性。 */
    private fun normalizeLatency(ms: Double): Double =
        ((config.badLatencyMs - ms) / (config.badLatencyMs - config.goodLatencyMs)).coerceIn(0.0, 1.0)

    /** 200KB/s 及以下 = 0 分；5MB/s 及以上 = 1 分；中间线性。 */
    private fun normalizeSpeed(bytesPerSec: Double): Double =
        ((bytesPerSec - config.zeroSpeedBytesPerSec) /
            (config.fullSpeedBytesPerSec - config.zeroSpeedBytesPerSec)).coerceIn(0.0, 1.0)

    private fun emptyLevel(scope: ScoreScope): QualityLevel = when (scope) {
        is ScoreScope.Domestic -> QualityLevel.INSUFFICIENT
        else -> QualityLevel.UNTESTED
    }

    private companion object {
        const val DAY_MILLIS = 86_400_000L
    }
}
