package io.github.bob0098.nodepick.speedtest

import io.github.bob0098.nodepick.domain.model.Carrier
import io.github.bob0098.nodepick.domain.model.FailureType
import io.github.bob0098.nodepick.domain.model.NetworkType
import io.github.bob0098.nodepick.domain.model.Region
import io.github.bob0098.nodepick.domain.model.SampleSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalQualityRecorderTest {

    private val context = LocalSampleContext(
        region = Region.MAINLAND,
        networkType = NetworkType.WIFI,
        carrier = Carrier.TELECOM,
        userKeyHash = "user1234",
        appVersion = "0.1.0"
    )

    @Test
    fun `successful proxy test becomes a successful local sample`() {
        val result = DelayResult("n1", DelayStatus.SUCCESS, 30, 88, null)
        val sample = LocalSampleMapper.toSample(result, "anon-n1", context, 1000L)

        assertTrue(sample.connectionSuccess)
        assertEquals(88, sample.proxyLatencyMs)
        assertEquals(30, sample.connectionLatencyMs)
        assertNull(sample.failureType)
        assertEquals(SampleSource.LOCAL, sample.source)
    }

    @Test
    fun `tcp reachable but proxy blocked is recorded as failure`() {
        // 端口开着但代理出不去 —— 这正是"TCP 可达 ≠ 节点可用"的那个坑。
        val result = DelayResult("n1", DelayStatus.FAILED, 12, null, FailureType.PROXY_ACCESS_FAILED)
        val sample = LocalSampleMapper.toSample(result, "anon-n1", context, 1000L)

        assertFalse(sample.connectionSuccess)
        assertEquals(FailureType.PROXY_ACCESS_FAILED, sample.failureType)
        assertEquals(12, sample.connectionLatencyMs)
        assertNull(sample.proxyLatencyMs)
    }

    @Test
    fun `timeout and connection failure stay distinguishable`() {
        val timeout = LocalSampleMapper.toSample(
            DelayResult("n1", DelayStatus.TIMEOUT, null, null, FailureType.TIMEOUT),
            "anon-n1", context, 1L
        )
        val refused = LocalSampleMapper.toSample(
            DelayResult("n2", DelayStatus.FAILED, null, null, FailureType.CONNECTION_REFUSED),
            "anon-n2", context, 1L
        )
        assertEquals(FailureType.TIMEOUT, timeout.failureType)
        assertEquals(FailureType.CONNECTION_REFUSED, refused.failureType)
        assertTrue(timeout.failureType != refused.failureType)
    }

    @Test
    fun `entity carries no connection credentials`() {
        val result = DelayResult("n1", DelayStatus.SUCCESS, 30, 88, null)
        val sample = LocalSampleMapper.toSample(result, "anon-n1", context, 1000L)
        val entity = LocalSampleMapper.toEntity(sample, "sample-1", "0.1.0")

        // FeedbackSampleEntity 里根本没有地址/端口/UUID/密码字段，这里断言的是
        // "写进去的都是匿名值"，防止有人后来加了字段又把明文塞进去。
        assertEquals("anon-n1", entity.nodeAnonymousId)
        assertEquals("user1234", entity.userKeyHash)
        assertEquals("LOCAL", entity.dataSource)
        assertFalse(entity.uploaded)
    }

    @Test
    fun `unknown carrier is stored as null instead of a fake value`() {
        val ctx = context.copy(carrier = Carrier.UNKNOWN)
        val sample = LocalSampleMapper.toSample(
            DelayResult("n1", DelayStatus.SUCCESS, 30, 88, null), "anon-n1", ctx, 1L
        )
        val entity = LocalSampleMapper.toEntity(sample, "s", "0.1.0")
        assertNull(entity.carrier)
    }
}
