package io.github.bob0098.nodepick.data

import android.content.Context
import android.util.Base64
import io.github.bob0098.nodepick.domain.privacy.AnonymousIds
import java.security.SecureRandom

/**
 * 本机隐私盐：每台设备首次启动时生成一次，永不上传、永不写日志。
 *
 * 用途：
 * - 派生节点匿名 ID（[AnonymousIds.nodeAnonymousId]）
 * - 派生用户去重键（[AnonymousIds.userKeyHash]）
 *
 * 为什么放在 SharedPreferences 而不是数据库：它必须在任何一次数据写入之前就可用，
 * 且**不能随数据库迁移/清空而丢失**——一丢，同一台设备的反馈就会被当成新用户。
 * 卸载重装会重新生成，这是预期行为（换一次设备身份）。
 */
object PrivacySalt {

    private const val PREFS = "nodepick_privacy"
    private const val KEY_SALT = "install_salt"

    @Volatile
    private var cached: String? = null

    fun get(context: Context): String {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val existing = prefs.getString(KEY_SALT, null)
            if (!existing.isNullOrBlank()) {
                cached = existing
                return existing
            }
            val fresh = newSalt()
            prefs.edit().putString(KEY_SALT, fresh).apply()
            cached = fresh
            return fresh
        }
    }

    /**
     * 丢弃当前盐，下次 [get] 会生成新盐。
     *
     * 只由设置页的"删除我的数据"调用。重置后，本机此前派生出的匿名节点 ID、
     * 用户去重键全部失效——这正是用户按"删除我的数据"时预期的效果。
     */
    fun reset(context: Context) {
        synchronized(this) {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_SALT)
                .apply()
            cached = null
        }
    }

    private fun newSalt(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }
}
