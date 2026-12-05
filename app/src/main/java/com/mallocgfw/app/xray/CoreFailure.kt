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
     * The message that may be shown to the user for a failure. A Config
     * failure whose recorded message is already a user-readable (Chinese)
     * incompatibility reason is used as-is; a raw libXray rejection is
     * never shown verbatim — it becomes a short translated summary, and
     * the original text stays in the log (the callers log it separately).
     * Other categories keep their message, which is already translated
     * at its source.
     */
    fun userFacingMessage(category: CoreFailureCategory, rawMessage: String?): String {
        val raw = rawMessage?.trim().orEmpty()
        if (category != CoreFailureCategory.Config) {
            return raw.ifBlank {
                tr("VPN 建立失败。", "Couldn't set up the VPN.", "Не удалось установить VPN.")
            }
        }
        if (raw.isBlank()) {
            return tr(
                "节点配置不兼容，核心拒绝启动，请更换节点或修正节点配置。",
                "This node's config is incompatible and the core refused to start. Switch nodes or fix the node's config.",
                "Конфигурация узла несовместима, ядро отказалось запускаться. Смените узел или исправьте его конфигурацию.",
            )
        }
        if (raw.any { it in '一'..'鿿' }) return raw
        val short = raw.take(MAX_CORE_REASON_CHARS)
        return tr(
            "节点配置被核心拒绝：$short",
            "Node config rejected by the core: $short",
            "Ядро отклонило конфигурацию узла: $short",
        )
    }

    private const val MAX_CORE_REASON_CHARS = 120
}
