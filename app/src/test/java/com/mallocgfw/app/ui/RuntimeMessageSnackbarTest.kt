package com.mallocgfw.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T3-1 (2026-12-05): `runtimeMessage` was only rendered in
 * NodeDetailScreen and never cleared. The ~60 write points on other
 * screens (scan failure, camera denied, 0-node power tap, Tailscale
 * errors, VPN permission refused…) were invisible, and an old message
 * resurfaced in whatever unrelated detail page the user opened next.
 * The fix routes every message through the root snackbar and clears it
 * after a few seconds (LaunchedEffect in MallocGfwApp, same pattern as
 * settingsMessage / ruleMessage). These tests pin the routing decision
 * so the snackbar step cannot silently drop messages again: any real
 * message must be shown, blanks and the filtered startup notice must not.
 */
class RuntimeMessageSnackbarTest {

    @Test
    fun realMessageGoesToSnackbar() {
        assertTrue(shouldShowRuntimeMessageAsSnackbar("二维码内容无法识别为订阅或节点链接。"))
        assertTrue(shouldShowRuntimeMessageAsSnackbar("请先导入并选择一个节点。"))
        assertTrue(shouldShowRuntimeMessageAsSnackbar("未授予相机权限，无法扫码导入。"))
    }

    @Test
    fun blankMessageDoesNotGoToSnackbar() {
        assertFalse(shouldShowRuntimeMessageAsSnackbar(null))
        assertFalse(shouldShowRuntimeMessageAsSnackbar(""))
        assertFalse(shouldShowRuntimeMessageAsSnackbar("   "))
    }

    @Test
    fun coreReadyNoticeIsFilteredLikeTheDetailNoteBox() {
        // Mirrors the NoteBox filter in MainScreens.kt: the startup
        // "official Xray core is ready" notice is not an action result
        // and is never displayed anywhere.
        assertFalse(shouldShowRuntimeMessageAsSnackbar("官方 Xray 内核已就绪"))
    }
}
