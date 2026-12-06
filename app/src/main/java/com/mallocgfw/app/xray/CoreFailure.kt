package com.mallocgfw.app.xray

import com.mallocgfw.app.model.NodeIncompatibleException
import com.mallocgfw.app.model.tr

/**
 * Structured category of a core / connect failure (baseline §6, audit
 * A-F7). Before this existed, every core-start failure was flattened into
 * an [IllegalStateException] carrying a message string, so a permanent
 * configuration error (e.g. REALITY combined with an unsupported
 * transport, which the core rejects on every attempt) was retried by the
 * backoff reconnect, the failed-switch recovery and the UI fallback
 * reconnect alike, and never recorded against the node.
 *
 * - [Config]: deterministic — the same node/config fails the same way
 *   every time. Never auto-retried; recorded against the node so
 *   automatic selection can evict it; shown to the user as a fixable
 *   configuration problem.
 * - [Network]: a session that was up went down. The only category that
 *   takes the existing backoff reconnect.
 * - [Local]: everything else at start-up time — a setting the user must
 *   fix ([IllegalArgumentException]), a revoked VPN permission
 *   ([SecurityException]), a local resource problem (no TUN fd, core
 *   never reached the running state). Not the node's fault, so it is not
 *   recorded against the node either; also not retried by the backoff
 *   (the pre-existing conservative reading of `noteConnectFailure…`).
 */
enum class CoreFailureCategory {
    Config,
    Network,
    Local,
}

object CoreFailure {

    /**
     * Classifies one failure. [snapshotCategory] — the category the core
     * manager recorded on its snapshot when the failure happened (a core
     * rejection is [CoreFailureCategory.Config], a core that never
     * reached the running state is [CoreFailureCategory.Local]) — wins
     * over guessing from the exception, because `attempt()` wraps core
     * rejections in a plain [IllegalStateException].
     *
     * [sessionEstablished]: the failure dropped a session that had been
     * up. That is the [CoreFailureCategory.Network] case; it is only
     * consulted after the deterministic checks, so a config error found
     * while re-establishing a session is still Config.
     */
    fun classify(
        error: Throwable?,
        sessionEstablished: Boolean = false,
        snapshotCategory: CoreFailureCategory? = null,
    ): CoreFailureCategory {
        if (snapshotCategory != null) return snapshotCategory
        var current: Throwable? = error
        while (current != null) {
            if (current is NodeIncompatibleException) return CoreFailureCategory.Config
            current = current.cause
        }
        if (sessionEstablished) return CoreFailureCategory.Network
        // IllegalArgumentException (a setting to fix), SecurityException
        // (permission revoked) and anything else raised before a session
        // exists are all local/global, never the node's fault.
        return CoreFailureCategory.Local
    }

    /**
     * A-F8 (2026-12-06): the raw message a connect failure in
     * XrayVpnService.beginConnect should be described by. The core
     * snapshot's message is only trusted when the snapshot is actually
     * in [XrayCoreStatus.Failed] — i.e. the core recorded it for THIS
     * failure. In every other state the snapshot message is a stale
     * progress line from an earlier step ("正在启动 Xray 内核…" /
     * "官方 Xray 内核已就绪"), and preferring it over the thrown error
     * (the old behaviour) presented that stale line as the failure
     * reason. Pure decision, pinned by unit test.
     */
    fun rawFailureMessage(
        snapshotStatus: XrayCoreStatus,
        snapshotMessage: String?,
        errorMessage: String?,
    ): String? =
        if (snapshotStatus == XrayCoreStatus.Failed && !snapshotMessage.isNullOrBlank()) {
            snapshotMessage
        } else {
            errorMessage
        }

    /** Whether the automatic backoff reconnect may retry this category. */
    fun isAutoRetryable(category: CoreFailureCategory): Boolean =
        category != CoreFailureCategory.Config

    /**
     * The message that may be shown to the user for a failure.
     *
     * This is a pure mapping, never a pass-through of core text: a raw
     * message that is already user-readable Chinese (a
     * [NodeIncompatibleException] reason, a translated line written at
     * its source) is kept as-is, but any other raw text — above all a
     * raw libXray rejection such as "infra/conf: \u2026 REALITY only
     * supports \u2026" — is replaced by the category's fixed translated
     * summary. The original text stays in the log (the callers log it
     * separately); it must never reach a screen, dialog or
     * notification. (Real-device feedback on 1.0.3: the old Config
     * branch appended the first 120 chars of the raw core text to the
     * Chinese prefix, so the home status area showed the English core
     * original verbatim.)
     */
    fun userFacingMessage(category: CoreFailureCategory, rawMessage: String?): String {
        val raw = rawMessage?.trim().orEmpty()
        if (raw.isNotBlank() && raw.any { it in '\u4e00'..'\u9fff' }) return raw
        return when (category) {
            CoreFailureCategory.Config -> tr(
                "节点配置不兼容，核心拒绝启动，请更换节点或修正节点配置。",
                "This node's config is incompatible and the core refused to start. Switch nodes or fix the node's config.",
                "Конфигурация узла несовместима, ядро отказалось запускаться. Смените узел или исправьте его конфигурацию.",
            )
            CoreFailureCategory.Network -> tr(
                "连接中断或网络不可达，请检查网络后重试。",
                "The connection dropped or the network is unreachable. Check the network and try again.",
                "Соединение прервано или сеть недоступна. Проверьте сеть и попробуйте снова.",
            )
            CoreFailureCategory.Local -> tr(
                "VPN 建立失败，请检查 VPN 权限与本地设置后重试。",
                "Couldn't set up the VPN. Check the VPN permission and local settings, then try again.",
                "Не удалось установить VPN. Проверьте разрешение VPN и локальные настройки, затем попробуйте снова.",
            )
        }
    }

    /**
     * The fallback for a snapshot whose failure category was not
     * recorded (older persisted state, a producer that never classified
     * its failure): Chinese raw text is kept, anything else becomes a
     * generic Chinese failure line — never the raw text.
     */
    private fun fallbackMessage(rawMessage: String?): String {
        val raw = rawMessage?.trim().orEmpty()
        if (raw.isNotBlank() && raw.any { it in '\u4e00'..'\u9fff' }) return raw
        return tr(
            "连接失败，请稍后重试。",
            "Connection failed. Please try again later.",
            "Не удалось подключиться. Попробуйте позже.",
        )
    }

    /**
     * What a UI surface may render for a snapshot's message: null stays
     * null (no message, no failure line), anything else goes through
     * [userFacingMessage] so a raw core string stored on a snapshot can
     * never be rendered verbatim.
     */
    fun displayMessage(category: CoreFailureCategory?, rawMessage: String?): String? =
        rawMessage?.takeIf { it.isNotBlank() }?.let {
            if (category != null) userFacingMessage(category, it) else fallbackMessage(it)
        }
}
