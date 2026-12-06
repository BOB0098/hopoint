package com.mallocgfw.app.model

import java.util.Locale

enum class AppScreen {
    Launch,
    Onboarding,
    Permission,
    QrScanner,
    Home,
    Servers,
    Rules,
    Import,
    NodeDetail,
    ConfirmImport,
    Subscriptions,
    RuleSourceDetail,
    AddRuleSource,
    CustomRules,
    DefaultRules,
    PerApp,
    Diagnostics,
    Settings,
    SettingsGeneral,
    SettingsAdvanced,
    SettingsBackup,
    SettingsReset,
    Tailscale,
    OpenSourceLicenses,
    About,
    Mcp,
    Stats,
    WifiRules,
    Update,
    MediaRouting,
    MediaRoutingNodePicker,
    PerAppNodePicker,
    PreProxyNodePicker,
    LogViewer,
    RequestLog,
    LocalNodeBuilder,
    ManualNodes,
    AutoSelect,
    /** Per-subscription config override editor (a3). */
    SubscriptionOverride,
    /** Hand-written full Xray config editor (a4). */
    CustomConfig,
    /** Read-only view of the effective Xray config (a4). */
    ConfigPreview,
    /** Developer screen: mode switch + log level (b4). */
    Developer,
}

enum class MainTab {
    Home,
    Servers,
    /**
     * Subscriptions is the 4th bottom tab (2026-12-04, user decision (a),
     * superseding the earlier 3-tab decision): 首页 / 节点 / 配置 / 设置.
     * It hosts the subscriptions/config list (FlClash Profiles is a
     * top-level tab). The Nodes top-bar "订阅" button is gone — the tab
     * is now the only entry.
     */
    Subscriptions,
    /**
     * Settings is a top-level tab (simplify/nav, research §7.1): it owns
     * the former Rules tab's screens (Rules and its detail/editor screens)
     * and the former Me tab's screens (Settings itself plus Diagnostics,
     * Permission, LogViewer, Update, Licenses, About, Tailscale, Mcp,
     * Stats, WifiRules) as sub-routes. Import stays a non-visible tab:
     * it is opened from the Nodes "+" and Home, never from the bar.
     */
    Settings,
    Import,
}

enum class ConnectionStatus {
    Disconnected,
    Connecting,
    Disconnecting,
    Connected,
}

enum class ProxyMode {
    Smart,
    Global,
    PerApp,
}

/**
 * Load-balance strategy for the KeepTop pool (F2, Hiddify parity). Only
 * Round robin is kept (user decision 2026-12-04): the other two Hiddify
 * strategies had no native Xray equivalent and ran as random, so they
 * were removed, not hidden.
 *
 * Kept for settings/persisted-state compatibility only: since the
 * baseline §3 health-check work, config generation no longer reads this
 * value — the generated balancer is always observatory-driven leastPing
 * with a pool-head fallback (XrayConfigFactory.keepTopBalancers). The
 * 2026-12-04 decision was about which strategies to OFFER; the baseline
 * (2026-12-06, the later release gate) requires health checking and a
 * fallback, which roundRobin cannot provide, so generation follows the
 * baseline while this enum stays as the stored setting's type.
 */
enum class LoadBalanceStrategy {
    RoundRobin,
}

enum class AppDnsMode {
    System,
    Remote,
    Custom,
}

enum class AppLogLevel(
    val wireValue: String,
    val displayName: String,
) {
    Error("error", "error"),
    Warning("warning", "warning"),
    Info("info", "info"),
    Debug("debug", "debug"),
}

enum class AppLanguage {
    System,
    Chinese,
    English,
    Russian,
}

enum class AppGeoRoutingRegion(
    val geoipCode: String,
    val geositeCode: String?,
) {
    China("cn", "cn"),
    English("us", null),
    Russia("ru", "category-ru");

    companion object {
        /**
         * Russian users get Russian sites direct; everyone else China, since an
         * English interface doesn't mean the phone is outside China. The US
         * region stays available as a manual choice.
         */
        fun defaultForLanguage(language: AppLanguage): AppGeoRoutingRegion {
            return when (language) {
                AppLanguage.Russian -> Russia
                AppLanguage.System -> if (Locale.getDefault().language.lowercase(Locale.ROOT) == "ru") Russia else China
                AppLanguage.Chinese, AppLanguage.English -> China
            }
        }
    }
}

enum class ServerGroupType {
    Subscription,
    Local,
}

enum class RuleSourceType {
    Auto,
    Shadowrocket,
    Surge,
}

enum class RuleSourceKind {
    RemoteUrl,
    LocalText,
}

enum class RuleSourceStatus {
    Idle,
    Updating,
    Ready,
    FetchFailed,
    ParseFailed,
    Disabled,
}

enum class RuleTargetPolicy {
    Direct,
    Proxy,
    Block,
}

data class ServerGroup(
    val id: String,
    val name: String,
    val type: ServerGroupType,
    val sourceUrl: String? = null,
    val updatedAt: String,
)

data class ServerNode(
    val id: String,
    val groupId: String,
    val name: String,
    val code: String,
    val subscription: String,
    val region: String,
    val latencyMs: Int,
    val protocol: String,
    val security: String,
    val transport: String,
    val description: String,
    val address: String,
    val port: String,
    val flow: String,
    val stable: Boolean,
    val favorite: Boolean,
    val rawUri: String,
    val outboundJson: String = "",
    /**
     * A Clash proxy map (JSON) saved by a build that ran a second core. Kept so
     * such a node is listed with its reason instead of being dropped; nothing
     * runs it.
     */
    val mihomoProxyJson: String = "",
    val hiddenUnsupported: Boolean = false,
    val preProxyNodeId: String = "",
    val fallbackNodeId: String = "",
    /** When [latencyMs] was measured (epoch ms); 0 when unknown. */
    val latencyTestedAtMs: Long = 0L,
    /** Last download test in bytes per second: 0 never tested, [DOWNLOAD_FAILED] failed. */
    val downloadBps: Long = 0L,
    val downloadTestedAtMs: Long = 0L,
    /** Learned quality: recent latency tests (successes and failures) for auto-select scoring. Empty on old saves. */
    val qualityHistory: NodeQualityHistory = NodeQualityHistory(),
    /** Last latency failure, in the probe's own words (F3); null when the last test succeeded or never ran. */
    val latencyError: String? = null,
    /**
     * F2 (RC1): which probe produced [latencyMs] — "" (never / legacy),
     * "real" (a real request through the node), "tempCore" (a real request
     * through a temporary core) or "tunnel" (a real request through the
     * running tunnel, session health / heartbeat tier). Legacy saves may
     * also carry "tcp" (a bare TCP connect from before the single-source
     * rework, 2026-12-06): such values were never in [latencyMs] and no
     * writer produces them anymore.
     */
    val latencyProbeMethod: String = "",
    /**
     * F2 (RC1): the bare-TCP connect time, kept apart from [latencyMs].
     * Since the single-source latency rework (2026-12-06) nothing writes
     * this field anymore; it is kept ONLY so old saves still parse (and
     * [withMeasurementsOf] still carries it across re-imports) — stored
     * values are legacy data, never refreshed, and no screen reads them.
     */
    val tcpLatencyMs: Int? = null,
)

/** Keeps [old]'s latency time and download result (the same node, re-imported or edited). */
fun ServerNode.withMeasurementsOf(old: ServerNode): ServerNode =
    copy(latencyTestedAtMs = old.latencyTestedAtMs, downloadBps = old.downloadBps, downloadTestedAtMs = old.downloadTestedAtMs, qualityHistory = old.qualityHistory, latencyError = old.latencyError, latencyProbeMethod = old.latencyProbeMethod, tcpLatencyMs = old.tcpLatencyMs)

/** [ServerNode.downloadBps] of a node whose download test failed. */
const val DOWNLOAD_FAILED = -1L

private val usageAmountSuffixRegex = Regex(
    pattern = """[-\s]?\d+(?:\.\d+)?\s?(?:[KMGT](?:B)?)(?:[\p{So}\p{Sk}\uFE0F\u200D]*)$""",
    option = RegexOption.IGNORE_CASE,
)

fun ServerNode.subscriptionMergeKey(): String {
    return listOf(
        groupId,
        protocol.uppercase(),
        address.lowercase(),
        port,
        normalizedSubscriptionNodeName(name),
    ).joinToString("|")
}

fun ServerNode.subscriptionNameKey(): String = normalizedSubscriptionNodeName(name)

private fun normalizedSubscriptionNodeName(name: String): String {
    val trimmed = name.trim()
    return usageAmountSuffixRegex.replace(trimmed, "").trim().ifBlank { trimmed }.lowercase()
}

/**
 * Whether [other] is the same imported node as this one. Nodes parsed from
 * Clash / sing-box / Xray configs have no share link (blank rawUri), so a blank
 * rawUri must never count as a match: it made every such node of a group
 * "merge" into one, and a Clash subscription imported as a single node.
 */
fun ServerNode.isSameImportedNode(other: ServerNode): Boolean {
    if (groupId != other.groupId) return false
    if (rawUri.isNotBlank() && rawUri == other.rawUri) return true
    return subscriptionMergeKey() == other.subscriptionMergeKey()
}

fun List<ServerNode>.mergedSubscriptionGroupNodes(targetGroupId: String): List<ServerNode> {
    val merged = mutableListOf<ServerNode>()
    val rawUriIndex = mutableMapOf<String, Int>()
    val mergeKeyIndex = mutableMapOf<String, Int>()

    for (node in this) {
        if (node.groupId != targetGroupId) {
            merged += node
            continue
        }
        // A blank rawUri (config-file nodes) identifies nothing; see isSameImportedNode.
        val duplicateIndex = node.rawUri.takeIf { it.isNotBlank() }?.let(rawUriIndex::get)
            ?: mergeKeyIndex[node.subscriptionMergeKey()]
        if (duplicateIndex == null) {
            if (node.rawUri.isNotBlank()) rawUriIndex[node.rawUri] = merged.size
            mergeKeyIndex[node.subscriptionMergeKey()] = merged.size
            merged += node
            continue
        }
        val existing = merged[duplicateIndex]
        val normalized = node.copy(
            id = existing.id,
            favorite = existing.favorite || node.favorite,
            latencyMs = if (node.latencyMs > 0) node.latencyMs else existing.latencyMs,
            stable = existing.stable || node.stable,
            hiddenUnsupported = existing.hiddenUnsupported || node.hiddenUnsupported,
            preProxyNodeId = existing.preProxyNodeId,
            fallbackNodeId = existing.fallbackNodeId,
        ).let { if (node.latencyTestedAtMs == 0L && node.downloadTestedAtMs == 0L) it.withMeasurementsOf(existing) else it }
        merged[duplicateIndex] = normalized
        rawUriIndex.remove(existing.rawUri)
        mergeKeyIndex[existing.subscriptionMergeKey()] = duplicateIndex
        if (normalized.rawUri.isNotBlank()) rawUriIndex[normalized.rawUri] = duplicateIndex
        mergeKeyIndex[normalized.subscriptionMergeKey()] = duplicateIndex
    }

    return merged
}

fun ServerNode.ssrCompatibilityLabel(): String? {
    if (!rawUri.trim().startsWith("ssr://", ignoreCase = true) &&
        !protocol.equals("SSR", ignoreCase = true) &&
        !protocol.equals("SHADOWSOCKSR", ignoreCase = true)
    ) {
        return null
    }
    return if (protocol.equals("SHADOWSOCKS", ignoreCase = true) &&
        flow.startsWith("2022-blake3-", ignoreCase = true)
    ) {
        tr("SSR 链接 · Shadowsocks 2022", "SSR link · Shadowsocks 2022", "Ссылка SSR · Shadowsocks 2022")
    } else {
        tr("SSR 兼容模式", "SSR compatibility mode", "Режим совместимости SSR")
    }
}

data class SubscriptionItem(
    val id: String,
    val name: String,
    val type: String,
    val nodes: Int,
    val updatedAt: String,
    val updatedAtMs: Long? = null,
    val nextSync: String,
    val status: String,
    val autoUpdate: Boolean,
    val sourceUrl: String? = null,
    /** Traffic and expiry as the provider last reported them; null when it reports none. */
    val usage: SubscriptionUsage? = null,
    /** The provider's website, when its subscription names one (ProviderProfile). */
    val webPageUrl: String? = null,
    /**
     * Per-subscription config override (a3, ConfigOverride): a validated
     * JSON fragment merged into the Xray config generated for this
     * subscription's nodes. Blank means none — the pure generated config.
     * Survives refreshes (StateOps.applyImport keeps it); a refresh that
     * replaces the subscription must never silently drop it.
     */
    val configOverrideJson: String = "",
)

/**
 * A provider's `subscription-userinfo` response header:
 * `upload=…; download=…; total=…; expire=…` (bytes; expire in Unix seconds).
 * A field the provider left out is null; total 0 and expire 0 mean "no limit".
 */
data class SubscriptionUsage(
    val uploadBytes: Long? = null,
    val downloadBytes: Long? = null,
    val totalBytes: Long? = null,
    val expireAtSec: Long? = null,
) {
    /** Upload plus download, or null when neither was reported. */
    val usedBytes: Long?
        get() {
            if (uploadBytes == null && downloadBytes == null) return null
            val upload = uploadBytes ?: 0L
            val download = downloadBytes ?: 0L
            // Saturating add (B-F3): both fields are non-negative, and a
            // provider reporting ~8×10^18 on each must not wrap the sum
            // negative — that hid "used up" and every traffic warning.
            return if (upload > Long.MAX_VALUE - download) Long.MAX_VALUE else upload + download
        }

    /** The traffic allowance, or null when unlimited or not reported. */
    val limitBytes: Long? get() = totalBytes?.takeIf { it > 0L }

    /** When it expires (Unix seconds), or null when it doesn't or wasn't reported. */
    val expiresAtSec: Long? get() = expireAtSec?.takeIf { it > 0L }

    fun isExpired(nowMs: Long): Boolean = expiresAtSec?.let { it * 1000L < nowMs } == true

    fun isUsedUp(): Boolean {
        val limit = limitBytes ?: return false
        return (usedBytes ?: 0L) >= limit
    }

    companion object {
        /** Null when [header] has none of the known fields. */
        fun parse(header: String?): SubscriptionUsage? {
            if (header.isNullOrBlank()) return null
            val fields = header.split(';').mapNotNull { part ->
                val key = part.substringBefore('=', "").trim().lowercase()
                // Some panels send floats ("1.2E10") or quote the value.
                val value = part.substringAfter('=', "").trim().trim('"').toDoubleOrNull()?.takeIf { it >= 0 && it.isFinite() }?.toLong()
                if (key.isEmpty() || value == null) null else key to value
            }.toMap()
            val usage = SubscriptionUsage(
                uploadBytes = fields["upload"],
                downloadBytes = fields["download"],
                totalBytes = fields["total"],
                expireAtSec = fields["expire"],
            )
            return usage.takeIf { it != SubscriptionUsage() }
        }
    }
}

data class RuleSourceItem(
    val id: String,
    val name: String,
    val url: String,
    val type: RuleSourceType,
    val policy: RuleTargetPolicy,
    val enabled: Boolean,
    val systemDefault: Boolean,
    val updatedAt: String,
    val status: RuleSourceStatus,
    val totalRules: Int,
    val convertedRules: Int,
    val skippedRules: Int,
    val lastError: String? = null,
    val sourceKind: RuleSourceKind = RuleSourceKind.RemoteUrl,
    val content: String = "",
    /**
     * When the download / compile of the list now in use started. Orders
     * refreshes: one that started earlier can't replace it (StateOps.applyRuleSourceRefresh).
     */
    val updatedAtMs: Long? = null,
)

data class RuleSourceDetailSummary(
    val metadata: RuleSourceItem,
    val fullUrl: String,
    val domainRuleCount: Int,
    val ipRuleCount: Int,
    val processRuleCount: Int,
)

data class ProtectedApp(
    val id: String,
    val name: String,
    val category: String,
    val enabled: Boolean,
    /** Node this app uses in per-app mode; blank means the currently selected node. */
    val serverId: String = "",
)

enum class DiagnosticStatus {
    Success,
    Pending,
    Failed,
    /** Not checked because there is no node yet: nothing is wrong. */
    NoNode,
}

data class DiagnosticStep(
    val key: String,
    val title: String,
    val detail: String,
    val status: DiagnosticStatus,
)

data class ImportPreview(
    val input: String,
    val group: ServerGroup,
    val nodes: List<ServerNode>,
    val subscription: SubscriptionItem? = null,
    val summary: String,
    val hiddenUnsupportedNodeCount: Int = 0,
)

data class PersistedAppState(
    val serverGroups: List<ServerGroup>,
    val servers: List<ServerNode>,
    val subscriptions: List<SubscriptionItem>,
    val ruleSources: List<RuleSourceItem>,
    val recentImports: List<String>,
    val protectedApps: List<ProtectedApp>,
    val selectedServerId: String,
    /** Nodes page: the group the chip bar shows. "" (old saves) means
     * "the group holding the selected node, else the first group"
     * (currentServerSection in MiscUiHelpers.kt). */
    val currentServerGroupId: String = "",
    /** When the last "全部同步" batch finished; null until the first full update runs (b7). */
    val lastRefreshAllAtMs: Long? = null,
    val proxyMode: ProxyMode,
    val settings: AppSettings,
)

data class LoadedAppState(
    val state: PersistedAppState,
    val newlyHiddenUnsupportedNodeCount: Int = 0,
)

data class StreamingRouteSelection(
    val serviceId: String,
    val serverId: String,
)

const val DEFAULT_APP_VPN_MTU = 1400
const val DEFAULT_TAILSCALE_CONTROL_URL = "https://controlplane.tailscale.com"
val AppVpnMtuOptions = listOf(1400, 1420, 1460, 1500)

fun normalizedAppVpnMtu(value: Int): Int {
    return value.takeIf { it in AppVpnMtuOptions } ?: DEFAULT_APP_VPN_MTU
}

data class AppSettings(
    val autoConnectOnLaunch: Boolean,
    val autoReconnect: Boolean,
    val dailyAutoUpdate: Boolean,
    val showUpdateNotifications: Boolean,
    val lightThemeEnabled: Boolean,
    /**
     * Until the user picks a theme, the app follows the system's light/dark
     * setting and [lightThemeEnabled] is ignored. Stored settings from before
     * this existed have no such key and keep their saved theme.
     */
    val followSystemTheme: Boolean = false,
    /** Notify before a subscription expires or runs out of traffic (SubscriptionReminders). */
    val subscriptionReminders: Boolean = true,
    /**
     * Per-app bypass: every app uses the VPN except [bypassApps] (package
     * names). Not with ProxyMode.PerApp, which only lets selected apps in.
     */
    val bypassAppsEnabled: Boolean = false,
    val bypassApps: List<String> = emptyList(),
    val onboardingCompleted: Boolean,
    val dnsMode: AppDnsMode,
    val customDnsValue: String,
    val logLevel: AppLogLevel,
    val lastConnectedServerId: String,
    val resumeConnectionOnLaunch: Boolean,
    val language: AppLanguage,
    val geoRoutingRegion: AppGeoRoutingRegion,
    val globalProxyEnabled: Boolean,
    val streamingRoutingEnabled: Boolean,
    val streamingSelections: List<StreamingRouteSelection>,
    val heartbeatIntervalMinutes: Int,
    val vpnMtu: Int,
    val tailscaleEnabled: Boolean,
    val tailscaleAuthKey: String,
    val tailscaleControlUrl: String,
    val tailscaleSubnetRoutes: List<String>,
    val tailscaleExitNodeId: String,
    val tailscaleAlwaysUseDerp: Boolean,
    /** Send foreign QUIC (UDP 443) through the proxy instead of making apps fall back to TCP. */
    val proxyQuicEnabled: Boolean = false,
    /**
     * Where traffic no rule matched goes in rule mode: false = through the
     * proxy (default), true = direct. Global mode and a Tailscale exit node
     * ignore it.
     */
    val fallbackDirect: Boolean = false,
    /** Download test: how much to download at most per node (MB). */
    val speedTestSizeMb: Int = DEFAULT_SPEED_TEST_SIZE_MB,
    /**
     * Download test: which nodes a top-bar run tests (user decision
     * 2026-12-05: default the fastest 10 — a first full-group run must
     * not become the standing default, so re-tapping the download button
     * never re-tests the whole group by default). Persisted in
     * Settings → General → Speed test, where the whole adjustment page
     * now lives; the Nodes top-bar button runs with these defaults and
     * no longer opens an adjustment dialog.
     */
    val speedTestScope: SpeedTestScope = SpeedTestScope.Top10,
    /**
     * Legacy stored field (S8, removed 2026-12-06 问题四): it used to
     * gate a 15-minute freshness skip for manual speed tests. Manual
     * runs now always test the full set, so nothing reads this value;
     * it is only kept so existing persisted state round-trips unchanged.
     */
    val speedTestForceRetest: Boolean = false,
    /** Download test server: a [SpeedTestServers] key, or a custom http(s) URL. */
    val speedTestServer: String = SpeedTestServers.CLOUDFLARE,
    /**
     * Delay (latency) test probe URL and per-request timeout (a8, FlClash
     * delayTestTimeout + per-group testUrl): the address the real probe
     * fetches through the node, and how long one probe waits for it.
     */
    val delayTestUrl: String = DEFAULT_DELAY_TEST_URL,
    val delayTestTimeoutSeconds: Int = DEFAULT_DELAY_TEST_TIMEOUT_SECONDS,
    /** Background latency monitoring (S2/F1, Hiddify monitoring): re-test interval in minutes (1–60). */
    val monitorIntervalMinutes: Int = 10,
    /** KeepTop (F2): only the fastest N nodes stay in the running config, balanced round-robin. */
    val keepTopEnabled: Boolean = true,
    val keepTopCount: Int = 5,
    val loadBalanceStrategy: LoadBalanceStrategy = LoadBalanceStrategy.RoundRobin,
    /**
     * Hide timed-out proxies (FlClash parity, lib/common/compute.dart
     * computeHideTimeout): nodes whose latency test failed are hidden
     * from the grid; untested nodes still show. Display filter only —
     * the nodes stay stored. Default off.
     */
    val hideTimeoutProxies: Boolean = false,
    val autoSelect: AutoSelectSettings = AutoSelectSettings(),
    /** Hand-written full Xray config (a4): on, the core runs [customConfigText] instead of the generated config. */
    val customConfigEnabled: Boolean = false,
    /** The raw hand-written Xray JSON; only used when [customConfigEnabled] and valid (see CustomConfig). */
    val customConfigText: String = "",
    /**
     * WebDAV backup sync (FlClash parity): the user's own server + account,
     * a daily auto-backup switch, and when the last backup succeeded. Stored
     * in the same plain SharedPreferences state as the Tailscale auth key —
     * the app has no encrypted store — and it travels inside backup files
     * with the rest of the settings, so restoring a backup also restores
     * the WebDAV account.
     */
    val webDavServerUrl: String = "",
    val webDavUsername: String = "",
    val webDavPassword: String = "",
    val webDavAutoBackup: Boolean = false,
    val webDavLastBackupMs: Long = 0L,
    /**
     * Developer mode (b4, FlClash developerMode): off by default; turned
     * on by tapping the About hero five times within a second, off from
     * the Developer screen. While on, the Advanced page shows the
     * developer entry and the a4 debug rows (custom config + runtime
     * preview); while off those rows are hidden, so a beginner never
     * meets them.
     */
    val developerMode: Boolean = false,
)

/** First-run default: 5 MB (user decision 2026-12-04 20:53, superseding
 * the 17:50 decision for 1 MB — 1 MB finishes in ~0.3 s on a fast node,
 * mostly connection noise, so 5 MB ranks download speed); each node is
 * capped at ~10 s anyway.
 *
 * 100 MB removed 2026-12-05 (user decision: too much traffic for a
 * speed test). A stored 100 from an older version is out of set, so
 * both clamps (AppStateStore load, StateOps.setSpeedTestOptions) fall
 * back to this 5 MB default — no migration code needed. */
const val DEFAULT_SPEED_TEST_SIZE_MB = 5
val SpeedTestSizeOptionsMb = listOf(1, 5, 10, 25, 50)

/**
 * Which nodes a download-test run covers (user decision 2026-12-05).
 * TopN ranks by fresh latency results, fastest first; with no latency
 * results yet it takes the first N in group order ("前十个"), so a
 * first tap still tests something instead of nothing.
 */
enum class SpeedTestScope(val count: Int?) {
    Top5(5),
    Top10(10),
    Top20(20),
    All(null),
}

/** Delay test defaults (a8): the probe address and per-request timeout. */
const val DEFAULT_DELAY_TEST_URL = "http://cp.cloudflare.com/generate_204"

/**
 * Latency caliber alignment 2026-12-06 (A/B audit): the pre-alignment
 * default probe URL. Hopoint's old default measured a full HTTPS
 * transaction (fresh connection + node handshake + remote TLS + GET) to
 * gstatic, which runs ~2-3x a bare RTT and ~1.7-2.5x the plain-HTTP
 * calibre peers report (same node, HTTP target measured 40-60% of the
 * HTTPS figure). A stored settings value equal to this URL was never a
 * user choice — it is the old default riding along — so the settings
 * load migrates it to [DEFAULT_DELAY_TEST_URL] (see AppStateStore).
 * Any other stored value is a real user choice and is kept as-is. The
 * probe stays a real request with status-code validation (F2); only
 * the target protocol changed.
 */
const val PREVIOUS_DEFAULT_DELAY_TEST_URL = "https://www.gstatic.com/generate_204"

/**
 * F2 (RC1): the pre-F2 default probe URL. A stored settings value equal
 * to it was never a user choice — it is the old default riding along —
 * so the settings load migrates it to [DEFAULT_DELAY_TEST_URL] (see
 * AppStateStore). Any other stored value is a real user choice and is
 * kept as-is.
 */
const val LEGACY_DEFAULT_DELAY_TEST_URL = "http://www.gstatic.com/generate_204"
// Settings subtraction 2026-12-06 (baseline section 7 item 4, peers
// section 3.4): the timeout left the settings UI; the built-in value is
// 5 s — the old default of 4 s sat below the 5-8 s range every peer that
// hard-codes one uses, so slow nodes were failed too eagerly. Stored
// values other than the old default keep working silently (see
// AppStateStore.migrateSettingsSubtraction).
const val DEFAULT_DELAY_TEST_TIMEOUT_SECONDS = 5

/**
 * Delay-test probe presets (G2, Hiddify `connection-test-url` candidates,
 * `config_option_repository.dart:159-171`, copied verbatim — all public
 * probe addresses). Since the 2026-12-06 caliber alignment the Hopoint
 * default is `http://cp.cloudflare.com/generate_204` (listed first);
 * the list only offers choices.
 */
val DelayTestUrlPresets = listOf(
    "http://cp.cloudflare.com/generate_204",
    "http://connectivitycheck.gstatic.com/generate_204",
    "http://www.gstatic.com/generate_204",
    "https://www.gstatic.com/generate_204",
    "https://redirector.googlevideo.com/generate_204",
    "http://cp.cloudflare.com",
    "http://kernel.org",
    "http://detectportal.firefox.com",
    "http://captive.apple.com/hotspot-detect.html",
    "https://1.1.1.1",
    "http://1.1.1.1",
)

object SpeedTestServers {
    const val CLOUDFLARE = "cloudflare"
    const val CACHEFLY = "cachefly"

    fun isPreset(value: String) = value == CLOUDFLARE || value == CACHEFLY

    /** The URL to download from; null for a custom value that isn't an http(s) URL. */
    fun url(value: String, maxBytes: Long): String? = when (value) {
        CLOUDFLARE -> "https://speed.cloudflare.com/__down?bytes=$maxBytes"
        CACHEFLY -> "https://cachefly.cachefly.net/100mb.test"
        else -> value.trim().takeIf { isValidCustomUrl(it) }
    }

    fun isValidCustomUrl(value: String): Boolean {
        val uri = runCatching { java.net.URI(value.trim()) }.getOrNull() ?: return false
        return (uri.scheme == "http" || uri.scheme == "https") && !uri.host.isNullOrBlank()
    }
}
