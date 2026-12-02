package io.github.bob0098.nodepick.data

import android.content.Context

/**
 * 当前选中节点的最小存储。
 *
 * 同时记录 nodeId 与显示名：界面需要"当前是哪个节点"（高亮列表行、首页显示名称），
 * 而连接只需要 URI。只存 URI 的话，界面每次都得拿 URI 去全表比对，
 * 既慢又容易在"同名不同节点"上出错。
 *
 * 用 SharedPreferences 而不是 DataStore：读写都发生在服务启动/点击选中这类同步路径上，
 * 越简单越好，也能保证不会因为协程还没调度完就被读取。
 */
object NodeSelectionStore {

    private const val PREFS = "nodepick_selection"
    private const val KEY_URI = "current_node_uri"
    private const val KEY_ID = "current_node_id"
    private const val KEY_NAME = "current_node_name"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** 连接用：原始 URI。含凭据，只在进程内传给 VPN 服务。 */
    fun currentUri(context: Context): String? =
        prefs(context).getString(KEY_URI, null)?.takeIf { it.isNotBlank() }

    /** 兼容旧调用点。 */
    fun current(context: Context): String? = currentUri(context)

    fun currentId(context: Context): String? =
        prefs(context).getString(KEY_ID, null)?.takeIf { it.isNotBlank() }

    fun currentName(context: Context): String? =
        prefs(context).getString(KEY_NAME, null)?.takeIf { it.isNotBlank() }

    fun select(context: Context, nodeId: String, uri: String, name: String) {
        prefs(context).edit()
            .putString(KEY_ID, nodeId)
            .putString(KEY_URI, uri)
            .putString(KEY_NAME, name)
            .apply()
    }

    /** 只知道 URI、不知道节点身份时使用（例如订阅里临时粘贴的单条链接）。 */
    fun save(context: Context, uri: String) {
        prefs(context).edit().putString(KEY_URI, uri).apply()
    }

    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
    }
}
