package io.github.bob0098.nodepick.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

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
         * 当前为初始版本，尚无历史结构，故迁移列表为空。
         */
        const val VERSION = 1
        const val NAME = "nodepick.db"

        private val MIGRATIONS: Array<Migration> = emptyArray()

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
