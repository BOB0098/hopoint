package com.mallocgfw.app.xray

import com.mallocgfw.app.model.AppTextLanguage
import com.mallocgfw.app.model.TextLanguage
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * U2 preflight, exercised through the injectable native seam with a fake
 * core that mimics the real one's one hard rule used here: REALITY over a
 * transport other than RAW/XHTTP/gRPC is refused at config-build time
 * ("REALITY only supports RAW, XHTTP and gRPC for now."). The production
 * seam is `LibXray.invoke("testXray", …)`, which the JVM cannot load.
 */
class PreflightConfigCheckerTest {

    @Before
    fun chineseMessages() {
        AppTextLanguage.current = TextLanguage.Chinese
    }

    /** A fake core: rejects reality+ws like the real core, accepts the rest. */
    private fun fakeCore(configJson: String): PreflightNativeResponse {
        val config = JSONObject(configJson)
        val outbounds = config.getJSONArray("outbounds")
        for (index in 0 until outbounds.length()) {
            val stream = outbounds.getJSONObject(index).optJSONObject("streamSettings") ?: continue
            if (stream.optString("security") == "reality" && stream.optString("network") == "ws") {
                return PreflightNativeResponse(
                    success = false,
                    error = "failed to build outbound config: REALITY only supports RAW, XHTTP and gRPC for now.",
                )
            }
        }
        return PreflightNativeResponse(success = true)
    }

    private fun configWith(network: String, security: String): String = JSONObject().apply {
        put(
            "outbounds",
            org.json.JSONArray().put(
                JSONObject().apply {
                    put("protocol", "vless")
                    put(
                        "streamSettings",
                        JSONObject().apply {
                            put("network", network)
                            put("security", security)
                        },
                    )
                },
            ),
        )
    }.toString()

    @Test
    fun realityOverWebsocketIsRejectedBeforeAnyStart() {
        val checker = PreflightConfigChecker(::fakeCore)
        var starts = 0
        // The wiring contract in XrayCoreManager.attempt(): runXray is only
        // invoked on Passed; a Rejected short-circuits the start.
        when (val result = checker.check(configWith(network = "ws", security = "reality"))) {
            is PreflightResult.Rejected -> Unit // start never attempted
            PreflightResult.Passed -> starts++
        }
        assertEquals(0, starts)
        val result = checker.check(configWith(network = "ws", security = "reality"))
        assertTrue(result is PreflightResult.Rejected)
        assertEquals(
            "failed to build outbound config: REALITY only supports RAW, XHTTP and gRPC for now.",
            (result as PreflightResult.Rejected).coreMessage,
        )
    }

    @Test
    fun legalRealityConfigPasses() {
        val checker = PreflightConfigChecker(::fakeCore)
        assertEquals(
            PreflightResult.Passed,
            checker.check(configWith(network = "tcp", security = "reality")),
        )
        assertEquals(
            PreflightResult.Passed,
            checker.check(configWith(network = "ws", security = "tls")),
        )
    }

    @Test
    fun failureMessageNeverEmbedsTheCoreReason() {
        // The core reason is raw English core text: it belongs in the log
        // (Rejected.coreMessage), never in the page-state wording.
        val message = PreflightConfigChecker.failureMessage(
            PreflightResult.Rejected("REALITY only supports RAW, XHTTP and gRPC for now."),
        )
        assertEquals("配置预检未通过：节点配置不兼容，核心拒绝启动，请更换节点或修正节点配置。", message)
        assertFalse(message.contains("REALITY"))
    }

    @Test
    fun failureMessageFallsBackWhenTheCoreSaysNothing() {
        val checker = PreflightConfigChecker { PreflightNativeResponse(success = false, error = "  ") }
        val result = checker.check(configWith(network = "tcp", security = "reality"))
        assertTrue(result is PreflightResult.Rejected)
        assertEquals(
            "配置预检未通过：节点配置不兼容，核心拒绝启动，请更换节点或修正节点配置。",
            PreflightConfigChecker.failureMessage(result as PreflightResult.Rejected),
        )
    }
}
