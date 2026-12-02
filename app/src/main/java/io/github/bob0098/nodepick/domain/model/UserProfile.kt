package io.github.bob0098.nodepick.domain.model

/**
 * 用户的自述信息与授权状态。
 *
 * **地区没有默认值。** 这是个刻意的设计：如果把"没设置"默认成中国大陆，
 * 那么所有海外用户、以及懒得设置的国内用户，都会把样本打进国内统计，
 * 国内质量分立刻变成一堆来源不明的数据——这比没有数据更糟。
 *
 * 因此 [region] 为 null 表示"用户没说过"，此时：
 * - 本机测速照常可用（本机分与本机排序不依赖地区）
 * - 样本不得上传，也不得进入任何地区统计
 */
data class UserProfile(
    /** null = 未声明。绝不默认 MAINLAND。 */
    val region: Region?,
    /** null = 未识别。绝不按 IP 段猜测后当事实。 */
    val carrier: Carrier?,
    val feedbackConsent: Boolean,
    /** 用户同意的隐私条款版本。条款实质变化时必须重新征得同意。 */
    val consentVersion: Int,
    /**
     * 服务端发放的不透明贡献令牌。
     *
     * 用途只有一个：让服务端统计"独立用户数"并做防刷。
     * 它由服务端随机生成，不含设备标识、账号、IP 任何信息；
     * 没有服务端时它就是 null，上传能力保持关闭。
     */
    val contributorToken: String?
) {
    val canContribute: Boolean
        get() = feedbackConsent && region != null && !contributorToken.isNullOrBlank()

    companion object {
        /** 全新安装的初始状态：什么都不知道，什么都没授权。 */
        val UNDECLARED = UserProfile(
            region = null,
            carrier = null,
            feedbackConsent = false,
            consentVersion = 0,
            contributorToken = null
        )
    }
}
