package com.mallocgfw.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyMigrationTest {
    private val legacy = LegacyMigration.LegacyApp("com.mallocgfw.app", "0.9.5.10")

    @Test
    fun `offers the move only when the old app is there and this one is empty`() {
        assertTrue(LegacyMigration.shouldPrompt(legacy, hasNodes = false, alreadyPrompted = false))
    }

    @Test
    fun `stays quiet when there is nothing to migrate from`() {
        assertFalse(LegacyMigration.shouldPrompt(null, hasNodes = false, alreadyPrompted = false))
    }

    @Test
    fun `stays quiet once nodes exist, so importing cannot replace them by surprise`() {
        assertFalse(LegacyMigration.shouldPrompt(legacy, hasNodes = true, alreadyPrompted = false))
    }

    @Test
    fun `asks only once`() {
        assertFalse(LegacyMigration.shouldPrompt(legacy, hasNodes = false, alreadyPrompted = true))
    }

    @Test
    fun `looks for every package a previous install could have used`() {
        assertEquals(
            listOf(
                "com.mallocgfw.app",
                "com.mallocgfw.app.debug",
                "io.github.bob0098.nodepick.debug",
                "io.github.bob0098.nodepick.slimdebug",
            ),
            LegacyMigration.OTHER_PACKAGES,
        )
    }

    @Test
    fun `the steps say export then import then uninstall, in that order`() {
        val steps = LegacyMigration.steps()
        assertEquals(3, steps.size)
        // tr() falls back to English in unit tests (AppTextLanguage defaults there),
        // so the wording checked here is the English one.
        assertTrue(steps[0].contains("Export"))
        assertTrue(steps[1].contains("Choose backup"))
        assertTrue(steps[2].contains("uninstall"))
    }

    @Test
    fun `both link schemes parse, so old subscription pages keep working`() {
        assertTrue("hopoint" in ImportLinks.SCHEMES)
        assertTrue("purplebear" in ImportLinks.SCHEMES)
        val request = ImportLinks.parse("hopoint://sub?url=https%3A%2F%2Fexample.com%2Fsub")
        assertEquals("https://example.com/sub", request?.url)
    }
}
