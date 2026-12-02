package io.github.bob0098.nodepick.data

import io.github.bob0098.nodepick.domain.model.Region
import io.github.bob0098.nodepick.domain.ranking.Audience
import io.github.bob0098.nodepick.domain.ranking.NodeRanking
import io.github.bob0098.nodepick.domain.ranking.RankedSection
import io.github.bob0098.nodepick.domain.ranking.RegionalRecommendation
import io.github.bob0098.nodepick.probe.ProbeImporter
import io.github.bob0098.nodepick.subscription.ImportReport
import io.github.bob0098.nodepick.subscription.SubscriptionFetcher

/**
 * 节点库的对外门面：同步节点、同步检测结果、同步地区聚合、给出排序。
 *
 * 存在的意义是把"四步走"的顺序固定下来，避免 UI 层各自拼装：
 * 先有节点 → 才能导入需要匹配的检测/聚合结果 → 才有排序与推荐。
 * 顺序颠倒的结果是：其他数据全被当作"对不上"丢掉，看起来像"池子没数据"。
 */
class NodeCatalog(
    private val repository: NodeRepository,
    private val fetcher: SubscriptionFetcher,
    private val clock: () -> Long = System::currentTimeMillis
) {

    /** 同步内置订阅源。返回每个源的成败明细，供 UI 解释"为什么节点数变了"。 */
    suspend fun syncNodes(): ImportReport = repository.syncBuiltin()

    /**
     * 同步海外基础检测结果。
     *
     * 抓取失败返回空报告（total=0），而不是抛异常：这只是一层辅助数据，
     * 拉不到不该让整个"更新节点"操作显示为失败。
     */
    suspend fun syncProbes(): ProbeImporter.Report {
        val json = fetcher.fetchOrNull(PoolEndpoints.NODECHECK)
            ?: return ProbeImporter.empty(clock())
        return repository.importProbes(json, clock())
    }

    /**
     * 同步地区质量聚合。
     *
     * 返回 null 表示"没有可用数据"：可能是文件尚未发布（当前即是如此），
     * 也可能是格式不兼容。两种情况都不应让同步整体失败 —— 国内分保持"数据不足"，
     * 而不是把海外检测结果拿来凑数。
     */
    suspend fun syncCrowdQuality(): NodeRepository.CrowdImport? {
        val json = fetcher.fetchOrNull(PoolEndpoints.CROWD_AGGREGATE) ?: return null
        return repository.applyCrowdAggregate(json, clock())
    }

    /** 一次性同步（节点 → 检测 → 地区聚合）。UI 的"更新节点"按钮应当调用这个。 */
    suspend fun syncAll(): SyncSummary {
        val nodes = syncNodes()
        val probes = syncProbes()
        val crowd = syncCrowdQuality()
        return SyncSummary(nodes, probes, crowd)
    }

    /** 当前分区排序结果（本机优选 / 基础检测通过 / 未检测 / 未通过 / 本机失败）。 */
    suspend fun ranking(): List<RankedSection> =
        NodeRanking.rank(
            nodes = repository.listEnabled(),
            localScores = repository.localScores(),
            probeOk = repository.latestProbeOk()
        )

    /** 国内推荐列表（只含已获得国内验证的节点）。 */
    suspend fun domesticRecommendations(): List<RegionalRecommendation.Ranked> =
        RegionalRecommendation.rank(
            nodes = repository.listEnabled(),
            scores = repository.domesticScores(clock()),
            audience = Audience.DOMESTIC
        )

    /** 指定海外地区的推荐列表。 */
    suspend fun overseasRecommendations(region: Region): List<RegionalRecommendation.Ranked> =
        RegionalRecommendation.rank(
            nodes = repository.listEnabled(),
            scores = repository.overseasScores(region, clock()),
            audience = Audience.OVERSEAS
        )

    data class SyncSummary(
        val nodes: ImportReport,
        val probes: ProbeImporter.Report,
        val crowd: NodeRepository.CrowdImport? = null
    ) {
        fun summary(): String = buildString {
            append(nodes.summary())
            append("；")
            append(probes.summary())
            append("；")
            append(crowd?.write?.summary() ?: "无地区聚合数据")
        }
    }
}
