package com.mallocgfw.app.core.api

import com.mallocgfw.app.model.ConnectionStatus
import com.mallocgfw.app.xray.XrayCoreStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The phase table from docs/CORE_API_SPEC.md. These are the assertions a Go
 * implementation has to satisfy too; if one side changes, this fails first.
 */
class CoreStatusMappingTest {

    @Test
    fun aConnectingTunnelOutranksACoreThatSaysNothing() {
        val mapped = CoreStatusMapping.of(ConnectionStatus.Connecting, XrayCoreStatus.Idle)

        assertEquals(CorePhase.Connecting, mapped.phase)
        assertFalse(mapped.standalone)
    }

    @Test
    fun aFailedCoreWhileConnectingIsStillAConnectingTunnel() {
        // The service retries; showing "failed" here would hide the retry.
        val mapped = CoreStatusMapping.of(ConnectionStatus.Connecting, XrayCoreStatus.Failed)

        assertEquals(CorePhase.Connecting, mapped.phase)
    }

    @Test
    fun aFailedCoreWithTheTunnelDownIsAFailure() {
        val mapped = CoreStatusMapping.of(ConnectionStatus.Disconnected, XrayCoreStatus.Failed)

        assertEquals(CorePhase.Failed, mapped.phase)
    }

    @Test
    fun aConnectedTunnelIsConnectedWhateverTheCoreSays() {
        assertEquals(
            CorePhase.Connected,
            CoreStatusMapping.of(ConnectionStatus.Connected, XrayCoreStatus.Idle).phase,
        )
        assertEquals(
            CorePhase.Connected,
            CoreStatusMapping.of(ConnectionStatus.Connected, XrayCoreStatus.Failed).phase,
        )
    }

    @Test
    fun aRunningCoreWithoutTheServiceIsTheStandaloneProbe() {
        val mapped = CoreStatusMapping.of(ConnectionStatus.Disconnected, XrayCoreStatus.Running)

        assertEquals(CorePhase.Connected, mapped.phase)
        assertTrue("a probe instance tunnelled nothing, callers must be able to tell", mapped.standalone)
    }

    @Test
    fun aRunningCoreUnderTheServiceIsNotStandalone() {
        val mapped = CoreStatusMapping.of(ConnectionStatus.Connected, XrayCoreStatus.Running)

        assertFalse(mapped.standalone)
    }

    @Test
    fun tearingDownIsNeverReportedAsIdle() {
        assertEquals(
            CorePhase.Disconnecting,
            CoreStatusMapping.of(ConnectionStatus.Disconnecting, XrayCoreStatus.Running).phase,
        )
    }

    @Test
    fun aReadyCoreWithNoTunnelIsIdle() {
        assertEquals(
            CorePhase.Idle,
            CoreStatusMapping.of(ConnectionStatus.Disconnected, XrayCoreStatus.Ready).phase,
        )
    }

    @Test
    fun loadingAssetsWithNoTunnelIsPreparing() {
        assertEquals(
            CorePhase.Preparing,
            CoreStatusMapping.of(ConnectionStatus.Disconnected, XrayCoreStatus.Preparing).phase,
        )
        assertEquals(
            CorePhase.Preparing,
            CoreStatusMapping.of(ConnectionStatus.Disconnected, XrayCoreStatus.Starting).phase,
        )
    }
}
