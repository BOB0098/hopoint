package io.github.bob0098.nodepick.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        NodeEntity::class,
        ProbeResultEntity::class,
        FeedbackSampleEntity::class,
        QualitySnapshotEntity::class
    ],
    version = NodePickDatabase.VERSION,
    exportSchema = true
)
abstract class NodePickDatabase : RoomDatabase() {

    abstract fun nodeDao(): NodeDao
    abstract fun probeDao(): ProbeDao
    abstract fun feedbackDao(): FeedbackDao
    abstract fun qualityDao(): QualityDao

    companion object {
        /**
         * 版本变更纪律（任务书 §9、§12）：
         * 每次升版本必须同时：
         * 1. VERSION + 1
         * 2. 在 [MIGRATIONS] 里追加一条手写 Migration（禁止 fallbackToDestructiveMigration）
         * 3. 在 docs/节点质量数据模型设计.md 的"变更记录"里登记
         * 4. 补一条迁移测试
         *
         * v1 → v2：quality_snapshots 增加 meanLatencyMs / meanSpeedBytesPerSec。
         * 原因：本机排序要按实测延迟升序，而 score 在样本 < 5 条时为 null，
         * 排序不能只靠 score；每次排序回表重算又撑不住 12,000 节点。
         * 两列都可为空，旧数据迁移后为 NULL，语义是"没有该维度数据"，不是 0。
         */
        const val VERSION = 2
        const val NAME = "nodepick.db"

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE quality_snapshots ADD COLUMN meanLatencyMs REAL")
                db.execSQL("ALTER TABLE quality_snapshots ADD COLUMN meanSpeedBytesPerSec REAL")
            }
        }

        private val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2)

        @Volatile
        private var instance: NodePickDatabase? = null

        fun get(context: Context): NodePickDatabase =
            instance ?: synchronized(this) {
                instance ?: build(context).also { instance = it }
            }

        private fun build(context: Context): NodePickDatabase =
            Room.databaseBuilder(context.applicationContext, NodePickDatabase::class.java, NAME)
                // 不使用 fallbackToDestructiveMigration：宁可启动失败暴露问题，也不静默清空用户数据。
                .addMigrations(*MIGRATIONS)
                .build()
    }
}
