package com.mallocgfw.app.ui

import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test

/**
 * P4/W3: Speed-test dialog screenshots, light + dark.
 *
 * [NodesSpeedTestDialog] is fully parameter-driven. Two of the three
 * fixture nodes have latency results, so the dialog opens on its "全部"
 * scope with the 5 MB default size; `onClearResults` is non-null so the
 * red "清除已保存的结果" row renders. Dialogs render as real windows in
 * Paparazzi 2.0.0-alpha05.1 (LayoutLib v16.2.3), which is one of the
 * reasons this Paparazzi line was picked over 1.3.5.
 */
class SpeedTestDialogScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = ScreenshotFixtures.lightConfig)

    @Test
    fun speedTestDialog_light() {
        paparazzi.snapshot("speed_test_dialog_light") {
            ScreenshotTheme(light = true) {
                NodesSpeedTestDialog(
                    nodes = ScreenshotFixtures.sampleNodes(),
                    sizeMb = 5,
                    onSizeChange = {},
                    onClearResults = {},
                    onTestLatency = { _, _ -> },
                    onTestDownload = { _, _ -> },
                    onDismiss = {},
                )
            }
        }
    }

    @Test
    fun speedTestDialog_dark() {
        paparazzi.unsafeUpdateConfig(deviceConfig = ScreenshotFixtures.darkConfig)
        paparazzi.snapshot("speed_test_dialog_dark") {
            ScreenshotTheme(light = false) {
                NodesSpeedTestDialog(
                    nodes = ScreenshotFixtures.sampleNodes(),
                    sizeMb = 5,
                    onSizeChange = {},
                    onClearResults = {},
                    onTestLatency = { _, _ -> },
                    onTestDownload = { _, _ -> },
                    onDismiss = {},
                )
            }
        }
    }
}
