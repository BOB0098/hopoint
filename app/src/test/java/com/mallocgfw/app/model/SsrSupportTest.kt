package com.mallocgfw.app.model

import java.util.Base64
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SSR has no Xray outbound, so an SSR node is recognized and reported, never
 * imported as something it isn't. The one exception is an `ssr://` link that
 * carries a Shadowsocks AEAD/2022 cipher with no protocol or obfs layer: that
 * is a plain Shadowsocks node and runs natively.
 */
class SsrSupportTest {
    @Test
    fun plainSsrShareLinkIsRefusedWithTheReason() {
        val link = ssrLink(
            server = "ssr.example.com",
            port = 443,
            protocol = "auth_sha1_v4",
            method = "aes-256-cfb",
            obfs = "tls1.2_ticket_auth",
            password = "secret",
            remarks = "SSR Hong Kong",
            obfsParam = "cdn.example.com",
            protocolParam = "32:password",
        )

        val error = runCatching { ManualNodeFactory.buildNodeFromShareLink(link) }.exceptionOrNull()
        assertTrue(error?.message.orEmpty(), "SSR" in error?.message.orEmpty())
        // The link is still understood, so the node can be named and explained.
        assertEquals("SSR Hong Kong", SsrLinkCodec.parse(link).name)
    }

    @Test
    fun clashSsrProxyIsSkippedWithTheReason() {
        val error = runCatching {
            ImportParser.buildFilePreview(
                fileName = "ssr.yaml",
                content = """
                    proxies:
                      - name: "SSR Japan"
                        type: ssr
                        server: ssr.example.com
                        port: 8443
                        cipher: chacha20-ietf
                        password: "secret"
                        obfs: tls1.2_ticket_auth
                        protocol: auth_sha1_v4
                        obfs-param: cdn.example.com
                        protocol-param: "32:password"
                        udp: true
                """.trimIndent(),
            )
        }.exceptionOrNull()
        assertTrue(error?.message.orEmpty(), "协议暂不支持" in error?.message.orEmpty())
        assertTrue(error?.message.orEmpty(), "ssr" in error?.message.orEmpty())
    }

    @Test
    fun ssrWrappedShadowsocks2022LinkUsesNativeShadowsocksOutbound() {
        val link = SSR_2022_LINK

        val node = ManualNodeFactory.buildNodeFromShareLink(link)
        val outbound = JSONObject(node.outboundJson)
        val settings = outbound.getJSONObject("settings")

        assertEquals("SHADOWSOCKS", node.protocol)
        assertEquals("shadowsocks", outbound.getString("protocol"))
        assertEquals("npieplstd.techfeng.net", settings.getString("address"))
        assertEquals(11142, settings.getInt("port"))
        assertEquals("2022-blake3-aes-128-gcm", settings.getString("method"))
        assertEquals("VNcTypoJN++LIT6fivUUYA==:Um9xakCSD3ii8q14YeXeqQ==", settings.getString("password"))
        assertNull(NodeCompatibility.coreIncompatibility(node))
    }

    @Test
    fun staleSsrNodeRebuildsItsNativeOutboundFromTheRawLink() {
        // Saved by an older build as SSR, but its link is a Shadowsocks 2022 one:
        // the node must run, not be listed as unsupported.
        val staleNode = ServerNode(
            id = "stale", groupId = "local", name = "Old SSR", code = "", subscription = "Local",
            region = "", latencyMs = 0, protocol = "SHADOWSOCKSR", security = "SSR", transport = "tcp",
            description = "", address = "ssr.example.com", port = "443", flow = "", stable = false,
            favorite = false, rawUri = SSR_2022_LINK,
        )

        val outbound = ManualNodeFactory.buildOutboundConfig(staleNode)

        assertEquals("shadowsocks", outbound?.getString("protocol"))
        assertEquals("2022-blake3-aes-128-gcm", outbound?.getJSONObject("settings")?.getString("method"))
        assertNull(NodeCompatibility.coreIncompatibility(staleNode))
        assertTrue(ManualNodeFactory.isRunnable(staleNode))
    }

    @Test
    fun aPureSsrNodeIsNotRunnable() {
        val node = ServerNode(
            id = "ssr", groupId = "local", name = "SSR", code = "", subscription = "Local", region = "",
            latencyMs = 0, protocol = "SHADOWSOCKSR", security = "SSR", transport = "tcp", description = "",
            address = "ssr.example.com", port = "443", flow = "", stable = false, favorite = false,
            rawUri = ssrLink("ssr.example.com", 443, "auth_sha1_v4", "aes-256-cfb", "tls1.2_ticket_auth", "secret", "x", "", ""),
        )
        assertFalse(ManualNodeFactory.isRunnable(node))
        assertEquals("暂不支持 SSR 协议", NodeCompatibility.coreIncompatibility(node))
        assertNull(ManualNodeFactory.buildOutboundConfig(node))
    }

    private fun ssrLink(
        server: String,
        port: Int,
        protocol: String,
        method: String,
        obfs: String,
        password: String,
        remarks: String,
        obfsParam: String,
        protocolParam: String,
    ): String {
        val payload = "$server:$port:$protocol:$method:$obfs:${base64Url(password)}/" +
            "?obfsparam=${base64Url(obfsParam)}" +
            "&protoparam=${base64Url(protocolParam)}" +
            "&remarks=${base64Url(remarks)}"
        return "ssr://${base64Url(payload)}"
    }

    private fun base64Url(value: String): String {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray())
    }

    private companion object {
        const val SSR_2022_LINK = "ssr://bnBpZXBsc3RkLnRlY2hmZW5nLm5ldDoxMTE0Mjpub25lOjIwMjItYmxha2UzLWFlcy0xMjgtZ2NtOm5vbmU6Vms1alZIbHdiMHBPS3l0TVNWUTJabWwyVlZWWlFUMDlPbFZ0T1hoaGEwTlRSRE5wYVRoeE1UUlpaVmhsY1ZFOVBRLz9yZW1hcmtzPVZqSWdmQ0Rudm83bG03MGdXMGxGVUV3eExqVllYUSZwcm90b3BhcmFtPSZvYmZzcGFyYW09"
    }
}
