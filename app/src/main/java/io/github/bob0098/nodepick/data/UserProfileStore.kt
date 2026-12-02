package io.github.bob0098.nodepick.data

import android.content.Context
import android.content.SharedPreferences
import io.github.bob0098.nodepick.domain.model.Carrier
import io.github.bob0098.nodepick.domain.model.Region
import io.github.bob0098.nodepick.domain.model.UserProfile
import io.github.bob0098.nodepick.domain.privacy.FeedbackPolicy

/**
 * 用户自述信息与授权状态的持久化。
 *
 * 用 SharedPreferences 而不是 DataStore：这里只有 5 个标量、读写都在主线程外的一次性调用，
 * 引入 DataStore 的协程流与迁移成本换不来任何收益。
 *
 * **不存任何可识别信息**：没有账号、没有设备号、没有 IP。
 * 唯一的外部标识是服务端下发的随机贡献令牌，可随时清空。
 */
class UserProfileStore(private val prefs: SharedPreferences) {

    fun load(): UserProfile = UserProfile(
        region = readRegion(),
        carrier = readCarrier(),
        feedbackConsent = prefs.getBoolean(KEY_CONSENT, false),
        consentVersion = prefs.getInt(KEY_CONSENT_VERSION, 0),
        contributorToken = prefs.getString(KEY_TOKEN, null)?.takeIf { it.isNotBlank() }
    )

    /** 传 null 表示"撤销地区声明"，而不是"改成其他地区"。 */
    fun setRegion(region: Region?) {
        prefs.edit().also { editor ->
            if (region == null) editor.remove(KEY_REGION) else editor.putString(KEY_REGION, region.name)
        }.apply()
    }

    fun setCarrier(carrier: Carrier?) {
        prefs.edit().also { editor ->
            if (carrier == null) editor.remove(KEY_CARRIER) else editor.putString(KEY_CARRIER, carrier.name)
        }.apply()
    }

    /**
     * 记录用户对隐私条款的同意。
     *
     * 同意时写入当前条款版本；撤销时把版本归零。这样即使条款后续升级，
     * 旧授权也会因版本不匹配而自动失效，不需要额外迁移逻辑。
     */
    fun setConsent(granted: Boolean) {
        prefs.edit()
            .putBoolean(KEY_CONSENT, granted)
            .putInt(KEY_CONSENT_VERSION, if (granted) FeedbackPolicy.REQUIRED_CONSENT_VERSION else 0)
            .apply()
    }

    fun setContributorToken(token: String?) {
        prefs.edit().also { editor ->
            if (token.isNullOrBlank()) editor.remove(KEY_TOKEN) else editor.putString(KEY_TOKEN, token)
        }.apply()
    }

    /** 清除全部自述信息与授权（"删除我的数据"的一部分）。 */
    fun clear() {
        prefs.edit().clear().apply()
    }

    private fun readRegion(): Region? {
        val raw = prefs.getString(KEY_REGION, null) ?: return null
        val region = Region.entries.firstOrNull { it.name == raw } ?: return null
        return region.takeIf { it.isDeclared }
    }

    private fun readCarrier(): Carrier? {
        val raw = prefs.getString(KEY_CARRIER, null) ?: return null
        return Carrier.entries.firstOrNull { it.name == raw }?.takeIf { it != Carrier.UNKNOWN }
    }

    companion object {
        private const val FILE = "nodepick.user"
        private const val KEY_REGION = "region"
        private const val KEY_CARRIER = "carrier"
        private const val KEY_CONSENT = "feedback_consent"
        private const val KEY_CONSENT_VERSION = "feedback_consent_version"
        private const val KEY_TOKEN = "contributor_token"

        @Volatile
        private var instance: UserProfileStore? = null

        fun get(context: Context): UserProfileStore =
            instance ?: synchronized(this) {
                instance ?: UserProfileStore(
                    context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
                ).also { instance = it }
            }
    }
}
