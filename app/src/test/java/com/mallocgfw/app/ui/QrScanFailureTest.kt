package com.mallocgfw.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * T3-2 (2026-12-05): a failed camera scan left the camera locked.
 * `cameraScanLocked` is set when a code is detected (to avoid
 * double-processing), but the failure path in `importScannedCode` only
 * wrote `runtimeMessage` — the scan page never learned the import
 * failed, so the lock was never reset, no retry was offered, and (before
 * T3-1) the reason was invisible too. The fix reports the failure to
 * the scan page (nonce + message); the page unlocks the camera and shows
 * the error. These tests pin the decision the page uses, so a failure
 * can never again be swallowed silently: any reported failure unlocks
 * and shows its message, and no failure means no unlock.
 */
class QrScanFailureTest {

    @Test
    fun noFailureReportedDoesNothing() {
        assertNull(qrScanFailureToShow(nonce = 0, message = null))
        assertNull(qrScanFailureToShow(nonce = 0, message = "二维码内容无法识别为订阅或节点链接。"))
    }

    @Test
    fun reportedFailureUnlocksAndShowsItsMessage() {
        assertEquals(
            "二维码内容无法识别为订阅或节点链接。",
            qrScanFailureToShow(nonce = 1, message = "二维码内容无法识别为订阅或节点链接。"),
        )
        assertEquals(
            "二维码里没有可导入的链接。",
            qrScanFailureToShow(nonce = 2, message = "二维码里没有可导入的链接。"),
        )
    }

    @Test
    fun failureWithoutMessageUnlocksNothing() {
        assertNull(qrScanFailureToShow(nonce = 1, message = null))
    }
}
