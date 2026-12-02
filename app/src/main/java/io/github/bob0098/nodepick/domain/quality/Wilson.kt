package io.github.bob0098.nodepick.domain.quality

import kotlin.math.sqrt

/**
 * Wilson 得分区间下界。
 *
 * 解决的问题（任务书 §5.4）：一个节点只成功测试 1 次，不能显示 100% 成功率。
 * Wilson 下界在样本少时给出保守值，样本增多才逼近真实成功率。
 *
 * 本实现支持**加权实数样本**（successes / total 可为小数），
 * 这样时间衰减后的有效样本数可以直接参与计算，而不必先人为取整。
 * 公式对实数同样成立（代数形式与整数版一致）。
 */
object Wilson {

    /** 95% 置信水平对应的 z 值。 */
    const val Z_95: Double = 1.96

    fun lowerBound(successes: Double, total: Double, z: Double = Z_95): Double {
        if (total <= 0.0) return 0.0
        val p = (successes / total).coerceIn(0.0, 1.0)
        val z2 = z * z
        val denominator = 1.0 + z2 / total
        val centre = p + z2 / (2.0 * total)
        val margin = z * sqrt((p * (1.0 - p) + z2 / (4.0 * total)) / total)
        return ((centre - margin) / denominator).coerceIn(0.0, 1.0)
    }
}

/**
 * 数据新鲜度衰减（半衰期模型）。
 *
 * weight = 0.5 ^ (age / halfLife)
 * 7 天半衰期含义：一周前的样本只剩一半权重，两周前剩四分之一。
 */
object Freshness {

    fun weight(ageMillis: Long, halfLifeMillis: Long): Double {
        if (ageMillis <= 0L) return 1.0
        if (halfLifeMillis <= 0L) return 0.0
        return Math.pow(0.5, ageMillis.toDouble() / halfLifeMillis.toDouble())
    }
}
