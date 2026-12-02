package io.github.bob0098.nodepick.domain.ranking

import io.github.bob0098.nodepick.data.db.NodeEntity
import io.github.bob0098.nodepick.domain.model.QualityLevel
import io.github.bob0098.nodepick.domain.quality.ScoreResult

/** 推荐视角。决定"哪个等级才算推荐"，不改变分数本身。 */
enum class Audience { DOMESTIC, OVERSEAS }

/**
 * 地区推荐的过滤与排序（任务书 §7、§10「国内推荐 / 海外地区节点」）。
 *
 * 与 [NodeRanking] 的分工：
 * - [NodeRanking] 回答"这个节点属于哪一档"（含未检测、失败，全部保留）
 * - 本类回答"在已获得地区验证的节点里，谁排前面"（只收有推荐资格者）
 *
 * 硬规则：**没有地区数据的节点一律不进推荐列表**。
 * 推荐列表里出现一个"尚未验证"的节点，用户就会以为它被验证过了。
 */
object RegionalRecommendation {

    data class Ranked(val node: NodeEntity, val score: ScoreResult)

    private val DOMESTIC_POSITIVE = setOf(
        QualityLevel.PRELIMINARY,
        QualityLevel.TRUSTED,
        QualityLevel.STABLE_RECOMMEND
    )

    fun qualifies(level: QualityLevel, audience: Audience): Boolean = when (audience) {
        Audience.DOMESTIC -> level in DOMESTIC_POSITIVE
        // 海外只要求"该地区有真实连接记录"，不做等级递进：
        // 海外样本天然稀疏，再分层只会让大多数地区永远没有推荐。
        Audience.OVERSEAS -> level == QualityLevel.OVERSEAS_VERIFIED
    }

    /**
     * @param scores key = nodeId，且**必须是对应视角的那一套分数**
     *   （国内传 domesticScores，海外传 overseasScores(region)）。
     *   传错套是调用方的问题，本类没有能力识别，因此查询接口按 scopeKey 物理隔离。
     */
    fun rank(
        nodes: List<NodeEntity>,
        scores: Map<String, ScoreResult>,
        audience: Audience
    ): List<Ranked> = nodes.asSequence()
        .filter { it.enabled }
        .mapNotNull { node ->
            val score = scores[node.nodeId] ?: return@mapNotNull null
            if (!qualifies(score.level, audience)) return@mapNotNull null
            Ranked(node, score)
        }
        .sortedWith(comparator())
        .toList()

    /**
     * 排序：等级 → 分数 → 可信度 → 延迟 → 名称。
     *
     * 先按等级而不是直接按分数，是因为 30 个样本的 0.72 分和三千万样本的 0.72 分
     * 不是一回事；等级已经把样本量与独立性纳入判定，比裸分数更能代表"可信"。
     */
    private fun comparator(): Comparator<Ranked> =
        compareByDescending<Ranked> { levelRank(it.score.level) }
            .thenByDescending { it.score.score ?: -1.0 }
            .thenByDescending { it.score.confidence }
            .thenBy { it.score.meanLatencyMs ?: Double.MAX_VALUE }
            .thenBy { it.node.name }
            .thenBy { it.node.nodeId }

    private fun levelRank(level: QualityLevel): Int = when (level) {
        QualityLevel.STABLE_RECOMMEND -> 3
        QualityLevel.TRUSTED -> 2
        QualityLevel.PRELIMINARY -> 1
        QualityLevel.OVERSEAS_VERIFIED -> 1
        else -> 0
    }
}
