package com.mallocgfw.app.model

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.Base64
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Subscription fetching and the Clash / Surge / Xray features beyond plain node lists. */
class SubscriptionCompatibilityTest {
    private val uuid = "0b4f8e8c-4c8a-4c34-9d36-0d2a5c1d7a11"
    private val trojanA = "trojan://pw@a.example.com:443?security=tls&sni=a.example.com#A"
    private val clashTwo = """
        proxies:
          - {name: A, type: trojan, server: a.example.com, port: 443, password: pw}
          - {name: B, type: trojan, server: b.example.com, port: 443, password: pw}
    """.trimIndent()

    /** Serves [default] to ordinary clients and [clash] to Clash Meta clients. */
    private fun <T> panel(default: Pair<Int, String>, clash: Pair<Int, String>, block: (String) -> T): T {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/sub") { exchange ->
            val ua = exchange.requestHeaders.getFirst("User-Agent").orEmpty()
            val (code, body) = if ("clash.meta" in ua) clash else default
            val bytes = body.toByteArray()
            exchange.sendResponseHeaders(code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        return try {
            block("http://127.0.0.1:${server.address.port}/sub")
        } finally {
            server.stop(0)
        }
    }

    private fun base64(text: String) = Base64.getEncoder().encodeToString(text.toByteArray())

    @Test
    fun errorForUnknownClientsFallsBackToClashMeta() {
        val preview = panel(403 to "forbidden", 200 to clashTwo) { url -> runBlocking { ImportParser.buildPreview(url) } }
        assertEquals(listOf("A", "B"), preview.nodes.map { it.name })
    }

    @Test
    fun fullerClashMetaListWinsOverReducedBase64() {
        val preview = panel(200 to base64(trojanA), 200 to clashTwo) { url -> runBlocking { ImportParser.buildPreview(url) } }
        assertEquals(2, preview.nodes.size)
    }

    @Test
    fun plainListIsKeptWhenClashMetaGivesNothingBetter() {
        val preview = panel(200 to base64(trojanA), 403 to "no") { url -> runBlocking { ImportParser.buildPreview(url) } }
        assertEquals(listOf("A"), preview.nodes.map { it.name })
    }

    @Test
    fun webPageEverywhereGivesAClearError() {
        val page = "<!doctype html><html><title>Subscription</title></html>"
        val error = panel(200 to page, 200 to page) { url -> runCatching { runBlocking { ImportParser.buildPreview(url) } }.exceptionOrNull() }
        assertTrue(error?.message, "网页" in error?.message.orEmpty())
    }

    @Test
    fun aListOfOnlyNoticesFailsInsteadOfReplacingTheNodes() {
        // Cut off: the provider answers with notices on real-looking addresses…
        val notices = """
            proxies:
              - {name: "订阅已失效，请重新获取", type: trojan, server: a.example.com, port: 443, password: pw}
              - {name: "Subscription expired", type: trojan, server: b.example.com, port: 443, password: pw}
        """.trimIndent()
        val error = panel(200 to notices, 200 to notices) { url -> runCatching { runBlocking { ImportParser.buildPreview(url) } }.exceptionOrNull() }
        // The message (in the app's language) quotes the notice.
        assertTrue(error?.message, "“订阅已失效，请重新获取”" in error?.message.orEmpty())
        // …or on addresses nothing can be reached at.
        val unroutable = """
            proxies:
              - {name: HK, type: trojan, server: 0.0.0.0, port: 443, password: pw}
              - {name: JP, type: trojan, server: localhost, port: 443, password: pw}
        """.trimIndent()
        val second = panel(200 to unroutable, 200 to unroutable) { url -> runCatching { runBlocking { ImportParser.buildPreview(url) } }.exceptionOrNull() }
        assertTrue(second?.message, "“HK”" in second?.message.orEmpty())
    }

    @Test
    fun noticesNextToRealNodesAreDroppedAndTheRealNodesKept() {
        val mixed = """
            proxies:
              - {name: "套餐到期：2027-01-01", type: trojan, server: 127.0.0.2, port: 443, password: pw}
              - {name: Placeholder, type: trojan, server: "::1", port: 443, password: pw}
              - {name: A, type: trojan, server: a.example.com, port: 443, password: pw}
              - {name: "B 失效备用", type: trojan, server: b.example.com, port: 443, password: pw}
        """.trimIndent()
        val preview = panel(200 to mixed, 200 to mixed) { url -> runBlocking { ImportParser.buildPreview(url) } }
        // A notice-like name next to a real node is still a node.
        assertEquals(listOf("A", "B 失效备用"), preview.nodes.map { it.name })
    }

    @Test
    fun hysteria2PortHoppingIsRefusedNotSilentlyFlattened() {
        // Port hopping needs a core that picks a port per connection; Xray can't.
        // Importing it as a single port would connect to the wrong endpoint.
        val error = runCatching {
            ImportParser.buildFilePreview(
                "c.yaml",
                "proxies:\n  - {name: c, type: hysteria2, server: a.example.com, port: 443, ports: 20000-30000, password: pw}",
            )
        }.exceptionOrNull()
        assertTrue(error?.message.orEmpty(), "端口跳跃" in error?.message.orEmpty())
    }

    @Test
    fun providerOverrideRenamesNodes() {
        // Renaming is node-level and still applies; the Clash-only override
        // fields (skip-cert-verify …) have no Xray equivalent and are dropped.
        val node = ImportParser.buildFilePreview(
            "c.yaml",
            """
            proxy-providers:
              p:
                type: inline
                override:
                  additional-prefix: "[P] "
                  skip-cert-verify: true
                  proxy-name:
                    - {pattern: "HK", target: "Hong Kong"}
                payload:
                  - {name: HK 01, type: ss, server: a.example.com, port: 8388, cipher: aes-256-gcm, password: pw}
            """.trimIndent(),
        ).nodes.single()
        assertEquals("[P] Hong Kong 01", node.name)
        assertNull(NodeCompatibility.coreIncompatibility(node))
    }

    @Test
    fun clashDialerProxyIsReportedAndTheNodeStillImports() {
        // A Clash dialer-proxy front lives inside the file, not in the node list,
        // so it can't become an Xray pre-proxy. The node imports and the summary says so.
        val preview = ImportParser.buildFilePreview(
            "c.yaml",
            """
            proxies:
              - {name: exit, type: trojan, server: exit.example.com, port: 443, password: pw, dialer-proxy: Relay}
              - {name: front, type: ss, server: front.example.com, port: 8388, cipher: aes-256-gcm, password: pw}
            proxy-groups:
              - {name: Relay, type: select, proxies: [front]}
            """.trimIndent(),
        )
        assertTrue("exit" in preview.nodes.map { it.name })
        assertTrue(preview.summary, "已忽略" in preview.summary)
        assertTrue(preview.summary, "dialer-proxy" in preview.summary)
    }

    @Test
    fun xrayDialerProxyBecomesPreProxy() {
        val nodes = ImportParser.buildFilePreview(
            "x.json",
            """{"remarks":"chain","outbounds":[
              {"tag":"exit","protocol":"vless","settings":{"vnext":[{"address":"exit.example.com","port":443,"users":[{"id":"$uuid","encryption":"none"}]}]},
               "streamSettings":{"security":"tls","tlsSettings":{"serverName":"exit.example.com"},"sockopt":{"dialerProxy":"relay"}}},
              {"tag":"relay","protocol":"trojan","settings":{"servers":[{"address":"relay.example.com","port":443,"password":"pw"}]},"streamSettings":{"security":"tls"}}]}""",
        ).nodes.associateBy { it.name }
        assertEquals(nodes.getValue("relay").id, nodes.getValue("exit").preProxyNodeId)
    }

    @Test
    fun surgeWireGuardSectionAndShadowTls() {
        val preview = ImportParser.buildFilePreview(
            "s.conf",
            """
            [Proxy]
            WG = wireguard, section-name = Home
            SS = ss, a.example.com, 443, encrypt-method=2022-blake3-aes-128-gcm, password=pw, shadow-tls-password=st, shadow-tls-sni=www.apple.com, shadow-tls-version=3
            SN = snell, b.example.com, 443, psk=pw, version=4, shadow-tls-password=st, shadow-tls-sni=www.apple.com
            [WireGuard Home]
            private-key = OPz6V1bHKn76OwInVErwGmrq02dNVXMdoqiGI+xMznE=
            self-ip = 10.0.0.2
            mtu = 1280
            peer = (public-key = dISu35KfHMytnTSzpdc9Wm86l+oJQS+zh6QsiAJ8hHc=, allowed-ips = "0.0.0.0/0, ::/0", endpoint = wg.example.com:51820, client-id = 1/2/3)
            """.trimIndent(),
        )
        val nodes = preview.nodes.associateBy { it.name }
        val wg = ManualNodeFactory.buildOutboundConfig(nodes.getValue("WG"))!!.getJSONObject("settings")
        assertEquals("wg.example.com:51820", wg.getJSONArray("peers").getJSONObject(0).getString("endpoint"))
        // shadow-tls wrapping and Snell have no Xray equivalent: named in the summary.
        assertTrue(preview.summary, "协议暂不支持" in preview.summary)
    }

    @Test
    fun localFileProvidersAreReported() {
        val preview = ImportParser.buildFilePreview(
            "c.yaml",
            """
            proxies:
              - {name: A, type: trojan, server: a.example.com, port: 443, password: pw}
            proxy-providers:
              local1:
                type: file
                path: ./providers/local1.yaml
            """.trimIndent(),
        )
        assertEquals(1, preview.nodes.size)
        assertTrue(preview.summary, "local1" in preview.summary)
    }

    @Test
    fun plainHttpSubscriptionIsImportedWithAWarning() {
        val preview = panel(200 to clashTwo, 200 to clashTwo) { url -> runBlocking { ImportParser.buildPreview(url) } }
        assertEquals(2, preview.nodes.size)
        assertTrue(preview.summary, preview.summary.endsWith(ImportParser.PLAIN_HTTP_NOTE))
    }
}
