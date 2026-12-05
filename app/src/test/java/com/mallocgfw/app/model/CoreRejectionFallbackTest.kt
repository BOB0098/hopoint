package com.mallocgfw.app.model

import com.mallocgfw.app.xray.CoreFailure
import com.mallocgfw.app.xray.CoreFailureCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * A-F6: the core-rejection fallback decision
 * ([EffectiveConfig.fallbackAfterCoreRejection]) — the same decision
 * XrayCoreManager's start path makes after a failed attempt. The fake
 * core below mirrors that start path's shape: attempt the effective
 * config, on rejection ask for the one fallback, attempt it, and
 * whatever the second attempt does is final.
 */
class CoreRejectionFallbackTest {

    private var previousLanguage: TextLanguage? = null

    @Before
    fun setUp() {
        previousLanguage = AppTextLanguage.current
        AppTextLanguage.current = TextLanguage.Chinese
    }

    @After
    fun tearDown() {
        previousLanguage?.let { AppTextLanguage.current = it }
    }

    /** A fake core: rejects any config containing [badMarker], accepts the rest, records every attempt. */
    private class FakeCore(private val badMarker: String) {
        val attempted = mutableListOf<String>()

        fun attempt(configJson: String): Result<String> {
            attempted += configJson
            return if (badMarker in configJson) {
                Result.failure(IllegalStateException("core rejected the config"))
            } else {
                Result.success(configJson)
            }
        }
    }

    /** Mirrors XrayCoreManager.startWithConfig's attempt → fallback → attempt sequence. */
    private fun startWithFakeCore(core: FakeCore, effective: EffectiveConfig): Result<String> {
        var result = core.attempt(effective.json)
        if (result.isFailure) {
            val fallback = effective.fallbackAfterCoreRejection(result.exceptionOrNull()?.message)
            if (fallback != null) {
                result = core.attempt(fallback.json)
            }
        }
        return result
    }

    /** The audit's dynamic case: a dns.servers port the core refuses, merged into a Generated config. */
    private fun generatedWithOverride() = EffectiveConfig(
        json = """{"dns":{"servers":[{"address":"1.1.1.1","port":70000}]}}""",
        source = ConfigSource.Generated,
        overrideFreeJson = """{"dns":{"servers":[{"address":"1.1.1.1","port":53}]}}""",
    )

    @Test
    fun coreRejectionOfOverrideConfigRetriesOnceWithoutTheOverride() {
        val effective = generatedWithOverride()
        val core = FakeCore(badMarker = "70000")
        val result = startWithFakeCore(core, effective)
        assertTrue(result.isSuccess)
        // Exactly two attempts: the override-carrying config, then the
        // same config without the override — and the running config is
        // the override-free one.
        assertEquals(listOf(effective.json, effective.overrideFreeJson), core.attempted)
        assertEquals(effective.overrideFreeJson, result.getOrNull())
    }

    @Test
    fun overrideFallbackCarriesTheOverrideFreeConfigAndAPageNote() {
        val fallback = generatedWithOverride().fallbackAfterCoreRejection("core rejected the config")
        assertNotNull(fallback)
        assertEquals(ConfigSource.OverrideFallback, fallback!!.source)
        assertEquals(generatedWithOverride().overrideFreeJson, fallback.json)
        // The note is the page-state wording the runtime store carries.
        assertTrue(fallback.note!!.contains("配置覆写被核心拒绝"))
        assertTrue(fallback.note!!.contains("已回退到无覆写配置"))
    }

    @Test
    fun generatedWithoutOverrideIsNotRetried() {
        val plain = EffectiveConfig(json = "bad-config", source = ConfigSource.Generated)
        assertNull(plain.fallbackAfterCoreRejection("core rejected the config"))
        val core = FakeCore(badMarker = "bad")
        val result = startWithFakeCore(core, plain)
        assertTrue(result.isFailure)
        assertEquals(listOf("bad-config"), core.attempted)
    }

    @Test
    fun overrideFreeIdenticalToEffectiveHasNoFallback() {
        // Dropping the override changed nothing: a retry would hand the
        // core the identical config, so there is no fallback.
        val same = EffectiveConfig(json = "{}", source = ConfigSource.Generated, overrideFreeJson = "{}")
        assertNull(same.fallbackAfterCoreRejection("core rejected the config"))
    }

    @Test
    fun customConfigStillFallsBackToTheGeneratedConfig() {
        val custom = EffectiveConfig(
            json = "custom-json",
            source = ConfigSource.Custom,
            generatedJson = "generated-json",
        )
        val fallback = custom.fallbackAfterCoreRejection("core rejected the config")
        assertNotNull(fallback)
        assertEquals(ConfigSource.CustomFallback, fallback!!.source)
        assertEquals("generated-json", fallback.json)
        assertTrue(fallback.note!!.contains("已回退到生成配置"))

        val core = FakeCore(badMarker = "custom")
        val result = startWithFakeCore(core, custom)
        assertTrue(result.isSuccess)
        assertEquals(listOf("custom-json", "generated-json"), core.attempted)
    }

    @Test
    fun customConfigWithoutGeneratedConfigHasNoFallback() {
        val custom = EffectiveConfig(json = "custom-json", source = ConfigSource.Custom)
        assertNull(custom.fallbackAfterCoreRejection("core rejected the config"))
    }

    @Test
    fun fallbackConfigsHaveNoFurtherFallback() {
        // The retry happens exactly once: neither fallback source may
        // produce another fallback, so a rejected fallback can never
        // turn into a retry loop.
        val overrideFallback = generatedWithOverride().fallbackAfterCoreRejection("x")!!
        assertNull(overrideFallback.fallbackAfterCoreRejection("x"))
        val customFallback = EffectiveConfig(
            json = "c",
            source = ConfigSource.Custom,
            generatedJson = "g",
        ).fallbackAfterCoreRejection("x")!!
        assertNull(customFallback.fallbackAfterCoreRejection("x"))
    }

    @Test
    fun fallbackThatAlsoFailsIsAttemptedExactlyTwice() {
        val effective = generatedWithOverride()
        // Both configs carry a dns section: this fake core rejects both.
        val core = FakeCore(badMarker = "dns")
        val result = startWithFakeCore(core, effective)
        assertTrue(result.isFailure)
        assertEquals(2, core.attempted.size)
        assertEquals(listOf(effective.json, effective.overrideFreeJson), core.attempted)
    }

    @Test
    fun failureAfterFallbackStaysAConfigFailure() {
        // XrayCoreManager.attempt() records a core rejection on the
        // snapshot as CoreFailureCategory.Config; the service's
        // classification takes that snapshot category, so a fallback
        // that also fails is still a deterministic Config failure —
        // shown to the user, never auto-retried (A-F7 semantics).
        val category = CoreFailure.classify(
            error = IllegalStateException("core rejected the config"),
            snapshotCategory = CoreFailureCategory.Config,
        )
        assertEquals(CoreFailureCategory.Config, category)
        assertFalse(CoreFailure.isAutoRetryable(category))
    }
}
