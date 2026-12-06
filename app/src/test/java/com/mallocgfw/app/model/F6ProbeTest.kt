package com.mallocgfw.app.model

import org.junit.Assert.fail
import org.junit.Test

/** TEMPORARY F6 probe: prints the current verdict for each real shape, then fails with the dump. */
class F6ProbeTest {
    private fun node(
        protocol: String,
        rawUri: String = "",
        outboundJson: String = "",
        mihomoProxyJson: String = "",
    ) = ServerNode(
        id = "probe", groupId = "g", name = "probe-$protocol", code = "", subscription = "s",
        region = "", latencyMs = 0, protocol = protocol, security = "TLS", transport = "tcp",
        description = "", address = "203.0.113.10", port = "443", flow = "", stable = false,
        favorite = false, rawUri = rawUri, outboundJson = outboundJson, mihomoProxyJson = mihomoProxyJson,
    )

    @Test
    fun probe() {
        val out = StringBuilder()
        fun line(label: String, value: Any?) {
            out.append(label).append(" => ").append(value).append('\n')
        }
        // 1. Real-shape link imports (desensitized hosts/credentials, params verbatim).
        val anytlsLink = "anytls://test-password@anytls.example.com:443?security=tls&sni=px.ads.linkedin.com&fp=chrome&insecure=1&type=tcp#TW-anytls"
        val hy1Link = "hysteria://test-auth@203.0.113.10:20022?upmbps=20&downmbps=20&security=tls&sni=bing.com&insecure=1&alpn=h3#US-hy1"
        val hy2Insecure = "hysteria2://test-password@203.0.113.11:443?insecure=1&sni=w2y31bt.example.net#hy2-insecure"
        val hy2Obfs = "hysteria2://test-password@203.0.113.12:32443?sni=tw.example.net&obfs=salamander&obfs-password=test-obfs#hy2-obfs"
        val hy2Pin = "hysteria2://test-password@203.0.113.13:443?insecure=1&sni=www.bing.com&pinSHA256=89:61:86:FE:B2:0C:B7:40:31:87:A4:5F:F3:BD:5D:DC:8B:FB:DD:41:9D:77:9D:55:D7:86:18:9D:36:73:1A:69#hy2-pin"
        for ((label, link) in listOf(
            "anytls-link" to anytlsLink, "hy1-link" to hy1Link,
            "hy2-insecure" to hy2Insecure, "hy2-obfs" to hy2Obfs, "hy2-pin" to hy2Pin,
        )) {
            val preview = runCatching { ImportParser.buildFilePreview("links.txt", link) }.getOrElse {
                line(label, "IMPORT-ERROR: ${it.message}")
                continue
            }
            line("$label nodes", preview.nodes.map { "${it.name}|proto=${it.protocol}|hidden=${it.hiddenUnsupported}|reason=${NodeCompatibility.coreIncompatibility(it)}" })
            line("$label summary", preview.summary)
        }
        // 2. Stored shapes.
        line("stored anytls outboundJson", NodeCompatibility.coreIncompatibility(node("ANYTLS", outboundJson = """{"protocol":"anytls","settings":{"address":"203.0.113.10","port":443,"password":"pw"},"streamSettings":{"network":"tcp","security":"tls"}}""")))
        line("stored anytls rawUri-only", NodeCompatibility.coreIncompatibility(node("ANYTLS", rawUri = anytlsLink)))
        line("stored anytls protocol-only", NodeCompatibility.coreIncompatibility(node("ANYTLS")))
        val hyV1Outbound = """{"protocol":"hysteria","settings":{"version":1,"address":"203.0.113.10","port":20022},"streamSettings":{"network":"hysteria","security":"tls","tlsSettings":{"serverName":"bing.com"},"hysteriaSettings":{"version":1,"auth":"pw"}}}"""
        line("stored hysteria v1 outbound", NodeCompatibility.coreIncompatibility(node("HYSTERIA", outboundJson = hyV1Outbound)))
        val hyNoVersionOutbound = """{"protocol":"hysteria","settings":{"address":"203.0.113.10","port":20022},"streamSettings":{"network":"hysteria","security":"tls","tlsSettings":{"serverName":"bing.com"},"hysteriaSettings":{"auth":"pw"}}}"""
        line("stored hysteria no-version outbound", NodeCompatibility.coreIncompatibility(node("HYSTERIA", outboundJson = hyNoVersionOutbound)))
        line("stored hy1 rawUri-only", NodeCompatibility.coreIncompatibility(node("HYSTERIA", rawUri = hy1Link)))
        line("legacy mihomo anytls", NodeCompatibility.coreIncompatibility(node("ANYTLS", mihomoProxyJson = """{"name":"a","type":"anytls","server":"203.0.113.10","port":443,"password":"pw"}""")))
        line("legacy mihomo hysteria", NodeCompatibility.coreIncompatibility(node("HYSTERIA", mihomoProxyJson = """{"name":"h","type":"hysteria","server":"203.0.113.10","port":20022,"auth-str":"pw"}""")))
        // 3. Xray-JSON import of a hysteria v1 outbound and an anytls outbound.
        val xrayJson = """{"outbounds":[{"tag":"hy1","protocol":"hysteria","settings":{"version":1,"address":"203.0.113.10","port":20022},"streamSettings":{"network":"hysteria","security":"tls","tlsSettings":{"serverName":"bing.com"},"hysteriaSettings":{"version":1,"auth":"pw"}}},{"tag":"at","protocol":"anytls","settings":{"address":"203.0.113.10","port":443}}]}"""
        val xrayPreview = runCatching { ImportParser.buildFilePreview("x.json", xrayJson) }.getOrElse {
            line("xray-json", "IMPORT-ERROR: ${it.message}")
            null
        }
        xrayPreview?.let {
            line("xray-json nodes", it.nodes.map { n -> "${n.name}|proto=${n.protocol}|hidden=${n.hiddenUnsupported}|reason=${NodeCompatibility.coreIncompatibility(n)}|outbound=${n.outboundJson.take(200)}" })
            line("xray-json summary", it.summary)
        }
        fail(out.toString())
    }
}
