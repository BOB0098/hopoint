package com.mallocgfw.app.ui

import com.mallocgfw.app.model.AppStateStore
import com.mallocgfw.app.model.LocalNodeDraft
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T3-4 (2026-12-05): three editors dropped unsaved content on back with
 * no warning — the custom config, the subscription override, and the
 * manual node builder. The rule editor already had the fix (exitAttempt:
 * leaving auto-saves when the content is valid, stays with the error
 * when it is not); these three now follow it. The auto-save decision
 * hinges on the dirty check, so these tests pin it: untouched content
 * is clean (back exits at once), any change is dirty (back must save,
 * not drop), and reverting to the saved value is clean again.
 */
class EditorDirtyCheckTest {

    @Test
    fun customConfigDirtyTracksTextAndToggle() {
        val settings = AppStateStore.defaultSettings()
            .copy(customConfigText = "{\"log\":{}}", customConfigEnabled = true)
        assertFalse(isCustomConfigDirty("{\"log\":{}}", true, settings))
        // Changed text is dirty.
        assertTrue(isCustomConfigDirty("{\"log\":{},\"dns\":{}}", true, settings))
        // A flipped toggle is dirty even with the same text.
        assertTrue(isCustomConfigDirty("{\"log\":{}}", false, settings))
        // Reverting to the saved values is clean again.
        assertFalse(isCustomConfigDirty("{\"log\":{}}", true, settings))
    }

    @Test
    fun customConfigEmptyDraftIsClean() {
        val settings = AppStateStore.defaultSettings()
        assertFalse(isCustomConfigDirty("", false, settings))
        assertTrue(isCustomConfigDirty("{}", false, settings))
    }

    @Test
    fun overrideDirtyTracksText() {
        assertFalse(isOverrideDirty("{\"routing\":{}}", "{\"routing\":{}}"))
        assertTrue(isOverrideDirty("{\"routing\":{},\"dns\":{}}", "{\"routing\":{}}"))
        // Clearing a stored override is a change (blank saves as "clear").
        assertTrue(isOverrideDirty("", "{\"routing\":{}}"))
        assertFalse(isOverrideDirty("", ""))
    }

    @Test
    fun nodeBuilderDraftDirtyTracksContent() {
        assertFalse(isLocalNodeDraftDirty(LocalNodeDraft()))
        // Any filled field makes the draft dirty.
        assertTrue(isLocalNodeDraftDirty(LocalNodeDraft(address = "example.com")))
        assertTrue(isLocalNodeDraftDirty(LocalNodeDraft(userId = "0b4f8e8c-4c8a-4c34-9d36-0d2a5c1d7a11")))
        assertTrue(isLocalNodeDraftDirty(LocalNodeDraft(nodeName = "My node")))
    }
}
