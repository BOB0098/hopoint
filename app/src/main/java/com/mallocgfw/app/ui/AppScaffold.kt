package com.mallocgfw.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.Backdrop
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mallocgfw.app.model.AppScreen
import com.mallocgfw.app.model.ConnectionStatus
import com.mallocgfw.app.model.MainTab
import com.mallocgfw.app.model.ProxyMode
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.ui.theme.Background
import com.mallocgfw.app.ui.theme.Error
import com.mallocgfw.app.ui.theme.IsLightTheme
import com.mallocgfw.app.ui.theme.Outline
import com.mallocgfw.app.ui.theme.Primary
import com.mallocgfw.app.ui.theme.PrimaryStrong
import com.mallocgfw.app.ui.theme.Secondary
import com.mallocgfw.app.ui.theme.Success
import com.mallocgfw.app.ui.theme.Surface as SurfaceTone
import com.mallocgfw.app.ui.theme.SurfaceLow
import com.mallocgfw.app.ui.theme.TextPrimary
import com.mallocgfw.app.ui.theme.TextSecondary
import com.mallocgfw.app.xray.NodeLatencyTester
import java.util.Locale

/**
 * Root scaffold for the main tabs. Contract (scan 1.21): content is
 * called with zero padding — every screen applies mainScreenPadding()
 * itself, so a screen that forgets renders under the fixed top bar.
 * The tab bar floats above content; its height is published through
 * LocalBottomBarInset for screens to reserve space.
 */
@Composable
internal fun AppScaffold(
    screen: AppScreen,
    currentTab: MainTab,
    lightThemeEnabled: Boolean,
    onSelectTab: (MainTab) -> Unit,
    onToggleTheme: () -> Unit,
    onOpenScan: () -> Unit,
    onBack: () -> Unit = {},
    updateBadge: Boolean = false,
    /** The page this one was opened from, for pages reachable from more than one tab. */
    openedFrom: AppScreen? = null,
    /**
     * C11: the tab the import flow was opened from (importReturnTab in
     * MallocGfwApp). While Import / ConfirmImport is on screen the bar
     * highlights this tab instead of always highlighting Nodes; null
     * keeps the old Nodes highlight.
     */
    importSourceTab: MainTab? = null,
    /**
     * Nodes-page top-bar actions (user feedback 2026-12-04): locate +
     * one-tap latency + download test, in the same row as "+". Null =
     * not the Nodes page, or no subscription group yet — only "+" shows.
     * The triggers are hoisted state in MallocGfwApp; ServersScreen
     * observes the nonces.
     */
    onServersLocate: (() -> Unit)? = null,
    serversLocateEnabled: Boolean = false,
    onServersTestLatency: (() -> Unit)? = null,
    onServersTestDownload: (() -> Unit)? = null,
    /** F7: long-press the download button for the speed-test settings. */
    onServersOpenSpeedTestSettings: (() -> Unit)? = null,
    /**
     * B2: the running group download's progress ("12/332", null when
     * idle) and its stop entry. The top-bar download button shows the
     * progress and stops the run while it is active.
     */
    downloadGroupProgress: String? = null,
    onServersStopDownload: (() -> Unit)? = null,
    serversActionsEnabled: Boolean = false,
    hideTimeoutProxies: Boolean = false,
    onServersHideTimeoutChange: ((Boolean) -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    // Everything under the tab bar is recorded so the glass can refract it.
    val backdrop = rememberLayerBackdrop()
    val navigationBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomInset = navigationBottom + GlassTabBarHeight + TabBarBottomMargin + Spacing.Medium
    CompositionLocalProvider(LocalBottomBarInset provides bottomInset) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(backdrop)
                    .background(Background),
            ) {
                content(PaddingValues(0.dp))
                if (screenHasFixedMainTopBar(screen)) {
                    FixedMainTopBar(
                        screen = screen,
                        onOpenScan = onOpenScan,
                        onBack = onBack,
                        onServersLocate = onServersLocate,
                        serversLocateEnabled = serversLocateEnabled,
                        onServersTestLatency = onServersTestLatency,
                        onServersTestDownload = onServersTestDownload,
                        onServersOpenSpeedTestSettings = onServersOpenSpeedTestSettings,
                        downloadGroupProgress = downloadGroupProgress,
                        onServersStopDownload = onServersStopDownload,
                        serversActionsEnabled = serversActionsEnabled,
                        hideTimeoutProxies = hideTimeoutProxies,
                        onServersHideTimeoutChange = onServersHideTimeoutChange,
                    )
                }
            }
            FloatingTabBar(
                // Subscription management opens from Nodes as well as after an
                // import: highlight the tab it was opened from.
                screen = if (screen == AppScreen.Subscriptions && openedFrom != null) openedFrom else screen,
                currentTab = currentTab,
                importSourceTab = importSourceTab,
                onSelectTab = onSelectTab,
                backdrop = backdrop,
                settingsBadge = updateBadge,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

private val TabBarBottomMargin = Spacing.Medium

/**
 * The selected-row highlight (P0 L3). One computation for the concept;
 * the LiquidGlassTabBar lens keeps its own stronger fill because it
 * sits over a live glass backdrop, not a flat row — see the note there.
 * Alphas are the strongest tint under which the latency tiers still
 * pass the 3:1 large-text bar on the selected row: light 8% (Success
 * 3.06 / Warning 3.10 / Error 3.57), dark 16% (7.42 / 7.25 / 4.61).
 * At 12% light the Success tier fell to 2.92:1. The name stays
 * TextPrimary Bold on it (16.56:1 light, 11.45:1 dark).
 * TODO(P1): promote to UiTokens.SelectedRowBackgroundColor (UiTokens.kt
 * is P1-owned; this batch cannot add the token).
 */
internal val SelectedRowBackgroundColor: Color
    get() = Primary.copy(alpha = if (IsLightTheme) 0.08f else 0.16f)

/** Four top-level tabs (2026-12-04, user decision (a), superseding the
 * 3-tab decision): 首页 / 节点 / 配置 / 设置 (FlClash order: 仪表盘 /
 * 代理 / 配置 / 工具). Rules lives under Settings → 路由 and Me is
 * dismantled, so neither has a tab anymore. Import has no tab of its own:
 * while the import flow is open, the tab it was opened from is
 * highlighted (C11 — since 12-04 the only entry is the "+ 添加链接"
 * capsule on the Config page, so entering from there highlights 配置).
 * Plain Chinese names (research §7.10). */
private val VisibleTabs = listOf(
    MainTab.Home to GlassTabItem("首页", Icons.Rounded.Home),
    MainTab.Servers to GlassTabItem("节点", Icons.Rounded.Dns),
    MainTab.Subscriptions to GlassTabItem("配置", Icons.Rounded.Inventory2),
    MainTab.Settings to GlassTabItem("设置", Icons.Rounded.Settings),
)

@Composable
private fun FloatingTabBar(
    screen: AppScreen,
    currentTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    settingsBadge: Boolean = false,
    /** C11: the tab the import flow was opened from; the import screens highlight it. */
    importSourceTab: MainTab? = null,
) {
    val tabs = VisibleTabs.map { it.first }
    val screenTab = if (screenMatchesTab(screen, MainTab.Import)) {
        importSourceTab ?: MainTab.Servers
    } else {
        tabs.firstOrNull { tab -> screenMatchesTab(screen, tab) }
    }
    val activeTab = screenTab ?: if (currentTab == MainTab.Import) MainTab.Servers else currentTab
    val selectedIndex = tabs.indexOf(activeTab).coerceAtLeast(0)
    LiquidGlassTabBar(
        items = VisibleTabs.map { (tab, item) ->
            if (tab == MainTab.Settings && settingsBadge) GlassTabItem(item.label, item.icon, badge = true) else item
        },
        selectedIndex = selectedIndex,
        onSelect = { index -> onSelectTab(tabs[index]) },
        backdrop = backdrop,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            // 16dp, not 20dp: the pill's edges sit on the shared page
            // margin (better-layout, "Align to shared edges" +
            // "Inset buttons from the edges"), so the bar lines up with
            // the cards and titles above it. Pill grows 8dp wider.
            .padding(start = Spacing.XLarge, end = Spacing.XLarge, bottom = TabBarBottomMargin),
    )
}

internal fun screenMatchesTab(screen: AppScreen, tab: MainTab): Boolean {
    return when (tab) {
        MainTab.Home -> screen == AppScreen.Home || screen == AppScreen.QrScanner
        MainTab.Servers -> screen == AppScreen.Servers || screen == AppScreen.NodeDetail ||
            screen == AppScreen.LocalNodeBuilder || screen == AppScreen.PreProxyNodePicker || screen == AppScreen.AutoSelect
        // Settings owns two former top-level destinations as sub-routes:
        // the Rules screens (Settings → 路由, research §7.1) and the
        // former Me screens (Settings itself plus its detail screens).
        MainTab.Settings -> screen == AppScreen.Rules || screen == AppScreen.RuleSourceDetail || screen == AppScreen.AddRuleSource ||
            screen == AppScreen.CustomRules || screen == AppScreen.DefaultRules ||
            screen == AppScreen.PerApp || screen == AppScreen.PerAppNodePicker ||
            screen == AppScreen.MediaRouting || screen == AppScreen.MediaRoutingNodePicker ||
            screen == AppScreen.Settings || screen == AppScreen.SettingsGeneral ||
            screen == AppScreen.SettingsAdvanced || screen == AppScreen.Diagnostics ||
            screen == AppScreen.Permission || screen == AppScreen.LogViewer || screen == AppScreen.Update ||
            screen == AppScreen.OpenSourceLicenses || screen == AppScreen.About || screen == AppScreen.Tailscale || screen == AppScreen.Mcp ||
            screen == AppScreen.Stats || screen == AppScreen.WifiRules
        MainTab.Subscriptions -> screen == AppScreen.Subscriptions || screen == AppScreen.SubscriptionOverride
        MainTab.Import -> screen == AppScreen.Import || screen == AppScreen.ConfirmImport
    }
}

internal fun screenHasFixedMainTopBar(screen: AppScreen): Boolean {
    return screen in setOf(
        AppScreen.Home,
        AppScreen.Servers,
        AppScreen.Import,
    )
}

@Composable
internal fun FixedMainTopBar(
    screen: AppScreen,
    onOpenScan: () -> Unit,
    onBack: () -> Unit,
    onServersLocate: (() -> Unit)? = null,
    serversLocateEnabled: Boolean = false,
    onServersTestLatency: (() -> Unit)? = null,
    onServersTestDownload: (() -> Unit)? = null,
    onServersOpenSpeedTestSettings: (() -> Unit)? = null,
    downloadGroupProgress: String? = null,
    onServersStopDownload: (() -> Unit)? = null,
    serversActionsEnabled: Boolean = false,
    hideTimeoutProxies: Boolean = false,
    onServersHideTimeoutChange: ((Boolean) -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(FixedTopBarSurfaceColor),
    ) {
        MainTopBar(
            screen = screen,
            onOpenScan = onOpenScan,
            onBack = onBack,
            onServersLocate = onServersLocate,
            serversLocateEnabled = serversLocateEnabled,
            onServersTestLatency = onServersTestLatency,
            onServersTestDownload = onServersTestDownload,
            onServersOpenSpeedTestSettings = onServersOpenSpeedTestSettings,
            downloadGroupProgress = downloadGroupProgress,
            onServersStopDownload = onServersStopDownload,
            serversActionsEnabled = serversActionsEnabled,
            hideTimeoutProxies = hideTimeoutProxies,
            onServersHideTimeoutChange = onServersHideTimeoutChange,
        )
    }
}

/** Large page title on the left, contextual round actions on the right. */
@Composable
internal fun MainTopBar(
    screen: AppScreen,
    onOpenScan: () -> Unit,
    onBack: () -> Unit = {},
    onServersLocate: (() -> Unit)? = null,
    serversLocateEnabled: Boolean = false,
    onServersTestLatency: (() -> Unit)? = null,
    onServersTestDownload: (() -> Unit)? = null,
    onServersOpenSpeedTestSettings: (() -> Unit)? = null,
    downloadGroupProgress: String? = null,
    onServersStopDownload: (() -> Unit)? = null,
    serversActionsEnabled: Boolean = false,
    hideTimeoutProxies: Boolean = false,
    onServersHideTimeoutChange: ((Boolean) -> Unit)? = null,
) {
    val title = when (screen) {
        AppScreen.Home -> APP_BRAND_NAME
        AppScreen.Servers -> uiText("节点", "Nodes")
        AppScreen.Import -> uiText("添加节点", "Add nodes")
        else -> ""
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            // (a11y) min-height, not fixed height: at large system font
            // scale the 28sp title grows past 56dp and a fixed height
            // clips it; min-height lets the bar grow instead.
            .heightIn(min = ButtonHeight.Large)
            .padding(horizontal = Spacing.XLarge),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // "Add nodes" used to be a tab; it is now opened from the Nodes page's
        // "+", so it needs a way back like any other sub-page.
        if (screen == AppScreen.Import) {
            IconButtonCard(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                // TalkBack name (was unnamed: the button announced only
                // "button"). The back arrow has no adjacent text.
                contentDescription = uiText("返回", "Back", "Назад"),
                onClick = onBack,
            )
            Spacer(modifier = Modifier.width(Spacing.ContentPadding))
        }
        // No brand mark here: Home used to carry a 30dp launcher icon plus
        // a 6dp gap, so its title started at x=52 while the other three
        // tabs start at x=16 (better-layout, "Align to shared edges").
        // The brand name itself is the title, so nothing is lost.
        Text(
            title,
            color = TextPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = TypeScale.PageTitle,
            lineHeight = TypeScale.PageTitleLine,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (screen) {
                AppScreen.Home, AppScreen.Import -> IconButtonCard(
                    icon = Icons.Rounded.QrCodeScanner,
                    // TalkBack name (was unnamed).
                    contentDescription = uiText("扫码导入", "Scan to import", "Сканировать"),
                    onClick = onOpenScan,
                )
                AppScreen.Servers -> {
                    // The three node actions live in this row now (user
                    // feedback 2026-12-04: the standalone action row
                    // under the chips cost a grid row): locate + one-tap
                    // latency + download test, then the "隐藏超时代理"
                    // switch. Icon buttons, not pills — pills plus the
                    // menu would squeeze the title. The "+" moved to the
                    // 配置 tab's top bar (user feedback 2026-12-04):
                    // adding nodes belongs with the subscriptions. The
                    // switch used to live in a ⋮ menu (FlClash proxies
                    // ⋮ menu, same position, one item); user feedback
                    // 2026-12-04: one item does not deserve a menu, so
                    // it sits here as the app's own TogglePill next to
                    // the speed-test buttons, with a timer-off icon so
                    // the bare pill says what it switches. Hidden until
                    // a subscription group exists (the old row was too).
                    if (serversActionsEnabled) {
                        IconButtonCard(
                            icon = Icons.Rounded.MyLocation,
                            contentDescription = uiText("滚动到已选节点", "Scroll to selected node", "К выбранному узлу"),
                            onClick = { onServersLocate?.invoke() },
                            tint = TextSecondary,
                            enabled = serversLocateEnabled,
                        )
                        IconButtonCard(
                            icon = Icons.Rounded.Bolt,
                            contentDescription = uiText("测延迟", "Test latency", "Задержка"),
                            onClick = { onServersTestLatency?.invoke() },
                            tint = Primary,
                        )
                        if (downloadGroupProgress != null) {
                            // B2 (FlClash bolt-becomes-spinner, adapted:
                            // Hopoint's download run is serial and can
                            // last ~55 min, so the button must also stop
                            // it): while a group download runs, this
                            // button IS the progress readout ("12/332")
                            // and the stop entry — tapping it cancels the
                            // run (stopGroupDownload). Same control that
                            // opened the dialog, no second stop button
                            // anywhere; the guard text "请等它完成或先停止"
                            // is true now that stopping exists.
                            // uiText is @Composable: resolve the string
                            // here, not inside Modifier.semantics (not a
                            // @Composable context — the compiler rejects
                            // @Composable calls there).
                            val downloadProgressDesc = uiText(
                                "下载测速进行中 $downloadGroupProgress，点按停止",
                                "Download test in progress $downloadGroupProgress, tap to stop",
                                "Идёт проверка загрузки $downloadGroupProgress, нажмите, чтобы остановить",
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.semantics(mergeDescendants = true) {
                                    contentDescription = downloadProgressDesc
                                },
                            ) {
                                Text(
                                    downloadGroupProgress,
                                    color = TextSecondary,
                                    fontSize = TypeScale.Meta,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                IconButtonCard(
                                    icon = Icons.Rounded.Stop,
                                    contentDescription = null,
                                    onClick = { onServersStopDownload?.invoke() },
                                    tint = Error,
                                )
                            }
                        } else {
                            IconButtonCard(
                                icon = Icons.Rounded.Download,
                                contentDescription = uiText("下载测试", "Download test", "Тест загрузки"),
                                onClick = { onServersTestDownload?.invoke() },
                                onLongClick = onServersOpenSpeedTestSettings,
                                onLongClickLabel = uiText("打开测速设置", "Open speed test settings", "Открыть настройки проверки скорости"),
                                tint = Primary,
                            )
                        }
                        // The switch itself announces 开/关 (TogglePill
                        // carries the Switch role); the merged semantics
                        // give it the full name for TalkBack.
                        // uiText is @Composable: resolve it here, not
                        // inside Modifier.semantics (not a @Composable
                        // context).
                        val hideTimeoutDesc = uiText("隐藏超时代理", "Hide timed-out proxies", "Скрывать прокси с таймаутом")
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.semantics(mergeDescendants = true) {
                                contentDescription = hideTimeoutDesc
                            },
                        ) {
                            Icon(
                                Icons.Rounded.TimerOff,
                                contentDescription = null,
                                tint = TextSecondary,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            TogglePill(
                                checked = hideTimeoutProxies,
                                onClick = { onServersHideTimeoutChange?.invoke(!hideTimeoutProxies) },
                            )
                        }
                    }
                }
                else -> Unit
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)?,
    onAction: (() -> Unit)? = null,
    actionIcon: ImageVector = Icons.Rounded.Settings,
    /** TalkBack name for the [onAction] button; defaults to Settings. */
    actionContentDescription: String? = null,
    // W4 (subscriptions flat, research §7.6): the subscriptions AppBar needs
    // TWO actions (sync all + sort) and the old single onAction cannot hold
    // them. When supplied, this slot renders instead; every existing caller
    // keeps the single-action / 44dp-spacer behavior unchanged.
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    // The subtitle is rendered as a second line under the title (scan
    // 1.22): it used to be accepted and silently dropped.
    CenterAlignedTopAppBar(
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = uiText(title),
                    color = TextPrimary,
                    fontSize = TypeScale.CardTitle,
                    lineHeight = TypeScale.CardTitleLine,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = uiText(subtitle),
                        color = TextSecondary,
                        fontSize = TypeScale.Meta,
                        lineHeight = TypeScale.MetaLine,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        navigationIcon = {
            if (onBack != null) {
                IconButtonCard(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    // TalkBack name (was unnamed).
                    contentDescription = uiText("返回", "Back", "Назад"),
                    onClick = onBack,
                )
            }
        },
        actions = {
            if (actions != null) {
                actions()
            } else if (onAction != null) {
                IconButtonCard(
                    icon = actionIcon,
                    // TalkBack name (was unnamed); the default icon is
                    // Settings, so that is the default name.
                    contentDescription = actionContentDescription
                        ?: uiText("设置", "Settings", "Настройки"),
                    onClick = onAction,
                )
            } else {
                Spacer(modifier = Modifier.width(44.dp))
            }
        },
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
            containerColor = Color.Transparent,
            titleContentColor = TextPrimary,
        ),
        modifier = Modifier.statusBarsPadding(),
    )
}

/**
 * Display-only staleness rule for a row's latency (research pattern 6):
 * a measured latency older than this is shown faded with a moon icon,
 * never as if it were fresh. No engine freshness window exists for
 * display, and AutoSelect's window is tied to its check-interval setting
 * (AutoSelect.kt: freshMs comes from checkIntervalMinutes), so 24h is the
 * stable, explainable rule. The row is the only place that needs it.
 */
internal const val NodeLatencyStaleAfterMs = 24L * 60L * 60L * 1000L

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun ServerCard(
    server: ServerNode,
    selected: Boolean,
    latencyTesting: Boolean,
    onClick: () -> Unit,
    onTestLatency: () -> Unit,
    downloadTesting: Boolean = false,
    // P3-A: shared-transition scopes + key prefix ("servers"), null until
    // the caller threads them through. See sharedElementOrSelf in
    // MallocGfwApp.kt. The Nodes page threads them into ServerGridCard;
    // ManualNodesScreen leaves them null.
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    sharedKeyPrefix: String? = null,
) {
    val highlightedPreProxy = server.hasPreProxyConfigured()
    val fallbackConfigured = server.hasFallbackConfigured()
    val fallbackUnsupported = fallbackConfigured && !NodeLatencyTester.supportsHeartbeatFallback(server)
    val flag = leadingFlagEmoji(server.name)
    // The avatar already shows a leading flag; don't repeat it in the name.
    val displayName = flag?.let { server.name.removePrefix(it).trimStart() }?.ifBlank { null } ?: server.name
    // Subtitle order (research pattern 5: safety label first, then
    // protocol, then status words): 不安全 → protocol → region → 收藏 →
    // 前置/备用. Region only when known and not already obvious from a
    // flag in the name.
    val subtitle = buildList {
        // Plaintext transport, in words (see isPlaintextTransport below).
        if (isPlaintextTransport(server)) add(uiText("不安全"))
        server.protocol.takeIf { it.isNotBlank() }?.let { add(protocolDisplayName(it)) }
        server.region.takeIf { it.isNotBlank() && it != "未标注" && flag == null }?.let { add(uiText(it)) }
        // Favourite is a word in the subtitle now, not a row icon.
        if (server.favorite) add(uiText("收藏"))
        if (highlightedPreProxy) add(uiText("前置"))
        if (fallbackConfigured) add(uiText(if (fallbackUnsupported) "备用不可用" else "备用"))
    }.joinToString(" · ")
    // Stale when a measurement exists but is older than the display rule
    // above. latencyTestedAtMs == 0 (never stamped, e.g. a legacy save)
    // counts as stale: its age is unknown, so it must not read as fresh.
    val isStaleLatency = server.latencyMs > 0 &&
        System.currentTimeMillis() - server.latencyTestedAtMs > NodeLatencyStaleAfterMs
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // Hiddify fixes the row at 72dp; Hopoint uses a minimum so a
            // 2-line name grows the row instead of clipping — the
            // deviation is deliberate (better-layout, "Plan for growth
            // and clipping").
            .heightIn(min = 72.dp)
            .clip(Radius.LargeShape)
            .background(if (selected) SelectedRowBackgroundColor else Color.Transparent)
            // Selected is unmistakable three ways, not one faint tint:
            // filled background + 1.dp Primary border + check avatar
            // (better-accessibility 1.4.1: never colour alone). The name
            // stays TextPrimary Bold — Primary text on the tint fails
            // 4.5:1 in light (3.01:1 measured), so it is not used.
            .border(
                width = 1.dp,
                color = if (selected) Primary else Color.Transparent,
                shape = Radius.LargeShape,
            )
            // TalkBack action label: tap selects an unselected row and
            // opens the detail of the already-selected one; the label
            // says which (was just "double tap to activate").
            .clickable(
                onClickLabel = if (selected) {
                    uiText("打开详情", "Open details", "Открыть")
                } else {
                    uiText("选择节点", "Select node", "Выбрать узел")
                },
                onClick = onClick,
            )
            .semantics { this.selected = selected }
            .padding(start = Spacing.ContentPadding, end = Spacing.ContentPadding, top = Spacing.Medium, bottom = Spacing.Medium),
        verticalAlignment = Alignment.CenterVertically,
        // 12.dp, not 8.dp, between the row's children: the avatar is
        // 40.dp now and the latency column is capped at 88.dp, so the
        // name column keeps its width from the two-line wrap instead
        // of the gaps (better-layout, "Plan for growth and clipping").
        horizontalArrangement = Arrangement.spacedBy(Spacing.ContentPadding),
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Check,
                    // Decorative: the selected background, border and
                    // bold name already mark the row as selected.
                    contentDescription = null,
                    tint = AccentContentColor,
                    modifier = Modifier.size(IconSize.Standard),
                )
            }
        } else {
            // P3-A: avatar side of the shared pair with the detail header
            // (key "node-avatar-<prefix>-<id>"). A selected row shows a
            // check instead of the avatar, so it has nothing to share.
            Box(
                modifier = Modifier.sharedElementOrSelf(
                    key = sharedKeyPrefix?.let { "node-avatar-$it-${server.id}" },
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                ),
            ) {
                NodeAvatar(server = server, size = 40.dp)
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayName,
                color = TextPrimary,
                fontSize = TypeScale.ListTitle,
                lineHeight = TypeScale.ListTitleLine,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                // Two lines, not one: a long name wraps instead of
                // cutting its identifying tail to "TROJAN-…" — the way
                // back for a still-long name is the detail screen,
                // which shows the full name.
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                // P3-A: name side of the shared pair ("node-<prefix>-<id>").
                modifier = Modifier.sharedElementOrSelf(
                    key = sharedKeyPrefix?.let { "node-$it-${server.id}" },
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                ),
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .clip(Radius.SmallShape)
                // TalkBack action label (was just the number/bolt +
                // "double tap to activate" with no stated action).
                .clickable(
                    onClickLabel = uiText("测试延迟", "Test latency", "Проверить задержку"),
                    onClick = onTestLatency,
                )
                .heightIn(min = TouchTarget.Min)
                // Cap: the widest honest values ("9999 ms" at
                // SectionTitle, "12.5 MB/s" at Tiny) plus the 16.dp
                // padding fit in 88.dp. Anything wider would squeeze
                // the node name, so it ellipsizes inside the cap
                // instead of growing.
                .widthIn(min = TouchTarget.Min, max = 88.dp)
                .padding(horizontal = Spacing.Medium, vertical = Spacing.Small),
            contentAlignment = Alignment.Center,
        ) {
            // Latency states (research patterns 4 and 6): never blank.
            // Testing shows LatencyText's "…" — in progress is honest.
            // Fresh shows the number; stale keeps the last number faded
            // with a moon; untested shows a bolt + "待测速" (the user's
            // 2026-12-04 11:12 wording, never "--"); failed shows a red
            // "失败". Every state taps through to onTestLatency — the
            // whole trailing box is the tap target (min 48.dp).
            Column(horizontalAlignment = Alignment.End) {
                when {
                    latencyTesting -> LatencyText(
                        latencyMs = server.latencyMs,
                        testing = true,
                        fontSize = TypeScale.SectionTitle,
                        lineHeight = TypeScale.SectionTitleLine,
                    )
                    server.latencyMs > 0 && !isStaleLatency -> LatencyText(
                        latencyMs = server.latencyMs,
                        fontSize = TypeScale.SectionTitle,
                        lineHeight = TypeScale.SectionTitleLine,
                    )
                    server.latencyMs > 0 -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.XSmall),
                    ) {
                        // Hiddify resting state: keep the last latency
                        // at 0.55 alpha + a moon icon beside it.
                        Box(modifier = Modifier.alpha(0.55f)) {
                            LatencyText(
                                latencyMs = server.latencyMs,
                                fontSize = TypeScale.SectionTitle,
                                lineHeight = TypeScale.SectionTitleLine,
                            )
                        }
                        Icon(
                            Icons.Rounded.NightlightRound,
                            // Decorative: the faded number is the
                            // information; the moon only marks it stale.
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(IconSize.Small),
                        )
                    }
                    server.latencyTestedAtMs > 0L -> Text(
                        // B9: the grid card shows the reason (timeout /
                        // refused / DNS), not bare "failed" — same label
                        // here, so the manual-nodes list says why too.
                        text = latencyFailureShortLabel(server.latencyError),
                        color = Error,
                        fontSize = TypeScale.Meta,
                        lineHeight = TypeScale.MetaLine,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    else -> {
                        Icon(
                            Icons.Rounded.Bolt,
                            contentDescription = uiText("测速", "Test latency", "Проверить"),
                            tint = Primary,
                            modifier = Modifier.size(IconSize.Standard),
                        )
                        Text(
                            text = uiText("待测速", "Not tested yet", "Не проверено"),
                            color = TextSecondary,
                            fontSize = TypeScale.Meta,
                            lineHeight = TypeScale.MetaLine,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
                // The last download test, under the latency.
                when {
                    downloadTesting -> DownloadSpeedText(null, testing = true)
                    server.downloadBps != 0L -> DownloadSpeedText(server.downloadBps)
                }
            }
        }
    }
}

/**
 * True only for a transport with no encryption of its own without TLS:
 * VLESS and Trojan send plaintext when [ServerNode.security] is none.
 * Shadowsocks, VMess ("auto"), Hysteria2 and the rest encrypt at the
 * protocol layer, so their "NONE" is not "not secure" and gets no label.
 */
internal fun isPlaintextTransport(server: ServerNode): Boolean {
    val protocol = server.protocol.trim().uppercase(Locale.ROOT)
    if (protocol != "VLESS" && protocol != "TROJAN") return false
    return server.security.trim().uppercase(Locale.ROOT) in setOf("", "NONE")
}

/** A download test result: the speed, "failed", or "testing…". */
@Composable
internal fun DownloadSpeedText(bytesPerSecond: Long?, testing: Boolean = false) {
    Text(
        text = when {
            testing -> uiText("测速中…", "Testing…", "Проверка…")
            bytesPerSecond == null || bytesPerSecond == com.mallocgfw.app.model.DOWNLOAD_FAILED -> uiText("测速失败", "Test failed", "Сбой проверки")
            else -> formatRate(bytesPerSecond)
        },
        color = if (testing) Primary else if (bytesPerSecond == com.mallocgfw.app.model.DOWNLOAD_FAILED) Error else TextSecondary,
        fontSize = TypeScale.Tiny,
        lineHeight = TypeScale.TinyLine,
        maxLines = 1,
        // Tabular digits (better-typography, "Tabular numbers on
        // changing values"): the speed re-renders as it is measured,
        // and proportional digits would jitter the column width.
        // Ellipsis pairs with the 88dp cap on the latency column.
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(fontFeatureSettings = "tnum"),
    )
}

internal fun ServerNode.hasPreProxyConfigured(): Boolean = preProxyNodeId.isNotBlank()

/** A regional-indicator flag emoji at the start of [name], e.g. "🇯🇵 Tokyo" → "🇯🇵". */
internal fun leadingFlagEmoji(name: String): String? {
    val trimmed = name.trimStart()
    if (trimmed.length < 4) return null
    val first = trimmed.codePointAt(0)
    val second = trimmed.codePointAt(Character.charCount(first))
    val isIndicator = { cp: Int -> cp in 0x1F1E6..0x1F1FF }
    return if (isIndicator(first) && isIndicator(second)) trimmed.substring(0, 4) else null
}

/** Protocol labels as people write them, instead of all caps. */
internal fun protocolDisplayName(raw: String): String = when (raw.trim().uppercase(Locale.ROOT)) {
    "VLESS" -> "VLESS"
    "VMESS" -> "VMess"
    "TROJAN" -> "Trojan"
    "SHADOWSOCKS", "SS" -> "Shadowsocks"
    "SHADOWSOCKSR", "SSR" -> "SSR"
    "HYSTERIA2", "HY2" -> "Hysteria2"
    "HYSTERIA" -> "Hysteria"
    "TUIC" -> "TUIC"
    "ANYTLS" -> "AnyTLS"
    "WIREGUARD" -> "WireGuard"
    "SOCKS", "SOCKS5" -> "SOCKS5"
    "HTTP", "HTTP PROXY" -> "HTTP"
    "SNELL" -> "Snell"
    "MIERU" -> "Mieru"
    "SSH" -> "SSH"
    else -> raw.trim()
}

internal fun ServerNode.hasFallbackConfigured(): Boolean = fallbackNodeId.isNotBlank()
