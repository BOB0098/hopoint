package com.mallocgfw.app.ui

import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test

/**
 * Manual-nodes screen (Settings → 高级 → 手动节点) screenshots, light +
 * dark, plus the empty state. The screen is fully parameter-driven; rows
 * reuse [ServerCard] with the shared [ScreenshotFixtures.sampleLocalNodes]
 * fixture (a fast tested node, a slow tested node, an untested node).
 */
class ManualNodesScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = ScreenshotFixtures.lightConfig)

    @Test
    fun manualNodes_light() {
        paparazzi.snapshot("manual_nodes_light") {
            ScreenshotTheme(light = true) {
                ManualNodesScreen(
                    padding = ScreenshotFixtures.noPadding,
                    nodes = ScreenshotFixtures.sampleLocalNodes(),
                    selectedServerId = "jp-1",
                    latencyTestingIds = emptySet(),
                    downloadTestingIds = emptySet(),
                    onBack = {},
                    onAdd = {},
                    onOpenDetail = {},
                    onTestLatency = {},
                )
            }
        }
    }

    @Test
    fun manualNodes_dark() {
        paparazzi.unsafeUpdateConfig(deviceConfig = ScreenshotFixtures.darkConfig)
        paparazzi.snapshot("manual_nodes_dark") {
            ScreenshotTheme(light = false) {
                ManualNodesScreen(
                    padding = ScreenshotFixtures.noPadding,
                    nodes = ScreenshotFixtures.sampleLocalNodes(),
                    selectedServerId = "jp-1",
                    latencyTestingIds = emptySet(),
                    downloadTestingIds = emptySet(),
                    onBack = {},
                    onAdd = {},
                    onOpenDetail = {},
                    onTestLatency = {},
                )
            }
        }
    }

    @Test
    fun manualNodesEmpty_light() {
        paparazzi.snapshot("manual_nodes_empty_light") {
            ScreenshotTheme(light = true) {
                ManualNodesScreen(
                    padding = ScreenshotFixtures.noPadding,
                    nodes = emptyList(),
                    selectedServerId = "",
                    latencyTestingIds = emptySet(),
                    downloadTestingIds = emptySet(),
                    onBack = {},
                    onAdd = {},
                    onOpenDetail = {},
                    onTestLatency = {},
                )
            }
        }
    }
}
