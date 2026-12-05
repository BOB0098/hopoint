package com.mallocgfw.app.sync

import com.mallocgfw.app.model.SubscriptionItem
import com.mallocgfw.app.model.SubscriptionUsage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionRemindersTest {
    private val now = 1_800_000_000_000L
    private val day = 24L * 60 * 60 * 1000
    private val gb = 1L shl 30

    private fun sub(id: String, usage: SubscriptionUsage?) =
        SubscriptionItem(id, id, "订阅", 1, "刚刚", nextSync = "手动", status = "已同步", autoUpdate = true, usage = usage)

    private fun keys(vararg subs: SubscriptionItem) = SubscriptionReminders.due(subs.toList(), now).associate { it.subscriptionId to it.keys }

    @Test
    fun expiryWarnsInTheLastThreeDaysAndOnceExpired() {
        val due = keys(
            sub("far", SubscriptionUsage(expireAtSec = (now + 10 * day) / 1000)),
            sub("soon", SubscriptionUsage(expireAtSec = (now + 2 * day) / 1000)),
            sub("over", SubscriptionUsage(expireAtSec = (now - day) / 1000)),
            sub("none", null),
        )
        assertEquals(setOf("soon", "over"), due.keys)
        assertTrue(due.getValue("soon").single().startsWith("expiring|"))
        assertTrue(due.getValue("over").single().startsWith("expired|"))
    }

    @Test
    fun trafficWarnsFromNinetyPercentAndWhenUsedUp() {
        val due = keys(
            sub("ok", SubscriptionUsage(uploadBytes = 0, downloadBytes = 50 * gb, totalBytes = 100 * gb)),
            sub("high", SubscriptionUsage(uploadBytes = 1 * gb, downloadBytes = 90 * gb, totalBytes = 100 * gb)),
            sub("out", SubscriptionUsage(uploadBytes = 0, downloadBytes = 100 * gb, totalBytes = 100 * gb)),
            sub("unlimited", SubscriptionUsage(uploadBytes = 0, downloadBytes = 500 * gb, totalBytes = 0)),
        )
        assertEquals(setOf("high", "out"), due.keys)
        assertTrue(due.getValue("high").single().startsWith("traffic|"))
        assertTrue(due.getValue("out").single().startsWith("usedup|"))
        // A renewed plan (new allowance) is a new warning.
        val renewed = keys(sub("high", SubscriptionUsage(uploadBytes = 1 * gb, downloadBytes = 190 * gb, totalBytes = 200 * gb)))
        assertTrue(renewed.getValue("high").single() != due.getValue("high").single())
    }

    @Test
    fun trafficWarningsSurviveHugeReportedValues() {
        // B-F3: used * 100 and limit * 90 both overflowed at this scale, so
        // neither the 90% warning nor "used up" ever fired.
        val total = 9_000_000_000_000_000_000L
        val due = keys(
            sub("out", SubscriptionUsage(uploadBytes = 8_000_000_000_000_000_000L, downloadBytes = 8_000_000_000_000_000_000L, totalBytes = total)),
            sub("high", SubscriptionUsage(uploadBytes = 0, downloadBytes = 8_100_000_000_000_000_000L, totalBytes = total)),
            sub("under", SubscriptionUsage(uploadBytes = 0, downloadBytes = 8_000_000_000_000_000_000L, totalBytes = total)),
        )
        assertEquals(setOf("out", "high"), due.keys)
        assertTrue(due.getValue("out").single().startsWith("usedup|"))
        assertTrue(due.getValue("high").single().startsWith("traffic|"))
        // The displayed percent is exact at this scale too: exactly 90%.
        val high = SubscriptionReminders.due(
            listOf(sub("high", SubscriptionUsage(uploadBytes = 0, downloadBytes = 8_100_000_000_000_000_000L, totalBytes = total))),
            now,
        )
        assertTrue(high.single().lines.any { it.contains("90%") })
    }

}
