package com.mallocgfw.app.xray

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * A-F8 附带 (2026-12-06): beginConnect's failure text used to prefer the
 * core snapshot's message unconditionally, so a failure raised before /
 * outside the core (no TUN fd, revoked permission, tunnel setup) was
 * described by whatever stale progress line the snapshot still held
 * ("正在启动 Xray 内核…", "官方 Xray 内核已就绪"). The snapshot message is
 * only the failure's own text when the snapshot is in Failed state.
 */
class CoreFailureRawMessageTest {

    @Test
    fun failedSnapshotMessageDescribesTheFailure() {
        assertEquals(
            "节点配置被核心拒绝",
            CoreFailure.rawFailureMessage(
                snapshotStatus = XrayCoreStatus.Failed,
                snapshotMessage = "节点配置被核心拒绝",
                errorMessage = "core start failed",
            ),
        )
    }

    @Test
    fun staleSnapshotMessageIsIgnoredWhenNotFailed() {
        assertEquals(
            "no TUN fd",
            CoreFailure.rawFailureMessage(
                snapshotStatus = XrayCoreStatus.Starting,
                snapshotMessage = "正在启动 Xray 内核…",
                errorMessage = "no TUN fd",
            ),
        )
        assertEquals(
            "permission revoked",
            CoreFailure.rawFailureMessage(
                snapshotStatus = XrayCoreStatus.Running,
                snapshotMessage = "官方 Xray 内核已就绪",
                errorMessage = "permission revoked",
            ),
        )
        assertEquals(
            "tunnel setup failed",
            CoreFailure.rawFailureMessage(
                snapshotStatus = XrayCoreStatus.Idle,
                snapshotMessage = "Xray 已停止",
                errorMessage = "tunnel setup failed",
            ),
        )
    }

    @Test
    fun blankFailedSnapshotMessageFallsBackToError() {
        assertEquals(
            "boom",
            CoreFailure.rawFailureMessage(
                snapshotStatus = XrayCoreStatus.Failed,
                snapshotMessage = "  ",
                errorMessage = "boom",
            ),
        )
        assertNull(
            CoreFailure.rawFailureMessage(
                snapshotStatus = XrayCoreStatus.Idle,
                snapshotMessage = null,
                errorMessage = null,
            ),
        )
    }
}
