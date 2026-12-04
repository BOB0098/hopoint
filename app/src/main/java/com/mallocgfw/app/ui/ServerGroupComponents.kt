package com.mallocgfw.app.ui

import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.draw.rotate
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.animateContentSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.ripple
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.mallocgfw.app.model.ServerGroup
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.model.ServerGroupType
import com.mallocgfw.app.ui.theme.Error
import com.mallocgfw.app.ui.theme.IsLightTheme
import com.mallocgfw.app.ui.theme.Outline
import com.mallocgfw.app.ui.theme.Primary
import com.mallocgfw.app.ui.theme.Secondary
import com.mallocgfw.app.ui.theme.SurfaceLow
import com.mallocgfw.app.ui.theme.TextPrimary
import com.mallocgfw.app.ui.theme.TextSecondary

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun LazyItemScope.GroupSectionCard(
    section: ServerSection,
    expanded: Boolean,
    selectedServerId: String,
    onToggleGroup: () -> Unit,
    onSelectServer: (String) -> Unit,
    onOpenServerDetail: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    latencyTestingIds: Set<String>,
    onTestLatency: (String) -> Unit,
    /** Tests the whole group at once; the caller bounds how many run together. */
    onTestGroupLatency: (List<String>) -> Unit = {},
    onDeleteServer: (ServerNode) -> Unit,
    onDeleteGroup: (ServerGroup) -> Unit,
    refreshing: Boolean,
    onRefreshGroup: () -> Unit,
    onCreateLocalNode: () -> Unit,
    downloadTestingIds: Set<String> = emptySet(),
    /** "3/10" while this group's download test runs, else null. */
    downloadProgress: String? = null,
    onTestGroupDownload: () -> Unit = {},
    onStopGroupDownload: () -> Unit = {},
    // P3 merge wiring: shared-transition scopes + key prefix, forwarded to
    // ServerCard. Null from any other call site. See sharedElementOrSelf
    // in MallocGfwApp.kt.
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    sharedKeyPrefix: String? = null,
) {
    val containsSelectedServer = section.servers.any { it.id == selectedServerId }
    val groupTesting = section.servers.any { latencyTestingIds.contains(it.id) }
    val isLocal = section.group.type == ServerGroupType.Local
    // P3-B: reduced motion is read once here and reused by the per-row enter
    // specs below (they run inside forEachIndexed, so the @Composable
    // isReducedMotion() / motionSpec() calls cannot be made there).
    val reducedMotion = isReducedMotion()
    // The node panel's height glides instead of snapping when rows are
    // added/removed by the search filter. The expand/collapse height itself
    // is already driven by the expandVertically below, so this spec only
    // covers content changes inside the panel. IntSize springs need an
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
    val fastestLatency = section.servers.mapNotNull { it.latencyMs.takeIf { ms -> ms > 0 } }.minOrNull()
    var menuOpen by remember { mutableStateOf(false) }
    // Pressing the header tints the card's whole coloured area (header and the
    // frame round the node panel) instead of a ripple that stops in a straight
    // line where the panel starts.
    val headerInteraction = remember { MutableInteractionSource() }
    val headerPressed by headerInteraction.collectIsPressedAsState()
    val cardColor by animateColorAsState(
        targetValue = if (headerPressed) GroupCardPressedColor else GroupCardColor,
        animationSpec = motionSpec(if (headerPressed) MotionDuration.Press else MotionDuration.Card),
        label = "group-card-press",
    )
    // uiText is @Composable, so it cannot run inside the semantics block
    // below (a plain lambda); resolve it here and pass the plain String in.
    val headerStateDescription = uiText(if (expanded) "已展开" else "已收起", if (expanded) "Expanded" else "Collapsed")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            // P3-B (FLIP): the group card is a lazy item — MainScreens
            // renders it in items(sections, key = group.id). The placement
            // spring glides this card and its siblings when a group expands,
            // when the filter changes the set, or when groups reorder. Fade
            // specs cover insert/delete: enter is the Card token (275ms),
            // exit is 60% of that. NOTE for workstream A: do NOT add a
            // second animateItem at the MainScreens call site.
            .animateItem(
                placementSpec = motionSpring(),
                fadeInSpec = motionSpec(MotionDuration.Card),
                fadeOutSpec = motionSpec(
                    MotionDuration.Card * MotionDuration.ExitRatioNumerator / MotionDuration.ExitRatioDenominator,
                    MotionEasing.Exit,
                ),
            )
            .clip(RoundedCornerShape(CardRadius))
            .background(cardColor),
    ) {
        // Group header: a rounded-square type icon, bold name and a full-width
        // divider set it apart from the round-avatar node rows it contains.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // Expanded state is announced, not just shown by the chevron (2.21).
                .semantics {
                    role = Role.Button
                    stateDescription = headerStateDescription
                }
                .heightIn(min = TouchTarget.Min)
                // Default ripple restored (2.18): the pressed tint below still
                // colours the whole card; the ripple adds the touch feedback.
                .clickable(interactionSource = headerInteraction, onClick = onToggleGroup)
                .padding(start = Spacing.ContentPadding, end = Spacing.TightGap, top = Spacing.ContentPadding, bottom = Spacing.ContentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.ContentPadding),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.ItemGap)) {
                    Text(
                        text = uiText(section.group.name),
                        color = TextPrimary,
                        fontSize = TypeScale.ListTitle,
                        lineHeight = TypeScale.ListTitleLine,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (containsSelectedServer) {
                        Text(
                            text = uiText("使用中", "In use"),
                            color = AccentContentColor,
                            fontSize = TypeScale.Tiny,
                            lineHeight = TypeScale.TinyLine,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier
                                .clip(Radius.SmallShape)
                                .background(Primary)
                                .padding(horizontal = Spacing.Small, vertical = Spacing.TightGap),
                        )
                    }
                }
                Text(
                    text = buildString {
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
                    },
                    color = TextSecondary,
                    fontSize = TypeScale.Tiny,
                    lineHeight = TypeScale.TinyLine,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (section.servers.isNotEmpty()) {
                CompactIconAction(
                    icon = Icons.Rounded.Speed,
                    tint = if (groupTesting) Primary else TextSecondary,
                    onClick = { onTestGroupLatency(section.servers.map { it.id }) },
                    // A collapsed group hides its results, so testing it would
                    // only spend traffic: the icon dims and ignores taps until
                    // the group is expanded.
                    enabled = expanded,
                )
            }
            // Group actions live in a menu, so "delete group" is never a stray
            // tap away from the expand arrow. The menu icons are decorative:
            // each item's text carries its meaning (2.20), and the Delete
            // item's text is Error-coloured as well as its icon, so the
            // danger cue is not colour-on-icon-only.
            Box {
                CompactIconAction(icon = Icons.Rounded.MoreHoriz, tint = TextSecondary, onClick = { menuOpen = true })
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (section.servers.isNotEmpty()) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (downloadProgress != null) uiText("停止下载测速", "Stop download test", "Остановить проверку") else uiText("测下载速度", "Test download speed", "Проверить загрузку"),
                                    color = TextPrimary,
                                )
                            },
                            leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null, tint = Primary) },
                            onClick = {
                                menuOpen = false
                                if (downloadProgress != null) onStopGroupDownload() else onTestGroupDownload()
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
            // The chevron turns over with the panel instead of swapping icons.
            val chevronTurn by animateFloatAsState(
                targetValue = if (expanded) 180f else 0f,
                animationSpec = motionSpring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
                label = "group-chevron",
            )
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                // Decorative: the header semantics carry the expanded state.
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier
                    .padding(end = Spacing.Small)
                    .size(24.dp)
                    .rotate(chevronTurn),
            )
        }

        // The node panel unfolds with a soft spring (a little settle at the end)
        // while fading and growing in from the top; folding away is quicker and
        // without the bounce. Enter fade is MotionDuration.Card (275ms), exit
        // is 60% of that (165ms) (2.16); the IntSize expand/shrink springs
        // keep spring() because motionSpring() has no visibilityThreshold
        // variant for IntSize specs.
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(
                animationSpec = spring(
                    dampingRatio = 0.8f,
                    stiffness = 280f,
                    visibilityThreshold = IntSize.VisibilityThreshold,
                ),
                expandFrom = Alignment.Top,
            ) + fadeIn(animationSpec = motionSpec(MotionDuration.Card)) +
                scaleIn(
                    animationSpec = spring(dampingRatio = 0.8f, stiffness = 280f),
                    initialScale = 0.96f,
                    transformOrigin = TransformOrigin(0.5f, 0f),
                ),
            exit = shrinkVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                    visibilityThreshold = IntSize.VisibilityThreshold,
                ),
                shrinkTowards = Alignment.Top,
            ) + fadeOut(
                animationSpec = motionSpec(
                    MotionDuration.Card * MotionDuration.ExitRatioNumerator / MotionDuration.ExitRatioDenominator,
                    MotionEasing.Exit,
                ),
            ),
        ) {
            // The nodes sit in an inset panel inside the group card.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // P3-B: glides the panel height when the search filter
                    // adds/removes rows inside it (the expand/collapse
                    // height is the expandVertically above, not this).
                    .animateContentSize(animationSpec = panelSizeSpec)
                    .padding(start = Spacing.Medium, end = Spacing.Medium, bottom = Spacing.Medium)
                    .clip(Radius.LargeShape)
                    .background(GroupPanelColor),
            ) {
                if (section.servers.isEmpty()) {
                    // P3-B: the empty-filter state fades in instead of popping.
                    AnimatedVisibility(
                        visible = true,
                        enter = fadeIn(animationSpec = motionSpec(MotionDuration.Card)),
                    ) {
                        Text(
                            text = uiText(
                                if (isLocal) "还没有节点，点 + 新建或导入" else "没有匹配的节点",
                            ),
                            color = TextSecondary,
                            fontSize = TypeScale.Meta,
                            lineHeight = TypeScale.MetaLine,
                            modifier = Modifier.padding(horizontal = Spacing.Medium, vertical = Spacing.ContentPadding),
                        )
                    }
                } else {
                    section.servers.forEachIndexed { index, server ->
                        if (index > 0) GroupDivider(startIndent = 62.dp)
                        // P3-B: rows appearing on expand / filter change fade
                        // + slide a short distance in. Stagger is bounded:
                        // 30ms per child (MotionDuration.StaggerList), capped
                        // at 300ms total, 0 under reduced motion. Exits are
                        // simultaneous and shorter — but a row dropped by the
                        // filter leaves composition immediately, so no exit
                        // animation can run for it; the panel's
                        // animateContentSize + the siblings' animateItem
                        // placement glide cover the removal instead.
                        key(server.id) {
                            val staggerDelay = if (reducedMotion) 0 else (index * MotionDuration.StaggerList).coerceAtMost(300)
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
                                    onClick = { onSelectServer(server.id) },
                                    onOpenDetail = { onOpenServerDetail(server.id) },
                                    onToggleFavorite = { onToggleFavorite(server.id) },
                                    onTestLatency = { onTestLatency(server.id) },
                                    onDelete = null,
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
}
