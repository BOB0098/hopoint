package com.mallocgfw.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mallocgfw.app.model.ServerGroup
import com.mallocgfw.app.model.ServerGroupType
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.ui.theme.Background
import com.mallocgfw.app.ui.theme.Error
import com.mallocgfw.app.ui.theme.Primary
import com.mallocgfw.app.ui.theme.TextPrimary
import com.mallocgfw.app.ui.theme.TextSecondary

/**
 * FlClash-style group header (research pattern 3): group icon + group
 * name + the currently selected node name underneath, a locate button,
 * a test-this-group bolt, an overflow menu and a chevron. The header is
 * emitted as a LazyColumn stickyHeader by ServersScreen, so it stays
 * pinned at the top while its rows scroll — it is NOT a card and has no
 * animateItem (sticky headers cannot glide, and must not).
 *
 * The meta line keeps the old card's facts (node count, subscription
 * refresh state, fastest latency / live test count, download progress,
 * hidden-unsupported count) so collapsing the card loses no information.
 * Download progress ("下载测速 3/10") lives in that meta line and the
 * stop action in the overflow menu, as before.
 */
@Composable
internal fun GroupSectionHeader(
    section: ServerSection,
    expanded: Boolean,
    selectedServerId: String,
    latencyTestingIds: Set<String>,
    refreshing: Boolean,
    /** "3/10" while this group's download test runs, else null. */
    downloadProgress: String?,
    onToggleGroup: () -> Unit,
    onLocateGroup: () -> Unit,
    /** Tests the whole group at once; the caller bounds how many run together. */
    onTestGroupLatency: () -> Unit,
    /** Opens the speed-test dialog scoped to this group's visible nodes. */
    onOpenSpeedTest: () -> Unit,
    onStopGroupDownload: () -> Unit,
    onRefreshGroup: () -> Unit,
    onDeleteGroup: (ServerGroup) -> Unit,
    onCreateLocalNode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedServer = section.servers.firstOrNull { it.id == selectedServerId }
    val groupTesting = section.servers.any { latencyTestingIds.contains(it.id) }
    val isLocal = section.group.type == ServerGroupType.Local
    val fastestLatency = section.servers.mapNotNull { it.latencyMs.takeIf { ms -> ms > 0 } }.minOrNull()
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    // uiText is @Composable, so it cannot run inside the semantics block
    // below (a plain lambda); resolve it here and pass the plain String in.
    val headerStateDescription = uiText(if (expanded) "已展开" else "已收起", if (expanded) "Expanded" else "Collapsed")
    // The chevron turns over with the panel instead of swapping icons.
    val chevronTurn by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = motionSpring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
        label = "group-chevron",
    )
    val metaText = buildString {
        append(uiText("${section.servers.size} 个节点", "${section.servers.size} nodes", "Узлов: ${section.servers.size}"))
        if (section.group.type == ServerGroupType.Subscription) {
            append(" · ")
            append(if (refreshing) uiText("更新中…", "Updating…", "Обновление…") else uiText(section.group.updatedAt))
        }
        if (downloadProgress != null) {
            append(" · ${uiText("下载测速 $downloadProgress", "Download test $downloadProgress", "Проверка загрузки $downloadProgress")}")
        } else {
            val testingNow = section.servers.count { it.id in latencyTestingIds }
            if (testingNow > 0) {
                append(" · ${uiText("测速中 $testingNow", "Testing $testingNow", "Проверка: $testingNow")}")
            } else {
                fastestLatency?.let { append(" · ${uiText("最快", "Fastest")} $it ms") }
            }
        }
        if (section.hiddenUnsupportedNodeCount > 0) {
            append(" · ${uiText("隐藏 ${section.hiddenUnsupportedNodeCount} 个", "${section.hiddenUnsupportedNodeCount} hidden", "скрыто: ${section.hiddenUnsupportedNodeCount}")}")
        }
    }
    // The header paints the page background: it is sticky, so rows scroll
    // underneath it and must not show through.
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Background)
            // Expanded state is announced, not just shown by the chevron (2.21).
            .semantics {
                role = Role.Button
                stateDescription = headerStateDescription
            }
            .heightIn(min = TouchTarget.Min)
            .clickable(onClick = onToggleGroup)
            .padding(start = Spacing.PageMargin, end = Spacing.TightGap, top = Spacing.ContentPadding, bottom = Spacing.ContentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.ContentPadding),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(Radius.MediumShape)
                .background(Primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isLocal) Icons.Rounded.PhoneAndroid else Icons.Rounded.Cloud,
                // Decorative: the group name next to it carries the meaning.
                contentDescription = null,
                tint = AccentContentColor,
                modifier = Modifier.size(IconSize.Standard),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = uiText(section.group.name),
                color = TextPrimary,
                // FlClash callout 16/21 (list.dart _GroupSummary): the
                // group name is one step below the 17sp card title.
                fontSize = TypeScale.ListTitle,
                lineHeight = TypeScale.ListTitleLine,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // FlClash: the selected node name sits under the group name,
            // so the "in use" state reads without opening the group.
            if (selectedServer != null) {
                Text(
                    text = uiText(selectedServer.name),
                    color = Primary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = metaText,
                color = TextSecondary,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
                // Two lines, not one: the tail ("最快 … ms") used
                // to truncate to "最…" at 360dp. Tabular digits so
                // the count/latency never jitter while testing.
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // Locate (FlClash): expands the group if collapsed, then scrolls
        // so this header sticks at the top. Always available.
        CompactIconAction(
            icon = Icons.Rounded.MyLocation,
            tint = TextSecondary,
            onClick = onLocateGroup,
            contentDescription = uiText("定位到已选节点", "Go to selected node", "К выбранному узлу"),
        )
        if (section.servers.isNotEmpty()) {
            CompactIconAction(
                icon = Icons.Rounded.Speed,
                tint = if (groupTesting) Primary else TextSecondary,
                onClick = onTestGroupLatency,
                // A collapsed group hides its results, so testing it would
                // only spend traffic: the icon dims and ignores taps until
                // the group is expanded.
                enabled = expanded,
                contentDescription = uiText("测试本组延迟", "Test this group's latency", "Проверить задержки группы"),
            )
        }
        // Group actions live in a menu, so "delete group" is never a stray
        // tap away from the expand arrow. The menu icons are decorative:
        // each item's text carries its meaning (2.20), and the Delete
        // item's text is Error-coloured as well as its icon, so the
        // danger cue is not colour-on-icon-only.
        Box {
            CompactIconAction(
                icon = Icons.Rounded.MoreHoriz,
                tint = TextSecondary,
                onClick = { menuOpen = true },
                contentDescription = uiText("更多操作", "More actions", "Ещё"),
            )
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                if (downloadProgress != null) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                uiText("停止下载测速", "Stop download test", "Остановить проверку"),
                                color = TextPrimary,
                            )
                        },
                        leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null, tint = Primary) },
                        onClick = {
                            menuOpen = false
                            onStopGroupDownload()
                        },
                    )
                } else {
                    // Speed test (latency and/or download, with size and
                    // scope choice) opens the shared NodesSpeedTestDialog
                    // scoped to this group's visible nodes — it replaces
                    // the old GroupDownloadDialog's scope picker.
                    DropdownMenuItem(
                        text = {
                            Text(
                                uiText("测速", "Test nodes", "Проверить узлы"),
                                color = TextPrimary,
                            )
                        },
                        leadingIcon = { Icon(Icons.Rounded.Speed, contentDescription = null, tint = Primary) },
                        onClick = {
                            menuOpen = false
                            onOpenSpeedTest()
                        },
                    )
                }
                if (isLocal) {
                    DropdownMenuItem(
                        text = { Text(uiText("新建节点"), color = TextPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, tint = Primary) },
                        onClick = {
                            menuOpen = false
                            onCreateLocalNode()
                        },
                    )
                } else {
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (refreshing) uiText("更新中…", "Updating…", "Обновление…") else uiText("更新订阅", "Update subscription", "Обновить подписку"),
                                color = if (refreshing) TextSecondary else TextPrimary,
                            )
                        },
                        leadingIcon = { Icon(Icons.Rounded.Sync, contentDescription = null, tint = if (refreshing) TextSecondary else Primary) },
                        enabled = !refreshing,
                        onClick = {
                            menuOpen = false
                            onRefreshGroup()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(uiText("删除订阅组"), color = Error) },
                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = Error) },
                        onClick = {
                            menuOpen = false
                            onDeleteGroup(section.group)
                        },
                    )
                }
            }
        }
        Icon(
            imageVector = Icons.Rounded.ExpandMore,
            // Decorative: the header semantics carry the expanded state.
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier
                .padding(end = Spacing.Small)
                .size(24.dp)
                // P4-W1: chevronTurn is an animateFloatAsState value; the
                // old .rotate(value) read it in Composition and
                // recomposed the whole header on every frame of the
                // 200ms turn. The graphicsLayer lambda reads it in the
                // Draw phase only (.rotate is graphicsLayer-based,
                // identical visually).
                .graphicsLayer { rotationZ = chevronTurn },
        )
    }
}

/**
 * One section's rows: a flat Column under its sticky header (no card, no
 * inset panel — FlClash list view). [servers] is the section's visible
 * rows after the local filters/sort; the caller passes the already-sorted
 * list. The outer AnimatedVisibility is the expand/collapse (the rows
 * item always exists in the LazyColumn, so section indices stay stable
 * whether a group is open or shut — locate depends on that).
 *
 * P3: per-row stagger enter is kept (30ms per child, capped at 300ms,
 * 0 under reduced motion); the section item's animateItem placement
 * glide lives on the `modifier` the caller passes (ServersScreen puts
 * the animateItem specs there), not here.
 * P4-W1: the stagger is gated to the first expansion ([playStagger] /
 * [onStaggerPlayed], owned by ServersScreen) — without it the rows
 * replayed the stagger every time the section scrolled out of the lazy
 * viewport and back in.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun GroupSectionRows(
    section: ServerSection,
    servers: List<ServerNode>,
    expanded: Boolean,
    selectedServerId: String,
    latencyTestingIds: Set<String>,
    onSelectServer: (String) -> Unit,
    onOpenServerDetail: (String) -> Unit,
    onTestLatency: (String) -> Unit,
    downloadTestingIds: Set<String> = emptySet(),
    // P3 merge wiring: shared-transition scopes + key prefix, forwarded to
    // ServerCard. Null from any other call site. See sharedElementOrSelf
    // in MallocGfwApp.kt.
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    sharedKeyPrefix: String? = null,
    // P4-W1: stagger gate (P3 known issue). True only until the first
    // expansion has composed; ServersScreen owns the played flag because
    // this scope is disposed when the section scrolls out of the viewport.
    playStagger: Boolean = true,
    onStaggerPlayed: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val isLocal = section.group.type == ServerGroupType.Local
    // P3-B: reduced motion is read once here and reused by the per-row enter
    // specs below (they run inside forEachIndexed, so the @Composable
    // isReducedMotion() / motionSpec() calls cannot be made there).
    val reducedMotion = isReducedMotion()
    // P4-W1: mark the stagger played as soon as the first expansion has
    // composed. The enter transition already captured its specs at
    // creation (the target stays visible), so this state write — which
    // recomposes this item with playStagger=false — cannot restart the
    // running enter. Later compositions (viewport re-entry, filter
    // changes) then enter with zero stagger instead of replaying it.
    if (expanded && playStagger) {
        SideEffect { onStaggerPlayed() }
    }
    // The rows' height glides instead of snapping when rows are
    // added/removed by the search filter. The expand/collapse height itself
    // is already driven by the expandVertically below, so this spec only
    // covers content changes inside the list. IntSize springs need an
    // explicit visibilityThreshold (motionSpring has no such variant), hence
    // the raw spring() here with a snap() branch under reduced motion.
    val panelSizeSpec: FiniteAnimationSpec<IntSize> = if (reducedMotion) {
        snap()
    } else {
        spring(
            dampingRatio = 0.8f,
            stiffness = Spring.StiffnessMediumLow,
            visibilityThreshold = IntSize.VisibilityThreshold,
        )
    }
    // The expand/scale/shrink springs below are raw spring() specs:
    // unlike the fades (motionSpec) they did NOT collapse under reduced
    // motion, so a group still unfolded with a settle while everything
    // else went instant. Under reduced motion they snap.
    val expandSpec: FiniteAnimationSpec<IntSize> = if (reducedMotion) {
        snap()
    } else {
        spring(
            dampingRatio = 0.8f,
            stiffness = 280f,
            visibilityThreshold = IntSize.VisibilityThreshold,
        )
    }
    val scaleSpec: FiniteAnimationSpec<Float> = if (reducedMotion) {
        snap()
    } else {
        spring(dampingRatio = 0.8f, stiffness = 280f)
    }
    val shrinkSpec: FiniteAnimationSpec<IntSize> = if (reducedMotion) {
        snap()
    } else {
        spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
            visibilityThreshold = IntSize.VisibilityThreshold,
        )
    }
    // The node list unfolds with a soft spring (a little settle at the end)
    // while fading and growing in from the top; folding away is quicker and
    // without the bounce. Enter fade is MotionDuration.Card (275ms), exit
    // is 60% of that (165ms) (2.16); the IntSize expand/shrink springs
    // keep spring() because motionSpring() has no visibilityThreshold
    // variant for IntSize specs.
    AnimatedVisibility(
        visible = expanded,
        enter = expandVertically(
            animationSpec = expandSpec,
            expandFrom = Alignment.Top,
        ) + fadeIn(animationSpec = motionSpec(MotionDuration.Card)) +
            scaleIn(
                animationSpec = scaleSpec,
                initialScale = 0.96f,
                transformOrigin = TransformOrigin(0.5f, 0f),
            ),
        exit = shrinkVertically(
            animationSpec = shrinkSpec,
            shrinkTowards = Alignment.Top,
        ) + fadeOut(
            animationSpec = motionSpec(
                MotionDuration.Card * MotionDuration.ExitRatioNumerator / MotionDuration.ExitRatioDenominator,
                MotionEasing.Exit,
            ),
        ),
        modifier = modifier,
    ) {
        // Flat rows, grouped by 4dp of space, not by hairline dividers
        // and not by a card: the sticky header above is the grouping.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // P3-B: glides the list height when the search filter
                // adds/removes rows inside it (the expand/collapse
                // height is the expandVertically above, not this).
                .animateContentSize(animationSpec = panelSizeSpec),
            verticalArrangement = Arrangement.spacedBy(Spacing.XSmall),
        ) {
            if (servers.isEmpty()) {
                // P3-B: the empty-group state fades in instead of popping.
                AnimatedVisibility(
                    visible = true,
                    enter = fadeIn(animationSpec = motionSpec(MotionDuration.Card)),
                ) {
                    Text(
                        text = uiText(
                            if (isLocal) "还没有节点，点 + 新建或导入" else "没有匹配的节点",
                        ),
                        color = TextSecondary,
                        fontSize = TypeScale.Body,
                        lineHeight = TypeScale.BodyLine,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = Spacing.Medium, vertical = Spacing.XLarge),
                    )
                }
            } else {
                servers.forEachIndexed { index, server ->
                    // P3-B: rows appearing on expand / filter change fade
                    // + slide a short distance in. Stagger is bounded:
                    // 30ms per child (MotionDuration.StaggerList), capped
                    // at 300ms total, 0 under reduced motion. Exits are
                    // simultaneous and shorter — but a row dropped by the
                    // filter leaves composition immediately, so no exit
                    // animation can run for it; the list's
                    // animateContentSize + the siblings' animateItem
                    // placement glide cover the removal instead.
                    // P4-W1: the stagger runs on the first expansion only
                    // (playStagger, set false by the SideEffect above once
                    // that expansion has composed). Without the gate, rows
                    // scrolled out of the lazy viewport and back in
                    // re-entered composition and replayed the stagger.
                    key(server.id) {
                        val staggerDelay = if (reducedMotion || !playStagger) 0 else (index * MotionDuration.StaggerList).coerceAtMost(300)
                        val rowEnterDuration = if (reducedMotion) 0 else MotionDuration.Card
                        AnimatedVisibility(
                            visible = true,
                            enter = fadeIn(
                                animationSpec = tween(durationMillis = rowEnterDuration, delayMillis = staggerDelay, easing = MotionEasing.Enter),
                            ) + slideInVertically(
                                animationSpec = tween(durationMillis = rowEnterDuration, delayMillis = staggerDelay, easing = MotionEasing.Enter),
                                initialOffsetY = { it / 8 },
                            ),
                        ) {
                            ServerCard(
                                server = server,
                                selected = selectedServerId == server.id,
                                latencyTesting = latencyTestingIds.contains(server.id),
                                // Tap selects; tapping the already-selected
                                // row opens its detail (the chevron that
                                // used to do that is gone); there is no
                                // long-press anymore — favourite lives on
                                // the detail screen.
                                onClick = {
                                    if (selectedServerId == server.id) onOpenServerDetail(server.id) else onSelectServer(server.id)
                                },
                                onTestLatency = { onTestLatency(server.id) },
                                downloadTesting = downloadTestingIds.contains(server.id),
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = animatedVisibilityScope,
                                sharedKeyPrefix = sharedKeyPrefix,
                            )
                        }
                    }
                }
            }
        }
    }
}
