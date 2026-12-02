package io.github.bob0098.nodepick.domain.quality

import io.github.bob0098.nodepick.domain.model.Region

/**
 * 服务端下发的一条「节点 × 地区」聚合统计。
 *
 * 这是国内 / 海外质量分**唯一**的输入形态。之所以不接受逐条样本：
 * 1. 逐条样本必然带时间戳与设备标识，聚合服务没有必要保存它们；
 * 2. 12,000 个节点 × 多地区的逐条样本会让客户端下载量与内存不可控；
 * 3. 少一个字段，就少一条可能泄露用户行为的路径。
 *
 * 校验原则：**服务器给的数自相矛盾时，判定为不可用，而不是"修正"成看起来合理的值。**
 * 例如 ok > n、users > n，说明上游统计或传输出错，这种数据一旦入库，
 * 会把一个坏节点算成高分，比缺数据危害大得多。
 */
data class AggregateStat(
    /** 统计窗口内的有效样本数（服务端已去重）。 */
    val sampleCount: Int,
    /** 其中连接成功的条数。 */
    val successCount: Int,
    /** 独立用户数（服务端按贡献令牌去重）。 */
    val uniqueUsers: Int,
    /** 覆盖的不同日期数。 */
    val periodCount: Int,
    val latencyMeanMs: Double?,
    val latencyStdDevMs: Double?,
    val speedMeanBytesPerSec: Double?,
    /** 该节点在本地区最近一条样本的时间。用于整体衰减与过期判定。 */
    val lastSampleAtMillis: Long
) {
    init {
        require(sampleCount >= 1) { "sampleCount must be >= 1" }
        require(successCount in 0..sampleCount) { "successCount must be within 0..sampleCount" }
        require(uniqueUsers in 1..sampleCount) { "uniqueUsers must be within 1..sampleCount" }
        require(periodCount in 1..sampleCount) { "periodCount must be within 1..sampleCount" }
        require(latencyMeanMs == null || latencyMeanMs >= 0.0) { "latencyMeanMs must be >= 0" }
        require(latencyStdDevMs == null || latencyStdDevMs >= 0.0) { "latencyStdDevMs must be >= 0" }
        require(speedMeanBytesPerSec == null || speedMeanBytesPerSec >= 0.0) {
            "speedMeanBytesPerSec must be >= 0"
        }
        require(lastSampleAtMillis > 0) { "lastSampleAtMillis must be positive" }
    }

    /** 成功率。仅用于展示，不用于打分（打分走 Wilson 下界）。 */
    val successRate: Double get() = successCount.toDouble() / sampleCount

    companion object {
        /**
         * 解析入口用：不合法返回 null，由调用方计入"丢弃条数"。
         * 绝不以异常中断整个文件的解析——一条坏数据不该让整轮聚合失败。
         */
        fun ofOrNull(
            sampleCount: Int,
            successCount: Int,
            uniqueUsers: Int,
            periodCount: Int,
            latencyMeanMs: Double?,
            latencyStdDevMs: Double?,
            speedMeanBytesPerSec: Double?,
            lastSampleAtMillis: Long
        ): AggregateStat? = try {
            AggregateStat(
                sampleCount = sampleCount,
                successCount = successCount,
                uniqueUsers = uniqueUsers,
                periodCount = periodCount,
                latencyMeanMs = latencyMeanMs,
                latencyStdDevMs = latencyStdDevMs,
                speedMeanBytesPerSec = speedMeanBytesPerSec,
                lastSampleAtMillis = lastSampleAtMillis
            )
        } catch (e: IllegalArgumentException) {
            null
        }
    }
}

/**
 * 一次聚合下发文件的内容。
 *
 * [regions] 的键是**样本来源地**（用户在哪），不是节点服务器在哪。
 * 这两件事在项目里必须始终分开：节点服务器地区用于展示与分流，
 * 用户所在地用于决定样本进入国内分还是某个海外地区分。
 */
data class CrowdAggregate(
    val schema: Int,
    /** 服务端生成时间。用于排查"这份数据是哪一轮的"。 */
    val generatedAtMillis: Long,
    /** 统计窗口天数。必须展示给用户，否则"30 个样本"没有时间含义。 */
    val windowDays: Int,
    val regions: Map<Region, Map<String, AggregateStat>>
) {
    val totalStats: Int get() = regions.values.sumOf { it.size }
}
