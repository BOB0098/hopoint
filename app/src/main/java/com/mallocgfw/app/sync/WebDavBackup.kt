package com.mallocgfw.app.sync

import com.mallocgfw.app.core.AppController
import com.mallocgfw.app.model.AppSettings
import com.mallocgfw.app.model.ConfigBackup
import com.mallocgfw.app.model.PersistedAppState
import com.mallocgfw.app.model.tr

/**
 * WebDAV is a transport for the existing backup, not a new backup format:
 * the payload is exactly [ConfigBackup.export] (same JSON, same contents,
 * same "not encrypted" warning as the file export), stored under one fixed
 * name on the server so a download always finds the latest backup.
 * FlClash does the same split (its ZIP goes to WebDAV or to a local file);
 * Hopoint's split is JSON to WebDAV or to a local file.
 */
object WebDavBackup {
    /** One fixed name: a backup overwrites the previous one, like OneXray's bound file. */
    const val BACKUP_FILE_NAME = "hopoint-backup.json"

    data class Config(
        val serverUrl: String,
        val username: String,
        val password: String,
        val autoBackup: Boolean,
        val lastBackupMs: Long,
    )

    /** Null when the server isn't configured (or the saved address is invalid): nothing to sync. */
    fun configOf(settings: AppSettings): Config? {
        val server = settings.webDavServerUrl.trim()
        if (server.isBlank() || settings.webDavUsername.isBlank() || settings.webDavPassword.isEmpty()) return null
        if (!isValidWebDavServerUrl(server)) return null
        return Config(
            serverUrl = server.trimEnd('/'),
            username = settings.webDavUsername.trim(),
            password = settings.webDavPassword,
            autoBackup = settings.webDavAutoBackup,
            lastBackupMs = settings.webDavLastBackupMs,
        )
    }

    /** Ping + list: proves the server answers and the backup directory is readable. */
    fun testConnection(config: Config) {
        val client = WebDavClient(config.serverUrl, config.username, config.password)
        try {
            client.ping()
            client.list()
        } catch (error: WebDavException) {
            throw userErrorFor(error)
        }
    }

    /** Uploads the current state as a backup. Returns the backup time (ms); the caller records it. */
    fun uploadNow(config: Config, state: PersistedAppState, appVersion: String): Long {
        val nowMs = System.currentTimeMillis()
        val text = ConfigBackup.export(state, appVersion, nowMs)
        val client = WebDavClient(config.serverUrl, config.username, config.password)
        try {
            client.upload(BACKUP_FILE_NAME, text.toByteArray(Charsets.UTF_8))
        } catch (error: WebDavException) {
            throw userErrorFor(error)
        }
        return nowMs
    }

    /** The backup file's text, for the existing [ConfigBackup.parse] + confirmation flow. */
    fun downloadText(config: Config): String {
        val client = WebDavClient(config.serverUrl, config.username, config.password)
        val bytes = try {
            client.download(BACKUP_FILE_NAME)
        } catch (error: WebDavException) {
            if (error.statusCode == 404) {
                throw IllegalStateException(
                    tr("WebDAV 服务器上还没有备份文件，请先备份一次。", "There is no backup on the WebDAV server yet. Back up once first.", "На сервере WebDAV пока нет резервной копии. Сначала сделайте её."),
                    error,
                )
            }
            throw userErrorFor(error)
        }
        return String(bytes, Charsets.UTF_8)
    }

    /** Records a successful backup (manual or automatic) in settings. */
    fun markBackedUp(nowMs: Long) {
        AppController.edit { it.copy(settings = it.settings.copy(webDavLastBackupMs = nowMs)) }
    }

    internal fun userErrorFor(error: WebDavException): IllegalStateException {
        val message = when (error.statusCode) {
            // C8: a server demanding Digest SHA-256 (or any non-MD5
            // algorithm) is an unsupported auth scheme, not a wrong
            // password — say so, and say what to change server-side.
            401 -> if (error.unsupportedAuth != null) {
                tr(
                    "WebDAV 服务器要求使用 Digest ${error.unsupportedAuth} 认证，本应用只支持 Digest MD5 与 Basic 认证，请在服务器上改用 Basic 认证。",
                    "The WebDAV server requires Digest ${error.unsupportedAuth} authentication, which this app doesn't support (Digest MD5 and Basic only). Switch the server to Basic authentication.",
                    "Сервер WebDAV требует аутентификацию Digest ${error.unsupportedAuth}, которая не поддерживается (только Digest MD5 и Basic). Переключите сервер на Basic.",
                )
            } else {
                tr("WebDAV 账号或密码不对，请检查后重试。", "Wrong WebDAV username or password.", "Неверное имя или пароль WebDAV.")
            }
            403 -> tr("WebDAV 服务器拒绝访问，请检查账号权限。", "The WebDAV server refused access. Check the account's permissions.", "Сервер WebDAV отказал в доступе.")
            404 -> tr("WebDAV 服务器上没有这个位置，请检查服务器地址。", "That location doesn't exist on the WebDAV server. Check the server address.", "Такого места на сервере WebDAV нет.")
            -1 -> tr("WebDAV 服务器重定向次数过多。", "The WebDAV server redirected too many times.", "Сервер WebDAV перенаправляет слишком много раз.")
            else -> tr(
                "WebDAV 请求失败：服务器返回 HTTP ${error.statusCode}。",
                "WebDAV request failed: the server returned HTTP ${error.statusCode}.",
                "Запрос WebDAV не удался: сервер вернул HTTP ${error.statusCode}.",
            )
        }
        return IllegalStateException(message, error)
    }
}
