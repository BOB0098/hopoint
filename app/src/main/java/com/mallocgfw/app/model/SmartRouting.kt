package com.mallocgfw.app.model

/**
 * Smart Routing (TOP-1; OneXray's switch set + Hiddify's home quick-settings
 * sheet as the models): a few plain-language switches instead of a rule
 * editor, with a live preview of the rules they generate.
 *
 * The switches do NOT invent a new routing engine. Each one writes to
 * Hopoint's existing rule system, so everything the sheet shows is a real
 * rule source the user can also see (and toggle) in the Rules list:
 *
 * - 直连国内: toggles the built-in home-sites source
 *   ([RuleSourceManager.HOME_SITES_ID]). That source is also what gates the
 *   `geosite:<region>` rule in XrayConfigFactory, so flipping the switch
 *   controls both the downloaded site list and the Geo site list. The
 *   `geoip:<region>` rule is NOT gated by it: the region's IPs stay direct
 *   in Smart mode whatever the switch says, and the preview says so instead
 *   of pretending the switch controls them.
 * - 广告拦截: toggles the built-in ad list ([RuleSourceManager.ADS_RULE_ID],
 *   a remote Surge list, policy Block). It downloads when first turned on,
 *   through the same refresh path the Rules page uses.
 * - DNS 直连: toggles [AppDnsMode] System <-> Remote. System (and Custom)
 *   DNS goes direct; Remote sends DNS through the proxy. It is a setting,
 *   not a rule source, so it has no preview count — but the preview still
 *   shows which way DNS goes, because that is what the switch decides.
 *
 * Deliberately NOT switches (see the item log for the full reasoning):
 *
 * - 本地网络直连: `geoip:private` is already an unconditional direct rule
 *   in XrayConfigFactory — there is nothing to switch. The preview lists it
 *   under "always on" instead.
 * - Apple / Microsoft 服务直连 (OneXray has them): no backing rule data in
 *   the app, and inventing a list would be a fake switch.
 * - 屏蔽国内 App 私有 DNS (the built-in BlockHttpDNS list): it exists, but
 *   it is a specialist fix for a few apps' DNS behaviour, not a beginner
 *   routing choice; it stays where it is, in the Rules list.
 *
 * Defaults (fresh installs only — existing state is never rewritten):
 *
 * - 直连国内 ON: it has been the app's built-in default all along
 *   (HOME_SITES_ID ships enabled). The sheet shows the source's real state;
 *   a user who turned it off in the Rules page sees it off here.
 * - 广告拦截 OFF: blocking can break sites and apps, so it stays opt-in.
 *   OneXray ships it as an off-by-default switch for the same reason.
 * - DNS 直连 ON: [AppDnsMode.System] is the shipped default; DNS already
 *   goes direct unless the user picked Remote in Settings.
 *
 * A user with custom rules is never clobbered: the switches only flip the
 * two built-in sources and the DNS mode, never touch user-added sources, and
 * when a custom DNS server is set the DNS switch is shown on but disabled
 * (the custom choice lives in Settings and the sheet must not overwrite it).
 * Turning every switch off leaves no Smart Routing rules active: the two
 * sources are disabled (still listed in Rules, so the user can see what the
 * sheet controls) and DNS goes through the proxy.
 */
object SmartRouting {

    /** What the sheet's switches show, read off the real state. */
    data class State(
        val domesticDirect: Boolean,
        val adsBlocked: Boolean,
        /** True when DNS does not go through the proxy (System or Custom mode). */
        val dnsDirect: Boolean,
        /** A custom DNS server is set in Settings; the DNS switch must not touch it. */
        val dnsCustom: Boolean,
        /** Converted rules in the home-sites list, 0 when never downloaded. */
        val homeRuleCount: Int,
        /** Converted rules in the ad list, 0 when never downloaded. */
        val adsRuleCount: Int,
    )

    fun stateOf(sources: List<RuleSourceItem>, dnsMode: AppDnsMode): State {
        val home = sources.firstOrNull { it.id == RuleSourceManager.HOME_SITES_ID }
        val ads = sources.firstOrNull { it.id == RuleSourceManager.ADS_RULE_ID }
        return State(
            domesticDirect = home?.enabled == true,
            adsBlocked = ads?.enabled == true,
            dnsDirect = dnsMode != AppDnsMode.Remote,
            dnsCustom = dnsMode == AppDnsMode.Custom,
            homeRuleCount = home?.convertedRules ?: 0,
            adsRuleCount = ads?.convertedRules ?: 0,
        )
    }

    /** One plain-language rule line for the preview. */
    data class PreviewLine(
        val zh: String,
        val en: String,
        val ru: String,
    )

    /** The preview, split into what the switches do and what is always on. */
    data class Preview(
        val switchLines: List<PreviewLine>,
        val alwaysOnLines: List<PreviewLine>,
        /** Shown when global mode makes the switches dormant. Null otherwise. */
        val dormantNote: Triple<String, String, String>? = null,
    )

    /**
     * Plain-language lines for the live preview, derived from the same state
     * the switches show — not from the switch widgets — so the preview stays
     * truthful if the user changed the same sources in the Rules page.
     * Nothing here is simulated: every line names a rule that is actually
     * active (or, for the fallback, where unmatched traffic goes).
     */
    fun preview(state: State, region: AppGeoRoutingRegion, globalMode: Boolean): Preview {
        val switchLines = mutableListOf<PreviewLine>()
        if (state.domesticDirect && region != AppGeoRoutingRegion.English) {
            // English (US) has no site list: the switch adds nothing beyond
            // the always-on US-IP line below, so no switch line is shown.
            val (zh, en, ru) = when (region) {
                AppGeoRoutingRegion.China -> Triple("国内常用网站", "Common Chinese sites", "Популярные китайские сайты")
                AppGeoRoutingRegion.Russia -> Triple("俄罗斯常用网站", "Common Russian sites", "Популярные российские сайты")
                AppGeoRoutingRegion.English -> Triple("", "", "")
            }
            val homeCount = countSuffix(state.homeRuleCount)
            switchLines += PreviewLine(
                zh = "$zh → 直连${homeCount.first}",
                en = "$en → Direct${homeCount.second}",
                ru = "$ru → напрямую${homeCount.third}",
            )
        }
        if (state.adsBlocked) {
            val adsCount = countSuffix(state.adsRuleCount)
            switchLines += PreviewLine(
                zh = "广告与统计域名 → 拦截${adsCount.first}",
                en = "Ad and tracking domains → Blocked${adsCount.second}",
                ru = "Реклама и трекеры → блокируются${adsCount.third}",
            )
        }
        switchLines += if (state.dnsDirect) {
            PreviewLine("DNS 查询 → 直连", "DNS queries → Direct", "DNS-запросы → напрямую")
        } else {
            PreviewLine("DNS 查询 → 走代理", "DNS queries → Via proxy", "DNS-запросы → через прокси")
        }

        val alwaysOnLines = mutableListOf<PreviewLine>()
        // geoip:private is an unconditional direct rule in XrayConfigFactory.
        alwaysOnLines += PreviewLine("局域网与私有地址 → 直连", "LAN and private addresses → Direct", "Локальная сеть и приватные адреса → напрямую")
        if (!globalMode) {
            // geoip:<region> is direct in Smart mode regardless of the
            // home-sites switch, so it lives here, not on the switch line.
            val (zh, en, ru) = when (region) {
                AppGeoRoutingRegion.China -> Triple("中国 IP", "Chinese IPs", "IP Китая")
                AppGeoRoutingRegion.Russia -> Triple("俄罗斯 IP", "Russian IPs", "IP России")
                AppGeoRoutingRegion.English -> Triple("美国 IP", "US IPs", "IP США")
            }
            alwaysOnLines += PreviewLine("$zh → 直连", "$en → Direct", "$ru → напрямую")
            alwaysOnLines += PreviewLine("其他流量 → 走代理", "Other traffic → Via proxy", "Остальной трафик → через прокси")
        } else {
            alwaysOnLines += PreviewLine("全部流量 → 走代理", "All traffic → Via proxy", "Весь трафик → через прокси")
        }

        return Preview(
            switchLines = switchLines,
            alwaysOnLines = alwaysOnLines,
            dormantNote = if (globalMode) {
                // D10: the DNS switch is not a rule switch — changing DNS
                // reconnects the VPN at once (updateDnsSettings) and
                // applies in global mode too, so the note must not claim
                // it waits for rule mode. Matches the footnote below the
                // preview ("DNS 改动会立即重连一次").
                Triple(
                    "全局代理已开：规则开关在切回规则模式后才生效；DNS 改动立即生效。",
                    "Global proxy is on: the rule switches only take effect back in rule mode; a DNS change applies right away.",
                    "Глобальный прокси включён: переключатели правил вступят в силу после возврата в режим правил; смена DNS применяется сразу.",
                )
            } else {
                null
            },
        )
    }

    /** "（N 条）" / " (N rules)" / " (правил: N)"; empty when nothing is loaded yet. */
    private fun countSuffix(count: Int): Triple<String, String, String> =
        if (count <= 0) Triple("", "", "")
        else Triple("（$count 条）", " ($count rules)", " (правил: $count)")

    /** Title of the 直连国内 switch, naming the direct region. */
    fun domesticTitle(region: AppGeoRoutingRegion): Triple<String, String, String> = when (region) {
        AppGeoRoutingRegion.China -> Triple("直连国内", "Direct for home sites", "Домашние сайты напрямую")
        AppGeoRoutingRegion.Russia -> Triple("直连俄罗斯网站", "Direct for Russian sites", "Российские сайты напрямую")
        AppGeoRoutingRegion.English -> Triple("直连本地网站", "Direct for local sites", "Местные сайты напрямую")
    }

    /** Subtitle of the 直连国内 switch: the built-in list's own description. */
    fun domesticSubtitle(region: AppGeoRoutingRegion): Triple<String, String, String> =
        RuleSourceManager.builtInHint(RuleSourceManager.HOME_SITES_ID, region)
            ?: Triple("直连本地常用网站，不走代理。", "Local sites go direct, not through the proxy.", "Местные сайты напрямую, без прокси.")

    /** Subtitle of the 广告拦截 switch: the built-in list's own description. */
    fun adsSubtitle(): Triple<String, String, String> =
        RuleSourceManager.builtInHint(RuleSourceManager.ADS_RULE_ID)
            ?: Triple("拦截常见广告和统计域名。", "Blocks common ad and tracking domains.", "Блокирует рекламу и трекеры.")
}
