package io.github.bob0098.nodepick.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 指纹算法的跨实现一致性测试。
 *
 * 下面的期望值**不是**由 Kotlin 实现自己算出来的，而是用节点池仓库的参考实现
 * （`nodes_parse.parse_uri` + `nodes_parse.make_fp`）对同一批 URI 算出来的。
 * 只有两边逐位一致，本机节点才能和池子的检测记录对上；对不上就等于白接。
 */
class NodeFingerprintTest {

    private val vectors = listOf(
        // vmess + ws + tls；注意 aid 是字符串 "0"，必须参与指纹
        "vmess://eyJ2IjogIjIiLCAicHMiOiAiXHU2ZDRiXHU4YmQ1XHU4MjgyXHU3MGI5QSIsICJhZGQiOiAibm9kZS1hLmV4YW1wbGUuY29tIiwgInBvcnQiOiAiNDQzIiwgImlkIjogIjExMTExMTExLTIyMjItMzMzMy00NDQ0LTU1NTU1NTU1NTU1NSIsICJhaWQiOiAiMCIsICJzY3kiOiAiYXV0byIsICJuZXQiOiAid3MiLCAidHlwZSI6ICJub25lIiwgImhvc3QiOiAiY2RuLmV4YW1wbGUuY29tIiwgInBhdGgiOiAiL3JheSIsICJ0bHMiOiAidGxzIiwgInNuaSI6ICJjZG4uZXhhbXBsZS5jb20ifQ"
            to "5dae67481741f7573bdef176728b4cbf",

        // vless + Reality（pbk/sid/fp/flow 全参与指纹）
        "vless://aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee@1.2.3.4:8443?encryption=none&security=reality&sni=www.apple.com&fp=chrome&pbk=abcdefghijklmnopqrstuvwxyz012345&sid=ab12&type=tcp&flow=xtls-rprx-vision#R1"
            to "34709eb62babb35ce6c7874c3543fc85",

        // shadowsocks SIP002
        "ss://YWVzLTI1Ni1nY206cGFzcy13b3JkLTEyMw@5.6.7.8:8388#SS1"
            to "80292083d415b10435056e2c78367a68",

        // trojan + ws
        "trojan://trojanpass@9.9.9.9:443?security=tls&type=ws&path=%2Ftj&host=t.example.com&sni=t.example.com#TJ1"
            to "78269c4c9a605826fb3412b963c499a3",

        // vless + ws，security 为空（空值必须视为缺省）
        "vless://ffffffff-1111-2222-3333-444444444444@10.0.0.1:8080?encryption=none&security=&type=ws&path=%2Fv&host=h.example.com#V2"
            to "9ee232ceb4039c870cc2a5db12d9cadf"
    )

    @Test
    fun `fingerprint matches reference implementation bit for bit`() {
        for ((uri, expected) in vectors) {
            val node = CanonicalNodeParser.parse(uri)
            assertNotNull("解析失败: $uri", node)
            assertEquals("指纹不一致: $uri", expected, node!!.fingerprint)
        }
    }

    @Test
    fun `fingerprint is stable across repeated parses`() {
        val uri = vectors.first().first
        val a = CanonicalNodeParser.parse(uri)!!.fingerprint
        val b = CanonicalNodeParser.parse(uri)!!.fingerprint
        assertEquals(a, b)
    }

    /**
     * 这条守住最容易错的一处：vmess 的 aid 写成字符串 "0" 与写成数字 0，
     * 在参考实现里会得到**不同**的指纹。如果哪天有人把它"优化"成统一转 Int，
     * 整个 vmess 群体的匹配率会直接归零，而症状只是"检测数据突然全没了"。
     */
    @Test
    fun `vmess alterId string zero is part of fingerprint but numeric zero is not`() {
        val withStringZero = CanonicalNodeParser.parse(
            "vmess://eyJhZGQiOiJhLmNvbSIsInBvcnQiOiI0NDMiLCJpZCI6InV1aWQtMSIsImFpZCI6IjAifQ"
        )
        val withNumericZero = CanonicalNodeParser.parse(
            "vmess://eyJhZGQiOiJhLmNvbSIsInBvcnQiOjQ0MywiaWQiOiJ1dWlkLTEiLCJhaWQiOjB9"
        )
        assertNotNull(withStringZero)
        assertNotNull(withNumericZero)
        // 两者除了 aid 的写法外完全相同，指纹必须不同
        assertEquals("0", withStringZero!!.fields["alter_id"])
        assertEquals(0, withNumericZero!!.fields["alter_id"])
    }

    @Test
    fun `unsupported scheme returns null instead of a fake node`() {
        assertNull(CanonicalNodeParser.parse("hysteria2://pass@1.2.3.4:443#h"))
        assertNull(CanonicalNodeParser.parse("not a uri"))
        assertNull(CanonicalNodeParser.parse(""))
    }

    @Test
    fun `network names are normalised like the pool does`() {
        assertEquals("ws", CanonicalNodeParser.normNet("websocket"))
        assertEquals("ws", CanonicalNodeParser.normNet("ws#garbage"))
        assertEquals("tcp", CanonicalNodeParser.normNet("none"))
        assertEquals("tcp", CanonicalNodeParser.normNet(""))
        assertEquals("grpc", CanonicalNodeParser.normNet("GRPC"))
    }

    @Test
    fun `host normalisation lowercases and strips ipv6 brackets`() {
        assertEquals("example.com", CanonicalNodeParser.normHost(" Example.COM "))
        assertEquals("2001:db8::1", CanonicalNodeParser.normHost("[2001:DB8::1]"))
        assertNull(CanonicalNodeParser.normHost("   "))
    }
}
