package com.mallocgfw.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T2-3: [latencySummaryMessage] — the group latency summary must count
 * nodes skipped because they require disconnect to test. Before the fix,
 * beginLatencyTest rejected those nodes before they reached the run, so
 * they entered neither the tested count nor the skipped-recent count and
 * vanished from the summary entirely.
 *
 * Assertions are locale-independent: tr() follows the JVM locale, so the
 * test accepts the Chinese or the English wording.
 */
class LatencySummaryTest {

    private fun hasRequiresDisconnect(summary: String): Boolean =
        summary.contains("连接中无法检测") || summary.contains("cannot test while connected")

    private fun hasSkippedRecent(summary: String): Boolean =
        summary.contains("15 分钟内已测") || summary.contains("tested in the last 15 min")
    // 问题四 (2026-12-06): the freshness-skip line is gone with the skip
    // itself — a manual run tests the full set, so no summary may ever
    // report nodes skipped for being recently tested.

    @Test
    fun `requires-disconnect skips are counted in the summary`() {
        val summary = latencySummaryMessage(tested = 5, failed = 1, requiresDisconnectCount = 7)
        assertTrue(hasRequiresDisconnect(summary))
        assertTrue(summary.contains("7"))
    }

    @Test
    fun `no requires-disconnect line when none were skipped`() {
        val summary = latencySummaryMessage(tested = 5, failed = 0, requiresDisconnectCount = 0)
        assertFalse(hasRequiresDisconnect(summary))
    }

    @Test
    fun `no skipped-recent line ever appears in the summary`() {
        val summary = latencySummaryMessage(tested = 5, failed = 0, requiresDisconnectCount = 3)
        assertFalse(hasSkippedRecent(summary))
        assertTrue(hasRequiresDisconnect(summary))
    }

    @Test
    fun `failed count still reported`() {
        val summary = latencySummaryMessage(tested = 5, failed = 2, requiresDisconnectCount = 0)
        assertTrue(summary.contains("5"))
        assertTrue(summary.contains("2"))
    }
}
