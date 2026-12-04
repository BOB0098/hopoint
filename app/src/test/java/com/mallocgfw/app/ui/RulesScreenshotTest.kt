package com.mallocgfw.app.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import app.cash.paparazzi.Paparazzi
import com.mallocgfw.app.model.AppGeoRoutingRegion
import org.junit.Rule
import org.junit.Test

/**
 * P4/W3: Rules overview screenshots, light + dark.
 *
 * [RulesScreen] is fully parameter-driven. The fixture has one of each
 * layer the page lists: the top-priority rule, one custom source, one
 * system-default source — plus a ready geo-data snapshot, so the page
 * shows its populated state rather than its loading/empty state.
 */
class RulesScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = ScreenshotFixtures.lightConfig)

    @Test
    fun rules_light() {
        paparazzi.snapshot("rules_light") {
            ScreenshotTheme(light = true) {
                RulesScreen(
                    padding = ScreenshotFixtures.noPadding,
                    listState = rememberLazyListState(),
                    ruleSources = ScreenshotFixtures.sampleRuleSources(),
                    geoDataSnapshot = ScreenshotFixtures.geoSnapshot(),
                    geoDataUpdating = false,
                    geoDataUpdatedNotice = false,
                    geoRoutingRegion = AppGeoRoutingRegion.China,
                    globalProxyEnabled = true,
                    ruleMessage = null,
                    onGlobalProxyChange = {},
                    onGeoRoutingRegionChange = {},
                    onRefreshGeoData = {},
                    onToggleEnabled = {},
                    ruleAnalysisInFlight = false,
                    ruleAnalysisShowing = false,
                    onAnalyzeRules = {},
                    perAppEnabled = false,
                    streamingRoutingEnabled = false,
                    onOpenTopRule = {},
                    onOpenPerApp = {},
                    onOpenCustomRules = {},
                    onOpenMediaRouting = {},
                    onOpenDefaultRules = {},
                    fallbackDirect = false,
                    onFallbackDirectChange = {},
                )
            }
        }
    }

    @Test
    fun rules_dark() {
        paparazzi.unsafeUpdateConfig(deviceConfig = ScreenshotFixtures.darkConfig)
        paparazzi.snapshot("rules_dark") {
            ScreenshotTheme(light = false) {
                RulesScreen(
                    padding = ScreenshotFixtures.noPadding,
                    listState = rememberLazyListState(),
                    ruleSources = ScreenshotFixtures.sampleRuleSources(),
                    geoDataSnapshot = ScreenshotFixtures.geoSnapshot(),
                    geoDataUpdating = false,
                    geoDataUpdatedNotice = false,
                    geoRoutingRegion = AppGeoRoutingRegion.China,
                    globalProxyEnabled = true,
                    ruleMessage = null,
                    onGlobalProxyChange = {},
                    onGeoRoutingRegionChange = {},
                    onRefreshGeoData = {},
                    onToggleEnabled = {},
                    ruleAnalysisInFlight = false,
                    ruleAnalysisShowing = false,
                    onAnalyzeRules = {},
                    perAppEnabled = false,
                    streamingRoutingEnabled = false,
                    onOpenTopRule = {},
                    onOpenPerApp = {},
                    onOpenCustomRules = {},
                    onOpenMediaRouting = {},
                    onOpenDefaultRules = {},
                    fallbackDirect = false,
                    onFallbackDirectChange = {},
                )
            }
        }
    }
}
