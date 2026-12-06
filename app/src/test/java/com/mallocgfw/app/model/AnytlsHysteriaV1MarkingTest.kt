package com.mallocgfw.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * F6: AnyTLS and Hysteria v1 have no Xray outbound (the core refuses them at
 * load time: "unknown config id: anytls", "version!= 2"). They must be kept
 * and marked hiddenUnsupported with that reason — at import, and for nodes
 * already stored in any shape — never presented as ordinary connectable
 * nodes that fail like broken ones. Fixtures keep the real ermao link
 * shapes (protocol and parameter structure verbatim; hosts and credentials
 * replaced).
 */
class AnytlsHysteriaV1MarkingTest {
    private val anytlsLink =
        "anytls://test-password@anytls.example.com:443?security=tls&sni=px.ads.linkedin.com&fp=chrome&insecure=1&type=tcp#TW-anytls"
    private val anytlsLinkAlt =
        "anytls://test-password@anytls2.example.com:443/?insecure=1&sni=docs.microsoft.com&fp=chrome#TW-anytls-2"
    private val hysteriaV1Link =
        "hysteria://test-auth@203.0.113.10:20022?upmbps=20&downmbps=20&security=tls&sni=bing.com&insecure=1&alpn=h3#US-hy1"

    private fun stored(
        protocol: String,
        rawUri: String = "",
        outboundJson: String = "",
        mihomoProxyJson: String = "",
    ) = ServerNode(
        id = "stored-$protocol", groupId = "g", name = "stored-$protocol", code = "", subscription = "s",
        region = "", latencyMs = 0, protocol = protocol, security = "TLS", transport = "tcp",
        description = "", address = "203.0.113.10", port = "443", flow = "", stable = false,
        favorite = false, rawUri = rawUri, outboundJson = outboundJson, mihomoProxyJson = mihomoProxyJson,
    )

    @Test
    fun anytlsShareLinkIsKeptAndMarkedWithReason() {
        val result = ImportParser.buildFilePreview("links.txt", anytlsLink + "\n" + anytlsLinkAlt)
        assertEquals(2, result.nodes.size)
        result.nodes.forEach { node ->
            assertTrue(node.name, node.hiddenUnsupported)
            val reason = NodeCompatibility.coreIncompatibility(node)
            assertTrue(reason.orEmpty(), reason.orEmpty().contains("AnyTLS"))
            assertFalse(ManualNodeFactory.isRunnable(node))
        }
        assertEquals(2, result.hiddenUnsupportedNodeCount)
        assertTrue(result.summary, result.summary.contains("AnyTLS"))
    }

    @Test
    fun hysteriaV1ShareLinkIsKeptAndMarkedWithReason() {
        val result = ImportParser.buildFilePreview("links.txt", hysteriaV1Link)
        val node = result.nodes.single()
        assertTrue(node.hiddenUnsupported)
        val reason = NodeCompatibility.coreIncompatibility(node)
        assertTrue(reason.orEmpty(), reason.orEmpty().contains("Hysteria v1"))
        assertFalse(ManualNodeFactory.isRunnable(node))
    }

    @Test
    fun clashYamlAnytlsAndHysteriaV1AreKeptAndMarked() {
        val result = ImportParser.buildFilePreview(
            "c.yaml",
            """
            proxies:
              - {name: at, type: anytls, server: a.example.com, port: 443, password: pw, sni: a.example.com}
              - {name: hy1, type: hysteria, server: b.example.com, port: 20022, auth-str: pw, up: 20, down: 20, sni: bing.com}
              - {name: ok, type: ss, server: c.example.com, port: 8388, cipher: aes-256-gcm, password: pw}
            """.trimIndent(),
        )
        val byName = result.nodes.associateBy { it.name }
        assertEquals(setOf("at", "hy1", "ok"), byName.keys)
        assertTrue(byName.getValue("at").hiddenUnsupported)
        assertTrue(NodeCompatibility.coreIncompatibility(byName.getValue("at")).orEmpty().contains("AnyTLS"))
        assertTrue(byName.getValue("hy1").hiddenUnsupported)
        assertTrue(NodeCompatibility.coreIncompatibility(byName.getValue("hy1")).orEmpty().contains("Hysteria v1"))
        assertFalse(byName.getValue("ok").hiddenUnsupported)
    }

    @Test
    fun hysteria2RealShapesAreNotMisjudged() {
        // Pinned (pinSHA256 in the link): runnable despite insecure=1.
        val pinned = ImportParser.buildFilePreview(
            "links.txt",
            "hysteria2://test-password@203.0.113.13:443?insecure=1&sni=www.bing.com&pinSHA256=89:61:86:FE:B2:0C:B7:40:31:87:A4:5F:F3:BD:5D:DC:8B:FB:DD:41:9D:77:9D:55:D7:86:18:9D:36:73:1A:69#hy2-pin",
        ).nodes.single()
        assertFalse(pinned.hiddenUnsupported)
        assertNull(NodeCompatibility.coreIncompatibility(pinned))
        // Salamander obfs, certificate verified normally: runnable.
        val obfs = ImportParser.buildFilePreview(
            "links.txt",
            "hysteria2://test-password@203.0.113.12:32443?sni=tw.example.net&obfs=salamander&obfs-password=test-obfs#hy2-obfs",
        ).nodes.single()
        assertFalse(obfs.hiddenUnsupported)
        assertNull(NodeCompatibility.coreIncompatibility(obfs))
        // insecure=1 with no pin: the pre-existing verdict (QUIC certificates
        // can't be pinned), unchanged by F6 — and not the v1 reason.
        val insecure = ImportParser.buildFilePreview(
            "links.txt",
            "hysteria2://test-password@203.0.113.11:443?insecure=1&sni=w2y31bt.example.net#hy2-insecure",
        ).nodes.single()
        assertTrue(insecure.hiddenUnsupported)
        val reason = NodeCompatibility.coreIncompatibility(insecure).orEmpty()
        assertTrue(reason, reason.contains("未校验证书"))
        assertFalse(reason, reason.contains("v1"))
    }

    @Test
    fun storedAnytlsOutboundIsMarked() {
        val node = stored(
            "ANYTLS",
            outboundJson = """{"protocol":"anytls","settings":{"address":"203.0.113.10","port":443,"password":"pw"},"streamSettings":{"network":"tcp","security":"tls"}}""",
        )
        assertEquals(NodeCompatibility.ANYTLS_REASON, NodeCompatibility.coreIncompatibility(node))
    }

    @Test
    fun storedHysteriaV1OutboundIsMarkedButV2IsNot() {
        val v1 = stored(
            "HYSTERIA",
            outboundJson = """{"protocol":"hysteria","settings":{"version":1,"address":"203.0.113.10","port":20022},"streamSettings":{"network":"hysteria","security":"tls","tlsSettings":{"serverName":"bing.com"},"hysteriaSettings":{"version":1,"auth":"pw"}}}""",
        )
        assertEquals(NodeCompatibility.HYSTERIA_V1_REASON, NodeCompatibility.coreIncompatibility(v1))
        val v2 = stored(
            "HYSTERIA",
            outboundJson = """{"protocol":"hysteria","settings":{"version":2,"address":"203.0.113.10","port":20022},"streamSettings":{"network":"hysteria","security":"tls","tlsSettings":{"serverName":"bing.com"},"hysteriaSettings":{"version":2,"auth":"pw"}}}""",
        )
        assertNull(NodeCompatibility.coreIncompatibility(v2))
    }

    @Test
    fun protocolIdentityAloneMarksNodesWithoutAnOutbound() {
        assertEquals(
            NodeCompatibility.ANYTLS_REASON,
            NodeCompatibility.coreIncompatibility(stored("ANYTLS")),
        )
        assertEquals(
            NodeCompatibility.ANYTLS_REASON,
            NodeCompatibility.coreIncompatibility(stored("ANYTLS", rawUri = anytlsLink)),
        )
        assertEquals(
            NodeCompatibility.HYSTERIA_V1_REASON,
            NodeCompatibility.coreIncompatibility(stored("HYSTERIA", rawUri = hysteriaV1Link)),
        )
    }

    @Test
    fun xrayJsonHysteriaV1IsNotSilentlyRebuiltAsV2() {
        val uuid = "0b4f8e8c-4c8a-4c34-9d36-0d2a5c1d7a11"
        val result = ImportParser.buildFilePreview(
            "x.json",
            """
            {"outbounds":[
              {"tag":"ok","protocol":"vless","settings":{"vnext":[{"address":"a.example.com","port":443,"users":[{"id":"$uuid","encryption":"none"}]}]},"streamSettings":{"network":"tcp","security":"tls","tlsSettings":{"serverName":"a.example.com"}}},
              {"tag":"hy1","protocol":"hysteria","settings":{"version":1,"address":"203.0.113.10","port":20022},"streamSettings":{"network":"hysteria","security":"tls","tlsSettings":{"serverName":"bing.com"},"hysteriaSettings":{"version":1,"auth":"pw"}}}
            ]}""".trimIndent(),
        )
        assertEquals(listOf("ok"), result.nodes.map { it.name })
        assertTrue(result.summary, "hysteria" in result.summary)
    }

    @Test
    fun loadRecomputeMarksBothKinds() {
        val anytls = stored("ANYTLS", outboundJson = """{"protocol":"anytls","settings":{"address":"203.0.113.10","port":443}}""")
            .copy(id = "load-anytls", groupId = ImportParser.LOCAL_GROUP_ID)
        val hy1 = stored(
            "HYSTERIA",
            outboundJson = """{"protocol":"hysteria","settings":{"version":1,"address":"203.0.113.10","port":20022},"streamSettings":{"network":"hysteria","security":"tls","hysteriaSettings":{"version":1,"auth":"pw"}}}""",
        ).copy(id = "load-hy1", groupId = ImportParser.LOCAL_GROUP_ID)
        val normalized = AppStateStore.normalize(
            PersistedAppState(
                serverGroups = listOf(ServerGroup(ImportParser.LOCAL_GROUP_ID, "Local", ServerGroupType.Local, updatedAt = "刚刚")),
                servers = listOf(anytls, hy1),
                subscriptions = emptyList(),
                ruleSources = emptyList(),
                recentImports = emptyList(),
                protectedApps = emptyList(),
                selectedServerId = anytls.id,
                proxyMode = ProxyMode.Smart,
                settings = AppStateStore.defaultSettings(),
            ),
        )
        val byId = normalized.servers.associateBy { it.id }
        assertTrue(byId.getValue("load-anytls").hiddenUnsupported)
        assertTrue(byId.getValue("load-hy1").hiddenUnsupported)
    }
}
