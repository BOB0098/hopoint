package com.mallocgfw.app.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * One core only. Formats and protocols Xray can't run are recognized and
 * reported — never silently dropped, never half-imported.
 */
class UnsupportedProtocolImportTest {
    private val uuid = "0b4f8e8c-4c8a-4c34-9d36-0d2a5c1d7a11"

    private fun import(file: String, content: String) = ImportParser.buildFilePreview(file, content)

    @Test
    fun clashProtocolsXrayLacksAreReportedNotImported() {
        val result = import(
            "c.yaml",
            """
            proxies:
              - {name: tuic, type: tuic, server: a.example.com, port: 443, uuid: $uuid, password: pw}
              - {name: ssr, type: ssr, server: b.example.com, port: 8388, cipher: aes-256-cfb, password: pw, obfs: plain, protocol: origin}
              - {name: snell, type: snell, server: c.example.com, port: 443, psk: pw, version: 3}
              - {name: vmess, type: vmess, server: d.example.com, port: 443, uuid: $uuid, cipher: auto}
            """.trimIndent(),
        )
        assertEquals(listOf("vmess"), result.nodes.map { it.name })
        assertTrue(result.summary, "协议暂不支持" in result.summary)
        // Every skipped protocol is named, so the user knows what was left out.
        assertTrue(result.summary, "tuic" in result.summary.lowercase())
    }

    @Test
    fun unknownTypesAreReportedNotSilentlyDropped() {
        val result = import(
            "c.yaml",
            """
            proxies:
              - {name: odd, type: quantumult-x-thing, server: a.example.com, port: 443}
              - {name: ok, type: ss, server: b.example.com, port: 8388, cipher: aes-256-gcm, password: pw}
            """.trimIndent(),
        )
        assertEquals(listOf("ok"), result.nodes.map { it.name })
        assertTrue(result.summary, "协议暂不支持" in result.summary)
    }

    @Test
    fun importWithOnlyUnsupportedNodesSaysWhy() {
        val error = runCatching {
            ImportParser.buildFilePreview(
                "c.yaml",
                """
                proxies:
                  - {name: tuic, type: tuic, server: a.example.com, port: 443, uuid: $uuid, password: pw}
                """.trimIndent(),
            )
        }.exceptionOrNull()
        assertTrue(error?.message.orEmpty(), "协议暂不支持" in error?.message.orEmpty())
    }

    @Test
    fun shareLinksForMihomoOnlyProtocolsAreSkipped() {
        val result = import(
            "links.txt",
            listOf(
                "tuic://$uuid:pw@a.example.com:443?sni=a.example.com&congestion_control=bbr#tuic",
                "anytls://pw@a.example.com:443?sni=a.example.com#anytls",
                "hysteria://a.example.com:443?auth=pw&peer=a.example.com&upmbps=10&downmbps=50#hy1",
                "vmess://eyJ2IjoiMiIsInBzIjoidm0iLCJhZGQiOiJhLmV4YW1wbGUuY29tIiwicG9ydCI6IjQ0MyIsImlkIjoiMGI0ZjhlOGMtNGM4YS00YzM0LTlkMzYtMGQyYTVjMWQ3YTExIiwiYWlkIjoiMCIsIm5ldCI6IndzIiwidHlwZSI6Im5vbmUiLCJob3N0IjoiIiwicGF0aCI6Ii8iLCJ0bHMiOiIifQ==",
            ).joinToString("\n"),
        )
        // Hysteria2 (not v1), WireGuard and AEAD Shadowsocks do have Xray outbounds;
        // TUIC does not and is skipped outright. AnyTLS / Hysteria v1 do not
        // either, but since F6 they are kept and marked hiddenUnsupported with
        // the reason, like legacy nodes — only "vm" is a usable node here.
        assertEquals(listOf("vm"), result.nodes.filterNot { it.hiddenUnsupported }.map { it.name })
        val kept = result.nodes.filter { it.hiddenUnsupported }
        assertEquals(setOf("anytls", "hy1"), kept.map { it.name }.toSet())
        kept.forEach { assertFalse(ManualNodeFactory.isRunnable(it)) }
        assertTrue(result.summary, "协议暂不支持" in result.summary)
    }

    @Test
    fun shadowsocksPluginLinksAreSkipped() {
        val result = runCatching {
            import(
                "links.txt",
                "ss://YWVzLTI1Ni1nY206cHc@a.example.com:8388?plugin=obfs-local%3Bobfs%3Dhttp%3Bobfs-host%3Dbing.com#ss-obfs",
            )
        }.exceptionOrNull()
        assertTrue(result?.message.orEmpty(), "协议暂不支持" in result?.message.orEmpty())
    }

    @Test
    fun plainClashTransportsStillImport() {
        val result = import(
            "c.yaml",
            """
            proxies:
              - {name: vless-ws, type: vless, server: a.example.com, port: 443, uuid: $uuid, network: ws, ws-opts: {path: /ray}, tls: true, servername: a.example.com}
              - {name: trojan, type: trojan, server: b.example.com, port: 443, password: pw, sni: b.example.com}
              - {name: ss2022, type: ss, server: c.example.com, port: 8388, cipher: 2022-blake3-aes-128-gcm, password: AAECAwQFBgcICQoLDA0ODw==}
            """.trimIndent(),
        )
        assertEquals(setOf("vless-ws", "trojan", "ss2022"), result.nodes.map { it.name }.toSet())
        result.nodes.forEach { assertTrue(it.mihomoProxyJson.isEmpty()) }
        result.nodes.forEach { assertNull(NodeCompatibility.coreIncompatibility(it)) }
    }

    @Test
    fun surgeLoonAndQuantumultXConfigs() {
        val surge = import(
            "l.conf",
            """
            [Proxy]
            A = vmess, a.example.com, 443, username=$uuid, tls=true, ws=true, ws-path=/x, sni=a.example.com
            B = ss, b.example.com, 8388, encrypt-method=aes-256-gcm, password=pw
            C = snell, c.example.com, 443, psk=pw, version=3
            """.trimIndent(),
        )
        assertEquals(setOf("A", "B"), surge.nodes.map { it.name }.toSet())
        assertTrue(surge.summary, "协议暂不支持" in surge.summary)
    }

    @Test
    fun xrayJsonConfigsKeepXrayUnlessRefused() {
        val result = import(
            "x.json",
            """
            {"outbounds":[
              {"tag":"ok","protocol":"vless","settings":{"vnext":[{"address":"a.example.com","port":443,"users":[{"id":"$uuid","encryption":"none"}]}]},"streamSettings":{"network":"tcp","security":"tls","tlsSettings":{"serverName":"a.example.com"}}},
              {"tag":"h2","protocol":"vless","settings":{"vnext":[{"address":"b.example.com","port":443,"users":[{"id":"$uuid","encryption":"none"}]}]},"streamSettings":{"network":"h2","security":"tls"}}
            ]}""".trimIndent(),
        )
        assertEquals(listOf("ok"), result.nodes.map { it.name })
        assertTrue(result.summary, "HTTP/2" in result.summary || "协议暂不支持" in result.summary)
    }

    @Test
    fun inlineProxyProvidersAreImported() {
        val result = import(
            "c.yaml",
            """
            proxies:
              - {name: main, type: ss, server: a.example.com, port: 8388, cipher: aes-256-gcm, password: pw}
            proxy-providers:
              p:
                type: inline
                payload:
                  - {name: from-provider, type: trojan, server: b.example.com, port: 443, password: pw, sni: b.example.com}
            """.trimIndent(),
        )
        assertEquals(setOf("main", "from-provider"), result.nodes.map { it.name }.toSet())
    }

    @Test
    fun providerFiltersAreHonoured() {
        val result = import(
            "c.yaml",
            """
            proxies:
              - {name: keep-hk, type: ss, server: a.example.com, port: 8388, cipher: aes-256-gcm, password: pw}
            proxy-providers:
              p:
                type: inline
                filter: "HK"
                payload:
                  - {name: HK-node, type: ss, server: b.example.com, port: 8388, cipher: aes-256-gcm, password: pw}
                  - {name: JP-node, type: ss, server: c.example.com, port: 8388, cipher: aes-256-gcm, password: pw}
            """.trimIndent(),
        )
        assertTrue("HK-node" in result.nodes.map { it.name })
        assertFalse("JP-node" in result.nodes.map { it.name })
    }

    @Test
    fun mkcpLinksBecomeXrayKcpSettings() {
        val result = import(
            "links.txt",
            "vmess://eyJ2IjoiMiIsInBzIjoia2NwIiwiYWRkIjoiYS5leGFtcGxlLmNvbSIsInBvcnQiOiI0NDMiLCJpZCI6IjBiNGY4ZThjLTRjOGEtNGMzNC05ZDM2LTBkMmE1YzFkN2ExMSIsImFpZCI6IjAiLCJuZXQiOiJrY3AiLCJ0eXBlIjoibm9uZSIsImhvc3QiOiIiLCJwYXRoIjoiLyIsInRscyI6IiJ9",
        )
        val node = result.nodes.single()
        val outbound = ManualNodeFactory.inspectOutbound(node)!!
        assertEquals("kcp", outbound.getJSONObject("streamSettings").getString("network"))
    }

    @Test
    fun legacyNodeFromAnOlderBuildIsKeptAndExplained() {
        // A node saved while a second core was bundled: listed, explained, never dropped.
        val legacy = ServerNode(
            id = "legacy", groupId = "g", name = "old ssr", code = "", subscription = "backup",
            region = "", latencyMs = 0, protocol = "SHADOWSOCKSR", security = "SSR", transport = "tcp",
            description = "", address = "a.example.com", port = "8388", flow = "", stable = false,
            favorite = false, rawUri = "",
            mihomoProxyJson = """{"name":"old ssr","type":"ssr","server":"a.example.com","port":8388,"cipher":"aes-256-cfb","password":"pw","obfs":"plain","protocol":"origin"}""",
        )
        val reason = NodeCompatibility.coreIncompatibility(legacy)
        assertEquals("暂不支持 SHADOWSOCKSR 协议", reason)
        assertFalse(ManualNodeFactory.isRunnable(legacy))
    }

    @Test
    fun aRefusedTransportIsReportedByTheCompatibilityCheck() {
        val node = ManualNodeFactory.buildNodeFromShareLink(
            "vmess://eyJ2IjoiMiIsInBzIjoiaDIiLCJhZGQiOiJhLmV4YW1wbGUuY29tIiwicG9ydCI6IjQ0MyIsImlkIjoiMGI0ZjhlOGMtNGM4YS00YzM0LTlkMzYtMGQyYTVjMWQ3YTExIiwiYWlkIjoiMCIsIm5ldCI6ImgyIiwidHlwZSI6Im5vbmUiLCJob3N0IjoiIiwicGF0aCI6Ii8iLCJ0bHMiOiJ0bHMifQ==",
        )
        val reason = NodeCompatibility.coreIncompatibility(node)
        assertTrue(reason.orEmpty(), "HTTP/2" in reason.orEmpty())
    }
}
