package io.github.bob0098.nodepick.domain.quality

import io.github.bob0098.nodepick.domain.model.QualityLevel
import io.github.bob0098.nodepick.domain.model.ScoreScope

/**
 * 样本量 → 推荐等级。
 *
 * 与任务书 §6 表格严格对应。三条不可违反的规则：
 * 1. 样本不足一律 INSUFFICIENT，不生成正式分数、不显示"稳定/低延迟/高速"。
 * 2. 样本够但**时段不覆盖**，最高只到 TRUSTED，不给 STABLE_RECOMMEND
 *    （"覆盖多个时间段"是稳定推荐的硬条件，不能被样本量替代）。
 * 3. 海外样本只能得到 OVERSEAS_VERIFIED，永远不会产生任何国内等级。
 */
object QualityLevelResolver {

    fun resolve(
        scope: ScoreScope,
        sampleCount: Int,
        uniqueUserCount: Int,
        periodCount: Int,
        successCount: Int,
        config: ScoringConfig
    ): QualityLevel = when (scope) {
        is ScoreScope.Domestic -> when {
            sampleCount < config.preliminaryMinSamples -> QualityLevel.INSUFFICIENT
            sampleCount < config.trustedMinSamples -> QualityLevel.PRELIMINARY
            sampleCount < config.stableMinSamples -> QualityLevel.TRUSTED
            uniqueUserCount >= config.stableMinUsers && periodCount >= config.stableMinPeriods ->
                QualityLevel.STABLE_RECOMMEND
            // 样本量够，但独立用户不足或时段不覆盖：最高只到可信评价。
            else -> QualityLevel.TRUSTED
        }

        is ScoreScope.Overseas ->
            if (sampleCount >= 1) QualityLevel.OVERSEAS_VERIFIED else QualityLevel.UNTESTED

        is ScoreScope.Local -> when {
            sampleCount < 1 -> QualityLevel.UNTESTED
            sampleCount >= 3 && successCount == sampleCount && periodCount >= 2 ->
                QualityLevel.LOCAL_STABLE

            successCount >= 1 -> QualityLevel.LOCAL_VERIFIED
            // 本机全部失败：不给正面等级。调用方应展示失败信息，而不是"未检测"以外的结论。
            else -> QualityLevel.UNTESTED
        }
    }
}
