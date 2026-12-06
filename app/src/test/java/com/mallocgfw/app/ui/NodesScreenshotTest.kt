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
 *
 * E7: the two empty states get shots too — no sections at all
 * ("暂无节点" card) and a group with no visible nodes while another
 * group has some ("该分组暂无节点"). Goldens for these four are created
 * by the cloud verification round; this file only adds the tests.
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
                    onTestGroupLatency = { _ -> },
                    downloadGroupId = null,
                    speedTestSizeMb = 5,
                    onTestGroupDownload = { _, _ -> },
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
                    onTestGroupLatency = { _ -> },
                    downloadGroupId = null,
                    speedTestSizeMb = 5,
                    onTestGroupDownload = { _, _ -> },
                )
            }
        }
    }

    /**
     * Nodes-sort batch, state 1: after a test run the grid is in full
     * display order (measured ascending on top, untested in the
     * middle, timeouts at the bottom), the E progress line shows the
     * finished tally, and the cards are the F compact height — the
     * long-named untested card truncates on one line.
     */
    @Test
    fun nodesSortedAfterTest_light() {
        paparazzi.snapshot("nodes_sorted_after_test_light") {
            ScreenshotTheme(light = true) {
                ServersScreen(
                    padding = ScreenshotFixtures.noPadding,
                    sections = ScreenshotFixtures.sortedAfterTestSections(),
                    currentGroupId = "sub-1",
                    onSelectGroup = {},
                    selectedServerId = "fast-1",
                    onSelectServer = {},
                    onOpenServerDetail = {},
                    latencyTestingIds = emptySet(),
                    onTestLatency = {},
                    onTestGroupLatency = { _ -> },
                    downloadGroupId = null,
                    speedTestSizeMb = 5,
                    onTestGroupDownload = { _, _ -> },
                    latencyProgress = LatencyRunProgressUi(tested = 5, total = 6, elapsedSeconds = 9L, finished = true),
                )
            }
        }
    }

    /**
     * Nodes-sort batch, state 2 (C): the selected node is the
     * timed-out one sorted to the very bottom of a 12-node group.
     * The shot is the viewport at rest at the TOP of the list —
     * selecting that bottom node does not pull the view after it.
     */
    @Test
    fun nodesSelectBottomTimeout_light() {
        paparazzi.snapshot("nodes_select_bottom_timeout_light") {
            ScreenshotTheme(light = true) {
                ServersScreen(
                    padding = ScreenshotFixtures.noPadding,
                    sections = ScreenshotFixtures.selectBottomSections(),
                    currentGroupId = "sub-1",
                    onSelectGroup = {},
                    selectedServerId = "tw-timeout",
                    onSelectServer = {},
                    onOpenServerDetail = {},
                    latencyTestingIds = emptySet(),
                    onTestLatency = {},
                    onTestGroupLatency = { _ -> },
                    downloadGroupId = null,
                    speedTestSizeMb = 5,
                    onTestGroupDownload = { _, _ -> },
                )
            }
        }
    }

    /**
     * E7: no sections at all — the "暂无节点" card, not a blank page.
     * Light + dark.
     */
    /**
     * 生命周期批次 L3 (UI layer): the empty state handed a stale
     * FINISHED frame at the same time (the group was deleted after
     * its run completed) — only the empty state may render; the
     * frozen "测速完成 6/328" line must not appear. The golden is
     * expected to be pixel-identical to nodes_empty_light.
     */
    @Test
    fun nodesEmptyWithStaleFinishedFrame_light() {
        paparazzi.snapshot("nodes_empty_stale_frame_light") {
            ScreenshotTheme(light = true) {
                ServersScreen(
                    padding = ScreenshotFixtures.noPadding,
                    sections = emptyList(),
                    currentGroupId = "",
                    onSelectGroup = {},
                    selectedServerId = "",
                    onSelectServer = {},
                    onOpenServerDetail = {},
                    latencyTestingIds = emptySet(),
                    onTestLatency = {},
                    onTestGroupLatency = { _ -> },
                    downloadGroupId = null,
                    speedTestSizeMb = 5,
                    onTestGroupDownload = { _, _ -> },
                    latencyProgress = LatencyRunProgressUi(tested = 6, total = 328, elapsedSeconds = 3L, finished = true),
                )
            }
        }
    }

    @Test
    fun nodesEmpty_light() {
        paparazzi.snapshot("nodes_empty_light") {
            ScreenshotTheme(light = true) {
                ServersScreen(
                    padding = ScreenshotFixtures.noPadding,
                    sections = emptyList(),
                    currentGroupId = "",
                    onSelectGroup = {},
                    selectedServerId = "",
                    onSelectServer = {},
                    onOpenServerDetail = {},
                    latencyTestingIds = emptySet(),
                    onTestLatency = {},
                    onTestGroupLatency = { _ -> },
                    downloadGroupId = null,
                    speedTestSizeMb = 5,
                    onTestGroupDownload = { _, _ -> },
                )
            }
        }
    }

    @Test
    fun nodesEmpty_dark() {
        paparazzi.unsafeUpdateConfig(deviceConfig = ScreenshotFixtures.darkConfig)
        paparazzi.snapshot("nodes_empty_dark") {
            ScreenshotTheme(light = false) {
                ServersScreen(
                    padding = ScreenshotFixtures.noPadding,
                    sections = emptyList(),
                    currentGroupId = "",
                    onSelectGroup = {},
                    selectedServerId = "",
                    onSelectServer = {},
                    onOpenServerDetail = {},
                    latencyTestingIds = emptySet(),
                    onTestLatency = {},
                    onTestGroupLatency = { _ -> },
                    downloadGroupId = null,
                    speedTestSizeMb = 5,
                    onTestGroupDownload = { _, _ -> },
                )
            }
        }
    }

    /**
     * E7: the current group has no visible nodes while another group has
     * some — the "该分组暂无节点" line, not the whole-page empty card
     * (showEmpty only fires when all groups are node-less).
     * Light + dark.
     */
    @Test
    fun nodesGroupEmpty_light() {
        val sections = ScreenshotFixtures.sampleSections() + ServerSection(
            group = ScreenshotFixtures.sampleGroup().copy(id = "sub-2", name = "空订阅"),
            servers = emptyList(),
        )
        paparazzi.snapshot("nodes_group_empty_light") {
            ScreenshotTheme(light = true) {
                ServersScreen(
                    padding = ScreenshotFixtures.noPadding,
                    sections = sections,
                    currentGroupId = "sub-2",
                    onSelectGroup = {},
                    selectedServerId = "jp-1",
                    onSelectServer = {},
                    onOpenServerDetail = {},
                    latencyTestingIds = emptySet(),
                    onTestLatency = {},
                    onTestGroupLatency = { _ -> },
                    downloadGroupId = null,
                    speedTestSizeMb = 5,
                    onTestGroupDownload = { _, _ -> },
                )
            }
        }
    }

    @Test
    fun nodesGroupEmpty_dark() {
        val sections = ScreenshotFixtures.sampleSections() + ServerSection(
            group = ScreenshotFixtures.sampleGroup().copy(id = "sub-2", name = "空订阅"),
            servers = emptyList(),
        )
        paparazzi.unsafeUpdateConfig(deviceConfig = ScreenshotFixtures.darkConfig)
        paparazzi.snapshot("nodes_group_empty_dark") {
            ScreenshotTheme(light = false) {
                ServersScreen(
                    padding = ScreenshotFixtures.noPadding,
                    sections = sections,
                    currentGroupId = "sub-2",
                    onSelectGroup = {},
                    selectedServerId = "jp-1",
                    onSelectServer = {},
                    onOpenServerDetail = {},
                    latencyTestingIds = emptySet(),
                    onTestLatency = {},
                    onTestGroupLatency = { _ -> },
                    downloadGroupId = null,
                    speedTestSizeMb = 5,
                    onTestGroupDownload = { _, _ -> },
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
