package io.github.bob0098.nodepick.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** 轻量投影：同步时只需要知道"哪些节点已存在、第一次见是什么时候"。 */
data class NodeSeenRow(val nodeId: String, val firstSeenAt: Long)

@Dao
interface NodeDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(nodes: List<NodeEntity>)

    /** 全库 nodeId + firstSeenAt（不加载 rawUri，避免一次同步把 12,000 条凭据读进内存）。 */
    @Query("SELECT nodeId, firstSeenAt FROM nodes")
    suspend fun loadSeen(): List<NodeSeenRow>

    @Query("SELECT * FROM nodes WHERE enabled = 1 ORDER BY lastSeenAt DESC")
    fun observeAll(): Flow<List<NodeEntity>>

    @Query("SELECT * FROM nodes WHERE groupId = :groupId AND enabled = 1 ORDER BY lastSeenAt DESC")
    fun observeByGroup(groupId: String): Flow<List<NodeEntity>>

    @Query("SELECT * FROM nodes WHERE nodeId = :nodeId LIMIT 1")
    suspend fun findById(nodeId: String): NodeEntity?

    @Query("SELECT * FROM nodes WHERE anonymousId = :anonymousId LIMIT 1")
    suspend fun findByAnonymousId(anonymousId: String): NodeEntity?

    @Query("SELECT * FROM nodes WHERE groupId = :groupId")
    suspend fun listByGroup(groupId: String): List<NodeEntity>

    /** 一次性读取全部启用节点（排序用，不持续监听）。 */
    @Query("SELECT * FROM nodes WHERE enabled = 1")
    suspend fun listEnabled(): List<NodeEntity>

    @Query("UPDATE nodes SET lastSeenAt = :at WHERE nodeId = :nodeId")
    suspend fun touch(nodeId: String, at: Long)

    @Query("DELETE FROM nodes WHERE groupId = :groupId AND lastSeenAt < :olderThan")
    suspend fun deleteStaleInGroup(groupId: String, olderThan: Long)

    @Query("SELECT COUNT(*) FROM nodes WHERE enabled = 1")
    suspend fun countEnabled(): Int
}

@Dao
interface ProbeDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(results: List<ProbeResultEntity>)

    /** 最新一条探测结果：仅用于展示"基础检测"状态，不参与任何用户质量分。 */
    @Query("SELECT * FROM probe_results WHERE nodeId = :nodeId ORDER BY probeTime DESC LIMIT 1")
    fun observeLatest(nodeId: String): Flow<ProbeResultEntity?>

    @Query("SELECT * FROM probe_results WHERE nodeId = :nodeId ORDER BY probeTime DESC LIMIT 1")
    suspend fun findLatest(nodeId: String): ProbeResultEntity?

    @Query("SELECT * FROM probe_results WHERE probeTime >= :since ORDER BY probeTime DESC")
    suspend fun loadSince(since: Long): List<ProbeResultEntity>

    /**
     * 每个节点最新的一条探测结果。
     *
     * 主键是 (nodeId, probeRegion, probeTime)，同一时刻可能有多个探测点的记录，
     * 因此这里取 MAX(probeTime) 后仍可能多行；调用方只用"是否通过"，取任意一行一致。
     */
    @Query(
        "SELECT p.* FROM probe_results p " +
            "JOIN (SELECT nodeId, MAX(probeTime) AS t FROM probe_results GROUP BY nodeId) m " +
            "ON p.nodeId = m.nodeId AND p.probeTime = m.t"
    )
    suspend fun latestPerNode(): List<ProbeResultEntity>

    @Query("DELETE FROM probe_results WHERE probeTime < :olderThan")
    suspend fun prune(olderThan: Long)
}

@Dao
interface FeedbackDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(sample: FeedbackSampleEntity): Long

    @Query("SELECT * FROM feedback_samples WHERE nodeAnonymousId = :anonymousId ORDER BY testTime DESC")
    fun observeByNode(anonymousId: String): Flow<List<FeedbackSampleEntity>>

    /** 评分取数：只取时间窗内的样本，过期样本不参与（而非参与后乘 0）。 */
    @Query(
        "SELECT * FROM feedback_samples " +
            "WHERE nodeAnonymousId = :anonymousId AND testTime >= :since " +
            "ORDER BY testTime DESC"
    )
    suspend fun loadForScoring(anonymousId: String, since: Long): List<FeedbackSampleEntity>

    @Query("SELECT * FROM feedback_samples WHERE testTime >= :since ORDER BY testTime DESC")
    suspend fun loadAllSince(since: Long): List<FeedbackSampleEntity>

    @Query("SELECT * FROM feedback_samples WHERE uploaded = 0 AND dataSource = 'CROWD' LIMIT :limit")
    suspend fun pendingUpload(limit: Int): List<FeedbackSampleEntity>

    @Query("UPDATE feedback_samples SET uploaded = 1 WHERE anonymousSampleId IN (:ids)")
    suspend fun markUploaded(ids: List<String>)

    @Query("DELETE FROM feedback_samples WHERE testTime < :olderThan")
    suspend fun prune(olderThan: Long)

    @Query("SELECT COUNT(*) FROM feedback_samples WHERE nodeAnonymousId = :anonymousId")
    suspend fun countByNode(anonymousId: String): Int

    /**
     * 删除全部本机样本（"删除我的数据"）。
     *
     * 这是唯一一处无条件全删，因此只能由用户在设置页显式触发，
     * 不允许被任何自动清理逻辑复用——自动清理走 [prune]。
     */
    @Query("DELETE FROM feedback_samples")
    suspend fun clearAll()
}

@Dao
interface QualityDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(snapshots: List<QualitySnapshotEntity>)

    @Query("SELECT * FROM quality_snapshots WHERE nodeId = :nodeId AND scopeKey = :scopeKey LIMIT 1")
    suspend fun find(nodeId: String, scopeKey: String): QualitySnapshotEntity?

    @Query("SELECT * FROM quality_snapshots WHERE nodeId = :nodeId")
    fun observeByNode(nodeId: String): Flow<List<QualitySnapshotEntity>>

    /** 国内排行榜取数：只读 domestic，绝不混入 overseas。 */
    @Query("SELECT * FROM quality_snapshots WHERE scopeKey = :scopeKey ORDER BY score DESC")
    fun observeByScope(scopeKey: String): Flow<List<QualitySnapshotEntity>>

    /**
     * 一次性读取某一套分数的全部快照（排序用）。
     *
     * 这是 suspend 而不是 Flow：调用方是"导入结束后重排一次"，不是持续监听；
     * 用 Flow 会让 12,000 行的表持续触发重组，得不偿失。
     */
    @Query("SELECT * FROM quality_snapshots WHERE scopeKey = :scopeKey")
    suspend fun loadByScope(scopeKey: String): List<QualitySnapshotEntity>

    /**
     * 只读取"最近算过"的快照。
     *
     * 地区分（domestic / overseas）用它：聚合文件里某个节点消失后，
     * 旧快照不会立刻被删除（删除意味着"某次同步失败就丢掉全部地区数据"），
     * 而是靠 computedAt 窗口自然失效。窗口外的条目视为过期，不参与排序与展示。
     */
    @Query("SELECT * FROM quality_snapshots WHERE scopeKey = :scopeKey AND computedAt >= :since")
    suspend fun loadFreshByScope(scopeKey: String, since: Long): List<QualitySnapshotEntity>

    /** 只保留某一套分数（通常是 local），用于"清除地区数据"这一显式操作。 */
    @Query("DELETE FROM quality_snapshots WHERE scopeKey != :keepScopeKey")
    suspend fun deleteAllExceptScope(keepScopeKey: String)

    @Query("DELETE FROM quality_snapshots WHERE computedAt < :olderThan")
    suspend fun prune(olderThan: Long)

    /** 删除全部质量快照（"删除我的数据"）。节点表不动：节点是公开数据。 */
    @Query("DELETE FROM quality_snapshots")
    suspend fun deleteAll()
}
