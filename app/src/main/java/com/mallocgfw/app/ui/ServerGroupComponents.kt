package com.mallocgfw.app.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NightlightRound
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mallocgfw.app.model.ServerGroup
import com.mallocgfw.app.model.ServerNode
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
            items(groups, key = { it.id }) { group ->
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
 * Compact one-row test/locate actions under the chip bar (user feedback
 * 2026-12-04: the subscription chip duplicated the 配置 tab, and the
 * top-bar bolt duplicated these same actions). One row, one height:
 * locate (scrolls to the selected node) + one-tap latency + download
 * test (opens the dialog preset to download). Shown even with a single
 * group — then the chip bar above is hidden and this row is the only
 * row. The top-bar bolt is gone; this row is the single speed-test
 * entry on the page.
 */
@Composable
internal fun NodesActionRow(
    onLocateSelected: () -> Unit,
    locateEnabled: Boolean,
    onTestLatency: () -> Unit,
    onTestDownload: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * F7 (Hiddify HISTORY.md v5.9.9): long-press the "测上下行" pill to
     * open the speed-test settings. Default no-op keeps other call sites
     * compiling; the real caller (ServersScreen, wired in MallocGfwApp)
     * navigates to the Settings page.
     */
    onOpenSpeedTestSettings: () -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
    ) {
        // FlClash b3 locate (was the row-end button beside the chips):
        // scrolls the grid to the selected node; dimmed when the
        // selected node is not in this group.
        CompactIconAction(
            icon = Icons.Rounded.MyLocation,
            tint = TextSecondary,
            contentDescription = uiText("滚动到已选节点", "Scroll to selected node", "К выбранному узлу"),
            onClick = onLocateSelected,
            enabled = locateEnabled,
        )
        NodesActionPill(
            icon = Icons.Rounded.Bolt,
            text = uiText("测延迟", "Test latency", "Задержка"),
            onClick = onTestLatency,
        )
        NodesActionPill(
            icon = Icons.Rounded.Download,
            text = uiText("测上下行", "Test speed", "Скорость"),
            onClick = onTestDownload,
            onLongClick = onOpenSpeedTestSettings,
            onLongClickLabel = uiText("打开测速设置", "Open speed test settings", "Открыть настройки проверки скорости"),
        )
    }
}

/**
 * One action pill: same 40dp height, SurfaceHigh fill and Body SemiBold
 * text as the group chips above, so the row reads as one family. The
 * visible text names the action for TalkBack; the icon is decorative.
 */
@Composable
private fun NodesActionPill(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** F7: long-press action (the "测上下行" pill opens the speed-test
     * settings). Null = tap-only. */
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
) {
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(Radius.PillShape)
            .background(SurfaceHigh)
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        onClick = onClick,
                        onLongClick = onLongClick,
                        onLongClickLabel = onLongClickLabel,
                    )
                } else {
                    Modifier.clickable(onClick = onClick)
                },
            )
            .padding(horizontal = Spacing.Large),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.TightGap),
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = Primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = text,
                color = TextPrimary,
                fontSize = TypeScale.Body,
                lineHeight = TypeScale.BodyLine,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * One node in the grid (FlClash proxies/card.dart ProxyCard, standard
 * type). 2 columns, 86dp tall — FlClash's getItemHeight(standard):
 * 16 + subheadline x2 + footnote + 8 + 4. Top row: Hopoint's round
 * flag (FlClash has none — its flag is emoji in the node name) + name
 * up to 2 lines + the 22dp selected badge. Bottom row: protocol type
 * + latency, right-aligned. Selected is a 1dp Primary border + the
 * badge (the badge is the non-colour signal; the card is not filled).
 * Tapping selects an unselected card and opens the detail of the
 * already-selected one (same as the old list row). The latency slot is
 * tappable to re-test that node (FlClash _DelayText). The download
 * speed is not shown on the card: the status header's download row and
 * the bulk-results panel carry it.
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
    val isStaleLatency = server.latencyMs > 0 &&
        System.currentTimeMillis() - server.latencyTestedAtMs > NodeLatencyStaleAfterMs
    SurfaceCard(
        shape = Radius.LargeShape,
        border = if (selected) BorderStroke(1.dp, Primary) else null,
        contentPadding = PaddingValues(horizontal = Spacing.ContentPadding, vertical = Spacing.Medium),
        modifier = modifier
            .height(86.dp)
            .clip(Radius.LargeShape)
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
                maxLines = 2,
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
        Spacer(modifier = Modifier.height(Spacing.Medium))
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
            // testing "…", fresh number, stale faded number + moon,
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
                when {
                    testing -> LatencyText(latencyMs = server.latencyMs, testing = true, provisional = provisional)
                    server.latencyMs > 0 && !isStaleLatency -> LatencyText(latencyMs = server.latencyMs)
                    server.latencyMs > 0 -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.TightGap),
                    ) {
                        // Hiddify resting state: keep the last latency
                        // at 0.55 alpha + a moon icon beside it.
                        Box(modifier = Modifier.alpha(0.55f)) {
                            LatencyText(latencyMs = server.latencyMs)
                        }
                        Icon(
                            Icons.Rounded.NightlightRound,
                            // Decorative: the faded number is the
                            // information; the moon only marks it stale.
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    server.latencyTestedAtMs > 0L -> Text(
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
                    else -> Icon(
                        Icons.Rounded.Bolt,
                        contentDescription = uiText("测速", "Test latency", "Проверить"),
                        tint = Primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
