package com.mallocgfw.app.ui

import com.mallocgfw.app.model.ConnectionStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T2-2: [canSelectServerNow] — tapping a node while the connection is
 * transitioning must be a no-op. Before the fix, only Disconnecting was
 * blocked: a tap on another node during Connecting moved the selection
 * to the new node and set manualPaused=true, but connectOrSwitchServer
 * only runs when Connected, so the in-flight connection completed and
 * the selection snapped back — leaving a spurious manual pause behind.
 */
class SelectServerGuardTest {

    @Test
    fun `selecting is allowed when disconnected`() {
        assertTrue(canSelectServerNow(ConnectionStatus.Disconnected))
    }

    @Test
    fun `selecting is allowed when connected`() {
        assertTrue(canSelectServerNow(ConnectionStatus.Connected))
    }

    @Test
    fun `selecting is blocked while connecting`() {
        assertFalse(canSelectServerNow(ConnectionStatus.Connecting))
    }

    @Test
    fun `selecting is blocked while disconnecting`() {
        assertFalse(canSelectServerNow(ConnectionStatus.Disconnecting))
    }
}
