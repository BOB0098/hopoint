package com.mallocgfw.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.LinearEasing
import com.mallocgfw.app.ui.theme.Primary
import com.mallocgfw.app.ui.theme.PrimaryStrong
import com.mallocgfw.app.ui.theme.Error
import com.mallocgfw.app.ui.theme.IsLightTheme
import com.mallocgfw.app.ui.theme.Success
import com.mallocgfw.app.ui.theme.Surface as SurfaceTone
import com.mallocgfw.app.ui.theme.TextPrimary
import com.mallocgfw.app.ui.theme.Warning
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.mallocgfw.app.model.ConnectionStatus
import com.mallocgfw.app.model.LoadBalanceStrategy
import com.mallocgfw.app.model.ProxyMode
import com.mallocgfw.app.xray.XrayConfigFactory
import com.mallocgfw.app.model.RuleSourceItem
import com.mallocgfw.app.model.ServerGroup
import com.mallocgfw.app.model.NodeFlags
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.model.SubscriptionItem
import com.mallocgfw.app.model.ServerGroupType
import com.mallocgfw.app.model.ssrCompatibilityLabel
import com.mallocgfw.app.stats.ConnectionMonitor
import com.mallocgfw.app.stats.LabeledConnection
import com.mallocgfw.app.stats.TrafficCount
import com.mallocgfw.app.stats.TrafficHistory
import com.mallocgfw.app.stats.TrafficLabels
import com.mallocgfw.app.stats.TrafficStatsStore
import com.mallocgfw.app.stats.TrafficSummary
import com.mallocgfw.app.stats.liveConnectionRates
import com.mallocgfw.app.ui.theme.Primary
import com.mallocgfw.app.ui.theme.Secondary
import com.mallocgfw.app.ui.theme.SurfaceHigh
import com.mallocgfw.app.ui.theme.SurfaceLow
import com.mallocgfw.app.ui.theme.TextSecondary
import com.mallocgfw.app.xray.NodeLatencyTester
import com.mallocgfw.app.xray.VpnRuntimeSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Tabular figures for values that change (better-typography: "Tabular
 * numbers on changing values"): the connection timer, the up/down rates and
 * latencies. Every digit keeps one width, so a ticking timer or a changing
 * rate never shoves the text beside it. The face is the system default
 * (Roboto carries "tnum"); where a face lacks it this is a harmless no-op.
 * Applied through Text's `style` parameter — the explicit fontSize /
 * fontWeight arguments still win, only fontFeatureSettings comes from here.
 */
private val TabularNumbers = TextStyle(fontFeatureSettings = "tnum")

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun HomeScreen(
    padding: PaddingValues,
    listState: LazyListState,
    connectionStatus: ConnectionStatus,
    vpnSnapshot: VpnRuntimeSnapshot,
    proxyMode: ProxyMode,
    currentServer: ServerNode?,
    pendingServer: ServerNode?,
    focusPendingSwitchNonce: Int,
    coreVersion: String?,
    latencyTesting: Boolean,
    /** S3: the current node's probe has run 1 s without answering yet. */
    latencyProvisional: Boolean = false,
    onToggleConnection: () -> Unit,
    onRetestLatency: () -> Unit,
    // F5: connection-health sheet — "use the fastest" goes through the
    // same select + connect path as tapping a row on the nodes page;
    // retest reuses the latency test. Null until wired at the call site.
    onSwitchToFastest: ((String) -> Unit)? = null,
    onRetestNode: ((String) -> Unit)? = null,
    onOpenServers: () -> Unit,
    onOpenNodeDetail: () -> Unit,
    onOpenStats: () -> Unit = {},
    onOpenImport: () -> Unit,
    // W3 simplify/home: the mode change goes through MallocGfwApp's
    // updateProxyMode (reconnects a running VPN); a plain state write
    // would leave the running tunnel on the old mode.
    onSelectProxyMode: (ProxyMode) -> Unit = {},
    onOpenSubscriptions: () -> Unit = {},
    // TOP-1 Smart Routing: the switches write through MallocGfwApp's
    // toggleRuleSourceEnabled / updateDnsSettings (same paths the Rules and
    // Settings pages use); the sheet never writes state itself.
    onToggleRuleSource: (String) -> Unit = {},
    onSetDnsDirect: (Boolean) -> Unit = {},
    onOpenRules: () -> Unit = {},
    // P3-A: shared-transition scopes + key prefix ("home"), null from any
    // other call site. See sharedElementOrSelf in MallocGfwApp.kt.
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    sharedKeyPrefix: String? = null,
) {
    // W3 simplify/home (research §7 items 4, 9; §2.2, §5.3/§5.4): Home is
    // FlClash's five phone-default dashboard cards, in FlClash's order
    // (config.dart:199-211) — current outbound (with the start button),
    // network speed, outbound mode, subscription, proxy groups. The VPN
    // switch and the diagnostic cards (service status, connection stats,
    // memory, intranet IP) do not appear by default; Hopoint has no
    // dashboard editor, so there is no path that adds them on first run —
    // they stay reachable where they already live (Stats screen,
    // Settings, Diagnostics). No dashboard editor is exposed on first
    // run: install → add subscription → connect works with zero
    // arrangement.
    //
    // The start card is IRREMOVABLE (FlClash widget_registry.dart:64-66:
    // "It holds the start button, which has nowhere else to go"). It is
    // the one item rendered unconditionally below — in the empty state as
    // well as with content — and any future dashboard editor must exclude
    // its key ("home-current-outbound") from what it can hide or reorder.
    // There is no removal toggle for it anywhere in the app.
    val subscriptions: List<SubscriptionItem> by AppStateView { it.subscriptions }
    val serverGroups: List<ServerGroup> by AppStateView { it.serverGroups }
    val servers: List<ServerNode> by AppStateView { it.servers }
    // The quick-settings sheet's two switches write plain settings, the
    // same copy the Settings screen writes (MallocGfwApp onAutoReconnect /
    // onAutoConnect); the mode change instead goes through
    // onSelectProxyMode → updateProxyMode (see the parameter above).
    var appSettings by AppStateField({ it.settings }) { s, v -> s.copy(settings = v) }
    var showQuickSettings by rememberSaveable { mutableStateOf(false) }
    var showSmartRouting by rememberSaveable { mutableStateOf(false) }
    var showConnectionHealth by rememberSaveable { mutableStateOf(false) }
    // F5: fastest tested node in the store — the same data the nodes
    // page sorts by; no new measurement, no new data source.
    val fastestServer = remember(servers) { servers.filter { it.latencyMs > 0 }.minByOrNull { it.latencyMs } }
    // TOP-1: the Smart Routing sheet reads the live rule sources so its
    // switches and preview always show the real state (also if the user
    // changed the same sources in the Rules page).
    val ruleSources: List<RuleSourceItem> by AppStateView { it.ruleSources }
    // §7 item 8 (conditional visibility): a lone empty Local group is not
    // content — first run ships it with zero servers and zero
    // subscriptions (FakeRepository), so "nothing yet" means no servers
    // AND no subscriptions, and the home shows the empty state: the start
    // card alone, whose node row is the single add action.
    val hasContent = servers.isNotEmpty() || subscriptions.isNotEmpty()
    val currentRouteHint = currentServer?.ssrCompatibilityLabel()
    val speedTestTimeoutSubtitle = if (currentRouteHint != null) {
        uiText("连接可用可忽略", "Usable connection", "Соединение работает")
    } else {
        uiText("请稍后重试")
    }
    // P3-A: the stats card animates the real byte rates (see HomeStatsCard);
    // these overrides carry the only non-numeric states ("测速中" /
    // "测速超时") so the card can show them instead of a number.
    val downloadRateOverride = when (connectionStatus) {
        ConnectionStatus.Connected,
        ConnectionStatus.Disconnecting -> when {
            vpnSnapshot.speedTestInFlight -> "测速中"
            vpnSnapshot.speedTestTimedOut -> "测速超时"
            else -> null
        }
        ConnectionStatus.Connecting,
        ConnectionStatus.Disconnected -> null
    }
    val uploadRateOverride = when (connectionStatus) {
        ConnectionStatus.Connected,
        ConnectionStatus.Disconnecting -> when {
            vpnSnapshot.speedTestInFlight -> "测速中"
            vpnSnapshot.speedTestTimedOut -> "测速超时"
            else -> null
        }
        ConnectionStatus.Connecting,
        ConnectionStatus.Disconnected -> null
    }
    val downloadSubtitle = when (connectionStatus) {
        ConnectionStatus.Connected,
        ConnectionStatus.Disconnecting -> when {
            vpnSnapshot.speedTestInFlight -> uiText("正在刷新")
            vpnSnapshot.speedTestTimedOut -> speedTestTimeoutSubtitle
            else -> uiText("下行样本 ${formatByteCount(vpnSnapshot.rxBytes)}", "Down ${formatByteCount(vpnSnapshot.rxBytes)}", "Приём ${formatByteCount(vpnSnapshot.rxBytes)}")
        }
        ConnectionStatus.Connecting,
        ConnectionStatus.Disconnected -> uiText("等待连接")
    }
    val uploadSubtitle = when (connectionStatus) {
        ConnectionStatus.Connected,
        ConnectionStatus.Disconnecting -> when {
            vpnSnapshot.speedTestInFlight -> uiText("正在刷新")
            vpnSnapshot.speedTestTimedOut -> speedTestTimeoutSubtitle
            else -> uiText("上行样本 ${formatByteCount(vpnSnapshot.txBytes)}", "Up ${formatByteCount(vpnSnapshot.txBytes)}", "Отправка ${formatByteCount(vpnSnapshot.txBytes)}")
        }
        ConnectionStatus.Connecting -> uiText("等待连接")
        ConnectionStatus.Disconnected -> uiText("等待连接")
    }

    LaunchedEffect(focusPendingSwitchNonce, pendingServer?.id) {
        if (focusPendingSwitchNonce == 0 || pendingServer == null) return@LaunchedEffect
        // The pending banner lives in the current-outbound card, item 0
        // (was index 3 before the home was restructured into five cards).
        val cardIndex = 0
        listState.animateScrollToItem(cardIndex)
        val cardInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == cardIndex } ?: return@LaunchedEffect
        val viewportHeight = listState.layoutInfo.viewportEndOffset - listState.layoutInfo.viewportStartOffset
        val desiredTop = (viewportHeight * 0.18f).toInt()
        val delta = cardInfo.offset - desiredTop
        if (delta != 0) {
            listState.animateScrollBy(delta.toFloat())
        }
    }

    // §7 item 8: with no connection the speed card shows its idle state,
    // not zeros dressed as data — "—" instead of "0 B/s", with the
    // "等待连接" subtitle the disconnected branch above already computes.
    // Disconnecting still carries real rates, so it is not idle.
    val speedIdle = connectionStatus == ConnectionStatus.Disconnected ||
        connectionStatus == ConnectionStatus.Connecting
    val downloadRateDisplay = downloadRateOverride ?: if (speedIdle) "—" else null
    val uploadRateDisplay = uploadRateOverride ?: if (speedIdle) "—" else null

    // Groups are 24.dp apart (better-layout: "Group with space, not
    // lines" — the gap between groups is at least 2x the 12.dp gap within
    // one), so the hero, the speed card and the node card read as three
    // separate groups instead of one continuous stack.
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = listState,
        contentPadding = mainScreenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.SectionGap),
    ) {
        // The five cards, in FlClash's phone-default order
        // (config.dart:199-211): current outbound, network speed,
        // outbound mode, subscription, proxy groups. The current-outbound
        // item is unconditional — it is the irremovable start card
        // (§5.4); the rest appear only when there is something to show
        // (§7 item 8). With nothing imported yet (no servers, no
        // subscriptions) the home is just the start card, whose node row
        // is the single add action — not an empty dashboard.
        item(key = "home-current-outbound") {
            // Intra-group 8.dp (label to card) against the 24.dp between
            // groups: the label belongs to this card, the gaps say so.
            Column(
                modifier = Modifier.animateItem(placementSpec = motionSpring()),
                verticalArrangement = Arrangement.spacedBy(Spacing.Medium),
            ) {
                ConnectHero(
                    connectionStatus = connectionStatus,
                    proxyMode = proxyMode,
                    connectedAtMs = vpnSnapshot.connectedAtMs,
                    onToggleConnection = onToggleConnection,
                )
                SectionLabel("当前节点")
                pendingServer?.let { server ->
                    PendingSwitchBanner(serverName = server.name, onClick = onOpenServers)
                }
                CurrentNodeCard(
                    server = currentServer,
                    hint = currentRouteHint,
                    latencyTesting = latencyTesting,
                    latencyProvisional = latencyProvisional,
                    onOpenServers = onOpenServers,
                    onOpenImport = onOpenImport,
                    onOpenDetail = onOpenNodeDetail,
                    onRetestLatency = onRetestLatency,
                    onOpenConnectionHealth = { showConnectionHealth = true },
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                    sharedKeyPrefix = sharedKeyPrefix,
                )
            }
        }
        if (hasContent) {
            // Network speed, always present once there is content: the
            // card no longer mounts on connect and unmounts on disconnect.
            // The P3-A entrance this replaces replayed on every Home
            // revisit before rememberSaveable, and the mount/unmount
            // itself shoved the node card down on every connect. The
            // numbers still tween between real values inside
            // HomeStatsCard; only the idle state is new (see above).
            item(key = "home-speed") {
                HomeStatsCard(
                    downloadBytesPerSec = vpnSnapshot.rxRateBytesPerSec,
                    downloadRateOverride = downloadRateDisplay,
                    downloadSubtitle = downloadSubtitle,
                    uploadBytesPerSec = vpnSnapshot.txRateBytesPerSec,
                    uploadRateOverride = uploadRateDisplay,
                    uploadSubtitle = uploadSubtitle,
                    latencyTesting = latencyTesting,
                    onRefresh = onRetestLatency,
                    onOpenStats = onOpenStats,
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                    sharedKeyPrefix = sharedKeyPrefix,
                )
            }
            item(key = "home-mode") {
                OutboundModeCard(
                    proxyMode = proxyMode,
                    onOpenQuickSettings = { showQuickSettings = true },
                )
            }
            if (subscriptions.isNotEmpty()) {
                item(key = "home-subscription") {
                    SubscriptionCard(
                        subscriptions = subscriptions,
                        currentServer = currentServer,
                        serverGroups = serverGroups,
                        onOpenSubscriptions = onOpenSubscriptions,
                    )
                }
            }
            if (servers.isNotEmpty()) {
                item(key = "home-groups") {
                    ProxyGroupsCard(
                        serverGroups = serverGroups,
                        servers = servers,
                        currentServer = currentServer,
                        onOpenServers = onOpenServers,
                    )
                }
            }
            // a2: live connections (FlClash dashboard ConnectionsTableCard,
            // connections tab): the top 20 active connections by traffic,
            // refreshed every second while this card is composed. The
            // monitor itself only runs while the VPN is up (XrayVpnService
            // starts it on connect, stops it on disconnect); the card only
            // asks it to poll live via touch(), the same contract the Stats
            // screen uses. Tap opens the full list on the Stats screen.
            // Mounted only while connected/disconnecting: disconnected,
            // the card is a pure placeholder ("no connections yet") at the
            // bottom of the most common home state. Mount/unmount only
            // changes the list tail length.
            if (connectionStatus == ConnectionStatus.Connected ||
                connectionStatus == ConnectionStatus.Disconnecting
            ) {
                item(key = "home-connections") {
                    HomeLiveConnectionsCard(
                        connectionStatus = connectionStatus,
                        onOpenStats = onOpenStats,
                    )
                }
            }
            // a7: traffic totals (FlClash dashboard traffic widget shows
            // the running total under the live speed): today + cumulative
            // over the kept 90 days. Tap opens the full breakdown on the
            // Stats screen.
            item(key = "home-traffic") {
                HomeTrafficCard(
                    onOpenStats = onOpenStats,
                )
            }
            item(key = "home-quick-settings") {
                HomeQuickSettingsLabel(onClick = { showQuickSettings = true })
            }
        }
    }
    if (showQuickSettings) {
        HomeQuickSettingsSheet(
            proxyMode = proxyMode,
            autoReconnect = appSettings.autoReconnect,
            autoConnectOnLaunch = appSettings.autoConnectOnLaunch,
            onSelectProxyMode = onSelectProxyMode,
            onAutoReconnectChange = { enabled ->
                appSettings = appSettings.copy(autoReconnect = enabled)
            },
            onAutoConnectChange = { enabled ->
                appSettings = appSettings.copy(autoConnectOnLaunch = enabled)
            },
            onOpenSmartRouting = {
                showQuickSettings = false
                showSmartRouting = true
            },
            onDismiss = { showQuickSettings = false },
        )
    }
    if (showSmartRouting) {
        SmartRoutingSheet(
            sources = ruleSources,
            dnsMode = appSettings.dnsMode,
            region = appSettings.geoRoutingRegion,
            globalMode = proxyMode == ProxyMode.Global,
            onToggleRuleSource = onToggleRuleSource,
            onSetDnsDirect = onSetDnsDirect,
            onOpenRules = {
                showSmartRouting = false
                onOpenRules()
            },
            onDismiss = { showSmartRouting = false },
        )
    }
    if (showConnectionHealth) {
        ConnectionHealthSheet(
            currentServer = currentServer,
            fastestServer = fastestServer,
            connectionStatus = connectionStatus,
            activeServerId = vpnSnapshot.activeServerId,
            latencyTesting = latencyTesting,
            onRetestCurrent = onRetestLatency,
            onRetestNode = { id -> onRetestNode?.invoke(id) },
            onSwitchToFastest = { id ->
                showConnectionHealth = false
                onSwitchToFastest?.invoke(id)
            },
            onDismiss = { showConnectionHealth = false },
        )
    }
}

@Composable
private fun ConnectHero(
    connectionStatus: ConnectionStatus,
    proxyMode: ProxyMode,
    connectedAtMs: Long?,
    onToggleConnection: () -> Unit,
) {
    val busy = connectionStatus == ConnectionStatus.Connecting ||
        connectionStatus == ConnectionStatus.Disconnecting
    val connected = connectionStatus == ConnectionStatus.Connected
    val haloScale by animateFloatAsState(
        targetValue = if (connected) 1f else 0.82f,
        animationSpec = motionSpec(MotionDuration.Page),
        label = "connect-halo",
    )
    // Backdrop: a faint glow and two hairline rings, a touch stronger when
    // connected, plus one slow ripple then. Kept quiet so the button leads.
    // Under reduced motion the ripple does not run; the static halo and
    // glow still show the connected state.
    val glowAlpha by animateFloatAsState(
        targetValue = when {
            connected -> if (IsLightTheme) 0.16f else 0.20f
            else -> if (IsLightTheme) 0.09f else 0.10f
        },
        animationSpec = motionSpec(MotionDuration.Page),
        label = "connect-glow",
    )
    val ripple = if (connected && infiniteAnimationsEnabled()) {
        rememberInfiniteTransition(label = "connect-ripple").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(durationMillis = 2800, easing = LinearEasing)),
            label = "connect-ripple-progress",
        ).value
    } else {
        null
    }
    val accent = Primary
    // TalkBack: the power icon's name ("连接"/"断开连接") is the action,
    // but the current state was only visible text below the button. The
    // state rides here so TalkBack announces e.g. "断开连接, 已连接,
    // 按钮" instead of just the action (WCAG 4.1.3 / 1.3.1). uiText
    // cannot run inside the semantics block, so resolve it first.
    val connectStateDescription = uiText(
        when (connectionStatus) {
            ConnectionStatus.Connected -> "已连接"
            ConnectionStatus.Connecting -> "正在连接"
            ConnectionStatus.Disconnecting -> "正在断开"
            ConnectionStatus.Disconnected -> "未连接"
        },
        when (connectionStatus) {
            ConnectionStatus.Connected -> "Connected"
            ConnectionStatus.Connecting -> "Connecting"
            ConnectionStatus.Disconnecting -> "Disconnecting"
            ConnectionStatus.Disconnected -> "Disconnected"
        },
        when (connectionStatus) {
            ConnectionStatus.Connected -> "Подключено"
            ConnectionStatus.Connecting -> "Подключение"
            ConnectionStatus.Disconnecting -> "Отключение"
            ConnectionStatus.Disconnected -> "Отключено"
        },
    )
    // The hero is a compact control now, not a poster: the circle was
    // 212.dp on a 360.dp phone (hero block 318.dp tall, ~45% of the first
    // viewport) and the node card sat below the fold. The block is now
    // 220.dp (12 top + 136 circle + 8 + 36 title + 4 + 20 subtitle + 4
    // bottom), 98.dp shorter, so the node card is reachable without
    // scrolling on a normal phone. Density, not cramming: the 24.dp group
    // gaps around it stay.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.Large, bottom = Spacing.TightGap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The hero scales with the available width (adaptive: "Hold
        // structure until it breaks"): 40% of the width, capped at 136.dp,
        // so at 320.dp it is 128.dp instead of clipping or crowding the
        // first viewport. All inner geometry is a fraction of heroSize, so
        // the glow, rings, face and icon shrink in proportion.
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            val heroSize = minOf(maxWidth * 0.40f, 136.dp)
            val heroScale = heroSize / 212.dp
            Box(
                modifier = Modifier
                    .size(heroSize)
                    .drawBehind {
                        val glowRadius = 150.dp.toPx() * heroScale
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(accent.copy(alpha = glowAlpha), Color.Transparent),
                                center = center,
                                radius = glowRadius,
                            ),
                            radius = glowRadius,
                        )
                        val hairline = 1.dp.toPx()
                        drawCircle(accent.copy(alpha = glowAlpha * 0.9f), radius = 116.dp.toPx() * heroScale, style = Stroke(hairline))
                        drawCircle(accent.copy(alpha = glowAlpha * 0.5f), radius = 130.dp.toPx() * heroScale, style = Stroke(hairline))
                        if (ripple != null) {
                            val radius = (84.dp.toPx() + (130.dp.toPx() - 84.dp.toPx()) * ripple) * heroScale
                            drawCircle(
                                accent.copy(alpha = 0.35f * (1f - ripple)),
                                radius = radius,
                                style = Stroke(1.5.dp.toPx()),
                            )
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(heroSize)
                        // P4-W1: haloScale is an animateFloatAsState value;
                        // the old .scale(value) overload read it in
                        // Composition and recomposed ConnectHero on every
                        // frame of the 450ms halo. The graphicsLayer
                        // lambda reads it in the Draw phase only (.scale
                        // is graphicsLayer-based, so this is identical
                        // visually). glowAlpha/ripple below were already
                        // Draw-phase reads inside drawBehind.
                        .graphicsLayer {
                            scaleX = haloScale
                            scaleY = haloScale
                        }
                        .clip(CircleShape)
                        .background(Primary.copy(alpha = if (connected) 0.12f else 0.06f)),
                )
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(heroSize * 0.83f),
                        color = Primary,
                        trackColor = Primary.copy(alpha = 0.12f),
                        strokeWidth = 3.dp,
                    )
                }
                // A soft top-to-bottom gradient instead of a flat face.
                // Disconnected uses the same neutral surface gradient in
                // both themes (was a leftover lavender gradient in light).
                val face = when {
                    connected -> Brush.linearGradient(listOf(Secondary, PrimaryStrong))
                    else -> Brush.verticalGradient(listOf(SurfaceHigh, SurfaceTone))
                }
                Surface(
                    shape = CircleShape,
                    color = Color.Transparent,
                    shadowElevation = if (connected || !IsLightTheme) 0.dp else 8.dp,
                    border = if (connected) null else BorderStroke(1.dp, Primary.copy(alpha = if (IsLightTheme) 0.14f else 0.22f)),
                    modifier = Modifier
                        .size(heroSize * 0.75f)
                        .clip(CircleShape)
                        .semantics {
                            role = Role.Button
                            stateDescription = connectStateDescription
                        }
                        .clickable(enabled = !busy, onClick = onToggleConnection),
                ) {
                    Box(modifier = Modifier.fillMaxSize().background(face), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = uiText(if (connected) "断开连接" else "连接"),
                            tint = if (connected) AccentContentColor else Primary,
                            modifier = Modifier.size(heroSize * 0.30f),
                        )
                    }
                }
            }
        }
        Text(
            text = uiText(
                when (connectionStatus) {
                    ConnectionStatus.Connected -> "已连接"
                    ConnectionStatus.Connecting -> "正在连接…"
                    ConnectionStatus.Disconnecting -> "正在断开…"
                    ConnectionStatus.Disconnected -> "未连接"
                },
            ),
            color = TextPrimary,
            fontSize = TypeScale.Hero,
            lineHeight = TypeScale.HeroLine,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = Spacing.Medium),
        )
        ConnectionSubtitle(
            connectionStatus = connectionStatus,
            proxyMode = proxyMode,
            connectedAtMs = connectedAtMs,
        )
    }
}

/** The hero subtitle. Owns the connected-duration ticker so the 1s tick
 * recomposes only this Text, not the whole HomeScreen (scan 1.1). */
@Composable
private fun ConnectionSubtitle(
    connectionStatus: ConnectionStatus,
    proxyMode: ProxyMode,
    connectedAtMs: Long?,
) {
    val liveDurationMs by produceState(
        initialValue = 0L,
        key1 = connectionStatus,
        key2 = connectedAtMs,
    ) {
        val connectedAt = connectedAtMs
        if (connectedAt == null || (connectionStatus != ConnectionStatus.Connected &&
                connectionStatus != ConnectionStatus.Disconnecting)
        ) {
            value = 0L
            return@produceState
        }
        while (true) {
            value = (System.currentTimeMillis() - connectedAt).coerceAtLeast(0L)
            delay(1000)
        }
    }
    val connected = connectionStatus == ConnectionStatus.Connected
    Text(
        text = if (connected) {
            "${formatDuration(liveDurationMs)} · ${uiText(proxyModeText(proxyMode))}"
        } else {
            uiText("轻触按钮开始连接", "Tap to connect")
        },
        color = TextSecondary,
        fontSize = TypeScale.Body,
        lineHeight = TypeScale.BodyLine,
        style = TabularNumbers,
        modifier = Modifier.padding(top = Spacing.XSmall),
    )
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun HomeStatsCard(
    downloadBytesPerSec: Long,
    downloadRateOverride: String?,
    downloadSubtitle: String,
    uploadBytesPerSec: Long,
    uploadRateOverride: String?,
    uploadSubtitle: String,
    latencyTesting: Boolean,
    onRefresh: () -> Unit,
    onOpenStats: () -> Unit = {},
    // P3-A: shared-transition scopes + key prefix ("home"), null from any
    // other call site. See sharedElementOrSelf in MallocGfwApp.kt.
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    sharedKeyPrefix: String? = null,
) {
    // P3-A (data expansion, guidelines §2.5): the numbers tween between
    // their real values — animateFloatAsState retargets on every snapshot
    // tick, so a rate change reads as a count, not a teleport. Under
    // reduced motion motionSpec is a 0ms tween, so the value applies
    // instantly. The "测速中"/"测速超时" overrides are real snapshot states
    // and replace the number while they hold.
    val animatedDownloadRate by animateFloatAsState(
        targetValue = downloadBytesPerSec.toFloat(),
        animationSpec = motionSpec(MotionDuration.Card),
        label = "stats-download-rate",
    )
    val animatedUploadRate by animateFloatAsState(
        targetValue = uploadBytesPerSec.toFloat(),
        animationSpec = motionSpec(MotionDuration.Card),
        label = "stats-upload-rate",
    )
    SurfaceCard(
        modifier = Modifier
            .sharedElementOrSelf(
                key = sharedKeyPrefix?.let { "stats-$it" },
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = animatedVisibilityScope,
            )
            // TalkBack action label (was just the numbers + "double tap
            // to activate" with no stated destination).
            .clickable(
                onClickLabel = uiText("查看统计", "View statistics", "Статистика"),
                onClick = onOpenStats,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatCell(
                icon = Icons.Rounded.ArrowDownward,
                label = "下载",
                value = downloadRateOverride ?: formatRate(animatedDownloadRate.toLong()),
                subtitle = downloadSubtitle,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = Spacing.Medium),
            )
            Box(
                modifier = Modifier
                    .height(40.dp)
                    .width(1.dp)
                    .background(DividerColor),
            )
            StatCell(
                icon = Icons.Rounded.ArrowUpward,
                label = "上传",
                value = uploadRateOverride ?: formatRate(animatedUploadRate.toLong()),
                subtitle = uploadSubtitle,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = Spacing.Medium),
            )
            // P3-A: the retest control is a real spinner only while a
            // latency test is actually in flight (latencyTesting); the
            // moment it clears, the refresh icon is back.
            if (latencyTesting) {
                Box(
                    modifier = Modifier.size(TouchTarget.Min),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = Primary,
                        strokeWidth = 2.dp,
                    )
                }
            } else {
                CompactIconAction(
                    icon = Icons.Rounded.Sync,
                    tint = TextSecondary,
                    // TalkBack name (was unnamed): retests the current
                    // node's latency; the spinner replaces it while running.
                    contentDescription = uiText("重新测速", "Retest latency", "Проверить снова"),
                    onClick = onRefresh,
                )
            }
        }
    }
}

/** Rows shown in the home live-connections card: the busiest first, so a phone with hundreds of open sockets still renders a short list. */
private const val MAX_HOME_LIVE_CONNECTIONS = 20

/**
 * a2: live connections on Home (FlClash `ConnectionsTableCard`, connections
 * tab: source, target, protocol, rule, exit, up/down, duration — here as
 * compact rows, capped at [MAX_HOME_LIVE_CONNECTIONS] by traffic).
 *
 * The data is the real [ConnectionMonitor] feed, the same source the Stats
 * screen reads: cumulative bytes per connection, turned into live per-second
 * rates from consecutive snapshots ([liveConnectionRates]). The monitor only
 * runs while the VPN is up; this card only keeps it on the 1s poll while it
 * is composed (touch every 3s, the 6s live hold — the Stats screen's exact
 * contract), so an idle Home costs the monitor its 30s background cadence
 * and nothing more. When the VPN is off, or nothing is connected yet, the
 * card says so instead of showing rows.
 */
@Composable
private fun HomeLiveConnectionsCard(
    connectionStatus: ConnectionStatus,
    onOpenStats: () -> Unit,
) {
    val view by ConnectionMonitor.view.collectAsState()
    // Keep the 1s poll alive while this card is composed.
    LaunchedEffect(Unit) {
        while (true) {
            ConnectionMonitor.touch()
            delay(3_000)
        }
    }
    // Previous (up, down, timeMs) per connection id, for the live-rate math.
    // A plain map, not state: only the derived rates below are state, so a
    // poll that changes nothing recomposes nothing.
    var rates by remember { mutableStateOf<Map<Long, Pair<Long, Long>>>(emptyMap()) }
    val previousTotals = remember { mutableMapOf<Long, Triple<Long, Long, Long>>() }
    LaunchedEffect(view) {
        rates = liveConnectionRates(previousTotals, view.active.map { it.connection }, view.updatedMs)
        view.active.forEach { item ->
            previousTotals[item.connection.id] = Triple(item.connection.up, item.connection.down, view.updatedMs)
        }
        previousTotals.keys.retainAll(view.active.map { it.connection.id }.toSet())
    }

    val connected = connectionStatus == ConnectionStatus.Connected ||
        connectionStatus == ConnectionStatus.Disconnecting
    val nowMs = view.updatedMs.takeIf { it > 0 } ?: System.currentTimeMillis()
    // Busiest first (FlClash's table sorts by the same columns); the full
    // list, closed connections and search live on the Stats screen.
    val top = remember(view.active) {
        view.active.sortedByDescending { it.connection.up + it.connection.down }.take(MAX_HOME_LIVE_CONNECTIONS)
    }
    val tcpCount = view.active.count { it.connection.network.equals("tcp", ignoreCase = true) }
    val udpCount = view.active.size - tcpCount

    SurfaceCard(
        modifier = Modifier.clickable(
            onClickLabel = uiText("查看全部连接", "View all connections", "Все соединения"),
            onClick = onOpenStats,
        ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = uiText("实时连接", "Live connections", "Соединения"),
                color = TextPrimary,
                fontSize = TypeScale.ListTitle,
                lineHeight = TypeScale.ListTitleLine,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.weight(1f))
            if (view.active.isNotEmpty()) {
                Text(
                    text = uiText(
                        "${view.active.size} 个 · TCP $tcpCount · UDP $udpCount",
                        "${view.active.size} · TCP $tcpCount · UDP $udpCount",
                        "${view.active.size} · TCP $tcpCount · UDP $udpCount",
                    ),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                    style = TabularNumbers,
                    maxLines = 1,
                )
            }
        }
        when {
            !connected -> {
                Text(
                    text = uiText("当前没有连接", "No connections right now", "Нет соединений"),
                    color = TextSecondary,
                    fontSize = TypeScale.Body,
                    lineHeight = TypeScale.BodyLine,
                    modifier = Modifier.padding(top = Spacing.Medium),
                )
                Text(
                    text = uiText("VPN 未连接。连接后，这里会实时列出每条连接。", "VPN is off. Once connected, every connection shows here live.", "VPN выключен. После подключения соединения появятся здесь."),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                    modifier = Modifier.padding(top = Spacing.XSmall),
                )
            }
            view.active.isEmpty() -> {
                Text(
                    text = uiText("当前没有连接", "No connections right now", "Нет соединений"),
                    color = TextSecondary,
                    fontSize = TypeScale.Body,
                    lineHeight = TypeScale.BodyLine,
                    modifier = Modifier.padding(top = Spacing.Medium),
                )
                Text(
                    text = uiText("有应用联网时，这里会实时出现。", "Connections appear here live as apps go online.", "Как только приложения выйдут в сеть, соединения появятся здесь."),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                    modifier = Modifier.padding(top = Spacing.XSmall),
                )
            }
            else -> {
                Column(
                    verticalArrangement = Arrangement.spacedBy(Spacing.Large),
                    modifier = Modifier.padding(top = Spacing.Large),
                ) {
                    top.forEach { item ->
                        HomeLiveConnectionRow(item, rates[item.connection.id], nowMs)
                    }
                }
                if (view.active.size > MAX_HOME_LIVE_CONNECTIONS) {
                    Text(
                        text = uiText(
                            "共 ${view.active.size} 条，仅显示流量最大的 $MAX_HOME_LIVE_CONNECTIONS 条，点按查看全部。",
                            "${view.active.size} total, showing the top $MAX_HOME_LIVE_CONNECTIONS by traffic. Tap for all.",
                            "Всего ${view.active.size}, показаны топ-$MAX_HOME_LIVE_CONNECTIONS по трафику. Нажмите для всех.",
                        ),
                        color = TextSecondary,
                        fontSize = TypeScale.Meta,
                        lineHeight = TypeScale.MetaLine,
                        modifier = Modifier.padding(top = Spacing.Medium),
                    )
                }
            }
        }
    }
}

/**
 * a7: traffic totals (FlClash dashboard traffic widget shows the running
 * total under the live speed): today + cumulative, from the same
 * TrafficStatsStore the Stats screen reads — real measured bytes only,
 * never invented. "累计" is the kept 90 days (TrafficHistory.KEEP_DAYS):
 * the store prunes older days, so the label says so instead of
 * pretending it is all-time. Tap opens the full breakdown on the Stats
 * screen. In screenshots the store is empty, so the card deterministically
 * shows the zero state (no test writes to the store).
 */
@Composable
private fun HomeTrafficCard(
    onOpenStats: () -> Unit,
) {
    val context = LocalContext.current
    val version by TrafficStatsStore.version.collectAsState()
    val summary by produceState<TrafficSummary?>(initialValue = null, version) {
        value = withContext(Dispatchers.IO) {
            TrafficStatsStore.history(context).summarize(TrafficStatsStore.today(), TrafficHistory.KEEP_DAYS)
        }
    }
    // daily is oldest first, so the last entry is today.
    val today = summary?.daily?.lastOrNull()?.second ?: TrafficCount()
    val total = summary?.total ?: TrafficCount()
    SurfaceCard(
        modifier = Modifier.clickable(
            onClickLabel = uiText("查看流量统计", "View traffic statistics", "Статистика трафика"),
            onClick = onOpenStats,
        ),
    ) {
        Text(
            text = uiText("流量统计", "Traffic", "Трафик"),
            color = TextPrimary,
            fontSize = TypeScale.ListTitle,
            lineHeight = TypeScale.ListTitleLine,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(Spacing.Medium),
            modifier = Modifier.padding(top = Spacing.Medium),
        ) {
            HomeTrafficRow(
                label = uiText("今日", "Today", "Сегодня"),
                count = today,
            )
            HomeTrafficRow(
                label = uiText("累计（90 天）", "Total (90 days)", "Всего (90 дней)"),
                count = total,
            )
            Text(
                text = uiText("只统计经过 VPN 的流量。", "Only traffic through the VPN is counted.", "Учитывается только трафик через VPN."),
                color = TextSecondary,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
            )
        }
    }
}

@Composable
private fun HomeTrafficRow(label: String, count: TrafficCount) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            color = TextSecondary,
            fontSize = TypeScale.Body,
            lineHeight = TypeScale.BodyLine,
            maxLines = 1,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = "↑ ${formatDataSize(count.up)}   ↓ ${formatDataSize(count.down)}",
            color = TextPrimary,
            fontSize = TypeScale.Body,
            lineHeight = TypeScale.BodyLine,
            style = TabularNumbers,
            maxLines = 1,
        )
    }
}

/** One live row: app, destination, rule → node, live up/down rate, age. */
@Composable
private fun HomeLiveConnectionRow(
    item: LabeledConnection,
    rate: Pair<Long, Long>?,
    nowMs: Long,
) {
    val c = item.connection
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.Large), verticalAlignment = Alignment.Top) {
        PackageIcon(item.appKey.takeIf(TrafficLabels::isPackage), size = 36.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${c.host}:${c.port}",
                color = TextPrimary,
                fontSize = TypeScale.ListTitle,
                lineHeight = TypeScale.ListTitleLine,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${item.appLabel} · ${c.network.uppercase()}",
                color = TextSecondary,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${item.ruleLabel} → ${item.nodeLabel}",
                color = Primary,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            // Live rates from consecutive snapshots; "—" until the second
            // poll (~1s after the card appears) has a previous sample.
            Text(
                text = "↑ ${rate?.first?.let { formatRate(it) } ?: "—"}",
                color = TextSecondary,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
                style = TabularNumbers,
                maxLines = 1,
            )
            Text(
                text = "↓ ${rate?.second?.let { formatRate(it) } ?: "—"}",
                color = TextSecondary,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
                style = TabularNumbers,
                maxLines = 1,
            )
            Text(
                text = formatLiveConnectionAge(nowMs - c.startMs),
                color = TextSecondary,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
                style = TabularNumbers,
                maxLines = 1,
            )
        }
    }
}

/** Compact connection age ("5m 3s"); the Stats screen keeps the same shape in its own private copy. */
private fun formatLiveConnectionAge(ms: Long): String {
    val seconds = (ms / 1000).coerceAtLeast(0)
    return when {
        seconds < 60 -> "${seconds}s"
        seconds < 3600 -> "${seconds / 60}m ${seconds % 60}s"
        else -> "${seconds / 3600}h ${(seconds % 3600) / 60}m"
    }
}

@Composable
private fun StatCell(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            // Decorative: the label text beside it carries the meaning.
            Icon(icon, contentDescription = null, tint = Primary, modifier = Modifier.size(IconSize.Small))
            Eyebrow(label)
        }
        // The rate is the card's metric, not another 17.sp label: 20.sp Bold
        // (better-typography: "Type scale with semantic names" + "Heading
        // sizes descend" — status title 30 Bold, rate 20 Bold, node name 16
        // Bold, section label 13 SemiBold, caption 12). 23.sp was measured
        // first and rejected: "44.0 KB/s" is ~103.dp at 23.sp and the cell
        // is only ~96.dp wide at 320.dp, so it would ellipsize; at 20.sp
        // it is ~90.dp and fits. Tabular figures keep it from jittering.
        Text(
            text = value,
            color = TextPrimary,
            fontSize = TypeScale.SectionTitle,
            lineHeight = TypeScale.SectionTitleLine,
            fontWeight = FontWeight.Bold,
            style = TabularNumbers,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
        Text(
            text = uiText(subtitle),
            color = TextSecondary,
            fontSize = TypeScale.Tiny,
            lineHeight = TypeScale.TinyLine,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Outbound-mode card (research §7 item 4: FlClash `outboundMode`, third
 * of the five phone-default cards). The mode is a card, not a setting
 * buried in Settings: tapping it opens the quick-settings sheet (§7
 * item 9), where the mode is picked. The descriptions are the app's own
 * words — Global: SettingsScreens "全局代理模式下，所有应用都经过
 * VPN"; PerApp: updateProxyMode "只代理指定应用".
 */
@Composable
private fun OutboundModeCard(
    proxyMode: ProxyMode,
    onOpenQuickSettings: () -> Unit,
) {
    GroupedCard {
        ListRow(
            title = uiText("出站模式", "Outbound mode"),
            subtitle = proxyModeDescription(proxyMode),
            value = uiText(proxyModeText(proxyMode)),
            icon = Icons.Rounded.SwapHoriz,
            onClick = onOpenQuickSettings,
        )
    }
}

@Composable
private fun proxyModeDescription(mode: ProxyMode): String = when (mode) {
    ProxyMode.Smart -> uiText("按规则自动分流", "Routes by rules automatically")
    ProxyMode.Global -> uiText("所有流量都走代理", "All traffic goes through the proxy")
    ProxyMode.PerApp -> uiText("只代理选中的应用", "Only the picked apps use the proxy")
}

@Composable
private fun proxyModeTitle(mode: ProxyMode): String = when (mode) {
    ProxyMode.Smart -> uiText("智能分流", "Smart routing")
    ProxyMode.Global -> uiText("全局代理", "Global proxy")
    ProxyMode.PerApp -> uiText("分应用代理", "Per-app proxy")
}

/**
 * Subscription card (research §7 item 4: FlClash `profiles`, fourth of
 * the five phone-default cards). Shows the subscription the current node
 * belongs to — matched by group name, falling back to the first
 * subscription when the node is local or the match fails — with the
 * traffic/expiry the provider last reported, computed the same way as
 * ImportScreens' SubscriptionUsageBlock. Hidden when there are no
 * subscriptions at all (§7 item 8: nothing to show stays hidden); a
 * local-only setup has no subscription card. Tapping opens the
 * subscriptions screen.
 */
@Composable
private fun SubscriptionCard(
    subscriptions: List<SubscriptionItem>,
    currentServer: ServerNode?,
    serverGroups: List<ServerGroup>,
    onOpenSubscriptions: () -> Unit,
) {
    val shown = currentServer?.let { server ->
        val groupName = serverGroups.firstOrNull { it.id == server.groupId }?.name
        subscriptions.firstOrNull { it.name == groupName }
    } ?: subscriptions.firstOrNull() ?: return
    val usage = shown.usage
    val nowMs = System.currentTimeMillis()
    val traffic = usage?.let {
        val used = it.usedBytes
        val limit = it.limitBytes
        when {
            used != null && limit != null -> uiText(
                "已用 ${formatDataSize(used)} / ${formatDataSize(limit)}",
                "${formatDataSize(used)} of ${formatDataSize(limit)} used",
            )
            used != null -> uiText("已用 ${formatDataSize(used)}", "${formatDataSize(used)} used")
            limit != null -> uiText("总流量 ${formatDataSize(limit)}", "${formatDataSize(limit)} total")
            else -> null
        }
    }
    val expiry = usage?.expiresAtSec?.let { expireSec ->
        val daysLeft = ((expireSec * 1000L - nowMs) / 86_400_000L).toInt()
        when {
            usage.isExpired(nowMs) -> uiText("已到期", "Expired")
            daysLeft < 1 -> uiText("今天到期", "Expires today")
            else -> uiText("剩 $daysLeft 天到期", "Expires in $daysLeft days")
        }
    }
    val baseSubtitle = listOfNotNull(traffic, expiry).joinToString(" · ").ifBlank {
        uiText("${shown.nodes} 个节点", "${shown.nodes} nodes")
    }
    val subtitle = if (subscriptions.size > 1) {
        "$baseSubtitle · ${uiText("共 ${subscriptions.size} 个订阅", "${subscriptions.size} subscriptions")}"
    } else {
        baseSubtitle
    }
    GroupedCard {
        ListRow(
            title = shown.name,
            subtitle = subtitle,
            icon = Icons.Rounded.Inventory2,
            onClick = onOpenSubscriptions,
        )
    }
}

/**
 * Proxy-groups card (research §7 item 4: FlClash `proxyGroups`, fifth
 * of the five phone-default cards). Hopoint's groups are its
 * subscription/local groups (ServerGroup), so the card counts those —
 * only groups that actually hold nodes, so first run's lone empty Local
 * group is not counted. Tapping opens the node list.
 */
@Composable
private fun ProxyGroupsCard(
    serverGroups: List<ServerGroup>,
    servers: List<ServerNode>,
    currentServer: ServerNode?,
    onOpenServers: () -> Unit,
) {
    val groupsWithNodes = serverGroups.count { group -> servers.any { it.groupId == group.id } }
    val currentGroup = currentServer?.let { server ->
        serverGroups.firstOrNull { it.id == server.groupId }?.name
    }
    val subtitle = listOfNotNull(
        uiText("$groupsWithNodes 个分组 · ${servers.size} 个节点", "$groupsWithNodes groups · ${servers.size} nodes"),
        currentGroup?.let { uiText("当前：$it", "Current: $it") },
    ).joinToString(" · ")
    GroupedCard {
        ListRow(
            title = uiText("代理组", "Proxy groups"),
            subtitle = subtitle,
            icon = Icons.Rounded.Apps,
            onClick = onOpenServers,
        )
    }
}

/**
 * The home-bottom quick-settings label (research §7 item 9; Hiddify
 * home_page.dart: a 32.dp label at the bottom of Home). A small centered
 * row, not a card — it opens the sheet, it is not a dashboard card.
 * 48.dp touch target (better-accessibility); only shown once there is
 * content to configure (§7 item 8).
 */
@Composable
private fun HomeQuickSettingsLabel(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TouchTarget.Min)
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Decorative: the label text beside it is the accessible name.
        Icon(
            imageVector = Icons.Rounded.Tune,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(IconSize.Small),
        )
        Spacer(modifier = Modifier.width(Spacing.Small))
        Text(
            text = uiText("快速设置", "Quick settings"),
            color = TextSecondary,
            fontSize = TypeScale.Meta,
            lineHeight = TypeScale.MetaLine,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/**
 * Quick-settings sheet (research §7 item 9; Hiddify's home-bottom
 * "快速设置" bottom sheet). What Hiddify puts in it, mapped onto what
 * Hopoint actually has:
 * - service mode → outbound mode (ProxyMode Smart/Global/PerApp):
 *   Hopoint's transport is always the VPN; the mode is the routing
 *   mode, and it is picked here so it can change without entering
 *   Settings. Changing it goes through updateProxyMode, which
 *   reconnects a running VPN.
 * - connection sharing → OMITTED: Hopoint has no allow-LAN listener
 *   and no such setting; inventing a switch would be a fake value.
 * - common switches → the two plain settings the Settings screen
 *   already offers (auto-reconnect, auto-connect on launch), written
 *   with the same copy and the same words. Nothing here is simulated:
 *   every row reads and writes real state.
 * - Smart Routing → a row that opens its own sheet (TOP-1): three
 *   switches plus a live preview of the rules they generate, each
 *   writing to the existing rule system (see SmartRoutingSheet).
 * Built on the existing OptionSheet (mode options + footer toggles), so
 * the sheet behavior (slide, scrim, back) is the shared one.
 */
@Composable
private fun HomeQuickSettingsSheet(
    proxyMode: ProxyMode,
    autoReconnect: Boolean,
    autoConnectOnLaunch: Boolean,
    onSelectProxyMode: (ProxyMode) -> Unit,
    onAutoReconnectChange: (Boolean) -> Unit,
    onAutoConnectChange: (Boolean) -> Unit,
    onOpenSmartRouting: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    OptionSheet(
        title = uiText("快速设置", "Quick settings"),
        subtitle = uiText("出站模式与常用开关，不用进设置页也能改。", "Outbound mode and common switches, without opening Settings."),
        options = listOf(
            SheetOption(
                value = ProxyMode.Smart,
                title = proxyModeTitle(ProxyMode.Smart),
                description = proxyModeDescription(ProxyMode.Smart),
            ),
            SheetOption(
                value = ProxyMode.Global,
                title = proxyModeTitle(ProxyMode.Global),
                description = proxyModeDescription(ProxyMode.Global),
            ),
            SheetOption(
                value = ProxyMode.PerApp,
                title = proxyModeTitle(ProxyMode.PerApp),
                description = proxyModeDescription(ProxyMode.PerApp),
            ),
        ),
        selected = proxyMode,
        onDismiss = onDismiss,
        onSelect = onSelectProxyMode,
        footer = {
            GroupDivider()
            SettingToggleRow(
                title = "断线自动重连",
                subtitle = "断开后重连上次节点。",
                checked = autoReconnect,
                onToggle = { onAutoReconnectChange(!autoReconnect) },
            )
            SettingToggleRow(
                title = "启动后自动连接",
                subtitle = "开机或更新后恢复上次线路。",
                checked = autoConnectOnLaunch,
                onToggle = { onAutoConnectChange(!autoConnectOnLaunch) },
            )
            GroupDivider()
            // TOP-1 Smart Routing lives in its own sheet: three switches
            // plus a live preview is too much for this sheet's footer.
            SettingNavRow(
                title = uiText("智能路由", "Smart routing", "Умная маршрутизация"),
                subtitle = uiText(
                    "国内直连、广告拦截、DNS，几个开关搞定分流。",
                    "Home sites, ads and DNS in a few switches.",
                    "Домашние сайты, реклама и DNS — в нескольких переключателях.",
                ),
                onClick = onOpenSmartRouting,
            )
        },
    )
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun CurrentNodeCard(
    server: ServerNode?,
    hint: String?,
    latencyTesting: Boolean,
    latencyProvisional: Boolean = false,
    onOpenServers: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenDetail: () -> Unit,
    onRetestLatency: () -> Unit,
    // F5: connection-health entry (Hiddify's connection_health_sheet).
    // Null until the call site wires it.
    onOpenConnectionHealth: (() -> Unit)? = null,
    // P3-A: shared-transition scopes + key prefix ("home"), null from any
    // other call site. See sharedElementOrSelf in MallocGfwApp.kt.
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    sharedKeyPrefix: String? = null,
) {
    GroupedCard {
        if (server == null) {
            ListRow(
                title = "导入节点",
                subtitle = "粘贴订阅链接、扫码或选择文件",
                icon = Icons.Rounded.Add,
                onClick = onOpenImport,
            )
            return@GroupedCard
        }
        // The name column is the flex child (better-layout: "Truncated
        // value needs a way back" + "Order by importance"): it already had
        // weight(1f) with the latency + chevron trailing, but the fixed
        // siblings crowded it — 16.dp side padding, 12.dp gaps, a 40.dp
        // avatar left ~149.dp for the name on a 360.dp phone, so names
        // truncated to "VLESS-1…". Padding 12, gaps 8 and a 36.dp avatar
        // hand the name ~173.dp (+24.dp, +16%). The row still opens the
        // node list, and the detail view still shows the full name — that
        // is the way back for the truncated value.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenServers)
                .padding(horizontal = Spacing.ContentPadding, vertical = Spacing.Medium),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.ItemGap),
        ) {
            // P3-A: avatar + name are the shared pair with the detail
            // header (keys "node-avatar-<prefix>-<id>" / "node-<prefix>-<id>").
            // The prefix keeps Home's pair distinct from the Servers list's
            // pair for the same node id (see sharedElementOrSelf).
            Box(
                modifier = Modifier.sharedElementOrSelf(
                    key = sharedKeyPrefix?.let { "node-avatar-$it-${server.id}" },
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                ),
            ) {
                NodeAvatar(server = server, size = 36.dp)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    // Same as the node list: a leading flag is shown by the avatar only.
                    text = leadingFlagEmoji(server.name)
                        ?.let { server.name.removePrefix(it).trimStart().ifBlank { null } }
                        ?: server.name,
                    color = TextPrimary,
                    fontSize = TypeScale.ListTitle,
                    lineHeight = TypeScale.ListTitleLine,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.sharedElementOrSelf(
                        key = sharedKeyPrefix?.let { "node-$it-${server.id}" },
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                    ),
                )
                Text(
                    text = listOfNotNull(
                        server.protocol.takeIf { it.isNotBlank() }?.let(::protocolDisplayName),
                        hint?.let { uiText(it) } ?: uiText(server.subscription).takeIf { it.isNotBlank() },
                    ).joinToString(" · "),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            LatencyText(latencyMs = server.latencyMs, testing = latencyTesting, provisional = latencyProvisional)
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                // Decorative: the row itself is the action; the chevron only
                // shows that it opens the node list.
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(IconSize.Small),
            )
        }
        GroupDivider(startIndent = Spacing.XLarge)
        Row(modifier = Modifier.fillMaxWidth()) {
            NodeQuickAction(
                text = if (latencyTesting) "测速中…" else "测速",
                icon = Icons.Rounded.Speed,
                onClick = onRetestLatency,
                modifier = Modifier.weight(1f),
            )
            NodeQuickAction(
                text = "详情",
                icon = Icons.Rounded.Info,
                onClick = onOpenDetail,
                modifier = Modifier.weight(1f),
            )
            NodeQuickAction(
                text = "切换",
                icon = Icons.Rounded.SwapHoriz,
                onClick = onOpenServers,
                modifier = Modifier.weight(1f),
            )
        }
        if (onOpenConnectionHealth != null) {
            GroupDivider(startIndent = Spacing.XLarge)
            ListRow(
                title = uiText("连接健康", "Connection health", "Состояние подключения"),
                subtitle = uiText("当前 vs 最快", "Current vs fastest", "Текущий и самый быстрый"),
                icon = Icons.Rounded.Favorite,
                onClick = onOpenConnectionHealth,
            )
        }
    }
}

@Composable
private fun NodeQuickAction(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clickable(onClick = onClick)
            .heightIn(min = TouchTarget.Min)
            .padding(vertical = Spacing.ContentPadding),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Decorative: the action text beside it is the accessible name.
        Icon(icon, contentDescription = null, tint = Primary, modifier = Modifier.size(IconSize.Small))
        Spacer(modifier = Modifier.width(Spacing.Small))
        // 13.sp Medium read as a caption, not an action — the three actions
        // are the card's controls (better-typography: body text starts at
        // 16.sp; 15.sp is this scale's body step and keeps all three labels
        // on one line). The row already clears the 48.dp touch target.
        Text(
            text = uiText(text),
            color = TextPrimary,
            fontSize = TypeScale.Body,
            lineHeight = TypeScale.BodyLine,
            fontWeight = FontWeight.Medium,
        )
    }
}

/**
 * Round badge for a node: the country flag when one can be told from the name
 * (see NodeFlags), otherwise the first letter / emoji of the name.
 */
@Composable
internal fun NodeAvatar(server: ServerNode, size: androidx.compose.ui.unit.Dp = 40.dp) {
    val label = remember(server.name) {
        NodeFlags.flagFor(server.name) ?: server.name.trim().let { name ->
            val codePoint = name.codePointAt(0).takeIf { name.isNotEmpty() }
            when {
                codePoint == null -> "?"
                Character.isLetterOrDigit(codePoint) -> String(Character.toChars(codePoint)).uppercase()
                else -> String(Character.toChars(codePoint))
            }
        }
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Primary.copy(alpha = if (IsLightTheme) 0.10f else 0.20f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Primary,
            fontSize = TypeScale.ListTitle,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/**
 * Latency coloured by quality (peer-research tiers, Hiddify/FlClash):
 * green < 800ms, amber < 1500ms, red beyond. The old <400/<1000 cutoffs
 * are superseded by the research.
 *
 * S3: [provisional] is the staged-feedback state — the probe has run
 * 1 s without answering. A node with no result yet shows "暂无结果" in
 * grey instead of the pre-test blank/bolt, and the real number (or
 * failure) replaces it when it lands. A node with a previous result
 * keeps the "…" spinner state while re-testing.
 */
@Composable
internal fun LatencyText(
    latencyMs: Int,
    testing: Boolean = false,
    provisional: Boolean = false,
    fontSize: TextUnit = TypeScale.Meta,
    lineHeight: TextUnit = TypeScale.MetaLine,
) {
    val color = when {
        testing || latencyMs <= 0 -> TextSecondary
        // A real request through the node (handshake included), not a bare
        // TCP connect: a good node is a few hundred milliseconds.
        latencyMs < 800 -> Success
        latencyMs < 1500 -> Warning
        else -> Error
    }
    Text(
        text = when {
            testing && provisional && latencyMs <= 0 -> uiText("暂无结果", "No result yet", "Пока нет результата")
            testing -> "…"
            latencyMs > 0 -> "$latencyMs ms"
            else -> "--"
        },
        color = color,
        fontSize = fontSize,
        lineHeight = lineHeight,
        fontWeight = FontWeight.SemiBold,
        style = TabularNumbers,
        maxLines = 1,
    )
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun ServersScreen(
    padding: PaddingValues,
    sections: List<ServerSection>,
    /** The group the chip bar shows; "" means "the group holding the
     * selected node, else the first" (currentServerSection). */
    currentGroupId: String,
    onSelectGroup: (String) -> Unit,
    selectedServerId: String,
    onSelectServer: (String) -> Unit,
    onOpenServerDetail: (String) -> Unit,
    latencyTestingIds: Set<String>,
    /** S3: ids whose probe has run 1 s without answering yet (grey
     * "暂无结果" on the card instead of the pre-test bolt). */
    latencyProvisionalIds: Set<String> = emptySet(),
    onTestLatency: (String) -> Unit,
    /** S8: the Boolean is forceRetest — the dialog's "强制全测". */
    onTestGroupLatency: (List<String>, Boolean) -> Unit,
    /** "连最快": pick the fastest tested node and connect through the
     * existing select+connect path (MallocGfwApp wires this to
     * connectOrSwitchServer). Default no-op keeps other call sites compiling. */
    onConnectFastest: (String) -> Unit = {},
    downloadGroupId: String?,
    downloadProgress: String?,
    speedTestSizeMb: Int,
    onTestGroupDownload: (groupId: String, nodeIds: List<String>) -> Unit,
    onStopGroupDownload: () -> Unit,
    /** Nodes hidden because the bundled core can't run them (saved by an older build). */
    unsupportedCount: Int = 0,
    /** True until the first warmServerSections() lands (MallocGfwApp). */
    serversLoading: Boolean = false,
    onSpeedTestSizeChange: (Int) -> Unit = {},
    onClearTestResults: (() -> Unit)? = null,
    /**
     * F7 (Hiddify HISTORY.md v5.9.9): long-press the dialog title or the
     * action row's "测上下行" pill to open the speed-test settings.
     * Default no-op keeps the screenshot tests compiling.
     */
    onOpenSpeedTestSettings: () -> Unit = {},
    // F2 KeepTop (Hiddify parity): the footer card below the grid. All
    // defaulted, so the Paparazzi shots and any other call site keep
    // compiling; MallocGfwApp passes the live values.
    keepTopEnabled: Boolean = true,
    keepTopCount: Int = 5,
    loadBalanceStrategy: LoadBalanceStrategy = LoadBalanceStrategy.RoundRobin,
    /** Members the next connect would balance across (0: single-node fallback). */
    keepTopPoolSize: Int = 0,
    onKeepTopEnabledChange: (Boolean) -> Unit = {},
    onLoadBalanceStrategyChange: (LoadBalanceStrategy) -> Unit = {},
    // P3 merge wiring: shared-transition scopes + key prefix ("servers"), null from any
    // other call site. See sharedElementOrSelf in MallocGfwApp.kt.
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    sharedKeyPrefix: String? = null,
) {
    // Manual nodes live in Settings now (Settings → 高级 → 手动节点):
    // this page shows subscription groups only, never the Local group —
    // the filter applies to every number and list below, so the summary
    // header, search, speed test and bulk results all describe the
    // subscription working set the list actually shows.
    val subscriptionSections = remember(sections) { sections.filter { it.group.type != ServerGroupType.Local } }

    // ---- Status header: every number from real state (no fabricated counts) ----
    // sections arrive already filtered by the search text (groupedServers in
    // UiFormatting.kt) and by the legacy filter (normally "all"), so the
    // header describes the working set the list shows.
    val allNodes = remember(subscriptionSections) { subscriptionSections.flatMap { it.servers } }
    val hiddenCount = remember(subscriptionSections) { subscriptionSections.sumOf { it.hiddenUnsupportedNodeCount } }
    val totalCount = allNodes.size + hiddenCount
    // setNodeLatencies stamps latencyTestedAtMs on every attempt (success or
    // failure): tested = stamped, available = a latency came back,
    // unavailable = stamped but no latency, untested = never stamped.
    val testedCount = remember(allNodes) { allNodes.count { it.latencyTestedAtMs > 0L } }
    val availableCount = remember(allNodes) { allNodes.count { it.latencyMs > 0 } }
    val unavailableCount = testedCount - availableCount
    val untestedCount = allNodes.size - testedCount
    val fastestLatency = remember(allNodes) { allNodes.mapNotNull { it.latencyMs.takeIf { ms -> ms > 0 } }.minOrNull() }
    val testingCount = latencyTestingIds.size

    // ---- Local controls: one tap each, survive rotation ----
    // The speed-test dialog state lives here now (2026-12-04 polish):
    // the top-bar bolt that needed the MallocGfwApp hoist is gone, and
    // the only dialog entry is the action row's "测上下行" pill, which
    // opens it preset to download. The one-tap latency nonce is local
    // for the same reason — the action row's "测延迟" pill bumps it.
    var speedTestDialogOpen by rememberSaveable { mutableStateOf(false) }
    var speedTestDialogInitialType by rememberSaveable { mutableStateOf("latency") }
    var oneTapLatencyNonce by rememberSaveable { mutableIntStateOf(0) }
    // Bulk-test results panel (Throne pattern, research §2.7): opens by
    // hand from the summary header ("查看测速结果"), or on its own when a
    // bulk test started from the speed-test dialog finishes. Single-node
    // tests (row bolt, group bolt) never set bulkTestPending, so they
    // never auto-open the panel. bulkTestWasActive gates the completion:
    // a Start whose nodes were all already testing / unsupported never
    // observes an active run, so it must not auto-open on some later,
    // unrelated test finishing.
    var showBulkResults by rememberSaveable { mutableStateOf(false) }
    // Plain remember, deliberately NOT saveable: after a rotation or
    // process death the in-flight test is gone, and a restored "pending"
    // flag would auto-open the panel when some later, unrelated test
    // finishes. Missing one auto-open is harmless (the header's
    // "查看测速结果" always opens it by hand); a stale auto-open is not.
    var bulkTestPending by remember { mutableStateOf(false) }
    var bulkTestWasActive by remember { mutableStateOf(false) }
    val bulkTestingActive = latencyTestingIds.isNotEmpty() || downloadGroupId != null
    LaunchedEffect(bulkTestingActive) {
        if (bulkTestingActive) {
            bulkTestWasActive = true
        } else if (bulkTestWasActive && bulkTestPending) {
            bulkTestWasActive = false
            bulkTestPending = false
            if (testedCount > 0) showBulkResults = true
        }
    }
    // Hiddify pin (research pattern 7): the just-tapped node keeps its
    // displayed index inside its section while latency results arrive and
    // re-sort around it. There is no sort/filter control anymore to clear
    // it with, so the pin releases when the test run ends instead, and the
    // row takes its true speed position.
    var pinnedNodeId by rememberSaveable { mutableStateOf<String?>(null) }
    var pinnedIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    // The pin holds while a test run is in flight (bulkTestingActive stays
    // true until the last node of the run finishes — every id is marked
    // in-flight up front) and releases the moment the run ends, so the
    // final order is the true speed order. First composition also lands
    // here with testing inactive; clearing an already-null pin is a no-op.
    LaunchedEffect(bulkTestingActive) {
        if (!bulkTestingActive) {
            pinnedNodeId = null
            pinnedIndex = null
        }
    }

    // FlClash proxies tab: one group at a time. The chip bar shows the
    // stored group (or the group holding the selected node, or the
    // first); switching chips only switches the group, never the
    // configuration.
    val currentSection = currentServerSection(subscriptionSections, currentGroupId, selectedServerId)
    // Visible cards, in display order: fastest first, by measured speed
    // (Hiddify default sort — see sortSectionNodes). There is no search
    // or filter anymore, so every node of the group is visible; the only
    // thing that re-orders cards is new measurements.
    val visible = remember(currentSection, pinnedNodeId, pinnedIndex) {
        sortSectionNodes(
            nodes = currentSection?.servers.orEmpty(),
            pinnedNodeId = pinnedNodeId,
            pinnedIndex = pinnedIndex,
        )
    }
    // One-tap latency (FlClash bolt): the action row's "测延迟" pill
    // bumps oneTapLatencyNonce (local state above). This runs the exact path the
    // speed-test dialog's "延迟" Start runs — bulkTestPending arms the
    // results panel's auto-open (the LaunchedEffect above), and
    // onTestGroupLatency runs the batch probe. beginLatencyTest skips
    // nodes already in flight, so a tap during a run is a no-op; the
    // guard is the same one the dialog relies on, not a second copy.
    // Empty group: nothing to test, no pending flag (a stale pending flag
    // would auto-open the panel when some later, unrelated test ends).
    // S8: same guard for the all-recently-tested case — arming the panel
    // when the run will skip every node is the same stale-flag bug.
    LaunchedEffect(oneTapLatencyNonce) {
        if (oneTapLatencyNonce > 0 && visible.isNotEmpty()) {
            val nowMs = System.currentTimeMillis()
            if (visible.any { it.latencyTestedAtMs <= nowMs - LATENCY_RECENT_SKIP_MS }) {
                bulkTestPending = true
            }
            onTestGroupLatency(visible.map { it.id }, false)
        }
    }
    // Per-group scroll memory (FlClash ProxiesTabView PageStorageKey):
    // each group keeps its own grid position, restored on switch-back
    // and across rotation.
    val gridGroupId = currentSection?.group?.id.orEmpty()
    val gridState = rememberSaveable(key = "servers-grid-$gridGroupId", saver = LazyGridState.Saver) { LazyGridState() }

    // b3 (FlClash proxies.dart:169 top-bar locate icon → tab.dart:79
    // scrollToGroupSelected → common.dart:57 selectedRowOffset):
    // scroll the grid to the selected node. FlClash computes the row
    // offset as (index ~/ columns) * rowExtent and animates the scroll
    // controller; LazyGrid animateScrollToItem(index) is the Compose
    // equivalent — it lands the selected card at the top of the grid.
    val gridScope = rememberCoroutineScope()
    fun scrollToSelectedNode() {
        val index = visible.indexOfFirst { it.id == selectedServerId }.takeIf { it >= 0 } ?: return
        gridScope.launch { gridState.animateScrollToItem(index) }
    }

    // Which conditional states are shown: the loading gate replaces the
    // empty state, never both (research pattern 8).
    val showLoading = serversLoading && subscriptionSections.isEmpty()
    val showEmpty = !showLoading && allNodes.isEmpty()
    val showUnsupported = unsupportedCount > 0
    // Records the tapped card's displayed index for the pin (research
    // pattern 7). Set before the select/detail action runs.
    fun pinRow(id: String) {
        pinnedNodeId = id
        pinnedIndex = visible.indexOfFirst { it.id == id }.takeIf { it >= 0 }
    }

    // The page is a fixed column now (FlClash proxies tab): the status
    // header and the chip bar stay put, only the grid scrolls. Gaps keep
    // the old rhythm — a 20.dp bottom pad + 4.dp arrangement = the 24.dp
    // section gap (better-layout: "Group with space, not lines") — except
    // under the header, which uses 12.dp so the first grid row shows
    // fully (user feedback 2026-12-04).
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .padding(mainScreenPadding()),
        verticalArrangement = Arrangement.spacedBy(Spacing.XSmall),
    ) {
        NodesStatusHeader(
            testedCount = testedCount,
            totalCount = totalCount,
            availableCount = availableCount,
            unavailableCount = unavailableCount,
            untestedCount = untestedCount,
            fastestLatencyMs = fastestLatency,
            testingCount = testingCount,
            downloadProgress = downloadProgress.takeIf { downloadGroupId != null },
            onStopDownload = onStopGroupDownload,
            onOpenBulkResults = { showBulkResults = true },
            bulkResultsEnabled = testedCount > 0,
            modifier = Modifier.padding(bottom = Spacing.Large),
        )
        // FlClash (profiles.dart / navigation.dart): subscriptions live on
        // their own page (the 配置 bottom tab), never in the proxies body
        // — so neither the "订阅管理" row nor the "自动选择节点" row
        // (moved to Settings → 通用) is rendered here anymore.
        // Hidden-nodes notice, demoted from a full card to a caption
        // row directly under the status header: same exact text, Meta size,
        // no card chrome. The count also lives in the summary card and
        // in each group header's meta line (FlClash shows counts there).
        if (showUnsupported) {
            Text(
                text = uiText(
                    "$unsupportedCount 个节点因协议不受支持已隐藏（多为旧版本保存的 SSR / TUIC 等）。节点数据保留，未删除。",
                    "$unsupportedCount node(s) are hidden because their protocol isn't supported (usually SSR / TUIC saved by an older build). Their data is kept, not deleted.",
                    "$unsupportedCount узлов скрыто: протокол не поддерживается (обычно SSR / TUIC из старой версии). Данные сохранены.",
                ),
                color = TextSecondary,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
                modifier = Modifier.padding(
                    start = Spacing.TightGap,
                    bottom = Spacing.XXLarge,
                ),
            )
        }
        // FlClash proxies tab: the chip bar switches group; the grid
        // below shows only the current group's cards. The subscription
        // chip is gone (the 配置 tab already shows it — user feedback
        // 2026-12-04); in its place a compact action row — locate +
        // one-tap latency + download test — under the chips. One group
        // only: no chips to switch, so only the action row shows.
        // Hidden while the sections are still loading (no groups to
        // switch between yet).
        if (subscriptionSections.isNotEmpty()) {
            Column(
                modifier = Modifier.padding(bottom = Spacing.XXLarge),
                verticalArrangement = Arrangement.spacedBy(Spacing.Medium),
            ) {
                if (subscriptionSections.size > 1) {
                    GroupChipBar(
                        groups = subscriptionSections.map { it.group },
                        currentGroupId = currentSection?.group?.id.orEmpty(),
                        onSelectGroup = onSelectGroup,
                    )
                }
                NodesActionRow(
                    onLocateSelected = ::scrollToSelectedNode,
                    locateEnabled = selectedServerId != null && visible.any { it.id == selectedServerId },
                    onTestLatency = { oneTapLatencyNonce++ },
                    onTestDownload = {
                        speedTestDialogInitialType = "download"
                        speedTestDialogOpen = true
                    },
                    onOpenSpeedTestSettings = onOpenSpeedTestSettings,
                )
            }
        }
        Box(modifier = Modifier.weight(1f)) {
            if (showLoading) {
                // Loading gate (research pattern 8, MikuRay's
                // hasLoadedData): sections have not arrived yet — show a
                // spinner and never flash the empty state.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Spacing.XXLarge),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.Medium, Alignment.CenterHorizontally),
                ) {
                    CircularProgressIndicator(color = Primary)
                    Text(
                        text = uiText("加载中…", "Loading…", "Загрузка…"),
                        color = TextSecondary,
                        fontSize = TypeScale.Body,
                        lineHeight = TypeScale.BodyLine,
                    )
                }
            } else if (showEmpty) {
                SurfaceCard(
                    contentArrangement = Arrangement.spacedBy(Spacing.Large),
                    modifier = Modifier.padding(bottom = Spacing.XXLarge),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.ContentPadding),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(Radius.MediumShape)
                                .background(Primary.copy(alpha = if (IsLightTheme) 0.12f else 0.20f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Dns,
                                contentDescription = null,
                                tint = Primary,
                                modifier = Modifier.size(IconSize.Standard),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(Spacing.TightGap),
                        ) {
                            Text(
                                text = uiText("暂无节点", "No nodes yet", "Пока нет узлов"),
                                color = TextPrimary,
                                fontSize = TypeScale.CardTitle,
                                lineHeight = TypeScale.CardTitleLine,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = uiText(
                                    "导入订阅后，这里会列出全部线路。",
                                    "Import a subscription and it will show up here.",
                                    "Импортируйте подписку — она появится здесь.",
                                ),
                                color = TextSecondary,
                                fontSize = TypeScale.Meta,
                                lineHeight = TypeScale.MetaLine,
                            )
                        }
                    }
                }
            } else if (visible.isEmpty()) {
                // A subscription group with no nodes (all its nodes were
                // hidden, or the subscription is empty).
                Text(
                    text = uiText("该分组暂无节点", "No nodes in this group", "В этой группе нет узлов"),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                    modifier = Modifier.padding(
                        start = Spacing.TightGap,
                        top = Spacing.XXLarge,
                    ),
                )
            } else {
                // FlClash proxies tab (tab.dart:260-268): 2 columns,
                // 8.dp gaps, fixed 86.dp card height, per-group scroll
                // memory. Cards re-order themselves as results land
                // (sortSectionNodes, Hiddify default) — no style or sort
                // menu: one fixed style, one fixed sort (user decision).
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    state = gridState,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(visible, key = { it.id }) { server ->
                        ServerGridCard(
                            server = server,
                            selected = selectedServerId == server.id,
                            testing = latencyTestingIds.contains(server.id),
                            provisional = latencyProvisionalIds.contains(server.id),
                            onSelect = {
                                pinRow(server.id)
                                onSelectServer(server.id)
                            },
                            onOpenDetail = {
                                pinRow(server.id)
                                onOpenServerDetail(server.id)
                            },
                            onTestLatency = { onTestLatency(server.id) },
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope,
                            sharedKeyPrefix = sharedKeyPrefix,
                            // Placement spring only, no fade: the grid
                            // re-sorts as results land, and a fade on
                            // every re-sort would flash the whole page.
                            modifier = Modifier.animateItem(placementSpec = motionSpring()),
                        )
                    }
                }
            }
        }
        // F2 KeepTop footer (Hiddify KeepTopFooter): fixed at the page
        // bottom, below the grid — never inside the scrolling grid, so it
        // stays reachable. "重新测试" re-runs the batch probe over all
        // subscription nodes (the same path the dialog's Start runs, so the
        // results panel auto-opens when it finishes); the pool itself is
        // rebuilt on the next connect, from these fresh results. Empty
        // list: nothing to test, no pending flag (same guard as the
        // one-tap path above).
        KeepTopFooterCard(
            enabled = keepTopEnabled,
            count = keepTopCount,
            poolSize = keepTopPoolSize,
            strategy = loadBalanceStrategy,
            retestEnabled = allNodes.isNotEmpty() && !bulkTestingActive,
            onEnabledChange = onKeepTopEnabledChange,
            onStrategyChange = onLoadBalanceStrategyChange,
            onRetest = {
                if (allNodes.isNotEmpty()) {
                    bulkTestPending = true
                    onTestGroupLatency(allNodes.map { it.id }, true)
                }
            },
        )
    }

    if (speedTestDialogOpen) {
        NodesSpeedTestDialog(
            // The dialog always tests the current group's visible cards.
            // Opened only from the action row's "测上下行" pill, preset
            // to download (the pill sets initialTestType first).
            initialTestType = speedTestDialogInitialType,
            nodes = visible,
            sizeMb = speedTestSizeMb,
            onSizeChange = onSpeedTestSizeChange,
            onClearResults = onClearTestResults,
            // Start dismisses the dialog (the ChoiceDialogFrame pattern:
            // every other caller dismisses in onSave; this one never did,
            // so after "开始测试" the dialog played its exit animation and
            // then stayed mounted invisible, with back/outside-tap
            // swallowed by the frame's exit guard) and arms the results
            // panel's auto-open for when this bulk test finishes.
            onTestLatency = { ids, forceRetest ->
                // S8: only arm the results panel when the run will test
                // at least one node — an all-skipped run must not leave a
                // stale pending flag (same guard as the one-tap path).
                // The dialog's ids are a subset of visible, so visible
                // is the list to check them against.
                val nowMs = System.currentTimeMillis()
                if (forceRetest || ids.any { id ->
                        visible.firstOrNull { it.id == id }
                            ?.let { it.latencyTestedAtMs <= nowMs - LATENCY_RECENT_SKIP_MS } == true
                    }
                ) {
                    bulkTestPending = true
                }
                speedTestDialogOpen = false
                onTestGroupLatency(ids, forceRetest)
            },
            onTestDownload = { groupId, ids ->
                bulkTestPending = true
                speedTestDialogOpen = false
                onTestGroupDownload(groupId, ids)
            },
            onOpenSpeedTestSettings = onOpenSpeedTestSettings,
            onDismiss = { speedTestDialogOpen = false },
        )
    }

    if (showBulkResults) {
        BulkTestResultsPanel(
            nodes = allNodes,
            testingCount = testingCount,
            selectedServerId = selectedServerId,
            onSelectServer = onSelectServer,
            onConnectFastest = { id ->
                showBulkResults = false
                onConnectFastest(id)
            },
            onDismiss = { showBulkResults = false },
        )
    }
}

/**
 * F2 KeepTop footer (Hiddify KeepTopFooter + ProxyModeSelectionWidget):
 * a plain-language line saying what the pool is doing right now, a switch,
 * the strategy picker and a "重新测试" button that re-measures the pool
 * data. The strategy labels are Hiddify's (Round robin / Consistent hash
 * / Sticky); the two strategies Xray has no native equivalent for say so
 * in the note underneath instead of pretending to be the real thing.
 * The pool itself is rebuilt on the next connect — the footer never claims
 * a switch or a strategy change has already taken effect mid-connection
 * (MallocGfwApp reconnects a running VPN when either changes).
 */
@Composable
private fun KeepTopFooterCard(
    enabled: Boolean,
    count: Int,
    poolSize: Int,
    strategy: LoadBalanceStrategy,
    retestEnabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onStrategyChange: (LoadBalanceStrategy) -> Unit,
    onRetest: () -> Unit,
) {
    SurfaceCard(
        contentArrangement = Arrangement.spacedBy(Spacing.Medium),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.Large),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Spacing.TightGap),
            ) {
                Text(
                    text = uiText(
                        "只留最快的 $count 个在跑",
                        "Only the fastest $count stay running",
                        "Только $count самых быстрых остаются в работе",
                    ),
                    color = TextPrimary,
                    fontSize = TypeScale.CardTitle,
                    lineHeight = TypeScale.CardTitleLine,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = when {
                        !enabled -> uiText(
                            "已关：只连当前选中的节点，不分流。",
                            "Off: only the selected node is used, no balancing.",
                            "Выкл.: используется только выбранный узел, без балансировки.",
                        )
                        poolSize >= 2 -> uiText(
                            "正在用最快的 $poolSize 个节点分流，流量按所选策略走；下次连接时按最新测速结果重新选。",
                            "Balancing across the fastest $poolSize nodes, using the strategy below; the pool is re-picked on the next connect from the latest results.",
                            "Балансировка по $poolSize самым быстрым узлам по выбранной стратегии; пул пересобирается при следующем подключении по свежим замерам.",
                        )
                        else -> uiText(
                            "只有 1 个节点有新鲜测速结果，暂用单节点连接；点“重新测试”测一轮，凑够 2 个就开始分流。",
                            "Only one node has a fresh result, so this runs as a single node for now; tap “Test again” to measure a round — balancing starts once two nodes are measured.",
                            "Свежий замер есть только у одного узла — пока одиночное подключение; нажмите «Проверить снова» — балансировка начнётся, когда будет измерено два узла.",
                        )
                    },
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                )
            }
            TogglePill(checked = enabled, onClick = { onEnabledChange(!enabled) })
        }
        if (enabled) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
            ) {
                LoadBalanceStrategy.entries.forEach { option ->
                    KeepTopStrategyPill(
                        text = when (option) {
                            LoadBalanceStrategy.RoundRobin -> "Round robin"
                            LoadBalanceStrategy.ConsistentHash -> "Consistent hash"
                            LoadBalanceStrategy.Sticky -> "Sticky"
                        },
                        selected = option == strategy,
                        onClick = { onStrategyChange(option) },
                    )
                }
            }
            if (!XrayConfigFactory.isNativeBalancerStrategy(strategy)) {
                Text(
                    text = uiText(
                        "Xray 内核没有这个策略，实际按随机分流。",
                        "Xray has no such strategy; traffic is balanced randomly.",
                        "В Xray нет такой стратегии — трафик распределяется случайно.",
                    ),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                )
            }
            Box(
                modifier = Modifier
                    .height(40.dp)
                    .clip(Radius.PillShape)
                    .background(if (retestEnabled) SurfaceHigh else ControlSurfaceColor)
                    .then(if (retestEnabled) Modifier.clickable(onClick = onRetest) else Modifier)
                    .padding(horizontal = Spacing.Large),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.TightGap),
                ) {
                    Icon(
                        Icons.Rounded.Sync,
                        contentDescription = null,
                        tint = if (retestEnabled) Primary else TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = uiText("重新测试", "Test again", "Проверить снова"),
                        color = if (retestEnabled) TextPrimary else TextSecondary,
                        fontSize = TypeScale.Body,
                        lineHeight = TypeScale.BodyLine,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** One strategy option: the group-chip selected style (Primary fill, accent text). */
@Composable
private fun KeepTopStrategyPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .height(40.dp)
            .clip(Radius.PillShape)
            .background(if (selected) Primary else SurfaceHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.Large),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (selected) AccentContentColor else TextSecondary,
            fontSize = TypeScale.Body,
            lineHeight = TypeScale.BodyLine,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

/**
 * Sorts one section's visible rows by measured speed — the Hiddify
 * default (ProxiesSort 延迟): tested nodes first by latency ascending,
 * then by measured download speed descending when latencies tie, then by
 * name for a stable order; untested nodes (latencyMs <= 0) last, in
 * subscription order. Only real measurements rank: there is no per-node
 * upload measurement in this app (the engine has no upload test), so
 * download speed is the only speed key and nothing is fabricated. The
 * list re-sorts itself as results land, so after a speed test the
 * fastest nodes are on top with no user action — batch dialog and
 * single-node tests alike. A pinned node (just tapped) is moved back to
 * its recorded display index, so latency results re-sort around it
 * instead of flinging it away (Hiddify pin, research pattern 7); the pin
 * releases when the test run ends (ServersScreen).
 */
private fun sortSectionNodes(
    nodes: List<ServerNode>,
    pinnedNodeId: String?,
    pinnedIndex: Int?,
): List<ServerNode> {
    var list = nodes.sortedWith(
        compareBy(
            { it.latencyMs <= 0 },
            { it.latencyMs },
            { -(it.downloadBps.coerceAtLeast(0L)) },
            { it.name.lowercase() },
        ),
    )
    if (pinnedNodeId != null && pinnedIndex != null) {
        val current = list.indexOfFirst { it.id == pinnedNodeId }
        if (current >= 0 && current != pinnedIndex) {
            val mutable = list.toMutableList()
            val node = mutable.removeAt(current)
            mutable.add(pinnedIndex.coerceIn(0, mutable.size), node)
            list = mutable
        }
    }
    return list
}

/**
 * Status summary at the top of the nodes page (Hiddify model): tested /
 * total with a progress bar, available / unavailable / untested counts,
 * fastest latency, and live test progress. The speed-test entries live
 * in the top bar (the bolt next to "+": tap = one-tap latency,
 * long-press = full dialog), not here.
 * Every number comes from the caller's state — nothing is fabricated.
 * Deliberately no mode chip: Hiddify's KeepTop card carries a run-mode
 * chip ("最快 N 个" / "全部" / "手动选的"), but Hopoint has no keep-top
 * run mode — the list shows every node, fastest first, so a chip here
 * would imply a second, competing setting.
 */
@Composable
private fun NodesStatusHeader(
    testedCount: Int,
    totalCount: Int,
    availableCount: Int,
    unavailableCount: Int,
    untestedCount: Int,
    fastestLatencyMs: Int?,
    testingCount: Int,
    downloadProgress: String?,
    onStopDownload: () -> Unit,
    /** Manual entry to the bulk-test results panel; hidden while nothing is tested yet. */
    onOpenBulkResults: () -> Unit = {},
    bulkResultsEnabled: Boolean = false,
    modifier: Modifier = Modifier,
) {
    // Compact header (user feedback 2026-12-04: the card was so tall
    // the first grid row only showed half): 12dp compact padding,
    // one-step-smaller title, 3dp progress, compact results row.
    // Every number is still shown — nothing was deleted to shrink it.
    SurfaceCard(
        compact = true,
        contentArrangement = Arrangement.spacedBy(Spacing.Small),
        modifier = modifier,
    ) {
        // The speed-test entry lives in the page's action row (locate +
        // one-tap latency + download test): one test entry only, so the
        // header carries no button anymore.
        Column(
            verticalArrangement = Arrangement.spacedBy(Spacing.TightGap),
        ) {
                Text(
                    text = uiText("已测 $testedCount / 共 $totalCount", "Tested $testedCount / $totalCount", "Проверено: $testedCount из $totalCount"),
                    color = TextPrimary,
                    fontSize = TypeScale.CardTitle,
                    lineHeight = TypeScale.CardTitleLine,
                    fontWeight = FontWeight.Bold,
                    style = TabularNumbers,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        append(uiText("可用 $availableCount", "Available $availableCount", "Доступно: $availableCount"))
                        append(" · ")
                        append(uiText("不可用 $unavailableCount", "Unavailable $unavailableCount", "Недоступно: $unavailableCount"))
                        append(" · ")
                        append(uiText("未测 $untestedCount", "Untested $untestedCount", "Не проверено: $untestedCount"))
                        fastestLatencyMs?.let { append(" · ${uiText("最快", "Fastest", "Мин. задержка")} $it ms") }
                    },
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                    style = TabularNumbers,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        // 3dp, not the M3 default 4dp: the header is already tall, and
        // the bar is a status strip, not an interaction target.
        // LinearProgressIndicator fixes its own height internally, so
        // the clip on the 3dp box is what actually thins it.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(CircleShape),
        ) {
            LinearProgressIndicator(
                progress = { if (totalCount > 0) testedCount.toFloat() / totalCount else 0f },
                modifier = Modifier.fillMaxWidth(),
                color = Primary,
                trackColor = SurfaceLow,
            )
        }
        if (testingCount > 0) {
            Text(
                text = uiText("测速中 $testingCount 个…", "Testing $testingCount…", "Проверка: $testingCount…"),
                color = Primary,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
                fontWeight = FontWeight.SemiBold,
                style = TabularNumbers,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (downloadProgress != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
            ) {
                Text(
                    text = uiText("下载测速 $downloadProgress", "Download test $downloadProgress", "Проверка загрузки $downloadProgress"),
                    color = Primary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                    fontWeight = FontWeight.SemiBold,
                    style = TabularNumbers,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = uiText("停止", "Stop", "Стоп"),
                    color = Error,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .heightIn(min = TouchTarget.Min)
                        .clickable(onClick = onStopDownload)
                        .padding(horizontal = Spacing.Medium, vertical = Spacing.Medium),
                )
            }
        }
        // Manual entry to the bulk-test results panel (Throne pattern):
        // one centred row under the progress, shown only once a result
        // exists. The auto-open on bulk-test completion covers the first
        // run; this covers every later look (results from an earlier test,
        // or a test that finished while the user was on another page).
        if (bulkResultsEnabled) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(Radius.MediumShape)
                    .clickable(onClick = onOpenBulkResults)
                    .padding(vertical = Spacing.Medium),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = uiText("查看测速结果", "View test results", "Посмотреть результаты"),
                    color = Primary,
                    fontSize = TypeScale.Body,
                    lineHeight = TypeScale.BodyLine,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun NodeDetailScreen(
    padding: PaddingValues,
    server: ServerNode?,
    group: ServerGroup?,
    preProxyNode: ServerNode?,
    fallbackNode: ServerNode?,
    canSelectPreProxy: Boolean,
    canSelectFallback: Boolean,
    connectionStatus: ConnectionStatus,
    preProxyUnsupported: Boolean = false,
    activeServerId: String?,
    runtimeMessage: String?,
    onBack: () -> Unit,
    onConnect: () -> Unit,
    onTestLatency: () -> Unit,
    latencyTesting: Boolean,
    onOpenPreProxyPicker: () -> Unit,
    onOpenFallbackPicker: () -> Unit,
    onEditLocalNode: () -> Unit,
    onDeleteNode: (String) -> Unit,
    onDeleteGroup: (String) -> Unit,
    /** Visible favourite toggle (research: no hidden long-press gestures). Null until wired at the call site. */
    onToggleFavorite: ((String) -> Unit)? = null,
    onTestDownload: () -> Unit = {},
    downloadTesting: Boolean = false,
    // P3-A: shared-transition scopes + key prefix captured when the detail
    // was opened ("home" / "servers"), null from any other call site.
    // See sharedElementOrSelf in MallocGfwApp.kt.
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    sharedKeyPrefix: String? = null,
) {
    // Dialog/expand state survives rotation (scan 1.13).
    var showDeleteNodeDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteGroupDialog by rememberSaveable { mutableStateOf(false) }
    var showAllParameters by rememberSaveable { mutableStateOf(false) }
    var showShareDialog by rememberSaveable { mutableStateOf(false) }
    val isActiveServer = server?.id != null && server.id == activeServerId
    val parameterRows = remember(server?.id, server?.outboundJson, server?.rawUri) {
        server?.let(::buildNodeParameterRows).orEmpty()
    }
    val fallbackUnsupportedMessage = server
        ?.takeIf { canSelectFallback && !NodeLatencyTester.supportsHeartbeatFallback(it) }
        ?.let(NodeLatencyTester::heartbeatFallbackUnsupportedMessage)
    val fallbackUnsupportedUiMessage = server
        ?.takeIf { canSelectFallback && !NodeLatencyTester.supportsHeartbeatFallback(it) }
        ?.let {
            uiText(
                NodeLatencyTester.heartbeatFallbackUnsupportedMessage(it),
                "${it.protocol}/${it.transport} cannot be checked reliably while connected, so automatic fallback is unavailable.",
            )
        }
    val fallbackSelectionEnabled = canSelectFallback && fallbackUnsupportedMessage == null

    // Sections are labelled (SectionLabel) with 24.dp between sections
    // and 12.dp within: the 12.dp spacedBy plus the 12.dp top padding on
    // each label adds up to the 24.dp section gap (scan 1.12).
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = rememberRetainedLazyListState(),
        contentPadding = screenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.ContentPadding),
    ) {
        item(key = "detail-top-bar") {
            AppTopBar(title = "节点详情", subtitle = "线路信息", onBack = onBack)
        }
        item(key = "detail-header") {
            // P3-A: the shared pair with the list row / Home card that
            // opened this page — avatar flies from the row, title from the
            // row name (keys "node-avatar-<prefix>-<id>" / "node-<prefix>-<id>").
            // No server yet: plain header, no shared element.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.ContentPadding),
            ) {
                if (server != null) {
                    Box(
                        modifier = Modifier.sharedElementOrSelf(
                            key = sharedKeyPrefix?.let { "node-avatar-$it-${server.id}" },
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope,
                        ),
                    ) {
                        NodeAvatar(server = server)
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .sharedElementOrSelf(
                            key = server?.id?.let { id -> sharedKeyPrefix?.let { "node-$it-$id" } },
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope,
                        ),
                ) {
                    ScreenHeader(
                        title = server?.name ?: "暂无节点",
                        subtitle = server?.description ?: "当前没有可查看的节点信息。",
                    )
                }
            }
        }
        val showPreProxyRow = canSelectPreProxy || preProxyUnsupported
        if (server != null && (showPreProxyRow || canSelectFallback)) {
            item(key = "detail-routing-label") {
                SectionLabel("连接设置", modifier = Modifier.padding(top = Spacing.ContentPadding))
            }
            item(key = "detail-routing") {
                GroupedCard {
                    if (canSelectPreProxy) {
                        ListRow(
                            title = "前置代理",
                            subtitle = "重新连接后生效",
                            value = preProxyNode?.name ?: "未设置",
                            icon = Icons.Rounded.Link,
                            onClick = onOpenPreProxyPicker,
                        )
                    } else if (preProxyUnsupported) {
                        // Shown greyed rather than hidden, so the limit is visible. These
                        // nodes can still be chosen as another node's pre-proxy.
                        ListRow(
                            title = "前置代理",
                            subtitle = "该协议暂不支持",
                            value = "不支持",
                            icon = Icons.Rounded.Link,
                            enabled = false,
                            onClick = {},
                        )
                    }
                    if (showPreProxyRow && canSelectFallback) GroupDivider(startIndent = 58.dp)
                    if (canSelectFallback) {
                        ListRow(
                            title = "备用节点",
                            subtitle = fallbackUnsupportedUiMessage ?: "检测失败时自动切换",
                            value = if (fallbackUnsupportedMessage == null) fallbackNode?.name ?: "未设置" else "不支持",
                            icon = Icons.Rounded.SwapHoriz,
                            enabled = fallbackSelectionEnabled,
                            onClick = onOpenFallbackPicker,
                        )
                    }
                }
            }
        }
        item(key = "detail-status-label") {
            SectionLabel("连接状态", modifier = Modifier.padding(top = Spacing.ContentPadding))
        }
        item(key = "detail-status") {
            SurfaceCard {
                // F3: failed means tested but no latency (same definition
                // as the grid card), so the pill carries the reason.
                val detailFailed = server != null && server.latencyMs <= 0 && server.latencyTestedAtMs > 0L
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Eyebrow("当前状态")
                        Text(
                            when {
                                server == null -> uiText("等待导入")
                                connectionStatus == ConnectionStatus.Connected && isActiveServer -> uiText("当前已连接线路")
                                connectionStatus == ConnectionStatus.Connected -> uiText("可热切换到这条线路")
                                else -> uiText("可用节点")
                            },
                            fontSize = TypeScale.ListTitle,
                            lineHeight = TypeScale.ListTitleLine,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    // F4: tap-where-you-test — the latency pill re-tests
                    // latency, the download row below re-tests download.
                    Box(
                        modifier = Modifier.clickable(
                            enabled = server != null && !latencyTesting,
                            onClickLabel = uiText("测试延迟", "Test latency", "Проверить задержку"),
                            onClick = onTestLatency,
                        ),
                    ) {
                        StatusPill(
                            text = when {
                                server == null -> "--"
                                latencyTesting -> uiText("检测中…", "Testing…", "Проверка…")
                                server.latencyMs > 0 -> "${server.latencyMs} ms"
                                detailFailed -> latencyFailureShortLabel(server.latencyError)
                                else -> "--"
                            },
                            color = if (detailFailed) Error else Secondary,
                            background = (if (detailFailed) Error else Secondary).copy(alpha = 0.14f),
                        )
                    }
                }
                if (server != null) {
                    if (detailFailed) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = uiText(
                                    "失败原因：${latencyFailureShortLabel(server.latencyError)}",
                                    "Why it failed: ${latencyFailureShortLabel(server.latencyError)}",
                                    "Причина: ${latencyFailureShortLabel(server.latencyError)}",
                                ),
                                color = Error,
                                fontSize = TypeScale.Meta,
                                lineHeight = TypeScale.MetaLine,
                                fontWeight = FontWeight.SemiBold,
                            )
                            server.latencyError?.takeIf { it.isNotBlank() }?.let { raw ->
                                Text(
                                    text = raw,
                                    color = TextSecondary,
                                    fontSize = TypeScale.Meta,
                                    lineHeight = TypeScale.MetaLine,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .clickable(
                                enabled = !downloadTesting,
                                onClickLabel = uiText("测下载速度", "Test download speed", "Проверить загрузку"),
                                onClick = onTestDownload,
                            )
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            uiText("下载速度", "Download", "Загрузка"),
                            color = TextSecondary,
                            fontSize = TypeScale.Meta,
                            lineHeight = TypeScale.MetaLine,
                        )
                        if (downloadTesting || server.downloadBps != 0L) {
                            DownloadSpeedText(server.downloadBps.takeIf { it != 0L }, testing = downloadTesting)
                        } else {
                            Text(uiText("未测试", "Not tested", "Не проверялось"), color = TextSecondary, fontSize = TypeScale.Tiny, lineHeight = TypeScale.TinyLine)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(Spacing.XLarge))
                TwoColumnInfoGrid(
                    items = listOf(
                        "协议" to (server?.protocol ?: "--"),
                        "安全层" to (server?.security?.let { uiText(it) } ?: "--"),
                        "传输层" to (server?.transport ?: "--"),
                        "Flow" to (server?.flow?.let { uiText(it) } ?: "--"),
                    ),
                    compact = true,
                )
            }
        }
        item(key = "detail-info-label") {
            SectionLabel("节点信息", modifier = Modifier.padding(top = Spacing.ContentPadding))
        }
        item(key = "detail-info") {
            SurfaceCard {
                DetailRow(
                    label = "接入地址",
                    value = server?.address ?: "暂无",
                    trailing = uiText("端口 ${server?.port ?: "--"}", "Port ${server?.port ?: "--"}", "Порт ${server?.port ?: "--"}"),
                )
                Spacer(modifier = Modifier.height(Spacing.ContentPadding))
                DetailRow(
                    label = "订阅来源",
                    value = server?.subscription?.let { uiText(it) } ?: uiText("未导入"),
                    trailing = group?.let { if (it.type == ServerGroupType.Local) "Local" else "订阅组" } ?: "官方核心兼容",
                )
            }
        }
        if (parameterRows.isNotEmpty()) {
            item(key = "detail-params") {
                // Raw parameters are long; keep them folded until asked for.
                GroupedCard {
                    ListRow(
                        title = "全部参数",
                        value = uiText("${parameterRows.size} 项", "${parameterRows.size} items", "Параметров: ${parameterRows.size}"),
                        icon = Icons.Rounded.Code,
                        onClick = { showAllParameters = !showAllParameters },
                        trailing = {
                            Icon(
                                imageVector = if (showAllParameters) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                // Decorative: the row itself toggles, and the
                                // title carries the action.
                                contentDescription = null,
                                tint = TextSecondary,
                            )
                        },
                    )
                    if (showAllParameters) {
                        GroupDivider()
                        Column(
                            modifier = Modifier.padding(Spacing.XLarge),
                            verticalArrangement = Arrangement.spacedBy(Spacing.ContentPadding),
                        ) {
                            parameterRows.forEach { entry ->
                                // Values are raw config data; only the security label is a display word.
                                ParameterReadRow(
                                    label = entry.first,
                                    value = if (entry.first == "安全层") uiText(entry.second) else entry.second,
                                )
                            }
                        }
                    }
                }
            }
        }
        item(key = "detail-actions-label") {
            SectionLabel("操作", modifier = Modifier.padding(top = Spacing.ContentPadding))
        }
        item(key = "detail-actions") {
            ButtonRow(
                primaryText = when {
                    server == null -> "返回线路页"
                    connectionStatus == ConnectionStatus.Connected && isActiveServer -> "当前线路已连接"
                    connectionStatus == ConnectionStatus.Connected -> "切换为当前线路"
                    else -> "连接此线路"
                },
                onPrimary = if (server == null) onBack else onConnect,
                secondaryText = if (latencyTesting) "检测中…" else "测试延迟",
                onSecondary = onTestLatency,
                tertiaryText = when {
                    server == null -> null
                    group?.type == ServerGroupType.Local -> "编辑节点"
                    group?.type == ServerGroupType.Subscription -> "删除整个订阅"
                    else -> null
                },
                onTertiary = when {
                    server == null -> null
                    group?.type == ServerGroupType.Local -> onEditLocalNode
                    group?.type == ServerGroupType.Subscription -> ({ showDeleteGroupDialog = true })
                    else -> null
                },
            )
        }
        // Favourite is a labelled row with text, not an icon-only mystery
        // (and not a hidden long-press on the list row, which the new
        // ServerCard no longer offers): the row names the action and shows
        // the current state. Shown only once the call site wires the toggle.
        if (server != null && onToggleFavorite != null) {
            item(key = "detail-favorite") {
                GroupedCard {
                    ListRow(
                        title = uiText("收藏节点", "Favourite node", "В избранное"),
                        subtitle = uiText("收藏后可在节点页用“收藏”筛选快速找到它", "Find it fast with the Favourites filter on the nodes page", "Быстрый поиск через фильтр «Избранное» на странице узлов"),
                        value = if (server.favorite) uiText("已收藏", "Favourited", "В избранном") else uiText("未收藏", "Not favourited", "Не в избранном"),
                        valueColor = if (server.favorite) Primary else TextSecondary,
                        icon = Icons.Rounded.Star,
                        iconTint = if (server.favorite) Primary else TextSecondary,
                        showChevron = false,
                        onClick = { onToggleFavorite.invoke(server.id) },
                    )
                }
            }
        }
        if (server != null) {
            item(key = "detail-download") {
                CompactOutlinedActionButton(
                    text = if (downloadTesting) uiText("下载测速中…", "Testing download…", "Проверка загрузки…") else uiText("测下载速度", "Test download speed", "Проверить загрузку"),
                    onClick = { if (!downloadTesting) onTestDownload() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "detail-share") {
                CompactOutlinedActionButton(
                    text = uiText("分享节点", "Share node", "Поделиться узлом"),
                    onClick = { showShareDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (server != null && group?.type == ServerGroupType.Local) {
            item(key = "detail-delete") {
                CompactOutlinedActionButton(
                    text = "删除节点",
                    onClick = { showDeleteNodeDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (!runtimeMessage.isNullOrBlank() && runtimeMessage != "官方 Xray 内核已就绪") {
            item(key = "detail-note") {
                NoteBox(text = runtimeMessage)
            }
        }
    }

    if (showShareDialog && server != null) {
        NodeShareDialog(server = server, onDismiss = { showShareDialog = false })
    }

    if (showDeleteNodeDialog && server != null) {
                ConfirmDeleteDialog(
            title = "删除节点",
            message = uiText(
                "确认删除本地节点“${server.name}”？删除后需要重新导入才能恢复。",
                "Delete local node \"${server.name}\"? You will need to import it again to restore it.", "Удалить локальный узел «${server.name}»? Чтобы восстановить его, понадобится импортировать заново.",
            ),
            confirmText = "删除",
            onConfirm = {
                showDeleteNodeDialog = false
                onDeleteNode(server.id)
            },
            onDismiss = { showDeleteNodeDialog = false },
        )
    }

    if (showDeleteGroupDialog && group != null) {
        ConfirmDeleteDialog(
            title = "删除订阅组",
            message = uiText(
                "确认删除订阅组“${group.name}”？组内所有节点都会一起删除。",
                "Delete subscription group \"${group.name}\" and all nodes in it?", "Удалить группу подписки «${group.name}» и все её узлы?",
            ),
            confirmText = "删除",
            onConfirm = {
                showDeleteGroupDialog = false
                onDeleteGroup(group.id)
            },
            onDismiss = { showDeleteGroupDialog = false },
        )
    }
}

@Composable
internal fun PreProxyNodePickerScreen(
    padding: PaddingValues,
    mode: NodeLinkPickerMode,
    server: ServerNode?,
    group: ServerGroup?,
    candidates: List<ServerNode>,
    selectedServerId: String,
    onBack: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val title = when (mode) {
        NodeLinkPickerMode.PreProxy -> "前置代理"
        NodeLinkPickerMode.Fallback -> "备用节点"
    }
    val headerTitle = when (mode) {
        NodeLinkPickerMode.PreProxy -> uiText(
            "为 ${server?.name ?: "当前节点"} 选择前置代理",
            "Choose pre-proxy for ${server?.name ?: uiText("当前节点")}", "Предварительный прокси для ${server?.name ?: uiText("当前节点")}",
        )
        NodeLinkPickerMode.Fallback -> uiText(
            "为 ${server?.name ?: "当前节点"} 选择备用节点",
            "Choose fallback for ${server?.name ?: uiText("当前节点")}", "Резервный узел для ${server?.name ?: uiText("当前节点")}",
        )
    }
    val headerSubtitle = when (mode) {
        NodeLinkPickerMode.PreProxy -> "选择任意可用节点作为跳板。"
        NodeLinkPickerMode.Fallback -> "当前节点检测失败时，会自动断开并切换到备用节点。"
    }
    val emptyTitle = when (mode) {
        NodeLinkPickerMode.PreProxy -> "不使用前置代理"
        NodeLinkPickerMode.Fallback -> "不使用备用节点"
    }
    val emptySubtitle = when (mode) {
        NodeLinkPickerMode.PreProxy -> "直接连接目标节点"
        NodeLinkPickerMode.Fallback -> "检测失败时只提示，不自动切换"
    }
    val emptyListText = when (mode) {
        NodeLinkPickerMode.PreProxy -> "当前没有其它可用节点可做前置代理。"
        NodeLinkPickerMode.Fallback -> "当前没有其它可用节点可做备用节点。"
    }
    val fallbackUnsupportedMessage = server
        ?.takeIf { mode == NodeLinkPickerMode.Fallback && !NodeLatencyTester.supportsHeartbeatFallback(it) }
        ?.let(NodeLatencyTester::heartbeatFallbackUnsupportedMessage)
    val fallbackUnsupportedUiMessage = server
        ?.takeIf { mode == NodeLinkPickerMode.Fallback && !NodeLatencyTester.supportsHeartbeatFallback(it) }
        ?.let {
            uiText(
                NodeLatencyTester.heartbeatFallbackUnsupportedMessage(it),
                "${it.protocol}/${it.transport} cannot be checked reliably while connected, so automatic fallback is unavailable.",
            )
        }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = rememberRetainedLazyListState(),
        contentPadding = screenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.XLarge),
    ) {
        item {
            AppTopBar(
                title = title,
                subtitle = group?.name ?: "当前节点",
                onBack = onBack,
            )
        }
        item {
            ScreenHeader(
                title = headerTitle,
                subtitle = fallbackUnsupportedUiMessage ?: headerSubtitle,
            )
        }
        item {
            SettingsGroup(title = "当前设置") {
                MediaRoutingNodeRow(
                    title = emptyTitle,
                    subtitle = emptySubtitle,
                    selected = selectedServerId.isBlank(),
                    onClick = { onSelect("") },
                    enabled = fallbackUnsupportedMessage == null,
                )
            }
        }
        item {
            SettingsGroup(title = "可用节点") {
                if (candidates.isEmpty()) {
                    Text(uiText(emptyListText), color = TextSecondary)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.ContentPadding)) {
                        candidates.forEach { node ->
                            MediaRoutingNodeRow(
                                title = node.name,
                                subtitle = "${node.subscription} · ${node.protocol} · ${node.transport}",
                                selected = selectedServerId == node.id,
                                onClick = { onSelect(node.id) },
                                enabled = fallbackUnsupportedMessage == null,
                            )
                        }
                    }
                }
            }
        }
    }
}
