package com.mallocgfw.app.model

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

/**
 * Before 1.0 the app installed as `com.mallocgfw.app`, so its nodes, subscriptions
 * and settings live in that package's private sandbox. Changing the application id
 * makes the new build a different app to Android: nothing carries over by itself.
 *
 * The way across is the backup file both versions already speak. The old app stays
 * installed until the user is done, and this object only finds it and opens it —
 * it never touches the other app's data, which Android would not let it do anyway.
 */
object LegacyMigration {
    /**
     * Packages that hold a previous Hopoint install. 0.9.x shipped as
     * `com.mallocgfw.app`; test builds of 1.0 use the debug application id, which
     * is also a separate app to Android and has its own sandbox. All of them read
     * the same backup file, so all of them are worth offering.
     */
    val OTHER_PACKAGES = listOf(
        // Newest first: when a phone has both a 1.0 test build and 0.9.x, the
        // test build is the one holding the data the user last used.
        "io.github.bob0098.nodepick.debug",
        "io.github.bob0098.nodepick.slimdebug",
        "com.mallocgfw.app",
        "com.mallocgfw.app.debug",
    )

    private const val PREFS = "legacy_migration"
    private const val KEY_PROMPTED = "prompted"

    data class LegacyApp(val packageName: String, val versionName: String)

    /** The other install on this phone, or null. Requires `<queries>` in the manifest to see it. */
    @Suppress("DEPRECATION")
    fun findInstalled(context: Context, packages: List<String> = OTHER_PACKAGES): LegacyApp? =
        packages.firstNotNullOfOrNull { name ->
            runCatching {
                val info = context.packageManager.getPackageInfo(name, 0)
                LegacyApp(name, info.versionName.orEmpty())
            }.getOrNull()
        }

    /** Opens the old app, so the user can export there. False when it is gone. */
    fun openLegacy(context: Context, legacy: LegacyApp): Boolean {
        val intent = runCatching {
            context.packageManager.getLaunchIntentForPackage(legacy.packageName)
        }.getOrNull() ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    fun wasPrompted(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_PROMPTED, false)

    fun markPrompted(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_PROMPTED, true).apply()
    }

    /**
     * Whether to offer the move on launch. Only while this build is still empty:
     * once the user has nodes, importing a backup would replace them.
     */
    fun shouldPrompt(legacy: LegacyApp?, hasNodes: Boolean, alreadyPrompted: Boolean): Boolean =
        legacy != null && !hasNodes && !alreadyPrompted

    /** The steps, in the order the dialog lists them. Kept here so tests can assert them. */
    fun steps(): List<String> = listOf(
        tr(
            "在旧版里打开「设置 → 备份与恢复」，点「导出」保存备份文件。",
            "In the old app open Settings → Backup and restore and tap Export.",
            "В старом приложении откройте «Настройки → Резервная копия» и нажмите «Экспорт».",
        ),
        tr(
            "回到这里，点「选择备份文件」导入。",
            "Come back here and tap Choose backup file.",
            "Вернитесь сюда и нажмите «Выбрать файл копии».",
        ),
        tr(
            "确认节点、订阅和规则都在之后，再卸载旧版。",
            "Once the nodes, subscriptions and rules are all there, uninstall the old app.",
            "Когда узлы, подписки и правила на месте, удалите старое приложение.",
        ),
    )
}
