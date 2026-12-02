package io.github.bob0098.nodepick.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class NodeUriParserTest {

    private fun b64(value: String): String =
        Base64.getEncoder().encodeToString(value.toByteArray(Charsets.UTF_8))

    @Test
    fun `parses vmess with ws and tls`() {
        val json = """
            {"v":"2","ps":"测试节点","add":"1.2.3.4","port":"443",
             "id":"11111111-2222-3333-4444-555555555555","aid":"0","scy":"auto",
             "net":"ws","type":"none","host":"example.com","path":"/ws","tls":"tls",
             "sni":"example.com","fp":"chrome"}
        """.trimIndent()
        val node = NodeUriParser.parse("vmess://${b64(json)}")

        assertNotNull(node)
        assertEquals("vmess", node!!.protocol)
        assertEquals("1.2.3.4", node.address)
        assertEquals(443, node.port)
        assertEquals("11111111-2222-3333-4444-555555555555", node.uuid)
        assertEquals("ws", node.network)
        assertTrue(node.tls)
        assertEquals("/ws", node.wsPath)
        assertEquals("example.com", node.wsHost)
        assertEquals("测试节点", node.remark)
    }

    @Test
    fun `parses vless reality`() {
        val uri = "vless://aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee@5.6.7.8:443" +
            "?encryption=none&security=reality&sni=www.microsoft.com&fp=chrome" +
            "&pbk=PUBKEY123&sid=ab12&flow=xtls-rprx-vision&type=tcp#%E9%A6%99%E6%B8%AF"

        val node = NodeUriParser.parse(uri)

        assertNotNull(node)
        assertEquals("vless", node!!.protocol)
        assertEquals("5.6.7.8", node.address)
        assertEquals(443, node.port)
        assertEquals("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee", node.uuid)
        assertTrue(node.reality)
        assertTrue(node.tls)
        assertEquals("www.microsoft.com", node.sni)
        assertEquals("PUBKEY123", node.publicKey)
        assertEquals("ab12", node.shortId)
        assertEquals("xtls-rprx-vision", node.flow)
        assertEquals("香港", node.remark)
    }

    @Test
    fun `parses trojan over ws`() {
        val uri = "trojan://secret-pass@9.9.9.9:8443?security=tls&sni=t.example.com" +
            "&type=ws&path=%2Ftj&host=t.example.com#Trojan"

        val node = NodeUriParser.parse(uri)

        assertNotNull(node)
        assertEquals("trojan", node!!.protocol)
        assertEquals("secret-pass", node.password)
        assertEquals(8443, node.port)
        assertTrue(node.tls)
        assertEquals("ws", node.network)
        assertEquals("/tj", node.wsPath)
    }

    @Test
    fun `parses shadowsocks with base64 userinfo`() {
        val credential = b64("aes-256-gcm:p@ss:word")
        val node = NodeUriParser.parse("ss://$credential@10.0.0.1:8388#SS")

        assertNotNull(node)
        assertEquals("ss", node!!.protocol)
        assertEquals("10.0.0.1", node.address)
        assertEquals(8388, node.port)
        assertEquals("aes-256-gcm", node.method)
        assertEquals("p@ss:word", node.password)
    }

    @Test
    fun `parses shadowsocks legacy whole payload form`() {
        val payload = b64("chacha20-ietf-poly1305:pass123@10.0.0.2:8389")
        val node = requireNotNull(NodeUriParser.parse("ss://$payload#Legacy")) {
            "legacy shadowsocks form should parse"
        }

        assertEquals("10.0.0.2", node.address)
        assertEquals(8389, node.port)
        assertEquals("chacha20-ietf-poly1305", node.method)
        assertEquals("pass123", node.password)
    }

    @Test
    fun `parses socks5 with credentials`() {
        val node = NodeUriParser.parse("socks5://user:pass@127.0.0.1:1080#Socks")

        assertNotNull(node)
        assertEquals("socks", node!!.protocol)
        assertEquals("user", node.username)
        assertEquals("pass", node.password)
        assertEquals(1080, node.port)
    }

    @Test
    fun `rejects unsupported protocol explicitly`() {
        val uri = "hysteria2://pass@1.1.1.1:443?sni=x#H2"

        assertNull(NodeUriParser.parse(uri))
        assertFalse(NodeUriParser.isSupported(uri))
    }

    @Test
    fun `rejects malformed input`() {
        assertNull(NodeUriParser.parse(null))
        assertNull(NodeUriParser.parse(""))
        assertNull(NodeUriParser.parse("vmess://not-base64!!!"))
        assertNull(NodeUriParser.parse("vless://uuid-without-port@host"))
    }

    @Test
    fun `base64 codec handles url safe alphabet`() {
        assertEquals("hello?", Base64Codec.decode("aGVsbG8_"))
        assertNull(Base64Codec.decode("!!!!"))
    }
}
