package com.mallocgfw.app.xray

import com.mallocgfw.app.model.AppTextLanguage
import com.mallocgfw.app.model.NodeIncompatibleException
import com.mallocgfw.app.model.TextLanguage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Baseline §6 / A-F7: the structured failure classification. A
 * deterministic Config failure must be recognised however it arrives
 * (typed exception from the config layer, or the category the core
 * manager recorded on its snapshot), must never be auto-retryable, and
 * must never surface the core's raw English text as the user message.
 */
class CoreFailureTest {

    private var previousLanguage: TextLanguage? = null

    @Before
    fun useChinese() {
        previousLanguage = AppTextLanguage.current
        AppTextLanguage.current = TextLanguage.Chinese
    }

    @After
    fun restoreLanguage() {
        previousLanguage?.let { AppTextLanguage.current = it }
    }

    @Test
    fun nodeIncompatibleIsConfig() {
        assertEquals(
            CoreFailureCategory.Config,
            CoreFailure.classify(NodeIncompatibleException("REALITY 只支持 tcp、xhttp、grpc 传输")),
        )
    }

    @Test
    fun wrappedNodeIncompatibleIsConfig() {
        val wrapped = IllegalStateException("start failed", NodeIncompatibleException("节点不兼容"))
        assertEquals(CoreFailureCategory.Config, CoreFailure.classify(wrapped))
    }

    @Test
    fun illegalArgumentIsLocal() {
        assertEquals(
            CoreFailureCategory.Local,
            CoreFailure.classify(IllegalArgumentException("请先选择需要代理的应用。")),
        )
    }

    @Test
    fun securityExceptionIsLocal() {
        assertEquals(
            CoreFailureCategory.Local,
            CoreFailure.classify(SecurityException("VPN permission revoked")),
        )
    }

    @Test
    fun plainStartFailureIsLocal() {
        // Every core-start failure arrives wrapped as IllegalStateException;
        // without a snapshot category it keeps the conservative local reading.
        assertEquals(
            CoreFailureCategory.Local,
            CoreFailure.classify(IllegalStateException("core failed")),
        )
        assertEquals(CoreFailureCategory.Local, CoreFailure.classify(RuntimeException("boom")))
        assertEquals(CoreFailureCategory.Local, CoreFailure.classify(null))
    }

    @Test
    fun droppedEstablishedSessionIsNetwork() {
        assertEquals(
            CoreFailureCategory.Network,
            CoreFailure.classify(RuntimeException("tunnel died"), sessionEstablished = true),
        )
    }

    @Test
    fun snapshotCategoryWinsOverExceptionType() {
        // attempt() wraps a core rejection in IllegalStateException; the
        // recorded category is what makes it Config, not the wrapper type.
        assertEquals(
            CoreFailureCategory.Config,
            CoreFailure.classify(
                IllegalStateException("REALITY only supports RAW, XHTTP and gRPC for now."),
                snapshotCategory = CoreFailureCategory.Config,
            ),
        )
        assertEquals(
            CoreFailureCategory.Local,
            CoreFailure.classify(
                IllegalStateException("never reached running"),
                sessionEstablished = true,
                snapshotCategory = CoreFailureCategory.Local,
            ),
        )
    }

    @Test
    fun configBeatsSessionEstablished() {
        assertEquals(
            CoreFailureCategory.Config,
            CoreFailure.classify(NodeIncompatibleException("节点不兼容"), sessionEstablished = true),
        )
    }

    @Test
    fun onlyConfigIsNotAutoRetryable() {
        assertFalse(CoreFailure.isAutoRetryable(CoreFailureCategory.Config))
        assertTrue(CoreFailure.isAutoRetryable(CoreFailureCategory.Network))
        assertTrue(CoreFailure.isAutoRetryable(CoreFailureCategory.Local))
    }

    @Test
    fun userFacingConfigMessageTranslatesRawCoreText() {
        val message = CoreFailure.userFacingMessage(
            CoreFailureCategory.Config,
            "failed to build outbound config: REALITY only supports RAW, XHTTP and gRPC for now.",
        )
        assertTrue(message.startsWith("节点配置被核心拒绝："))
        assertTrue(message.contains("REALITY"))
    }

    @Test
    fun userFacingConfigMessageKeepsChineseReason() {
        val reason = "REALITY 与当前传输方式不兼容，请改用 tcp、xhttp 或 grpc"
        assertEquals(reason, CoreFailure.userFacingMessage(CoreFailureCategory.Config, reason))
    }

    @Test
    fun userFacingConfigMessageWithoutRawText() {
        val message = CoreFailure.userFacingMessage(CoreFailureCategory.Config, null)
        assertTrue(message.contains("节点配置不兼容"))
    }

    @Test
    fun userFacingOtherCategoriesKeepMessage() {
        assertEquals("本地错误", CoreFailure.userFacingMessage(CoreFailureCategory.Local, "本地错误"))
        assertEquals("连接中断", CoreFailure.userFacingMessage(CoreFailureCategory.Network, "连接中断"))
    }
}
