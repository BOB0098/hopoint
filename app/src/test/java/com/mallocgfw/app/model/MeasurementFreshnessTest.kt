package com.mallocgfw.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** B-F4: the shared age behind every latency/download freshness decision. */
class MeasurementFreshnessTest {
    private val now = 1_800_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    @Test
    fun futureStampsHaveNoUsableAge() {
        // A stamp 30 days ahead must not read as "just measured".
        assertNull(measurementAgeMs(now + 30 * day, now))
        assertNull(measurementAgeMs(now + 1, now))
    }

    @Test
    fun unsetAndNormalStamps() {
        assertNull(measurementAgeMs(0L, now))
        assertEquals(0L, measurementAgeMs(now, now))
        assertEquals(60_000L, measurementAgeMs(now - 60_000L, now))
    }
}
