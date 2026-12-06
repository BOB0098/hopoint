package com.mallocgfw.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import com.android.resources.NightMode
import com.mallocgfw.app.core.AppController
import com.mallocgfw.app.model.AppSettings
import com.mallocgfw.app.model.AppStateStore
import com.mallocgfw.app.model.ImportParser
import com.mallocgfw.app.xray.GeoDataSnapshot
import com.mallocgfw.app.model.RuleSourceItem
import com.mallocgfw.app.model.RuleSourceKind
import com.mallocgfw.app.model.RuleSourceStatus
import com.mallocgfw.app.model.RuleSourceType
import com.mallocgfw.app.model.RuleTargetPolicy
import com.mallocgfw.app.model.ServerGroup
import com.mallocgfw.app.model.ServerGroupType
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.model.SubscriptionItem
import com.mallocgfw.app.model.SubscriptionUsage
import com.mallocgfw.app.ui.theme.Background
import com.mallocgfw.app.ui.theme.MallocGfwTheme
import com.mallocgfw.app.ui.theme.applyThemePreference
import com.mallocgfw.app.xray.GeoDataStatus

/**
 * P4/W3 Paparazzi screenshot tests: shared fixtures and helpers.
 *
 * Everything here is TEST-ONLY fake data (fixed strings, fixed numbers,
 * fixed timestamps) so a golden recorded today still verifies tomorrow:
 * no wall-clock reads, no random ids, no network. The one deliberate
 * exception is documented on [seedHomeState].
 *
 * Screens are shot in Chinese ([ResolvedLanguage.Chinese] forced through
 * [LocalAppLanguage]) because that is the app's primary language; the
 * device locale is also set to "zh" so `values-zh` resources resolve.
 */
internal object ScreenshotFixtures {

    /** Pixel 5, Chinese locale, light. */
    val lightConfig: DeviceConfig = DeviceConfig.PIXEL_5.copy(locale = "zh")

    /** Pixel 5, Chinese locale, night mode (dark theme). */
    val darkConfig: DeviceConfig = DeviceConfig.PIXEL_5.copy(
        nightMode = NightMode.NIGHT,
        locale = "zh",
    )

    /** Zero padding: screenshots show the screen, not the scaffold. */
    val noPadding: PaddingValues = PaddingValues(0.dp)

    fun settings(): AppSettings = AppStateStore.defaultSettings()

    fun sampleNodes(): List<ServerNode> = listOf(
        ServerNode(
            id = "jp-1", groupId = "sub-1", name = "🇯🇵 东京 01",
            code = "jp-1", subscription = "sub-1", region = "JP",
            latencyMs = 120, protocol = "VLESS", security = "tls",
            transport = "tcp", description = "", address = "jp-1.example.com",
            port = "443", flow = "", stable = true, favorite = false,
            rawUri = "", latencyTestedAtMs = 1_700_000_000_000L,
            // A measured download rate so the grid golden exercises the
            // card's download line. downloadTestedAtMs stays 0: a real
            // timestamp would render a relative "N 天前" that changes
            // with the run date and makes the golden unreproducible.
            downloadBps = 25_000_000L,
        ),
        ServerNode(
            id = "hk-1", groupId = "sub-1", name = "🇭🇰 香港 IEPL 02",
            code = "hk-1", subscription = "sub-1", region = "HK",
            latencyMs = 860, protocol = "Trojan", security = "tls",
            transport = "tcp", description = "", address = "hk-1.example.com",
            port = "443", flow = "", stable = true, favorite = true,
            rawUri = "", latencyTestedAtMs = 1_700_000_000_000L,
        ),
        ServerNode(
            id = "us-1", groupId = "sub-1", name = "US-LosAngeles-3",
            code = "us-1", subscription = "sub-1", region = "US",
            latencyMs = 0, protocol = "VMess", security = "auto",
            transport = "ws", description = "", address = "us-1.example.com",
            port = "443", flow = "", stable = false, favorite = false,
            rawUri = "",
        ),
    )

    fun sampleGroup(): ServerGroup = ServerGroup(
        id = "sub-1",
        name = "示例订阅",
        type = ServerGroupType.Subscription,
        sourceUrl = "https://example.com/sub",
        updatedAt = "2026-12-04 12:00",
    )

    fun sampleSections(): List<ServerSection> = listOf(
        ServerSection(group = sampleGroup(), servers = sampleNodes()),
    )

    /**
     * Nodes-sort batch: a group AFTER a speed test, in scrambled input
     * order — the screen's own sort must surface measured nodes first
     * (86 / 450 / 1605 ascending), untested in the middle, failures at
     * the bottom. The long-named untested node doubles as the F
     * truncation check (one line, ellipsised, latency slot untouched).
     * Stamps are the same fixed 2023 instant sampleNodes uses.
     */
    fun sortedAfterTestSections(): List<ServerSection> = listOf(
        ServerSection(
            group = sampleGroup(),
            servers = listOf(
                ServerNode(
                    id = "slow-1", groupId = "sub-1", name = "🇺🇸 洛杉矶 03",
                    code = "slow-1", subscription = "sub-1", region = "US",
                    latencyMs = 1605, protocol = "Shadowsocks", security = "aes-256-gcm",
                    transport = "tcp", description = "", address = "slow-1.example.com",
                    port = "443", flow = "", stable = true, favorite = false,
                    rawUri = "", latencyTestedAtMs = 1_700_000_000_000L,
                ),
                ServerNode(
                    id = "fail-1", groupId = "sub-1", name = "🇹🇼 台湾 02",
                    code = "fail-1", subscription = "sub-1", region = "TW",
                    latencyMs = 0, protocol = "Trojan", security = "tls",
                    transport = "tcp", description = "", address = "fail-1.example.com",
                    port = "443", flow = "", stable = false, favorite = false,
                    rawUri = "", latencyTestedAtMs = 1_700_000_000_000L,
                    latencyError = "连接超时",
                ),
                ServerNode(
                    id = "fast-1", groupId = "sub-1", name = "🇯🇵 东京 极速 01",
                    code = "fast-1", subscription = "sub-1", region = "JP",
                    latencyMs = 86, protocol = "VLESS", security = "reality",
                    transport = "tcp", description = "", address = "fast-1.example.com",
                    port = "443", flow = "", stable = true, favorite = false,
                    rawUri = "", latencyTestedAtMs = 1_700_000_000_000L,
                    downloadBps = 40_000_000L,
                ),
                ServerNode(
                    id = "long-1", groupId = "sub-1", name = "[www.v2nodes.com] ss-香港-长名称节点-截断核对-0123456789abcdef",
                    code = "long-1", subscription = "sub-1", region = "HK",
                    latencyMs = 0, protocol = "Shadowsocks", security = "chacha20-ietf-poly1305",
                    transport = "tcp", description = "", address = "long-1.example.com",
                    port = "443", flow = "", stable = false, favorite = false,
                    rawUri = "",
                ),
                ServerNode(
                    id = "mid-1", groupId = "sub-1", name = "🇸🇬 新加坡 01",
                    code = "mid-1", subscription = "sub-1", region = "SG",
                    latencyMs = 450, protocol = "VLESS", security = "tls",
                    transport = "ws", description = "", address = "mid-1.example.com",
                    port = "443", flow = "", stable = true, favorite = false,
                    rawUri = "", latencyTestedAtMs = 1_700_000_000_000L,
                ),
                ServerNode(
                    id = "fail-2", groupId = "sub-1", name = "🇮🇹 意大利 01",
                    code = "fail-2", subscription = "sub-1", region = "IT",
                    latencyMs = 0, protocol = "Shadowsocks", security = "aes-128-gcm",
                    transport = "tcp", description = "", address = "fail-2.example.com",
                    port = "443", flow = "", stable = false, favorite = false,
                    rawUri = "", latencyTestedAtMs = 1_700_000_000_000L,
                    latencyError = "连接超时",
                ),
            ),
        ),
    )

    /**
     * C fixture: twelve nodes whose sorted order puts the SELECTED
     * node — a timed-out failure — at the very bottom, far off-screen.
     * The golden shows the viewport still at the top (best node
     * first): selecting the bottom node must not drag the view down.
     */
    fun selectBottomSections(): List<ServerSection> {
        val measured = (1..9).map { i ->
            ServerNode(
                id = "ok-$i", groupId = "sub-1", name = "🇯🇵 东京 0$i",
                code = "ok-$i", subscription = "sub-1", region = "JP",
                latencyMs = 100 + i * 37, protocol = "VLESS", security = "tls",
                transport = "tcp", description = "", address = "ok-$i.example.com",
                port = "443", flow = "", stable = true, favorite = false,
                rawUri = "", latencyTestedAtMs = 1_700_000_000_000L,
            )
        }
        val waiting = ServerNode(
            id = "wait-1", groupId = "sub-1", name = "🇰🇷 首尔 01",
            code = "wait-1", subscription = "sub-1", region = "KR",
            latencyMs = 0, protocol = "Trojan", security = "tls",
            transport = "tcp", description = "", address = "wait-1.example.com",
            port = "443", flow = "", stable = false, favorite = false, rawUri = "",
        )
        val bottom = ServerNode(
            id = "tw-timeout", groupId = "sub-1", name = "🇹🇼 台湾 TWN 2",
            code = "tw-timeout", subscription = "sub-1", region = "TW",
            latencyMs = 0, protocol = "Trojan", security = "tls",
            transport = "tcp", description = "", address = "tw.example.com",
            port = "443", flow = "", stable = false, favorite = false,
            rawUri = "", latencyTestedAtMs = 1_700_000_000_000L,
            latencyError = "连接超时",
        )
        // Input order scrambled on purpose: the sort, not the input,
        // decides that tw-timeout sits last.
        return listOf(ServerSection(group = sampleGroup(), servers = listOf(bottom, waiting) + measured.reversed()))
    }

    /** Manual (Local-group) nodes, for the Settings → 手动节点 screen. */
    fun sampleLocalNodes(): List<ServerNode> =
        sampleNodes().map { it.copy(groupId = ImportParser.LOCAL_GROUP_ID, subscription = "Local") }

    fun sampleSubscriptions(): List<SubscriptionItem> = listOf(
        SubscriptionItem(
            id = "sub-1",
            name = "示例订阅",
            type = "Clash",
            nodes = 3,
            updatedAt = "2026-12-04 12:00",
            nextSync = "明天 12:00",
            status = "正常",
            autoUpdate = true,
            sourceUrl = "https://example.com/sub",
            usage = SubscriptionUsage(
                uploadBytes = 5_000_000_000L,
                downloadBytes = 30_000_000_000L,
                totalBytes = 100_000_000_000L,
                // 2030-01-01: far enough out that isExpired() stays false
                // for the life of these goldens.
                expireAtSec = 1_893_456_000L,
            ),
        ),
    )

    fun sampleRuleSources(): List<RuleSourceItem> = listOf(
        RuleSourceItem(
            id = "rule_top_priority",
            name = "最高优先级规则",
            url = "",
            type = RuleSourceType.Auto,
            policy = RuleTargetPolicy.Proxy,
            enabled = true,
            systemDefault = false,
            updatedAt = "2026-12-04 12:00",
            status = RuleSourceStatus.Ready,
            totalRules = 12,
            convertedRules = 12,
            skippedRules = 0,
            sourceKind = RuleSourceKind.LocalText,
            content = "DOMAIN-SUFFIX,example.com,PROXY",
        ),
        RuleSourceItem(
            id = "rule-custom-1",
            name = "自选规则",
            url = "https://example.com/rules.txt",
            type = RuleSourceType.Auto,
            policy = RuleTargetPolicy.Direct,
            enabled = true,
            systemDefault = false,
            updatedAt = "2026-12-04 11:00",
            status = RuleSourceStatus.Ready,
            totalRules = 240,
            convertedRules = 238,
            skippedRules = 2,
        ),
        RuleSourceItem(
            id = "rule-default-1",
            name = "默认规则",
            url = "",
            type = RuleSourceType.Auto,
            policy = RuleTargetPolicy.Proxy,
            enabled = true,
            systemDefault = true,
            updatedAt = "2026-12-04 10:00",
            status = RuleSourceStatus.Ready,
            totalRules = 1024,
            convertedRules = 1024,
            skippedRules = 0,
        ),
    )

    fun geoSnapshot(): GeoDataSnapshot = GeoDataSnapshot(
        status = GeoDataStatus.Ready,
        updatedAt = "2026-12-04 12:00",
        sourceLabel = "内置",
        geoipBytes = 1_234_567L,
        geositeBytes = 2_345_678L,
    )

    /**
     * Seeds the process-global [AppController] state that [HomeScreen] reads
     * through `AppStateView` (subscriptions / server groups / servers). Call
     * only after `AppController.init(paparazzi.context)`; init is idempotent
     * per process, so every test method re-seeds through [AppController.edit]
     * instead of re-initing.
     *
     * Side effect to know about: `edit` schedules the controller's debounced
     * save, which writes the seeded state to the Paparazzi context's
     * SharedPreferences. That write is test-sandbox-local and never touches
     * production storage.
     */
    fun seedHomeState(
        servers: List<ServerNode>,
        groups: List<ServerGroup>,
        subscriptions: List<SubscriptionItem>,
        selectedServerId: String,
    ) {
        AppController.edit {
            it.copy(
                servers = servers,
                serverGroups = groups,
                subscriptions = subscriptions,
                selectedServerId = selectedServerId,
            )
        }
    }
}

/**
 * The app theme with an explicit light/dark switch (never the system
 * default: the Paparazzi host's ui-mode must not decide the golden) and
 * Chinese forced as the UI language (the host JVM locale must not decide
 * the golden either — [resolveSystemLanguage] reads `Locale.getDefault()`).
 */
@Composable
internal fun ScreenshotTheme(
    light: Boolean,
    content: @Composable () -> Unit,
) {
    // Set the process-global palette state synchronously, before the
    // first frame composes. MallocGfwTheme also sets it, but from a
    // SideEffect — under Paparazzi the first captured frame could then
    // still read the previous test's leftover value through the global
    // accessors (Background/Surface/...), which is how several light
    // goldens came out on the dark navy canvas while their
    // MaterialTheme-driven content was already light.
    applyThemePreference(light)
    MallocGfwTheme(lightTheme = light) {
        CompositionLocalProvider(LocalAppLanguage provides ResolvedLanguage.Chinese) {
            // Screens are shot without the scaffold, so nothing else
            // paints the page canvas: pad the content with the theme
            // Background (redesign phase 1). Without this the light
            // goldens rendered on Paparazzi's dark-grey default backdrop
            // and the real light page colour was never covered.
            Box(Modifier.fillMaxSize().background(Background)) {
                content()
            }
        }
    }
}
