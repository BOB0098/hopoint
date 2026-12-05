package com.mallocgfw.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.mallocgfw.app.mcp.McpSettings
import com.mallocgfw.app.stats.ConnectionMonitor
import com.mallocgfw.app.stats.LabeledConnection
import com.mallocgfw.app.stats.TrafficCount
import com.mallocgfw.app.stats.TrafficLabels
import com.mallocgfw.app.stats.TrafficStatsStore
import com.mallocgfw.app.stats.TrafficSummary
import com.mallocgfw.app.ui.theme.Error
import com.mallocgfw.app.ui.theme.Primary
import com.mallocgfw.app.ui.theme.Secondary
import com.mallocgfw.app.ui.theme.Success
import com.mallocgfw.app.ui.theme.SurfaceHigh
import com.mallocgfw.app.ui.theme.TextPrimary
import com.mallocgfw.app.ui.theme.TextSecondary
import com.mallocgfw.app.ui.theme.Warning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private enum class StatsTab { Connections, Traffic }

private enum class TrafficGroup { Apps, Nodes }

/** Tabular figures for live-changing values (better-typography). */
private val tabularNums = TextStyle(fontFeatureSettings = "tnum")

/** One-line state for the Me tab row. */
@Composable
internal fun statsMenuValue(): String? {
    val view by ConnectionMonitor.view.collectAsState()
    return if (view.running) uiText("${view.active.size} 个连接", if (view.active.size == 1) "1 connection" else "${view.active.size} connections", "Соединений: ${view.active.size}") else null
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun StatsScreen(
    padding: PaddingValues,
    onBack: () -> Unit,
    // P3 merge wiring: matches the HomeStatsCard shared element ("stats-home").
    // Null from any other call site. See sharedElementOrSelf in MallocGfwApp.kt.
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    var tab by rememberSaveable { mutableStateOf(StatsTab.Connections) }
    var search by rememberSaveable { mutableStateOf("") }
    var showClosed by rememberSaveable { mutableStateOf(false) }
    var rangeDays by rememberSaveable { mutableStateOf(1) }
    var group by rememberSaveable { mutableStateOf(TrafficGroup.Apps) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val view by ConnectionMonitor.view.collectAsState()
    val version by TrafficStatsStore.version.collectAsState()
    val summary by produceState<TrafficSummary?>(initialValue = null, version, rangeDays) {
        value = withContext(Dispatchers.IO) {
            TrafficStatsStore.history(context).summarize(TrafficStatsStore.today(), rangeDays)
        }
    }

    // Live updates while this screen is open.
    LaunchedEffect(Unit) {
        while (true) {
            ConnectionMonitor.touch()
            delay(3_000)
        }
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
            // P3 merge wiring: the other side of the HomeStatsCard shared element
            // ("stats-home") — the card flies into this header on open and back.
            Box(
                modifier = Modifier.sharedElementOrSelf(
                    key = "stats-home",
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                ),
            ) { AppTopBar(title = uiText("统计看板", "Statistics", "Статистика"), onBack = onBack) }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.Medium)) {
                ModeChip(text = uiText("连接", "Connections", "Соединения"), selected = tab == StatsTab.Connections) { tab = StatsTab.Connections }
                ModeChip(text = uiText("流量", "Traffic", "Трафик"), selected = tab == StatsTab.Traffic) { tab = StatsTab.Traffic }
            }
        }
        when (tab) {
            StatsTab.Connections -> connectionItems(
                running = view.running,
                active = view.active,
                closed = view.closed,
                upSpeed = view.upSpeed,
                downSpeed = view.downSpeed,
                nowMs = view.updatedMs.takeIf { it > 0 } ?: System.currentTimeMillis(),
                search = search,
                onSearch = { search = it },
                showClosed = showClosed,
                onShowClosed = { showClosed = it },
            )
            StatsTab.Traffic -> trafficItems(
                summary = summary,
                rangeDays = rangeDays,
                onRange = { rangeDays = it },
                group = group,
                onGroup = { group = it },
                onClear = { confirmClear = true },
            )
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(uiText("清空流量统计？", "Clear traffic statistics?", "Очистить статистику трафика?")) },
            text = { Text(uiText("所有日期的应用和节点流量记录都会删除，无法恢复。", "Every day's per-app and per-node records are deleted. This can't be undone.", "Записи по приложениям и узлам за все дни будут удалены без возможности восстановления.")) },
            shape = Radius.XXLargeShape,
            confirmButton = {
                TextButton(onClick = {
                    TrafficStatsStore.clear(context)
                    confirmClear = false
                }) { Text(uiText("清空", "Clear", "Очистить")) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(uiText("取消", "Cancel", "Отмена")) } },
            containerColor = SurfaceHigh,
        )
    }
}

// ---- connections ----------------------------------------------------------------

private fun LazyListScope.connectionItems(
    running: Boolean,
    active: List<LabeledConnection>,
    closed: List<LabeledConnection>,
    upSpeed: Long,
    downSpeed: Long,
    nowMs: Long,
    search: String,
    onSearch: (String) -> Unit,
    showClosed: Boolean,
    onShowClosed: (Boolean) -> Unit,
) {
    item {
        SurfaceCard {
            // Three equal columns on one shared axis (better-layout "Align
            // to shared edges"): the values line up instead of drifting
            // with their widths under SpaceBetween.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
            ) {
                Metric(label = uiText("活动连接", "Active", "Активные"), value = active.size.toString(), modifier = Modifier.weight(1f))
                Metric(label = uiText("上传", "Upload", "Отдача"), value = "${formatDataSize(upSpeed)}/s", modifier = Modifier.weight(1f))
                Metric(label = uiText("下载", "Download", "Загрузка"), value = "${formatDataSize(downSpeed)}/s", modifier = Modifier.weight(1f))
            }
        }
    }
    if (!running) {
        item {
            NoteBox(
                text = uiText(
                    "VPN 未连接。连接后这里会实时列出每条连接：访问的地址、所属应用、命中的规则和走的节点。",
                    "VPN is off. Once connected, every connection shows here live: where it goes, which app opened it, the rule it hit and the node it uses.",
                    "VPN выключен. После подключения здесь в реальном времени появятся соединения: адрес, приложение, сработавшее правило и узел.",
                ),
            )
        }
    }
    item {
        SearchField(
            search = search,
            placeholder = uiText("搜索域名、应用、规则或节点…", "Search host, app, rule or node…", "Поиск: адрес, приложение, правило, узел…"),
            onValueChange = onSearch,
        )
    }
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.Medium)) {
            ModeChip(text = uiText("活动中 ${active.size}", "Active ${active.size}", "Активные ${active.size}"), selected = !showClosed) { onShowClosed(false) }
            ModeChip(text = uiText("已关闭 ${closed.size}", "Closed ${closed.size}", "Закрытые ${closed.size}"), selected = showClosed) { onShowClosed(true) }
        }
    }
    val query = search.trim().lowercase()
    val shown = (if (showClosed) closed else active).filter { item ->
        query.isEmpty() || listOf(item.connection.host, item.connection.ip.orEmpty(), item.appLabel, item.ruleLabel, item.nodeLabel)
            .any { it.lowercase().contains(query) }
    }
    if (shown.isEmpty()) {
        item {
            // P3-B: the empty-filter state fades in instead of popping.
            AnimatedVisibility(
                visible = true,
                enter = fadeIn(animationSpec = motionSpec(MotionDuration.Card)),
            ) {
                Text(
                    text = when {
                        query.isNotEmpty() -> uiText("没有匹配的连接。", "No matching connections.", "Ничего не найдено.")
                        showClosed -> uiText("还没有已关闭的连接。", "No closed connections yet.", "Закрытых соединений пока нет.")
                        else -> uiText("没有活动连接。", "No active connections.", "Нет активных соединений.")
                    },
                    color = TextSecondary,
                    fontSize = TypeScale.Body,
                    modifier = Modifier.padding(horizontal = Spacing.XSmall, vertical = Spacing.Medium),
                )
            }
        }
    }
    items(shown, key = { "conn_${it.connection.id}" }, contentType = { "connection" }) { item -> ConnectionCard(item, nowMs) }
}

@Composable
private fun Metric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            value,
            color = TextPrimary,
            // 20sp Bold (was 17sp): the live numbers are the point of
            // this strip, so they sit a step above the 16sp row titles
            // (better-typography "Heading sizes descend"). Tabular digits
            // keep the strip from jittering as speeds update every 3s.
            fontSize = TypeScale.SectionTitle,
            lineHeight = TypeScale.SectionTitleLine,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = tabularNums,
        )
        Text(label, color = TextSecondary, fontSize = TypeScale.Meta, lineHeight = TypeScale.MetaLine)
    }
}

@Composable
private fun LazyItemScope.ConnectionCard(item: LabeledConnection, nowMs: Long) {
    val c = item.connection
    // P3-B (FLIP): the placement spring glides cards as live connections
    // appear, disappear and reorder; fade in on add (Card token), shorter
    // fade out on removal (60% of enter, Exit easing). NOTE for workstream
    // A: ConnectionCard already carries its own animateItem — do not add
    // another at the items() call site.
    SurfaceCard(
        modifier = Modifier.animateItem(
            placementSpec = motionSpring(),
            fadeInSpec = motionSpec(MotionDuration.Card),
            fadeOutSpec = motionSpec(
                MotionDuration.Card * MotionDuration.ExitRatioNumerator / MotionDuration.ExitRatioDenominator,
                MotionEasing.Exit,
            ),
        ),
        compact = true,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.Large), verticalAlignment = Alignment.Top) {
            PackageIcon(item.appKey.takeIf(TrafficLabels::isPackage), size = 36.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${c.host}:${c.port}",
                    color = TextPrimary,
                    // 16sp Bold (was 15sp SemiBold): the host is the
                    // identifying content, so it leads the row at row-title
                    // size and weight (better-layout "Order by importance",
                    // better-typography "Heading sizes descend").
                    fontSize = TypeScale.ListTitle,
                    lineHeight = TypeScale.ListTitleLine,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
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
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                // Live byte counts and durations: tabular digits so the
                // right column does not jitter on every 3s refresh.
                Text("↑ ${formatDataSize(c.up)}", color = TextSecondary, fontSize = TypeScale.Meta, lineHeight = TypeScale.MetaLine, style = tabularNums)
                Text("↓ ${formatDataSize(c.down)}", color = TextSecondary, fontSize = TypeScale.Meta, lineHeight = TypeScale.MetaLine, style = tabularNums)
                Text(formatConnectionAge((c.endMs ?: nowMs) - c.startMs), color = TextSecondary, fontSize = TypeScale.Meta, lineHeight = TypeScale.MetaLine, style = tabularNums)
            }
        }
    }
}

private fun formatConnectionAge(ms: Long): String {
    val seconds = (ms / 1000).coerceAtLeast(0)
    return when {
        seconds < 60 -> "${seconds}s"
        seconds < 3600 -> "${seconds / 60}m ${seconds % 60}s"
        else -> "${seconds / 3600}h ${(seconds % 3600) / 60}m"
    }
}

// ---- traffic --------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.trafficItems(
    summary: TrafficSummary?,
    rangeDays: Int,
    onRange: (Int) -> Unit,
    group: TrafficGroup,
    onGroup: (TrafficGroup) -> Unit,
    onClear: () -> Unit,
) {
    item {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.Medium), verticalArrangement = Arrangement.spacedBy(Spacing.Medium)) {
            ModeChip(text = uiText("今天", "Today", "Сегодня"), selected = rangeDays == 1) { onRange(1) }
            ModeChip(text = uiText("近 7 天", "7 days", "7 дней"), selected = rangeDays == 7) { onRange(7) }
            ModeChip(text = uiText("近 30 天", "30 days", "30 дней"), selected = rangeDays == 30) { onRange(30) }
        }
    }
    if (summary == null) return
    item {
        SurfaceCard {
            Text(uiText("总流量", "Total", "Всего"), color = TextSecondary, fontSize = TypeScale.Meta, lineHeight = TypeScale.MetaLine)
            Text(
                formatDataSize(summary.total.total),
                color = TextPrimary,
                fontSize = TypeScale.LargeMetric,
                lineHeight = TypeScale.LargeMetricLine,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "↑ ${formatDataSize(summary.total.up)}   ↓ ${formatDataSize(summary.total.down)}",
                color = TextSecondary,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
                style = tabularNums,
            )
            // Proxied vs direct: what the bars below are colored by.
            val routes = routeSplit(summary.nodes)
            if (routes.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.Large))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.Large), verticalArrangement = Arrangement.spacedBy(Spacing.XSmall)) {
                    RouteOrder.filter { (routes[it] ?: 0) > 0 }.forEach { route ->
                        RouteLegendItem(route, formatDataSize(routes.getValue(route)))
                    }
                }
            }
            if (summary.daily.size > 1) {
                Spacer(Modifier.height(Spacing.Large))
                DailyBars(summary.daily)
            }
        }
    }
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.Medium)) {
            ModeChip(text = uiText("按应用", "By app", "По приложениям"), selected = group == TrafficGroup.Apps) { onGroup(TrafficGroup.Apps) }
            ModeChip(text = uiText("按节点", "By node", "По узлам"), selected = group == TrafficGroup.Nodes) { onGroup(TrafficGroup.Nodes) }
        }
    }
    val rows = if (group == TrafficGroup.Apps) summary.apps else summary.nodes
    if (rows.isEmpty()) {
        item { NoteBox(text = uiText("这段时间没有记录到流量。只统计经过 VPN 的流量。", "No traffic recorded in this period. Only traffic through the VPN is counted.", "За этот период трафика нет. Учитывается только трафик через VPN.")) }
    } else {
        val max = rows.maxOf { it.second.total }.coerceAtLeast(1)
        item {
            SurfaceCard {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.Large)) {
                    rows.take(50).forEach { (key, count) ->
                        val parts = if (group == TrafficGroup.Apps) {
                            val split = routeSplit(summary.appNodes[key].orEmpty())
                            // Days counted before the split was kept.
                            val rest = count.total - split.values.sum()
                            if (rest > 0) split + (NOT_SPLIT to rest) else split
                        } else {
                            mapOf(TrafficLabels.routeKind(key) to count.total)
                        }
                        TrafficRow(key, count, max, group, parts)
                    }
                }
            }
        }
    }
    item {
        Text(
            text = uiText(
                "只统计经过 VPN 的流量，数据只保存在本机，保留 90 天。",
                "Only traffic through the VPN is counted. The data stays on this phone for 90 days.",
                "Учитывается только трафик через VPN. Данные хранятся на телефоне 90 дней.",
            ),
            color = TextSecondary,
            fontSize = TypeScale.Meta,
            lineHeight = TypeScale.MetaLine,
            modifier = Modifier.padding(horizontal = Spacing.XSmall),
        )
    }
    item {
        TextButton(onClick = onClear) { Text(uiText("清空流量统计", "Clear traffic statistics", "Очистить статистику трафика")) }
    }
}

@Composable
private fun TrafficRow(key: String, count: TrafficCount, max: Long, group: TrafficGroup, parts: Map<String, Long>) {
    val context = LocalContext.current
    val label = remember(key, group) {
        if (group == TrafficGroup.Apps) TrafficLabels.appLabel(context, key) else TrafficLabels.nodeLabel(key)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.Large), verticalAlignment = Alignment.CenterVertically) {
        if (group == TrafficGroup.Apps) PackageIcon(key.takeIf(TrafficLabels::isPackage), size = 32.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    label,
                    color = TextPrimary,
                    // 16sp SemiBold (was 15sp Regular): the app/node name
                    // is the identifying content; the byte total trails at
                    // 13sp (better-layout "Order by importance").
                    fontSize = TypeScale.ListTitle,
                    lineHeight = TypeScale.ListTitleLine,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(formatDataSize(count.total), color = TextSecondary, fontSize = TypeScale.Meta, lineHeight = TypeScale.MetaLine, style = tabularNums)
            }
            if (group == TrafficGroup.Apps) {
                val shown = (RouteOrder + NOT_SPLIT).filter { (parts[it] ?: 0) > 0 }
                if (shown.isNotEmpty()) {
                    val names = shown.associateWith { routeName(it) }
                    Text(
                        shown.joinToString("  ·  ") { "${names.getValue(it)} ${formatDataSize(parts.getValue(it))}" },
                        color = TextSecondary,
                        fontSize = TypeScale.Tiny,
                        lineHeight = TypeScale.TinyLine,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Spacing.Small)
                    .clip(Radius.ExtraSmallShape)
                    .background(ControlSurfaceColor),
            ) {
                // One colored piece per route: proxied, direct, blocked ….
                Row(
                    modifier = Modifier
                        .fillMaxWidth((count.total.toFloat() / max).coerceIn(0.01f, 1f))
                        .fillMaxHeight()
                        .clip(Radius.ExtraSmallShape),
                    horizontalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    (RouteOrder + NOT_SPLIT).forEach { route ->
                        val bytes = parts[route] ?: 0
                        if (bytes > 0) {
                            Box(Modifier.weight(bytes.toFloat()).fillMaxHeight().background(routeColor(route)))
                        }
                    }
                }
            }
        }
    }
}

/** Route kinds ([TrafficLabels.routeKind]) in the order bars and legends show them. */
private val RouteOrder = listOf("proxy", "direct", "block", "quic", "dns", "tailscale")

/** An app's bytes from days counted before the per-app split was kept. */
private const val NOT_SPLIT = "none"

/** Bytes per route kind for a node list. */
private fun routeSplit(nodes: List<Pair<String, TrafficCount>>): Map<String, Long> =
    nodes.groupBy({ TrafficLabels.routeKind(it.first) }, { it.second.total }).mapValues { it.value.sum() }.filterValues { it > 0 }

@Composable
private fun routeColor(route: String): Color = when (route) {
    "proxy" -> Primary
    "direct" -> Success
    "block" -> Error
    "quic" -> Warning
    // P2 wish: RouteDnsColor — no blue token exists in P1.
    "dns" -> Color(0xFF60A5FA)
    "tailscale" -> Secondary
    else -> TextSecondary.copy(alpha = 0.35f)
}

@Composable
private fun routeName(route: String): String = when (route) {
    "proxy" -> uiText("代理", "Proxy", "Прокси")
    "direct" -> uiText("直连", "Direct", "Напрямую")
    "block" -> uiText("拦截", "Blocked", "Заблокировано")
    "quic" -> uiText("QUIC 转 TCP", "QUIC → TCP", "QUIC → TCP")
    "dns" -> "DNS"
    "tailscale" -> "Tailscale"
    else -> uiText("未区分", "Not split", "Без разбивки")
}

@Composable
private fun RouteLegendItem(route: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.Small)) {
        Box(Modifier.size(8.dp).clip(Radius.ExtraSmallShape).background(routeColor(route)))
        Text(routeName(route), color = TextSecondary, fontSize = TypeScale.Meta, lineHeight = TypeScale.MetaLine)
        // Value in its own Text so its digits can be tabular without
        // affecting the label.
        Text(value, color = TextSecondary, fontSize = TypeScale.Meta, lineHeight = TypeScale.MetaLine, style = tabularNums)
    }
}

@Composable
private fun DailyBars(daily: List<Pair<String, TrafficCount>>) {
    val max = daily.maxOf { it.second.total }.coerceAtLeast(1)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(96.dp),
        horizontalArrangement = Arrangement.spacedBy(Spacing.XSmall),
        verticalAlignment = Alignment.Bottom,
    ) {
        daily.forEach { (_, count) ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight((count.total.toFloat() / max).coerceIn(0.02f, 1f))
                    .clip(RoundedCornerShape(topStart = Radius.ExtraSmall, topEnd = Radius.ExtraSmall))
                    .background(if (count.total > 0) Primary else ControlSurfaceColor),
            )
        }
    }
    Row(modifier = Modifier.fillMaxWidth().padding(top = Spacing.XSmall)) {
        Text(daily.first().first.drop(5), color = TextSecondary, fontSize = TypeScale.Tiny, modifier = Modifier.weight(1f))
        Text(daily.last().first.drop(5), color = TextSecondary, fontSize = TypeScale.Tiny)
    }
}
