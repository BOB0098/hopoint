package io.github.bob0098.nodepick.domain.privacy

import java.security.MessageDigest

/**
 * 匿名标识派生。全部是纯函数，便于单测，也便于审查"到底传出去了什么"。
 *
 * 三条不可退让的规则（任务书 §4 隐私要求）：
 * 1. 对外只出现 [nodeAnonymousId]，它由**本机随机盐**参与派生，
 *    换一台设备算出来的值不同 → 无法跨用户把同一节点的反馈聚合回一个人。
 * 2. 绝不直接使用节点指纹当对外 ID。指纹在节点池是公开的（`data/nodecheck.json` 的键），
 *    谁手里有一条候选 URI 就能反查它对应哪条反馈 —— 那等于把反馈和凭据绑定在一起。
 * 3. [userKeyHash] 是用来"同一用户只算一次"的，不上传原值，也不含任何设备标识。
 */
object AnonymousIds {

    /** 节点对外的匿名 ID。 */
    fun nodeAnonymousId(salt: String, nodeId: String): String =
        sha256("$salt|node|$nodeId").take(16)

    /** 本机用户去重键。同一台设备恒定，但换设备即变。 */
    fun userKeyHash(salt: String): String =
        sha256("$salt|user").take(16)

    /** 单条样本 ID。带序号，保证同毫秒内多条样本不会互相覆盖。 */
    fun sampleId(salt: String, nodeAnonymousId: String, testTime: Long, seq: Int): String =
        sha256("$salt|sample|$nodeAnonymousId|$testTime|$seq").take(20)

    private fun sha256(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest(text.toByteArray(Charsets.UTF_8))
        val out = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            out.append("0123456789abcdef"[v ushr 4]).append("0123456789abcdef"[v and 0x0F])
        }
        return out.toString()
    }
}
