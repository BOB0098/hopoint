package com.mallocgfw.app.ui

import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mallocgfw.app.R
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
import com.mallocgfw.app.ui.theme.Warning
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
    onOpenImport: () -> Unit = { onSelectTab(MainTab.Import) },
    onBack: () -> Unit = {},
    updateBadge: Boolean = false,
    /** The page this one was opened from, for pages reachable from more than one tab. */
    openedFrom: AppScreen? = null,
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
                        onOpenImport = onOpenImport,
                        onBack = onBack,
                    )
                }
            }
            FloatingTabBar(
                // Subscription management opens from Me as well as after an
                // import (Nodes): highlight the tab it was opened from.
                screen = if (screen == AppScreen.Subscriptions && openedFrom != null) openedFrom else screen,
                currentTab = currentTab,
                onSelectTab = onSelectTab,
                backdrop = backdrop,
                meBadge = updateBadge,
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
 * TODO(P1): promote to UiTokens.SelectedRowBackgroundColor (UiTokens.kt
 * is P1-owned; this batch cannot add the token).
 */
internal val SelectedRowBackgroundColor: Color
    get() = Primary.copy(alpha = if (IsLightTheme) 0.06f else 0.12f)

/** Import lives behind the "+" on the Nodes tab, so it highlights Nodes. */
private val VisibleTabs = listOf(
    MainTab.Home to GlassTabItem("首页", Icons.Rounded.Home),
    MainTab.Servers to GlassTabItem("节点", Icons.Rounded.Dns),
    MainTab.Rules to GlassTabItem("规则", Icons.Rounded.Description),
    MainTab.Me to GlassTabItem("我的", Icons.Rounded.Person),
)

@Composable
private fun FloatingTabBar(
    screen: AppScreen,
    currentTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    meBadge: Boolean = false,
) {
    val tabs = VisibleTabs.map { it.first }
    val screenTab = tabs.firstOrNull { tab ->
        screenMatchesTab(screen, tab) || (tab == MainTab.Servers && screenMatchesTab(screen, MainTab.Import))
    }
    val activeTab = screenTab ?: if (currentTab == MainTab.Import) MainTab.Servers else currentTab
    val selectedIndex = tabs.indexOf(activeTab).coerceAtLeast(0)
    LiquidGlassTabBar(
        items = VisibleTabs.map { (tab, item) ->
            if (tab == MainTab.Me && meBadge) GlassTabItem(item.label, item.icon, badge = true) else item
        },
        selectedIndex = selectedIndex,
        onSelect = { index -> onSelectTab(tabs[index]) },
        backdrop = backdrop,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = Spacing.XXLarge, end = Spacing.XXLarge, bottom = TabBarBottomMargin),
    )
}

internal fun screenMatchesTab(screen: AppScreen, tab: MainTab): Boolean {
    return when (tab) {
        MainTab.Home -> screen == AppScreen.Home || screen == AppScreen.QrScanner
        MainTab.Servers -> screen == AppScreen.Servers || screen == AppScreen.NodeDetail ||
            screen == AppScreen.LocalNodeBuilder || screen == AppScreen.PreProxyNodePicker || screen == AppScreen.AutoSelect
        MainTab.Rules -> screen == AppScreen.Rules || screen == AppScreen.RuleSourceDetail || screen == AppScreen.AddRuleSource ||
            screen == AppScreen.CustomRules || screen == AppScreen.DefaultRules ||
            screen == AppScreen.PerApp || screen == AppScreen.PerAppNodePicker ||
            screen == AppScreen.MediaRouting || screen == AppScreen.MediaRoutingNodePicker
        MainTab.Import -> screen == AppScreen.Import || screen == AppScreen.ConfirmImport || screen == AppScreen.Subscriptions
        MainTab.Me -> screen == AppScreen.Me || screen == AppScreen.Diagnostics ||
            screen == AppScreen.Settings || screen == AppScreen.Permission || screen == AppScreen.LogViewer || screen == AppScreen.Update ||
            screen == AppScreen.OpenSourceLicenses || screen == AppScreen.About || screen == AppScreen.Tailscale || screen == AppScreen.Mcp ||
            screen == AppScreen.Stats || screen == AppScreen.WifiRules
    }
}

internal fun screenHasFixedMainTopBar(screen: AppScreen): Boolean {
    return screen in setOf(
        AppScreen.Home,
        AppScreen.Servers,
        AppScreen.Rules,
        AppScreen.Import,
        AppScreen.Me,
    )
}

@Composable
internal fun FixedMainTopBar(
    screen: AppScreen,
    onOpenScan: () -> Unit,
    onOpenImport: () -> Unit,
    onBack: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(FixedTopBarSurfaceColor),
    ) {
        MainTopBar(
            screen = screen,
            onOpenScan = onOpenScan,
            onOpenImport = onOpenImport,
            onBack = onBack,
        )
    }
}

/** Large page title on the left, contextual round actions on the right. */
@Composable
internal fun MainTopBar(
    screen: AppScreen,
    onOpenScan: () -> Unit,
    onOpenImport: () -> Unit,
    onBack: () -> Unit = {},
) {
    val title = when (screen) {
        AppScreen.Home -> APP_BRAND_NAME
        AppScreen.Servers -> uiText("节点", "Nodes")
        AppScreen.Rules -> uiText("规则", "Rules")
        AppScreen.Import -> uiText("添加节点", "Add nodes")
        AppScreen.Me -> uiText("我的", "Me")
        else -> ""
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(ButtonHeight.Large)
            .padding(horizontal = Spacing.XLarge),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // "Add nodes" used to be a tab; it is now opened from the Nodes page's
        // "+", so it needs a way back like any other sub-page.
        if (screen == AppScreen.Import) {
            IconButtonCard(icon = Icons.AutoMirrored.Rounded.ArrowBack, onClick = onBack)
            Spacer(modifier = Modifier.width(Spacing.ContentPadding))
        }
        if (screen == AppScreen.Home) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                // Decorative: the brand title beside it carries the meaning.
                contentDescription = null,
                contentScale = ContentScale.Crop,
                // No scale(): the mark renders at its asset size inside
                // the slot, so it cannot paint over the title.
                modifier = Modifier.size(IconSize.Large),
            )
            Spacer(modifier = Modifier.width(Spacing.Small))
        }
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
                AppScreen.Home, AppScreen.Import -> IconButtonCard(icon = Icons.Rounded.QrCodeScanner, onClick = onOpenScan)
                AppScreen.Servers -> IconButtonCard(
                    icon = Icons.Rounded.Add,
                    onClick = onOpenImport,
                    tint = AccentContentColor,
                    background = Primary,
                )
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
                IconButtonCard(icon = Icons.AutoMirrored.Rounded.ArrowBack, onClick = onBack)
            }
        },
        actions = {
            if (onAction != null) {
                IconButtonCard(icon = actionIcon, onClick = onAction)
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

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun ServerCard(
    server: ServerNode,
    selected: Boolean,
    latencyTesting: Boolean,
    onClick: () -> Unit,
    onOpenDetail: () -> Unit,
    onToggleFavorite: () -> Unit,
    onTestLatency: () -> Unit,
    onDelete: (() -> Unit)? = null,
    downloadTesting: Boolean = false,
    // P3-A: shared-transition scopes + key prefix ("servers"), null until
    // the caller threads them through. See sharedElementOrSelf in
    // MallocGfwApp.kt. NOTE: ServerCard is only rendered by GroupSectionCard
    // (ServerGroupComponents.kt, workstream B's file), which does not yet
    // pass these through from ServersScreen — until that one-line
    // pass-through lands, the Servers-row side of the pair stays inert and
    // only the Home-card side animates. The detail side is already wired.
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
    val subtitle = buildList {
        server.protocol.takeIf { it.isNotBlank() }?.let { add(protocolDisplayName(it)) }
        // Region only when known and not already obvious from a flag in the name.
        server.region.takeIf { it.isNotBlank() && it != "未标注" && flag == null }?.let { add(uiText(it)) }
        if (highlightedPreProxy) add(uiText("前置"))
        if (fallbackConfigured) add(uiText(if (fallbackUnsupported) "备用不可用" else "备用"))
    }.joinToString(" · ")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) SelectedRowBackgroundColor else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(start = Spacing.XLarge, end = Spacing.ContentPadding, top = Spacing.ContentPadding, bottom = Spacing.ContentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.ContentPadding),
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Check,
                    // Decorative: the selected background and primary name
                    // already mark the row as selected.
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
                NodeAvatar(server = server, size = 32.dp)
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayName,
                color = if (selected) Primary else TextPrimary,
                fontSize = TypeScale.Body,
                lineHeight = TypeScale.BodyLine,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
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
                    fontSize = TypeScale.Tiny,
                    lineHeight = TypeScale.TinyLine,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .clip(Radius.SmallShape)
                .clickable(onClick = onTestLatency)
                .heightIn(min = TouchTarget.Min)
                .widthIn(min = TouchTarget.Min)
                .padding(horizontal = Spacing.Small, vertical = Spacing.Small),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.End) {
                LatencyText(latencyMs = server.latencyMs, testing = latencyTesting)
                // The last download test, under the latency.
                when {
                    downloadTesting -> DownloadSpeedText(null, testing = true)
                    server.downloadBps != 0L -> DownloadSpeedText(server.downloadBps)
                }
            }
        }
        CompactIconAction(
            icon = if (server.favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
            tint = if (server.favorite) Warning else TextSecondary.copy(alpha = 0.7f),
            onClick = onToggleFavorite,
        )
        // Opens the node's detail page (no menu behind it), so it reads as a way in.
        CompactIconAction(
            icon = Icons.Rounded.ChevronRight,
            tint = TextSecondary.copy(alpha = 0.7f),
            onClick = onOpenDetail,
        )
        if (onDelete != null) {
            CompactIconAction(icon = Icons.Rounded.Delete, tint = Error, onClick = onDelete)
        }
    }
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
