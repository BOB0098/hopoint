package io.github.bob0098.nodepick.data

import io.github.bob0098.nodepick.crowd.CrowdAggregateParser
import io.github.bob0098.nodepick.crowd.CrowdQualityAggregator
import io.github.bob0098.nodepick.data.db.NodeDao
import io.github.bob0098.nodepick.data.db.NodeEntity
import io.github.bob0098.nodepick.data.db.ProbeDao
import io.github.bob0098.nodepick.data.db.QualityDao
import io.github.bob0098.nodepick.data.db.SampleMappers.toScoreResult
import io.github.bob0098.nodepick.domain.model.Region
import io.github.bob0098.nodepick.domain.model.ScopeKeys
import io.github.bob0098.nodepick.domain.quality.ScoreResult
import io.github.bob0098.nodepick.probe.ProbeImporter
import io.github.bob0098.nodepick.subscription.BuiltinSources
import io.github.bob0098.nodepick.subscription.ImportReport
import io.github.bob0098.nodepick.subscription.NodeImporter

/**
 * 节点库的落库入口。
 *
 * 只做「持久化」这一件事，所有判断逻辑都在 [NodeImporter] / [ProbeImporter] /
 * [CrowdQualityAggregator] 里，这样那几块能在 JVM 上单测，这里只剩不易出错的胶水代码。
 */
class NodeRepository(
    private val nodeDao: NodeDao,
    private val probeDao: ProbeDao,
    private val qualityDao: QualityDao,
    private val importer: NodeImporter
) {

    private val crowdAggregator = CrowdQualityAggregator(
        knownNodeIds = { nodeDao.loadSeen().mapTo(HashSet()) { it.nodeId } },
        save = { snapshots -> qualityDao.upsertAll(snapshots) },
        clearCrowd = { qualityDao.deleteAllExceptScope(ScopeKeys.LOCAL) }
    )

    /**
     * 同步内置源。
     *
     * 保留已有的 firstSeenAt：节点"第一次见到的时间"是数据可信度的一部分，
     * 每次同步都刷成 now 会让所有节点看起来都是新节点。
     */
    suspend fun syncBuiltin(): ImportReport {
        val report = importer.import(BuiltinSources.ALL)
        if (report.nodes.isEmpty()) return report

        val seen = nodeDao.loadSeen().associate { it.nodeId to it.firstSeenAt }
        val merged = report.nodes.map { node ->
            val first = seen[node.nodeId]
            if (first == null) node else node.copy(firstSeenAt = first)
        }
        nodeDao.upsertAll(merged)
        return report
    }

    /** 全部启用节点（排序输入）。 */
    suspend fun listEnabled(): List<NodeEntity> = nodeDao.listEnabled()

    /** 导入海外基础检测结果。只导入能和本机节点对上的记录。 */
    suspend fun importProbes(json: String, now: Long): ProbeImporter.Report {
        val known = nodeDao.loadSeen().mapTo(HashSet()) { it.nodeId }
        val report = ProbeImporter.parse(json, known, now)
        if (report.results.isNotEmpty()) probeDao.upsertAll(report.results)
        return report
    }

    /**
     * 导入地区质量聚合。
     *
     * 返回 null 表示整份文件不可用（格式不兼容 / JSON 损坏）。
     * 注意：即使 [CrowdAggregateParser.Result.aggregate] 非空，也可能一个节点都写不进去
     * （本机没有对应节点），报告里的 considered / written 会如实反映。
     */
    suspend fun applyCrowdAggregate(json: String, now: Long): CrowdImport? {
        val parsed = CrowdAggregateParser.parse(json)
        val aggregate = parsed.aggregate ?: return null
        val report = crowdAggregator.apply(aggregate, now)
        return CrowdImport(parsed, report)
    }

    suspend fun clearCrowdScores() = crowdAggregator.clearCrowdScores()

    /** 本机质量分（用于排序）。key = nodeId。 */
    suspend fun localScores(): Map<String, ScoreResult> =
        qualityDao.loadByScope(ScopeKeys.LOCAL).mapNotNull { snapshot ->
            snapshot.toScoreResult()?.let { snapshot.nodeId to it }
        }.toMap()

    /**
     * 国内质量分。key = nodeId。
     *
     * 只读 domestic 分区，且只取最近算过的快照——过期条目自然消失，
     * 不需要"删除再重建"这种一旦中断就丢数据的操作。
     */
    suspend fun domesticScores(now: Long): Map<String, ScoreResult> =
        qualityDao.loadFreshByScope(ScopeKeys.DOMESTIC, now - CROWD_FRESH_WINDOW)
            .mapNotNull { snapshot -> snapshot.toScoreResult()?.let { snapshot.nodeId to it } }
            .toMap()

    /** 指定海外地区的质量分。key = nodeId。 */
    suspend fun overseasScores(region: Region, now: Long): Map<String, ScoreResult> =
        qualityDao.loadFreshByScope(ScopeKeys.overseas(region), now - CROWD_FRESH_WINDOW)
            .mapNotNull { snapshot -> snapshot.toScoreResult()?.let { snapshot.nodeId to it } }
            .toMap()

    /** 最近一次海外基础检测是否通过。key = nodeId。 */
    suspend fun latestProbeOk(): Map<String, Boolean> =
        probeDao.latestPerNode().associate { it.nodeId to it.probeSuccess }

    data class CrowdImport(
        val parse: CrowdAggregateParser.Result,
        val write: CrowdQualityAggregator.Report
    )

    private companion object {
        const val DAY_MILLIS = 86_400_000L
        val CROWD_FRESH_WINDOW: Long = CrowdQualityAggregator.MAX_AGE_DAYS * DAY_MILLIS
    }
}
