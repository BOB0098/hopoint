package io.github.bob0098.nodepick.data

import io.github.bob0098.nodepick.domain.ranking.NodeRanking
import io.github.bob0098.nodepick.domain.ranking.RankedSection
import io.github.bob0098.nodepick.probe.ProbeImporter
import io.github.bob0098.nodepick.subscription.ImportReport
import io.github.bob0098.nodepick.subscription.SubscriptionFetcher

/**
 * 节点库的对外门面：同步节点、同步检测结果、给出排序。
 *
 * 存在的意义是把"三步走"的顺序固定下来，避免 UI 层各自拼装：
 * 先有节点 → 才能导入需要匹配的检测结果 → 才有排序。
 * 顺序颠倒的结果是：检测数据全被当作"对不上"丢掉，看起来像"池子没数据"。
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

    /** 一次性同步（节点 → 检测）。UI 的"更新节点"按钮应当调用这个。 */
    suspend fun syncAll(): SyncSummary {
        val nodes = syncNodes()
        val probes = syncProbes()
        return SyncSummary(nodes, probes)
    }

    /** 当前分区排序结果（本机优选 / 基础检测通过 / 未检测 / 未通过 / 本机失败）。 */
    suspend fun ranking(): List<RankedSection> =
        NodeRanking.rank(
            nodes = repository.listEnabled(),
            localScores = repository.localScores(),
            probeOk = repository.latestProbeOk()
        )

    data class SyncSummary(
        val nodes: ImportReport,
        val probes: ProbeImporter.Report
    ) {
        fun summary(): String = "${nodes.summary()}；${probes.summary()}"
    }
}
