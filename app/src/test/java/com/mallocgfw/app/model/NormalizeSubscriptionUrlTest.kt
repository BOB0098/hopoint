package com.mallocgfw.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * T3-7 (2026-12-05): batch import de-duplicated subscription URLs by
 * exact string, so the same subscription pasted with a trailing slash
 * (or a differently-cased host) built a second copy of itself — the
 * group id is the raw URL's SHA-256, so the variant sailed past the
 * check. The fix compares normalised URLs. These tests pin the
 * normalisation so a variant can never again pass as a new subscription,
 * and so normalisation never collapses two genuinely different
 * subscriptions (or mangles a case-sensitive password) into one.
 */
class NormalizeSubscriptionUrlTest {

    @Test
    fun trailingSlashIsTheSameSubscription() {
        assertEquals(
            ImportParser.normalizeSubscriptionUrl("https://sub.example.com/api"),
            ImportParser.normalizeSubscriptionUrl("https://sub.example.com/api/"),
        )
        assertEquals(
            ImportParser.normalizeSubscriptionUrl("https://sub.example.com"),
            ImportParser.normalizeSubscriptionUrl("https://sub.example.com/"),
        )
    }

    @Test
    fun hostAndSchemeCaseIsTheSameSubscription() {
        assertEquals(
            ImportParser.normalizeSubscriptionUrl("https://sub.example.com/api"),
            ImportParser.normalizeSubscriptionUrl("HTTPS://SUB.EXAMPLE.COM/api"),
        )
    }

    @Test
    fun emptyTrailingQueryIsTheSameSubscription() {
        assertEquals(
            ImportParser.normalizeSubscriptionUrl("https://sub.example.com/api"),
            ImportParser.normalizeSubscriptionUrl("https://sub.example.com/api?"),
        )
    }

    @Test
    fun differentPathsStayDifferent() {
        assertNotEquals(
            ImportParser.normalizeSubscriptionUrl("https://sub.example.com/api"),
            ImportParser.normalizeSubscriptionUrl("https://sub.example.com/other"),
        )
    }

    @Test
    fun differentQueriesStayDifferent() {
        assertNotEquals(
            ImportParser.normalizeSubscriptionUrl("https://sub.example.com/api?token=aaa"),
            ImportParser.normalizeSubscriptionUrl("https://sub.example.com/api?token=bbb"),
        )
    }

    @Test
    fun userInfoCaseIsPreserved() {
        // A password is case-sensitive: only the host is folded.
        assertEquals(
            "https://user:PASS@sub.example.com/api",
            ImportParser.normalizeSubscriptionUrl("https://user:PASS@SUB.EXAMPLE.COM/api/"),
        )
    }

    @Test
    fun nonUrlInputIsReturnedTrimmed() {
        assertEquals("not a url", ImportParser.normalizeSubscriptionUrl("  not a url  "))
    }
}
