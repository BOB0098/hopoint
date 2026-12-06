package com.mallocgfw.app.ui

import app.cash.paparazzi.Paparazzi
import com.mallocgfw.app.model.AppLogLevel
import com.mallocgfw.app.xray.XrayCoreStatus
import org.junit.Rule
import org.junit.Test

/**
 * P4/W3: Settings screenshots, light + dark.
 *
 * The landing (two doors: 通用 / 高级), the general page and the advanced
 * page. All three are fully parameter-driven; settings come from
 * [com.mallocgfw.app.model.AppStateStore.defaultSettings] — the real
 * baked-in defaults, not hand-written values, so the shots show what a
 * first-run user actually sees.
 *
 * Apple-style redo (C segment): the backup and reset detail pages are
 * new surfaces in this redo, so they get their own fixtures here too.
 */
class SettingsScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = ScreenshotFixtures.lightConfig)

    @Test
    fun settingsLanding_light() {
        paparazzi.snapshot("settings_landing_light") {
            ScreenshotTheme(light = true) {
                SettingsScreen(
                    padding = ScreenshotFixtures.noPadding,
                    onBack = {},
                    onOpenGeneral = {},
                    onOpenAdvanced = {},
                )
            }
        }
    }

    @Test
    fun settingsLanding_dark() {
        paparazzi.unsafeUpdateConfig(deviceConfig = ScreenshotFixtures.darkConfig)
        paparazzi.snapshot("settings_landing_dark") {
            ScreenshotTheme(light = false) {
                SettingsScreen(
                    padding = ScreenshotFixtures.noPadding,
                    onBack = {},
                    onOpenGeneral = {},
                    onOpenAdvanced = {},
                )
            }
        }
    }

    @Test
    fun settingsGeneral_light() {
        paparazzi.snapshot("settings_general_light") {
            ScreenshotTheme(light = true) {
                GeneralSettingsScreen(
                    padding = ScreenshotFixtures.noPadding,
                    settings = ScreenshotFixtures.settings(),
                    lightThemeEnabled = true,
                    appVersion = "1.0.1",
                    message = null,
                    onBack = {},
                    onLanguageChange = {},
                    onToggleTheme = {},
                    onOpenAbout = {},
                )
            }
        }
    }

    @Test
    fun settingsGeneral_dark() {
        paparazzi.unsafeUpdateConfig(deviceConfig = ScreenshotFixtures.darkConfig)
        paparazzi.snapshot("settings_general_dark") {
            ScreenshotTheme(light = false) {
                GeneralSettingsScreen(
                    padding = ScreenshotFixtures.noPadding,
                    settings = ScreenshotFixtures.settings(),
                    lightThemeEnabled = false,
                    appVersion = "1.0.1",
                    message = null,
                    onBack = {},
                    onLanguageChange = {},
                    onToggleTheme = {},
                    onOpenAbout = {},
                )
            }
        }
    }

    @Test
    fun settingsAdvanced_light() {
        paparazzi.snapshot("settings_advanced_light") {
            ScreenshotTheme(light = true) {
                AdvancedSettingsScreen(
                    padding = ScreenshotFixtures.noPadding,
                    settings = ScreenshotFixtures.settings(),
                    coreVersion = "1.0.0",
                    coreAbi = "arm64-v8a",
                    coreStatus = XrayCoreStatus.Ready,
                    systemVersion = "Android 14",
                    appVersion = "1.0.1",
                    syncInFlight = false,
                    mcpRunning = false,
                    message = null,
                    onBack = {},
                    onSyncNow = {},
                    onOpenRules = {},
                    onOpenPerApp = {},
                    onDnsChange = { _, _ -> },
                    onOpenDiagnostics = {},
                    onOpenPermission = {},
                    onOpenTailscale = {},
                    onOpenMcp = {},
                )
            }
        }
    }

    @Test
    fun settingsAdvanced_dark() {
        paparazzi.unsafeUpdateConfig(deviceConfig = ScreenshotFixtures.darkConfig)
        paparazzi.snapshot("settings_advanced_dark") {
            ScreenshotTheme(light = false) {
                AdvancedSettingsScreen(
                    padding = ScreenshotFixtures.noPadding,
                    settings = ScreenshotFixtures.settings(),
                    coreVersion = "1.0.0",
                    coreAbi = "arm64-v8a",
                    coreStatus = XrayCoreStatus.Ready,
                    systemVersion = "Android 14",
                    appVersion = "1.0.1",
                    syncInFlight = false,
                    mcpRunning = false,
                    message = null,
                    onBack = {},
                    onSyncNow = {},
                    onOpenRules = {},
                    onOpenPerApp = {},
                    onDnsChange = { _, _ -> },
                    onOpenDiagnostics = {},
                    onOpenPermission = {},
                    onOpenTailscale = {},
                    onOpenMcp = {},
                )
            }
        }
    }

    // b4: the Developer screen is a new surface, so it gets its own
    // goldens (mode on, level Warning — the state right after enabling
    // from About). No existing test covered it.
    @Test
    fun developer_light() {
        paparazzi.snapshot("developer_light") {
            ScreenshotTheme(light = true) {
                DeveloperScreen(
                    padding = ScreenshotFixtures.noPadding,
                    developerMode = true,
                    logLevel = AppLogLevel.Warning,
                    onBack = {},
                    onToggleDeveloperMode = {},
                    onSelectLogLevel = {},
                )
            }
        }
    }

    @Test
    fun developer_dark() {
        paparazzi.unsafeUpdateConfig(deviceConfig = ScreenshotFixtures.darkConfig)
        paparazzi.snapshot("developer_dark") {
            ScreenshotTheme(light = false) {
                DeveloperScreen(
                    padding = ScreenshotFixtures.noPadding,
                    developerMode = true,
                    logLevel = AppLogLevel.Warning,
                    onBack = {},
                    onToggleDeveloperMode = {},
                    onSelectLogLevel = {},
                )
            }
        }
    }

    // Apple-style redo: backup detail page (export / import rows).
    @Test
    fun settingsBackup_light() {
        paparazzi.snapshot("settings_backup_light") {
            ScreenshotTheme(light = true) {
                BackupSettingsScreen(
                    padding = ScreenshotFixtures.noPadding,
                    onBack = {},
                    onExportBackup = {},
                    onImportBackup = {},
                )
            }
        }
    }

    @Test
    fun settingsBackup_dark() {
        paparazzi.unsafeUpdateConfig(deviceConfig = ScreenshotFixtures.darkConfig)
        paparazzi.snapshot("settings_backup_dark") {
            ScreenshotTheme(light = false) {
                BackupSettingsScreen(
                    padding = ScreenshotFixtures.noPadding,
                    onBack = {},
                    onExportBackup = {},
                    onImportBackup = {},
                )
            }
        }
    }

    // Apple-style redo: reset detail page (single destructive row).
    @Test
    fun settingsReset_light() {
        paparazzi.snapshot("settings_reset_light") {
            ScreenshotTheme(light = true) {
                ResetSettingsScreen(
                    padding = ScreenshotFixtures.noPadding,
                    onBack = {},
                    onResetSettings = {},
                )
            }
        }
    }

    @Test
    fun settingsReset_dark() {
        paparazzi.unsafeUpdateConfig(deviceConfig = ScreenshotFixtures.darkConfig)
        paparazzi.snapshot("settings_reset_dark") {
            ScreenshotTheme(light = false) {
                ResetSettingsScreen(
                    padding = ScreenshotFixtures.noPadding,
                    onBack = {},
                    onResetSettings = {},
                )
            }
        }
    }
}
