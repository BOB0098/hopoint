package com.mallocgfw.app.xray

import com.mallocgfw.app.model.AppGeoRoutingRegion
import com.mallocgfw.app.model.KeepTopConfig
import com.mallocgfw.app.model.LoadBalanceStrategy
import com.mallocgfw.app.model.RuleTargetPolicy
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.model.XrayRoutingRule
import com.mallocgfw.app.stats.RuleTags
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XrayConfigFactoryTest {
    @Test
    fun everyRoutingRuleHasAUniqueTagNamingItsSource() {
        val listRule = { domain: String ->
            XrayRoutingRule(
                target = RuleTargetPolicy.Proxy,
                domainSuffixes = listOf(domain),
                fullDomains = emptyList(),
                domainKeywords = emptyList(),
                ipCidrs = listOf("203.0.113.0/24"),
                ipCidrs6 = emptyList(),
                ruleTag = RuleTags.tag(RuleTags.Kind.Rule, "My list"),
            )
        }
        val config = JSONObject(
            XrayConfigFactory.buildVpn(
                node = testNode(),
                routingRules = listOf(listRule("example.com"), listRule("example.org")),
                geoRoutingRegion = AppGeoRoutingRegion.China,
                dnsServer = "1.1.1.1",
            ),
        )
        val rules = config.getJSONObject("routing").getJSONArray("rules")
        val tags = List(rules.length()) { rules.getJSONObject(it).optString("ruleTag") }
        assertTrue("every rule is tagged: $tags", tags.none { it.isEmpty() })
        // Xray refuses duplicate tags.
        assertEquals(tags.size, tags.toSet().size)
        val listTags = tags.filter { RuleTags.parse(it)?.second == "My list" }
        assertEquals(4, listTags.size) // two lists × (domains, IPs)
        assertTrue(listTags.all { RuleTags.parse(it)?.first == RuleTags.Kind.Rule })
        assertEquals(RuleTags.Kind.Final, RuleTags.parse(tags.last())?.first)
        assertTrue(tags.any { RuleTags.parse(it)?.first == RuleTags.Kind.Dns })
    }

    @Test
    fun vpnConfigForcesGooglePlayDownloadsThroughProxyBeforeGeoDirectRules() {
        val config = JSONObject(
            XrayConfigFactory.buildVpn(
                node = testNode(),
                geoRoutingRegion = AppGeoRoutingRegion.China,
                globalProxyEnabled = false,
            ),
        )

        val rules = config.getJSONObject("routing").getJSONArray("rules")
        val playUdp443BlockIndex = rules.indexOfFirstRule { rule ->
            rule.optString("outboundTag") == XrayConfigFactory.QUIC_FALLBACK_TAG &&
                rule.optString("network") == "udp" &&
                rule.optString("port") == "443" &&
                rule.domainValues().contains("domain:play.googleapis.com")
        }
        val googlePlayProxyIndex = rules.indexOfFirstRule { rule ->
            rule.optString("outboundTag") == "proxy" &&
                rule.domainValues().containsAll(
                    listOf(
                        "domain:android.clients.google.com",
                        "domain:google.com",
                        "domain:play.googleapis.com",
                        "domain:gvt1.com",
                        "domain:gvt2.com",
                    ),
                )
        }
        val geoDirectIndex = rules.indexOfFirstRule { rule ->
            rule.optString("outboundTag") == "direct" &&
                rule.domainValues().contains("geosite:cn")
        }

        assertTrue("Play UDP/443 block rule should exist", playUdp443BlockIndex >= 0)
        assertTrue("Google Play proxy rule should exist", googlePlayProxyIndex >= 0)
        assertTrue("Geo direct rule should exist in China smart routing", geoDirectIndex >= 0)
        assertTrue("Play UDP/443 block should run before Google Play proxy", playUdp443BlockIndex < googlePlayProxyIndex)
        assertTrue("Google Play proxy should run before Geo direct", googlePlayProxyIndex < geoDirectIndex)
    }

    @Test
    fun vpnConfigDropsQuicThroughItsOwnBlackhole() {
        val config = JSONObject(
            XrayConfigFactory.buildVpn(
                node = testNode(),
                geoRoutingRegion = AppGeoRoutingRegion.China,
                globalProxyEnabled = false,
            ),
        )
        val outbounds = config.getJSONArray("outbounds")
        val protocols = (0 until outbounds.length()).map { outbounds.getJSONObject(it) }
            .associate { it.optString("tag") to it.optString("protocol") }
        assertEquals("blackhole", protocols["block"])
        assertEquals("blackhole", protocols[XrayConfigFactory.QUIC_FALLBACK_TAG])
        val rules = config.getJSONObject("routing").getJSONArray("rules")
        val quicToBlock = (0 until rules.length()).map { rules.getJSONObject(it) }.any {
            it.optString("outboundTag") == "block" && it.optString("port") == "443" && it.optString("network") == "udp"
        }
        assertTrue("QUIC drops should not count as rule blocks", !quicToBlock)
    }

    @Test
    fun foreignEncryptedDnsGoesThroughTheNodeFromChina() {
        val viaNode = { raw: String, region: AppGeoRoutingRegion ->
            val dns = com.mallocgfw.app.model.DnsInput.encryptedOf(raw)!!
            val config = JSONObject(
                XrayConfigFactory.buildVpn(
                    node = testNode(),
                    geoRoutingRegion = region,
                    dnsServer = XrayConfigFactory.ENCRYPTED_DNS_ADDRESS,
                    encryptedDns = dns,
                ),
            )
            val rules = config.getJSONObject("routing").getJSONArray("rules")
            (0 until rules.length()).map { rules.getJSONObject(it) }.firstOrNull {
                it.optString("outboundTag") == "proxy" && it.optString("port") == dns.port.toString() &&
                    (it.domainValues().contains("full:${dns.host}") || it.optJSONArray("ip")?.optString(0) == dns.host)
            }
        }
        assertTrue(viaNode("https://dns.google/dns-query", AppGeoRoutingRegion.China) != null)
        assertTrue(viaNode("tls://one.one.one.one", AppGeoRoutingRegion.China) != null)
        assertTrue(viaNode("https://1.1.1.1/dns-query", AppGeoRoutingRegion.China) != null)
        assertTrue(viaNode("https://dns.alidns.com/dns-query", AppGeoRoutingRegion.China) == null)
        assertTrue(viaNode("https://dns.google/dns-query", AppGeoRoutingRegion.English) == null)
    }

    @Test
    fun quicWithAKnownDomainIsDroppedBeforeEveryRuleThatUsesANode() {
        val rule = { target: com.mallocgfw.app.model.RuleTargetPolicy, domain: String ->
            com.mallocgfw.app.model.XrayRoutingRule(
                target = target,
                domainSuffixes = listOf(domain), fullDomains = emptyList(), domainKeywords = emptyList(),
                ipCidrs = emptyList(), ipCidrs6 = emptyList(),
            )
        }
        val build = { proxyQuic: Boolean, fallbackDirect: Boolean ->
            val config = JSONObject(
                XrayConfigFactory.buildVpn(
                    node = testNode(),
                    routingRules = listOf(
                        rule(com.mallocgfw.app.model.RuleTargetPolicy.Proxy, "proxied.example"),
                        rule(com.mallocgfw.app.model.RuleTargetPolicy.Direct, "direct.example"),
                    ),
                    geoRoutingRegion = AppGeoRoutingRegion.China,
                    globalProxyEnabled = false,
                    proxyQuicEnabled = proxyQuic,
                    fallbackDirect = fallbackDirect,
                ),
            )
            val rules = config.getJSONObject("routing").getJSONArray("rules")
            (0 until rules.length()).map { rules.getJSONObject(it) }
        }
        val isQuicDrop = { r: JSONObject ->
            r.optString("outboundTag") == XrayConfigFactory.QUIC_FALLBACK_TAG &&
                r.optString("network") == "udp" && r.optString("port") == "443"
        }

        val rules = build(false, false)
        val proxied = rules.indexOfFirst { it.optString("outboundTag") == "proxy" && it.domainValues().contains("domain:proxied.example") }
        val guard = rules[proxied - 1]
        assertTrue("QUIC to a proxied domain is dropped first", isQuicDrop(guard))
        assertEquals(listOf("domain:proxied.example"), guard.domainValues())
        val direct = rules.indexOfFirst { it.domainValues().contains("domain:direct.example") }
        assertTrue("direct rules keep their QUIC", !isQuicDrop(rules[direct - 1]))
        assertTrue("a proxy fallback drops QUIC first", isQuicDrop(rules[rules.size - 2]) && !rules[rules.size - 2].has("domain"))

        assertTrue("a direct fallback keeps QUIC", !isQuicDrop(build(false, true).let { it[it.size - 2] }))
        assertTrue(
            "QUIC through the proxy keeps only the Play drop",
            build(true, false).none { isQuicDrop(it) && !it.optString("ruleTag").startsWith("play") },
        )
    }

    @Test
    fun vpnConfigBlocksOnlyForeignQuicBeforeUserRules() {
        val config = JSONObject(
            XrayConfigFactory.buildVpn(
                node = testNode(),
                geoRoutingRegion = AppGeoRoutingRegion.China,
                globalProxyEnabled = false,
            ),
        )
        val rules = config.getJSONObject("routing").getJSONArray("rules")

        val udp443BlockIndex = rules.indexOfFirstRule { rule ->
            rule.optString("outboundTag") == XrayConfigFactory.QUIC_FALLBACK_TAG &&
                rule.optString("network") == "udp" &&
                rule.optString("port") == "443" &&
                rule.optJSONArray("domain") == null
        }
        val geoDirectIndex = rules.indexOfFirstRule { rule ->
            rule.optString("outboundTag") == "direct" &&
                rule.domainValues().contains("geosite:cn")
        }

        assertTrue("VPN should block foreign UDP/443", udp443BlockIndex >= 0)
        assertEquals(
            listOf("geoip:!cn"),
            rules.getJSONObject(udp443BlockIndex).ipValues(),
        )
        assertTrue("Foreign UDP/443 block should run before geo direct", udp443BlockIndex < geoDirectIndex)
    }

    @Test
    fun globalProxyVpnBlocksAllUdp443() {
        val config = JSONObject(
            XrayConfigFactory.buildVpn(
                node = testNode(),
                geoRoutingRegion = AppGeoRoutingRegion.China,
                globalProxyEnabled = true,
            ),
        )
        val rules = config.getJSONObject("routing").getJSONArray("rules")
        val udp443BlockIndex = rules.indexOfFirstRule { rule ->
            rule.optString("outboundTag") == XrayConfigFactory.QUIC_FALLBACK_TAG &&
                rule.optString("network") == "udp" &&
                rule.optString("port") == "443" &&
                rule.optJSONArray("domain") == null &&
                rule.optJSONArray("ip") == null
        }
        assertTrue("Global proxy should block every UDP/443", udp443BlockIndex >= 0)
    }

    @Test
    fun proxyQuicSettingKeepsOnlyThePlayQuicBlock() {
        val config = JSONObject(
            XrayConfigFactory.buildVpn(
                node = testNode(),
                geoRoutingRegion = AppGeoRoutingRegion.China,
                globalProxyEnabled = false,
                proxyQuicEnabled = true,
            ),
        )
        val rules = config.getJSONObject("routing").getJSONArray("rules")
        val generalUdp443BlockIndex = rules.indexOfFirstRule { rule ->
            rule.optString("outboundTag") == XrayConfigFactory.QUIC_FALLBACK_TAG &&
                rule.optString("port") == "443" &&
                rule.optJSONArray("domain") == null
        }
        val playUdp443BlockIndex = rules.indexOfFirstRule { rule ->
            rule.optString("outboundTag") == XrayConfigFactory.QUIC_FALLBACK_TAG &&
                rule.optString("port") == "443" &&
                rule.domainValues().contains("domain:play.googleapis.com")
        }
        assertTrue("Proxy QUIC should not block foreign UDP/443", generalUdp443BlockIndex < 0)
        assertTrue("Play QUIC should still fall back to TCP", playUdp443BlockIndex >= 0)
    }

    @Test
    fun customDnsServerIsHijackedIntoTheDnsModule() {
        // F1 (was customDnsServerAlwaysGoesDirect): port 53 is no longer
        // pinned direct — it is hijacked into the core DNS module through
        // dns-out, and the configured server is the module's direct side.
        val config = JSONObject(XrayConfigFactory.buildVpn(node = testNode(), dnsServer = "223.5.5.5"))
        val rules = config.getJSONObject("routing").getJSONArray("rules")
        val dnsRule = rules.getJSONObject(rules.indexOfFirstRule { it.optString("port") == "53" && !it.has("ip") })
        assertFalse(dnsRule.has("ip"))
        assertEquals("53", dnsRule.optString("port"))
        assertEquals("dns-out", dnsRule.optString("outboundTag"))
        val outbounds = config.getJSONArray("outbounds")
        assertTrue((0 until outbounds.length()).none { outbounds.getJSONObject(it).optString("tag") == "remote-dns-out" })
        val dnsOut = (0 until outbounds.length()).map { outbounds.getJSONObject(it) }.single { it.optString("tag") == "dns-out" }
        assertEquals("dns", dnsOut.optString("protocol"))
    }

    @Test
    fun remoteDnsGoesThroughTheDnsModule() {
        // F1 (was remoteDnsGoesOverTcpThroughTheProxy): the plain
        // DNS-over-TCP remote-dns-out outbound is gone; port 53 goes to
        // dns-out and the module's remote side leaves through the proxy.
        val config = JSONObject(XrayConfigFactory.buildVpn(node = testNode(), dnsServer = "1.1.1.1", dnsOverProxy = true))
        val rules = config.getJSONObject("routing").getJSONArray("rules")
        val dnsRule = rules.getJSONObject(rules.indexOfFirstRule { it.optString("port") == "53" && !it.has("ip") })
        assertEquals("dns-out", dnsRule.optString("outboundTag"))
        val outbounds = config.getJSONArray("outbounds")
        assertTrue((0 until outbounds.length()).none { outbounds.getJSONObject(it).optString("tag") == "remote-dns-out" })
        val moduleRule = (0 until rules.length()).map { rules.getJSONObject(it) }.single {
            it.optJSONArray("inboundTag")?.optString(0) == "dns-module"
        }
        assertEquals("proxy", moduleRule.optString("outboundTag"))
    }

    @Test
    fun remoteDohRunsThroughTheDnsModule() {
        // How the connect path now builds Remote mode (and the no-system-DNS
        // fallback of System mode): the built-in DoH at the module address.
        val config = JSONObject(
            XrayConfigFactory.buildVpn(
                node = testNode(),
                geoRoutingRegion = AppGeoRoutingRegion.China,
                dnsServer = XrayConfigFactory.ENCRYPTED_DNS_ADDRESS,
                encryptedDns = com.mallocgfw.app.model.DnsInput.remoteDoh,
            ),
        )
        val dns = config.getJSONObject("dns")
        assertEquals("https://cloudflare-dns.com:443/dns-query", dns.getJSONArray("servers").getString(0))
        assertEquals("UseIP", dns.getString("queryStrategy"))
        // F1: the encrypted section carries the bootstrap hosts too, so the
        // DoH provider name is pinned even before the module starts.
        assertEquals(
            "104.16.248.249",
            dns.getJSONObject("hosts").getJSONArray("cloudflare-dns.com").getString(0),
        )

        // F1: the hijack is port-only -- port 53 to ANY destination takes
        // dns-out (the core DNS module), the module's own address included.
        val rules = config.getJSONObject("routing").getJSONArray("rules")
        val pinned = rules.getJSONObject(
            rules.indexOfFirstRule { it.optString("port") == "53" && !it.has("ip") },
        )
        assertEquals("53", pinned.optString("port"))
        assertEquals("dns-out", pinned.optString("outboundTag"))

        val outbounds = config.getJSONArray("outbounds")
        assertTrue((0 until outbounds.length()).none { outbounds.getJSONObject(it).optString("tag") == "remote-dns-out" })
        assertTrue((0 until outbounds.length()).any { outbounds.getJSONObject(it).optString("tag") == "encrypted-dns-out" })

        // The DoH host name is a foreign encrypted host: from China its
        // connection is forced through the node, like a custom DoH value.
        val dohRule = rules.getJSONObject(
            rules.indexOfFirstRule {
                it.domainValues().contains("full:cloudflare-dns.com") && it.optString("port") == "443"
            },
        )
        assertEquals("proxy", dohRule.optString("outboundTag"))
    }

    @Test
    fun systemDnsRunsThroughTheDnsModule() {
        // F1 (was systemDnsStaysPlainAndDirect): System mode now generates
        // the dns section — the system DNS is the module's direct side —
        // and port 53 is hijacked to dns-out instead of pinned direct.
        val config = JSONObject(
            XrayConfigFactory.buildVpn(node = testNode(), geoRoutingRegion = AppGeoRoutingRegion.China, dnsServer = "192.168.1.1"),
        )
        val dns = config.getJSONObject("dns")
        assertEquals("dns-module", dns.getString("tag"))
        val servers = dns.getJSONArray("servers")
        val directSide = (0 until servers.length()).mapNotNull { servers.optJSONObject(it) }
            .single { it.optString("tag") == "domestic-dns" && it.dnsDomains().contains("geosite:private") }
        assertEquals("192.168.1.1", directSide.getString("address"))
        val rules = config.getJSONObject("routing").getJSONArray("rules")
        val pinned = rules.getJSONObject(rules.indexOfFirstRule { it.optString("port") == "53" && !it.has("ip") })
        assertEquals("53", pinned.optString("port"))
        assertEquals("dns-out", pinned.optString("outboundTag"))
    }

    @Test
    fun perAppNodeBecomesProcessRuleEvenInGlobalMode() {
        val appRule = com.mallocgfw.app.model.XrayRoutingRule(
            target = com.mallocgfw.app.model.RuleTargetPolicy.Proxy,
            domainSuffixes = emptyList(), fullDomains = emptyList(), domainKeywords = emptyList(),
            ipCidrs = emptyList(), ipCidrs6 = emptyList(),
            outboundTag = "app_0", priority = com.mallocgfw.app.model.PerAppRouting.PRIORITY, processes = listOf("10154"),
        )
        listOf(false, true).forEach { global ->
            val config = JSONObject(
                XrayConfigFactory.buildVpn(
                    node = testNode(),
                    routingRules = listOf(appRule),
                    globalProxyEnabled = global,
                    geoRoutingRegion = AppGeoRoutingRegion.China,
                ),
            )
            val rules = config.getJSONObject("routing").getJSONArray("rules")
            val index = rules.indexOfFirstRule {
                it.optJSONArray("process")?.optString(0) == "10154" && it.optString("outboundTag") != XrayConfigFactory.QUIC_FALLBACK_TAG
            }
            assertTrue("process rule missing (global=$global)", index >= 0)
            assertEquals("app_0", rules.getJSONObject(index).optString("outboundTag"))
        }
    }

    @Test
    fun perAppNodeOutranksUserRuleSourceWhateverTheListOrder() {
        val userRule = com.mallocgfw.app.model.XrayRoutingRule(
            target = com.mallocgfw.app.model.RuleTargetPolicy.Direct,
            domainSuffixes = listOf("example.com"), fullDomains = emptyList(), domainKeywords = emptyList(),
            ipCidrs = emptyList(), ipCidrs6 = emptyList(),
            priority = 2_000, // user rule source
        )
        val appRule = com.mallocgfw.app.model.XrayRoutingRule(
            target = com.mallocgfw.app.model.RuleTargetPolicy.Proxy,
            domainSuffixes = emptyList(), fullDomains = emptyList(), domainKeywords = emptyList(),
            ipCidrs = emptyList(), ipCidrs6 = emptyList(),
            outboundTag = "app_0", priority = com.mallocgfw.app.model.PerAppRouting.PRIORITY, processes = listOf("10154"),
        )
        val config = JSONObject(
            XrayConfigFactory.buildVpn(
                node = testNode(),
                routingRules = listOf(userRule, appRule),
                geoRoutingRegion = AppGeoRoutingRegion.China,
            ),
        )
        val rules = config.getJSONObject("routing").getJSONArray("rules")
        val appIndex = rules.indexOfFirstRule { it.optJSONArray("process")?.optString(0) == "10154" }
        val userIndex = rules.indexOfFirstRule { it.optJSONArray("domain")?.optString(0) == "domain:example.com" }
        assertTrue("both rules present", appIndex >= 0 && userIndex >= 0)
        assertTrue("per-app rule must come before the user rule", appIndex < userIndex)
    }

    @Test
    fun topPriorityRuleComesFirstAndSurvivesGlobalMode() {
        val topRule = com.mallocgfw.app.model.XrayRoutingRule(
            target = com.mallocgfw.app.model.RuleTargetPolicy.Direct,
            domainSuffixes = listOf("top.example"), fullDomains = emptyList(), domainKeywords = emptyList(),
            ipCidrs = emptyList(), ipCidrs6 = emptyList(),
            priority = com.mallocgfw.app.model.RuleSourceManager.TOP_RULE_PRIORITY,
        )
        val appRule = com.mallocgfw.app.model.XrayRoutingRule(
            target = com.mallocgfw.app.model.RuleTargetPolicy.Proxy,
            domainSuffixes = emptyList(), fullDomains = emptyList(), domainKeywords = emptyList(),
            ipCidrs = emptyList(), ipCidrs6 = emptyList(),
            outboundTag = "app_0", priority = com.mallocgfw.app.model.PerAppRouting.PRIORITY, processes = listOf("10154"),
        )
        val userRule = com.mallocgfw.app.model.XrayRoutingRule(
            target = com.mallocgfw.app.model.RuleTargetPolicy.Proxy,
            domainSuffixes = listOf("user.example"), fullDomains = emptyList(), domainKeywords = emptyList(),
            ipCidrs = emptyList(), ipCidrs6 = emptyList(),
            priority = com.mallocgfw.app.model.RuleSourceManager.USER_RULE_PRIORITY,
        )
        listOf(false, true).forEach { global ->
            val config = JSONObject(
                XrayConfigFactory.buildVpn(
                    node = testNode(),
                    routingRules = listOf(appRule, userRule, topRule),
                    globalProxyEnabled = global,
                    geoRoutingRegion = AppGeoRoutingRegion.China,
                ),
            )
            val rules = config.getJSONObject("routing").getJSONArray("rules")
            val topIndex = rules.indexOfFirstRule { it.optJSONArray("domain")?.optString(0) == "domain:top.example" }
            val appIndex = rules.indexOfFirstRule { it.optJSONArray("process")?.optString(0) == "10154" }
            val userIndex = rules.indexOfFirstRule { it.optJSONArray("domain")?.optString(0) == "domain:user.example" }
            assertTrue("top rule missing (global=$global)", topIndex >= 0)
            assertEquals("direct", rules.getJSONObject(topIndex).optString("outboundTag"))
            assertTrue("top rule must come before per-app (global=$global)", topIndex < appIndex)
            if (global) {
                assertTrue("user rules are skipped in global mode", userIndex < 0)
            } else {
                assertTrue("user rule below top rule", userIndex > topIndex)
            }
        }
    }

    @Test
    fun fallbackDirectSendsUnmatchedTrafficDirectInRuleModeOnly() {
        fun lastOutbound(global: Boolean, direct: Boolean): String {
            val config = JSONObject(
                XrayConfigFactory.buildVpn(
                    node = testNode(),
                    globalProxyEnabled = global,
                    fallbackDirect = direct,
                    geoRoutingRegion = AppGeoRoutingRegion.China,
                ),
            )
            val rules = config.getJSONObject("routing").getJSONArray("rules")
            return rules.getJSONObject(rules.length() - 1).getString("outboundTag")
        }
        assertEquals("proxy", lastOutbound(global = false, direct = false))
        assertEquals("direct", lastOutbound(global = false, direct = true))
        // Global mode means everything through the proxy.
        assertEquals("proxy", lastOutbound(global = true, direct = true))
        val standalone = JSONObject(XrayConfigFactory.build(node = testNode(), fallbackDirect = true))
        val rules = standalone.getJSONObject("routing").getJSONArray("rules")
        assertEquals("direct", rules.getJSONObject(rules.length() - 1).getString("outboundTag"))
    }

    @Test
    fun standaloneProxyDoesNotGloballyBlockUdp443() {
        val config = JSONObject(XrayConfigFactory.build(node = testNode()))
        val rules = config.getJSONObject("routing").getJSONArray("rules")

        val globalUdp443BlockIndex = rules.indexOfFirstRule { rule ->
            rule.optString("outboundTag") == XrayConfigFactory.QUIC_FALLBACK_TAG &&
                rule.optString("network") == "udp" &&
                rule.optString("port") == "443" &&
                rule.optJSONArray("domain") == null
        }

        assertTrue("Standalone proxy should preserve UDP/443", globalUdp443BlockIndex < 0)
    }

    private fun testNode(): ServerNode {
        return ServerNode(
            id = "node_test",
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
    }

    @Test
    fun homeSitesSwitchControlsTheRegionSiteList() {
        fun domains(region: AppGeoRoutingRegion, on: Boolean): List<String> {
            val rules = JSONObject(
                XrayConfigFactory.buildVpn(node = testNode(), geoRoutingRegion = region, homeSitesDirect = on),
            ).getJSONObject("routing").getJSONArray("rules")
            return List(rules.length()) { rules.getJSONObject(it) }.flatMap { it.domainValues() }
        }
        assertTrue(domains(AppGeoRoutingRegion.Russia, true).contains("geosite:category-ru"))
        assertTrue(domains(AppGeoRoutingRegion.Russia, false).none { it == "geosite:category-ru" })
        assertTrue(domains(AppGeoRoutingRegion.China, false).none { it == "geosite:cn" })
    }

    @Test
    fun remoteDnsModuleTrafficGoesThroughTheProxy() {
        // F1 (was remoteDnsForwardsEveryQueryThroughTheProxy): the
        // remote-dns-out forwarder is gone; what goes through the proxy now
        // is the DNS module's own remote side, pinned by inbound tag.
        val config = JSONObject(
            XrayConfigFactory.buildVpn(node = testNode(), dnsServer = "1.1.1.1", dnsOverProxy = true),
        )
        val outbounds = config.getJSONArray("outbounds")
        assertTrue(List(outbounds.length()) { outbounds.getJSONObject(it) }.none { it.optString("tag") == "remote-dns-out" })
        val rules = config.rules()
        val moduleRule = rules.single { it.optJSONArray("inboundTag")?.optString(0) == "dns-module" }
        assertEquals("proxy", moduleRule.optString("outboundTag"))
        val domesticRule = rules.single { it.optJSONArray("inboundTag")?.optString(0) == "domestic-dns" }
        assertEquals("direct", domesticRule.optString("outboundTag"))
        // The module split is ordered before the port-53 hijack, so the
        // module's own plain upstreams (port 53 themselves) never loop.
        val hijackIndex = rules.indexOfFirst { it.optString("port") == "53" && it.optString("outboundTag") == "dns-out" }
        assertTrue(rules.indexOf(moduleRule) < hijackIndex)
        assertTrue(rules.indexOf(domesticRule) < hijackIndex)
    }

    @Test
    fun encryptedDnsGoesToTheDnsModule() {
        val dot = com.mallocgfw.app.model.DnsInput.encryptedOf("tls://dns.google")!!
        val config = JSONObject(
            XrayConfigFactory.buildVpn(node = testNode(), dnsServer = XrayConfigFactory.ENCRYPTED_DNS_ADDRESS, encryptedDns = dot),
        )
        val dns = config.getJSONObject("dns")
        assertEquals("tcp://dns.google:853", dns.getJSONArray("servers").getString(0))
        val tag = dns.getString("tag")
        val outbounds = config.getJSONArray("outbounds")
        val byTag = List(outbounds.length()) { outbounds.getJSONObject(it) }.associateBy { it.optString("tag") }
        assertEquals("dns", byTag.getValue("encrypted-dns-out").getString("protocol"))
        val dotOut = byTag.getValue("dot-out")
        assertEquals("tls", dotOut.getJSONObject("streamSettings").getString("security"))
        assertEquals("dns.google", dotOut.getJSONObject("streamSettings").getJSONObject("tlsSettings").getString("serverName"))
        assertEquals("dot-loop", dotOut.getJSONObject("streamSettings").getJSONObject("sockopt").getString("dialerProxy"))
        assertEquals("loopback", byTag.getValue("dot-loop").getString("protocol"))
        val rules = config.getJSONObject("routing").getJSONArray("rules")
        val list = List(rules.length()) { rules.getJSONObject(it) }
        // F1: port 53 takes the unified dns-out hijack, not encrypted-dns-out.
        assertTrue(list.any { !it.has("ip") && it.optString("port") == "53" && it.optString("outboundTag") == "dns-out" })
        assertTrue(list.any { it.optJSONArray("inboundTag")?.getString(0) == tag && it.optString("port") == "853" && it.optString("outboundTag") == "dot-out" })

        val doh = com.mallocgfw.app.model.DnsInput.encryptedOf("https://dns.alidns.com/dns-query")!!
        val dohConfig = JSONObject(
            XrayConfigFactory.buildVpn(node = testNode(), dnsServer = XrayConfigFactory.ENCRYPTED_DNS_ADDRESS, encryptedDns = doh),
        )
        val dohOutbounds = dohConfig.getJSONArray("outbounds")
        assertTrue(List(dohOutbounds.length()) { dohOutbounds.getJSONObject(it).optString("tag") }.none { it == "dot-out" })
    }

    @Test
    fun dotForwardsEveryOtherQueryTypeOverTls() {
        val dot = com.mallocgfw.app.model.DnsInput.encryptedOf("tls://dns.google")!!
        assertTrue(XrayConfigFactory.encryptedDnsForwardsAllQueryTypes(dot))
        val config = JSONObject(
            XrayConfigFactory.buildVpn(node = testNode(), dnsServer = XrayConfigFactory.ENCRYPTED_DNS_ADDRESS, encryptedDns = dot),
        )
        val outbounds = config.getJSONArray("outbounds")
        val out = List(outbounds.length()) { outbounds.getJSONObject(it) }.single { it.optString("tag") == "encrypted-dns-out" }
        val settings = out.getJSONObject("settings")
        assertEquals("tcp", settings.getString("network"))
        assertEquals("dns.google", settings.getString("address"))
        assertEquals(853, settings.getInt("port"))
        // Forwarded queries take the same TLS outbound as the DNS module's.
        assertEquals("dot-out", out.getJSONObject("streamSettings").getJSONObject("sockopt").getString("dialerProxy"))
        val rules = settings.getJSONArray("rules")
        val actions = List(rules.length()) { rules.getJSONObject(it) }
        // A / AAAA first to the DNS module, everything else (HTTPS, TXT, SRV …) forwarded.
        assertEquals("hijack", actions.first().getString("action"))
        assertEquals("1,28", actions.first().getString("qType"))
        assertEquals("direct", actions.last().getString("action"))
        assertTrue(!actions.last().has("qType") && !actions.last().has("domain"))

        // DoH / DoQ can't forward raw queries: the outbound keeps Xray's defaults.
        listOf("https://dns.alidns.com/dns-query", "quic://dns.adguard-dns.com").forEach { raw ->
            val dns = com.mallocgfw.app.model.DnsInput.encryptedOf(raw)!!
            assertTrue(raw, !XrayConfigFactory.encryptedDnsForwardsAllQueryTypes(dns))
            val c = JSONObject(XrayConfigFactory.buildVpn(node = testNode(), dnsServer = XrayConfigFactory.ENCRYPTED_DNS_ADDRESS, encryptedDns = dns))
            val obs = c.getJSONArray("outbounds")
            val o = List(obs.length()) { obs.getJSONObject(it) }.single { it.optString("tag") == "encrypted-dns-out" }
            assertTrue(raw, !o.has("settings"))
        }
    }

    @Test
    fun overrideFragmentMergesIntoGeneratedVpnConfig() {
        val config = JSONObject(
            XrayConfigFactory.buildVpn(
                node = testNode(),
                geoRoutingRegion = AppGeoRoutingRegion.China,
                overrideJson = """{
                    "log": {"loglevel": "debug"},
                    "routing": {"rules": [{"type": "field", "domain": ["domain:example.com"], "outboundTag": "direct"}]}
                }""",
            ),
        )
        assertEquals("debug", config.getJSONObject("log").getString("loglevel"))
        val rules = config.getJSONObject("routing").getJSONArray("rules")
        // The override rule is first (first-match wins); the generated rules follow.
        assertEquals("direct", rules.getJSONObject(0).getString("outboundTag"))
        assertTrue(rules.getJSONObject(0).getJSONArray("domain").getString(0) == "domain:example.com")
        assertTrue(rules.length() > 1)
        // The final catch-all rule is still last.
        assertEquals("proxy", rules.getJSONObject(rules.length() - 1).getString("outboundTag"))
    }

    @Test
    fun invalidOverrideFallsBackToGeneratedConfig() {
        val base = JSONObject(XrayConfigFactory.buildVpn(node = testNode(), geoRoutingRegion = AppGeoRoutingRegion.China))
        val withBadOverride = JSONObject(
            XrayConfigFactory.buildVpn(
                node = testNode(),
                geoRoutingRegion = AppGeoRoutingRegion.China,
                overrideJson = """{"routing": {"rules": [{"type": "field"}]}}""",
            ),
        )
        assertEquals(normalizedConfig(base.toString()), normalizedConfig(withBadOverride.toString()))
        val withGarbage = JSONObject(
            XrayConfigFactory.buildVpn(
                node = testNode(),
                geoRoutingRegion = AppGeoRoutingRegion.China,
                overrideJson = "{not json",
            ),
        )
        assertEquals(normalizedConfig(base.toString()), normalizedConfig(withGarbage.toString()))
    }

    @Test
    fun emptyOverrideIsANoOp() {
        val base = JSONObject(XrayConfigFactory.buildVpn(node = testNode(), geoRoutingRegion = AppGeoRoutingRegion.China))
        val empty = JSONObject(
            XrayConfigFactory.buildVpn(node = testNode(), geoRoutingRegion = AppGeoRoutingRegion.China, overrideJson = ""),
        )
        assertEquals(normalizedConfig(base.toString()), normalizedConfig(empty.toString()))
    }

    // ---- F2 KeepTop ----

    private fun keepTopNode(id: String, name: String, frontId: String = "") =
        testNode().copy(id = id, name = name, preProxyNodeId = frontId)

    private fun keepTopConfig(vararg members: ServerNode) =
        KeepTopConfig(members = members.toList(), strategy = LoadBalanceStrategy.RoundRobin)

    private fun JSONObject.outbounds(): List<JSONObject> =
        List(getJSONArray("outbounds").length()) { getJSONArray("outbounds").getJSONObject(it) }

    private fun JSONObject.rules(): List<JSONObject> =
        List(getJSONObject("routing").getJSONArray("rules").length()) { getJSONObject("routing").getJSONArray("rules").getJSONObject(it) }

    @Test
    fun keepTopOffBuildIsByteIdentical() {
        // Off means off: explicit null builds exactly what omitting the
        // parameter builds (modulo the volatile local-proxy ports).
        val without = XrayConfigFactory.buildVpn(node = testNode(), geoRoutingRegion = AppGeoRoutingRegion.China)
        val withNull = XrayConfigFactory.buildVpn(node = testNode(), geoRoutingRegion = AppGeoRoutingRegion.China, keepTop = null)
        assertEquals(normalizedConfig(without), normalizedConfig(withNull))
        val config = JSONObject(withNull)
        assertTrue(!config.getJSONObject("routing").has("balancers"))
        assertTrue(config.outbounds().any { it.optString("tag") == "proxy" })
        assertTrue(config.outbounds().none { it.optString("tag").startsWith("keeptop-") })
    }

    @Test
    fun keepTopPoolBalancesAcrossMembersThroughTheProxyBalancer() {
        val members = listOf(keepTopNode("n0", "Node 0"), keepTopNode("n1", "Node 1"), keepTopNode("n2", "Node 2"))
        val config = JSONObject(
            XrayConfigFactory.buildVpn(
                node = members[0],
                availableServers = members,
                geoRoutingRegion = AppGeoRoutingRegion.China,
                keepTop = keepTopConfig(*members.toTypedArray()),
            ),
        )
        // No outbound is tagged "proxy" anymore; the balancer owns the tag.
        val tags = config.outbounds().map { it.optString("tag") }
        assertTrue(tags.containsAll(listOf("keeptop-0", "keeptop-1", "keeptop-2")))
        assertTrue(tags.none { it == "proxy" })
        val balancers = config.getJSONObject("routing").getJSONArray("balancers")
        assertEquals(1, balancers.length())
        val balancer = balancers.getJSONObject(0)
        assertEquals("proxy", balancer.getString("tag"))
        assertEquals(listOf("keeptop-0", "keeptop-1", "keeptop-2"), List(balancer.getJSONArray("selector").length()) { balancer.getJSONArray("selector").getString(it) })
        // Baseline §3 / R27: observatory-driven leastPing, with the pool
        // head as fallback (the observatory itself is asserted in
        // DnsLeakKeepTopHealthTest).
        assertEquals("leastPing", balancer.getJSONObject("strategy").getString("type"))
        assertEquals("keeptop-0", balancer.getString("fallbackTag"))
        // Every rule that used to send to the "proxy" outbound now points
        // at the balancer instead — final catch-all included.
        val rules = config.rules()
        assertTrue(rules.none { it.optString("outboundTag") == "proxy" })
        assertTrue(rules.any { it.optString("balancerTag") == "proxy" })
        assertEquals("proxy", rules.last().optString("balancerTag"))
        // The Play rule too (it is a proxy rule, not a direct one).
        assertTrue(rules.any { it.optString("balancerTag") == "proxy" && it.domainValues().contains("domain:play.googleapis.com") })
        // QUIC-drop copies point at the blackhole alone, never at the balancer.
        assertTrue(rules.filter { it.optString("outboundTag") == XrayConfigFactory.QUIC_FALLBACK_TAG }.none { it.has("balancerTag") })
    }

    @Test
    fun keepTopPoolMemberKeepsItsPreProxyChain() {
        val front = keepTopNode("front", "Front")
        val member = keepTopNode("n0", "Node 0", frontId = "front")
        val other = keepTopNode("n1", "Node 1")
        val config = JSONObject(
            XrayConfigFactory.buildVpn(
                node = member,
                availableServers = listOf(member, front, other),
                geoRoutingRegion = AppGeoRoutingRegion.China,
                keepTop = keepTopConfig(member, other),
            ),
        )
        val outbounds = config.outbounds()
        val byTag = outbounds.associateBy { it.optString("tag") }
        // The front hop is there, dialed through by its member — but its
        // tag starts with "pre_", so the "keeptop-0" selector can never
        // pick it up as a pool member (Xray selectors match by prefix).
        val frontTag = byTag.keys.single { it.startsWith("pre_") }
        assertEquals("freedom", byTag.getValue(frontTag).optString("protocol"))
        assertEquals(
            frontTag,
            byTag.getValue("keeptop-0").getJSONObject("streamSettings").getJSONObject("sockopt").getString("dialerProxy"),
        )
        assertTrue(outbounds.none { it.optString("tag").startsWith("keeptop-") && it.optString("tag") !in setOf("keeptop-0", "keeptop-1") })
    }

    @Test
    fun keepTopDnsModuleTrafficUsesTheBalancer() {
        // F1 (was keepTopRemoteDnsDialsThroughThePoolHead): remote DNS no
        // longer dials through the pool head via a dedicated outbound; the
        // DNS module's remote side is a routing rule, so — like every other
        // proxy rule — it targets the balancer while KeepTop runs.
        val members = listOf(keepTopNode("n0", "Node 0"), keepTopNode("n1", "Node 1"))
        val config = JSONObject(
            XrayConfigFactory.buildVpn(
                node = members[0],
                availableServers = members,
                geoRoutingRegion = AppGeoRoutingRegion.China,
                dnsServer = "1.1.1.1",
                dnsOverProxy = true,
                keepTop = keepTopConfig(*members.toTypedArray()),
            ),
        )
        assertTrue(config.outbounds().none { it.optString("tag") == "remote-dns-out" })
        val moduleRule = config.rules().single { it.optJSONArray("inboundTag")?.optString(0) == "dns-module" }
        assertEquals("proxy", moduleRule.optString("balancerTag"))
        assertFalse(moduleRule.has("outboundTag"))
    }

    // ---- F1: DNS data-plane rework ----

    @Test
    fun vpnConfigAlwaysCarriesTheDnsModuleSplit() {
        // No encryptedDns, no dnsServer: the dns section still exists, with
        // the sample's split and the 223.5.5.5 direct-side fallback.
        val config = JSONObject(
            XrayConfigFactory.buildVpn(node = testNode(), geoRoutingRegion = AppGeoRoutingRegion.China),
        )
        val dns = config.getJSONObject("dns")
        assertEquals("dns-module", dns.getString("tag"))
        assertTrue(dns.getBoolean("disableFallbackIfMatch"))
        assertFalse(dns.getBoolean("serveStale"))

        val hosts = dns.getJSONObject("hosts")
        assertEquals("104.16.248.249", hosts.getJSONArray("cloudflare-dns.com").getString(0))
        assertEquals("104.16.249.249", hosts.getJSONArray("cloudflare-dns.com").getString(1))
        assertEquals("8.8.8.8", hosts.getJSONArray("dns.google").getString(0))
        assertEquals("9.9.9.9", hosts.getJSONArray("dns.quad9.net").getString(0))
        assertEquals("223.5.5.5", hosts.getJSONArray("dns.alidns.com").getString(0))
        assertEquals("1.12.12.12", hosts.getJSONArray("doh.pub").getString(0))
        assertEquals("1.12.12.12", hosts.getJSONArray("dot.pub").getString(0))
        assertEquals("1.1.1.1", hosts.getJSONArray("one.one.one.one").getString(0))
        assertEquals("208.67.220.220", hosts.getJSONArray("dns.sse.cisco.com").getString(0))
        assertEquals("208.67.220.220", hosts.getJSONArray("dns.umbrella.com").getString(0))

        val servers = dns.getJSONArray("servers")
        assertEquals(6, servers.length())
        val google = servers.getJSONObject(0)
        assertEquals("https://cloudflare-dns.com/dns-query", google.getString("address"))
        assertEquals(listOf("geosite:google"), google.dnsDomains())
        assertTrue(google.getBoolean("finalQuery"))
        val privateDirect = servers.getJSONObject(1)
        assertEquals("223.5.5.5", privateDirect.getString("address"))
        assertEquals(listOf("geosite:private"), privateDirect.dnsDomains())
        assertEquals("domestic-dns", privateDirect.getString("tag"))
        assertTrue(privateDirect.getBoolean("skipFallback"))
        val domesticDomains = servers.getJSONObject(2)
        assertEquals(
            listOf("domain:alidns.com", "domain:doh.pub", "domain:dot.pub", "domain:360.cn", "domain:onedns.net"),
            domesticDomains.dnsDomains(),
        )
        assertEquals("domestic-dns", domesticDomains.getString("tag"))
        val cnDirect = servers.getJSONObject(3)
        assertEquals(listOf("geosite:cn"), cnDirect.dnsDomains())
        assertEquals(listOf("geoip:cn"), List(cnDirect.getJSONArray("expectIPs").length()) { cnDirect.getJSONArray("expectIPs").getString(it) })
        assertEquals("domestic-dns", cnDirect.getString("tag"))
        val cnRemote = servers.getJSONObject(4)
        assertEquals("https://cloudflare-dns.com/dns-query", cnRemote.getString("address"))
        assertEquals(listOf("geosite:cn"), cnRemote.dnsDomains())
        assertTrue(cnRemote.getBoolean("skipFallback"))
        assertEquals("https://cloudflare-dns.com/dns-query", servers.getString(5))
    }

    @Test
    fun nonChinaPlainDnsKeepsOnlyPrivateDirectAndRemote() {
        val config = JSONObject(
            XrayConfigFactory.buildVpn(node = testNode(), geoRoutingRegion = AppGeoRoutingRegion.English, dnsServer = "192.168.1.1"),
        )
        val servers = config.getJSONObject("dns").getJSONArray("servers")
        assertEquals(3, servers.length())
        assertEquals(listOf("geosite:google"), servers.getJSONObject(0).dnsDomains())
        assertEquals(listOf("geosite:private"), servers.getJSONObject(1).dnsDomains())
        assertEquals("192.168.1.1", servers.getJSONObject(1).getString("address"))
        assertEquals("https://cloudflare-dns.com/dns-query", servers.getString(2))
    }

    @Test
    fun customPlainDnsHasNoCloudflareFallback() {
        val domestic = JSONObject(
            XrayConfigFactory.buildVpn(
                node = testNode(),
                geoRoutingRegion = AppGeoRoutingRegion.China,
                dnsServer = "223.5.5.5",
                dnsCustomPlain = true,
            ),
        )
        val servers = domestic.getJSONObject("dns").getJSONArray("servers")
        assertEquals(2, servers.length())
        assertTrue(List(servers.length()) { servers.get(it).toString() }.none { it.contains("cloudflare") })
        assertEquals(listOf("geosite:private"), servers.getJSONObject(0).dnsDomains())
        assertEquals("domestic-dns", servers.getJSONObject(0).getString("tag"))
        // A domestic user server goes direct: its main entry carries the
        // domestic tag, not the proxied dns-module tag.
        assertEquals("223.5.5.5", servers.getJSONObject(1).getString("address"))
        assertEquals("domestic-dns", servers.getJSONObject(1).getString("tag"))

        val foreign = JSONObject(
            XrayConfigFactory.buildVpn(
                node = testNode(),
                geoRoutingRegion = AppGeoRoutingRegion.China,
                dnsServer = "8.8.8.8",
                dnsOverProxy = true,
                dnsCustomPlain = true,
            ),
        )
        val foreignServers = foreign.getJSONObject("dns").getJSONArray("servers")
        assertEquals(2, foreignServers.length())
        assertTrue(List(foreignServers.length()) { foreignServers.get(it).toString() }.none { it.contains("cloudflare") })
        assertEquals("dns-module", foreignServers.getJSONObject(1).getString("tag"))
    }

    @Test
    fun tunSniffingOverridesDestinationLocalInboundsStayRouteOnly() {
        // F1 / D2: only the TUN inbound lets the sniffed domain replace the
        // destination; the local http/socks inbounds keep routeOnly=true.
        val config = JSONObject(XrayConfigFactory.buildVpn(node = testNode()))
        val inbounds = config.getJSONArray("inbounds")
        val byTag = List(inbounds.length()) { inbounds.getJSONObject(it) }.associateBy { it.optString("tag") }
        assertFalse(byTag.getValue("tun-in").getJSONObject("sniffing").getBoolean("routeOnly"))
        assertTrue(byTag.getValue("app-socks-in").getJSONObject("sniffing").getBoolean("routeOnly"))
        assertTrue(byTag.getValue("speedtest-http-in").getJSONObject("sniffing").getBoolean("routeOnly"))
    }

    @Test
    fun keepTopPlainBuildBalancesToo() {
        // The standalone core (XrayCoreManager.start) gets the pool as well.
        val members = listOf(keepTopNode("n0", "Node 0"), keepTopNode("n1", "Node 1"))
        val config = JSONObject(
            XrayConfigFactory.build(
                node = members[0],
                availableServers = members,
                keepTop = keepTopConfig(*members.toTypedArray()),
            ),
        )
        assertTrue(config.getJSONObject("routing").has("balancers"))
        assertTrue(config.rules().any { it.optString("balancerTag") == "proxy" })
    }

    /**
     * buildVpn mints a fresh ephemeral local-proxy allocation (random ports +
     * random SOCKS/HTTP credentials) on every call, so two builds of the same
     * input differ in exactly those volatile fields. Normalize them away
     * before comparing configs; any structural difference still shows up.
     */
    private fun normalizedConfig(json: String): String {
        fun normalize(value: Any?): Any? = when (value) {
            is JSONObject -> JSONObject().apply {
                val keys = value.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    put(key, if (key in VOLATILE_KEYS) "<volatile>" else normalize(value.get(key)))
                }
            }
            is JSONArray -> JSONArray().apply {
                for (index in 0 until value.length()) put(normalize(value.get(index)))
            }
            else -> value
        }
        return normalize(JSONObject(json)).toString()
    }

    private val VOLATILE_KEYS = setOf("port", "pass", "user", "password")

    private fun JSONArray.indexOfFirstRule(predicate: (JSONObject) -> Boolean): Int {
        for (index in 0 until length()) {
            if (predicate(getJSONObject(index))) return index
        }
        return -1
    }

    private fun JSONObject.ipValues(): List<String> {
        val ips = optJSONArray("ip") ?: return emptyList()
        return List(ips.length()) { index -> ips.getString(index) }
    }

    private fun JSONObject.domainValues(): List<String> {
        val domains = optJSONArray("domain") ?: return emptyList()
        return List(domains.length()) { index -> domains.getString(index) }
    }

    /** DNS server entries name their domain list "domains" (routing rules use "domain"). */
    private fun JSONObject.dnsDomains(): List<String> {
        val domains = optJSONArray("domains") ?: return emptyList()
        return List(domains.length()) { index -> domains.getString(index) }
    }
}
