package io.github.bob0098.nodepick.domain.privacy

import io.github.bob0098.nodepick.data.upload.FeedbackBatch
import io.github.bob0098.nodepick.domain.model.Carrier
import io.github.bob0098.nodepick.domain.model.FailureType
import io.github.bob0098.nodepick.domain.model.NetworkType
import io.github.bob0098.nodepick.domain.model.QualitySample
import io.github.bob0098.nodepick.domain.model.Region
import io.github.bob0098.nodepick.domain.model.SampleSource
import io.github.bob0098.nodepick.domain.model.UserProfile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 隐私闸门的验收测试，对应任务书 §12「隐私测试」四项。
 */
class FeedbackPolicyTest {

    private fun profile(
        region: Region? = Region.MAINLAND,
        consent: Boolean = true,
        version: Int = FeedbackPolicy.REQUIRED_CONSENT_VERSION,
        token: String? = "tok-abc"
    ) = UserProfile(
        region = region,
        carrier = Carrier.TELECOM,
        feedbackConsent = consent,
        consentVersion = version,
        contributorToken = token
    )

    private fun sample(
        region: Region = Region.MAINLAND,
        success: Boolean = true,
        latency: Int? = 120
    ) = QualitySample(
        anonymousUserId = "user-hash",
        nodeId = "local-alias",
        region = region,
        networkType = NetworkType.WIFI,
        carrier = Carrier.TELECOM,
        testTimeMillis = NOW,
        connectionSuccess = success,
        connectionLatencyMs = latency,
        proxyLatencyMs = if (success) latency else null,
        downloadBytesPerSec = null,
        failureType = if (success) null else FailureType.TIMEOUT,
        source = SampleSource.LOCAL
    )

    // —— 未授权不上传 ——

    @Test
    fun `no consent denies upload`() {
        val decision = FeedbackPolicy.decide(profile(consent = false), sample())
        assertEquals(FeedbackPolicy.DenialReason.NO_CONSENT, (decision as FeedbackPolicy.Decision.Denied).reason)
    }

    @Test
    fun `fresh install cannot upload anything`() {
        val batch = FeedbackBatch.build(
            UserProfile.UNDECLARED,
            listOf(FeedbackBatch.UploadCandidate(sample(), "fp1")),
            "0.1.0"
        )
        assertNull(batch)
    }

    @Test
    fun `outdated consent version denies upload`() {
        val decision = FeedbackPolicy.decide(profile(version = 0), sample())
        assertEquals(
            FeedbackPolicy.DenialReason.CONSENT_OUTDATED,
            (decision as FeedbackPolicy.Decision.Denied).reason
        )
    }

    // —— 地区未声明 / 不一致 ——

    @Test
    fun `undeclared sample region denies upload`() {
        val decision = FeedbackPolicy.decide(profile(), sample(region = Region.UNKNOWN))
        assertEquals(
            FeedbackPolicy.DenialReason.REGION_UNDECLARED,
            (decision as FeedbackPolicy.Decision.Denied).reason
        )
    }

    @Test
    fun `profile without declared region denies upload`() {
        val decision = FeedbackPolicy.decide(profile(region = null), sample())
        assertEquals(
            FeedbackPolicy.DenialReason.REGION_MISMATCH,
            (decision as FeedbackPolicy.Decision.Denied).reason
        )
    }

    @Test
    fun `region mismatch denies upload`() {
        val decision = FeedbackPolicy.decide(profile(region = Region.EUROPE), sample(region = Region.MAINLAND))
        assertEquals(
            FeedbackPolicy.DenialReason.REGION_MISMATCH,
            (decision as FeedbackPolicy.Decision.Denied).reason
        )
    }

    @Test
    fun `missing contributor token denies upload`() {
        val decision = FeedbackPolicy.decide(profile(token = null), sample())
        assertEquals(
            FeedbackPolicy.DenialReason.NO_CONTRIBUTOR_TOKEN,
            (decision as FeedbackPolicy.Decision.Denied).reason
        )
    }

    @Test
    fun `fully authorized sample is allowed`() {
        assertTrue(FeedbackPolicy.isAllowed(profile(), sample()))
    }

    // —— 上传载荷只含白名单字段 ——

    @Test
    fun `batch contains only whitelisted keys`() {
        val batch = FeedbackBatch.build(
            profile(),
            listOf(FeedbackBatch.UploadCandidate(sample(), "fp1")),
            "0.1.0"
        )
        assertNotNull(batch)
        assertEquals(1, batch!!.count)

        val root = Json.parseToJsonElement(batch.json).jsonObject
        assertEquals(FeedbackBatch.SCHEMA, root["schema"]!!.toString().toInt())
        val item = root["samples"]!!.jsonArray.single().jsonObject
        assertTrue(
            "unexpected keys: ${item.keys - FeedbackBatch.ALLOWED_SAMPLE_KEYS}",
            FeedbackBatch.ALLOWED_SAMPLE_KEYS.containsAll(item.keys)
        )
        assertEquals("fp1", item["nodeId"]!!.toString().trim('"'))
    }

    @Test
    fun `payload leaks no credential or device identifier`() {
        val batch = FeedbackBatch.build(
            profile(),
            listOf(FeedbackBatch.UploadCandidate(sample(), "fp1")),
            "0.1.0"
        )!!
        val json = batch.json

        // 这些词出现在载荷里就说明我们把不该传的东西传了
        listOf(
            "password", "uuid", "address", "port", "rawUri",
            "userKeyHash", "anonymousSampleId", "user-hash", "local-alias"
        ).forEach { forbidden ->
            assertFalse("payload must not contain '$forbidden': $json", json.contains(forbidden, ignoreCase = true))
        }
    }

    @Test
    fun `denied samples are excluded from the batch`() {
        val batch = FeedbackBatch.build(
            profile(region = Region.MAINLAND),
            listOf(
                FeedbackBatch.UploadCandidate(sample(region = Region.MAINLAND), "fp-ok"),
                FeedbackBatch.UploadCandidate(sample(region = Region.EUROPE), "fp-bad")
            ),
            "0.1.0"
        )
        assertEquals(1, batch!!.count)
        assertFalse(batch.json.contains("fp-bad"))
    }

    @Test
    fun `blank fingerprint is skipped`() {
        val batch = FeedbackBatch.build(
            profile(),
            listOf(FeedbackBatch.UploadCandidate(sample(), "  ")),
            "0.1.0"
        )
        assertNull(batch)
    }

    @Test
    fun `batch size is capped`() {
        val candidates = (1..250).map {
            FeedbackBatch.UploadCandidate(sample(), "fp$it")
        }
        val batch = FeedbackBatch.build(profile(), candidates, "0.1.0")
        assertEquals(FeedbackBatch.MAX_BATCH, batch!!.count)
    }

    private companion object {
        const val NOW = 1_800_000_000_000L
    }
}
