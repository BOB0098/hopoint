package com.mallocgfw.app.ui

import org.junit.Assert.assertNull
import org.junit.Test

/**
 * A-F8 (2026-12-06): every xraySnapshot.message / vpnSnapshot.message used
 * to be forwarded unconditionally to runtimeMessage, which the root
 * LaunchedEffect routes to the Snackbar — the "black toast" showing raw
 * core text / stale progress lines on every core state change. The two
 * snapshot effects in MallocGfwApp now go through
 * [snackbarMessageForSnapshotMessage], which must never produce a
 * Snackbar message: snapshot messages are page state (VpnRuntimeStore →
 * home status area), not transient notices. These tests pin that for the
 * representative message shapes, including a failure text and the core
 * startup notices.
 */
class SnapshotMessageSnackbarTest {

    @Test
    fun coreFailureTextNeverBecomesSnackbar() {
        assertNull(snackbarMessageForSnapshotMessage("failed to build outbound config with tag keetop-0"))
        assertNull(snackbarMessageForSnapshotMessage("节点配置被核心拒绝：REALITY only supports RAW, XHTTP and gRPC for now"))
    }

    @Test
    fun vpnRuntimeMessageNeverBecomesSnackbar() {
        assertNull(snackbarMessageForSnapshotMessage("VPN 建立失败。"))
        assertNull(snackbarMessageForSnapshotMessage("系统 VPN 已建立，Xray 正在运行"))
        assertNull(snackbarMessageForSnapshotMessage("正在建立系统 VPN 隧道…"))
    }

    @Test
    fun coreStartupNoticesNeverBecomeSnackbar() {
        assertNull(snackbarMessageForSnapshotMessage("官方 Xray 内核已就绪"))
        assertNull(snackbarMessageForSnapshotMessage("正在启动 Xray 内核…"))
        assertNull(snackbarMessageForSnapshotMessage("Xray 已停止"))
    }

    @Test
    fun blankAndNullSnapshotMessagesStayNull() {
        assertNull(snackbarMessageForSnapshotMessage(null))
        assertNull(snackbarMessageForSnapshotMessage(""))
        assertNull(snackbarMessageForSnapshotMessage("   "))
    }
}
