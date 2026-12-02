package io.github.bob0098.nodepick.domain.privacy

import io.github.bob0098.nodepick.domain.model.QualitySample
import io.github.bob0098.nodepick.domain.model.UserProfile

/**
 * 「这条样本能不能上传」的唯一判定点。
 *
 * 之所以要单独成对象并逐条返回拒绝原因，而不是在 UI 里写 `if (consent)`：
 * 隐私要求是多条件的（同意 + 地区已声明 + 地区一致 + 有令牌），
 * 散落在各处时，任何一处漏判都会导致"用户没同意却上传了"这类不可挽回的事故。
 * 集中在这里，才能被单测逐条锁死。
 */
object FeedbackPolicy {

    /** 当前隐私条款版本。条款实质变化时必须 +1，旧授权自动失效。 */
    const val REQUIRED_CONSENT_VERSION: Int = 1

    enum class DenialReason(val message: String) {
        NO_CONSENT("用户未授权上传"),
        CONSENT_OUTDATED("授权版本过期，需重新确认"),
        REGION_UNDECLARED("样本未声明地区，无法归类"),
        REGION_MISMATCH("样本地区与用户已声明地区不一致"),
        NO_CONTRIBUTOR_TOKEN("未取得匿名贡献令牌")
    }

    sealed class Decision {
        data object Allowed : Decision()
        data class Denied(val reason: DenialReason) : Decision()
    }

    fun decide(profile: UserProfile, sample: QualitySample): Decision = when {
        !profile.feedbackConsent -> Decision.Denied(DenialReason.NO_CONSENT)
        profile.consentVersion < REQUIRED_CONSENT_VERSION ->
            Decision.Denied(DenialReason.CONSENT_OUTDATED)

        !sample.region.isDeclared -> Decision.Denied(DenialReason.REGION_UNDECLARED)
        profile.region == null || profile.region != sample.region ->
            Decision.Denied(DenialReason.REGION_MISMATCH)

        profile.contributorToken.isNullOrBlank() ->
            Decision.Denied(DenialReason.NO_CONTRIBUTOR_TOKEN)

        else -> Decision.Allowed
    }

    fun isAllowed(profile: UserProfile, sample: QualitySample): Boolean =
        decide(profile, sample) is Decision.Allowed
}
