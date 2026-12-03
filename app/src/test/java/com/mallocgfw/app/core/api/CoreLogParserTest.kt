package com.mallocgfw.app.core.api

import org.junit.Assert.assertEquals
import org.junit.Test

class CoreLogParserTest {

    @Test
    fun parsesTheLineAppLogManagerWrites() {
        val entry = CoreLogParser.parse("2026-12-03 18:40:01 [XrayCoreManager] 官方 Xray 内核已就绪")

        assertEquals("2026-12-03 18:40:01", entry.timestamp)
        assertEquals("XrayCoreManager", entry.tag)
        assertEquals("官方 Xray 内核已就绪", entry.message)
    }

    @Test
    fun keepsBracketsInsideTheMessage() {
        val entry = CoreLogParser.parse("2026-12-03 18:40:01 [CoreApi] workDir [/data/x] ignored")

        assertEquals("CoreApi", entry.tag)
        assertEquals("workDir [/data/x] ignored", entry.message)
    }

    @Test
    fun anUnrecognisedLineSurvivesWhole() {
        // Xray's own stderr may land in the log file without our prefix.
        val entry = CoreLogParser.parse("failed to dial: connection refused")

        assertEquals("", entry.timestamp)
        assertEquals("", entry.tag)
        assertEquals("failed to dial: connection refused", entry.message)
    }
}
