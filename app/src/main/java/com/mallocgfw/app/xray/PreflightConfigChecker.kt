package com.mallocgfw.app.xray

import com.mallocgfw.app.model.tr

/**
 * Outcome of the U2 whole-config preflight.
 *
 * The last gate before the core starts: the final config, exactly as it
 * would be handed to `runXray` (runtime `env` included), is first given to
 * the core itself for validation — libXray's `testXray` invoke method,
 * which loads the config, constructs a temporary Xray instance and closes
 * it without ever calling `Start`. A rejection means the core would have
 * refused the config at start time; catching it here turns a silent
 * "tapped connect, core restart-loops" failure into a page state that
 * names the reason.
 *
 * This type is deliberately its own: it is not a general failure taxonomy.
 * In the start path (XrayCoreManager) a [Rejected] is mapped onto
 * [CoreFailureCategory.Config], so a preflight failure takes the same
 * no-auto-retry path as a core rejection.
 */
sealed interface PreflightResult {
    data object Passed : PreflightResult

    /** The core refused the config; [coreMessage] is its raw error text, if any. */
    data class Rejected(val coreMessage: String?) : PreflightResult
}

/** The native seam's raw answer: whether the core accepted the config, and its error text. */
data class PreflightNativeResponse(
    val success: Boolean,
    val error: String? = null,
)

/**
 * Runs the preflight through an injectable native seam ([nativeTest]):
 * production wires it to `LibXray.invoke("testXray", …)` (see
 * XrayCoreManager), unit tests substitute a fake core, because the JVM
 * cannot load the native library.
 */
class PreflightConfigChecker(
    private val nativeTest: (String) -> PreflightNativeResponse,
) {
    fun check(configJson: String): PreflightResult {
        val response = nativeTest(configJson)
        return if (response.success) {
            PreflightResult.Passed
        } else {
            PreflightResult.Rejected(response.error?.trim()?.takeIf { it.isNotBlank() })
        }
    }

    companion object {
        /** The page-state wording for a rejection: the fixed prefix plus the core's own reason. */
        fun failureMessage(result: PreflightResult.Rejected): String {
            val reason = result.coreMessage?.takeIf { it.isNotBlank() }
                ?: tr("核心未给出具体原因", "the core gave no specific reason", "ядро не указало конкретную причину")
            return tr(
                "配置预检未通过：$reason",
                "Config preflight failed: $reason",
                "Предварительная проверка конфигурации не пройдена: $reason",
            )
        }
    }
}
