package com.mallocgfw.app.xray

import com.mallocgfw.app.model.AppGeoRoutingRegion
import com.mallocgfw.app.model.DEFAULT_DELAY_TEST_URL
import com.mallocgfw.app.model.DnsInput
import com.mallocgfw.app.model.KeepTopConfig
import com.mallocgfw.app.model.LoadBalanceStrategy
import com.mallocgfw.app.model.RuleTargetPolicy
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.model.XrayRoutingRule
import com.mallocgfw.app.stats.RuleTags
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Baseline phase 2 (2026-12-06): the DNS leak guard (port-53 pin for every
 * destination + port-853 block, §1), sniffing routeOnly (§2 / R08), and
 * the KeepTop health check (observatory + leastPing + fallback, §3 / R27).
 * F1 (middle route) supersedes parts of §1/§2: the port-53 pin now hijacks
 * into the core DNS module (dns-out) in every mode, and the TUN inbound's
 * sniffing runs routeOnly=false (D2) while other inbounds keep routeOnly.
 *
 * Rule-hit assertions use a small first-match simulator over the
 * generated rules — the same top-down, first-hit-wins semantics the core
 * applies — restricted to the condition shapes the factory itself
 * generates (geoip: entries never match in the simulator; they sit after
 * the pinned rules in every scenario exercised here, and geoip:private
 * cannot cover the public IPs used).
 */
class DnsLeakKeepTopHealthTest {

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

    private fun JSONObject.rules(): List<JSONObject> {
        val rules = getJSONObject("routing").getJSONArray("rules")
        return List(rules.length()) { rules.getJSONObject(it) }
    }

    // ---- first-match simulator ----

    private data class Packet(
        val inboundTag: String?,
        val network: String,
        val destIp: String? = null,
        val destDomain: String? = null,
        val port: Int,
    )

    private fun portMatches(spec: String, port: Int): Boolean =
        spec.split(",").any { part ->
            val range = part.trim().split("-")
            if (range.size == 2) port in range[0].toInt()..range[1].toInt() else part.trim().toInt() == port
        }

    private fun ipv4ToLong(ip: String): Long =
        ip.split(".").fold(0L) { acc, part -> (acc shl 8) + part.toLong() }

    private fun ipMatches(spec: String, ip: String): Boolean {
        if (spec.startsWith("geoip:")) return false // see class KDoc
        if (!spec.contains("/")) return spec == ip
        val (base, bits) = spec.split("/")
        if (!base.contains(".") || !ip.contains(".")) return false
        val mask = if (bits.toInt() == 0) 0L else (0xFFFFFFFFL shl (32 - bits.toInt())) and 0xFFFFFFFFL
        return (ipv4ToLong(base) and mask) == (ipv4ToLong(ip) and mask)
    }

    private fun domainMatches(spec: String, domain: String): Boolean = when {
        spec.startsWith("full:") -> spec.removePrefix("full:") == domain
        spec.startsWith("domain:") -> {
            val suffix = spec.removePrefix("domain:")
            domain == suffix || domain.endsWith(".$suffix")
        }
        else -> false // geosite:/keyword:/regexp: never match in the simulator
    }

    private fun matches(rule: JSONObject, packet: Packet): Boolean {
        rule.optJSONArray("inboundTag")?.let { tags ->
            val list = List(tags.length()) { tags.getString(it) }
            if (packet.inboundTag !in list) return false
        }
        rule.optString("network").takeIf { it.isNotEmpty() }?.let { networks ->
            if (packet.network !in networks.split(",")) return false
        }
        rule.optString("port").takeIf { it.isNotEmpty() }?.let { port ->
            if (!portMatches(port, packet.port)) return false
        }
        if (rule.has("process")) return false
        rule.optJSONArray("ip")?.let { ips ->
            val dest = packet.destIp ?: return false
            if ((0 until ips.length()).none { ipMatches(ips.getString(it), dest) }) return false
        }
        rule.optJSONArray("domain")?.let { domains ->
            val dest = packet.destDomain ?: return false
            if ((0 until domains.length()).none { domainMatches(domains.getString(it), dest) }) return false
        }
        return true
    }

    private fun firstMatch(rules: List<JSONObject>, packet: Packet): JSONObject =
        rules.first { matches(it, packet) }

    // ---- §1: port 53 pinned for every destination ----

    @Test
    fun port53IsPinnedForAnyDestinationInAllThreeModes() {
        // F1: in all three modes the pin's target is now dns-out — every
        // port-53 packet is hijacked into the core DNS module, which does
        // the direct / proxied / encrypted split internally by domain.
        val packet = Packet(inboundTag = "tun-in", network = "udp", destIp = "8.8.8.8", port = 53)

        val plain = JSONObject(
            XrayConfigFactory.buildVpn(node = testNode(), dnsServer = "223.5.5.5"),
        ).rules()
        val plainHit = firstMatch(plain, packet)
        assertEquals("dns-out", plainHit.getString("outboundTag"))
        assertEquals(RuleTags.Kind.Dns, RuleTags.parse(plainHit.getString("ruleTag"))?.first)
        // Port-only: the pin carries no ip condition at all.
        assertFalse(plainHit.has("ip"))

        val remote = JSONObject(
            XrayConfigFactory.buildVpn(node = testNode(), dnsServer = "1.1.1.1", dnsOverProxy = true),
        ).rules()
        assertEquals("dns-out", firstMatch(remote, packet).getString("outboundTag"))

        val doh = DnsInput.encryptedOf("https://dns.alidns.com/dns-query")!!
        val encrypted = JSONObject(
            XrayConfigFactory.buildVpn(
                node = testNode(),
                dnsServer = XrayConfigFactory.ENCRYPTED_DNS_ADDRESS,
                encryptedDns = doh,
            ),
        ).rules()
        assertEquals("dns-out", firstMatch(encrypted, packet).getString("outboundTag"))
    }

    @Test
    fun publicResolversNeverReachTheDirectFallbackOnPort53() {
        // fallbackDirect=true makes the FINAL rule direct; the pin must
        // claim every known public resolver before it (baseline §1).
        val rules = JSONObject(
            XrayConfigFactory.buildVpn(
                node = testNode(),
                dnsServer = "1.1.1.1",
                dnsOverProxy = true,
                fallbackDirect = true,
            ),
        ).rules()
        assertEquals("direct", rules.last().getString("outboundTag"))
        assertEquals(RuleTags.Kind.Final, RuleTags.parse(rules.last().getString("ruleTag"))?.first)
        for (ip in XrayConfigFactory.KNOWN_PUBLIC_RESOLVER_IPS) {
            val hit = firstMatch(rules, Packet(inboundTag = "tun-in", network = "udp", destIp = ip, port = 53))
            assertEquals("$ip:53 must hit the DNS pin, not the direct fallback", "dns-out", hit.getString("outboundTag"))
        }
        // The required list is pinned so it can't silently shrink.
        assertTrue(
            XrayConfigFactory.KNOWN_PUBLIC_RESOLVER_IPS.containsAll(
                listOf(
                    "1.1.1.1", "1.0.0.1", "8.8.8.8", "8.8.4.4", "9.9.9.9", "149.112.112.112",
                    "223.5.5.5", "223.6.6.6", "114.114.114.114", "180.76.76.76",
                    "94.140.14.14", "185.228.168.9",
                ),
            ),
        )
    }

    @Test
    fun magicDnsKeepsTheFirstRuleAndPassthroughIsHijacked() {
        val tailscale = TailscaleRouting(
            socksHost = "127.0.0.1",
            socksPort = 41000,
            socksUsername = "tsnet",
            socksPassword = "secret",
            magicDnsSuffix = "tail1234.ts.net",
            magicDnsHosts = mapOf("nas.tail1234.ts.net" to listOf("100.64.0.5")),
        )
        val rules = JSONObject(
            XrayConfigFactory.buildVpn(
                node = testNode(),
                dnsServer = XrayConfigFactory.TAILSCALE_RESOLVER,
                magicDnsUpstream = "192.168.1.1:53",
                tailscale = tailscale,
            ),
        ).rules()
        // Tun-in queries to the advertised resolver still go to MagicDNS first.
        val systemHit = firstMatch(
            rules,
            Packet(inboundTag = "tun-in", network = "udp", destIp = XrayConfigFactory.TAILSCALE_RESOLVER, port = 53),
        )
        assertEquals("magic-dns-out", systemHit.getString("outboundTag"))
        // Queries handed back through the MagicDNS loopback are addressed
        // to the real resolver: F1 hijacks them into the DNS module like
        // every other port-53 packet (previously the pin sent them direct);
        // the module's direct side answers them.
        val passthroughHit = firstMatch(
            rules,
            Packet(inboundTag = "magic-dns-pass", network = "udp", destIp = "192.168.1.1", port = 53),
        )
        assertEquals("dns-out", passthroughHit.getString("outboundTag"))
        assertEquals(RuleTags.Kind.Dns, RuleTags.parse(passthroughHit.getString("ruleTag"))?.first)
    }

    // ---- §1: port 853 blocked, own DoT untouched ----

    @Test
    fun thirdPartyDotIsBlockedBeforeUserRules() {
        val userRule = XrayRoutingRule(
            target = RuleTargetPolicy.Proxy,
            domainSuffixes = emptyList(),
            fullDomains = emptyList(),
            domainKeywords = emptyList(),
            ipCidrs = listOf("203.0.113.0/24"),
            ipCidrs6 = emptyList(),
        )
        val rules = JSONObject(
            XrayConfigFactory.buildVpn(
                node = testNode(),
                dnsServer = "223.5.5.5",
                routingRules = listOf(userRule),
            ),
        ).rules()
        val hit = firstMatch(rules, Packet(inboundTag = "tun-in", network = "tcp", destIp = "203.0.113.9", port = 853))
        assertEquals("block", hit.getString("outboundTag"))
        val blockIndex = rules.indexOfFirst { it.optString("port") == "853" && it.optString("outboundTag") == "block" }
        val userIndex = rules.indexOfFirst { it.optJSONArray("ip")?.optString(0) == "203.0.113.0/24" }
        assertTrue("853 block must exist", blockIndex >= 0)
        assertTrue("853 block must precede user rules", blockIndex < userIndex)

        // The local-proxy build has no leak guard: port 853 is the user's
        // own choice there.
        val localRules = JSONObject(XrayConfigFactory.build(node = testNode())).rules()
        assertTrue(localRules.none { it.optString("port") == "853" && it.optString("outboundTag") == "block" })
    }

    @Test
    fun ownDotTrafficIsNotHitByThe853Block() {
        // Foreign DoT (China): module traffic takes the DoT loopback rule,
        // loopback traffic takes the foreign-server rule — neither reaches
        // the block.
        val foreignDot = DnsInput.encryptedOf("tls://dns.google")!!
        val foreignRules = JSONObject(
            XrayConfigFactory.buildVpn(
                node = testNode(),
                geoRoutingRegion = AppGeoRoutingRegion.China,
                dnsServer = XrayConfigFactory.ENCRYPTED_DNS_ADDRESS,
                encryptedDns = foreignDot,
            ),
        ).rules()
        val moduleHit = firstMatch(
            foreignRules,
            Packet(inboundTag = "dns-module", network = "tcp", destDomain = "dns.google", port = 853),
        )
        assertEquals("dot-out", moduleHit.getString("outboundTag"))
        val loopHit = firstMatch(
            foreignRules,
            Packet(inboundTag = "dot-loop", network = "tcp", destDomain = "dns.google", port = 853),
        )
        assertEquals("proxy", loopHit.getString("outboundTag"))

        // Domestic DoT: loopback traffic is pinned direct by the DoT-loop
        // rule above the block, while a third-party DoT connection from an
        // app is still blocked.
        val domesticDot = DnsInput.encryptedOf("tls://dns.alidns.com")!!
        val domesticRules = JSONObject(
            XrayConfigFactory.buildVpn(
                node = testNode(),
                geoRoutingRegion = AppGeoRoutingRegion.China,
                dnsServer = XrayConfigFactory.ENCRYPTED_DNS_ADDRESS,
                encryptedDns = domesticDot,
            ),
        ).rules()
        val ownHit = firstMatch(
            domesticRules,
            Packet(inboundTag = "dot-loop", network = "tcp", destDomain = "dns.alidns.com", port = 853),
        )
        assertEquals("direct", ownHit.getString("outboundTag"))
        val thirdPartyHit = firstMatch(
            domesticRules,
            Packet(inboundTag = "tun-in", network = "tcp", destIp = "223.5.5.5", port = 853),
        )
        assertEquals("block", thirdPartyHit.getString("outboundTag"))
    }

    // ---- §2: sniffing routeOnly ----

    @Test
    fun tunSniffingOverridesDestinationOtherInboundsStayRouteOnly() {
        // F1 / D2 (was sniffingIsRouteOnlyOnEveryInbound): the VPN's TUN
        // inbound now runs routeOnly=false so the sniffed domain replaces
        // the locally-resolved destination; every other inbound — the
        // VPN's local http/socks and the standalone build's — stays
        // routeOnly=true, and destOverride is unchanged everywhere.
        val vpn = JSONObject(XrayConfigFactory.buildVpn(node = testNode()))
        val vpnInbounds = vpn.getJSONArray("inbounds")
        val vpnByTag = (0 until vpnInbounds.length()).map { vpnInbounds.getJSONObject(it) }
            .associateBy { it.optString("tag") }
        val tunSniffing = vpnByTag.getValue("tun-in").getJSONObject("sniffing")
        assertTrue(tunSniffing.getBoolean("enabled"))
        assertTrue("routeOnly must be written explicitly", tunSniffing.has("routeOnly"))
        assertFalse(tunSniffing.getBoolean("routeOnly"))
        for ((tag, inbound) in vpnByTag) {
            if (tag == "tun-in") continue
            val sniffing = inbound.getJSONObject("sniffing")
            assertTrue("$tag stays routeOnly", sniffing.getBoolean("routeOnly"))
        }
        val standalone = JSONObject(XrayConfigFactory.build(node = testNode()))
        val inbounds = standalone.getJSONArray("inbounds")
        val sniffings = (0 until inbounds.length()).map { inbounds.getJSONObject(it) }
            .mapNotNull { it.optJSONObject("sniffing") }
        assertTrue(sniffings.isNotEmpty())
        for (sniffing in sniffings) {
            assertTrue(sniffing.getBoolean("enabled"))
            assertTrue("routeOnly must be written explicitly", sniffing.getBoolean("routeOnly"))
            val destOverride = sniffing.getJSONArray("destOverride")
            assertEquals(
                listOf("http", "tls", "quic"),
                List(destOverride.length()) { destOverride.getString(it) },
            )
        }
        val tunDestOverride = tunSniffing.getJSONArray("destOverride")
        assertEquals(
            listOf("http", "tls", "quic"),
            List(tunDestOverride.length()) { tunDestOverride.getString(it) },
        )
    }

    // ---- §3: KeepTop health check ----

    private fun keepTopConfig(vararg members: ServerNode) =
        KeepTopConfig(members = members.toList(), strategy = LoadBalanceStrategy.RoundRobin)

    @Test
    fun keepTopConfigCarriesObservatoryLeastPingAndHeadFallback() {
        val members = listOf(testNode("n0"), testNode("n1"), testNode("n2"))
        val vpn = JSONObject(
            XrayConfigFactory.buildVpn(
                node = members[0],
                availableServers = members,
                keepTop = keepTopConfig(*members.toTypedArray()),
            ),
        )
        val observatory = vpn.getJSONObject("observatory")
        assertEquals(listOf("keeptop-"), List(observatory.getJSONArray("subjectSelector").length()) {
            observatory.getJSONArray("subjectSelector").getString(it)
        })
        // The probe URL is the app's delay-test constant, not a second copy.
        assertEquals(DEFAULT_DELAY_TEST_URL, observatory.getString("probeUrl"))
        assertEquals("60s", observatory.getString("probeInterval"))
        val balancer = vpn.getJSONObject("routing").getJSONArray("balancers").getJSONObject(0)
        assertEquals("leastPing", balancer.getJSONObject("strategy").getString("type"))
        assertEquals("keeptop-0", balancer.getString("fallbackTag"))

        // The plain build() path generates the observatory too.
        val plain = JSONObject(
            XrayConfigFactory.build(
                node = members[0],
                availableServers = members,
                keepTop = keepTopConfig(*members.toTypedArray()),
            ),
        )
        assertTrue(plain.has("observatory"))
        assertEquals(
            "keeptop-0",
            plain.getJSONObject("routing").getJSONArray("balancers").getJSONObject(0).getString("fallbackTag"),
        )
    }

    @Test
    fun singleNodeConfigHasNoObservatoryOrBalancer() {
        val vpn = JSONObject(XrayConfigFactory.buildVpn(node = testNode()))
        assertFalse(vpn.has("observatory"))
        assertFalse(vpn.getJSONObject("routing").has("balancers"))
        val plain = JSONObject(XrayConfigFactory.build(node = testNode()))
        assertFalse(plain.has("observatory"))
        assertFalse(plain.getJSONObject("routing").has("balancers"))
    }
}
