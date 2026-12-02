package io.github.bob0098.nodepick.domain.ranking

import io.github.bob0098.nodepick.data.db.NodeEntity
import io.github.bob0098.nodepick.domain.model.QualityLevel
import io.github.bob0098.nodepick.domain.model.ScoreScope
import io.github.bob0098.nodepick.domain.quality.ComponentScores
import io.github.bob0098.nodepick.domain.quality.ScoreResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NodeRankingTest {

    private fun node(id: String, name: String, enabled: Boolean = true) = NodeEntity(
        nodeId = id,
        anonymousId = "anon-$id",
        name = name,
        protocol = "vless",
        address = "1.2.3.4",
        port = 443,
        region = "日本",
        source = "BUILTIN",
        groupId = "s1",
        rawUri = "vless://$id@1.2.3.4:443",
        firstSeenAt = 0,
        lastSeenAt = 0,
        enabled = enabled
    )

    private fun local(
        level: QualityLevel,
        latency: Double? = null,
        score: Double? = null,
        samples: Int = 1,
        successComponent: Double? = null
    ) = ScoreResult(
        scope = ScoreScope.Local,
        score = score,
        components = ComponentScores(successComponent, null, null, null),
        sampleCount = samples,
        uniqueUserCount = 1,
        effectiveSampleCount = samples.toDouble(),
        confidence = 0.5,
        freshness = 1.0,
        periodCount = 1,
        level = level,
        meanLatencyMs = latency
    )

    private fun sectionOf(sections: List<RankedSection>, s: RankSection) =
        sections.single { it.section == s }

    @Test
    fun `every node lands in exactly one section`() {
        val nodes = listOf(node("a", "A"), node("b", "B"), node("c", "C"))
        val sections = NodeRanking.rank(
            nodes,
            localScores = mapOf("a" to local(QualityLevel.LOCAL_VERIFIED, 80.0)),
            probeOk = mapOf("b" to true)
        )
        assertEquals(3, sections.sumOf { it.size })
        val ids = sections.flatMap { it.nodes }.map { it.node.nodeId }
        assertEquals(listOf("a", "b", "c").sorted(), ids.sorted())
    }

    @Test
    fun `locally verified node outranks probe-only candidate`() {
        val sections = NodeRanking.rank(
            listOf(node("a", "A"), node("b", "B")),
            localScores = mapOf("b" to local(QualityLevel.LOCAL_VERIFIED, 300.0)),
            probeOk = mapOf("a" to true)
        )
        assertEquals("b", sectionOf(sections, RankSection.LOCAL_BEST).nodes.single().node.nodeId)
        assertEquals("a", sectionOf(sections, RankSection.PROBE_CANDIDATE).nodes.single().node.nodeId)
    }

    @Test
    fun `local best is sorted by measured latency ascending`() {
        val sections = NodeRanking.rank(
            listOf(node("slow", "慢"), node("fast", "快"), node("mid", "中")),
            localScores = mapOf(
                "slow" to local(QualityLevel.LOCAL_VERIFIED, 400.0),
                "fast" to local(QualityLevel.LOCAL_VERIFIED, 60.0),
                "mid" to local(QualityLevel.LOCAL_VERIFIED, 150.0)
            )
        )
        val order = sectionOf(sections, RankSection.LOCAL_BEST).nodes.map { it.node.nodeId }
        assertEquals(listOf("fast", "mid", "slow"), order)
    }

    @Test
    fun `probe failure is listed not hidden`() {
        val sections = NodeRanking.rank(listOf(node("a", "A")), probeOk = mapOf("a" to false))
        assertEquals(1, sectionOf(sections, RankSection.PROBE_FAILED).size)
        // 同时不能出现在"未检测"区，避免同一条被两个区重复计数
        assertEquals(0, sectionOf(sections, RankSection.UNTESTED).size)
    }

    @Test
    fun `node with only failed local samples goes to LOCAL_FAILED`() {
        val sections = NodeRanking.rank(
            listOf(node("a", "A")),
            localScores = mapOf("a" to local(QualityLevel.UNTESTED, null, null, 2, 0.0))
        )
        assertEquals(1, sectionOf(sections, RankSection.LOCAL_FAILED).size)
    }

    @Test
    fun `disabled nodes are excluded`() {
        val sections = NodeRanking.rank(listOf(node("a", "A"), node("b", "B", enabled = false)))
        assertEquals(1, sections.sumOf { it.size })
    }

    @Test
    fun `empty input yields empty sections without throwing`() {
        val sections = NodeRanking.rank(emptyList())
        assertEquals(RankSection.entries.size, sections.size)
        assertTrue(sections.all { it.nodes.isEmpty() })
    }
}
