package com.mallocgfw.app.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import app.cash.paparazzi.Paparazzi
import com.mallocgfw.app.core.AppController
import com.mallocgfw.app.model.ConnectionStatus
import com.mallocgfw.app.model.FakeRepository
import com.mallocgfw.app.model.ProxyMode
import com.mallocgfw.app.xray.VpnRuntimeSnapshot
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * P4/W3: Home screenshots, light + dark.
 *
 * Home is the only shot screen that reads process-global state
 * ([HomeScreen] takes subscriptions / groups / servers through
 * `AppStateView` → [AppController.observed()]), so every test re-seeds
 * the controller first: all test classes share one JVM fork, and a
 * previous class's seed would otherwise leak into the next shot.
 *
 * Determinism: the connected shot passes `connectedAtMs = null`, so the
 * hero subtitle renders "00:00:00 · 智能分流" — a live `connectedAtMs`
 * would tick once a second and make the golden unreproducible.
 */
class HomeScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = ScreenshotFixtures.lightConfig)

    @Before
    fun setup() {
        // Idempotent per process; loads defaults (empty Local group) on the
        // first call, then each test re-seeds through seedHomeState.
        AppController.init(paparazzi.context)
    }

    @Test
    fun homeEmpty_light() {
        ScreenshotFixtures.seedHomeState(
            servers = emptyList(),
            groups = FakeRepository.serverGroups,
            subscriptions = emptyList(),
            selectedServerId = "",
        )
        paparazzi.snapshot("home_empty_light") {
            ScreenshotTheme(light = true) {
                HomeScreen(
                    padding = ScreenshotFixtures.noPadding,
                    listState = rememberLazyListState(),
                    connectionStatus = ConnectionStatus.Disconnected,
                    vpnSnapshot = VpnRuntimeSnapshot(),
                    proxyMode = ProxyMode.Smart,
                    currentServer = null,
                    pendingServer = null,
                    focusPendingSwitchNonce = 0,
                    coreVersion = null,
                    latencyTesting = false,
                    onToggleConnection = {},
                    onRetestLatency = {},
                    onOpenServers = {},
                    onOpenNodeDetail = {},
                    onOpenImport = {},
                )
            }
        }
    }

    @Test
    fun homeEmpty_dark() {
        ScreenshotFixtures.seedHomeState(
            servers = emptyList(),
            groups = FakeRepository.serverGroups,
            subscriptions = emptyList(),
            selectedServerId = "",
        )
        paparazzi.unsafeUpdateConfig(deviceConfig = ScreenshotFixtures.darkConfig)
        paparazzi.snapshot("home_empty_dark") {
            ScreenshotTheme(light = false) {
                HomeScreen(
                    padding = ScreenshotFixtures.noPadding,
                    listState = rememberLazyListState(),
                    connectionStatus = ConnectionStatus.Disconnected,
                    vpnSnapshot = VpnRuntimeSnapshot(),
                    proxyMode = ProxyMode.Smart,
                    currentServer = null,
                    pendingServer = null,
                    focusPendingSwitchNonce = 0,
                    coreVersion = null,
                    latencyTesting = false,
                    onToggleConnection = {},
                    onRetestLatency = {},
                    onOpenServers = {},
                    onOpenNodeDetail = {},
                    onOpenImport = {},
                )
            }
        }
    }

    @Test
    fun homeConnected_light() {
        val nodes = ScreenshotFixtures.sampleNodes()
        ScreenshotFixtures.seedHomeState(
            servers = nodes,
            groups = listOf(ScreenshotFixtures.sampleGroup()),
            subscriptions = ScreenshotFixtures.sampleSubscriptions(),
            selectedServerId = "jp-1",
        )
        paparazzi.snapshot("home_connected_light") {
            ScreenshotTheme(light = true) {
                HomeScreen(
                    padding = ScreenshotFixtures.noPadding,
                    listState = rememberLazyListState(),
                    connectionStatus = ConnectionStatus.Connected,
                    // connectedAtMs = null on purpose: the live duration
                    // ticks every second (see class doc).
                    vpnSnapshot = VpnRuntimeSnapshot(
                        status = ConnectionStatus.Connected,
                        activeServerId = "jp-1",
                        connectedAtMs = null,
                        rxBytes = 123_456_789L,
                        txBytes = 12_345_678L,
                        rxRateBytesPerSec = 25_000_000L,
                        txRateBytesPerSec = 1_200_000L,
                    ),
                    proxyMode = ProxyMode.Smart,
                    currentServer = nodes[0],
                    pendingServer = null,
                    focusPendingSwitchNonce = 0,
                    coreVersion = null,
                    latencyTesting = false,
                    onToggleConnection = {},
                    onRetestLatency = {},
                    onOpenServers = {},
                    onOpenNodeDetail = {},
                    onOpenImport = {},
                )
            }
        }
    }

    @Test
    fun homeConnected_dark() {
        val nodes = ScreenshotFixtures.sampleNodes()
        ScreenshotFixtures.seedHomeState(
            servers = nodes,
            groups = listOf(ScreenshotFixtures.sampleGroup()),
            subscriptions = ScreenshotFixtures.sampleSubscriptions(),
            selectedServerId = "jp-1",
        )
        paparazzi.unsafeUpdateConfig(deviceConfig = ScreenshotFixtures.darkConfig)
        paparazzi.snapshot("home_connected_dark") {
            ScreenshotTheme(light = false) {
                HomeScreen(
                    padding = ScreenshotFixtures.noPadding,
                    listState = rememberLazyListState(),
                    connectionStatus = ConnectionStatus.Connected,
                    vpnSnapshot = VpnRuntimeSnapshot(
                        status = ConnectionStatus.Connected,
                        activeServerId = "jp-1",
                        connectedAtMs = null,
                        rxBytes = 123_456_789L,
                        txBytes = 12_345_678L,
                        rxRateBytesPerSec = 25_000_000L,
                        txRateBytesPerSec = 1_200_000L,
                    ),
                    proxyMode = ProxyMode.Smart,
                    currentServer = nodes[0],
                    pendingServer = null,
                    focusPendingSwitchNonce = 0,
                    coreVersion = null,
                    latencyTesting = false,
                    onToggleConnection = {},
                    onRetestLatency = {},
                    onOpenServers = {},
                    onOpenNodeDetail = {},
                    onOpenImport = {},
                )
            }
        }
    }
}
