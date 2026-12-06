package com.mallocgfw.app.ui

import java.io.File
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The no-black-bar invariant (user instruction, repeated 2026-12-06 after
 * the 1.0.3 real-device build still showed two): no Snackbar and no Toast
 * is ever presented, anywhere in the app. The root SnackbarHost and the
 * showAppSnackbar queue were removed outright, so there is no channel
 * left to post to; these tests pin the three seams that used to feed it
 * plus the source-level absence of the presentation APIs, so a future
 * change cannot silently reconnect a message source to a floating
 * notice. Messages still exist as page state (runtimeMessage and the
 * per-screen message states); only the presentation channel is gone.
 */
class NoSnackbarInvariantTest {

    @Test
    fun runtimeMessagesNeverBecomeSnackbar() {
        // Real action results that the old T3-1 routing surfaced.
        assertNull(snackbarMessageForRuntimeMessage("二维码内容无法识别为订阅或节点链接。"))
        assertNull(snackbarMessageForRuntimeMessage("请先导入并选择一个节点。"))
        assertNull(snackbarMessageForRuntimeMessage("未授予相机权限，无法扫码导入。"))
        assertNull(snackbarMessageForRuntimeMessage("已复制"))
        // The 1.0.3 real-device black bars.
        assertNull(snackbarMessageForRuntimeMessage("正在准备官方 Xray 资产…"))
        assertNull(snackbarMessageForRuntimeMessage("这 192 个节点 15 分钟内已测过，已跳过；要全部重测请在设置 → 通用 → 测速里打开“重测已测节点”。"))
        assertNull(snackbarMessageForRuntimeMessage("测速完成：192 个，另跳过 192 个（15 分钟内已测）。"))
        // Startup notice and blanks.
        assertNull(snackbarMessageForRuntimeMessage("官方 Xray 内核已就绪"))
        assertNull(snackbarMessageForRuntimeMessage(null))
        assertNull(snackbarMessageForRuntimeMessage(""))
        assertNull(snackbarMessageForRuntimeMessage("   "))
    }

    @Test
    fun coreInitSuccessNeverBecomesRuntimeMessage() {
        // Startup path: core.initialize() can return the stale Preparing
        // text while the status flow still lags the Ready snapshot; the
        // launch LaunchedEffect used to copy it into runtimeMessage,
        // which the old routing then put on a black bar over the
        // launch/onboarding screen.
        assertNull(runtimeMessageForCoreInitSuccess("正在准备官方 Xray 资产…"))
        assertNull(runtimeMessageForCoreInitSuccess("官方 Xray 内核已就绪"))
        assertNull(runtimeMessageForCoreInitSuccess(null))
        assertNull(runtimeMessageForCoreInitSuccess(""))
    }

    @Test
    fun mainSourcesContainNoSnackbarOrToastPresentationApi() {
        val mainRoot = locateMainSourceRoot()
        val forbidden = listOf(
            "SnackbarHost",
            "showSnackbar",
            "showAppSnackbar",
            "Toast.makeText",
            "android.widget.Toast",
        )
        val offenders = mutableListOf<String>()
        mainRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val text = file.readText()
                forbidden.forEach { token ->
                    if (text.contains(token)) {
                        offenders += "${file.path}: $token"
                    }
                }
            }
        assertTrue(
            "Snackbar/Toast presentation APIs must not return to main sources: $offenders",
            offenders.isEmpty(),
        )
    }

    private fun locateMainSourceRoot(): File {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        repeat(8) {
            val current = dir ?: return@repeat
            listOf(
                File(current, "src/main/java"),
                File(current, "app/src/main/java"),
            ).firstOrNull { it.isDirectory }?.let { return it }
            dir = current.parentFile
        }
        fail("Could not locate main source root from ${System.getProperty("user.dir")}")
        throw AssertionError("unreachable")
    }
}
