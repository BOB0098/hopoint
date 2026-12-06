package com.mallocgfw.app.xray

import com.mallocgfw.app.model.AppGeoRoutingRegion
import com.mallocgfw.app.model.DnsInput
import com.mallocgfw.app.model.KeepTopConfig
import com.mallocgfw.app.model.LoadBalanceStrategy
import com.mallocgfw.app.model.ServerNode
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * E9: the xray -test acceptance gate, part 1 of 2 — dump the representative
 * generated configs the gate validates.
 *
 * Why this exists: the KeepTop fallbackTag accident (3cf20a8) shipped a
 * config the unit tests all approved — they only asserted the JSON shape —
 * and the core refused it at runtime, so the VPN never connected once.
 * Nothing in the repo ever asked the core itself. This test writes the
 * configs; `xray-patches/xray-config-gate.sh` (part 2) builds the real
 * xray CLI from the same pinned Xray-core + patches as the AAR and runs
 * `xray -test` over them.
 *
 * This test never invokes xray itself: there is no xray binary on the JVM
 * test classpath, and unit tests must not download toolchains. The gate
 * runs in the cloud builder, where Go + network (the AAR build's own
 * requirements) are already present:
 *
 *   ./gradlew :app:testDebugUnitTest --tests "*XrayConfigGateDumpTest*"
 *   bash xray-patches/xray-config-gate.sh app/build/xray-gate-configs
 *
 * Configs dumped — the shapes that previously bricked connections:
 * default single-node, KeepTop pool (observatory + leastPing +
 * fallbackTag since baseline §3 — the exact combination R27 says the
 * core refuses without an observatory, so the gate MUST exercise it),
 * generated + override fragment, global proxy, the DNS leak guard
 * (port-only 53 pin + 853 block, baseline §1) and a configured-DoT
 * config whose own port-853 traffic has to survive that block.
 */
class XrayConfigGateDumpTest {

    private fun testNode(id: String = "node_test") = ServerNode(
        id = id,
        groupId = "local",
        name = "Test",
        code = "TEST",
        subscription = "Local",
        region = "Test",
        latencyMs = 0,
        protocol = "SOCKS",
        security = "none",
        transport = "tcp",
        description = "Test node",
        address = "127.0.0.1",
        port = "1080",
        flow = "none",
        stable = true,
        favorite = false,
        rawUri = "",
        outboundJson = """{"protocol":"freedom"}""",
    )

    @Test
    fun dumpRepresentativeConfigsForXrayTestGate() {
        val members = listOf(testNode("n0"), testNode("n1"), testNode("n2"))
        val configs = mapOf(
            "vpn-default.json" to XrayConfigFactory.buildVpn(
                node = testNode(),
                geoRoutingRegion = AppGeoRoutingRegion.China,
            ),
            "vpn-keeptop.json" to XrayConfigFactory.buildVpn(
                node = members[0],
                availableServers = members,
                geoRoutingRegion = AppGeoRoutingRegion.China,
                keepTop = KeepTopConfig(members = members, strategy = LoadBalanceStrategy.RoundRobin),
            ),
            "vpn-override.json" to XrayConfigFactory.buildVpn(
                node = testNode(),
                geoRoutingRegion = AppGeoRoutingRegion.China,
                overrideJson = """
                    {
                        "log": {"loglevel": "debug"},
                        "routing": {"rules": [{"type": "field", "domain": ["domain:example.com"], "outboundTag": "direct"}]}
                    }
                """.trimIndent(),
            ),
            "vpn-global.json" to XrayConfigFactory.buildVpn(
                node = testNode(),
                geoRoutingRegion = AppGeoRoutingRegion.China,
                globalProxyEnabled = true,
            ),
            "vpn-dns-leak.json" to XrayConfigFactory.buildVpn(
                node = testNode(),
                geoRoutingRegion = AppGeoRoutingRegion.China,
                dnsServer = "1.1.1.1",
                dnsOverProxy = true,
                fallbackDirect = true,
            ),
            "vpn-dot.json" to XrayConfigFactory.buildVpn(
                node = testNode(),
                geoRoutingRegion = AppGeoRoutingRegion.China,
                dnsServer = XrayConfigFactory.ENCRYPTED_DNS_ADDRESS,
                encryptedDns = DnsInput.encryptedOf("tls://dns.google")!!,
            ),
        )
        // The KeepTop sample only gates R27 if it really carries the
        // observatory + fallbackTag pair; pin that here so a future
        // refactor can't silently turn the sample back into a plain pool.
        // F1: the default sample only gates the new DNS data plane if it
        // really carries the unified dns section and the dns-out hijack.
        val defaultJson = JSONObject(configs.getValue("vpn-default.json"))
        assertTrue("vpn-default.json must carry the dns section", defaultJson.has("dns"))
        assertTrue(
            "vpn-default.json dns section must be the dns-module",
            defaultJson.getJSONObject("dns").optString("tag") == "dns-module",
        )
        val keepTopJson = JSONObject(configs.getValue("vpn-keeptop.json"))
        assertTrue("vpn-keeptop.json must carry an observatory", keepTopJson.has("observatory"))
        assertTrue(
            "vpn-keeptop.json must carry the balancer fallbackTag",
            keepTopJson.getJSONObject("routing").getJSONArray("balancers").getJSONObject(0).has("fallbackTag"),
        )
        val dir = File(System.getProperty("xray.gate.dir", "build/xray-gate-configs"))
        dir.mkdirs()
        for ((name, json) in configs) {
            assertTrue("$name must be a real config, not an empty string", json.isNotBlank())
            File(dir, name).writeText(json)
        }
    }
}
