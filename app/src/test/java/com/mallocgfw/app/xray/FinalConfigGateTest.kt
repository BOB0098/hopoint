package com.mallocgfw.app.xray

import com.mallocgfw.app.model.AppGeoRoutingRegion
import com.mallocgfw.app.model.AppStateStore
import com.mallocgfw.app.model.ImportParser
import com.mallocgfw.app.model.KeepTopConfig
import com.mallocgfw.app.model.KeepTopPool
import com.mallocgfw.app.model.LoadBalanceStrategy
import com.mallocgfw.app.model.ManualNodeFactory
import com.mallocgfw.app.model.ServerNode
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression for the 1.0.3 real-device incident (problem 1): a final config
 * whose keeptop-0 outbound is REALITY x WebSocket reached the core and was
 * refused with "failed to build outbound config with tag keeptop-0 ...
 * REALITY only supports RAW, XHTTP and gRPC for now", even though every
 * node-level gate (import marking, KeepTop membership, generation) was in
 * place. The poison enters AFTER those gates: a per-subscription override
 * fragment (a3) merges into the generated config by tag and may replace a
 * generated outbound with a combination the core refuses — ConfigOverride
 * only shape-checks fragments. The last line was the native testXray
 * preflight; the app itself never semantically checked the final config.
 *
 * [FinalConfigGate] is that check: every outbound of the exact config
 * about to be handed to the core is run through
 * [com.mallocgfw.app.model.NodeCompatibility.reasonFor].
 */
class FinalConfigGateTest {

    private val pbk = "RrBfmPgQMXjguAwn5-epR9CpUXARyUOT6pzuXbeUcsw"
    private val uuid = "40a4b915-5e6f-4316-9bb1-e899f30608e3"

    /** The bad members of the real free18 subscription, desensitized (docs range address, structure kept). */
    private fun realityWsLink(name: String): String =
        "vless://$uuid@198.51.100.23:443?encryption=none&security=reality&sni=itunes.apple.com&fp=chrome&pbk=$pbk&sid=5818adc3&type=ws&host=itunes.apple.com&path=%2Fws#$name"

    private fun realityTcpLink(name: String): String =
        "vless://$uuid@198.51.100.24:443?encryption=none&security=reality&sni=itunes.apple.com&fp=chrome&pbk=$pbk&sid=5818adc3&type=tcp&flow=xtls-rprx-vision#$name"

    private fun importLinks(vararg links: String): List<ServerNode> {
        val content = Base64.getEncoder().encodeToString(links.joinToString("\n").toByteArray(Charsets.UTF_8))
        return ImportParser.buildFilePreview("sub.txt", content).nodes
    }

    @Test
    fun realSubscriptionBadMembersAreMarkedAndRefusedAtGeneration() {
        val nodes = importLinks(realityWsLink("BAD1"), realityTcpLink("GOOD1"))
        val bad = nodes.single { it.name == "BAD1" }
        assertTrue("REALITY x WS member must be hidden", bad.hiddenUnsupported)
        assertTrue("REALITY x WS member must not be runnable", !ManualNodeFactory.isRunnable(bad))
        val good = nodes.single { it.name == "GOOD1" }
        // As pool head and as pool member alike, generation must refuse it.
        val measured = nodes.mapIndexed { i, node -> node.copy(latencyMs = 40 + i, stable = true, latencyTestedAtMs = System.currentTimeMillis()) }
        val byId = measured.associateBy { it.id }
        listOf(
            KeepTopConfig(members = listOf(byId.getValue(bad.id), byId.getValue(good.id)), strategy = LoadBalanceStrategy.RoundRobin),
            KeepTopConfig(members = listOf(byId.getValue(good.id), byId.getValue(bad.id)), strategy = LoadBalanceStrategy.RoundRobin),
        ).forEach { pool ->
            try {
                XrayConfigFactory.buildVpn(node = pool.members.first(), availableServers = measured, keepTop = pool)
                org.junit.Assert.fail("generation must refuse a REALITY x WS pool member")
            } catch (expected: com.mallocgfw.app.model.NodeIncompatibleException) {
                assertTrue(expected.message.orEmpty(), "REALITY" in expected.message.orEmpty())
            }
        }
    }

    @Test
    fun handAssembledRealityWsKeepTopConfigIsFlagged() {
        // The exact shape the core refused on the device, assembled by hand
        // (no factory): the gate judges the final config, not its producer.
        val config = """{"outbounds":[
            {"tag":"keeptop-0","protocol":"vless","settings":{"address":"198.51.100.23","port":443,"id":"$uuid","encryption":"none","flow":""},
             "streamSettings":{"network":"ws","security":"reality","wsSettings":{"path":"/ws","host":"itunes.apple.com"},
             "realitySettings":{"serverName":"itunes.apple.com","fingerprint":"chrome","publicKey":"$pbk","shortId":"5818adc3"}}},
            {"tag":"direct","protocol":"freedom"}
        ]}"""
        val reason = FinalConfigGate.incompatibility(config)
        assertNotNull("final gate must flag REALITY x WS at keeptop-0", reason)
        assertTrue(reason.orEmpty(), reason!!.contains("keeptop-0"))
        assertTrue(reason, reason.contains("REALITY"))
    }

    @Test
    fun overridePoisonedFactoryConfigIsFlagged() {
        // The incident path: node gates pass (legal members), then the
        // subscription override replaces keeptop-0 with REALITY x WS.
        val nodes = importLinks(realityTcpLink("GOOD1"), realityTcpLink("GOOD2"))
        val now = System.currentTimeMillis()
        val measured = nodes.mapIndexed { i, node -> node.copy(latencyMs = 40 + i, stable = true, latencyTestedAtMs = now) }
        val settings = AppStateStore.defaultSettings().copy(keepTopEnabled = true, keepTopCount = 10)
        val pool = KeepTopPool.select(selected = measured[0], servers = measured, settings = settings, usable = { ManualNodeFactory.isRunnable(it) }, nowMs = now)
        assertNotNull(pool)
        val fragment = """{"outbounds":[{"tag":"keeptop-0","protocol":"vless","settings":{"address":"198.51.100.23","port":443,"id":"$uuid","encryption":"none","flow":""},"streamSettings":{"network":"ws","security":"reality","wsSettings":{"path":"/ws","host":"itunes.apple.com"},"realitySettings":{"serverName":"itunes.apple.com","fingerprint":"chrome","publicKey":"$pbk","shortId":"5818adc3"}}}]}"""
        assertTrue(com.mallocgfw.app.model.ConfigOverride.validate(fragment) is com.mallocgfw.app.model.ConfigOverride.Validation.Valid)
        val poisoned = XrayConfigFactory.buildVpn(node = measured[0], availableServers = measured, keepTop = pool, overrideJson = fragment)
        val reason = FinalConfigGate.incompatibility(poisoned)
        assertNotNull("override-poisoned final config must be flagged before the core sees it", reason)
        assertTrue(reason.orEmpty(), reason!!.contains("keeptop-0") && reason.contains("REALITY"))
        // The same build without the override is clean.
        val clean = XrayConfigFactory.buildVpn(node = measured[0], availableServers = measured, keepTop = pool)
        assertNull(FinalConfigGate.incompatibility(clean))
    }

    @Test
    fun legalFactoryConfigsPassTheGate() {
        val nodes = importLinks(realityTcpLink("GOOD1"), realityTcpLink("GOOD2"))
        val now = System.currentTimeMillis()
        val measured = nodes.mapIndexed { i, node -> node.copy(latencyMs = 40 + i, stable = true, latencyTestedAtMs = now) }
        val pool = KeepTopConfig(members = measured, strategy = LoadBalanceStrategy.RoundRobin)
        assertNull(FinalConfigGate.incompatibility(XrayConfigFactory.buildVpn(node = measured[0], availableServers = measured, geoRoutingRegion = AppGeoRoutingRegion.China)))
        assertNull(FinalConfigGate.incompatibility(XrayConfigFactory.buildVpn(node = measured[0], availableServers = measured, keepTop = pool, geoRoutingRegion = AppGeoRoutingRegion.China)))
        assertNull(FinalConfigGate.incompatibility(XrayConfigFactory.build(node = measured[0], availableServers = measured, keepTop = pool)))
        // Non-node outbounds the factory adds (DNS forwarders, encrypted-DNS
        // outbounds, freedom/block) must not trip the gate either.
        val socks = ServerNode(
            id = "s1", groupId = "local", name = "S", code = "S", subscription = "Local", region = "",
            latencyMs = 0, protocol = "SOCKS", security = "none", transport = "tcp", description = "",
            address = "127.0.0.1", port = "1080", flow = "none", stable = true, favorite = false,
            rawUri = "", outboundJson = "{\"protocol\":\"freedom\"}",
        )
        assertNull(FinalConfigGate.incompatibility(XrayConfigFactory.buildVpn(node = socks, dnsServer = "1.1.1.1", dnsOverProxy = true, fallbackDirect = true)))
        assertNull(FinalConfigGate.incompatibility(XrayConfigFactory.buildVpn(node = socks, dnsServer = XrayConfigFactory.ENCRYPTED_DNS_ADDRESS, encryptedDns = com.mallocgfw.app.model.DnsInput.encryptedOf("tls://dns.google")!!)))
        assertEquals(null, FinalConfigGate.incompatibility("{}"))
        assertEquals(null, FinalConfigGate.incompatibility("not json"))
    }
}
