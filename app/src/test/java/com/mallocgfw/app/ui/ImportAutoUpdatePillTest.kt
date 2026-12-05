package com.mallocgfw.app.ui

import com.mallocgfw.app.model.SubscriptionItem
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T3-6 (2026-12-05): the import confirmation page's "enable auto-update"
 * pill showed ON for every subscription import, because it checked
 * `preview?.subscription != null` ("a subscription object exists") instead
 * of `autoUpdate` ("this subscription actually updates"). A file import
 * and a one-time snapshot link both build a SubscriptionItem with
 * autoUpdate=false, so the pill lied: it promised daily sync for an import
 * that will never refresh. These tests pin the correct condition so the
 * pill cannot go back to "any subscription means auto-update".
 */
class ImportAutoUpdatePillTest {

    private fun subscription(autoUpdate: Boolean): SubscriptionItem {
        return SubscriptionItem(
            id = "sub_test",
            name = "Test",
            type = "subscription",
            nodes = 3,
            updatedAt = "--",
            nextSync = "--",
            status = "ok",
            autoUpdate = autoUpdate,
        )
    }

    @Test
    fun fileImportSubscriptionDoesNotAutoUpdate() {
        // The reported case: a file import builds a subscription object
        // with autoUpdate=false. The pill must be OFF.
        assertFalse(importAutoUpdateChecked(subscription(autoUpdate = false)))
    }

    @Test
    fun liveSubscriptionAutoUpdates() {
        assertTrue(importAutoUpdateChecked(subscription(autoUpdate = true)))
    }

    @Test
    fun noSubscriptionDoesNotAutoUpdate() {
        assertFalse(importAutoUpdateChecked(null))
    }
}
