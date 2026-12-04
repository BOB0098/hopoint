package com.mallocgfw.app.ui

import app.cash.paparazzi.Paparazzi
import com.mallocgfw.app.model.ConnectionStatus
import org.junit.Rule
import org.junit.Test

/**
 * a1: Request Log screenshots, light + dark.
 *
 * The populated shots use [RequestLogContent] with hand-written rows
 * (proxy / direct / block / rejected / udp) — the screen itself polls a
 * real file, which Paparazzi cannot do. Goldens must be re-recorded on
 * the cloud builder after this lands (`recordPaparazziDebug`).
 */
class RequestLogScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = ScreenshotFixtures.lightConfig)

    private fun sampleEntries() = listOf(
        RequestLogEntry(
            time = "2026/12/04 15:40:01",
            destination = "www.google.com:443",
            network = "tcp",
            outbound = "proxy",
            accepted = true,
        ),
        RequestLogEntry(
            time = "2026/12/04 15:40:02",
            destination = "dns.google:53",
            network = "udp",
            outbound = "direct",
            accepted = true,
        ),
        RequestLogEntry(
            time = "2026/12/04 15:40:03",
            destination = "ads.example.com:80",
            network = "tcp",
            outbound = "block",
            accepted = true,
        ),
        RequestLogEntry(
            time = "2026/12/04 15:40:04",
            destination = "very-long-subdomain-name.example.co.uk:443",
            network = "tcp",
            outbound = "proxy",
            accepted = false,
        ),
    )

    @Test
    fun requestLog_populated_light() {
        paparazzi.snapshot("request_log_populated_light") {
            ScreenshotTheme(light = true) {
                RequestLogContent(
                    padding = ScreenshotFixtures.noPadding,
                    entries = sampleEntries(),
                    connectionStatus = ConnectionStatus.Connected,
                    accessLoggingEnabled = true,
                    onBack = {},
                    onToggleRecording = {},
                    onRefresh = {},
                    onClear = {},
                )
            }
        }
    }

    @Test
    fun requestLog_populated_dark() {
        paparazzi.unsafeUpdateConfig(deviceConfig = ScreenshotFixtures.darkConfig)
        paparazzi.snapshot("request_log_populated_dark") {
            ScreenshotTheme(light = false) {
                RequestLogContent(
                    padding = ScreenshotFixtures.noPadding,
                    entries = sampleEntries(),
                    connectionStatus = ConnectionStatus.Connected,
                    accessLoggingEnabled = true,
                    onBack = {},
                    onToggleRecording = {},
                    onRefresh = {},
                    onClear = {},
                )
            }
        }
    }

    @Test
    fun requestLog_empty_recordingOff_light() {
        paparazzi.snapshot("request_log_empty_recording_off_light") {
            ScreenshotTheme(light = true) {
                RequestLogContent(
                    padding = ScreenshotFixtures.noPadding,
                    entries = emptyList(),
                    connectionStatus = ConnectionStatus.Disconnected,
                    accessLoggingEnabled = false,
                    onBack = {},
                    onToggleRecording = {},
                    onRefresh = {},
                    onClear = {},
                )
            }
        }
    }
}
