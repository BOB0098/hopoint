package com.mallocgfw.app.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mallocgfw.app.model.DOWNLOAD_FAILED
import com.mallocgfw.app.model.ServerGroup
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.model.measurementAgeMs
import com.mallocgfw.app.ui.theme.Error
import com.mallocgfw.app.ui.theme.Primary
import com.mallocgfw.app.ui.theme.SurfaceHigh
import com.mallocgfw.app.ui.theme.TextPrimary
import com.mallocgfw.app.ui.theme.TextSecondary

/**
 * Nodes page, FlClash proxies tab: a chip bar + a single-group grid.
 * The collapsible group sections (GroupSectionHeader / GroupSectionRows)
 * were deleted 2026-12-04 — the chip bar is the only group switcher now,
 * and the grid shows one group at a time. Metrics are FlClash's
 * (lib/views/proxies/group_tabs.dart + card.dart + common.dart, v0.9.5),
 * rendered in Hopoint's tokens: chip inset 16 / spacing 8 / side
 * padding 16, grid spacing 8 both axes, standard card 86dp.
 */

/**
 * The subscription-group chips over the nodes grid (FlClash
 * group_tabs.dart GroupTabs). Tapping a chip switches group only — never
 * the configuration. The selected chip is a solid Primary pill with
 * onPrimary text; the rest are SurfaceHigh with TextSecondary text.
 * The selected chip is auto-centered (FlClash _reveal: jump on first
 * layout, animate on later switches); when the strip can scroll, a
 * chevron lists every group with a check on the current one — the
 * chevron is the scroll hint. There is no trailing-edge fade: the
 * DstIn fade drew a solid black bar on light theme on a real phone
 * (user feedback 2026-12-04).
 */
@Composable
internal fun GroupChipBar(
    groups: List<ServerGroup>,
    currentGroupId: String,
    onSelectGroup: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val index = groups.indexOfFirst { it.id == currentGroupId }.coerceAtLeast(0)
    val listState = rememberLazyListState()
    var moreOpen by rememberSaveable { mutableStateOf(false) }
    var firstReveal by remember { mutableStateOf(true) }
    LaunchedEffect(currentGroupId) {
        if (groups.isEmpty()) return@LaunchedEffect
        listState.scrollToItem(index)
        val info = listState.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == index } ?: return@LaunchedEffect
        val viewport = info.viewportEndOffset - info.viewportStartOffset
        val centerOffset = (viewport - item.size) / 2
        if (centerOffset <= 0) return@LaunchedEffect
        if (firstReveal) {
            firstReveal = false
            listState.scrollToItem(index, scrollOffset = -centerOffset)
        } else {
            listState.animateScrollToItem(index, scrollOffset = -centerOffset)
        }
    }
    // The chevron only shows when the strip can scroll at all.
    val canScroll = listState.canScrollForward || listState.canScrollBackward
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LazyRow(
            state = listState,
            modifier = Modifier
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
            contentPadding = PaddingValues(
                start = Spacing.XLarge,
                end = if (canScroll) 0.dp else Spacing.XLarge,
            ),
        ) {
            items(groups, key = { it.id }, contentType = { "group" }) { group ->
                val selected = group.id == currentGroupId
                Box(
                    modifier = Modifier
                        .height(40.dp)
                        // A very long group name must not push every other
                        // chip off-screen: FlClash caps chip width at its
                        // popup label width; 200dp is Hopoint's cap.
                        .widthIn(max = 200.dp)
                        .clip(Radius.PillShape)
                        .background(if (selected) Primary else SurfaceHigh)
                        .clickable(onClick = { onSelectGroup(group.id) })
                        .padding(horizontal = Spacing.XLarge),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = group.name,
                        color = if (selected) AccentContentColor else TextSecondary,
                        fontSize = TypeScale.Body,
                        lineHeight = TypeScale.BodyLine,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (canScroll) {
            Box(modifier = Modifier.padding(start = Spacing.Medium)) {
                CompactIconAction(
                    icon = Icons.Rounded.KeyboardArrowDown,
                    tint = TextSecondary,
                    contentDescription = uiText("全部的分组", "All groups", "Все группы"),
                    onClick = { moreOpen = true },
                )
                DropdownMenu(
                    expanded = moreOpen,
                    onDismissRequest = { moreOpen = false },
                    // b8 (FlClash group_tabs.dart:149 maxVisibleItems: 7):
                    // the overflow menu shows at most 7 groups; with more
                    // groups it scrolls internally (DropdownMenu content
                    // is vertically scrollable) instead of filling the
                    // screen. 7 rows x 48dp (DropdownMenuItem min height).
                    modifier = Modifier.heightIn(max = 336.dp),
                ) {
                    groups.forEach { group ->
                        DropdownMenuItem(
                            text = { Text(group.name) },
                            leadingIcon = if (group.id == currentGroupId) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, tint = Primary) }
                            } else {
                                null
                            },
                            onClick = { moreOpen = false; onSelectGroup(group.id) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * One node in the grid (FlClash proxies/card.dart ProxyCard, standard
 * type). 2 columns. Top row: Hopoint's round flag (FlClash has none —
 * its flag is emoji in the node name) + name up to 2 lines + the 22dp
 * selected badge. Bottom row: protocol type + latency, right-aligned.
 *
 * Phase 2 (DESIGN.md §3.4; layout audit: 网格卡高度不齐、卡内信息稀疏):
 * every card is the same fixed height — the old min-86dp card grew by
 * one line only on cards with a measured download rate, so a row of
 * the grid mixed two heights. Under protocol + latency the card now
 * always carries two small lines: a meta line (security / transport,
 * e.g. "TLS · WS", from fields the engine already stores) and a
 * download line (the measured rate + when it was measured, or the
 * failure label). Both lines keep their slot when there is nothing to
 * show, so heights never depend on test state; nothing is fabricated —
 * an untested node shows an empty download slot, never a 0, and there
 * is no upload number anywhere (the engine has no upload test).
 * Selected is a 1dp Primary border + the badge (the badge is the
 * non-colour signal; the card is not filled).
 * Tapping selects an unselected card and opens the detail of the
 * already-selected one (same as the old list row). The latency slot is
 * tappable to re-test that node (FlClash _DelayText).
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun ServerGridCard(
    server: ServerNode,
    selected: Boolean,
    testing: Boolean,
    /** S3: the probe has run 1 s without answering yet. */
    provisional: Boolean = false,
    onSelect: () -> Unit,
    onOpenDetail: () -> Unit,
    onTestLatency: () -> Unit,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    sharedKeyPrefix: String? = null,
    modifier: Modifier = Modifier,
) {
    // The avatar already shows a leading flag; don't repeat it in the name.
    val flag = leadingFlagEmoji(server.name)
    val displayName = flag?.let { server.name.removePrefix(it).trimStart() }?.ifBlank { null } ?: server.name
    // G + single-source latency (2026-12-06): the display state comes
    // from the ONE shared decision (latencyDisplayState, model layer) —
    // the same function Home's hero and the manual-nodes row classify
    // through, so a value/failure/stamp can never read differently on
    // two surfaces. With the last good value preserved across failures,
    // a node whose latest attempt failed (latencyError set) reads as
    // Stale: the faded number + clock, never fresh-looking, never "--".
    val latencyState = com.mallocgfw.app.model.latencyDisplayState(
        latencyMs = server.latencyMs,
        latencyError = server.latencyError,
        latencyTestedAtMs = server.latencyTestedAtMs,
        testing = testing,
        nowMs = System.currentTimeMillis(),
    )
    SurfaceCard(
        // Cards on the 8dp tier (DESIGN.md §3.3, phase 2 radius consolidation).
        shape = Radius.MediumShape,
        border = if (selected) BorderStroke(1.dp, Primary) else null,
        contentPadding = PaddingValues(horizontal = Spacing.ContentPadding, vertical = Spacing.XSmall),
        modifier = modifier
            // Fixed height: every card in the grid is the same height
            // whether or not it carries test results.
            // F compact (2026-12-06, user: "卡片太大了留白有点多"):
            // 100 = 4+4 card padding + 28 name row (avatar; the name is
            // ONE line now, ellipsised — a 2-line name was pure air on
            // short names and still truncated on long ones) + 6 gap
            // + 21 protocol/latency row + 2+15 meta line + 2+15
            // download line, rounded up 3 for font-metric slack.
            // No information was dropped: flag, name, protocol,
            // latency, security/transport and download all keep a slot.
            .height(100.dp)
            .clip(Radius.MediumShape)
            // TalkBack action label: tap selects an unselected card and
            // opens the detail of the already-selected one; the label
            // says which (same as the old list row).
            .clickable(
                onClickLabel = if (selected) {
                    uiText("打开详情", "Open details", "Открыть")
                } else {
                    uiText("选择节点", "Select node", "Выбрать узел")
                },
                onClick = { if (selected) onOpenDetail() else onSelect() },
            )
            .semantics { this.selected = selected },
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(Spacing.TightGap),
        ) {
            Box(
                modifier = Modifier.sharedElementOrSelf(
                    key = sharedKeyPrefix?.let { "node-avatar-$it-${server.id}" },
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                ),
            ) {
                NodeAvatar(server = server, size = 28.dp)
            }
            // Name one step down (Body 15sp -> Meta 13sp, user feedback
            // 2026-12-04: names like "日本 4|@ripaojiedian" wrapped and
            // still truncated in the small card). Still max 2 lines +
            // ellipsis, and the full name is never edited — only the
            // size changes; flag, protocol and latency are untouched.
            Text(
                text = displayName,
                color = TextPrimary,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
                fontWeight = FontWeight.SemiBold,
                // F: one line + ellipsis. Long names (e.g.
                // "[www.v2nodes.com] ss-…") truncate inside the name's
                // weighted slot — they can neither push the latency
                // slot (a sibling row) nor stretch the card.
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                // P3-A: name side of the shared pair ("node-<prefix>-<id>").
                modifier = Modifier
                    .weight(1f)
                    .sharedElementOrSelf(
                        key = sharedKeyPrefix?.let { "node-$it-${server.id}" },
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                    ),
            )
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Check,
                        // Decorative: the border + the semantics selected
                        // flag already mark the card as selected.
                        contentDescription = null,
                        tint = AccentContentColor,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(Spacing.Small))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = protocolDisplayName(server.protocol),
                color = TextSecondary,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // Latency states (same as the old list row, compact):
            // testing "…", fresh number, stale faded number + clock,
            // failed red "失败", untested bolt (FlClash _DelayText).
            // The whole slot taps through to re-test the node.
            Box(
                modifier = Modifier
                    .clickable(
                        onClickLabel = uiText("测试延迟", "Test latency", "Проверить задержку"),
                        onClick = onTestLatency,
                    )
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                when (latencyState) {
                    com.mallocgfw.app.model.LatencyDisplayState.Testing -> LatencyText(latencyMs = server.latencyMs, testing = true, provisional = provisional)
                    com.mallocgfw.app.model.LatencyDisplayState.Fresh -> LatencyText(latencyMs = server.latencyMs)
                    com.mallocgfw.app.model.LatencyDisplayState.Stale -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.TightGap),
                    ) {
                        // Hiddify resting state: keep the last latency
                        // at 0.55 alpha + a clock icon beside it.
                        Box(modifier = Modifier.alpha(0.55f)) {
                            LatencyText(latencyMs = server.latencyMs)
                        }
                        Icon(
                            Icons.Rounded.Schedule,
                            // Decorative: the faded number is the
                            // information; the clock only marks it stale.
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    com.mallocgfw.app.model.LatencyDisplayState.Failed -> Text(
                        // F3: the stored probe reason in human words
                        // ("超时" / "握手被拒" / "DNS 失败"), not bare "失败".
                        text = latencyFailureShortLabel(server.latencyError),
                        color = Error,
                        fontSize = TypeScale.Meta,
                        lineHeight = TypeScale.MetaLine,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    com.mallocgfw.app.model.LatencyDisplayState.Untested -> Icon(
                        Icons.Rounded.Bolt,
                        contentDescription = uiText("测速", "Test latency", "Проверить"),
                        tint = Primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        // Meta line: security / transport the engine already stored
        // (e.g. "TLS · WS"). Blank fields drop out; a node with neither
        // falls back to its region code, and a node with nothing at all
        // keeps the slot empty (a single space — the line height is
        // what reserves the slot, not the glyphs).
        val securityLabel = when (server.security.lowercase()) {
            "", "none" -> null
            "tls" -> "TLS"
            "reality" -> "REALITY"
            else -> server.security
        }
        val transportLabel = when (server.transport.lowercase()) {
            "" -> null
            "tcp" -> "TCP"
            "ws" -> "WS"
            "grpc" -> "gRPC"
            else -> server.transport.uppercase()
        }
        val metaText = listOfNotNull(securityLabel, transportLabel)
            .joinToString(" · ")
            .ifBlank { server.region }
        Text(
            text = metaText.ifBlank { " " },
            color = TextSecondary,
            fontSize = TypeScale.Tiny,
            lineHeight = TypeScale.TinyLine,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
        // Download line: the measured rate + when it was measured
        // (user feedback 2026-12-04: the results panel is gone, the
        // card carries the number). Only real measurements render:
        // untested is 0 (empty slot), a failed test is DOWNLOAD_FAILED
        // (-1) and shows the failure label — never a fabricated 0.
        val downloadText = when {
            server.downloadBps > 0L -> {
                val measuredWhen = if (server.downloadTestedAtMs > 0L) {
                    formatRelativeSyncTime(server.downloadTestedAtMs, "", System.currentTimeMillis())
                } else {
                    ""
                }
                listOf("↓ ${formatRate(server.downloadBps)}", measuredWhen)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
            }
            server.downloadBps == DOWNLOAD_FAILED ->
                uiText("↓ 测速失败", "↓ Test failed", "↓ Ошибка теста")
            else -> " "
        }
        Text(
            text = downloadText,
            color = TextSecondary,
            fontSize = TypeScale.Tiny,
            lineHeight = TypeScale.TinyLine,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
