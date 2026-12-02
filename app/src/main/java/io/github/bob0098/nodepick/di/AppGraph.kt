package io.github.bob0098.nodepick.di

import android.content.Context
import io.github.bob0098.nodepick.data.NodeCatalog
import io.github.bob0098.nodepick.data.NodeRepository
import io.github.bob0098.nodepick.data.PrivacySalt
import io.github.bob0098.nodepick.data.UserProfileStore
import io.github.bob0098.nodepick.data.db.NodePickDatabase
import io.github.bob0098.nodepick.domain.privacy.AnonymousIds
import io.github.bob0098.nodepick.speedtest.LocalQualityRecorder
import io.github.bob0098.nodepick.subscription.NodeImporter
import io.github.bob0098.nodepick.subscription.SubscriptionFetcher

/**
 * 极简依赖装配。
 *
 * 不引入 DI 框架：目前只有三个长寿对象（数据库、抓取器、门面），
 * 一个手写单例容器就能说清楚，加 Hilt 只会增加编译期负担和阅读成本。
 *
 * 所有对象都以 `applicationContext` 构造，避免持有 Activity 造成泄漏。
 */
object AppGraph {

    @Volatile
    private var fetcherRef: SubscriptionFetcher? = null

    @Volatile
    private var catalogRef: NodeCatalog? = null

    @Volatile
    private var recorderRef: LocalQualityRecorder? = null

    fun fetcher(): SubscriptionFetcher =
        fetcherRef ?: synchronized(this) {
            fetcherRef ?: SubscriptionFetcher().also { fetcherRef = it }
        }

    fun catalog(context: Context): NodeCatalog =
        catalogRef ?: synchronized(this) {
            catalogRef ?: buildCatalog(context.applicationContext).also { catalogRef = it }
        }

    fun profile(context: Context): UserProfileStore = UserProfileStore.get(context)

    fun recorder(context: Context): LocalQualityRecorder =
        recorderRef ?: synchronized(this) {
            recorderRef ?: buildRecorder(context.applicationContext).also { recorderRef = it }
        }

    private fun buildCatalog(app: Context): NodeCatalog {
        val database = NodePickDatabase.get(app)
        val salt = PrivacySalt.get(app)
        val fetcher = fetcher()
        val importer = NodeImporter(
            fetch = { url -> fetcher.fetchOrNull(url) },
            anonymousIdOf = { nodeId -> AnonymousIds.nodeAnonymousId(salt, nodeId) }
        )
        val repository = NodeRepository(
            nodeDao = database.nodeDao(),
            probeDao = database.probeDao(),
            qualityDao = database.qualityDao(),
            importer = importer
        )
        return NodeCatalog(repository, fetcher)
    }

    private fun buildRecorder(app: Context): LocalQualityRecorder {
        val database = NodePickDatabase.get(app)
        return LocalQualityRecorder(
            feedbackDao = database.feedbackDao(),
            qualityDao = database.qualityDao(),
            saltProvider = { PrivacySalt.get(app) }
        )
    }
}
