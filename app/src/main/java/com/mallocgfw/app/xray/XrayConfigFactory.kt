package com.mallocgfw.app.xray

import com.mallocgfw.app.model.DnsInput
import com.mallocgfw.app.model.ConfigOverride
import com.mallocgfw.app.model.KeepTopConfig
import com.mallocgfw.app.model.KeepTopPool
import com.mallocgfw.app.model.ManualNodeFactory
import com.mallocgfw.app.model.NodeCompatibility
import com.mallocgfw.app.model.NodeIncompatibleException
import com.mallocgfw.app.model.AppGeoRoutingRegion
import com.mallocgfw.app.model.AppLanguage
import com.mallocgfw.app.model.RuleSourceManager
import com.mallocgfw.app.model.RuleTargetPolicy
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.model.XrayNamedOutbound
import com.mallocgfw.app.model.XrayRoutingRule
import com.mallocgfw.app.model.DEFAULT_APP_VPN_MTU
import com.mallocgfw.app.model.DEFAULT_DELAY_TEST_URL
import com.mallocgfw.app.model.normalizedAppVpnMtu
import java.net.URI
import java.net.URLDecoder
import java.util.Base64
import java.util.Locale
import com.mallocgfw.app.stats.RuleTags
import org.json.JSONArray
import org.json.JSONObject
import com.mallocgfw.app.model.tr

object XrayConfigFactory {
    const val DEFAULT_VPN_MTU = DEFAULT_APP_VPN_MTU
    private const val SPEED_TEST_INBOUND_TAG = "speedtest-http-in"
    private const val APP_SOCKS_INBOUND_TAG = "app-socks-in"
    private const val MAGIC_DNS_OUTBOUND_TAG = "magic-dns-out"
    private const val REMOTE_DNS_OUTBOUND_TAG = "remote-dns-out"
    private const val MAGIC_DNS_PASSTHROUGH_TAG = "magic-dns-pass"
    /**
     * Encrypted DNS: the address Android is given (inside the tunnel's /30).
     * Queries to it are answered by Xray's DNS module, which asks the
     * DoH / DoT / DoQ server.
     */
    const val ENCRYPTED_DNS_ADDRESS = "172.19.0.2"
    private const val ENCRYPTED_DNS_OUTBOUND_TAG = "encrypted-dns-out"
    private const val DNS_MODULE_TAG = "dns-module"

    /**
     * Blackhole for QUIC dropped so apps fall back to TCP. Kept apart from
     * "block" so the stats tell it from traffic blocked by rules (ads, etc.).
     */
    const val QUIC_FALLBACK_TAG = "block-quic"

    /** Outbounds that don't go through a node, so their QUIC is left alone. */
    private val NOT_PROXY_OUTBOUNDS = setOf("direct", "block", QUIC_FALLBACK_TAG, "tailscale")
    private const val DOT_OUTBOUND_TAG = "dot-out"
    private const val DOT_LOOPBACK_TAG = "dot-loop"
    /** DNS-over-TLS port; third-party DoT on it is blocked, see [buildRoutingRules]. */
    private const val DOT_PORT = "853"

    /** Observatory subject selector: prefix-matches every KeepTop member tag. */
    private const val KEEP_TOP_SUBJECT_PREFIX = "keeptop-"

    /**
     * Well-known public resolver IPs (baseline §1). The leak guard does NOT
     * match on this list: ports 53 and 853 are pinned/blocked for EVERY
     * destination, so a resolver on this list is covered on the ports
     * resolver protocols use — plain DNS (53) by the pinned DNS rule, DoT
     * (853) by the block. The list exists so the coverage claim stays
     * testable: the unit tests simulate a packet to each of these IPs on
     * port 53 and assert it hits the pinned DNS rule, not the final rule,
     * even with fallbackDirect on (where the final rule goes direct).
     */
    val KNOWN_PUBLIC_RESOLVER_IPS = listOf(
        "1.1.1.1", "1.0.0.1", // Cloudflare
        "8.8.8.8", "8.8.4.4", // Google
        "9.9.9.9", "149.112.112.112", // Quad9
        "223.5.5.5", "223.6.6.6", // AliDNS
        "114.114.114.114", // 114DNS
        "180.76.76.76", // Baidu
        "94.140.14.14", // AdGuard
        "185.228.168.9", // CleanBrowsing
        "208.67.222.222", "208.67.220.220", // OpenDNS
    )
    /** Tailscale's resolver; also the DNS address the VPN advertises for MagicDNS. */
    const val TAILSCALE_RESOLVER = "100.100.100.100"
    private const val NXDOMAIN = 3
    private const val MAX_CHAIN_LENGTH = 8
    private val GOOGLE_PLAY_DOWNLOAD_DOMAINS = listOf(
        "android.clients.google.com",
        "google.com",
        "play.google.com",
        "play.googleapis.com",
        "googleapis.com",
        "gvt1.com",
        "gvt2.com",
        "gvt3.com",
        "ggpht.com",
        "googleusercontent.com",
        "googleusercontent.cn",
        "dl.google.com",
        "dl-ssl.google.com",
    )

    fun build(
        node: ServerNode,
        availableServers: List<ServerNode> = emptyList(),
        routingRules: List<XrayRoutingRule> = emptyList(),
        additionalOutbounds: List<XrayNamedOutbound> = emptyList(),
        logLevel: String = "warning",
        errorLogPath: String? = null,
        accessLogPath: String? = null,
        globalProxyEnabled: Boolean = false,
        geoRoutingRegion: AppGeoRoutingRegion = AppGeoRoutingRegion.defaultForLanguage(AppLanguage.System),
        homeSitesDirect: Boolean = true,
        tailscale: TailscaleRouting? = null,
        /** Rule mode: send traffic no rule matched direct instead of through the proxy. */
        fallbackDirect: Boolean = false,
        localProxy: LocalProxyAllocation = LocalProxyRuntime.current() ?: LocalProxyAllocation.ephemeral(),
        /**
         * KeepTop pool (F2): null runs exactly today's single-node config.
         * Non-null balances proxy traffic across [KeepTopConfig.members]
         * (head = the selected node) through a balancer that owns the
         * "proxy" tag; the members are tagged keeptop-0… instead.
         */
        keepTop: KeepTopConfig? = null,
        /**
         * Per-subscription config override (a3, ConfigOverride): a validated
         * JSON fragment merged into the generated config AFTER it is built.
         * Blank means none. The merge never throws and never corrupts the
         * base config — a bad fragment leaves it untouched.
         */
        overrideJson: String = "",
    ): String {
        return ConfigOverride.applyTo(
            JSONObject().apply {
            put(
                "log",
                JSONObject().apply {
                    put("loglevel", logLevel)
                    putOpt("error", errorLogPath)
                    putOpt("access", accessLogPath)
                },
            )
            put(
                "inbounds",
                JSONArray().apply {
                    put(socksInbound(localProxy.socks))
                    put(httpInbound(localProxy.http))
                },
            )
            put(
                "outbounds",
                JSONArray().apply {
                    keepTopOutbounds(node, availableServers, keepTop).forEach(::put)
                    additionalOutbounds.forEach { outbound ->
                        buildOutboundChain(outbound.node, outbound.tag, availableServers).forEach(::put)
                    }
                    tailscale?.let { put(tailscaleOutbound(it)) }
                    put(JSONObject().apply {
                        put("tag", "direct")
                        put("protocol", "freedom")
                    })
                    put(JSONObject().apply {
                        put("tag", "block")
                        put("protocol", "blackhole")
                    })
                    put(JSONObject().apply {
                        put("tag", QUIC_FALLBACK_TAG)
                        put("protocol", "blackhole")
                    })
                },
            )
            put(
                "routing",
                JSONObject().apply {
                    // AsIs: match domains literally, match IP rules only against
                    // IP-literal targets. Keeps routing predictable without
                    // requiring an in-config DNS section to drive IPIfNonMatch.
                    put("domainStrategy", "AsIs")
                    put(
                        "rules",
                        buildRoutingRules(
                            routingRules,
                            globalProxyEnabled = globalProxyEnabled,
                            geoRoutingRegion = geoRoutingRegion,
                            homeSitesDirect = homeSitesDirect,
                            tailscale = tailscale,
                            fallbackDirect = fallbackDirect,
                            proxyBalancerTag = keepTop?.let { KeepTopPool.BALANCER_TAG },
                        ),
                    )
                    keepTop?.let { put("balancers", keepTopBalancers(it)) }
                },
            )
            keepTop?.let { put("observatory", keepTopObservatory()) }
        }, overrideJson).toString(2)
    }

    fun buildVpn(
        node: ServerNode,
        availableServers: List<ServerNode> = emptyList(),
        routingRules: List<XrayRoutingRule> = emptyList(),
        additionalOutbounds: List<XrayNamedOutbound> = emptyList(),
        logLevel: String = "warning",
        errorLogPath: String? = null,
        accessLogPath: String? = null,
        vpnMtu: Int = DEFAULT_VPN_MTU,
        /** Real resolver ("host:port") when the tunnel advertises [TAILSCALE_RESOLVER] for MagicDNS. */
        magicDnsUpstream: String? = null,
        globalProxyEnabled: Boolean = false,
        geoRoutingRegion: AppGeoRoutingRegion = AppGeoRoutingRegion.defaultForLanguage(AppLanguage.System),
        homeSitesDirect: Boolean = true,
        tailscale: TailscaleRouting? = null,
        /** Let foreign QUIC go through the proxy (good for UDP nodes such as Hysteria2 and TUIC). */
        proxyQuicEnabled: Boolean = false,
        /** Rule mode: send traffic no rule matched direct instead of through the proxy. */
        fallbackDirect: Boolean = false,
        /** The DNS server Android was given (bare IP); its port-53 traffic is pinned, see [dnsRules]. */
        dnsServer: String? = null,
        /** Remote DNS: send it as DNS-over-TCP through the proxy, so nodes without UDP still resolve. */
        dnsOverProxy: Boolean = false,
        /** Encrypted custom DNS; [dnsServer] is then [ENCRYPTED_DNS_ADDRESS]. */
        encryptedDns: DnsInput.EncryptedDns? = null,
        localProxy: LocalProxyAllocation = LocalProxyRuntime.current() ?: LocalProxyAllocation.ephemeral(),
        /** KeepTop pool (F2): null runs exactly today's single-node config; see [build]. */
        keepTop: KeepTopConfig? = null,
        /**
         * Per-subscription config override (a3, ConfigOverride): a validated
         * JSON fragment merged into the generated config AFTER it is built.
         * Blank means none. The merge never throws and never corrupts the
         * base config — a bad fragment leaves it untouched.
         */
        overrideJson: String = "",
    ): String {
        val normalizedMtu = normalizedAppVpnMtu(vpnMtu)
        return ConfigOverride.applyTo(
            JSONObject().apply {
            put(
                "log",
                JSONObject().apply {
                    put("loglevel", logLevel)
                    putOpt("error", errorLogPath)
                    putOpt("access", accessLogPath)
                },
            )
            put(
                "inbounds",
                JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("tag", "tun-in")
                            put("protocol", "tun")
                            put("settings", JSONObject().apply {
                                put("name", "xray0")
                                put("MTU", normalizedMtu)
                            })
                            put("sniffing", sniffing())
                        },
                    )
                    put(httpInbound(localProxy.http, SPEED_TEST_INBOUND_TAG))
                    put(socksInbound(localProxy.socks, APP_SOCKS_INBOUND_TAG))
                },
            )
            put(
                "outbounds",
                JSONArray().apply {
                    keepTopOutbounds(node, availableServers, keepTop).forEach(::put)
                    additionalOutbounds.forEach { outbound ->
                        buildOutboundChain(outbound.node, outbound.tag, availableServers).forEach(::put)
                    }
                    tailscale?.let { put(tailscaleOutbound(it)) }
                    magicDnsUpstream?.let { upstream -> magicDnsOutbounds(upstream, tailscale).forEach(::put) }
                    if (dnsServer != null && dnsOverProxy) {
                        // dialerProxy names an outbound, never the balancer:
                        // remote DNS goes through the pool head (the
                        // selected node) when KeepTop runs.
                        val via = if (tailscale?.routeAllTraffic == true) "tailscale"
                            else keepTop?.let { KeepTopPool.memberTag(0) } ?: "proxy"
                        put(remoteDnsOutbound(dnsServer, via))
                    }
                    encryptedDns?.let { dns ->
                        val magicDnsHosts = tailscale?.takeIf { magicDnsUpstream != null && it.resolvesMagicDns }
                        encryptedDnsOutbounds(dns, magicDnsHosts).forEach(::put)
                    }
                    put(JSONObject().apply {
                        put("tag", "direct")
                        put("protocol", "freedom")
                    })
                    put(JSONObject().apply {
                        put("tag", "block")
                        put("protocol", "blackhole")
                    })
                    put(JSONObject().apply {
                        put("tag", QUIC_FALLBACK_TAG)
                        put("protocol", "blackhole")
                    })
                },
            )
            put(
                "routing",
                JSONObject().apply {
                    // AsIs: match domains literally, match IP rules only against
                    // IP-literal targets. Keeps routing predictable without
                    // requiring an in-config DNS section to drive IPIfNonMatch.
                    put("domainStrategy", "AsIs")
                    put(
                        "rules",
                        buildRoutingRules(
                            routingRules,
                            forceSpeedTestToProxy = true,
                            forceUdp443Fallback = true,
                            blockForeignUdp443 = !proxyQuicEnabled,
                            globalProxyEnabled = globalProxyEnabled,
                            geoRoutingRegion = geoRoutingRegion,
                            homeSitesDirect = homeSitesDirect,
                            tailscale = tailscale,
                            magicDns = magicDnsUpstream != null,
                            dnsServer = dnsServer,
                            dnsOverProxy = dnsOverProxy,
                            encryptedDns = encryptedDns,
                            fallbackDirect = fallbackDirect,
                            proxyBalancerTag = keepTop?.let { KeepTopPool.BALANCER_TAG },
                            dnsLeakGuard = true,
                        ),
                    )
                    keepTop?.let { put("balancers", keepTopBalancers(it)) }
                },
            )
            keepTop?.let { put("observatory", keepTopObservatory()) }
            val magicDnsHosts = tailscale?.takeIf { magicDnsUpstream != null && it.resolvesMagicDns }
            when {
                encryptedDns != null -> put("dns", encryptedDnsSettings(encryptedDns, magicDnsHosts))
                magicDnsHosts != null -> put("dns", magicDnsSettings(magicDnsHosts))
            }
        }, overrideJson).toString(2)
    }

    private fun buildRoutingRules(
        routingRules: List<XrayRoutingRule>,
        forceSpeedTestToProxy: Boolean = false,
        forceUdp443Fallback: Boolean = false,
        blockForeignUdp443: Boolean = forceUdp443Fallback,
        globalProxyEnabled: Boolean = false,
        geoRoutingRegion: AppGeoRoutingRegion = AppGeoRoutingRegion.defaultForLanguage(AppLanguage.System),
        homeSitesDirect: Boolean = true,
        tailscale: TailscaleRouting? = null,
        magicDns: Boolean = false,
        dnsServer: String? = null,
        dnsOverProxy: Boolean = false,
        encryptedDns: DnsInput.EncryptedDns? = null,
        fallbackDirect: Boolean = false,
        /**
         * KeepTop (F2): when non-null, traffic that would go to the "proxy"
         * outbound goes to this balancer instead (rules use `balancerTag`,
         * never `outboundTag` — Xray resolves a balancer only through
         * `balancerTag`). Null keeps every rule exactly as before.
         */
        proxyBalancerTag: String? = null,
        /**
         * VPN mode only: block third-party DNS-over-TLS (port 853) before
         * the user rules, so an app can't bypass the tunnel's DNS by
         * speaking DoT to its own resolver (baseline §1). The local-proxy
         * build leaves port 853 alone — its traffic is whatever the user
         * pointed at the SOCKS port on purpose.
         */
        dnsLeakGuard: Boolean = false,
    ): JSONArray {
        val rules = JSONArray()

        if (magicDns) {
            // System DNS (sent to the advertised resolver address) passes the
            // MagicDNS filter first; see magicDnsOutbounds. Apps that use their
            // own resolver are not touched. Only tun-in, so queries handed back
            // through the loopback are routed normally instead of looping.
            rules.put(
                JSONObject().apply {
                    put("type", "field")
                    put("ruleTag", RuleTags.tag(RuleTags.Kind.Dns, "MagicDNS"))
                    put("inboundTag", JSONArray().put("tun-in"))
                    put("ip", JSONArray().put(TAILSCALE_RESOLVER))
                    put("port", "53")
                    put("outboundTag", MAGIC_DNS_OUTBOUND_TAG)
                },
            )
        }

        if (dnsServer != null) {
            // DNS must not depend on the normal rules: routed through a node
            // without UDP, every lookup would fail. System / custom DNS go
            // direct; remote DNS becomes TCP through the proxy.
            //
            // Baseline §1: the pin is port-only, not "the configured server
            // IP + port 53" as before. Port 53 to ANY destination takes the
            // same target, so an app querying a resolver of its own choosing
            // (a public resolver from KNOWN_PUBLIC_RESOLVER_IPS, say) can't
            // slip past the pin into the user rules or — with fallbackDirect
            // on — the direct final rule. The old ip+port rule is subsumed
            // by this one and was merged into it.
            //
            // No loop: the pin's targets never re-enter routing as fresh
            // port-53 traffic. "direct" dials the resolver itself; the two
            // dns outbounds dial through sockopt.dialerProxy (a direct
            // outbound dial, not a routed connection) or hand queries to
            // the DNS module, whose own upstream connections leave on
            // 443 (DoH), on the DoT port below, or +local (DoQ) — never on
            // port 53. MagicDNS is unaffected: its rule above still claims
            // tun-in queries to the advertised resolver first, and queries
            // handed back through the MagicDNS loopback are addressed to
            // the real resolver, which this pin sends exactly where the old
            // ip+port rule sent it (same target selection).
            rules.put(
                JSONObject().apply {
                    put("type", "field")
                    put("ruleTag", RuleTags.tag(RuleTags.Kind.Dns))
                    put("port", "53")
                    put(
                        "outboundTag",
                        when {
                            encryptedDns != null -> ENCRYPTED_DNS_OUTBOUND_TAG
                            dnsOverProxy -> REMOTE_DNS_OUTBOUND_TAG
                            else -> "direct"
                        },
                    )
                },
            )
        }

        if (encryptedDns?.kind == DnsInput.EncryptedDns.Kind.DoT) {
            // The DNS module sends DoT queries as plain DNS-over-TCP; this
            // outbound adds the TLS, then hands the connection back to routing
            // (see encryptedDnsOutbounds), so the server goes direct or
            // through the proxy like any other site.
            rules.put(
                JSONObject().apply {
                    put("type", "field")
                    put("ruleTag", RuleTags.tag(RuleTags.Kind.Dns, "DoT"))
                    put("inboundTag", JSONArray().put(DNS_MODULE_TAG))
                    put("network", "tcp")
                    put("port", encryptedDns.port.toString())
                    put("outboundTag", DOT_OUTBOUND_TAG)
                },
            )
        }

        if (encryptedDns != null &&
            encryptedDns.kind != DnsInput.EncryptedDns.Kind.DoQ &&
            DnsInput.needsProxy(encryptedDns.host, geoRoutingRegion)
        ) {
            // A foreign DoH / DoT server can't be reached directly from China:
            // it goes through the node whatever the rules say. (DoQ can't: Xray
            // only sends it directly.)
            val host = encryptedDns.host
            val isIp = host.contains(':') || host.matches(Regex("""\d{1,3}(\.\d{1,3}){3}"""))
            rules.put(
                JSONObject().apply {
                    put("type", "field")
                    put("ruleTag", RuleTags.tag(RuleTags.Kind.Dns, encryptedDns.label))
                    if (isIp) put("ip", JSONArray().put(host)) else put("domain", JSONArray().put("full:$host"))
                    put("network", "tcp")
                    put("port", encryptedDns.port.toString())
                    if (tailscale?.routeAllTraffic == true) put("outboundTag", "tailscale")
                    else putRoutingTarget("proxy", proxyBalancerTag)
                },
            )
        }

        if (encryptedDns?.kind == DnsInput.EncryptedDns.Kind.DoT) {
            // The app's OWN DoT, coming back from the dot-out loopback: the
            // TLS outbound hands its connection back to routing (inboundTag
            // dot-loop) so the server is reached like any other site. The
            // foreign-server rule above already claimed it when the server
            // must go through the node; what remains is the direct case.
            // This rule must stay above the port-853 block below, or the
            // block would kill the configured DoT whenever it runs on the
            // standard port. The DNS module's own DoT connections never
            // reach either rule: the DoT loopback rule (inboundTag
            // dns-module) above claims them first.
            rules.put(
                JSONObject().apply {
                    put("type", "field")
                    put("ruleTag", RuleTags.tag(RuleTags.Kind.Dns, "DoT-loop"))
                    put("inboundTag", JSONArray().put(DOT_LOOPBACK_TAG))
                    put("network", "tcp")
                    put("port", encryptedDns.port.toString())
                    put("outboundTag", if (tailscale?.routeAllTraffic == true) "tailscale" else "direct")
                },
            )
        }

        if (dnsLeakGuard) {
            // Baseline §1: third-party DNS-over-TLS is a leak channel — an
            // app doing its own DoT bypasses the tunnel DNS entirely — so
            // port 853 is blackholed before the user rules. The core's
            // "block" outbound is the blackhole (QUIC_FALLBACK_TAG is the
            // UDP/443-only one and stays dedicated to it). The app's own
            // encrypted DNS is not hit: a configured DoT is claimed by the
            // two rules above (module traffic by inboundTag, loopback
            // traffic by inboundTag), and a configured DoQ never enters
            // routing at all (its server is quic+local, dialed directly).
            rules.put(
                JSONObject().apply {
                    put("type", "field")
                    put("ruleTag", RuleTags.tag(RuleTags.Kind.Dns, "DoT-block"))
                    put("port", DOT_PORT)
                    put("outboundTag", "block")
                },
            )
        }

        if (forceSpeedTestToProxy) {
            rules.put(
                JSONObject().apply {
                    put("type", "field")
                    put("ruleTag", RuleTags.tag(RuleTags.Kind.Internal))
                    put("inboundTag", JSONArray().apply {
                        put(SPEED_TEST_INBOUND_TAG)
                        put(APP_SOCKS_INBOUND_TAG)
                    })
                    putRoutingTarget("proxy", proxyBalancerTag)
                },
            )
        }

        addGooglePlayDownloadRules(
            rules = rules,
            forceUdp443Fallback = forceUdp443Fallback,
            proxyBalancerTag = proxyBalancerTag,
        )

        tailscale?.let { config ->
            // This must remain above user, geoip:private, and global fallback
            // rules. It is the embedded equivalent of Shadowrocket's
            // TAILSCALE policy target.
            rules.put(
                JSONObject().apply {
                    put("type", "field")
                    put("ruleTag", RuleTags.tag(RuleTags.Kind.Tailscale))
                    put("domain", JSONArray().put("domain:ts.net"))
                    put("outboundTag", "tailscale")
                },
            )
            rules.put(
                JSONObject().apply {
                    put("type", "field")
                    put("ruleTag", RuleTags.tag(RuleTags.Kind.Tailscale))
                    put(
                        "ip",
                        JSONArray().apply {
                            put("100.64.0.0/10")
                            put("fd7a:115c:a1e0::/48")
                            config.subnetRoutes.forEach(::put)
                        },
                    )
                    put("outboundTag", "tailscale")
                },
            )
        }

        if (blockForeignUdp443) {
            // QUIC to the proxy is dropped so apps fall back to TCP (QUIC
            // sniffing is best-effort, so this also covers Play downloads
            // whose domain was not extracted). QUIC to the home region (WeChat
            // images and videos, for example) is left to the direct rules.
            rules.put(
                JSONObject().apply {
                    put("type", "field")
                    put("ruleTag", RuleTags.tag(RuleTags.Kind.Quic))
                    put("network", "udp")
                    put("port", "443")
                    if (!globalProxyEnabled) {
                        put("ip", JSONArray().put("geoip:!${geoRoutingRegion.geoipCode}"))
                    }
                    put("outboundTag", QUIC_FALLBACK_TAG)
                },
            )
        }

        // The rule above only sees IP targets. Once sniffing has found a
        // QUIC connection's domain, the target is that domain, so every rule
        // that sends traffic to a node first drops its QUIC: otherwise it goes
        // through the proxy whatever the setting says. (Global mode already
        // dropped all of it above.)
        val dropProxiedQuic = blockForeignUdp443 && !globalProxyEnabled
        fun putRule(rule: JSONObject) {
            val outbound = rule.optString("outboundTag")
            if (dropProxiedQuic && outbound !in NOT_PROXY_OUTBOUNDS) {
                rules.put(
                    JSONObject(rule.toString()).apply {
                        put("ruleTag", RuleTags.tag(RuleTags.Kind.Quic))
                        put("network", "udp")
                        put("port", "443")
                        // A balancer rule carries balancerTag, not
                        // outboundTag: drop it here so the copy points at
                        // the QUIC blackhole alone (Xray's conf build lets
                        // outboundTag win over balancerTag, but a rule with
                        // both is a trap for the next reader).
                        remove("balancerTag")
                        put("outboundTag", QUIC_FALLBACK_TAG)
                    },
                )
            }
            rules.put(rule)
        }

        // Global mode skips rule sources and media routing, but an app's own node
        // and the top-priority rules still apply.
        val effectiveRoutingRules = if (globalProxyEnabled) {
            routingRules.filter { it.processes.isNotEmpty() || it.priority >= RuleSourceManager.TOP_RULE_PRIORITY }
        } else {
            routingRules
        }

        effectiveRoutingRules
            .withIndex()
            .sortedWith(
                compareByDescending<IndexedValue<XrayRoutingRule>> { it.value.priority }
                    .thenBy { it.index },
            )
            .forEach { indexedRule ->
                val rule = indexedRule.value
                val outboundTag = rule.outboundTag ?: when (rule.target) {
                    RuleTargetPolicy.Direct -> "direct"
                    RuleTargetPolicy.Proxy -> "proxy"
                    RuleTargetPolicy.Block -> "block"
                }
                if (rule.processes.isNotEmpty()) {
                    // Per-app node: Xray asks Android which app owns each connection.
                    putRule(
                        JSONObject().apply {
                            put("type", "field")
                            rule.ruleTag?.let { put("ruleTag", it) }
                            put("process", JSONArray(rule.processes))
                            putRoutingTarget(outboundTag, proxyBalancerTag)
                        },
                    )
                }
                val domains = JSONArray().apply {
                    rule.domainSuffixes.forEach { put("domain:$it") }
                    rule.fullDomains.forEach { put("full:$it") }
                    rule.domainKeywords.forEach { put("keyword:$it") }
                    rule.domainRegexes.forEach { put("regexp:$it") }
                }
                if (domains.length() > 0) {
                    putRule(
                        JSONObject().apply {
                            put("type", "field")
                            rule.ruleTag?.let { put("ruleTag", it) }
                            put("domain", domains)
                            putRoutingTarget(outboundTag, proxyBalancerTag)
                        },
                    )
                }
                val ips = JSONArray().apply {
                    rule.ipCidrs.forEach(::put)
                    rule.ipCidrs6.forEach(::put)
                }
                if (ips.length() > 0) {
                    putRule(
                        JSONObject().apply {
                            put("type", "field")
                            rule.ruleTag?.let { put("ruleTag", it) }
                            put("ip", ips)
                            putRoutingTarget(outboundTag, proxyBalancerTag)
                        },
                    )
                }
            }

        // Keep private-network traffic direct after explicit user and service
        // rules have had a chance to match.
        rules.put(
            JSONObject().apply {
                put("type", "field")
                put("ruleTag", RuleTags.tag(RuleTags.Kind.Private))
                put("ip", JSONArray().apply {
                    put("geoip:private")
                })
                put("outboundTag", "direct")
            },
        )

        if (!globalProxyEnabled) {
            // The region's site list follows the built-in home-sites switch.
            geoRoutingRegion.geositeCode?.takeIf { homeSitesDirect }?.let { geositeCode ->
                rules.put(
                    JSONObject().apply {
                        put("type", "field")
                        put("ruleTag", RuleTags.tag(RuleTags.Kind.HomeSites))
                        put("domain", JSONArray().apply {
                            put("geosite:$geositeCode")
                        })
                        put("outboundTag", "direct")
                    },
                )
            }
            rules.put(
                JSONObject().apply {
                    put("type", "field")
                    put("ruleTag", RuleTags.tag(RuleTags.Kind.HomeIp))
                    put("ip", JSONArray().apply {
                        put("geoip:${geoRoutingRegion.geoipCode}")
                    })
                    put("outboundTag", "direct")
                },
            )
        }

        // Explicit fallback so the default outbound never depends on the order
        // of the outbounds array (streaming/pre-proxy chains can re-order it).
        putRule(
            JSONObject().apply {
                put("type", "field")
                put("ruleTag", RuleTags.tag(RuleTags.Kind.Final))
                put("network", "tcp,udp")
                when {
                    tailscale?.routeAllTraffic == true -> put("outboundTag", "tailscale")
                    // Global mode means everything through the proxy.
                    fallbackDirect && !globalProxyEnabled -> put("outboundTag", "direct")
                    else -> putRoutingTarget("proxy", proxyBalancerTag)
                }
            },
        )

        RuleTags.makeUnique(rules)
        return rules
    }

    /**
     * MagicDNS inside the VPN. Android sends all DNS to one server and has no
     * split DNS, so tunnel DNS goes through Xray's `dns` outbound:
     * - peer names under the tailnet suffix are hijacked and answered by the DNS
     *   module ([magicDnsSettings]); other names under the suffix get NXDOMAIN;
     * - every other query is forwarded untouched. Its dialer is a loopback that
     *   hands the query back to routing, so it takes exactly the path it took
     *   without MagicDNS (private resolver direct, remote resolver via proxy, …).
     */
    /** Forwards DNS queries to [server] over TCP through [via] (the proxy), whatever the node's UDP support. */
    private fun remoteDnsOutbound(server: String, via: String) = JSONObject().apply {
        put("tag", REMOTE_DNS_OUTBOUND_TAG)
        put("protocol", "dns")
        put(
            "settings",
            JSONObject().apply {
                put("network", "tcp")
                put("address", server)
                put("port", 53)
                // Forward every query. Without this rule the dns outbound
                // answers A/AAAA itself with Xray's built-in resolver (which
                // has no servers on Android, so lookups fail) and rejects the rest.
                put("rules", JSONArray().put(JSONObject().put("action", "direct")))
            },
        )
        put("streamSettings", JSONObject().put("sockopt", JSONObject().put("dialerProxy", via)))
    }

    private fun magicDnsOutbounds(upstream: String, tailscale: TailscaleRouting?): List<JSONObject> {
        val (upstreamHost, upstreamPort) = splitHostPort(upstream)
        val rules = JSONArray()
        tailscale?.takeIf { it.resolvesMagicDns }?.let { config ->
            if (config.magicDnsHosts.isNotEmpty()) {
                rules.put(
                    JSONObject()
                        .put("action", "hijack")
                        .put("domain", JSONArray(config.magicDnsHosts.keys.map { "full:$it" })),
                )
            }
            // Other names in the tailnet do not exist: answer at once instead of
            // leaking them to the regular resolver.
            rules.put(
                JSONObject()
                    .put("action", "return")
                    .put("rCode", NXDOMAIN)
                    .put("domain", JSONArray().put("domain:${config.magicDnsSuffix}")),
            )
        }
        rules.put(JSONObject().put("action", "direct"))
        return listOf(
            JSONObject().apply {
                put("tag", MAGIC_DNS_OUTBOUND_TAG)
                put("protocol", "dns")
                put(
                    "settings",
                    JSONObject().apply {
                        // Passed-on queries go to the real resolver, not the advertised address.
                        put("address", upstreamHost)
                        put("port", upstreamPort)
                        put("rules", rules)
                    },
                )
                put(
                    "streamSettings",
                    JSONObject().put("sockopt", JSONObject().put("dialerProxy", MAGIC_DNS_PASSTHROUGH_TAG)),
                )
            },
            JSONObject().apply {
                put("tag", MAGIC_DNS_PASSTHROUGH_TAG)
                put("protocol", "loopback")
                put("settings", JSONObject().put("inboundTag", MAGIC_DNS_PASSTHROUGH_TAG))
            },
        )
    }

    /** "1.2.3.4:53" / "[2001:db8::1]:53" / "1.2.3.4" → host and port. */
    private fun splitHostPort(value: String): Pair<String, Int> {
        val trimmed = value.trim()
        return if (trimmed.startsWith("[")) {
            trimmed.substringAfter('[').substringBefore(']') to
                (trimmed.substringAfter("]:", "").toIntOrNull() ?: 53)
        } else if (trimmed.count { it == ':' } == 1) {
            trimmed.substringBefore(':') to (trimmed.substringAfter(':').toIntOrNull() ?: 53)
        } else {
            trimmed to 53
        }
    }

    /**
     * Peer names come from the Tailscale status; static hosts answer every record
     * type themselves (no AAAA for a v4-only peer gives an empty answer), so the
     * DNS module needs no upstream. Asking 100.100.100.100 over the tailnet
     * instead was tried: the userspace node does not serve it to SOCKS clients
     * and every lookup waited for timeouts.
     */
    /**
     * Xray's DNS module for encrypted DNS. DoH and DoT queries are routed like
     * other traffic (a domestic server goes direct, a foreign one through the
     * proxy); DoQ is always dialed directly (Xray only supports it that way).
     * With MagicDNS on, tailnet names are answered here too.
     */
    private fun encryptedDnsSettings(dns: DnsInput.EncryptedDns, magicDns: TailscaleRouting?): JSONObject =
        JSONObject().apply {
            put("tag", DNS_MODULE_TAG)
            put("servers", JSONArray().put(dns.xrayServer))
            put("queryStrategy", "UseIP")
            magicDns?.let { config ->
                put(
                    "hosts",
                    JSONObject().apply {
                        config.magicDnsHosts.forEach { (name, addresses) -> put("full:$name", JSONArray(addresses)) }
                    },
                )
            }
        }

    /**
     * The dns outbound answers A/AAAA from the DNS module. Xray's DNS module
     * only resolves addresses, so other query types (HTTPS, SVCB, TXT, SRV, MX …)
     * can't go through it:
     * - DoT: they are forwarded as they are, as DNS-over-TCP through the same
     *   TLS outbound the module uses, so every type gets a real, encrypted answer;
     * - DoH / DoQ: Xray has no transport to forward a raw query over them, so
     *   they get an empty answer (the settings screen says so).
     * DoT adds a TLS outbound that dials through a loopback back into routing.
     */
    fun encryptedDnsForwardsAllQueryTypes(dns: DnsInput.EncryptedDns): Boolean =
        dns.kind == DnsInput.EncryptedDns.Kind.DoT

    private fun encryptedDnsOutbounds(dns: DnsInput.EncryptedDns, magicDns: TailscaleRouting?): List<JSONObject> = buildList {
        add(
            JSONObject().apply {
                put("tag", ENCRYPTED_DNS_OUTBOUND_TAG)
                put("protocol", "dns")
                if (encryptedDnsForwardsAllQueryTypes(dns)) {
                    put(
                        "settings",
                        JSONObject().apply {
                            put("network", "tcp")
                            put("address", dns.host)
                            put("port", dns.port)
                            put(
                                "rules",
                                JSONArray().apply {
                                    // A / AAAA: the DNS module (caching, MagicDNS hosts).
                                    put(JSONObject().put("action", "hijack").put("qType", "1,28"))
                                    // Tailnet names stay inside: no other records, no leak to the server.
                                    magicDns?.let { config ->
                                        put(
                                            JSONObject()
                                                .put("action", "return")
                                                .put("domain", JSONArray().put("domain:${config.magicDnsSuffix}")),
                                        )
                                    }
                                    put(JSONObject().put("action", "direct"))
                                },
                            )
                        },
                    )
                    put("streamSettings", JSONObject().put("sockopt", JSONObject().put("dialerProxy", DOT_OUTBOUND_TAG)))
                }
            },
        )
        if (dns.kind == DnsInput.EncryptedDns.Kind.DoT) {
            add(
                JSONObject().apply {
                    put("tag", DOT_OUTBOUND_TAG)
                    put("protocol", "freedom")
                    put(
                        "streamSettings",
                        JSONObject().apply {
                            put("security", "tls")
                            put("tlsSettings", JSONObject().put("serverName", dns.host))
                            put("sockopt", JSONObject().put("dialerProxy", DOT_LOOPBACK_TAG))
                        },
                    )
                },
            )
            add(
                JSONObject().apply {
                    put("tag", DOT_LOOPBACK_TAG)
                    put("protocol", "loopback")
                    put("settings", JSONObject().put("inboundTag", DOT_LOOPBACK_TAG))
                },
            )
        }
    }

    private fun magicDnsSettings(config: TailscaleRouting): JSONObject = JSONObject().apply {
        put("tag", "magic-dns")
        put(
            "hosts",
            JSONObject().apply {
                config.magicDnsHosts.forEach { (name, addresses) -> put("full:$name", JSONArray(addresses)) }
            },
        )
        put("queryStrategy", "UseIP")
    }

    private fun tailscaleOutbound(config: TailscaleRouting): JSONObject {
        return JSONObject().apply {
            put("tag", "tailscale")
            put("protocol", "socks")
            put(
                "settings",
                JSONObject().apply {
                    put(
                        "servers",
                        JSONArray().apply {
                            put(
                                JSONObject().apply {
                                    put("address", config.socksHost)
                                    put("port", config.socksPort)
                                    put(
                                        "users",
                                        JSONArray().apply {
                                            put(
                                                JSONObject().apply {
                                                    put("user", config.socksUsername)
                                                    put("pass", config.socksPassword)
                                                },
                                            )
                                        },
                                    )
                                },
                            )
                        },
                    )
                },
            )
        }
    }

    private fun addGooglePlayDownloadRules(
        rules: JSONArray,
        forceUdp443Fallback: Boolean,
        proxyBalancerTag: String? = null,
    ) {
        val domains = JSONArray().apply {
            GOOGLE_PLAY_DOWNLOAD_DOMAINS.forEach { put("domain:$it") }
        }
        if (forceUdp443Fallback) {
            // Sniffed Play QUIC falls back to TCP. Unsniffed QUIC is caught by
            // the UDP/443 block after the Tailscale rules.
            rules.put(
                JSONObject().apply {
                    put("type", "field")
                    put("ruleTag", RuleTags.tag(RuleTags.Kind.Play))
                    put("domain", JSONArray(domains.toString()))
                    put("network", "udp")
                    put("port", "443")
                    put("outboundTag", QUIC_FALLBACK_TAG)
                },
            )
        }
        rules.put(
            JSONObject().apply {
                put("type", "field")
                put("ruleTag", RuleTags.tag(RuleTags.Kind.Play))
                put("domain", domains)
                putRoutingTarget("proxy", proxyBalancerTag)
            },
        )
    }

    private fun socksInbound(endpoint: LocalProxyEndpoint, tag: String = "socks-in"): JSONObject {
        return JSONObject().apply {
            put("tag", tag)
            put("listen", endpoint.host)
            put("port", endpoint.port)
            put("protocol", "socks")
            put(
                "settings",
                JSONObject().apply {
                    put("auth", "password")
                    put("accounts", JSONArray().put(endpoint.account()))
                    put("udp", true)
                },
            )
            put("sniffing", sniffing())
        }
    }

    private fun httpInbound(endpoint: LocalProxyEndpoint, tag: String = "http-in"): JSONObject {
        return JSONObject().apply {
            put("tag", tag)
            put("listen", endpoint.host)
            put("port", endpoint.port)
            put("protocol", "http")
            put(
                "settings",
                JSONObject().apply {
                    put("accounts", JSONArray().put(endpoint.account()))
                },
            )
            put("sniffing", sniffing())
        }
    }

    private fun sniffing(): JSONObject {
        return JSONObject().apply {
            put("enabled", true)
            put("destOverride", JSONArray().apply {
                put("http")
                put("tls")
                put("quic")
            })
            // routeOnly (baseline §2, R08): the sniffed domain feeds routing
            // only; the dialed destination stays the original IP. Together
            // with the routing domainStrategy "AsIs" this is the combination
            // the Xray docs recommend — domain rules and IP rules both match
            // what the app actually connected to. Without it the sniffed
            // domain REPLACED the target, so geoip/private IP rules silently
            // stopped applying to sniffed connections and direct dials
            // re-resolved the name through a different path.
            put("routeOnly", true)
        }
    }

    private fun LocalProxyEndpoint.account(): JSONObject {
        return JSONObject().apply {
            put("user", username)
            put("pass", password)
        }
    }

    /**
     * Sends traffic to [outboundTag]: through the balancer when KeepTop runs
     * (rules must use `balancerTag` — an `outboundTag` naming a balancer is
     * not resolved), through the outbound otherwise. Only "proxy" is ever
     * re-targeted; every other tag (direct, block, per-app, media, …) is
     * untouched.
     */
    private fun JSONObject.putRoutingTarget(outboundTag: String, proxyBalancerTag: String?) {
        if (outboundTag == "proxy" && proxyBalancerTag != null) put("balancerTag", proxyBalancerTag)
        else put("outboundTag", outboundTag)
    }

    /**
     * The proxy outbounds: one chain for the selected node when [keepTop]
     * is null (exactly today's config), or one chain per pool member when
     * it runs. Members are tagged keeptop-0… (head = the selected node);
     * the balancer itself owns the "proxy" tag in routing.balancers, so no
     * outbound is tagged "proxy" while the pool runs.
     */
    private fun keepTopOutbounds(
        node: ServerNode,
        availableServers: List<ServerNode>,
        keepTop: KeepTopConfig?,
    ): List<JSONObject> {
        val members = keepTop?.members
        if (members.isNullOrEmpty()) return buildOutboundChain(node, "proxy", availableServers)
        return members.flatMapIndexed { index, member ->
            buildOutboundChain(member, KeepTopPool.memberTag(index), availableServers, frontTagMarkerFirst = true)
        }
    }

    /**
     * The routing.balancers entry for [keepTop]: one balancer tagged
     * "proxy", selecting exactly the pool members by least ping, with a
     * fallback to the pool head.
     *
     * Baseline §3 / R27: the balancer is driven by the observatory
     * ([keepTopObservatory], generated alongside — R27's dependency is
     * now satisfied, which is what makes the fallbackTag below safe).
     * History: 3cf20a8 removed a fallbackTag because a non-empty one
     * makes core.New fail when no observatory is generated ("not all
     * dependencies are resolved.") — that warning was correct for as
     * long as the observatory was missing, and it is why the two are
     * always generated together now. With probing on, leastPing skips
     * members whose probes fail instead of handing them their ~1/N
     * share of new connections (the old roundRobin behaviour); when
     * every member fails probing, the fallback dials the pool head
     * (keeptop-0, the selected node) directly instead of the balancer
     * erroring with no candidate.
     */
    private fun keepTopBalancers(keepTop: KeepTopConfig): JSONArray = JSONArray().put(
        JSONObject().apply {
            put("tag", KeepTopPool.BALANCER_TAG)
            put(
                "selector",
                JSONArray().apply {
                    keepTop.members.indices.forEach { put(KeepTopPool.memberTag(it)) }
                },
            )
            // leastPing, not the roundRobin this used to generate: it is
            // the observatory-driven strategy, so probe failures change
            // the pick. LoadBalanceStrategy (settings) no longer feeds
            // generation — the enum value is kept for settings/persisted
            // state compatibility only; see its KDoc.
            put("strategy", JSONObject().put("type", "leastPing"))
            put("fallbackTag", KeepTopPool.memberTag(0))
        },
    )

    /**
     * The top-level observatory for the KeepTop pool (baseline §3 / R27):
     * periodic health probes over every pool member (the subject selector
     * prefix-matches the keeptop- tags), feeding the leastPing balancer
     * and making its fallbackTag legal. Generated only when KeepTop runs
     * — a single-node config must not grow one (asserted in tests, and
     * validated against the real core by the E9 gate's vpn-keeptop.json).
     *
     * probeUrl reuses the app's delay-test URL constant instead of a
     * second copy of the gstatic generate_204 address. probeInterval 60s:
     * the pool has at most 10 members, so a probe round is ≤10 tiny
     * requests a minute — more responsive than the 3-minute cadence the
     * peer projects use (sing-box urltest / v2rayNG observatory) without
     * the battery/traffic cost of 30s.
     */
    private fun keepTopObservatory(): JSONObject = JSONObject().apply {
        put("subjectSelector", JSONArray().put(KEEP_TOP_SUBJECT_PREFIX))
        put("probeUrl", DEFAULT_DELAY_TEST_URL)
        put("probeInterval", "60s")
    }

    /**
     * A minimal config that only runs [front] (with its own pre-proxy chain)
     * behind the authenticated SOCKS inbound of [localProxy]. Used briefly
     * before the real start to fetch the certificate of a node that sits
     * behind [front] and skips certificate verification.
     */
    fun buildPinFetchConfig(
        front: ServerNode,
        availableServers: List<ServerNode>,
        localProxy: LocalProxyAllocation,
    ): String {
        return JSONObject().apply {
            put("log", JSONObject().put("loglevel", "warning"))
            // No sniffing: it would replace the node's address with the TLS SNI.
            put("inbounds", JSONArray().put(socksInbound(localProxy.socks).apply { remove("sniffing") }))
            put(
                "outbounds",
                JSONArray().apply {
                    // The first outbound is the default one.
                    buildOutboundChain(front, "proxy", availableServers).forEach(::put)
                },
            )
        }.toString(2)
    }

    /**
     * The outbounds of [node] and its pre-proxy chain, tagged "proxy" first,
     * for a latency probe in a separate core (LatencyProbeClient). Null when
     * the probe can't stand in for the real run: a node the core can't run,
     * a chain that can't run, or settings the outbound can't be built from.
     */
    fun buildProbeOutbounds(node: ServerNode, availableServers: List<ServerNode>): String? {
        val chain = preProxyChain(node, availableServers)
        if (chain.problem != null) return null
        if ((listOf(node) + chain.fronts).any { NodeCompatibility.coreIncompatibility(it) != null }) return null
        return runCatching {
            JSONObject().put(
                "outbounds",
                JSONArray().apply {
                    buildOutboundChain(node, "proxy", availableServers).forEach(::put)
                },
            ).toString()
        }.getOrNull()
    }

    private fun proxyOutbound(
        node: ServerNode,
        tag: String,
    ): JSONObject {
        // One core: a node it can't run is refused here, with the reason, rather
        // than pointed at a listener that would not exist.
        NodeCompatibility.coreIncompatibility(node)?.let { reason -> throw NodeIncompatibleException("${node.name}：$reason。") }
        val outbound = ManualNodeFactory.buildOutboundConfig(node)
        return outbound?.apply {
            put("tag", tag)
        } ?: throw NodeIncompatibleException(tr("当前节点缺少可用的 Xray 出站配置。", "The current node has no usable Xray outbound config.", "У текущего узла нет пригодной исходящей конфигурации Xray."))
    }

    private fun buildOutboundChain(
        node: ServerNode,
        tag: String,
        availableServers: List<ServerNode>,
        /**
         * Pool chains (KeepTop) put the front marker first ("pre_<id>_<tag>"):
         * Xray balancer selectors match outbound tags by prefix, so a
         * selector "keeptop-0" would also match a hop tagged
         * "keeptop-0_pre_<id>" and send traffic out of the front hop as if
         * it were a full node. The single-node path keeps "${tag}_pre_<id>"
         * so its output is byte-identical with KeepTop off.
         */
        frontTagMarkerFirst: Boolean = false,
    ): List<JSONObject> {
        val chain = preProxyChain(node, availableServers)
        // A loop or an over-long chain never runs with a hop left out.
        chain.problem?.let { throw NodeIncompatibleException("${node.name}：$it") }
        return buildList {
            var outbound = proxyOutbound(node, tag)
            var outboundTag = tag
            add(outbound)
            chain.fronts.forEach { front ->
                val frontTag = if (frontTagMarkerFirst) "pre_${front.id.takeLast(6)}_$outboundTag"
                    else "${outboundTag}_pre_${front.id.takeLast(6)}"
                attachDialerProxy(outbound, frontTag)
                outbound = proxyOutbound(front, frontTag)
                outboundTag = frontTag
                add(outbound)
            }
        }
    }

    /**
     * A node's pre-proxy chain: its fronts in dial order (nearest the node
     * first), or why it can't run ([problem]: a loop, or more than
     * [MAX_CHAIN_LENGTH] fronts). The one reading of the chain for the
     * outbounds, the tunnel's node set and the checks
     * when a pre-proxy is set or imported.
     */
    data class PreProxyChain(val fronts: List<ServerNode>, val problem: String? = null)

    fun preProxyChain(node: ServerNode, availableServers: List<ServerNode>): PreProxyChain {
        val fronts = mutableListOf<ServerNode>()
        val path = mutableListOf(node)
        var current = node
        while (true) {
            val front = when (val next = nextPreProxy(current, availableServers)) {
                NextPreProxy.None -> return PreProxyChain(fronts)
                // Never dialed directly instead: the node needs that front.
                is NextPreProxy.Unusable -> return PreProxyChain(fronts, next.reason)
                is NextPreProxy.Front -> next.node
            }
            if (path.any { it.id == front.id }) {
                val loop = (path.dropWhile { it.id != front.id } + front).joinToString(" → ") { it.name }
                return PreProxyChain(fronts, tr("前置代理循环引用（$loop），无法连接", "The pre-proxy chain loops ($loop) and can't connect", "Цепочка предварительных прокси зациклена ($loop), подключение невозможно"))
            }
            if (fronts.size >= MAX_CHAIN_LENGTH) {
                return PreProxyChain(fronts, tr("前置代理链超过 $MAX_CHAIN_LENGTH 个节点，无法连接", "The pre-proxy chain has more than $MAX_CHAIN_LENGTH nodes and can't connect", "В цепочке предварительных прокси больше $MAX_CHAIN_LENGTH узлов, подключение невозможно"))
            }
            fronts += front
            path += front
            current = front
        }
    }

    private sealed interface NextPreProxy {
        data object None : NextPreProxy
        data class Front(val node: ServerNode) : NextPreProxy
        /** The node names a front that can't run (gone, hidden, unsupported). */
        data class Unusable(val reason: String) : NextPreProxy
    }

    /**
     * The node [node] dials through. A front it names that is missing, hidden
     * or can't run is [NextPreProxy.Unusable]: the chain is refused rather
     * than run without it (the node would dial its server directly).
     */
    private fun nextPreProxy(node: ServerNode, availableServers: List<ServerNode>): NextPreProxy {
        val targetId = node.preProxyNodeId.trim()
        if (targetId.isBlank()) return NextPreProxy.None
        // The node itself must be an Xray node (it dials through the front with
        // dialerProxy), and so must the front. Saved links of other nodes are
        // cleared on load (StateOps.normalizeNodeLinks).
        if (!ManualNodeFactory.supportsPreProxy(node)) return NextPreProxy.None
        val target = availableServers.firstOrNull { it.id == targetId }
            ?: return NextPreProxy.Unusable(
                tr("前置节点已不存在，无法连接", "Its pre-proxy no longer exists, so it can't connect", "Предварительного прокси больше нет, подключение невозможно"),
            )
        if (target.hiddenUnsupported || !ManualNodeFactory.isRunnable(target)) {
            val why = NodeCompatibility.coreIncompatibility(target)?.let { "（$it）" }.orEmpty()
            return NextPreProxy.Unusable(
                tr(
                    "前置节点 ${target.name} 不受支持$why，无法连接",
                    "Its pre-proxy ${target.name} isn't supported$why, so it can't connect",
                    "Предварительный прокси ${target.name} не поддерживается$why, подключение невозможно",
                ),
            )
        }
        return NextPreProxy.Front(target)
    }

    private fun attachDialerProxy(
        outbound: JSONObject,
        dialerProxyTag: String,
    ) {
        val streamSettings = outbound.optJSONObject("streamSettings") ?: JSONObject().also {
            outbound.put("streamSettings", it)
        }
        val sockopt = streamSettings.optJSONObject("sockopt") ?: JSONObject().also {
            streamSettings.put("sockopt", it)
        }
        sockopt.put("dialerProxy", dialerProxyTag)
    }

    private fun buildVlessOutbound(rawUri: String, tag: String): JSONObject {
        val uri = URI(rawUri)
        val query = parseQuery(uri.rawQuery)
        val streamSettings = buildCommonStreamSettings(
            network = query["type"] ?: "tcp",
            security = query["security"] ?: "none",
            host = query["host"],
            path = query["path"] ?: query["spx"],
            serviceName = query["serviceName"] ?: query["serviceName".lowercase(Locale.ROOT)],
            grpcMode = query["mode"],
            grpcAuthority = query["authority"],
            serverName = query["sni"],
            fingerprint = query["fp"],
            alpn = query["alpn"],
            shortId = query["sid"],
            publicKey = query["pbk"],
            spiderX = query["spx"],
            mldsa65Verify = query["pqv"],
            kcpSeed = query["seed"],
            kcpHeaderType = query["headerType"],
        )

        return JSONObject().apply {
            put("tag", tag)
            put("protocol", "vless")
            put(
                "settings",
                JSONObject().apply {
                    put(
                        "vnext",
                        JSONArray().apply {
                            put(
                                JSONObject().apply {
                                    put("address", uri.host.orEmpty())
                                    put("port", if (uri.port == -1) 443 else uri.port)
                                    put(
                                        "users",
                                        JSONArray().apply {
                                            put(
                                                JSONObject().apply {
                                                    put("id", uri.userInfo.orEmpty())
                                                    put("encryption", query["encryption"] ?: "none")
                                                    query["flow"]?.takeIf { it.isNotBlank() }?.let { put("flow", it) }
                                                },
                                            )
                                        },
                                    )
                                },
                            )
                        },
                    )
                },
            )
            put("streamSettings", streamSettings)
        }
    }

    private fun buildVmessOutbound(rawUri: String, tag: String): JSONObject {
        val body = rawUri.removePrefix("vmess://")
        val authPart = body.substringBefore("?")
        val queryPart = body.substringAfter("?", "")
        val decoded = runCatching {
            Base64.getDecoder().decode(padBase64(authPart)).decodeToString()
        }.getOrElse {
            error(tr("当前 vmess 链接格式无法生成 Xray 配置。", "Couldn't build an Xray config from this vmess link.", "Не удалось создать конфигурацию Xray из этой ссылки vmess."))
        }.trim()

        val legacyParams = parseQuery(queryPart)
        val vmess = if (decoded.startsWith("{")) {
            val json = JSONObject(decoded)
            VmessConfig(
                address = json.optString("add"),
                port = json.optInt("port", 443),
                userId = json.optString("id"),
                alterId = json.optInt("aid", legacyParams["alterId"]?.toIntOrNull() ?: 0),
                securityMethod = json.optString("scy").ifBlank { "auto" },
                network = json.optString("net").ifBlank { "tcp" },
                security = when (val tls = json.optString("tls").lowercase(Locale.ROOT)) {
                    "tls" -> "tls"
                    "" -> "none"
                    else -> tls
                },
                host = json.optString("host").ifBlank { null },
                path = json.optString("path").ifBlank { null },
                serviceName = json.optString("path").ifBlank { null },
                serverName = json.optString("sni").ifBlank { null },
                fingerprint = json.optString("fp").ifBlank { null },
                alpn = json.optString("alpn").ifBlank { null },
                kcpSeed = null,
                kcpHeaderType = null,
                legacyKcp = false,
            )
        } else {
            parseLegacyVmess(decoded, legacyParams)
        }

        val streamSettings = buildCommonStreamSettings(
            network = vmess.network,
            security = vmess.security,
            host = vmess.host,
            path = vmess.path,
            serviceName = vmess.serviceName,
            grpcMode = null,
            grpcAuthority = null,
            serverName = vmess.serverName,
            fingerprint = vmess.fingerprint,
            alpn = vmess.alpn,
            shortId = null,
            publicKey = null,
            spiderX = null,
            kcpSeed = vmess.kcpSeed,
            kcpHeaderType = vmess.kcpHeaderType,
            legacyKcp = vmess.legacyKcp,
        )

        return JSONObject().apply {
            put("tag", tag)
            put("protocol", "vmess")
            put(
                "settings",
                JSONObject().apply {
                    put(
                        "vnext",
                        JSONArray().apply {
                            put(
                                JSONObject().apply {
                                    put("address", vmess.address)
                                    put("port", vmess.port)
                                    put(
                                        "users",
                                        JSONArray().apply {
                                            put(
                                                JSONObject().apply {
                                                    put("id", vmess.userId)
                                                    put("alterId", vmess.alterId)
                                                    put("security", vmess.securityMethod)
                                                },
                                            )
                                        },
                                    )
                                },
                            )
                        },
                    )
                },
            )
            put("streamSettings", streamSettings)
        }
    }

    private fun parseLegacyVmess(decoded: String, params: Map<String, String>): VmessConfig {
        val securityMethod = decoded.substringBefore(":", "auto").ifBlank { "auto" }
        val credentialPart = decoded.substringAfter(":", decoded)
        val userId = credentialPart.substringBefore("@").takeIf { it.isNotBlank() }
            ?: error(tr("vmess 节点缺少用户 ID。", "The vmess node has no user ID.", "У узла vmess нет ID пользователя."))
        val hostPort = credentialPart.substringAfter("@", "")
        val address = hostPort.substringBeforeLast(":", hostPort).takeIf { it.isNotBlank() }
            ?: error(tr("vmess 节点缺少服务端地址。", "The vmess node has no server address.", "У узла vmess нет адреса сервера."))
        val port = hostPort.substringAfterLast(":", "443").toIntOrNull() ?: 443

        val network = when (params["obfs"]?.lowercase(Locale.ROOT) ?: params["type"]?.lowercase(Locale.ROOT)) {
            null, "", "none", "tcp" -> "tcp"
            "websocket" -> "ws"
            "mkcp" -> "kcp"
            else -> params["obfs"]?.lowercase(Locale.ROOT) ?: params["type"]!!.lowercase(Locale.ROOT)
        }
        val security = when (params["tls"]?.lowercase(Locale.ROOT)) {
            "1", "true", "tls" -> "tls"
            else -> params["security"]?.lowercase(Locale.ROOT) ?: "none"
        }
        val obfsParamJson = params["obfsParam"]
            ?.takeIf { it.trim().startsWith("{") }
            ?.let { raw ->
                runCatching { JSONObject(raw) }.getOrNull()
            }
        val host = params["host"]
            ?: params["obfsParam"]?.takeUnless { it.trim().startsWith("{") }
            ?: params["peer"]
            ?: params["sni"]
        val path = params["path"] ?: params["serviceName"]
        val serviceName = params["serviceName"] ?: params["path"]

        return VmessConfig(
            address = address,
            port = port,
            userId = userId,
            alterId = params["alterId"]?.toIntOrNull() ?: 0,
            securityMethod = securityMethod,
            network = network,
            security = security,
            host = host?.takeIf { it.isNotBlank() },
            path = path?.takeIf { it.isNotBlank() },
            serviceName = serviceName?.takeIf { it.isNotBlank() },
            serverName = (params["peer"] ?: params["sni"])?.takeIf { it.isNotBlank() },
            fingerprint = params["fp"]?.takeIf { it.isNotBlank() },
            alpn = params["alpn"]?.takeIf { it.isNotBlank() },
            kcpSeed = obfsParamJson?.optString("seed")?.takeIf { !it.isNullOrBlank() },
            kcpHeaderType = obfsParamJson?.optString("header")?.takeIf { !it.isNullOrBlank() },
            legacyKcp = network == "kcp",
        )
    }

    private fun buildCommonStreamSettings(
        network: String,
        security: String,
        host: String?,
        path: String?,
        serviceName: String?,
        grpcMode: String?,
        grpcAuthority: String?,
        serverName: String?,
        fingerprint: String?,
        alpn: String?,
        shortId: String?,
        publicKey: String?,
        spiderX: String?,
        mldsa65Verify: String? = null,
        kcpSeed: String?,
        kcpHeaderType: String?,
        legacyKcp: Boolean = false,
    ): JSONObject {
        val normalizedNetwork = when (network.lowercase(Locale.ROOT)) {
            "mkcp" -> "kcp"
            else -> network.lowercase(Locale.ROOT)
        }
        val normalizedSecurity = security.lowercase(Locale.ROOT)

        return JSONObject().apply {
            put("network", normalizedNetwork)
            put("security", normalizedSecurity)

            when (normalizedNetwork) {
                "ws" -> put(
                    "wsSettings",
                    JSONObject().apply {
                        path?.takeIf { it.isNotBlank() }?.let { put("path", it) }
                        host?.takeIf { it.isNotBlank() }?.let {
                            put(
                                "headers",
                                JSONObject().apply {
                                    put("Host", it)
                                },
                            )
                        }
                    },
                )

                "grpc" -> put(
                    "grpcSettings",
                    JSONObject().apply {
                        serviceName?.takeIf { it.isNotBlank() }?.let { put("serviceName", it) }
                        grpcAuthority?.takeIf { it.isNotBlank() }?.let { put("authority", it) }
                        when (grpcMode?.lowercase(Locale.ROOT)) {
                            "multi" -> put("multiMode", true)
                            "gun" -> put("multiMode", false)
                        }
                    },
                )

                "httpupgrade" -> put(
                    "httpupgradeSettings",
                    JSONObject().apply {
                        host?.takeIf { it.isNotBlank() }?.let { put("host", it) }
                        path?.takeIf { it.isNotBlank() }?.let { put("path", it) }
                    },
                )

                "xhttp" -> put(
                    "xhttpSettings",
                    JSONObject().apply {
                        host?.takeIf { it.isNotBlank() }?.let { put("host", it) }
                        path?.takeIf { it.isNotBlank() }?.let { put("path", it) }
                    },
                )

                "http", "h2" -> put(
                    "httpSettings",
                    JSONObject().apply {
                        host?.takeIf { it.isNotBlank() }?.let {
                            put("host", JSONArray().put(it))
                        }
                        path?.takeIf { it.isNotBlank() }?.let { put("path", it) }
                    },
                )

                "kcp" -> put(
                    "kcpSettings",
                    JSONObject().apply {
                        // Newer Xray versions moved legacy mKCP header/seed camouflage
                        // into finalmask. Keep KCP transport settings minimal here.
                    },
                )
            }

            val finalMaskUdpEntries = mutableListOf<JSONObject>()
            if (legacyKcp && normalizedNetwork == "kcp") {
                kcpHeaderType?.lowercase(Locale.ROOT)?.ifBlank { null }?.let { headerType ->
                    finalMaskUdpEntries += JSONObject().apply {
                        put("type", "header-$headerType")
                    }
                }
                if (kcpSeed.isNullOrBlank()) {
                    finalMaskUdpEntries += JSONObject().apply {
                        put("type", "mkcp-original")
                    }
                } else {
                    finalMaskUdpEntries += JSONObject().apply {
                        put("type", "mkcp-aes128gcm")
                        put(
                            "settings",
                            JSONObject().apply {
                                put("password", kcpSeed)
                            },
                        )
                    }
                }
            }
            if (finalMaskUdpEntries.isNotEmpty()) {
                put(
                    "finalmask",
                    JSONObject().apply {
                        put(
                            "udp",
                            JSONArray().apply {
                                finalMaskUdpEntries.forEach(::put)
                            },
                        )
                    },
                )
            }

            when (normalizedSecurity) {
                "tls" -> put(
                    "tlsSettings",
                    JSONObject().apply {
                        serverName?.takeIf { it.isNotBlank() }?.let { put("serverName", it) }
                        fingerprint?.takeIf { it.isNotBlank() }?.let { put("fingerprint", it) }
                        val effectiveAlpn = when {
                            !alpn.isNullOrBlank() -> alpn
                            normalizedNetwork == "grpc" -> "h2,http/1.1"
                            else -> null
                        }
                        effectiveAlpn?.takeIf { it.isNotBlank() }?.let {
                            put(
                                "alpn",
                                JSONArray().apply {
                                    it.split(",").map(String::trim).filter(String::isNotBlank).forEach(::put)
                                },
                            )
                        }
                    },
                )

                "reality" -> put(
                    "realitySettings",
                    JSONObject().apply {
                        serverName?.takeIf { it.isNotBlank() }?.let { put("serverName", it) }
                        // U4: same convergence as ManualNodeFactory — an
                        // explicit fp wins, an empty one defaults to "chrome".
                        put("fingerprint", fingerprint?.takeIf { it.isNotBlank() } ?: com.mallocgfw.app.model.ManualNodeFactory.DEFAULT_REALITY_FINGERPRINT)
                        if (normalizedNetwork == "grpc") {
                            put(
                                "alpn",
                                JSONArray().apply {
                                    (
                                        alpn?.split(",")?.map(String::trim)?.filter(String::isNotBlank)
                                            ?: listOf("h2", "http/1.1")
                                    )
                                        .forEach(::put)
                                },
                            )
                        }
                        publicKey?.takeIf { it.isNotBlank() }?.let { put("publicKey", it) }
                        shortId?.takeIf { it.isNotBlank() }?.let { put("shortId", it) }
                        spiderX?.takeIf { it.isNotBlank() }?.let { put("spiderX", it) }
                        mldsa65Verify?.takeIf { it.isNotBlank() }?.let { put("mldsa65Verify", it) }
                    },
                )
            }
        }
    }

    private fun parseQuery(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        return rawQuery.split("&")
            .mapNotNull { pair ->
                val parts = pair.split("=", limit = 2)
                val key = parts.firstOrNull()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val value = parts.getOrNull(1)?.let { URLDecoder.decode(it, "UTF-8") }.orEmpty()
                key to value
            }
            .toMap()
    }

    private fun padBase64(value: String): String = value + "=".repeat((4 - value.length % 4) % 4)

    private data class VmessConfig(
        val address: String,
        val port: Int,
        val userId: String,
        val alterId: Int,
        val securityMethod: String,
        val network: String,
        val security: String,
        val host: String?,
        val path: String?,
        val serviceName: String?,
        val serverName: String?,
        val fingerprint: String?,
        val alpn: String?,
        val kcpSeed: String?,
        val kcpHeaderType: String?,
        val legacyKcp: Boolean,
    )
}
