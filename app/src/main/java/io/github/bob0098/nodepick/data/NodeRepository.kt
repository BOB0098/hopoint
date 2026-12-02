package io.github.bob0098.nodepick.data

import io.github.bob0098.nodepick.data.db.NodeDao
import io.github.bob0098.nodepick.data.db.NodeEntity
import io.github.bob0098.nodepick.data.db.ProbeDao
import io.github.bob0098.nodepick.data.db.QualityDao
import io.github.bob0098.nodepick.data.db.SampleMappers.toScoreResult
import io.github.bob0098.nodepick.domain.model.ScopeKeys
import io.github.bob0098.nodepick.domain.quality.ScoreResult
import io.github.bob0098.nodepick.probe.ProbeImporter
import io.github.bob0098.nodepick.subscription.BuiltinSources
import io.github.bob0098.nodepick.subscription.ImportReport
import io.github.bob0098.nodepick.subscription.NodeImporter

/**
 * 节点库的落库入口。
 *
 * 只做「持久化」这一件事，所有判断逻辑都在 [NodeImporter] / [ProbeImporter] 里，
 * 这样那两块能在 JVM 上单测，这里只剩不易出错的胶水代码。
 */
class NodeRepository(
    private val nodeDao: NodeDao,
    private val probeDao: ProbeDao,
    private val qualityDao: QualityDao,
    private val importer: NodeImporter
) {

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

    /** 本机质量分（用于排序）。key = nodeId。 */
    suspend fun localScores(): Map<String, ScoreResult> =
        qualityDao.loadByScope(ScopeKeys.LOCAL).mapNotNull { snapshot ->
            snapshot.toScoreResult()?.let { snapshot.nodeId to it }
        }.toMap()

    /** 最近一次海外基础检测是否通过。key = nodeId。 */
    suspend fun latestProbeOk(): Map<String, Boolean> =
        probeDao.latestPerNode().associate { it.nodeId to it.probeSuccess }
}
