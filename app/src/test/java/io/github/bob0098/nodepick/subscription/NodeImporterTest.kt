package io.github.bob0098.nodepick.subscription

import io.github.bob0098.nodepick.core.CanonicalNodeParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NodeImporterTest {

    private val vmessUri =
        "vmess://eyJhZGQiOiJhLmNvbSIsInBvcnQiOiI0NDMiLCJpZCI6InV1aWQtMSIsImFpZCI6IjAifQ"
    private val vlessUri =
        "vless://aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee@1.2.3.4:8443?security=tls&sni=a.com&type=ws&path=%2Fp#日本节点"
    private val hysteriaUri = "hysteria2://pass@5.5.5.5:443?sni=a.com#HY"

    private fun importer(payloads: Map<String, String?>) = NodeImporter(
        fetch = { url -> payloads[url] },
        anonymousIdOf = { id -> "anon-" + id.take(6) },
        clock = { 1_700_000_000_000L }
    )

    private fun source(id: String) = SubscriptionSource(
        id = id,
        name = id,
        url = "https://example.com/$id",
        format = SubscriptionSource.Format.PLAIN
    )

    @Test
    fun `imports parsed nodes and preserves raw uri`() = runBlocking {
        val report = importer(
            mapOf("https://example.com/s1" to "$vlessUri\n$hysteriaUri")
        ).import(listOf(source("s1")))

        // hysteria2 不在支持范围 → 计入 rejected，不生成节点
        assertEquals(1, report.nodes.size)
        assertEquals(1, report.rejectedLines)

        val node = report.nodes.single()
        assertEquals(vlessUri, node.rawUri)
        assertEquals("vless", node.protocol)
        assertEquals("1.2.3.4", node.address)
        assertEquals(8443, node.port)
        assertEquals("s1", node.groupId)
        assertEquals("BUILTIN", node.source)
        assertEquals("日本", node.region)
        // nodeId 就是池子口径的指纹（32 位十六进制）
        assertEquals(32, node.nodeId.length)
        assertEquals(CanonicalNodeParser.parse(vlessUri)!!.fingerprint, node.nodeId)
    }

    @Test
    fun `same node from two sources is kept once and counted as duplicate`() = runBlocking {
        val report = importer(
            mapOf(
                "https://example.com/s1" to vmessUri,
                "https://example.com/s2" to vmessUri
            )
        ).import(listOf(source("s1"), source("s2")))

        assertEquals(1, report.nodes.size)
        assertEquals(1, report.duplicateNodes)
        // 保留的是先出现的那条，groupId 不应被后来的源覆盖
        assertEquals("s1", report.nodes.single().groupId)
    }

    @Test
    fun `failed source is reported instead of aborting the whole sync`() = runBlocking {
        val report = importer(
            mapOf("https://example.com/s1" to vmessUri, "https://example.com/s2" to null)
        ).import(listOf(source("s1"), source("s2")))

        assertEquals(2, report.sources.size)
        assertEquals(1, report.fetchedSources)
        assertEquals(1, report.nodes.size)
        val failed = report.sources.single { !it.fetched }
        assertTrue(failed.error != null)
    }

    @Test
    fun `anonymous id is derived per install and differs from node id`() {
        val importer = importer(mapOf("https://example.com/s1" to vmessUri))
        val report = runBlocking { importer.import(listOf(source("s1"))) }
        val node = report.nodes.single()
        // 对外 ID 绝不能等于指纹：指纹在节点池是公开的，等于把反馈和凭据绑定
        assertNotEquals(node.nodeId, node.anonymousId)
    }

    @Test
    fun `empty source produces zero nodes without inventing any`() = runBlocking {
        val report = importer(mapOf("https://example.com/s1" to "")).import(listOf(source("s1")))
        assertEquals(0, report.nodes.size)
        assertEquals(0, report.rejectedLines)
        assertTrue(report.sources.single().fetched)
    }
}
