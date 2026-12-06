package com.mallocgfw.app.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Latency caliber alignment 2026-12-06 (A/B audit): the default
 * delay-test URL changed from the gstatic HTTPS target to
 * `http://cp.cloudflare.com/generate_204`. The old HTTPS target's full
 * transaction (fresh connection + node handshake + remote TLS + GET)
 * read ~2-3x a bare RTT; the same node over an HTTP target measured
 * 40-60% of the HTTPS figure, which is the calibre peers report. The
 * probe itself is unchanged: a real request with status-code
 * validation (F2) — only the target protocol changed.
 *
 * Migration rule (same shape as the F2 legacy migration and the
 * settings-subtraction one): a stored value equal to either historical
 * default was the default riding along, not a user choice, and moves
 * to the new default; any other stored value is kept as-is.
 */
class LatencyCaliberMigrationTest {

    private fun storedState(settingsJson: String): PersistedAppState =
        AppStateStore.parseState(JSONObject("""{"settings": $settingsJson}"""))

    @Test
    fun defaultConstantIsTheCloudflareHttpTarget() {
        assertEquals("http://cp.cloudflare.com/generate_204", DEFAULT_DELAY_TEST_URL)
        assertEquals(DEFAULT_DELAY_TEST_URL, AppStateStore.defaultSettings().delayTestUrl)
    }

    @Test
    fun storedPreviousHttpsDefaultMigratesOnParse() {
        val parsed = storedState("""{"delayTestUrl": "$PREVIOUS_DEFAULT_DELAY_TEST_URL"}""")
        assertEquals(DEFAULT_DELAY_TEST_URL, parsed.settings.delayTestUrl)
    }

    @Test
    fun storedLegacyHttpDefaultStillMigratesOnParse() {
        val parsed = storedState("""{"delayTestUrl": "$LEGACY_DEFAULT_DELAY_TEST_URL"}""")
        assertEquals(DEFAULT_DELAY_TEST_URL, parsed.settings.delayTestUrl)
    }

    @Test
    fun gatedMigrationMovesBothHistoricalDefaults() {
        val base = storedState("""{}""")
        for (old in listOf(PREVIOUS_DEFAULT_DELAY_TEST_URL, LEGACY_DEFAULT_DELAY_TEST_URL)) {
            val stored = base.copy(settings = base.settings.copy(delayTestUrl = old))
            assertEquals(
                DEFAULT_DELAY_TEST_URL,
                AppStateStore.migrateDelayTestCaliber(stored).settings.delayTestUrl,
            )
        }
    }

    @Test
    fun userCustomUrlIsKeptByParseAndMigration() {
        val custom = "https://example.com/generate_204"
        val parsed = storedState("""{"delayTestUrl": "$custom"}""")
        assertEquals(custom, parsed.settings.delayTestUrl)
        assertEquals(custom, AppStateStore.migrateDelayTestCaliber(parsed).settings.delayTestUrl)
    }

    @Test
    fun migrationIsIdempotentOnTheNewDefault() {
        val parsed = storedState("""{"delayTestUrl": "$DEFAULT_DELAY_TEST_URL"}""")
        assertEquals(parsed, AppStateStore.migrateDelayTestCaliber(parsed))
    }

    @Test
    fun fallbackListKeepsCpHttpFirstAndGstaticHttpsAsFallback() {
        val urls = com.mallocgfw.app.xray.NodeLatencyTester.buildProbeUrls(DEFAULT_DELAY_TEST_URL)
        assertEquals(DEFAULT_DELAY_TEST_URL, urls.first())
        assertEquals("http://cp.cloudflare.com/generate_204", urls.first())
        assertTrue(urls.contains(PREVIOUS_DEFAULT_DELAY_TEST_URL))
    }
}
