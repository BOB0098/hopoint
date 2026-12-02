package io.github.bob0098.nodepick.ui.model

import io.github.bob0098.nodepick.data.db.NodeEntity
import io.github.bob0098.nodepick.domain.model.QualityLevel
import io.github.bob0098.nodepick.domain.model.ScoreScope
import io.github.bob0098.nodepick.domain.quality.ComponentScores
import io.github.bob0098.nodepick.domain.quality.ScoreResult
import io.github.bob0098.nodepick.domain.ranking.RankedNode
import io.github.bob0098.nodepick.domain.ranking.RankSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 界面文案的回归测试。
 *
 * 这些断言看着"只是字符串"，实际是在锁死任务书 §6 的红线：
 * 海外探测通过不得被描述成质量结论；没有数据不得显示 0。
 */
class NodeRowFactoryTest {

    private fun node(id: String = "n1", name: String = "香港 01", region: String = "香港") = NodeEntity(
        nodeId = id,
        anonymousId = "anon-$id",
        name = name,
        protocol = "vmess",
        address = "1.2.3.4",
        port = 443,
        region = region,
        source = "BUILTIN",
        groupId = "g1",
        rawUri = "vmess://xxx",
        firstSeenAt = 0,
        lastSeenAt = 0
    )

    private fun score(
        level: QualityLevel,
        samples: Int = 1,
        latency: Double? = null,
        score: Double? = null
    ) = ScoreResult(
        scope = ScoreScope.Local,
        score = score,
        components = ComponentScores(null, null, null, null),
        sampleCount = samples,
        uniqueUserCount = 1,
        effectiveSampleCount = samples.toDouble(),
        confidence = 0.5,
        freshness = 1.0,
        periodCount = 1,
        level = level,
        meanLatencyMs = latency
    )

    private fun ranked(
        local: ScoreResult? = null,
        probeOk: Boolean? = null,
        section: RankSection = RankSection.UNTESTED
    ) = RankedNode(node = node(), localScore = local, probeOk = probeOk, section = section)

    @Test
    fun `probe-only node must not be described as a quality conclusion`() {
        val row = NodeRowFactory.build(ranked(probeOk = true), null)

        assertTrue(row.statusText.contains("海外探测通过"))
        assertTrue(row.statusText.contains("本机未测"))
        // 绝不能出现"稳定""低延迟""高速"这类结论词
        assertFalse(row.statusText.contains("稳定"))
        assertFalse(row.statusText.contains("低延迟"))
        assertEquals(NodeBadge.PROBE, row.badge)
    }

    @Test
    fun `probe failure is not a death sentence`() {
        val row = NodeRowFactory.build(ranked(probeOk = false), null)

        assertTrue(row.statusText.contains("海外探测未通过"))
        // 必须带"本机未测"，否则用户会以为已经在本机验证过了
        assertTrue(row.statusText.contains("本机未测"))
        assertEquals(NodeBadge.PROBE, row.badge)
    }

    @Test
    fun `untested node is neither good nor bad`() {
        val row = NodeRowFactory.build(ranked(), null)

        assertEquals("尚未检测", row.statusText)
        assertEquals(NodeBadge.NONE, row.badge)
        assertNull(row.latencyText)
    }

    @Test
    fun `local failure reports sample count instead of a vague verdict`() {
        val row = NodeRowFactory.build(
            ranked(local = score(QualityLevel.UNTESTED, samples = 3), section = RankSection.LOCAL_FAILED),
            null
        )

        assertEquals("本机 3 次未通过", row.statusText)
        assertEquals(NodeBadge.LOCAL, row.badge)
    }

    @Test
    fun `locally verified node shows level label and latency`() {
        val row = NodeRowFactory.build(
            ranked(local = score(QualityLevel.LOCAL_VERIFIED, samples = 2, latency = 82.4)),
            null
        )

        assertEquals("本机验证通过", row.statusText)
        assertEquals("82 ms", row.latencyText)
        assertEquals(NodeBadge.LOCAL, row.badge)
        assertTrue(row.metaText.contains("2 样本"))
    }

    @Test
    fun `selected flag follows node id`() {
        assertTrue(NodeRowFactory.build(ranked(), "n1").selected)
        assertFalse(NodeRowFactory.build(ranked(), "other").selected)
    }

    @Test
    fun `blank name falls back to address and port`() {
        val blank = node(name = "")
        val row = NodeRowFactory.build(
            RankedNode(node = blank, localScore = null, probeOk = null, section = RankSection.UNTESTED),
            null
        )
        assertEquals("1.2.3.4:443", row.name)
    }

    @Test
    fun `protocol labels are normalized`() {
        assertEquals("VMess", NodeRowFactory.protocolLabel("vmess"))
        assertEquals("VMess", NodeRowFactory.protocolLabel("VMESS"))
        assertEquals("SS", NodeRowFactory.protocolLabel("shadowsocks"))
        assertEquals("SOCKS5", NodeRowFactory.protocolLabel("socks5"))
        assertEquals("Trojan", NodeRowFactory.protocolLabel("Trojan"))
    }

    @Test
    fun `section hints correct the three common misreadings`() {
        assertTrue(NodeRowFactory.hintOf(RankSection.PROBE_CANDIDATE).contains("尚未在本机验证"))
        assertTrue(NodeRowFactory.hintOf(RankSection.UNTESTED).contains("不代表不可用"))
        assertTrue(NodeRowFactory.hintOf(RankSection.PROBE_FAILED).contains("不代表国内不可用"))
    }
}

class UiFormatTest {

    @Test
    fun `null latency stays null instead of zero`() {
        assertNull(UiFormat.latency(null))
        assertNull(UiFormat.speed(null))
    }

    @Test
    fun `latency thresholds`() {
        assertEquals("<1 ms", UiFormat.latency(0.4))
        assertEquals("1 ms", UiFormat.latency(1.0))
        assertEquals("82 ms", UiFormat.latency(82.4))
        assertEquals("999 ms", UiFormat.latency(999.0))
        assertEquals("1.2 s", UiFormat.latency(1_234.0))
    }

    @Test
    fun `speed thresholds`() {
        assertEquals("512 B/s", UiFormat.speed(512.0))
        assertEquals("2 KB/s", UiFormat.speed(2_048.0))
        assertEquals("1.5 MB/s", UiFormat.speed(1_572_864.0))
    }

    @Test
    fun `relative time buckets`() {
        val now = 1_700_000_000_000L
        assertEquals("从未", UiFormat.relativeTime(0, now))
        assertEquals("刚刚", UiFormat.relativeTime(now - 10_000, now))
        assertEquals("5 分钟前", UiFormat.relativeTime(now - 5 * 60_000, now))
        assertEquals("3 小时前", UiFormat.relativeTime(now - 3 * 3_600_000, now))
        assertEquals("2 天前", UiFormat.relativeTime(now - 2 * 86_400_000L, now))
    }

    @Test
    fun `future timestamp does not produce negative duration`() {
        assertEquals("刚刚", UiFormat.relativeTime(2_000, 1_000))
    }
}
