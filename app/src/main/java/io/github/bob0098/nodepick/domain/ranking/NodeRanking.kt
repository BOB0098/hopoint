package io.github.bob0098.nodepick.domain.ranking

import io.github.bob0098.nodepick.data.db.NodeEntity
import io.github.bob0098.nodepick.domain.model.QualityLevel
import io.github.bob0098.nodepick.domain.quality.ScoreResult

/**
 * 分区。顺序即展示顺序，也就是任务书 §7 的推荐优先级。
 *
 * 注意 [PROBE_FAILED] 与 [LOCAL_FAILED] 都必须**保留在列表里**：
 * "不能因为数据不足或暂时失败就隐藏所有候选节点" —— 用户需要看到它们，只是排在最后。
 */
enum class RankSection(val title: String) {
    /** 本机实测通过（含多轮稳定）。当前设备上最可信的推荐。 */
    LOCAL_BEST("本机优选"),

    /** 海外基础检测通过，但本机还没测过。属于"可以试"的候选。 */
    PROBE_CANDIDATE("基础检测通过"),

    /** 完全没有数据。不判死，只标注未知。 */
    UNTESTED("尚未检测"),

    /** 海外探测点没通过。不代表国内不行，所以仍列出，只排序靠后。 */
    PROBE_FAILED("基础检测未通过"),

    /** 本机测过但全部失败。这是对当前设备最明确的负面证据。 */
    LOCAL_FAILED("本机多次失败")
}

data class RankedNode(
    val node: NodeEntity,
    val localScore: ScoreResult?,
    val probeOk: Boolean?,
    val section: RankSection
)

data class RankedSection(
    val section: RankSection,
    val nodes: List<RankedNode>
) {
    val title: String get() = section.title
    val size: Int get() = nodes.size
}

/**
 * 节点排序与分区（任务书 §7）。
 *
 * 设计原则：
 * 1. **本机证据优先**：当前设备真连通过的，排最前。
 * 2. **海外数据只做候选初筛**：probeOk 只能决定"归到候选区还是未通过区"，
 *    绝不参与本机分或国内分的排序权重。
 * 3. **不隐藏**：所有节点都会出现在某个分区里。
 * 4. **可解释**：每个节点为什么在这个区，由 section 直接回答，不用推断。
 *
 * 纯函数，无 Android/Room 依赖，可直接单测。
 */
object NodeRanking {

    fun rank(
        nodes: List<NodeEntity>,
        localScores: Map<String, ScoreResult> = emptyMap(),
        probeOk: Map<String, Boolean> = emptyMap()
    ): List<RankedSection> {
        val grouped = LinkedHashMap<RankSection, MutableList<RankedNode>>()
        for (section in RankSection.entries) grouped[section] = mutableListOf()

        for (node in nodes) {
            if (!node.enabled) continue
            val local = localScores[node.nodeId]
            val probe = probeOk[node.nodeId]
            val section = classify(local, probe)
            grouped.getValue(section).add(RankedNode(node, local, probe, section))
        }

        return RankSection.entries.map { section ->
            val list = grouped.getValue(section)
            RankedSection(section, sort(section, list))
        }
    }

    /** 分类规则集中在这里，便于审查"为什么这个节点被标成失败"。 */
    fun classify(local: ScoreResult?, probeOk: Boolean?): RankSection = when {
        local != null && local.level in POSITIVE_LOCAL -> RankSection.LOCAL_BEST
        local != null && local.sampleCount > 0 -> RankSection.LOCAL_FAILED
        probeOk == true -> RankSection.PROBE_CANDIDATE
        probeOk == false -> RankSection.PROBE_FAILED
        else -> RankSection.UNTESTED
    }

    private val POSITIVE_LOCAL = setOf(QualityLevel.LOCAL_VERIFIED, QualityLevel.LOCAL_STABLE)

    /**
     * 区内排序。
     *
     * 本机优选区按**实测延迟升序**（而不是分数）：样本少于 5 条时分数本来就是 null，
     * 但"这台手机上 80ms"依然是最直观的排序依据。
     * 分数只作为延迟相同时的次级依据。
     */
    private fun sort(section: RankSection, nodes: List<RankedNode>): List<RankedNode> {
        val comparator: Comparator<RankedNode> = when (section) {
            RankSection.LOCAL_BEST -> compareBy<RankedNode> { it.localScore?.meanLatencyMs ?: Double.MAX_VALUE }
                .thenByDescending { it.localScore?.score ?: -1.0 }
                .thenBy { it.node.name }

            else -> compareByDescending<RankedNode> { it.localScore?.score ?: -1.0 }
                .thenBy { it.localScore?.meanLatencyMs ?: Double.MAX_VALUE }
                .thenBy { it.node.name }
        }
        return nodes.sortedWith(comparator.thenBy { it.node.nodeId })
    }
}
