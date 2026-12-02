package io.github.bob0098.nodepick.data

import android.content.Context

/**
 * 当前选中节点的最小存储。
 *
 * 阶段 2 只解决"连接时知道用哪个节点"，完整的节点库（Room + 订阅同步）在 M2 落地后会接管这里。
 * 用 SharedPreferences 而不是 DataStore，是因为读写都发生在服务启动的同步路径上，越简单越好。
 */
object NodeSelectionStore {

    private const val PREFS = "nodepick_selection"
    private const val KEY_URI = "current_node_uri"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun current(context: Context): String? =
        prefs(context).getString(KEY_URI, null)?.takeIf { it.isNotBlank() }

    fun save(context: Context, uri: String) {
        prefs(context).edit().putString(KEY_URI, uri).apply()
    }

    fun clear(context: Context) {
        prefs(context).edit().remove(KEY_URI).apply()
    }
}
