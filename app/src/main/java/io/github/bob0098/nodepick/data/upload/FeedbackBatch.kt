package io.github.bob0098.nodepick.data.upload

import io.github.bob0098.nodepick.domain.model.QualitySample
import io.github.bob0098.nodepick.domain.model.UserProfile
import io.github.bob0098.nodepick.domain.privacy.FeedbackPolicy
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * 上传载荷的构造器（纯逻辑，可单测）。
 *
 * **这里是"哪些字段会离开手机"的唯一出口。** 因此把它独立出来并写成白名单：
 * 每个字段都必须显式 `put`，新增字段必须改这个文件、改测试、改 API 文档三处，
 * 不可能出现"实体加了个字段，结果跟着上传了"的意外。
 *
 * 明确**不**上传：
 * - 节点地址、端口、UUID、密码（只存在于 nodes.rawUri）
 * - userKeyHash（本机稳定标识，上传即可长期追踪同一台设备）
 * - anonymousSampleId（由盐＋时间派生，同样具备追踪性）
 * - 应用内任何浏览/访问信息（本产品根本不采集）
 */
object FeedbackBatch {

    const val SCHEMA = 1

    /** 单批上限。一次传太多既容易失败，也浪费用户流量。 */
    const val MAX_BATCH = 200

    data class UploadCandidate(
        val sample: QualitySample,
        /**
         * 节点指纹（节点池公开的匿名节点 ID）。
         *
         * 必须显式传入，而不是从 sample.nodeId 取：sample.nodeId 是本机匿名别名，
         * 服务端拿到它无法与节点池对应，聚合结果也就落不回具体节点。
         */
        val fingerprint: String
    )

    data class Batch(val json: String, val count: Int)

    /**
     * @return null 表示没有任何样本通过隐私判定，不应发起请求。
     */
    fun build(
        profile: UserProfile,
        candidates: List<UploadCandidate>,
        appVersion: String
    ): Batch? {
        val allowed = candidates
            .asSequence()
            .filter { it.fingerprint.isNotBlank() }
            .filter { FeedbackPolicy.isAllowed(profile, it.sample) }
            .take(MAX_BATCH)
            .toList()

        if (allowed.isEmpty()) return null

        val json = buildJsonObject {
            put("schema", SCHEMA)
            put("token", profile.contributorToken.orEmpty())
            put("appVersion", appVersion)
            putJsonArray("samples") {
                for (candidate in allowed) {
                    val s = candidate.sample
                    add(buildJsonObject {
                        put("nodeId", candidate.fingerprint)
                        put("region", s.region.name)
                        put("networkType", s.networkType.name)
                        if (s.carrier != null) put("carrier", s.carrier.name)
                        put("testedAt", s.testTimeMillis)
                        put("connectionSuccess", s.connectionSuccess)
                        if (s.connectionLatencyMs != null) {
                            put("connectionLatencyMs", s.connectionLatencyMs)
                        }
                        if (s.proxyLatencyMs != null) put("proxyLatencyMs", s.proxyLatencyMs)
                        if (s.downloadBytesPerSec != null) {
                            put("downloadBytesPerSec", s.downloadBytesPerSec)
                        }
                        if (s.failureType != null) put("failureType", s.failureType.name)
                    })
                }
            }
        }.toString()

        return Batch(json, allowed.size)
    }

    /** 供测试与文档使用：载荷中允许出现的全部字段名。 */
    val ALLOWED_SAMPLE_KEYS: Set<String> = setOf(
        "nodeId", "region", "networkType", "carrier", "testedAt",
        "connectionSuccess", "connectionLatencyMs", "proxyLatencyMs",
        "downloadBytesPerSec", "failureType"
    )
}
