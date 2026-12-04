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
import androidx.compose.foundation.lazy.items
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.LinearEasing
import com.mallocgfw.app.ui.theme.PrimaryStrong
import androidx.compose.ui.draw.scale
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mallocgfw.app.model.ConnectionStatus
import com.mallocgfw.app.model.ProxyMode
import com.mallocgfw.app.model.ServerGroup
import com.mallocgfw.app.model.NodeFlags
import com.mallocgfw.app.model.ServerNode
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
    // P3-A: shared-transition scopes + key prefix ("home"), null from any
    // other call site. See sharedElementOrSelf in MallocGfwApp.kt.
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    sharedKeyPrefix: String? = null,
) {
    // P3-A: the stats card's entrance plays once per process lifetime, not
    // on every tab return. HomeScreen is disposed when the tab changes
    // (AnimatedContent swaps the whole screen), so a plain remember would
    // reset and the card would replay its entrance each time Home is
    // revisited; rememberSaveable survives inside SaveableStateProvider.
    var statsEntrancePlayed by rememberSaveable { mutableStateOf(false) }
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
        val cardIndex = 3
        listState.animateScrollToItem(cardIndex)
        val cardInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == cardIndex } ?: return@LaunchedEffect
        val viewportHeight = listState.layoutInfo.viewportEndOffset - listState.layoutInfo.viewportStartOffset
        val desiredTop = (viewportHeight * 0.18f).toInt()
        val delta = cardInfo.offset - desiredTop
        if (delta != 0) {
            listState.animateScrollBy(delta.toFloat())
        }
    }

    val connected = connectionStatus == ConnectionStatus.Connected ||
        connectionStatus == ConnectionStatus.Disconnecting

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = listState,
        contentPadding = mainScreenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.ContentPadding),
    ) {
        item(key = "home-connect") {
            ConnectHero(
                connectionStatus = connectionStatus,
                proxyMode = proxyMode,
                connectedAtMs = vpnSnapshot.connectedAtMs,
                onToggleConnection = onToggleConnection,
            )
        }
        if (connected) {
            item(key = "home-stats") {
                // Eases in on connect: fades in while settling down from just
                // above and growing to full size; the node card below slides
                // down to make room (animateItem), and it fades out on disconnect.
                // Runs once (statsEntrancePlayed, saved across tab switches):
                // before P3-A the Animatable reset on every Home revisit, so
                // the card replayed its entrance on each tab return.
                val appear = remember { Animatable(if (statsEntrancePlayed) 1f else 0f) }
                val appearSpec = motionSpring<Float>(dampingRatio = 0.82f, stiffness = Spring.StiffnessLow)
                LaunchedEffect(connectionStatus) {
                    if (!statsEntrancePlayed) {
                        appear.animateTo(1f, appearSpec)
                        statsEntrancePlayed = true
                    }
                }
                Box(
                    modifier = Modifier
                        .animateItem(
                            fadeInSpec = null,
                            placementSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            fadeOutSpec = motionSpec(220, MotionEasing.Exit),
                        )
                        .graphicsLayer {
                            val p = appear.value
                            alpha = p.coerceIn(0f, 1f)
                            translationY = (1f - p) * -18.dp.toPx()
                            val scale = 0.94f + 0.06f * p
                            scaleX = scale
                            scaleY = scale
                            transformOrigin = TransformOrigin(0.5f, 0f)
                        },
                ) {
                    HomeStatsCard(
                        downloadBytesPerSec = vpnSnapshot.rxRateBytesPerSec,
                        downloadRateOverride = downloadRateOverride,
                        downloadSubtitle = downloadSubtitle,
                        uploadBytesPerSec = vpnSnapshot.txRateBytesPerSec,
                        uploadRateOverride = uploadRateOverride,
                        uploadSubtitle = uploadSubtitle,
                        latencyTesting = latencyTesting,
                        onRefresh = onRetestLatency,
                        onOpenStats = onOpenStats,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        sharedKeyPrefix = sharedKeyPrefix,
                    )
                }
            }
        }
        item(key = "home-current-node-card") {
            Column(
                modifier = Modifier.animateItem(placementSpec = spring(stiffness = Spring.StiffnessMediumLow)),
                verticalArrangement = Arrangement.spacedBy(Spacing.Medium),
            ) {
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.XXXLarge, bottom = Spacing.Small),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The hero scales with the available width (adaptive §1): full
        // size on phones, shrunk on a 320.dp-wide screen instead of
        // crowding the first viewport. 160/212 is kept as a fraction.
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            val heroSize = minOf(maxWidth * 0.62f, 212.dp)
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
                        .scale(haloScale)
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
            modifier = Modifier.padding(top = Spacing.XLarge),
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
            .clickable(onClick = onOpenStats),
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
                    .padding(end = Spacing.XLarge),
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
                    .padding(start = Spacing.XLarge),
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
        Text(
            text = value,
            color = TextPrimary,
            fontSize = TypeScale.CardTitle,
            lineHeight = TypeScale.CardTitleLine,
            fontWeight = FontWeight.SemiBold,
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenServers)
                .padding(horizontal = Spacing.XLarge, vertical = Spacing.ContentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.ContentPadding),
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
                NodeAvatar(server = server)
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
                    fontWeight = FontWeight.SemiBold,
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
        Text(
            text = uiText(text),
            color = TextPrimary,
            fontSize = TypeScale.Meta,
            lineHeight = TypeScale.MetaLine,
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

/** Latency coloured by quality: green < 200ms, amber < 500ms, red beyond. */
@Composable
internal fun LatencyText(latencyMs: Int, testing: Boolean = false) {
    val color = when {
        testing || latencyMs <= 0 -> TextSecondary
        // A real request through the node (handshake included), not a bare
        // TCP connect: a good node is a few hundred milliseconds.
        latencyMs < 400 -> Success
        latencyMs < 1000 -> Warning
        else -> Error
    }
    Text(
        text = when {
            testing -> "…"
            latencyMs > 0 -> "$latencyMs ms"
            else -> "--"
        },
        color = color,
        fontSize = TypeScale.Meta,
        lineHeight = TypeScale.MetaLine,
        fontWeight = FontWeight.SemiBold,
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
    filter: String,
    search: String,
    onFilterChange: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectServer: (String) -> Unit,
    onOpenServerDetail: (String) -> Unit,
    onToggleGroup: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    latencyTestingIds: Set<String>,
    onTestLatency: (String) -> Unit,
    onTestGroupLatency: (List<String>) -> Unit,
    onDeleteServer: (String) -> Unit,
    onDeleteSubscriptionGroup: (String) -> Unit,
    refreshingGroupIds: Set<String>,
    onRefreshSubscriptionGroup: (String) -> Unit,
    onCreateLocalNode: () -> Unit,
    autoSelect: com.mallocgfw.app.model.AutoSelectSettings,
    onOpenAutoSelect: () -> Unit,
    downloadTestingIds: Set<String>,
    downloadGroupId: String?,
    downloadProgress: String?,
    speedTestSizeMb: Int,
    onTestGroupDownload: (groupId: String, nodeIds: List<String>) -> Unit,
    onStopGroupDownload: () -> Unit,
    /** Nodes hidden because the bundled core can't run them (saved by an older build). */
    unsupportedCount: Int = 0,
    // P3 merge wiring: shared-transition scopes + key prefix ("servers"), null from any
    // other call site. See sharedElementOrSelf in MallocGfwApp.kt.
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    sharedKeyPrefix: String? = null,
) {
    // Dialog targets survive rotation: only the ids are saved, the
    // objects are resolved back from the current sections (scan 1.13).
    var pendingDeleteServerId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDeleteGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDownloadGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    val pendingDeleteServer = sections.flatMap { it.servers }.firstOrNull { it.id == pendingDeleteServerId }
    val pendingDeleteGroup = sections.map { it.group }.firstOrNull { it.id == pendingDeleteGroupId }
    val pendingDownloadSection = sections.firstOrNull { it.group.id == pendingDownloadGroupId }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = listState,
        contentPadding = mainScreenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.ContentPadding),
    ) {
        item(key = "servers-auto-select") {
            AutoSelectCard(settings = autoSelect, onOpen = onOpenAutoSelect)
        }
        item(key = "servers-search") {
            SearchField(search = search, placeholder = "搜索节点", onValueChange = onSearchChange)
        }
        item(key = "servers-filter") {
            FilterRow(
                filter = filter,
                onFilterChange = onFilterChange,
            )
        }
        if (sections.isEmpty() && search.isBlank() && filter == "all") {
            item(key = "servers-empty") {
                SurfaceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.TightGap)) {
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
            }
        }
        if (unsupportedCount > 0) {
            item(key = "servers-unsupported") {
                // Said out loud: these nodes exist, are kept, and can't run here.
                SurfaceCard {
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
        items(sections, key = { it.group.id }) { section ->
            GroupSectionCard(
                section = section,
                expanded = isGroupExpanded(section.group.id),
                selectedServerId = selectedServerId,
                onToggleGroup = { onToggleGroup(section.group.id) },
                onSelectServer = onSelectServer,
                onOpenServerDetail = onOpenServerDetail,
                onToggleFavorite = onToggleFavorite,
                latencyTestingIds = latencyTestingIds,
                onTestLatency = onTestLatency,
                onTestGroupLatency = onTestGroupLatency,
                onDeleteServer = { pendingDeleteServerId = it.id },
                onDeleteGroup = { pendingDeleteGroupId = it.id },
                refreshing = refreshingGroupIds.contains(section.group.id),
                onRefreshGroup = { onRefreshSubscriptionGroup(section.group.id) },
                onCreateLocalNode = onCreateLocalNode,
                downloadTestingIds = downloadTestingIds,
                downloadProgress = downloadProgress.takeIf { downloadGroupId == section.group.id },
                onTestGroupDownload = { pendingDownloadGroupId = section.group.id },
                onStopGroupDownload = onStopGroupDownload,
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = animatedVisibilityScope,
                sharedKeyPrefix = sharedKeyPrefix,
            )
        }
    }

    pendingDeleteServer?.let { server ->
        ConfirmDeleteDialog(
            title = "删除节点",
            message = uiText(
                "确认删除本地节点“${server.name}”？删除后需要重新导入才能恢复。",
                "Delete local node \"${server.name}\"? You will need to import it again to restore it.", "Удалить локальный узел «${server.name}»? Чтобы восстановить его, понадобится импортировать заново.",
            ),
            confirmText = "删除",
            onConfirm = {
                onDeleteServer(server.id)
                pendingDeleteServerId = null
            },
            onDismiss = { pendingDeleteServerId = null },
        )
    }

    pendingDownloadSection?.let { section ->
        GroupDownloadDialog(
            section = section,
            sizeMb = speedTestSizeMb,
            onDismiss = { pendingDownloadGroupId = null },
            onStart = { ids ->
                pendingDownloadGroupId = null
                onTestGroupDownload(section.group.id, ids)
            },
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

/** Which nodes of a group to download-test: all, the lowest-latency ten, or the favourites. */
@Composable
private fun GroupDownloadDialog(
    section: ServerSection,
    sizeMb: Int,
    onDismiss: () -> Unit,
    onStart: (List<String>) -> Unit,
) {
    val all = section.servers
    val byLatency = all.filter { it.latencyMs > 0 && it.stable }.sortedBy { it.latencyMs }.take(10)
    val favorites = all.filter { it.favorite }
    // Dialog choice survives rotation (scan 1.13).
    var choice by rememberSaveable { mutableStateOf(if (all.size > 10 && byLatency.isNotEmpty()) "top" else "all") }
    val chosen = when (choice) {
        "top" -> byLatency
        "favorites" -> favorites
        else -> all
    }
    ChoiceDialogFrame(
        icon = Icons.Rounded.Speed,
        title = uiText("测下载速度", "Test download speed", "Проверить загрузку"),
        subtitle = uiText(
            "依次经每个节点下载测试文件，每个最多 $sizeMb MB、约 10 秒。",
            "Downloads a test file through each node in turn: at most $sizeMb MB and about 10 s each.",
            "По очереди качает тестовый файл через каждый узел: до $sizeMb МБ и ~10 с на узел.",
        ),
        note = uiText(
            "最多用掉约 ${chosen.size * sizeMb} MB 流量，用时约 ${(chosen.size * 12 + 59) / 60} 分钟。当前版本不支持的节点会跳过。",
            "Uses up to about ${chosen.size * sizeMb} MB and takes about ${(chosen.size * 12 + 59) / 60} min. Nodes run by the compatibility core are skipped.",
            "До ~${chosen.size * sizeMb} МБ трафика и ~${(chosen.size * 12 + 59) / 60} мин. Узлы ядра совместимости пропускаются.",
        ),
        canSave = chosen.isNotEmpty(),
        saveText = uiText("开始测速", "Start", "Начать"),
        onDismiss = onDismiss,
        onSave = { onStart(chosen.map { it.id }) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ChoiceOptionCard(
                icon = Icons.Rounded.Speed,
                title = uiText("全部 ${all.size} 个", "All ${all.size}", "Все ${all.size}"),
                subtitle = uiText("这个分组里显示的全部节点", "Every node shown in this group", "Все показанные узлы группы"),
                selected = choice == "all",
                onClick = { choice = "all" },
            )
            if (byLatency.isNotEmpty() && all.size > byLatency.size) {
                ChoiceOptionCard(
                    icon = Icons.Rounded.Speed,
                    title = uiText("延迟最低的 ${byLatency.size} 个", "Lowest-latency ${byLatency.size}", "${byLatency.size} с мин. задержкой"),
                    subtitle = uiText("按最近的延迟结果挑选，省流量", "By the latest latency results; saves data", "По последним задержкам; экономит трафик"),
                    selected = choice == "top",
                    badge = uiText("推荐", "Recommended", "Рекомендуется"),
                    onClick = { choice = "top" },
                )
            }
            if (favorites.isNotEmpty() && favorites.size < all.size) {
                ChoiceOptionCard(
                    icon = Icons.Rounded.Star,
                    title = uiText("收藏的 ${favorites.size} 个", "${favorites.size} favourites", "Избранные: ${favorites.size}"),
                    subtitle = uiText("只测收藏的节点", "Only the favourite nodes", "Только избранные узлы"),
                    selected = choice == "favorites",
                    onClick = { choice = "favorites" },
                )
            }
        }
    }
}
