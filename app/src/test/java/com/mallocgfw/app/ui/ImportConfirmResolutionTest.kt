package com.mallocgfw.app.ui

import com.mallocgfw.app.model.AppScreen
import com.mallocgfw.app.model.MainTab
import com.mallocgfw.app.model.ServerGroupType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B-F1 (2026-12-06): confirming an import used to push the Subscriptions
 * page with navigateSecondary and never clear pendingImport, so Back from
 * the landing page returned to the already-consumed ConfirmImport screen
 * (preview still present, import button live) — the user's "stuck on the
 * config page". These tests pin the resolution the onConfirm callback in
 * MallocGfwApp now follows: the pending preview is consumed, the landing
 * is a main-tab root (goToMain clears the back stack), and Back can never
 * re-enter ConfirmImport.
 */
class ImportConfirmResolutionTest {

    @Test
    fun subscriptionImportClearsPendingAndLandsOnSubscriptionsTabRoot() {
        val resolution = resolveImportConfirm(ServerGroupType.Subscription)
        assertTrue(resolution.pendingImportCleared)
        assertEquals(MainTab.Subscriptions, resolution.landingTab)
        assertEquals(AppScreen.Subscriptions, resolution.landingScreen)
        assertFalse(resolution.openManualNodes)
    }

    @Test
    fun subscriptionImportBackStackCannotReenterConfirmImport() {
        val resolution = resolveImportConfirm(ServerGroupType.Subscription)
        // Tab root: nothing underneath, so Back leaves / switches tab
        // instead of popping back to the confirm page.
        assertTrue(resolution.backStackAfterLanding.isEmpty())
        assertFalse(AppScreen.ConfirmImport in resolution.backStackAfterLanding)
        assertFalse(resolution.landingScreen == AppScreen.ConfirmImport)
    }

    @Test
    fun localImportClearsPendingAndLandsOnManualNodesUnderSettings() {
        val resolution = resolveImportConfirm(ServerGroupType.Local)
        assertTrue(resolution.pendingImportCleared)
        assertEquals(MainTab.Settings, resolution.landingTab)
        assertEquals(AppScreen.ManualNodes, resolution.landingScreen)
        assertTrue(resolution.openManualNodes)
    }

    @Test
    fun localImportBackGoesToSettingsRootNotConfirmImport() {
        val resolution = resolveImportConfirm(ServerGroupType.Local)
        assertEquals(listOf(AppScreen.Settings), resolution.backStackAfterLanding)
        assertFalse(AppScreen.ConfirmImport in resolution.backStackAfterLanding)
    }
}
