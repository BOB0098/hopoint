package com.mallocgfw.app.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Settings subtraction 2026-12-06 (baseline section 7, peers section 3/U8):
 * twenty items left the settings UI. Their persisted fields all stay, so
 * loading old-version data must keep working; the one-time migration in
 * [AppStateStore.migrateSettingsSubtraction] moves only the two items
 * whose built-in value changed, and only when the stored value equals
 * the old default (the store materialises defaults, so "== old default"
 * is what "never touched" looks like). Everything a user deliberately
 * changed keeps taking effect silently (strategy (a) in the migration's
 * doc comment).
 */
class SettingsSubtractionMigrationTest {

    /** An old version's stored state, settings JSON only where it matters. */
    private fun storedState(settingsJson: String): PersistedAppState =
        AppStateStore.parseState(JSONObject("""{"settings": $settingsJson}"""))

    private fun loadOld(settingsJson: String): PersistedAppState =
        AppStateStore.migrateSettingsSubtraction(storedState(settingsJson))

    @Test
    fun oldDefaultsMoveToTheNewBuiltIns() {
        // #4: timeout stored as the old default 4 -> built-in 5 s.
        // #21/U8: check interval stored as the old default 5 min -> 8 h.
        val migrated = loadOld(
            """{"delayTestTimeoutSeconds": 4, "autoSelect": {"checkIntervalMinutes": 5}}""",
        )
        assertEquals(5, migrated.settings.delayTestTimeoutSeconds)
        assertEquals(480, migrated.settings.autoSelect.checkIntervalMinutes)
    }

    @Test
    fun userChangedValuesKeepWorkingSilently() {
        val migrated = loadOld(
            """
            {
              "delayTestTimeoutSeconds": 8,
              "autoReconnect": false,
              "monitorIntervalMinutes": 30,
              "fallbackDirect": true,
              "keepTopEnabled": false,
              "logLevel": "Debug",
              "speedTestServer": "https://example.com/big.bin",
              "tailscaleControlUrl": "https://headscale.example.com",
              "tailscaleAlwaysUseDerp": true,
              "autoSelect": {
                "checkIntervalMinutes": 10,
                "policy": "OnFailure",
                "latencyToleranceMs": 200,
                "speedTolerancePercent": 50,
                "minSwitchIntervalMinutes": 30,
                "speedCandidates": 10,
                "speedRetestHours": 12,
                "includeKeywords": "IEPL",
                "excludeKeywords": "game",
                "skipInfoNodes": false
              }
            }
            """.trimIndent(),
        )
        val settings = migrated.settings
        // The two changed-value items keep the user's values too.
        assertEquals(8, settings.delayTestTimeoutSeconds)
        assertEquals(10, settings.autoSelect.checkIntervalMinutes)
        // Every other removed item: stored non-defaults survive untouched.
        assertFalse(settings.autoReconnect)
        assertEquals(30, settings.monitorIntervalMinutes)
        assertTrue(settings.fallbackDirect)
        assertFalse(settings.keepTopEnabled)
        assertEquals(AppLogLevel.Debug, settings.logLevel)
        assertEquals("https://example.com/big.bin", settings.speedTestServer)
        assertEquals("https://headscale.example.com", settings.tailscaleControlUrl)
        assertTrue(settings.tailscaleAlwaysUseDerp)
        val autoSelect = settings.autoSelect
        assertEquals(AutoSwitchPolicy.OnFailure, autoSelect.policy)
        assertEquals(200, autoSelect.latencyToleranceMs)
        assertEquals(50, autoSelect.speedTolerancePercent)
        assertEquals(30, autoSelect.minSwitchIntervalMinutes)
        assertEquals(10, autoSelect.speedCandidates)
        assertEquals(12, autoSelect.speedRetestHours)
        assertEquals("IEPL", autoSelect.includeKeywords)
        assertEquals("game", autoSelect.excludeKeywords)
        assertFalse(autoSelect.skipInfoNodes)
    }

    @Test
    fun freshInstallsAlreadyHaveTheNewBuiltIns() {
        val parsed = storedState("{}")
        assertEquals(5, parsed.settings.delayTestTimeoutSeconds)
        assertEquals(480, parsed.settings.autoSelect.checkIntervalMinutes)
        // The migration is a no-op on defaults.
        assertEquals(parsed, AppStateStore.migrateSettingsSubtraction(parsed))
    }

    @Test
    fun migrationIsStableAcrossASaveLoadRoundTrip() {
        val migrated = loadOld(
            """{"delayTestTimeoutSeconds": 4, "autoSelect": {"checkIntervalMinutes": 5}}""",
        )
        val reparsed = AppStateStore.parseState(
            JSONObject(AppStateStore.serializeState(migrated).toString()),
        )
        assertEquals(5, reparsed.settings.delayTestTimeoutSeconds)
        assertEquals(480, reparsed.settings.autoSelect.checkIntervalMinutes)
        // Running the migration again changes nothing.
        assertEquals(reparsed.settings, AppStateStore.migrateSettingsSubtraction(reparsed).settings)
    }
}
