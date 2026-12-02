package io.github.bob0098.nodepick.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 节点主表。
 *
 * 敏感字段边界（任务书 §4 隐私要求）：
 * - [rawUri] 含连接凭据（UUID/密码），**只允许存在于本表、只在本机使用**，
 *   绝不允许写入 FeedbackSampleEntity，也不允许随反馈上传。
 * - [anonymousId] 是对外唯一的节点标识，由 rawUri 的不可逆哈希派生，
 *   不含地址、端口、UUID、密码任何一项明文信息。
 */
@Entity(
    tableName = "nodes",
    indices = [
        Index(value = ["anonymousId"], unique = true),
        Index(value = ["groupId"]),
        Index(value = ["protocol"]),
        Index(value = ["lastSeenAt"])
    ]
)
data class NodeEntity(
    @PrimaryKey val nodeId: String,
    val anonymousId: String,
    val name: String,
    val protocol: String,
    val address: String,
    val port: Int,
    /** 节点服务器所在地区（不是用户所在地）。 */
    val region: String,
    /** BUILTIN / SUBSCRIPTION / MANUAL */
    val source: String,
    val groupId: String,
    /** 原始连接配置，含凭据。仅本机。 */
    val rawUri: String,
    val firstSeenAt: Long,
    val lastSeenAt: Long,
    val enabled: Boolean = true
)

/**
 * 第一层：海外基础检测结果。
 *
 * 这张表**只服务于候选池初筛**。它的任何字段都不得参与国内质量分计算，
 * 也不得直接映射为"国内稳定/低延迟/高速"标签。
 *
 * 主键包含 probeRegion + probeTime，天然支持多探测点、多轮次留存，便于回溯。
 */
@Entity(
    tableName = "probe_results",
    primaryKeys = ["nodeId", "probeRegion", "probeTime"],
    indices = [Index(value = ["nodeId"]), Index(value = ["probeTime"])]
)
data class ProbeResultEntity(
    val nodeId: String,
    /** 探测服务器所在地区。必须记录，否则无法解释数据口径。 */
    val probeRegion: String,
    val probeTime: Long,
    /** TCP / TLS / PROTOCOL —— 记录测试方式，不同方式的结果不可直接比较。 */
    val probeMethod: String,
    val probeLatencyMs: Int?,
    val probeSuccess: Boolean,
    val probeFailureReason: String?
)

/**
 * 第二层：用户真实反馈样本（本机 + 众包共用一张表，用 dataSource 区分）。
 *
 * 隐私红线（任务书 §4）：
 * - 不含节点密码、UUID、真实 IP、浏览记录、访问站点、流量内容
 * - [nodeAnonymousId] 是匿名节点 ID，不是 nodeId 明文映射
 * - [userKeyHash] 是本机随机盐派生的不可逆哈希，**仅用于去重统计**，不上传原值
 * - 关闭上传后，本表照常写入（本机排序仍需要），只是 [uploaded] 保持 false
 */
@Entity(
    tableName = "feedback_samples",
    indices = [
        Index(value = ["anonymousSampleId"], unique = true),
        Index(value = ["nodeAnonymousId"]),
        Index(value = ["testTime"]),
        Index(value = ["feedbackRegion", "testTime"]),
        Index(value = ["uploaded"])
    ]
)
data class FeedbackSampleEntity(
    @PrimaryKey val anonymousSampleId: String,
    val nodeAnonymousId: String,
    /** 去重用的用户标识哈希（不可逆）。 */
    val userKeyHash: String,
    /** MAINLAND / ASIA_OTHER / NORTH_AMERICA / EUROPE / OTHER */
    val feedbackRegion: String,
    /** WIFI / CELLULAR / ETHERNET / UNKNOWN */
    val networkType: String,
    /** 仅可靠识别时填写；无法识别必须为 null。 */
    val carrier: String?,
    val testTime: Long,
    val connectionSuccess: Boolean,
    /** TCP/核心连接耗时，单位 ms。不得当作代理延迟。 */
    val connectionLatencyMs: Int?,
    /** 代理真实访问延迟，单位 ms。唯一可用于延迟指标的字段。 */
    val proxyLatencyMs: Int?,
    val downloadBytesPerSec: Long?,
    /** TIMEOUT / CONNECTION_REFUSED / ... 与超时严格区分。 */
    val failureType: String?,
    /** LOCAL（本机）/ CROWD（众包） */
    val dataSource: String,
    val appVersion: String,
    /** 是否已上报。用户未授权时永远为 false。 */
    val uploaded: Boolean = false
)

/**
 * 质量评价快照（计算结果的物化缓存）。
 *
 * 三套分数用 [scopeKey] 隔离：domestic / overseas:EUROPE / local。
 * 用 scopeKey 而不是三列，是为了避免"某一列被误读成另一套分数"这类错误。
 */
@Entity(
    tableName = "quality_snapshots",
    primaryKeys = ["nodeId", "scopeKey"],
    indices = [Index(value = ["scopeKey", "score"]), Index(value = ["computedAt"])]
)
data class QualitySnapshotEntity(
    val nodeId: String,
    val scopeKey: String,
    /** null = 样本不足，不生成正式分数。 */
    val score: Double?,
    val successComponent: Double?,
    val stabilityComponent: Double?,
    val latencyComponent: Double?,
    val speedComponent: Double?,
    val sampleCount: Int,
    val uniqueUserCount: Int,
    val effectiveSampleCount: Double,
    val confidence: Double,
    val freshness: Double,
    val periodCount: Int,
    /** QualityLevel.name */
    val level: String,
    val computedAt: Long,
    /**
     * 加权平均代理延迟（ms）。null = 无代理延迟样本。
     *
     * 必须落库：本机排序按延迟升序，若每次排序都回表重算，
     * 12,000 个节点会把主线程拖死；而样本不足 5 条时 score 是 null，
     * 光靠 score 又排不出顺序。
     */
    val meanLatencyMs: Double? = null,
    val meanSpeedBytesPerSec: Double? = null
)
