package com.mallocgfw.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test

/**
 * P4/W3: Nodes page screenshots, light + dark.
 *
 * [ServersScreen] is fully parameter-driven (no `AppController` reads),
 * so these shots need no global seeding. One subscription group with
 * three cards covers the card states the page must never leave blank: a
 * fast tested node (green latency), a slow tested node (orange/red
 * latency), and an untested node ("待测速"). The summary header and the
 * group chip bar above the grid come from the same sections.
 */
class NodesScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = ScreenshotFixtures.lightConfig)

    @Test
    fun nodes_light() {
        paparazzi.snapshot("nodes_light") {
            ScreenshotTheme(light = true) {
                ServersScreen(
                    padding = ScreenshotFixtures.noPadding,
                    sections = ScreenshotFixtures.sampleSections(),
                    currentGroupId = "sub-1",
                    onSelectGroup = {},
                    selectedServerId = "jp-1",
                    onSelectServer = {},
                    onOpenServerDetail = {},
                    latencyTestingIds = emptySet(),
                    onTestLatency = {},
                    onTestGroupLatency = { _, _ -> },
                    downloadGroupId = null,
                    downloadProgress = null,
                    speedTestSizeMb = 5,
                    onTestGroupDownload = { _, _ -> },
                    onStopGroupDownload = {},
                )
            }
        }
    }

    @Test
    fun nodes_dark() {
        paparazzi.unsafeUpdateConfig(deviceConfig = ScreenshotFixtures.darkConfig)
        paparazzi.snapshot("nodes_dark") {
            ScreenshotTheme(light = false) {
                ServersScreen(
                    padding = ScreenshotFixtures.noPadding,
                    sections = ScreenshotFixtures.sampleSections(),
                    currentGroupId = "sub-1",
                    onSelectGroup = {},
                    selectedServerId = "jp-1",
                    onSelectServer = {},
                    onOpenServerDetail = {},
                    latencyTestingIds = emptySet(),
                    onTestLatency = {},
                    onTestGroupLatency = { _, _ -> },
                    downloadGroupId = null,
                    downloadProgress = null,
                    speedTestSizeMb = 5,
                    onTestGroupDownload = { _, _ -> },
                    onStopGroupDownload = {},
                )
            }
        }
    }

    /**
     * One group's chip bar + grid cards on their own (no summary card),
     * so a regression in [GroupChipBar] or [ServerGridCard] shows up
     * without the page around it. Same three nodes as the page shot:
     * selected fast node, slow tested node, untested node.
     */
    @Test
    fun nodesGrid_light() {
        val section = ScreenshotFixtures.sampleSections().single()
        paparazzi.snapshot("nodes_grid_light") {
            ScreenshotTheme(light = true) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GroupChipBar(
                        groups = listOf(section.group),
                        currentGroupId = section.group.id,
                        onSelectGroup = {},
                    )
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(section.servers, key = { it.id }) { server ->
                            ServerGridCard(
                                server = server,
                                selected = server.id == "jp-1",
                                testing = false,
                                onSelect = {},
                                onOpenDetail = {},
                                onTestLatency = {},
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun nodesGrid_dark() {
        val section = ScreenshotFixtures.sampleSections().single()
        paparazzi.unsafeUpdateConfig(deviceConfig = ScreenshotFixtures.darkConfig)
        paparazzi.snapshot("nodes_grid_dark") {
            ScreenshotTheme(light = false) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GroupChipBar(
                        groups = listOf(section.group),
                        currentGroupId = section.group.id,
                        onSelectGroup = {},
                    )
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(section.servers, key = { it.id }) { server ->
                            ServerGridCard(
                                server = server,
                                selected = server.id == "jp-1",
                                testing = false,
                                onSelect = {},
                                onOpenDetail = {},
                                onTestLatency = {},
                            )
                        }
                    }
                }
            }
        }
    }
}
