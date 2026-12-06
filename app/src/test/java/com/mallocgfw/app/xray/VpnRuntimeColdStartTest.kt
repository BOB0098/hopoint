package com.mallocgfw.app.xray

import com.mallocgfw.app.model.ConnectionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 1.0.3 real-device feedback, problem 2 (cold start): a failure written
 * by a previous session was persisted in VpnRuntimeStore and shown on
 * Home verbatim at the next cold start. The cold-start load must reset
 * to the neutral disconnected snapshot when the VPN service is not
 * running in this process, and must keep the live snapshot when it is.
 */
class VpnRuntimeColdStartTest {

    private val realityRaw =
        "infra/conf: failed to build outbound config with tag keetop-0: " +
            "REALITY only supports RAW, XHTTP and gRPC for now."

    @Test
    fun coldStartDropsPersistedFailureWhenServiceIsNotRunning() {
        val persisted = VpnRuntimeSnapshot(
            status = ConnectionStatus.Disconnected,
            activeServerId = "jp-1",
            message = realityRaw,
            failureCategory = CoreFailureCategory.Config,
        )
        val restored = VpnRuntimeStore.coldStartSnapshot(persisted, serviceRunning = false)
        assertEquals(VpnRuntimeSnapshot(), restored)
        assertEquals(ConnectionStatus.Disconnected, restored.status)
        assertNull(restored.message)
        assertNull(restored.failureCategory)
        assertNull(restored.activeServerId)
    }

    @Test
    fun coldStartDropsPersistedConnectedWhenServiceIsNotRunning() {
        val persisted = VpnRuntimeSnapshot(
            status = ConnectionStatus.Connected,
            activeServerId = "jp-1",
            connectedAtMs = 1_700_000_000_000L,
        )
        val restored = VpnRuntimeStore.coldStartSnapshot(persisted, serviceRunning = false)
        assertEquals(VpnRuntimeSnapshot(), restored)
    }

    @Test
    fun coldStartKeepsLiveSnapshotWhenServiceIsRunning() {
        val persisted = VpnRuntimeSnapshot(
            status = ConnectionStatus.Connected,
            activeServerId = "jp-1",
            connectedAtMs = 1_700_000_000_000L,
        )
        assertEquals(persisted, VpnRuntimeStore.coldStartSnapshot(persisted, serviceRunning = true))
    }
}
