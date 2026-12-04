package com.mallocgfw.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import com.mallocgfw.app.ui.theme.PrimaryStrong
import com.mallocgfw.app.ui.theme.Error
import com.mallocgfw.app.ui.theme.IsLightTheme
import com.mallocgfw.app.ui.theme.Success
import com.mallocgfw.app.ui.theme.Surface as SurfaceTone
import com.mallocgfw.app.ui.theme.TextPrimary
import com.mallocgfw.app.ui.theme.Warning
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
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
import com.mallocgfw.app.model.ProxyMode
import com.mallocgfw.app.model.RuleSourceItem
import com.mallocgfw.app.model.ServerGroup
import com.mallocgfw.app.model.NodeFlags
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.model.SubscriptionItem
import com.mallocgfw.app.model.ServerGroupType
import com.mallocgfw.app.model.ssrCompatibilityLabel
import com.mallocgfw.app.ui.theme.Primary
import com.mallocgfw.app.ui.theme.Secondary
import com.mallocgfw.app.ui.theme.SurfaceHigh
import com.mallocgfw.app.ui.theme.SurfaceLow
import com.mallocgfw.app.ui.theme.TextSecondary
import com.mallocgfw.app.xray.NodeLatencyTester
import com.mallocgfw.app.xray.VpnRuntimeSnapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    onToggleConnection: () -> Unit,
    onRetestLatency: () -> Unit,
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
                    onOpenServers = onOpenServers,
                    onOpenImport = onOpenImport,
                    onOpenDetail = onOpenNodeDetail,
                    onRetestLatency = onRetestLatency,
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
                subtitle = "打开应用时恢复上次线路。",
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
    onOpenServers: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenDetail: () -> Unit,
    onRetestLatency: () -> Unit,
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
            LatencyText(latencyMs = server.latencyMs, testing = latencyTesting)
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
 */
@Composable
internal fun LatencyText(
    latencyMs: Int,
    testing: Boolean = false,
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
    listState: LazyListState,
    sections: List<ServerSection>,
    isGroupExpanded: (String) -> Boolean,
    selectedServerId: String,
    // Legacy five-chip filter ("all"/"asia"/"latency"/"favorites"/"fast"):
    // sections already reflect it, and the chips are gone, so in practice
    // this is always "all". Kept for call-site compatibility
    // (MallocGfwApp passes it).
    filter: String,
    search: String,
    onFilterChange: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectServer: (String) -> Unit,
    onOpenServerDetail: (String) -> Unit,
    onToggleGroup: (String) -> Unit,
    // Retained for call-site compatibility: the new ServerCard has no row
    // long-press anymore — favourite lives on the detail screen.
    onToggleFavorite: (String) -> Unit,
    latencyTestingIds: Set<String>,
    onTestLatency: (String) -> Unit,
    onTestGroupLatency: (List<String>) -> Unit,
    /** "连最快": pick the fastest tested node and connect through the
     * existing select+connect path (MallocGfwApp wires this to
     * connectOrSwitchServer). Default no-op keeps other call sites compiling. */
    onConnectFastest: (String) -> Unit = {},
    // Retained for call-site compatibility: node delete lives on the
    // detail screen now (the old row offered it via the card's delete
    // action, which the new ServerCard removes).
    onDeleteServer: (String) -> Unit,
    onDeleteSubscriptionGroup: (String) -> Unit,
    refreshingGroupIds: Set<String>,
    onRefreshSubscriptionGroup: (String) -> Unit,
    onCreateLocalNode: () -> Unit,
    autoSelect: com.mallocgfw.app.model.AutoSelectSettings,
    onOpenAutoSelect: () -> Unit,
    /** Subscriptions entry under the summary card (simplify/nav): Me is
     * gone, so subscription management is reached from here. Default
     * no-op keeps any other call site compiling. */
    onOpenSubscriptions: () -> Unit = {},
    downloadTestingIds: Set<String>,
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
    // P3 merge wiring: shared-transition scopes + key prefix ("servers"), null from any
    // other call site. See sharedElementOrSelf in MallocGfwApp.kt.
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    sharedKeyPrefix: String? = null,
) {
    // Dialog targets survive rotation: only the ids are saved, the
    // objects are resolved back from the current sections (scan 1.13).
    var pendingDeleteGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    val pendingDeleteGroup = sections.map { it.group }.firstOrNull { it.id == pendingDeleteGroupId }

    // ---- Status header: every number from real state (no fabricated counts) ----
    // sections arrive already filtered by the search text (groupedServers in
    // UiFormatting.kt) and by the legacy filter (normally "all"), so the
    // header describes the working set the list shows.
    val allNodes = remember(sections) { sections.flatMap { it.servers } }
    // Subscriptions on this page (simplify/nav): how many subscription
    // groups feed the list — the "订阅管理" row shows only when > 0.
    val subscriptionCount = remember(sections) { sections.count { it.group.type == ServerGroupType.Subscription } }
    val hiddenCount = remember(sections) { sections.sumOf { it.hiddenUnsupportedNodeCount } }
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
    var fastestN by rememberSaveable { mutableStateOf<Int?>(null) }
    var regionFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var sortKey by rememberSaveable { mutableStateOf("latency") }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var showSpeedTestDialog by rememberSaveable { mutableStateOf(false) }
    var speedTestDialogGroupId by rememberSaveable { mutableStateOf<String?>(null) }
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
    var fastestMenuOpen by rememberSaveable { mutableStateOf(false) }
    var regionMenuOpen by rememberSaveable { mutableStateOf(false) }
    var sortMenuOpen by rememberSaveable { mutableStateOf(false) }

    // Hiddify pin (research pattern 7): the just-tapped node keeps its
    // displayed index inside its section while latency results arrive and
    // re-sort around it. Cleared whenever the user explicitly changes the
    // sort or any filter (including the search text).
    var pinnedNodeId by rememberSaveable { mutableStateOf<String?>(null) }
    var pinnedIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(sortKey, fastestN, regionFilter, favoritesOnly, search) {
        pinnedNodeId = null
        pinnedIndex = null
    }

    val regionOptions = remember(allNodes) {
        allNodes.groupingBy { regionKeyOf(it) }.eachCount().toList().sortedBy { it.first }
    }
    // The fastest-N control promises the N fastest overall, so it is
    // applied globally before the rows are split back into sections.
    val filteredNodeIds = remember(allNodes, fastestN, regionFilter, favoritesOnly) {
        var list = allNodes
        if (favoritesOnly) list = list.filter { it.favorite }
        regionFilter?.let { region -> list = list.filter { regionKeyOf(it) == region } }
        fastestN?.let { n ->
            // Only nodes with a measured latency can rank: untested nodes
            // are not in the fastest N — switch back to 全部 to see them.
            list = list.filter { it.latencyMs > 0 }.sortedBy { it.latencyMs }.take(n)
        }
        list.map { it.id }.toSet()
    }
    // Visible rows per section, in display order. Sorting is per section:
    // "默认" keeps the subscription order the sections arrived in.
    val visibleBySection = remember(sections, filteredNodeIds, sortKey, pinnedNodeId, pinnedIndex) {
        sections.associate { section ->
            section.group.id to sortSectionNodes(
                nodes = section.servers.filter { it.id in filteredNodeIds },
                sortKey = sortKey,
                pinnedNodeId = pinnedNodeId,
                pinnedIndex = pinnedIndex,
            )
        }
    }
    val visibleTotal = remember(visibleBySection) { visibleBySection.values.sumOf { it.size } }
    // The default sort is latency, so a changed sort counts as filtering.
    val filtersActive = fastestN != null || regionFilter != null || favoritesOnly || sortKey != "latency"
    val clearAllFilters: () -> Unit = {
        fastestN = null
        regionFilter = null
        favoritesOnly = false
        // Back to the initial sort (latency), not the draft's "default":
        // the draft defaulted to subscription order, this page to latency.
        sortKey = "latency"
        pinnedNodeId = null
        pinnedIndex = null
        onSearchChange("")
    }
    val sortLabel = when (sortKey) {
        "name" -> uiText("按名称", "By name", "По имени")
        "latency" -> uiText("按延迟", "By latency", "По задержке")
        else -> uiText("默认", "Default", "По умолчанию")
    }

    // Which conditional items are shown (in this fixed order): the loading
    // gate replaces the empty state, never both (research pattern 8).
    val showLoading = serversLoading && sections.isEmpty()
    val showEmpty = !showLoading && allNodes.isEmpty() && search.isBlank() && filter == "all"
    // No-match covers the search case too: search is applied upstream, so
    // a search that matches nothing leaves allNodes empty — the draft's
    // literal condition (visible empty + allNodes non-empty) would show a
    // blank list there instead.
    val showNoMatch = !showLoading && !showEmpty && visibleTotal == 0 &&
        (search.isNotBlank() || filtersActive || filter != "all")
    val showUnsupported = unsupportedCount > 0
    val showCount = allNodes.isNotEmpty()
    // Sections whose rows survive the local filters. A group that is
    // genuinely empty still shows (so it can be refreshed, deleted or
    // added to); a group emptied only by the filters hides, so the list
    // never shows a row of empty headers under an active filter.
    val displayedSections = remember(sections, visibleBySection, filtersActive, search) {
        sections.filter { section ->
            val visible = visibleBySection[section.group.id].orEmpty()
            visible.isNotEmpty() || (!filtersActive && search.isBlank())
        }
    }
    // Nodes the speed-test dialog runs on: the scoped group's visible
    // rows when opened from a section header menu, else all visible rows.
    val speedTestNodes = remember(visibleBySection, speedTestDialogGroupId) {
        val groupId = speedTestDialogGroupId
        if (groupId != null) visibleBySection[groupId].orEmpty() else visibleBySection.values.flatten()
    }
    // P4-W1: per-group stagger gate (see GroupSectionRows). The flag must
    // live here, not in the rows composable: the rows item leaves
    // composition when its section scrolls out of the viewport, so a
    // remember inside it would reset and the stagger would replay on
    // return. Plain remember (not saveable): after process death the
    // stagger plays once more on first expansion, which is harmless.
    val staggerPlayedGroups = remember { mutableStateMapOf<String, Boolean>() }

    val listScope = rememberCoroutineScope()
    fun locateGroup(groupId: String) {
        val sectionIndex = displayedSections.indexOfFirst { it.group.id == groupId }
        if (sectionIndex < 0) return
        if (!isGroupExpanded(groupId)) onToggleGroup(groupId)
        // The rows item always exists (collapsed = zero height), so the
        // header index below is stable across expand/collapse — no need to
        // wait for the expand recomposition before scrolling.
        listScope.launch {
            listState.scrollToItem(
                serversSectionHeaderIndex(
                    sectionIndex = sectionIndex,
                    showLoading = showLoading,
                    showEmpty = showEmpty,
                    showUnsupported = showUnsupported,
                    showCount = showCount,
                    showNoMatch = showNoMatch,
                    showSubscriptions = subscriptionCount > 0,
                    showSearchControls = !showEmpty,
                ),
            )
        }
    }
    // Records the tapped row's displayed index for the pin (research
    // pattern 7). Set before the select/detail action runs.
    fun pinRow(visible: List<ServerNode>, id: String) {
        pinnedNodeId = id
        pinnedIndex = visible.indexOfFirst { it.id == id }.takeIf { it >= 0 }
    }

    // The list itself is dense (4.dp between rows); the header, the
    // auto-select row and the controls each carry a 20.dp bottom pad so
    // the gap between those groups is the 24.dp section gap
    // (better-layout: "Group with space, not lines" — 2x the 12.dp
    // gaps inside a group; here 20.dp pad + 4.dp arrangement = 24.dp).
    // Each section's rows item carries the same 20.dp bottom pad, so the
    // gap between sections is 24.dp too.
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = listState,
        contentPadding = mainScreenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.XSmall),
    ) {
        item(key = "servers-status") {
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
                onOpenSpeedTest = {
                    speedTestDialogGroupId = null
                    showSpeedTestDialog = true
                },
                speedTestEnabled = allNodes.isNotEmpty(),
                onOpenBulkResults = { showBulkResults = true },
                bulkResultsEnabled = testedCount > 0,
                modifier = Modifier.padding(bottom = Spacing.XXLarge),
            )
        }
        // Subscriptions live here now that Me is gone (simplify/nav,
        // research §7.2): one row under the summary card, shown only
        // when there is at least one subscription to manage (§7.8 — an
        // entry with nothing to show stays hidden). With zero
        // subscriptions the empty state below carries the add path
        // (top "+" import / 新建节点); a subscription import lands on
        // the Subscriptions screen, so the row appears after the first
        // subscription exists.
        if (subscriptionCount > 0) {
            item(key = "servers-subscriptions") {
                ListRow(
                    title = uiText("订阅管理", "Subscriptions", "Подписки"),
                    value = uiText("$subscriptionCount 个订阅", "$subscriptionCount subscriptions", "Подписок: $subscriptionCount"),
                    icon = Icons.Rounded.Inventory2,
                    onClick = onOpenSubscriptions,
                    modifier = Modifier.padding(bottom = Spacing.XXLarge),
                )
            }
        }
        // Auto-select is one setting row, not a card competing with the
        // list: a bare ListRow (its title already sits on the shared
        // 32.dp text axis — 16.dp list padding + 16.dp row padding —
        // the same axis as the card text above it).
        item(key = "servers-auto-select") {
            ListRow(
                title = uiText("自动选择节点", "Auto-select node", "Автовыбор узла"),
                value = if (autoSelect.enabled) uiText("已启用", "On", "Вкл.") else uiText("关闭", "Off", "Выкл."),
                valueColor = if (autoSelect.enabled) Success else TextSecondary,
                icon = Icons.Rounded.AutoAwesome,
                onClick = onOpenAutoSelect,
                modifier = Modifier.padding(bottom = Spacing.XXLarge),
            )
        }
        // Search + the three one-tap controls are one control group:
        // 8.dp between the controls inside it, 24.dp to the list below.
        // No source dropdown: the FlClash sections replace it. No
        // five-chip FilterRow either (it stays in CommonComponents.kt,
        // unused by this screen now).
        // Conditional visibility (research §7.8): with no nodes at all
        // the page shows the empty state below, not a search field +
        // filter controls for an empty list. The controls return as soon
        // as there is anything to search or filter (showEmpty requires
        // the search blank, so hiding the field loses no typed query).
        if (!showEmpty) {
        item(key = "servers-search-controls") {
            Column(
                verticalArrangement = Arrangement.spacedBy(Spacing.ItemGap),
                modifier = Modifier.padding(bottom = Spacing.XXLarge),
            ) {
                SearchField(search = search, placeholder = "搜索节点", onValueChange = onSearchChange)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
                ) {
                    Box {
                        NodesDropdownControl(
                            label = fastestN?.let { uiText("最快 $it 个", "Fastest $it", "Быстрые: $it") } ?: uiText("最快", "Fastest", "Мин. задержка"),
                            active = fastestN != null,
                            onClick = { fastestMenuOpen = true },
                        )
                        DropdownMenu(expanded = fastestMenuOpen, onDismissRequest = { fastestMenuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(uiText("全部", "All", "Все")) },
                                leadingIcon = if (fastestN == null) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, tint = Primary) }
                                } else {
                                    null
                                },
                                onClick = { fastestN = null; fastestMenuOpen = false },
                            )
                            listOf(10, 20, 50).forEach { n ->
                                DropdownMenuItem(
                                    text = { Text(uiText("最快 $n 个", "Fastest $n", "Быстрые: $n")) },
                                    leadingIcon = if (fastestN == n) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, tint = Primary) }
                                    } else {
                                        null
                                    },
                                    onClick = { fastestN = n; fastestMenuOpen = false },
                                )
                            }
                        }
                    }
                    Box {
                        NodesDropdownControl(
                            label = regionFilter ?: uiText("地区", "Region", "Регион"),
                            active = regionFilter != null,
                            onClick = { regionMenuOpen = true },
                        )
                        DropdownMenu(expanded = regionMenuOpen, onDismissRequest = { regionMenuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(uiText("全部地区", "All regions", "Все регионы")) },
                                leadingIcon = if (regionFilter == null) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, tint = Primary) }
                                } else {
                                    null
                                },
                                onClick = { regionFilter = null; regionMenuOpen = false },
                            )
                            regionOptions.forEach { (region, count) ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "$region ($count)",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    leadingIcon = if (regionFilter == region) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, tint = Primary) }
                                    } else {
                                        null
                                    },
                                    onClick = { regionFilter = region; regionMenuOpen = false },
                                )
                            }
                        }
                    }
                    Box {
                        NodesDropdownControl(
                            label = "${uiText("排序", "Sort", "Сортировка")}：$sortLabel",
                            active = sortKey != "latency",
                            onClick = { sortMenuOpen = true },
                        )
                        DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                            listOf(
                                "default" to uiText("默认", "Default", "По умолчанию"),
                                "name" to uiText("按名称", "By name", "По имени"),
                                "latency" to uiText("按延迟", "By latency", "По задержке"),
                            ).forEach { (key, label) ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = label,
                                            color = if (sortKey == key) Primary else TextPrimary,
                                            fontWeight = if (sortKey == key) FontWeight.Bold else FontWeight.Medium,
                                        )
                                    },
                                    leadingIcon = if (sortKey == key) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, tint = Primary) }
                                    } else {
                                        null
                                    },
                                    onClick = { sortKey = key; sortMenuOpen = false },
                                )
                            }
                        }
                    }
                    ChoiceChip(
                        text = uiText("收藏", "Favourites", "Избранное"),
                        selected = favoritesOnly,
                        onClick = { favoritesOnly = !favoritesOnly },
                    )
                }
            }
        }
        }
        if (showLoading) {
            item(key = "servers-loading") {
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
            }
        }
        if (showEmpty) {
            item(key = "servers-empty") {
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
                                    "导入订阅或手动添加节点后，这里会列出全部线路。",
                                    "Import a subscription or add a node manually and it will show up here.",
                                    "Импортируйте подписку или добавьте узел вручную — он появится здесь.",
                                ),
                                color = TextSecondary,
                                fontSize = TypeScale.Meta,
                                lineHeight = TypeScale.MetaLine,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = TouchTarget.Min)
                            .clip(Radius.MediumShape)
                            .background(Primary)
                            .clickable(onClick = onCreateLocalNode)
                            .padding(vertical = Spacing.Medium),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = AccentContentColor,
                                modifier = Modifier.size(IconSize.Small),
                            )
                            Text(
                                text = uiText("新建节点", "Add a node", "Добавить узел"),
                                color = AccentContentColor,
                                fontSize = TypeScale.Body,
                                lineHeight = TypeScale.BodyLine,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
        if (showUnsupported) {
            item(key = "servers-unsupported") {
                // Said out loud: these nodes exist, are kept, and can't run here.
                SurfaceCard(
                    modifier = Modifier.padding(bottom = Spacing.XXLarge),
                ) {
                    Text(
                        text = uiText(
                            "$unsupportedCount 个节点因协议不受支持已隐藏（多为旧版本保存的 SSR / TUIC 等）。节点数据保留，未删除。",
                            "$unsupportedCount node(s) are hidden because their protocol isn't supported (usually SSR / TUIC saved by an older build). Their data is kept, not deleted.",
                            "$unsupportedCount узлов скрыто: протокол не поддерживается (обычно SSR / TUIC из старой версии). Данные сохранены.",
                        ),
                        color = TextSecondary,
                        fontSize = TypeScale.Meta,
                        lineHeight = TypeScale.MetaLine,
                    )
                }
            }
        }
        if (showCount) {
            item(key = "servers-count") {
                Text(
                    text = buildString {
                        append(uiText("共 $visibleTotal 个节点", "$visibleTotal nodes", "Узлов: $visibleTotal"))
                        if (filtersActive) append(" · ${uiText("已筛选", "Filtered", "С фильтром")}")
                    },
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                    style = TabularNumbers,
                    modifier = Modifier.padding(
                        start = Spacing.TightGap,
                        bottom = Spacing.Medium,
                    ),
                )
            }
        }
        if (showNoMatch) {
            item(key = "servers-empty-filter") {
                SurfaceCard(
                    contentArrangement = Arrangement.spacedBy(Spacing.Large),
                ) {
                    Text(
                        text = uiText("没有匹配的节点", "No matching nodes", "Подходящих узлов нет"),
                        color = TextPrimary,
                        fontSize = TypeScale.CardTitle,
                        lineHeight = TypeScale.CardTitleLine,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = uiText(
                            "换个关键词，或清除筛选再试。",
                            "Try a different keyword, or clear the filters.",
                            "Попробуйте другой запрос или сбросьте фильтры.",
                        ),
                        color = TextSecondary,
                        fontSize = TypeScale.Meta,
                        lineHeight = TypeScale.MetaLine,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = TouchTarget.Min)
                            .clip(Radius.MediumShape)
                            .background(SurfaceLow)
                            .clickable(onClick = clearAllFilters)
                            .padding(vertical = Spacing.Medium),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = uiText("清除筛选", "Clear filters", "Сбросить фильтры"),
                            color = Primary,
                            fontSize = TypeScale.Body,
                            lineHeight = TypeScale.BodyLine,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
        // FlClash collapsible sections (research pattern 3): one
        // stickyHeader + one rows item per section, groups flat (no
        // nesting). The header gets no animateItem; the rows item glides
        // with the P3 placement spring.
        displayedSections.forEach { section ->
            val visible = visibleBySection[section.group.id].orEmpty()
            val expanded = isGroupExpanded(section.group.id)
            stickyHeader(key = "servers-group-header-${section.group.id}") {
                GroupSectionHeader(
                    section = section,
                    expanded = expanded,
                    selectedServerId = selectedServerId,
                    latencyTestingIds = latencyTestingIds,
                    refreshing = refreshingGroupIds.contains(section.group.id),
                    downloadProgress = downloadProgress.takeIf { downloadGroupId == section.group.id },
                    onToggleGroup = { onToggleGroup(section.group.id) },
                    onLocateGroup = { locateGroup(section.group.id) },
                    onTestGroupLatency = { onTestGroupLatency(section.servers.map { it.id }) },
                    onOpenSpeedTest = {
                        speedTestDialogGroupId = section.group.id
                        showSpeedTestDialog = true
                    },
                    onStopGroupDownload = onStopGroupDownload,
                    onRefreshGroup = { onRefreshSubscriptionGroup(section.group.id) },
                    onDeleteGroup = { pendingDeleteGroupId = it.id },
                    onCreateLocalNode = onCreateLocalNode,
                )
            }
            item(key = "servers-group-rows-${section.group.id}") {
                GroupSectionRows(
                    section = section,
                    servers = visible,
                    expanded = expanded,
                    selectedServerId = selectedServerId,
                    latencyTestingIds = latencyTestingIds,
                    onSelectServer = { id ->
                        pinRow(visible, id)
                        onSelectServer(id)
                    },
                    onOpenServerDetail = { id ->
                        pinRow(visible, id)
                        onOpenServerDetail(id)
                    },
                    onTestLatency = onTestLatency,
                    downloadTestingIds = downloadTestingIds,
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                    sharedKeyPrefix = sharedKeyPrefix,
                    // P4-W1: stagger plays on the first expansion only;
                    // viewport re-entry must not replay it (P3 known issue).
                    playStagger = staggerPlayedGroups[section.group.id] != true,
                    onStaggerPlayed = { staggerPlayedGroups[section.group.id] = true },
                    modifier = Modifier
                        .animateItem(
                            placementSpec = motionSpring(),
                            fadeInSpec = motionSpec(MotionDuration.Card),
                            fadeOutSpec = motionSpec(
                                MotionDuration.Card * MotionDuration.ExitRatioNumerator / MotionDuration.ExitRatioDenominator,
                                MotionEasing.Exit,
                            ),
                        )
                        .padding(bottom = Spacing.XXLarge),
                )
            }
        }
    }

    if (showSpeedTestDialog) {
        NodesSpeedTestDialog(
            nodes = speedTestNodes,
            sizeMb = speedTestSizeMb,
            onSizeChange = onSpeedTestSizeChange,
            onClearResults = onClearTestResults,
            // Start dismisses the dialog (the ChoiceDialogFrame pattern:
            // every other caller dismisses in onSave; this one never did,
            // so after "开始测试" the dialog played its exit animation and
            // then stayed mounted invisible, with back/outside-tap
            // swallowed by the frame's exit guard) and arms the results
            // panel's auto-open for when this bulk test finishes.
            onTestLatency = { ids ->
                bulkTestPending = true
                showSpeedTestDialog = false
                speedTestDialogGroupId = null
                onTestGroupLatency(ids)
            },
            onTestDownload = { groupId, ids ->
                bulkTestPending = true
                showSpeedTestDialog = false
                speedTestDialogGroupId = null
                onTestGroupDownload(groupId, ids)
            },
            // Also clears the group scope, so the next open from the
            // status header tests all visible nodes again.
            onDismiss = {
                showSpeedTestDialog = false
                speedTestDialogGroupId = null
            },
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

    pendingDeleteGroup?.let { group ->
        ConfirmDeleteDialog(
            title = "删除订阅组",
            message = uiText(
                "确认删除订阅组“${group.name}”？组内所有节点都会一起删除。",
                "Delete subscription group \"${group.name}\" and all nodes in it?", "Удалить группу подписки «${group.name}» и все её узлы?",
            ),
            confirmText = "删除",
            onConfirm = {
                onDeleteSubscriptionGroup(group.id)
                pendingDeleteGroupId = null
            },
            onDismiss = { pendingDeleteGroupId = null },
        )
    }
}

/**
 * Sorts one section's visible rows. "default" keeps the subscription order
 * the sections arrived in; "name" is alphabetical; "latency" puts
 * untested nodes (latencyMs <= 0) last. A pinned node (just tapped) is
 * moved back to its recorded display index, so latency results re-sort
 * around it instead of flinging it away (Hiddify pin, research pattern 7).
 */
private fun sortSectionNodes(
    nodes: List<ServerNode>,
    sortKey: String,
    pinnedNodeId: String?,
    pinnedIndex: Int?,
): List<ServerNode> {
    var list = when (sortKey) {
        "name" -> nodes.sortedBy { it.name.lowercase() }
        "latency" -> nodes.sortedWith(compareBy({ it.latencyMs <= 0 }, { it.latencyMs }))
        else -> nodes
    }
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
 * Lazy-list index of a section's sticky header, as a pure function of
 * which conditional items are shown — locate() scrolls to exactly this.
 *
 * Item order: 0 status header, 1 subscriptions row (only when there is
 * at least one subscription), 2 auto-select row, 3 search + controls
 * (hidden when the empty state shows), then one slot each for loading /
 * empty / unsupported / count / no-match (only when shown), then 2 items
 * per displayed section: header + rows. So header(sectionIndex) =
 * 2 + (subscriptions row) + (search + controls) + (conditional items
 * shown) + sectionIndex * 2.
 */
private fun serversSectionHeaderIndex(
    sectionIndex: Int,
    showLoading: Boolean,
    showEmpty: Boolean,
    showUnsupported: Boolean,
    showCount: Boolean,
    showNoMatch: Boolean,
    showSubscriptions: Boolean,
    showSearchControls: Boolean,
): Int {
    var index = 2
    if (showSubscriptions) index++
    if (showSearchControls) index++
    if (showLoading) index++
    if (showEmpty) index++
    if (showUnsupported) index++
    if (showCount) index++
    if (showNoMatch) index++
    return index + sectionIndex * 2
}

/**
 * Status summary at the top of the nodes page (Hiddify model): tested /
 * total with a progress bar, available / unavailable / untested counts,
 * fastest latency, live test progress, and the speed-test entry.
 * Every number comes from the caller's state — nothing is fabricated.
 * Deliberately no mode chip: Hiddify's KeepTop card carries a run-mode
 * chip ("最快 N 个" / "全部" / "手动选的"), but Hopoint has no keep-top
 * run mode — the fastest-N choice lives in the toolbar dropdown below,
 * so a chip here would imply a second, competing setting.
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
    onOpenSpeedTest: () -> Unit,
    speedTestEnabled: Boolean,
    /** Manual entry to the bulk-test results panel; hidden while nothing is tested yet. */
    onOpenBulkResults: () -> Unit = {},
    bulkResultsEnabled: Boolean = false,
    modifier: Modifier = Modifier,
) {
    SurfaceCard(
        contentArrangement = Arrangement.spacedBy(Spacing.Medium),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.ContentPadding),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Spacing.TightGap),
            ) {
                Text(
                    text = uiText("已测 $testedCount / 共 $totalCount", "Tested $testedCount / $totalCount", "Проверено: $testedCount из $totalCount"),
                    color = TextPrimary,
                    fontSize = TypeScale.SectionTitle,
                    lineHeight = TypeScale.SectionTitleLine,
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
            // The speed-test entry: one tap, always at the top — Hiddify's
            // floating test button, docked in the header instead of buried
            // in a per-group menu.
            Box(
                modifier = Modifier
                    .heightIn(min = TouchTarget.Min)
                    .clip(Radius.MediumShape)
                    .background(if (speedTestEnabled) Primary else SurfaceLow)
                    .clickable(enabled = speedTestEnabled, onClick = onOpenSpeedTest)
                    .padding(horizontal = Spacing.XLarge, vertical = Spacing.Medium),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = null,
                        tint = if (speedTestEnabled) AccentContentColor else TextSecondary,
                        modifier = Modifier.size(IconSize.Small),
                    )
                    Text(
                        text = uiText("测速", "Test", "Проверить"),
                        color = if (speedTestEnabled) AccentContentColor else TextSecondary,
                        fontSize = TypeScale.Body,
                        lineHeight = TypeScale.BodyLine,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
        LinearProgressIndicator(
            progress = { if (totalCount > 0) testedCount.toFloat() / totalCount else 0f },
            modifier = Modifier.fillMaxWidth(),
            color = Primary,
            trackColor = SurfaceLow,
        )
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
                    .heightIn(min = TouchTarget.Min)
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

/** One dropdown control in the nodes toolbar: current value + caret, 48.dp tall. */
@Composable
private fun NodesDropdownControl(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .heightIn(min = TouchTarget.Min)
            .clip(Radius.MediumShape)
            .background(if (active) Primary.copy(alpha = if (IsLightTheme) 0.10f else 0.20f) else SurfaceTone)
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.Large, vertical = Spacing.Medium),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.TightGap),
        ) {
            Text(
                text = label,
                color = if (active) Primary else TextPrimary,
                fontSize = TypeScale.Body,
                lineHeight = TypeScale.BodyLine,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 160.dp),
            )
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = if (active) Primary else TextSecondary,
                modifier = Modifier.size(IconSize.Small),
            )
        }
    }
}

/** Region bucket for the filter: the stored import-time region, or "未标注". */
private fun regionKeyOf(node: ServerNode): String {
    val region = node.region.trim()
    return if (region.isBlank() || region == "未知" || region == "未标注") "未标注" else region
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
                    StatusPill(
                        text = server?.let { "${it.latencyMs} ms" } ?: "--",
                        color = Secondary,
                        background = Secondary.copy(alpha = 0.14f),
                    )
                }
                if (server != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
