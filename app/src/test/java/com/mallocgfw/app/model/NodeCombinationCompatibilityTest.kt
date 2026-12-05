package com.mallocgfw.app.model

import java.util.Base64
import org.json.JSONObject
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Phase-2 combination gate: security × network × flow combinations and key
 * formats that Xray 26 refuses, checked against stored outbound JSON fed
 * straight to [NodeCompatibility.reasonFor] (the subscription/stored path),
 * plus the manual-draft gate in [ManualNodeFactory.validateDraft].
 */
class NodeCombinationCompatibilityTest {
    private val uuid = "0b4f8e8c-4c8a-4c34-9d36-0d2a5c1d7a11"
    private val validPbk = "ikI19Th3L8St5Pdf4OX8QMP9V4gEGx_Zgg-Q8LLi6zI"
    private val key16 = "MDEyMzQ1Njc4OWFiY2RlZg==" // base64 of "0123456789abcdef"
    private val key32 = Base64.getEncoder().encodeToString(ByteArray(32) { (it + 1).toByte() })
    private val key5 = "MTIzNDU=" // base64 of "12345"
    private val wgKey = "OPz6V1bHKn76OwInVErwGmrq02dNVXMdoqiGI+xMznE="

    private fun realitySettings(
        pbk: String = validPbk,
        sid: String = "6ba8",
        fingerprint: String = "chrome",
    ): String = """{"serverName":"www.apple.com","publicKey":"$pbk","shortId":"$sid","fingerprint":"$fingerprint"}"""

    private fun vless(
        network: String,
        security: String,
        flow: String = "",
        encryption: String = "none",
        reality: String? = null,
        muxEnabled: Boolean? = null,
    ): JSONObject {
        val realityPart = if (reality != null) ""","realitySettings":$reality""" else ""
        val muxPart = if (muxEnabled != null) ""","mux":{"enabled":$muxEnabled}""" else ""
        return JSONObject(
            """{"protocol":"vless","settings":{"vnext":[{"address":"example.com","port":443,""" +
                """"users":[{"id":"$uuid","encryption":"$encryption","flow":"$flow"}]}]},""" +
                """"streamSettings":{"network":"$network","security":"$security"$realityPart}$muxPart}""",
        )
    }

    private fun reason(outbound: JSONObject): String? = NodeCompatibility.reasonFor(outbound)

    @Test
    fun realityNetworkMatrix() {
        for (network in listOf("tcp", "xhttp", "grpc", "splithttp")) {
            assertNull("REALITY+$network 应放行", reason(vless(network, "reality", reality = realitySettings())))
        }
        for (network in listOf("ws", "httpupgrade", "kcp")) {
            val r = reason(vless(network, "reality", reality = realitySettings()))
            assertNotNull("REALITY+$network 应被拦", r)
            assertTrue(r.orEmpty(), "REALITY" in r.orEmpty())
        }
    }

    @Test
    fun visionMatrix() {
        fun check(flow: String, network: String, security: String, reality: String?, shouldPass: Boolean) {
            val r = reason(vless(network, security, flow = flow, reality = reality))
            if (shouldPass) {
                assertNull("$flow $network+$security 应放行，却被拦：$r", r)
            } else {
                assertNotNull("$flow $network+$security 应被拦", r)
            }
        }
        for (flow in listOf("xtls-rprx-vision", "xtls-rprx-vision-udp443")) {
            check(flow, "tcp", "tls", null, true)
            check(flow, "tcp", "reality", realitySettings(), true)
            check(flow, "tcp", "none", null, false)
            check(flow, "ws", "tls", null, false)
            check(flow, "xhttp", "reality", realitySettings(), false)
            check(flow, "grpc", "reality", realitySettings(), false)
        }
    }

    @Test
    fun legalCombinationsAreNotKilled() {
        assertNull(reason(vless("tcp", "reality", reality = realitySettings())))
        assertNull(reason(vless("xhttp", "reality", reality = realitySettings())))
        assertNull(reason(vless("tcp", "reality", flow = "xtls-rprx-vision", reality = realitySettings())))
        assertNull(reason(vless("ws", "tls")))
        val trojan = JSONObject(
            """{"protocol":"trojan","settings":{"servers":[{"address":"example.com","port":443,"password":"pw"}]},""" +
                """"streamSettings":{"network":"tcp","security":"tls","tlsSettings":{"serverName":"example.com"}}}""",
        )
        assertNull(reason(trojan))
    }

    @Test
    fun realityParameterFormats() {
        // publicKey: not base64url, or decodes to the wrong length.
        assertNotNull(reason(vless("tcp", "reality", reality = realitySettings(pbk = "!!!not-base64!!!"))))
        val pbk16 = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(16))
        assertNotNull(reason(vless("tcp", "reality", reality = realitySettings(pbk = pbk16))))
        // shortId: odd length, non-hex, too long.
        assertNotNull(reason(vless("tcp", "reality", reality = realitySettings(sid = "abc"))))
        assertNotNull(reason(vless("tcp", "reality", reality = realitySettings(sid = "zzzz"))))
        assertNotNull(reason(vless("tcp", "reality", reality = realitySettings(sid = "0123456789abcdef01"))))
        // fingerprint outside the uTLS set.
        assertNotNull(reason(vless("tcp", "reality", reality = realitySettings(fingerprint = "bogusfp"))))
        // A fully valid set passes, including an empty shortId.
        assertNull(reason(vless("tcp", "reality", reality = realitySettings())))
        assertNull(reason(vless("tcp", "reality", reality = realitySettings(sid = ""))))
    }

    @Test
    fun unknownSecurityIsRejected() {
        val r = reason(vless("tcp", "bogus"))
        assertNotNull(r)
        assertTrue(r.orEmpty(), "security" in r.orEmpty())
    }

    @Test
    fun nonVlessRealityIsRejected() {
        val trojan = JSONObject(
            """{"protocol":"trojan","settings":{"servers":[{"address":"example.com","port":443,"password":"pw"}]},""" +
                """"streamSettings":{"network":"tcp","security":"reality","realitySettings":${realitySettings()}}}""",
        )
        val r = reason(trojan)
        assertNotNull(r)
        assertTrue(r.orEmpty(), "REALITY" in r.orEmpty())
    }

    @Test
    fun hysteriaTransportRequiresTls() {
        assertNotNull(reason(vless("hysteria", "none")))
        assertNotNull(reason(vless("masque", "reality", reality = realitySettings())))
    }

    @Test
    fun vlessEncryptionIsNotTreatedAsEnabled() {
        val r = reason(vless("tcp", "tls", encryption = "mlkem768x25519plus.native.0rtt.garbage"))
        assertNotNull(r)
        assertTrue(r.orEmpty(), "VLESS Encryption" in r.orEmpty())
        // It must not bypass the Vision gate either.
        assertNotNull(reason(vless("ws", "tls", flow = "xtls-rprx-vision", encryption = "some-encryption-string")))
    }

    private fun shadowsocks(method: String, password: String): JSONObject = JSONObject(
        """{"protocol":"shadowsocks","settings":{"address":"example.com","port":8388,"method":"$method","password":"$password"}}""",
    )

    @Test
    fun shadowsocks2022KeyLengths() {
        assertNotNull(reason(shadowsocks("2022-blake3-aes-128-gcm", key5)))
        assertNull(reason(shadowsocks("2022-blake3-aes-128-gcm", key16)))
        assertNull(reason(shadowsocks("2022-blake3-aes-256-gcm", key32)))
        assertNotNull(reason(shadowsocks("2022-blake3-aes-256-gcm", key16)))
        assertNull(reason(shadowsocks("2022-blake3-chacha20-poly1305", key32)))
        // iPSK form: every ':'-separated segment must be a valid key.
        assertNull(reason(shadowsocks("2022-blake3-aes-128-gcm", "$key16:$key16")))
        assertNotNull(reason(shadowsocks("2022-blake3-aes-128-gcm", "$key16:$key5")))
        // Non-2022 methods keep their free-form passwords.
        assertNull(reason(shadowsocks("aes-256-gcm", "any-password")))
    }

    private fun wireguard(secretKey: String, peerPublicKey: String): JSONObject = JSONObject(
        """{"protocol":"wireguard","settings":{"secretKey":"$secretKey","address":["10.0.0.2/32"],""" +
            """"peers":[{"endpoint":"example.com:51820","publicKey":"$peerPublicKey"}]}}""",
    )

    @Test
    fun wireguardKeyFormats() {
        assertNotNull(reason(wireguard("not-a-key", wgKey)))
        assertNotNull(reason(wireguard(key16, wgKey)))
        assertNotNull(reason(wireguard(wgKey, "not-a-key")))
        assertNull(reason(wireguard(wgKey, wgKey)))
    }

    @Test
    fun muxEnabledIsRejected() {
        val r = reason(vless("tcp", "tls", muxEnabled = true))
        assertNotNull(r)
        assertTrue(r.orEmpty(), "Mux" in r.orEmpty())
        assertNull(reason(vless("tcp", "tls", muxEnabled = false)))
        assertNull(reason(vless("tcp", "tls")))
    }

    @Test
    fun storedNodeGateEndToEnd() {
        fun node(outboundJson: String) = ServerNode(
            id = "n1", groupId = "g", name = "N", code = "n1", subscription = "s", region = "",
            latencyMs = 0, protocol = "VLESS", security = "reality", transport = "ws",
            description = "", address = "example.com", port = "443", flow = "",
            stable = false, favorite = false, rawUri = "", outboundJson = outboundJson,
        )
        val bad = vless("ws", "reality", reality = realitySettings()).toString()
        val blocked = NodeCompatibility.coreIncompatibility(node(bad))
        assertNotNull(blocked)
        assertTrue(blocked.orEmpty(), "REALITY" in blocked.orEmpty())
        val good = vless("tcp", "reality", reality = realitySettings()).toString()
        assertNull(NodeCompatibility.coreIncompatibility(node(good)))
    }

    private fun realityDraft(transport: LocalNodeTransport): LocalNodeDraft = LocalNodeDraft(
        protocol = LocalNodeProtocol.VLESS,
        address = "example.com",
        port = "443",
        userId = uuid,
        transport = transport,
        security = LocalNodeSecurity.REALITY,
        serverName = "www.apple.com",
        fingerprint = "chrome",
        realityPublicKey = validPbk,
        realityShortId = "6ba8",
    )

    @Test
    fun draftGateBlocksIllegalCombinationsAtSaveTime() {
        try {
            ManualNodeFactory.validateDraft(realityDraft(LocalNodeTransport.WS))
            fail("REALITY+WS 草稿应在保存时被拦")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty(), "REALITY" in expected.message.orEmpty())
        }
        // The same draft over TCP is fine, end to end through buildServerNode.
        ManualNodeFactory.validateDraft(realityDraft(LocalNodeTransport.TCP))
        assertNotNull(ManualNodeFactory.buildServerNode(realityDraft(LocalNodeTransport.TCP)))
        try {
            ManualNodeFactory.buildServerNode(realityDraft(LocalNodeTransport.WS))
            fail("REALITY+WS 草稿应在保存时被拦")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty(), "REALITY" in expected.message.orEmpty())
        }
        // Vision over WS + TLS is refused in the draft gate too.
        val visionDraft = LocalNodeDraft(
            protocol = LocalNodeProtocol.VLESS,
            address = "example.com",
            port = "443",
            userId = uuid,
            transport = LocalNodeTransport.WS,
            security = LocalNodeSecurity.TLS,
            serverName = "example.com",
            vlessFlow = "xtls-rprx-vision",
        )
        try {
            ManualNodeFactory.validateDraft(visionDraft)
            fail("Vision+WS 草稿应在保存时被拦")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty(), "Vision" in expected.message.orEmpty())
        }
        // A malformed REALITY public key is refused at save time.
        try {
            ManualNodeFactory.validateDraft(realityDraft(LocalNodeTransport.TCP).copy(realityPublicKey = "short"))
            fail("非法 REALITY 公钥应在保存时被拦")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty(), "REALITY" in expected.message.orEmpty())
        }
    }
}
