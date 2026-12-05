package com.mallocgfw.app.model

import org.json.JSONObject

/**
 * The app's saved state as one file the user can keep and restore: node
 * groups and nodes, subscriptions, rule sources, per-app and media routing,
 * and settings.
 *
 * Not in it, because they belong to one phone: the MCP token, pinned
 * certificates, the Tailscale node identity, logs and downloaded rule lists
 * (those are downloaded again after a restore).
 *
 * The file is plain JSON and holds node passwords, subscription links and
 * the Tailscale auth key: the export screen says so.
 */
object ConfigBackup {
    const val FORMAT = 1
    // The backup file's format marker, not the product name. Old files carry
    // "PurpleBear" and must keep loading after the rename, so this stays.
    private const val APP = "PurpleBear"

    fun export(state: PersistedAppState, appVersion: String, nowMs: Long): String = JSONObject()
        .put("app", APP)
        .put("format", FORMAT)
        .put("appVersion", appVersion)
        .put("exportedAtMs", nowMs)
        .put("state", AppStateStore.serializeState(AppStateStore.normalize(state)))
        .toString(2)

    /** The state in a backup file. Throws with a message for the user when [text] isn't one. */
    fun parse(text: String): PersistedAppState {
        val root = runCatching { JSONObject(text) }.getOrNull()
            ?: error(tr("这不是有效的备份文件。", "This isn't a valid backup file.", "Это не файл резервной копии."))
        val state = root.optJSONObject("state")
        if (root.optString("app") != APP || state == null) {
            error(tr("这不是有效的备份文件。", "This isn't a valid backup file.", "Это не файл резервной копии."))
        }
        val format = root.optInt("format", 0)
        if (format > FORMAT) {
            error(
                tr(
                    "这份备份来自更新版本的应用，请先升级应用再恢复。",
                    "This backup is from a newer version of the app. Update the app, then restore.",
                    "Эта копия создана более новой версией приложения. Обновите приложение и повторите.",
                ),
            )
        }
        val restored = runCatching { AppStateStore.normalize(AppStateStore.parseState(state)) }.getOrElse {
            error(tr("备份文件已损坏，无法读取。", "The backup file is damaged and can't be read.", "Файл резервной копии повреждён."))
        }
        // Tied to the phone it ran on: start disconnected, nothing to resume.
        return restored.copy(settings = restored.settings.copy(resumeConnectionOnLaunch = false))
    }

    /** A file name such as hopoint-backup-20261124.json. */
    fun fileName(nowMs: Long): String {
        val date = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date(nowMs))
        return "hopoint-backup-$date.json"
    }

    /**
     * Settings keys stripped from an anonymized export: credentials and
     * anything that can hold secrets. Subscription links and node passwords
     * never reach this file at all — it holds settings only, no nodes, no
     * subscriptions, no rule content.
     */
    private val ANONYMIZED_SETTINGS_KEYS = setOf(
        "tailscaleAuthKey",
        "webDavUsername",
        "webDavPassword",
        "webDavServerUrl",
        "customConfigText",
    )

    /**
     * Anonymous settings export (F6, Hiddify ExportSettingsTile): settings
     * only, with the keys above removed, so the file can be shared for
     * troubleshooting without leaking anything private. The full backup
     * ([export]) and WebDAV are untouched.
     */
    fun exportSettingsAnonymized(state: PersistedAppState, appVersion: String, nowMs: Long): String {
        val settings = AppStateStore.serializeState(AppStateStore.normalize(state)).optJSONObject("settings") ?: JSONObject()
        ANONYMIZED_SETTINGS_KEYS.forEach { settings.remove(it) }
        return JSONObject()
            .put("app", APP)
            .put("format", FORMAT)
            .put("kind", "settings-anonymous")
            .put("appVersion", appVersion)
            .put("exportedAtMs", nowMs)
            .put("settings", settings)
            .toString(2)
    }

    /** A file name such as hopoint-settings-20261124.json. */
    fun settingsFileName(nowMs: Long): String {
        val date = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date(nowMs))
        return "hopoint-settings-$date.json"
    }

    /**
     * The settings in an anonymized export, merged onto [currentState]
     * (Hiddify's `_importJson` rule: only keys present in the file are
     * applied; anything missing keeps its local value). That is what makes
     * an anonymized file safe to import: the stripped credentials
     * (tailscaleAuthKey, WebDAV account, customConfigText) are absent from
     * the file, so the local ones survive instead of being reset to empty
     * by the state parser's defaults.
     *
     * developerMode is local-only and never imported: a file must not
     * silently switch the diagnostics gate on.
     *
     * Throws with a message for the user when [text] isn't one.
     */
    fun parseSettings(text: String, currentState: PersistedAppState): AppSettings {
        val root = runCatching { JSONObject(text) }.getOrNull()
            ?: error(tr("这不是有效的设置文件。", "This isn't a valid settings file.", "Это не файл настроек."))
        if (root.optString("app") != APP || root.optString("kind") != "settings-anonymous") {
            error(tr("这不是匿名导出的设置文件，请导入从“匿名导出设置”导出的文件。", "This isn't an anonymously exported settings file. Import a file exported from “Anonymous settings export”.", "Это не анонимно экспортированный файл настроек. Импортируйте файл из «Анонимный экспорт настроек»."))
        }
        if (root.optInt("format", 0) > FORMAT) {
            error(
                tr(
                    "这份设置来自更新版本的应用，请先升级应用再导入。",
                    "These settings are from a newer version of the app. Update the app, then import.",
                    "Эти настройки созданы более новой версией приложения. Обновите приложение и повторите.",
                ),
            )
        }
        val settingsJson = root.optJSONObject("settings")
            ?: error(tr("设置文件已损坏，无法读取。", "The settings file is damaged and can't be read.", "Файл настроек повреждён."))
        val merged = JSONObject(
            (AppStateStore.serializeState(AppStateStore.normalize(currentState)).optJSONObject("settings") ?: JSONObject()).toString(),
        )
        val keys = settingsJson.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (key == "developerMode") continue
            merged.put(key, settingsJson.get(key))
        }
        return AppStateStore.normalize(AppStateStore.parseState(JSONObject().put("settings", merged))).settings
    }
}
