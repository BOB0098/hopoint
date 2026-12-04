package com.mallocgfw.app.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import app.cash.paparazzi.Paparazzi
import com.mallocgfw.app.model.AutoSelectSettings
import org.junit.Rule
import org.junit.Test

/**
 * P4/W3: Nodes page screenshots, light + dark.
 *
 * [ServersScreen] is fully parameter-driven (no `AppController` reads),
 * so these shots need no global seeding. One subscription group with
 * three rows covers the row states the page must never leave blank: a
 * fast tested node (green latency), a slow tested node (orange/red
 * latency), and an untested node ("待测速"). The summary header above
 * the list comes from the same sections.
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
                    listState = rememberLazyListState(),
                    sections = ScreenshotFixtures.sampleSections(),
                    isGroupExpanded = { true },
                    selectedServerId = "jp-1",
                    filter = "all",
                    search = "",
                    onFilterChange = {},
                    onSearchChange = {},
                    onSelectServer = {},
                    onOpenServerDetail = {},
                    onToggleGroup = {},
                    onToggleFavorite = {},
                    latencyTestingIds = emptySet(),
                    onTestLatency = {},
                    onTestGroupLatency = {},
                    onDeleteServer = {},
                    onDeleteSubscriptionGroup = {},
                    refreshingGroupIds = emptySet(),
                    onRefreshSubscriptionGroup = {},
                    onCreateLocalNode = {},
                    autoSelect = AutoSelectSettings(),
                    onOpenAutoSelect = {},
                    downloadTestingIds = emptySet(),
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
                    listState = rememberLazyListState(),
                    sections = ScreenshotFixtures.sampleSections(),
                    isGroupExpanded = { true },
                    selectedServerId = "jp-1",
                    filter = "all",
                    search = "",
                    onFilterChange = {},
                    onSearchChange = {},
                    onSelectServer = {},
                    onOpenServerDetail = {},
                    onToggleGroup = {},
                    onToggleFavorite = {},
                    latencyTestingIds = emptySet(),
                    onTestLatency = {},
                    onTestGroupLatency = {},
                    onDeleteServer = {},
                    onDeleteSubscriptionGroup = {},
                    refreshingGroupIds = emptySet(),
                    onRefreshSubscriptionGroup = {},
                    onCreateLocalNode = {},
                    autoSelect = AutoSelectSettings(),
                    onOpenAutoSelect = {},
                    downloadTestingIds = emptySet(),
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
     * One group section on its own (header + rows, no summary card), so a
     * regression in [GroupSectionRows] shows up without the page around it.
     */
    @Test
    fun nodesGroupSection_light() {
        val section = ScreenshotFixtures.sampleSections().single()
        paparazzi.snapshot("nodes_group_section_light") {
            ScreenshotTheme(light = true) {
                GroupSectionRows(
                    section = section,
                    servers = section.servers,
                    expanded = true,
                    selectedServerId = "jp-1",
                    latencyTestingIds = emptySet(),
                    onSelectServer = {},
                    onOpenServerDetail = {},
                    onTestLatency = {},
                )
            }
        }
    }

    @Test
    fun nodesGroupSection_dark() {
        val section = ScreenshotFixtures.sampleSections().single()
        paparazzi.unsafeUpdateConfig(deviceConfig = ScreenshotFixtures.darkConfig)
        paparazzi.snapshot("nodes_group_section_dark") {
            ScreenshotTheme(light = false) {
                GroupSectionRows(
                    section = section,
                    servers = section.servers,
                    expanded = true,
                    selectedServerId = "jp-1",
                    latencyTestingIds = emptySet(),
                    onSelectServer = {},
                    onOpenServerDetail = {},
                    onTestLatency = {},
                )
            }
        }
    }
}
