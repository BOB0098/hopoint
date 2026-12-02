package io.github.bob0098.nodepick.domain.model

/**
 * 参与质量计算的单条样本（领域模型，与 Room 实体解耦）。
 *
 * 设计原则：**这里不出现任何可识别用户或节点的敏感信息**。
 * - anonymousUserId：由本机随机盐 + 应用内标识派生的不可逆短哈希，仅用于"同一用户去重"
 * - nodeId：节点匿名 ID（见 NodeEntity.anonymousId），不含地址/UUID/密码
 */
data class QualitySample(
    val anonymousUserId: String,
    val nodeId: String,
    /** 样本产生地。决定进入哪套分数。 */
    val region: Region,
    val networkType: NetworkType,
    /** 仅可靠识别时非 null。 */
    val carrier: Carrier?,
    val testTimeMillis: Long,
    val connectionSuccess: Boolean,
    /** TCP/核心连接耗时。**不得当作代理延迟使用**。 */
    val connectionLatencyMs: Int?,
    /** 真正经代理访问目标的延迟。这是唯一可用于"代理延迟"指标的字段。 */
    val proxyLatencyMs: Int?,
    /** 同理，唯一可用于"速度"指标的字段。 */
    val downloadBytesPerSec: Long?,
    val failureType: FailureType?,
    val source: SampleSource
) {
    init {
        require(nodeId.isNotBlank()) { "nodeId must not be blank" }
        require(anonymousUserId.isNotBlank()) { "anonymousUserId must not be blank" }
        require(connectionLatencyMs == null || connectionLatencyMs >= 0) {
            "connectionLatencyMs must be non-negative or null"
        }
        require(proxyLatencyMs == null || proxyLatencyMs >= 0) {
            "proxyLatencyMs must be non-negative or null"
        }
        require(downloadBytesPerSec == null || downloadBytesPerSec >= 0) {
            "downloadBytesPerSec must be non-negative or null"
        }
        // 失败样本必须带失败原因，防止"缺失被误认为失败"。
        require(connectionSuccess || failureType != null) {
            "failed sample must carry a failureType"
        }
        // 注意：允许 connectionSuccess=true 且 proxyLatencyMs=null——那表示"只做了连接测试，
        // 没做代理测速"。这不是成功，也不是失败，而是缺失；打分时该维度直接跳过（权重重归一化），
        // 绝不能用 0 或 connectionLatencyMs 顶替。
        require(connectionSuccess || proxyLatencyMs == null) {
            "failed sample must not carry a proxy latency"
        }
    }
}
