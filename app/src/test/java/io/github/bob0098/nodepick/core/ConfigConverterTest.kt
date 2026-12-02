package io.github.bob0098.nodepick.core

import io.github.bob0098.nodepick.data.ProxyNode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigConverterTest {

    private fun node(uri: String, protocol: String = "vmess") = ProxyNode(
        id = "n1",
        name = "测试节点",
        protocol = protocol,
        address = "1.2.3.4",
        port = 443,
        rawUri = uri,
        groupId = "g1"
    )

    private val vmessUri = "vmess://" + java.util.Base64.getEncoder().encodeToString(
        """
        {"v":"2","ps":"节点","add":"1.2.3.4","port":"443",
         "id":"11111111-2222-3333-4444-555555555555","aid":"0","scy":"auto",
         "net":"ws","host":"example.com","path":"/ws","tls":"tls","sni":"example.com"}
        """.trimIndent().toByteArray()
    )

    @Test
    fun `vmess json contains protocol address and transport`() {
        val json = ConfigConverter.toSpeedtestJson(node(vmessUri))

        assertTrue(json.contains("\"protocol\":\"vmess\""))
        assertTrue(json.contains("\"address\":\"1.2.3.4\""))
        assertTrue(json.contains("\"port\":443"))
        assertTrue(json.contains("\"network\":\"ws\""))
        assertTrue(json.contains("\"path\":\"/ws\""))
        assertTrue(json.contains("\"security\":\"tls\""))
        assertTrue(json.contains("\"Host\":\"example.com\""))
    }

    @Test
    fun `reality fields are emitted`() {
        val uri = "vless://aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee@5.6.7.8:443" +
            "?security=reality&sni=www.microsoft.com&pbk=PUB&sid=ab12&fp=chrome#R"
        val json = ConfigConverter.toXrayJson(
            node(uri, "vless"),
            ConfigConverter.Options(interfaceName = "wlan0")
        )

        assertTrue(json.contains("\"security\":\"reality\""))
        assertTrue(json.contains("\"publicKey\":\"PUB\""))
        assertTrue(json.contains("\"shortId\":\"ab12\""))
        assertTrue(json.contains("\"serverName\":\"www.microsoft.com\""))
    }

    @Test
    fun `full config has tun inbound with interface name`() {
        val json = ConfigConverter.toXrayJson(
            node(vmessUri),
            ConfigConverter.Options(interfaceName = "rmnet0")
        )

        assertTrue(json.contains("\"tag\":\"tun\""))
        assertTrue(json.contains("\"protocol\":\"tun\""))
        // 这是 Android 上的硬性要求，漏了会形成路由死循环
        assertTrue(json.contains("\"autoOutboundsInterface\":\"rmnet0\""))
        assertTrue(json.contains("\"tag\":\"socks\""))
        assertTrue(json.contains("\"tag\":\"direct\""))
        assertTrue(json.contains("\"geoip:private\""))
    }

    @Test
    fun `speedtest config has no inbounds`() {
        val json = ConfigConverter.toSpeedtestJson(node(vmessUri))

        assertFalse(json.contains("\"inbounds\""))
        assertTrue(json.contains("\"outbounds\""))
        assertTrue(json.contains("\"tag\":\"proxy\""))
    }

    @Test
    fun `ss and trojan produce their own settings shape`() {
        val ssUri = "ss://" + java.util.Base64.getEncoder()
            .encodeToString("aes-256-gcm:pass".toByteArray()) + "@10.0.0.1:8388#SS"
        val ssJson = ConfigConverter.toSpeedtestJson(node(ssUri, "ss"))
        assertTrue(ssJson.contains("\"method\":\"aes-256-gcm\""))
        assertTrue(ssJson.contains("\"servers\""))

        val trojanUri = "trojan://pwd@9.9.9.9:8443?security=tls&sni=t.example.com#T"
        val trojanJson = ConfigConverter.toSpeedtestJson(node(trojanUri, "trojan"))
        assertTrue(trojanJson.contains("\"password\":\"pwd\""))
    }

    @Test
    fun `special characters are escaped`() {
        val uri = "trojan://pa%22ss%5Cword@9.9.9.9:8443?security=tls&sni=t.example.com#T"
        val json = ConfigConverter.toXrayJson(node(uri, "trojan"))

        // 引号与反斜杠必须被转义，否则 JSON 会被截断
        assertTrue(json.contains("pa\\\"ss\\\\word"))
    }

    @Test
    fun `unparsable uri is rejected by canConvert`() {
        assertFalse(ConfigConverter.canConvert("hysteria2://x@1.1.1.1:443"))
        assertTrue(ConfigConverter.canConvert(vmessUri))
    }
}
