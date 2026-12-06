package com.mallocgfw.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.alpha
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
import com.mallocgfw.app.ui.theme.LatencyFast
import com.mallocgfw.app.ui.theme.LatencyMid
import com.mallocgfw.app.ui.theme.LatencySlow
import com.mallocgfw.app.ui.theme.Surface as SurfaceTone
import com.mallocgfw.app.ui.theme.TextPrimary
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mallocgfw.app.model.AutoSelectEngine
import com.mallocgfw.app.model.measurementAgeMs
import com.mallocgfw.app.model.ConnectionStatus
import com.mallocgfw.app.model.ProxyMode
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
import com.mallocgfw.app.ui.theme.TextSecondary
import com.mallocgfw.app.xray.AutoSelectRunner
import com.mallocgfw.app.xray.LatencyRunController
import com.mallocgfw.app.xray.LatencyRunPhase
import com.mallocgfw.app.xray.NodeLatencyTester
import com.mallocgfw.app.xray.VpnRuntimeSnapshot
import com.mallocgfw.app.xray.CoreFailure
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
    coreVersion: String?,
    latencyTesting: Boolean,
    /** S3: the current node's probe has run 1 s without answering yet. */
    latencyProvisional: Boolean = false,
    onToggleConnection: () -> Unit,
    onRetestLatency: () -> Unit,
    // F5: "use the fastest" goes through the same select + connect path
    // as tapping a row on the nodes page. Null until wired at the call
    // site.
    onSwitchToFastest: ((String) -> Unit)? = null,
    onOpenStats: () -> Unit = {},
    // W3 simplify/home: the mode change goes through MallocGfwApp's
    // updateProxyMode (reconnects a running VPN); a plain state write
    // would leave the running tunnel on the old mode.
    onSelectProxyMode: (ProxyMode) -> Unit = {},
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
    // (config.dart:199-211) — minus the subscription and proxy-groups
    // cards, removed 2026-12-04 as redundant with the 配置/节点 tabs
    // (same pages, same info, one tap away): current outbound (with the
    // start button), network speed, outbound mode. The VPN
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
    val servers: List<ServerNode> by AppStateView { it.servers }
    // The quick-settings sheet's two switches write plain settings, the
    // same copy the Settings screen writes (MallocGfwApp onAutoReconnect /
    // onAutoConnect); the mode change instead goes through
    // onSelectProxyMode → updateProxyMode (see the parameter above).
    var appSettings by AppStateField({ it.settings }) { s, v -> s.copy(settings = v) }
    var showQuickSettings by rememberSaveable { mutableStateOf(false) }
    var showSmartRouting by rememberSaveable { mutableStateOf(false) }
    // A4: fastest by the same aperture pickBeforeConnect uses (fresh,
    // stable, in the pool, runnable, unhidden) — not the raw lowest
    // latencyMs, which could be days old or belong to a node the pool
    // would never pick. Recomputed when the nodes or the auto-select
    // settings change; a result that ages past the window drops out on
    // the next recomposition. A9: the membership test is the one
    // evaluate() uses; it reads whether the VPN is running, so
    // connectionStatus is a remember key.
    val context = LocalContext.current
    val fastestServer = remember(servers, appSettings.autoSelect, connectionStatus) {
        AutoSelectEngine.fastestFresh(servers, appSettings.autoSelect, AutoSelectRunner.usable(context))
    }
    // TOP-1: the Smart Routing sheet reads the live rule sources so its
    // switches and preview always show the real state (also if the user
    // changed the same sources in the Rules page).
    val ruleSources: List<RuleSourceItem> by AppStateView { it.ruleSources }
    // §7 item 8 (conditional visibility): a lone empty Local group is not
    // content — first run ships it with zero servers and zero
    // subscriptions (FakeRepository), so "nothing yet" means no servers
    // AND no subscriptions, and the home shows the empty state: the hero
    // alone (its disconnected line is the prompt; importing lives on the
    // nodes / import tabs, one tap away).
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
        // subscriptions) the home is just the hero — not an empty
        // dashboard.
        item(key = "home-current-outbound") {
            // Dedup (user, 2026-12-05, after seeing it on a real phone):
            // the standalone current-node card repeated what the hero's
            // right column already says (status / node name · protocol /
            // latency), so the card is gone entirely. The hero now also
            // carries the node's flag (NodeAvatar, the same component the
            // node cards use), which makes its node row the complete one
            // place for current-node info on Home; the full detail still
            // lives on the node detail page, one tap away from the nodes
            // tab. What survives from the old card is only the §5.1.4
            // fastest-switch offer — an action, not node info — as its
            // own card, mounted only while its conditions hold (below).
            Column(
                modifier = Modifier.animateItem(placementSpec = motionSpring()),
                verticalArrangement = Arrangement.spacedBy(Spacing.Medium),
            ) {
                ConnectHero(
                    connectionStatus = connectionStatus,
                    proxyMode = proxyMode,
                    // A-F8: the VPN runtime message (e.g. a connect
                    // failure's user-facing reason, written by the service
                    // into VpnRuntimeStore) is home page state — rendered
                    // in the status area below, never a Snackbar.
                    // Failure-text fix (1.0.3 real-device feedback): the
                    // snapshot message is never rendered verbatim — it
                    // goes through CoreFailure.displayMessage with the
                    // snapshot's failureCategory, so a raw core string
                    // (e.g. the REALITY rejection in English) can only
                    // ever appear as its Chinese mapped summary.
                    statusMessage = CoreFailure.displayMessage(vpnSnapshot.failureCategory, vpnSnapshot.message),
                    connectedAtMs = vpnSnapshot.connectedAtMs,
                    currentServer = currentServer,
                    latencyTesting = latencyTesting,
                    latencyProvisional = latencyProvisional,
                    onToggleConnection = onToggleConnection,
                )
                // §5.1.4 (Hiddify's canSwitchToFastest): automatic
                // selection is off, the node in use failed, and a faster
                // node is known — offer one tap to switch to it, on the
                // existing path (onSwitchToFastest →
                // connectOrSwitchServer). The row only mounts when all
                // of it holds, so it takes no space on a normal day. A4:
                // both sides must be fresh — fastestServer is already
                // filtered to fresh results, and the failure here must be
                // inside the same window, so a days-old failure can't
                // raise the offer.
                val heroServer = currentServer
                if (!appSettings.autoSelect.enabled && onSwitchToFastest != null && fastestServer != null &&
                    heroServer != null && fastestServer.id != heroServer.id && fastestServer.latencyMs > 0 &&
                    (heroServer.latencyMs <= 0 || heroServer.latencyError != null) && heroServer.latencyTestedAtMs > 0L &&
                    AutoSelectEngine.isFreshAge(
                        measurementAgeMs(heroServer.latencyTestedAtMs, System.currentTimeMillis()),
                        AutoSelectEngine.freshMs(appSettings.autoSelect),
                    )
                ) {
                    GroupedCard {
                        ListRow(
                            title = uiText("用最快的", "Switch to fastest", "Перейти на самый быстрый"),
                            subtitle = fastestServer.name,
                            icon = Icons.Rounded.Bolt,
                            onClick = { onSwitchToFastest(fastestServer.id) },
                        )
                    }
                }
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
            // Feedback round 3 (user, 2026-12-05): the outbound-mode card
            // left Home — the mode's canonical home is Settings ->
            // Advanced -> Routing & rules, which already hosts the same
            // picker (ProxyModeDialog, same persisted value). The Home
            // quick-settings sheet keeps its picker as a shortcut.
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
            autoConnectOnLaunch = appSettings.autoConnectOnLaunch,
            onSelectProxyMode = onSelectProxyMode,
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
    statusMessage: String? = null,
    connectedAtMs: Long?,
    currentServer: ServerNode?,
    latencyTesting: Boolean,
    latencyProvisional: Boolean = false,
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
    // Phase 2 (DESIGN.md §3.4; layout audit L2): the hero is a horizontal
    // band now, not a centred poster. The old stack (136.dp circle +
    // 30.sp title + subtitle, 220.dp) pushed the node card and the speed
    // card below the fold; the band is ~104.dp tall: the power button at
    // 96.dp on the left, and on the right the status line (status,
    // duration and mode merged into one line) over the current node's
    // name / protocol / latency, so the first screen's golden zone
    // carries the node itself, not just the button. Since the dedup
    // (2026-12-05) removed the standalone current-node card below, this
    // row is the complete current-node summary: it also leads with the
    // node's flag via NodeAvatar — the same component (and the same
    // NodeFlags lookup) the node cards use, so Home and the nodes page
    // always show the same flag for the same node. The
    // button still scales with the available width (30%, capped), so a
    // 320.dp phone gets an ~86.dp button instead of a crowded one; all
    // inner geometry stays a fraction of heroSize.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.Medium, bottom = Spacing.TightGap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.XLarge),
    ) {
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
        ) {
            val heroSize = minOf(maxWidth * 0.30f, 96.dp)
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
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.TightGap),
        ) {
            ConnectionStatusLine(
                connectionStatus = connectionStatus,
                proxyMode = proxyMode,
                connectedAtMs = connectedAtMs,
            )
            // A-F8: a failure reason left in the runtime snapshot by the
            // VPN service shows here, as page state in the status area
            // (polite live region, so TalkBack announces the change the
            // way it used to announce the status) — this is the channel
            // that replaces the root Snackbar for snapshot messages.
            // Only the disconnected state carries a failure worth
            // pinning; progress messages for other states are already
            // covered by the status line itself.
            if (connectionStatus == ConnectionStatus.Disconnected && !statusMessage.isNullOrBlank()) {
                Text(
                    text = uiText(statusMessage),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (currentServer != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.ItemGap),
                ) {
                    // The same avatar the node cards render (NodeFlags
                    // lookup inside), at a size that sits on the meta
                    // line: the flag glyph lands at 12.sp next to the
                    // 13.sp name text.
                    NodeAvatar(server = currentServer, size = 20.dp)
                    Text(
                        // Same name treatment as the node cards:
                        // a leading flag belongs to the avatar, not the text.
                        text = listOfNotNull(
                            leadingFlagEmoji(currentServer.name)
                                ?.let { currentServer.name.removePrefix(it).trimStart().ifBlank { null } }
                                ?: currentServer.name,
                            currentServer.protocol.takeIf { it.isNotBlank() }?.let(::protocolDisplayName),
                        ).joinToString(" · "),
                        color = TextSecondary,
                        fontSize = TypeScale.Meta,
                        lineHeight = TypeScale.MetaLine,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    // Single-source latency (2026-12-06): the hero now
                    // classifies through the SAME latencyDisplayState the
                    // node cards use — Home previously had no stale
                    // concept and always rendered its number fresh-bright
                    // while the card for the same node showed it faded.
                    when (com.mallocgfw.app.model.latencyDisplayState(
                        latencyMs = currentServer.latencyMs,
                        latencyError = currentServer.latencyError,
                        latencyTestedAtMs = currentServer.latencyTestedAtMs,
                        testing = latencyTesting,
                        nowMs = System.currentTimeMillis(),
                    )) {
                        com.mallocgfw.app.model.LatencyDisplayState.Testing -> LatencyText(
                            latencyMs = currentServer.latencyMs,
                            testing = true,
                            provisional = latencyProvisional,
                        )
                        com.mallocgfw.app.model.LatencyDisplayState.Fresh -> LatencyText(latencyMs = currentServer.latencyMs)
                        com.mallocgfw.app.model.LatencyDisplayState.Stale -> Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.TightGap),
                        ) {
                            // Same stale presentation as the cards: the
                            // last value faded + a clock beside it.
                            Box(modifier = Modifier.alpha(0.55f)) {
                                LatencyText(latencyMs = currentServer.latencyMs)
                            }
                            Icon(
                                Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = TextSecondary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        com.mallocgfw.app.model.LatencyDisplayState.Failed -> Text(
                            text = latencyFailureShortLabel(currentServer.latencyError),
                            color = Error,
                            fontSize = TypeScale.Meta,
                            lineHeight = TypeScale.MetaLine,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        // Never measured: the hero's historical "--".
                        com.mallocgfw.app.model.LatencyDisplayState.Untested -> LatencyText(latencyMs = 0)
                    }
                }
            } else {
                Text(
                    text = uiText("轻触按钮开始连接", "Tap to connect"),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                )
            }
        }
    }
}

/** The hero's status line. Owns the connected-duration ticker so the 1s
 * tick recomposes only this Text, not the whole HomeScreen (scan 1.1).
 * Status, duration and mode share one line (DESIGN.md §3.4: 状态与时长
 * 合并一行) instead of the old 30.sp title over a separate subtitle. */
@Composable
private fun ConnectionStatusLine(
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
    Text(
        text = when (connectionStatus) {
            ConnectionStatus.Connected ->
                "${uiText("已连接", "Connected", "Подключено")} · ${formatDuration(liveDurationMs)} · ${uiText(proxyModeText(proxyMode))}"
            ConnectionStatus.Connecting -> uiText("正在连接…", "Connecting…", "Подключение…")
            ConnectionStatus.Disconnecting -> uiText("正在断开…", "Disconnecting…", "Отключение…")
            ConnectionStatus.Disconnected -> uiText("未连接", "Not connected", "Не подключено")
        },
        color = TextPrimary,
        fontSize = TypeScale.CardTitle,
        lineHeight = TypeScale.CardTitleLine,
        fontWeight = FontWeight.Bold,
        style = TabularNumbers,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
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
    // Feedback round 3 (user, 2026-12-05): download and upload are two
    // separate cards side by side — equal width, equal height, and the
    // same three segments (label row, rate, sample subtitle) at the same
    // offsets in both — instead of two columns inside one card. The
    // latency-retest control keeps its slot at the end of the download
    // card's label row; the upload card reserves the identical slot
    // empty, so the segments line up card-to-card.
    Row(
        modifier = Modifier
            .sharedElementOrSelf(
                key = sharedKeyPrefix?.let { "stats-$it" },
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = animatedVisibilityScope,
            )
            .height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(Spacing.Large),
    ) {
        SurfaceCard(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                // TalkBack action label (was just the numbers + "double
                // tap to activate" with no stated destination).
                .clickable(
                    onClickLabel = uiText("查看统计", "View statistics", "Статистика"),
                    onClick = onOpenStats,
                ),
        ) {
            StatCell(
                icon = Icons.Rounded.ArrowDownward,
                label = "下载",
                value = downloadRateOverride ?: formatRate(animatedDownloadRate.toLong()),
                subtitle = downloadSubtitle,
                modifier = Modifier.fillMaxWidth(),
                trailing = {
                    // P3-A: the retest control is a real spinner only
                    // while a latency test is actually in flight
                    // (latencyTesting); the moment it clears, the
                    // refresh icon is back.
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
                            // TalkBack name (was unnamed): retests the
                            // current node's latency; the spinner
                            // replaces it while running.
                            contentDescription = uiText("重新测速", "Retest latency", "Проверить снова"),
                            onClick = onRefresh,
                        )
                    }
                },
            )
        }
        SurfaceCard(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clickable(
                    onClickLabel = uiText("查看统计", "View statistics", "Статистика"),
                    onClick = onOpenStats,
                ),
        ) {
            StatCell(
                icon = Icons.Rounded.ArrowUpward,
                label = "上传",
                value = uploadRateOverride ?: formatRate(animatedUploadRate.toLong()),
                subtitle = uploadSubtitle,
                modifier = Modifier.fillMaxWidth(),
                // Mirror of the download card's retest slot: same size,
                // left empty so both cards keep identical geometry.
                trailing = { Spacer(Modifier.size(TouchTarget.Min)) },
            )
        }
    }
}

/** Rows shown in the home live-connections card: the busiest first, so a phone with hundreds of open sockets still renders a short list. */
private const val MAX_HOME_LIVE_CONNECTIONS = 20

/** B5: a tap with no test behind it holds its card still for this long, then the pin releases. */

/**
 * a2: live connections on Home (FlClash `ConnectionsTableCard`, connections
 * tab: source, target, protocol, rule, exit, up/down, duration — here as
 * compact rows, capped at [MAX_HOME_LIVE_CONNECTIONS] by traffic).
 *
 * The data is the real [ConnectionMonitor] feed, the same source the Stats
 * screen reads: cumulative bytes per connection, turned into live per-second
 * rates from consecutive snapshots ([liveConnectionRates]). The monitor only
 * runs while the VPN is up; this card only keeps it on the 3s poll while it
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
    val view by ConnectionMonitor.view.collectAsStateWithLifecycle()
    // T2-9: keep the 3s poll alive while this card is composed.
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
        // Feedback round 3 (user, 2026-12-05): the empty state is a
        // single inline line — title and "no connections" on one
        // baseline — not a two-line prompt card. The populated state
        // keeps the header + list exactly as before.
        if (!connected || view.active.isEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = uiText("实时连接", "Live connections", "Соединения"),
                    color = TextPrimary,
                    fontSize = TypeScale.ListTitle,
                    lineHeight = TypeScale.ListTitleLine,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.alignByBaseline(),
                )
                Text(
                    text = uiText(" · 当前没有连接", " · No connections right now", " · Нет соединений"),
                    color = TextSecondary,
                    fontSize = TypeScale.Body,
                    lineHeight = TypeScale.BodyLine,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.alignByBaseline(),
                )
            }
        } else {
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
    val version by TrafficStatsStore.version.collectAsStateWithLifecycle()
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
    /** Slot at the end of the label row (the download cell hosts the
     * latency-retest control; the upload cell passes an equal-size
     * spacer so the two split cards stay geometrically identical). */
    trailing: @Composable () -> Unit = {},
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // Decorative: the label text beside it carries the meaning.
            Icon(icon, contentDescription = null, tint = Primary, modifier = Modifier.size(IconSize.Small))
            Eyebrow(label)
            Spacer(Modifier.weight(1f))
            trailing()
        }
        // The rate at CardTitle 17.sp Bold: the split cards are half the
        // old card's width, and feedback round 3 (user, 2026-12-05)
        // asked for one notch down from the old 20.sp SectionTitle —
        // no longer a hero-size number. At 17.sp the longest realistic
        // rate ("1023.9 MB/s", ~85.dp tabular) still fits the ~126.dp
        // cell at 360.dp wide. Tabular figures keep it from jittering.
        Text(
            text = value,
            color = TextPrimary,
            fontSize = TypeScale.CardTitle,
            lineHeight = TypeScale.CardTitleLine,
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
    autoConnectOnLaunch: Boolean,
    onSelectProxyMode: (ProxyMode) -> Unit,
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

/**
 * Badge for a node: the country flag when one can be told from the name
 * (see NodeFlags), otherwise the first letter / emoji of the name.
 *
 * A flag emoji is an opaque square glyph — it can never be made transparent.
 * It is drawn at its natural size and proportions, centred in the same
 * layout box the fallback chip occupies, with nothing behind it and no
 * clipping: the flag as it appears in the node name, sitting directly on
 * the card surface. (An earlier attempt scaled the glyph up inside a
 * circle clip; that cropped and distorted the flags, so it was reverted.)
 * The font size is a plain fraction of the box — large enough to read,
 * small enough never to touch the edges. The initial-letter fallback
 * keeps the tinted chip.
 */
@Composable
internal fun NodeAvatar(server: ServerNode, size: androidx.compose.ui.unit.Dp = 40.dp) {
    val flag = remember(server.name) { NodeFlags.flagFor(server.name) }
    if (flag != null) {
        Box(
            modifier = Modifier.size(size),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = flag,
                fontSize = (size.value * 0.6f).sp,
                softWrap = false,
                maxLines = 1,
            )
        }
        return
    }
    val label = remember(server.name) {
        server.name.trim().let { name ->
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
        latencyMs < 800 -> LatencyFast
        latencyMs < 1500 -> LatencyMid
        else -> LatencySlow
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
    /** 问题四: a manual group latency run always tests the full list. */
    onTestGroupLatency: (List<String>) -> Unit,
    downloadGroupId: String?,
    speedTestSizeMb: Int,
    onTestGroupDownload: (groupId: String, nodeIds: List<String>) -> Unit,
    /** Sections derive synchronously from live state (single-source
     * latency, 2026-12-06), so this is normally false; kept for the
     * first-frame state before any state has loaded. */
    serversLoading: Boolean = false,
    /**
     * The persisted download-run defaults from Settings → General →
     * Speed test (user decision 2026-12-05: the adjustment page moved
     * to Settings; the top-bar download button runs directly with
     * these and no longer opens a dialog). Defaults are the out-of-box
     * defaults, keeping the screenshot tests compiling.
     */
    speedTestScope: com.mallocgfw.app.model.SpeedTestScope = com.mallocgfw.app.model.SpeedTestScope.Top10,
    /**
     * Top-bar action triggers, hoisted to MallocGfwApp (user feedback
     * 2026-12-04): the top bar is rendered by the scaffold, outside
     * this screen, so locate / one-tap latency / download test arrive
     * as nonces. Observed with LaunchedEffect below — the same nonce
     * pattern the one-tap latency trigger already used locally.
     * Defaults keep the screenshot tests compiling (no top bar there:
     * the buttons never fire).
     */
    locateNonce: Int = 0,
    oneTapLatencyNonce: Int = 0,
    downloadTestNonce: Int = 0,
    /**
     * Hide timed-out proxies (FlClash parity): when true, nodes whose
     * latency test failed are filtered out of the grid below.
     * Default off keeps the screenshot tests compiling.
     */
    hideTimeoutProxies: Boolean = false,
    /**
     * B4: how fresh a latency result must be to rank with the fresh ones
     * (sortSectionNodes demotes older results; the speed-test dialog's
     * "fastest N" only counts fresh ones). The shared auto-select window
     * from the call site; default (no window) keeps the screenshot tests
     * compiling unchanged.
     */
    freshMs: Long = Long.MAX_VALUE,
    /** E: live progress of the group latency run in flight (or its final
     * tally), fed from LatencyBatchRun bookkeeping in MallocGfwApp — the
     * page renders it as a status line above the grid, never a toast. */
    latencyProgress: LatencyRunProgressUi? = null,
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

    val allNodes = remember(subscriptionSections) { subscriptionSections.flatMap { it.servers } }

    // ---- Local controls ----
    // The locate / one-tap latency / download-test triggers live in
    // MallocGfwApp now (2026-12-04: the three actions moved into the
    // fixed top bar next to "+", and the top bar is rendered by the
    // scaffold, outside this screen). They arrive as nonce parameters
    // above and are observed with LaunchedEffect below.
    // bulkTestingActive gates the B one-shot locates below — the results
    // panel it used to auto-open is gone (user feedback 2026-12-04:
    // results are read straight off the cards).
    val bulkTestingActive = latencyTestingIds.isNotEmpty() || downloadGroupId != null
    // C (2026-12-06 field fix): the Hiddify pin is GONE. It re-inserted the
    // tapped node at its recorded index while results re-sorted around it,
    // and together with the grid's key anchoring it dragged the viewport
    // after a tapped node when that node sank (a tapped timeout node took
    // the user to the bottom of the list). Selection now only marks /
    // connects; it never moves a row and never moves the viewport. The
    // only automatic scrolls left are the one-shot best-node locates (B).

    // FlClash proxies tab: one group at a time. The chip bar shows the
    // stored group (or the group holding the selected node, or the
    // first); switching chips only switches the group, never the
    // configuration.
    val currentSection = currentServerSection(subscriptionSections, currentGroupId, selectedServerId)
    // Visible cards, in display order: fastest first, by measured speed
    // (Hiddify default sort — see sortSectionNodes). There is no search
    // anymore; the only filter is the top-bar "隐藏超时代理" switch
    // below, and the only thing that re-orders cards is new measurements.
    // FlClash computeHideTimeout (lib/common/compute.dart): a proxy is
    // hidden only when it HAS a delay result that failed (delay <= 0);
    // untested (delay null) always shows. Two guards FlClash also has:
    // the selected proxy is never hidden, and a group is never emptied
    // (if the filter would leave nothing, the whole group shows).
    // Hopoint's delay <= 0 is "tested but no latency came back"
    // (latencyTestedAtMs > 0 && latencyMs <= 0) — timeout, handshake
    // refused and DNS failure all land here, exactly like FlClash's
    // single int delay, which does not distinguish them either.
    // Display filter only: sort + pin run first, unchanged.
    val visible = remember(currentSection, hideTimeoutProxies, selectedServerId, latencyTestingIds) {
        val sorted = sortSectionNodes(
            nodes = currentSection?.servers.orEmpty(),
            testingIds = latencyTestingIds,
        )
        if (!hideTimeoutProxies) {
            sorted
        } else {
            val filtered = sorted.filter { node ->
                // 线3 fix: a node currently being (re)tested is exempt
                // from the hide filter — otherwise a failed node vanished
                // for the whole retest and popped back on success.
                !LatencyRunController.hideTimeoutHidden(
                    hasFailedResult = node.latencyTestedAtMs > 0L && node.latencyMs <= 0,
                    isTesting = node.id in latencyTestingIds,
                    isSelected = node.id == selectedServerId,
                )
            }
            if (filtered.isEmpty() && sorted.isNotEmpty()) sorted else filtered
        }
    }
    // One-tap latency (FlClash bolt): the top-bar "测延迟" button bumps
    // oneTapLatencyNonce (hoisted in MallocGfwApp). This runs the exact
    // path the speed-test dialog's "延迟" Start runs, and
    // onTestGroupLatency runs the batch probe. beginLatencyTest skips
    // nodes already in flight, so a tap during a run is a no-op; the
    // guard is the same one the dialog relies on, not a second copy.
    // 问题四: testGroupLatency tests every node in the list — no
    // freshness guard is needed here, and results land straight on
    // the cards (no results panel anymore).
    // B1 (FlClash delayTestPageGroup reads groupsProvider, never the
    // hide-filtered visibleGroupsState): the input is the current
    // group's FULL list, not the display-filtered `visible` — otherwise
    // a timed-out node that the switch hides would never be re-tested
    // and could never come back. Hide only filters rendering.
    // 生命周期批次 (2026-12-06): one-shot nonce consumption. The
    // nonce is root-level rememberSaveable and never reset, so this
    // effect replays on every page re-entry; only an ADVANCING nonce
    // is a fresh tap (nonceShouldFire), and the handled value is
    // itself rememberSaveable, so leaving and returning can no longer
    // re-fire the old tap as a new test.
    var lastHandledLatencyNonce by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(oneTapLatencyNonce) {
        if (nonceShouldFire(oneTapLatencyNonce, lastHandledLatencyNonce)) {
            lastHandledLatencyNonce = oneTapLatencyNonce
            val allIds = currentSection?.servers.orEmpty().map { it.id }
            if (allIds.isNotEmpty()) {
                // 问题四 (2026-12-06): a tap tests the whole group, every
                // time — no retest switch, no 15-minute skip.
                onTestGroupLatency(allIds)
            }
        }
    }
    // Direct download run (2026-12-05): the top-bar download button no
    // longer opens the adjustment dialog — that page moved to Settings.
    // A tap runs the current group at once with the persisted defaults
    // (scope + size): out of the box the fastest 10 at 5 MB. 问题四
    // (2026-12-06): every node the scope selects actually runs — the
    // engine no longer partitions out recently-tested nodes; it only
    // filters unsupported ones and reports when nothing will run,
    // exactly as it did for the dialog's Start.
    // 生命周期批次 (2026-12-06): same one-shot consumption as the
    // latency nonce above — a page re-entry must not replay an old
    // download tap either.
    var lastHandledDownloadNonce by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(downloadTestNonce) {
        if (nonceShouldFire(downloadTestNonce, lastHandledDownloadNonce)) {
            lastHandledDownloadNonce = downloadTestNonce
            val section = currentSection
            val chosen = selectSpeedTestScope(
                section?.servers.orEmpty(),
                speedTestScope,
                freshMs,
                System.currentTimeMillis(),
            )
            if (section != null && chosen.isNotEmpty()) {
                onTestGroupDownload(section.group.id, chosen.map { it.id })
            }
        }
    }
    // Per-group scroll memory (FlClash ProxiesTabView PageStorageKey):
    // each group keeps its own grid position, restored on switch-back
    // and across rotation.
    val gridGroupId = currentSection?.group?.id.orEmpty()
    val gridState = rememberSaveable(key = "servers-grid-$gridGroupId", saver = LazyGridState.Saver) { LazyGridState() }

    // B (2026-12-06): one-shot locates to the best node. Two triggers,
    // each firing at most once per run, so the page never fights a user
    // who is scrolling by hand: (1) the first measured success appears
    // mid-run while the user has not scrolled during this run — the best
    // node surfaces at the top; (2) the run completes — the grid returns
    // to the top where the final best node sits. Tapping a card (C)
    // never scrolls.
    var firstBestLocated by remember { mutableStateOf(false) }
    var userScrolledDuringRun by remember { mutableStateOf(false) }
    LaunchedEffect(gridState.isScrollInProgress) {
        if (gridState.isScrollInProgress && bulkTestingActive) userScrolledDuringRun = true
    }
    val bestVisibleId = visible.firstOrNull()
        ?.takeIf { it.latencyMs > 0 && it.id !in latencyTestingIds }?.id
    LaunchedEffect(bestVisibleId, bulkTestingActive) {
        if (bulkTestingActive && bestVisibleId != null && !firstBestLocated && !userScrolledDuringRun) {
            firstBestLocated = true
            gridState.animateScrollToItem(0)
        }
    }
    // 线3 fix: the completion scroll keys off the progress object's own
    // finished transition, and only for a NATURAL finish (phase FINISHED).
    // The old key (bulkTestingActive going false) also fired between the
    // two passes — when the testing set is momentarily empty — and on a
    // user stop, yanking the grid to the top at the wrong moments.
    var prevProgressFinished by remember { mutableStateOf(false) }
    var prevProgressRunId by remember { mutableStateOf(0L) }
    LaunchedEffect(latencyProgress) {
        val progress = latencyProgress
        if (progress != null && progress.runId != prevProgressRunId) {
            prevProgressRunId = progress.runId
            firstBestLocated = false
            userScrolledDuringRun = false
            prevProgressFinished = false
        }
        if (progress != null &&
            LatencyRunController.shouldScrollOnFinish(prevProgressFinished, progress.phase, progress.finished) &&
            visible.isNotEmpty()
        ) {
            gridState.animateScrollToItem(0)
        }
        if (progress != null) prevProgressFinished = progress.finished
    }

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

    // Top-bar locate (nonce from MallocGfwApp): the same scroll the old
    // action row's locate button did. A nonce of 0 (initial) never
    // fires; the button is dimmed in the top bar when the selected
    // node is not in this group.
    // QA-H-01 (2026-12-06): one-shot consumption, same discipline as the
    // latency/download nonces above. locateNonce lives in root-level
    // rememberSaveable and is never reset, so a page re-entry would replay
    // the old nonce as a fresh locate tap. Only an ADVANCING nonce fires,
    // and the handled value is itself rememberSaveable.
    var lastHandledLocateNonce by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(locateNonce) {
        if (nonceShouldFire(locateNonce, lastHandledLocateNonce)) {
            lastHandledLocateNonce = locateNonce
            scrollToSelectedNode()
        }
    }

    // Which conditional states are shown: the loading gate replaces the
    // empty state, never both (research pattern 8).
    val showLoading = serversLoading && subscriptionSections.isEmpty()
    val showEmpty = !showLoading && allNodes.isEmpty()
    // The page is a fixed column now (FlClash proxies tab): the chip
    // bar stays put, only the grid scrolls. The summary header is gone
    // (user feedback 2026-12-04: its numbers now live on the cards), so
    // the grid starts right under the top bar. Gaps keep the old rhythm
    // — a 20.dp bottom pad + 4.dp arrangement = the 24.dp section gap
    // (better-layout: "Group with space, not lines").
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .padding(mainScreenPadding()),
        verticalArrangement = Arrangement.spacedBy(Spacing.XSmall),
    ) {
        // FlClash (profiles.dart / navigation.dart): subscriptions live on
        // their own page (the 配置 bottom tab), never in the proxies body
        // — so neither the "订阅管理" row nor the "自动选择节点" row
        // (moved to Settings → 通用) is rendered here anymore.
        // The hidden-nodes caption ("76 个节点因协议不支持已隐藏…") is
        // gone (user feedback 2026-12-04): the nodes are still stored
        // and still filtered out of the grid — the line just does not
        // say so anymore.
        // FlClash proxies tab: the chip bar switches group; the grid
        // below shows only the current group's cards. The subscription
        // chip is gone (the 配置 tab already shows it — user feedback
        // 2026-12-04). The action row is gone too: locate + one-tap
        // latency + download test live in the top bar next to "+"
        // (user feedback 2026-12-04), so with a single group there is
        // no row at all here. Hidden while the sections are still
        // loading (no groups to switch between yet).
        if (subscriptionSections.size > 1) {
            GroupChipBar(
                groups = subscriptionSections.map { it.group },
                currentGroupId = currentSection?.group?.id.orEmpty(),
                onSelectGroup = onSelectGroup,
                modifier = Modifier.padding(bottom = Spacing.XXLarge),
            )
        }
        // E: run progress as page state (top area, above the grid):
        // same numbers the engine's LatencyBatchRun keeps — tested/total
        // and elapsed — updated on the flush rhythm, never a toast.
        // 生命周期批次 (2026-12-06): existence guard — the frame
        // renders only while the current group still has nodes; a
        // deleted group's frozen frame never shows over the empty
        // state (shouldShowLatencyProgress, unit-tested).
        latencyProgress.takeIf { shouldShowLatencyProgress(it, currentSection?.servers?.isNotEmpty() == true) }?.let { progress ->
            Text(
                text = when (latencyProgressTextKind(progress)) {
                    LatencyProgressTextKind.STOPPED -> uiText(
                        "测速已停止 已测 ${progress.tested}/${progress.total} · 用时 ${progress.elapsedSeconds}s",
                        "Test stopped ${progress.tested}/${progress.total} · ${progress.elapsedSeconds}s",
                        "Проверка остановлена ${progress.tested}/${progress.total} · ${progress.elapsedSeconds} с",
                    )
                    LatencyProgressTextKind.DONE -> uiText(
                        "测速完成 已测 ${progress.tested}/${progress.total} · 用时 ${progress.elapsedSeconds}s",
                        "Test done ${progress.tested}/${progress.total} · ${progress.elapsedSeconds}s",
                        "Готово ${progress.tested}/${progress.total} · ${progress.elapsedSeconds} с",
                    )
                    LatencyProgressTextKind.RETESTING -> uiText(
                        "重测中 已测 ${progress.tested}/${progress.total} · ${progress.elapsedSeconds}s",
                        "Retesting ${progress.tested}/${progress.total} · ${progress.elapsedSeconds}s",
                        "Повторная проверка ${progress.tested}/${progress.total} · ${progress.elapsedSeconds} с",
                    )
                    LatencyProgressTextKind.RUNNING -> uiText(
                        "测速中 已测 ${progress.tested}/${progress.total} · ${progress.elapsedSeconds}s",
                        "Testing ${progress.tested}/${progress.total} · ${progress.elapsedSeconds}s",
                        "Проверка ${progress.tested}/${progress.total} · ${progress.elapsedSeconds} с",
                    )
                },
                color = TextSecondary,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
                modifier = Modifier.padding(start = Spacing.TightGap, bottom = Spacing.XSmall),
            )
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
                // 8.dp gaps, fixed 120.dp card height (phase 2: equal
                // heights, the meta and download lines always keep
                // their slot), per-group scroll memory. Cards re-order
                // themselves as results land
                // (sortSectionNodes, Hiddify default) — no style or sort
                // menu: one fixed style, one fixed sort (user decision).
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    state = gridState,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(visible, key = { it.id }, contentType = { "server" }) { server ->
                        ServerGridCard(
                            server = server,
                            selected = selectedServerId == server.id,
                            testing = latencyTestingIds.contains(server.id),
                            provisional = latencyProvisionalIds.contains(server.id),
                            // C: a tap only selects / opens detail —
                            // no pin, no scroll, the viewport stays put.
                            onSelect = { onSelectServer(server.id) },
                            onOpenDetail = { onOpenServerDetail(server.id) },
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
    }

    // No speed-test dialog here anymore (2026-12-05): the adjustment
    // page moved to Settings → General → Speed test, and the top-bar
    // download button runs directly — see the downloadTestNonce effect
    // above. The run input is still the current group's FULL list
    // before scope selection (B1: the hide-timeout switch filters
    // rendering only, never the test input, so a hidden timed-out node
    // can be re-tested and come back).
}

/**
 * E: the nodes page's speed-test progress line state. [tested] and
 * [total] come straight from the run's LatencyBatchRun bookkeeping in
 * MallocGfwApp (distinct nodes with a real verdict / distinct nodes
 * enqueued this run — second-pass retries are already inside [total]
 * and never double-counted); [elapsedSeconds] is wall time since the
 * run started. Rendered as page state above the grid, never a toast.
 */
internal data class LatencyRunProgressUi(
    val tested: Int,
    val total: Int,
    val elapsedSeconds: Long,
    val finished: Boolean,
    /** 线2 fix: the run generation that published this frame; stale frames are dropped at the publish gate. */
    val runId: Long = 0L,
    /** 线1/线4 fix: which stage this frame describes (first pass / retry pass / finished / user-stopped). */
    val phase: LatencyRunPhase = LatencyRunPhase.FINISHED,
    /** 线4 fix: true when the user stopped this run — its frame is the stopped state, not "done". */
    val stopped: Boolean = false,
)

/** Which wording the progress line uses for a frame (pure; unit-tested). */
internal enum class LatencyProgressTextKind { RUNNING, RETESTING, DONE, STOPPED }

/**
 * 生命周期批次 (2026-12-06): the progress line renders only while the
 * current group still HAS nodes — a frame whose group was deleted
 * must never render over the empty state (the two used to be
 * independent state sources that knew nothing of each other).
 * Pure; unit-tested. Sits with [latencyProgressTextKind].
 */
internal fun shouldShowLatencyProgress(progress: LatencyRunProgressUi?, hasNodes: Boolean): Boolean =
    progress != null && hasNodes

/**
 * 生命周期批次 (2026-12-06): a finishing run may write its frozen
 * FINISHED frame (and run failover / first-test auto-connect) only
 * when at least one of its pending nodes still exists. When the
 * whole pending set vanished mid-run (the group was deleted — the
 * 6/328 mechanism: deleted ids are skipped silently at probe entry,
 * so the queue drains into a "normal" finish), the frame is dropped
 * instead. Pure; unit-tested.
 */
internal fun latencyRunSurvives(pendingIds: Collection<String>, aliveIds: Set<String>): Boolean =
    pendingIds.any { it in aliveIds }

/**
 * 生命周期批次 (2026-12-06): a top-bar nonce fires its effect only
 * when it ADVANCES past the last handled value. The nonce lives in
 * root-level rememberSaveable state and is never reset, so without
 * this one-shot consumption a page re-entry replays the old nonce as
 * if it were a fresh tap. Pure; unit-tested.
 */
internal fun nonceShouldFire(nonce: Int, lastHandledNonce: Int): Boolean =
    nonce > lastHandledNonce

internal fun latencyProgressTextKind(progress: LatencyRunProgressUi): LatencyProgressTextKind = when {
    progress.stopped || progress.phase == LatencyRunPhase.STOPPED -> LatencyProgressTextKind.STOPPED
    progress.finished -> LatencyProgressTextKind.DONE
    progress.phase == LatencyRunPhase.SECOND_PASS -> LatencyProgressTextKind.RETESTING
    else -> LatencyProgressTextKind.RUNNING
}

/**
 * Sorts one section's rows for display — the user's rule (2026-12-06
 * field report), in order:
 *
 *  0. measured-and-working nodes (latencyMs > 0) first, latency
 *     ascending across the WHOLE list — no untested or in-flight node
 *     may interleave, and there is no fresh/stale split: an older real
 *     measurement still outranks "not measured yet" (the old B4 split
 *     put a just-measured 1605 ms BELOW a still-in-flight node whose
 *     hours-old 300 ms sat in the 16 h freshness window, which is
 *     exactly the disorder in the field screenshot);
 *  1. not-yet-measured nodes next: still in flight this run
 *     ([testingIds]) or never tested — input order. An in-flight node
 *     ranks HERE, never by its stored previous latency: while its card
 *     shows "…" the old number must not buy it a front seat (the F5
 *     misjudgement: the comparator never saw the in-flight set, so
 *     mid-run the page mixed fresh numbers with ellipses ordered by
 *     stale results);
 *  2. failed nodes (tested, latencyMs <= 0) sink to the bottom, input
 *     order — unless they are being re-tested, in which case tier 1
 *     applies until the new verdict lands.
 *
 * Inside tier 0, equal latencies break by download speed descending,
 * then name, for a stable readable order. Pure and deterministic.
 */
internal fun sortSectionNodes(
    nodes: List<ServerNode>,
    testingIds: Set<String> = emptySet(),
): List<ServerNode> = nodes.sortedWith(Comparator { a, b ->
    fun rank(node: ServerNode): Int = when {
        node.id in testingIds -> 1
        node.latencyMs > 0 && node.latencyError == null -> 0
        node.latencyError != null -> 2
        node.latencyTestedAtMs == 0L -> 1
        else -> 2
    }
    val rankA = rank(a)
    val rankB = rank(b)
    if (rankA != rankB) return@Comparator rankA - rankB
    if (rankA != 0) return@Comparator 0
    val byLatency = a.latencyMs.compareTo(b.latencyMs)
    if (byLatency != 0) return@Comparator byLatency
    val byDownload = b.downloadBps.coerceAtLeast(0L).compareTo(a.downloadBps.coerceAtLeast(0L))
    if (byDownload != 0) return@Comparator byDownload
    a.name.lowercase().compareTo(b.name.lowercase())
})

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
                            subtitle = fallbackUnsupportedUiMessage ?: "连接失败时自动切换",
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
                val detailFailed = server != null && (server.latencyMs <= 0 || server.latencyError != null) && server.latencyTestedAtMs > 0L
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
                        Spacer(modifier = Modifier.height(Spacing.Large))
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
                    Spacer(modifier = Modifier.height(Spacing.Large))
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
                        subtitle = uiText("自动选择里打开“只用收藏的节点”后，只在收藏里选最优", "With “Favourites only” on in Auto-select, only favourited nodes are picked", "С включённым «Только избранные» в автовыборе выбираются только избранные узлы"),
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
    autoSelectEnabled: Boolean = false,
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
        // A8: say what the fallback really does. It fires when the
        // connection itself fails (Xray Failed), not on a latency probe
        // failure (U-1 removed the probe-failure trigger), and while
        // auto-select is on the background heartbeat monitor never runs —
        // startHeartbeatMonitor delegates to the auto-select monitor, so
        // the configured fallback only fires on a hard connection
        // failure and auto-select picks the best node instead.
        NodeLinkPickerMode.Fallback -> if (autoSelectEnabled) uiText(
            "当前节点连接失败时，会自动切换到备用节点；自动选择开启时，后台监测由自动选择接管，优先切到最优节点。",
            "Switches to the fallback node when this node fails to connect; with auto-select on, background monitoring is owned by auto-select, which switches to the fastest node instead.",
            "При сбое подключения переключается на резервный узел; при включённом автовыборе фоновый мониторинг ведёт автовыбор, который переключается на самый быстрый узел.",
        ) else uiText(
            "当前节点连接失败时，会自动切换到备用节点。",
            "Switches to the fallback node when this node fails to connect.",
            "При сбое подключения переключается на резервный узел.",
        )
    }
    val emptyTitle = when (mode) {
        NodeLinkPickerMode.PreProxy -> "不使用前置代理"
        NodeLinkPickerMode.Fallback -> "不使用备用节点"
    }
    val emptySubtitle = when (mode) {
        NodeLinkPickerMode.PreProxy -> "直接连接目标节点"
        NodeLinkPickerMode.Fallback -> "连接失败时只提示，不自动切换"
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
