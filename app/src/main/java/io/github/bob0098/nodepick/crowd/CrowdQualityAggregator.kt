package io.github.bob0098.nodepick.crowd

import io.github.bob0098.nodepick.data.db.QualitySnapshotEntity
import io.github.bob0098.nodepick.data.db.SampleMappers.toSnapshotEntity
import io.github.bob0098.nodepick.domain.model.Region
import io.github.bob0098.nodepick.domain.model.ScoreScope
import io.github.bob0098.nodepick.domain.quality.CrowdAggregate
import io.github.bob0098.nodepick.domain.quality.QualityScorer

/**
 * 把地区聚合值算成质量快照并落库。
 *
 * 三条边界：
 * 1. **只处理本机已有的节点**。聚合文件是全网视角，客户端只关心自己列表里的那些，
 *    否则会往库里写一堆永远展示不到、也连不上的指纹。
 * 2. **国内分与海外分互不影响**。同一个节点在 MAINLAND 与 EUROPE 各有一条统计，
 *    分别写成 `domestic` 与 `overseas:EUROPE` 两条快照，永不合并且互相加权。
 * 3. **过期数据不冒充当前数据**。聚合值的最近样本超过 [MAX_AGE_DAYS] 天，直接跳过。
 */
class CrowdQualityAggregator(
    /** 本机已有节点的指纹集合。用函数而不是 DAO，让本类不依赖 Room，可直接单测。 */
    private val knownNodeIds: suspend () -> Set<String>,
    private val save: suspend (List<QualitySnapshotEntity>) -> Unit,
    /** 清除地区快照（保留本机分）。 */
    private val clearCrowd: suspend () -> Unit,
    private val scorer: QualityScorer = QualityScorer()
) {

    data class Report(
        val regionCount: Int,
        val considered: Int,
        val written: Int,
        val skippedUnknownNode: Int,
        val skippedExpired: Int,
        val generatedAtMillis: Long
    ) {
        fun summary(): String = buildString {
            append("地区聚合 $regionCount 个地区 / 处理 $considered 条 / 写入 $written 条")
            if (skippedUnknownNode > 0) append("；本机无此节点 $skippedUnknownNode")
            if (skippedExpired > 0) append("；已过期 $skippedExpired")
        }
    }

    suspend fun apply(aggregate: CrowdAggregate, now: Long): Report {
        val knownIds = knownNodeIds()
        val expiryCutoff = now - MAX_AGE_DAYS * DAY_MILLIS

        val snapshots = ArrayList<QualitySnapshotEntity>()
        var considered = 0
        var skippedUnknown = 0
        var skippedExpired = 0

        for ((region, statsByNode) in aggregate.regions) {
            val scope = scopeOf(region)
            for ((nodeId, stat) in statsByNode) {
                considered++
                if (nodeId !in knownIds) {
                    skippedUnknown++
                    continue
                }
                if (stat.lastSampleAtMillis < expiryCutoff) {
                    skippedExpired++
                    continue
                }
                snapshots += scorer.evaluateAggregate(stat, scope, now).toSnapshotEntity(nodeId, now)
            }
        }

        if (snapshots.isNotEmpty()) save(snapshots)

        return Report(
            regionCount = aggregate.regions.size,
            considered = considered,
            written = snapshots.size,
            skippedUnknownNode = skippedUnknown,
            skippedExpired = skippedExpired,
            generatedAtMillis = aggregate.generatedAtMillis
        )
    }

    /**
     * 清空地区快照（含海外各分区），保留本机分。
     *
     * 只在"用户明确要求清除地区数据"或"确认需要重置统计"时调用。
     * 正常同步**绝不**调用：一次下载失败就把地区数据删光，用户会误以为节点集体变差。
     */
    suspend fun clearCrowdScores() {
        clearCrowd()
    }

    private fun scopeOf(region: Region): ScoreScope =
        if (region.isDomestic) ScoreScope.Domestic else ScoreScope.Overseas(region)

    companion object {
        /** 聚合值的最大可接受年龄。超过即视为过期，不参与当前推荐。 */
        const val MAX_AGE_DAYS: Long = 21
        private const val DAY_MILLIS = 86_400_000L
    }
}
