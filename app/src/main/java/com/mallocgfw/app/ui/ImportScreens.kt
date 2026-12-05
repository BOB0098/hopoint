package com.mallocgfw.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.mallocgfw.app.model.ImportPreview
import com.mallocgfw.app.model.ServerGroupType
import com.mallocgfw.app.model.SubscriptionItem
import com.mallocgfw.app.model.SubscriptionUsage
import com.mallocgfw.app.ui.theme.Error
import com.mallocgfw.app.ui.theme.Primary
import com.mallocgfw.app.ui.theme.Success
import com.mallocgfw.app.ui.theme.SurfaceHigh
import com.mallocgfw.app.ui.theme.SurfaceLow
import com.mallocgfw.app.ui.theme.TextPrimary
import com.mallocgfw.app.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlin.math.min

/** Tabular figures for live-changing values (better-typography). */
private val tabularNums = TextStyle(fontFeatureSettings = "tnum")

@Composable
internal fun ImportScreen(
    padding: PaddingValues,
    input: String,
    recentImports: List<String>,
    importInFlight: Boolean,
    errorMessage: String?,
    onInputChange: (String) -> Unit,
    onOpenFile: () -> Unit,
    onOpenConfirm: () -> Unit,
) {
    // P3-B: read once for the per-row enter specs below (they run inside
    // forEachIndexed, so the @Composable isReducedMotion() / motionSpec()
    // calls cannot be made there).
    val reducedMotion = isReducedMotion()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = rememberRetainedLazyListState(),
        contentPadding = mainScreenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.SectionGap),
    ) {
        item {
            // Section label (13sp semibold) over the input card, the same
            // label + card pattern Settings screens use — the tab's first
            // element is no longer a bare card.
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.Medium)) {
                SectionLabel("粘贴链接")
                SurfaceCard {
                    OutlinedTextField(
                        value = input,
                        onValueChange = onInputChange,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = compactInputTextStyle(),
                        minLines = 4,
                        maxLines = 8,
                        placeholder = { CompactInputPlaceholder("粘贴订阅链接或节点链接（vless:// ss:// …）") },
                        shape = Radius.MediumShape,
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SurfaceLow,
                            unfocusedContainerColor = SurfaceLow,
                            focusedBorderColor = Primary.copy(alpha = 0.5f),
                            unfocusedBorderColor = Color.Transparent,
                            cursorColor = Primary,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                        ),
                    )
                    if (errorMessage != null) {
                        Text(
                            text = errorMessage,
                            color = Error,
                            fontSize = TypeScale.Meta,
                            lineHeight = TypeScale.MetaLine,
                            modifier = Modifier.padding(top = Spacing.Medium),
                        )
                    }
                    Spacer(modifier = Modifier.height(Spacing.ContentPadding))
                    CompactButtonRow(
                        primaryText = if (importInFlight) "正在解析…" else "解析",
                        onPrimary = onOpenConfirm,
                        primaryEnabled = !importInFlight && input.isNotBlank(),
                        secondaryText = "从文件导入",
                        onSecondary = onOpenFile,
                    )
                }
            }
        }
        // Manual nodes moved to Settings → 高级 → 手动节点 (user decision
        // 2026-12-04): the "手动添加节点" row used to live here, but it is
        // the same trap as the removed Nodes empty-state button — a novice
        // pasting a subscription link into the manual form gets one bogus
        // node instead of the subscription. One manual-add entry point
        // remains: the + button on the manual-nodes screen in Settings.
        // This page keeps paste-link (subscriptions + node links) and file
        // import; pasted single-node links still land in Local and are
        // managed from Settings afterwards.
        if (recentImports.isNotEmpty()) {
            item { SectionLabel("最近导入") }
            item {
                GroupedCard {
                    recentImports.forEachIndexed { index, item ->
                        if (index > 0) GroupDivider(startIndent = 58.dp)
                        // P3-B: a freshly imported entry fades + slides a
                        // short distance in (low-frequency, important action).
                        // No stagger: these rows are few and appear together.
                        AnimatedVisibility(
                            visible = true,
                            enter = fadeIn(
                                animationSpec = tween(durationMillis = if (reducedMotion) 0 else MotionDuration.Card, easing = MotionEasing.Enter),
                            ) + slideInVertically(
                                animationSpec = tween(durationMillis = if (reducedMotion) 0 else MotionDuration.Card, easing = MotionEasing.Enter),
                                initialOffsetY = { it / 8 },
                            ),
                        ) {
                            ListRow(title = item, icon = Icons.Rounded.Inventory2)
                        }
                    }
                }
            }
        }
    }
}

/**
 * T3-6 (2026-12-05): the "enable auto-update" pill on the import
 * confirmation page must reflect whether this subscription actually
 * auto-updates — not merely whether a subscription object exists. A file
 * import and a one-time snapshot link both build a SubscriptionItem with
 * autoUpdate=false, so the old `preview?.subscription != null` check
 * showed the pill ON for imports that will never update.
 */
internal fun importAutoUpdateChecked(subscription: SubscriptionItem?): Boolean {
    return subscription?.autoUpdate == true
}

@Composable
internal fun ConfirmImportScreen(
    padding: PaddingValues,
    preview: ImportPreview?,
    onConfirm: () -> Unit,
    onImportOnly: () -> Unit,
) {
    val isLocalImport = preview?.group?.type == ServerGroupType.Local
    val localNode = preview?.nodes?.firstOrNull()
    val isBatchLocalImport = isLocalImport && (preview?.nodes?.size ?: 0) > 1
    val localNodeCount = preview?.nodes?.count { !it.hiddenUnsupported } ?: 0
    // T3-6: the pill and the info row below must use this, not merely
    // "a subscription exists" — a file import / one-time link never updates.
    val subscriptionAutoUpdate = importAutoUpdateChecked(preview?.subscription)
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = rememberRetainedLazyListState(),
        contentPadding = screenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.SectionGap),
    ) {
        item {
            AppTopBar(title = "导入确认", subtitle = "配置导入", onBack = onImportOnly)
        }
        item {
            ScreenHeader(
                title = if (isLocalImport) "准备导入本地节点" else "准备导入订阅",
                subtitle = preview?.summary ?: "请返回导入页先输入有效的订阅链接或单节点 URL。",
            )
        }
        item {
            SurfaceCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.ContentPadding),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
                        Eyebrow(if (isLocalImport) "当前导入节点" else "订阅名称")
                        Text(
                            text = if (isBatchLocalImport) {
                                uiText("$localNodeCount 个节点", "$localNodeCount nodes", "Узлов: $localNodeCount")
                            } else if (isLocalImport) {
                                localNode?.name?.let { uiText(it) } ?: uiText("暂无可导入数据")
                            } else {
                                preview?.group?.name?.let { uiText(it) } ?: uiText("暂无可导入数据")
                            },
                            // 20sp ExtraBold (was 17sp): the import subject
                            // is the most important content on this screen
                            // and now reads a full step above the 16sp
                            // setting rows below it.
                            fontSize = TypeScale.SectionTitle,
                            lineHeight = TypeScale.SectionTitleLine,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    StatusPill(
                        text = if (preview == null) "待输入" else "检测完成",
                        color = Primary,
                        background = Primary.copy(alpha = 0.14f),
                    )
                }
                Spacer(modifier = Modifier.height(Spacing.XLarge))
                TwoColumnInfoGrid(
                    items = buildList {
                        if (isBatchLocalImport) {
                            add("节点数量" to uiText("$localNodeCount 个节点", "$localNodeCount nodes", "Узлов: $localNodeCount"))
                            if ((preview?.hiddenUnsupportedNodeCount ?: 0) > 0) {
                                add("已隐藏节点" to uiText("已隐藏 ${preview?.hiddenUnsupportedNodeCount ?: 0} 个", "${preview?.hiddenUnsupportedNodeCount ?: 0} hidden", "Скрыто: ${preview?.hiddenUnsupportedNodeCount ?: 0}"))
                            }
                            add("目标分组" to (preview?.group?.name?.let { uiText(it) } ?: "Local"))
                        } else if (isLocalImport) {
                            add("协议" to (localNode?.protocol ?: "--"))
                            add("地址" to (localNode?.address ?: "--"))
                            add("端口" to (localNode?.port ?: "--"))
                            add("传输" to (localNode?.transport?.let { uiText(it) } ?: "--"))
                            add("安全" to (localNode?.security?.let { uiText(it) } ?: "--"))
                            add("目标分组" to (preview?.group?.name?.let { uiText(it) } ?: "Local"))
                        } else {
                            add("节点数量" to uiText("${preview?.nodes?.size ?: 0} 个节点", "${preview?.nodes?.size ?: 0} nodes", "Узлов: ${preview?.nodes?.size ?: 0}"))
                            if ((preview?.hiddenUnsupportedNodeCount ?: 0) > 0) {
                                add("已隐藏节点" to uiText("已隐藏 ${preview?.hiddenUnsupportedNodeCount ?: 0} 个", "${preview?.hiddenUnsupportedNodeCount ?: 0} hidden", "Скрыто: ${preview?.hiddenUnsupportedNodeCount ?: 0}"))
                            }
                            add("更新时间" to (preview?.group?.updatedAt?.let { uiText(it) } ?: "--"))
                            add("导入类型" to uiText("订阅"))
                            add("自动更新" to if (preview?.subscription == null) uiText("不适用") else if (subscriptionAutoUpdate) uiText("可开启") else uiText("不自动更新", "No auto-update", "Без автообновления"))
                        }
                    },
                    compact = isLocalImport,
                )
            }
        }
        if (!isLocalImport) {
            item {
                SurfaceCard {
                    SettingRow(title = "覆盖同来源节点", subtitle = "替换同 group 旧节点。", checked = true)
                    Spacer(modifier = Modifier.height(Spacing.ContentPadding))
                    SettingRow(title = "启用自动更新", subtitle = if (preview?.subscription == null) "不适用。" else if (subscriptionAutoUpdate) "订阅链接可用。" else "不自动更新。", checked = subscriptionAutoUpdate)
                }
            }
        }
        item {
            ButtonRow(
                primaryText = if (preview == null) "返回导入页" else "导入",
                onPrimary = if (preview == null) onImportOnly else onConfirm,
                secondaryText = "取消",
                onSecondary = onImportOnly,
            )
        }
    }
}

/**
 * Traffic and expiry the provider reported with the subscription
 * (`subscription-userinfo`), as of the last refresh.
 */
@Composable
private fun SubscriptionUsageBlock(usage: SubscriptionUsage) {
    val used = usage.usedBytes
    val limit = usage.limitBytes
    val usedUp = usage.isUsedUp()
    val traffic = when {
        used != null && limit != null -> uiText(
            "已用 ${formatDataSize(used)} / ${formatDataSize(limit)}",
            "${formatDataSize(used)} of ${formatDataSize(limit)} used",
            "Использовано ${formatDataSize(used)} из ${formatDataSize(limit)}",
        )
        used != null -> uiText("已用 ${formatDataSize(used)}", "${formatDataSize(used)} used", "Использовано ${formatDataSize(used)}")
        limit != null -> uiText("总流量 ${formatDataSize(limit)}", "${formatDataSize(limit)} total", "Всего ${formatDataSize(limit)}")
        else -> null
    }
    // Expiry no longer lives in this line: it has its own chip next to
    // the card title (FlClash profiles.dart:402-420 — the trailing is a
    // state), so this line is traffic only.
    val line = traffic ?: return
    val warn = usedUp
    Column(modifier = Modifier.fillMaxWidth().padding(top = Spacing.Medium)) {
        if (used != null && limit != null) {
            val fraction = (used.toDouble() / limit.toDouble()).coerceIn(0.0, 1.0).toFloat()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Spacing.Medium)
                    .clip(CircleShape)
                    .background(TextSecondary.copy(alpha = 0.18f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(Spacing.Medium)
                        .clip(CircleShape)
                        .background(if (fraction >= 0.9f) Error else Primary),
                )
            }
            Spacer(modifier = Modifier.height(Spacing.Small))
        }
        Text(
            text = line,
            color = if (warn) Error else TextSecondary,
            // 13sp (was 12sp, the scale floor): the usage line is data the
            // user acts on, not a caption. Tabular digits keep the
            // "已用 X / Y" figures from shifting as they update.
            fontSize = TypeScale.Meta,
            lineHeight = TypeScale.MetaLine,
            style = tabularNums,
        )
    }
}

/** Expiry chip for a subscription card (FlClash profiles.dart:402-420):
 * the provider-reported expiry date (yyyy-MM-dd), red when expired.
 * Null when the provider reported no expiry. */
private fun expiryChip(usage: SubscriptionUsage, nowMs: Long): Pair<String, Boolean>? {
    val expireSec = usage.expiresAtSec ?: return null
    val date = java.time.Instant.ofEpochSecond(expireSec).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()
    return date to usage.isExpired(nowMs)
}

/** Display sort for the flat subscription list. Screen-local only; the persisted order is untouched. */
private enum class SubscriptionSort { Recent, Name, Nodes, Manual }

/**
 * Subscriptions, flat (research §7.6: FlClash profiles.dart + Hiddify
 * profiles_page.dart). ONE layer: a flat list of subscription cards (name +
 * usage + last-update time), an AppBar with two actions (sync all, sort),
 * a bottom-right add button, and an empty state of illustration + one
 * sentence + ONE add button. Opening the page auto-scrolls to the currently
 * active subscription (FlClash _revealSelected). Deleting asks first: the
 * confirmation lists what uses the subscription (FlClash _handleDeleteProfile)
 * — never a silent delete.
 */
@Composable
internal fun SubscriptionsScreen(
    padding: PaddingValues,
    subscriptions: List<SubscriptionItem>,
    message: String?,
    refreshingIds: Set<String>,
    onRefresh: (String) -> Unit,
    onSetAutoUpdate: (String, Boolean) -> Unit,
    onOpenWebPage: (String) -> Unit,
    /** Null on the 配置 tab root (no back button there); ::onBack when reached as a sub-page. */
    onBack: (() -> Unit)? = null,
    onOpenSettings: () -> Unit,
    onDelete: (String) -> Unit,
    /** The subscription holding the currently selected node; null when nothing is selected. */
    activeSubscriptionId: String? = null,
    /** Sync every refreshable subscription at once (AppBar action). */
    onRefreshAll: () -> Unit = {},
    /** Per-item failures of the last "全部同步" batch; the banner opens them on tap. Empty when the last batch had at most one failure. */
    refreshFailures: List<Pair<String, String>> = emptyList(),
    /** When the last "全部同步" batch finished; null until the first one runs (b7). */
    lastRefreshAllAtMs: Long? = null,
    /** Bottom-right add button and empty-state button: opens the Import screen. */
    onAdd: () -> Unit = {},
    /** What uses a subscription (current node, rules, per-app, media routes), for the delete guard. Empty when nothing uses it. */
    onGetDeleteUsages: (String) -> List<String> = { emptyList() },
    /** Opens the per-subscription config override editor (a3). */
    onOpenOverride: (String) -> Unit = {},
    /** Persists a manual subscription order (b2 drag reorder). */
    onReorderSubscriptions: (List<String>) -> Unit = {},
) {
    val nowMs by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1_000)
        }
    }
    // Rotation-safe (2.3): only the subscription id is saved; the item is
    // resolved from the current list on recomposition.
    var linkShownId by rememberSaveable { mutableStateOf<String?>(null) }
    val linkShown = subscriptions.firstOrNull { it.id == linkShownId }
    linkShown?.let { shown ->
        val url = shown.sourceUrl
        if (url.isNullOrBlank()) {
            linkShownId = null
        } else {
            SubscriptionLinkDialog(name = shown.name, url = url, onDismiss = { linkShownId = null })
        }
    }
    // Delete guard: the target is read from the live list, and the usages
    // are recomputed on every composition while the dialog is open (C10)
    // — a background refresh finishing mid-dialog changes the node count
    // and what uses the subscription, and a snapshot taken at menu-tap
    // time would quote the old numbers.
    var deleteTargetId by rememberSaveable { mutableStateOf<String?>(null) }
    val deleteTarget = subscriptions.firstOrNull { it.id == deleteTargetId }
    val deleteUsages = deleteTargetId?.let { onGetDeleteUsages(it) }.orEmpty()
    // "失败 N 项" details dialog (FlClash _handleRefreshAll): the banner
    // opens it; the list itself is owned by the caller.
    var showRefreshFailureDetails by rememberSaveable { mutableStateOf(false) }
    // Sort: display-only, default 最近更新 (Hiddify profilesSort =
    // (lastUpdate, descending)). Stored as the enum NAME, not the enum:
    // enums are not Bundle-saveable (see DnsSettingsDialog's note), and
    // a rememberSaveable enum would crash when the state is saved.
    var sortName by rememberSaveable { mutableStateOf(SubscriptionSort.Recent.name) }
    val sort = runCatching { SubscriptionSort.valueOf(sortName) }.getOrElse { SubscriptionSort.Recent }
    // Manual order (b2, FlClash ReorderableProfilesSheet): the stored
    // subscription order, edited by long-press dragging. New
    // subscriptions (not in the saved order yet) append at the end.
    // C6: snapshotted once on entering manual sort — the old
    // remember(subscriptions) re-ran on every list instance change (a
    // refresh finishing, a background sync touching updatedAtMs) and
    // reset the order mid-drag, so the drag committed against the reset
    // order and the gesture was wasted. New subscriptions arriving
    // mid-drag still show: the Manual branch appends ids missing from
    // manualOrder at the end, and reorderSubscriptions appends unlisted
    // ids the same way on commit.
    var manualOrder by remember { mutableStateOf(subscriptions.map { it.id }) }
    LaunchedEffect(sort) {
        if (sort == SubscriptionSort.Manual) {
            manualOrder = subscriptions.map { it.id }
        }
    }
    // Long-press drag state (b2): the dragged card id + its pixel offset
    // from its home slot. Null when no drag is in flight.
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragOffsetPx by remember { mutableStateOf(0f) }
    val sorted = remember(subscriptions, sort, manualOrder) {
        when (sort) {
            SubscriptionSort.Recent -> subscriptions.sortedByDescending { it.updatedAtMs ?: Long.MIN_VALUE }
            SubscriptionSort.Name -> subscriptions.sortedBy { it.name }
            SubscriptionSort.Nodes -> subscriptions.sortedByDescending { it.nodes }
            SubscriptionSort.Manual -> {
                val byId = subscriptions.associateBy { it.id }
                manualOrder.mapNotNull { byId[it] } + subscriptions.filter { it.id !in manualOrder.toSet() }
            }
        }
    }
    var sortMenuOpen by rememberSaveable { mutableStateOf(false) }
    val listState = rememberRetainedLazyListState()
    // One header item (AppBar) + the optional message item sit above the
    // subscription rows; the reveal offset counts them — plus the optional
    // "上次全部更新" caption (b7) when the list is non-empty, and the
    // manual-order hint (b2) in manual sort mode.
    val showLastRefreshCaption = subscriptions.isNotEmpty()
    val showManualHint = sort == SubscriptionSort.Manual && subscriptions.size > 1
    val headerCount = 1 + (if (message.isNullOrBlank()) 0 else 1) + (if (showLastRefreshCaption) 1 else 0) + (if (showManualHint) 1 else 0)
    var revealed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(sorted, activeSubscriptionId, headerCount) {
        if (revealed) return@LaunchedEffect
        val id = activeSubscriptionId ?: run { revealed = true; return@LaunchedEffect }
        val index = sorted.indexOfFirst { it.id == id }
        if (index >= 0) {
            revealed = true
            listState.scrollToItem(index + headerCount)
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = screenPadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.SectionGap),
        ) {
            item {
                AppTopBar(title = "订阅管理", subtitle = "资源中心", onBack = onBack) {
                    IconButtonCard(
                        icon = Icons.Rounded.Sync,
                        contentDescription = uiText("全部同步", "Sync all", "Обновить все"),
                        onClick = onRefreshAll,
                    )
                    Box {
                        IconButtonCard(
                            icon = Icons.Rounded.Sort,
                            contentDescription = uiText("排序", "Sort", "Сортировка"),
                            onClick = { sortMenuOpen = true },
                        )
                        DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(uiText("最近更新", "Recently updated", "Недавние")) },
                                leadingIcon = if (sort == SubscriptionSort.Recent) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, tint = Primary) }
                                } else {
                                    null
                                },
                                onClick = { sortName = SubscriptionSort.Recent.name; sortMenuOpen = false },
                            )
                            DropdownMenuItem(
                                text = { Text(uiText("名称", "Name", "Имя")) },
                                leadingIcon = if (sort == SubscriptionSort.Name) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, tint = Primary) }
                                } else {
                                    null
                                },
                                onClick = { sortName = SubscriptionSort.Name.name; sortMenuOpen = false },
                            )
                            DropdownMenuItem(
                                text = { Text(uiText("节点数", "Nodes", "Узлы")) },
                                leadingIcon = if (sort == SubscriptionSort.Nodes) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, tint = Primary) }
                                } else {
                                    null
                                },
                                onClick = { sortName = SubscriptionSort.Nodes.name; sortMenuOpen = false },
                            )
                            DropdownMenuItem(
                                text = { Text(uiText("手动排序", "Manual order", "Вручную")) },
                                leadingIcon = if (sort == SubscriptionSort.Manual) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, tint = Primary) }
                                } else {
                                    null
                                },
                                onClick = { sortName = SubscriptionSort.Manual.name; sortMenuOpen = false },
                            )
                        }
                    }
                    // (No add button here: the only add entry is the
                    // "+ 添加链接" capsule on the "上次全部更新" row
                    // below — user feedback 2026-12-04. The Nodes top
                    // bar "+" moved here first (19:47), then the capsule
                    // replaced it (19:54); the bottom-right FAB is gone
                    // too. One entry, no floating button.)
                }
            }
            // b7: "上次全部更新时间" — when the last "全部同步" batch
            // finished, relative (FlClash config page shows the same).
            // The add entry lives at this row's right end (user feedback
            // 2026-12-04 19:54): a medium primary capsule "+ 添加链接",
            // the only add entry once the list is non-empty. The row
            // shares the LazyColumn's screenPadding with the
            // subscription cards, so the capsule's right edge lines up
            // with the cards' right edge; the caption takes the rest of
            // the row (weight 1f) and both sit vertically centered.
            if (showLastRefreshCaption) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
                    ) {
                        Text(
                            text = uiText("上次全部更新：", "Last full update: ", "Последнее полное обновление: ") +
                                formatRelativeSyncTime(lastRefreshAllAtMs, uiText("从未更新过", "never updated", "никогда не обновлялось"), nowMs),
                            color = TextSecondary,
                            fontSize = TypeScale.Meta,
                            lineHeight = TypeScale.MetaLine,
                            style = tabularNums,
                            modifier = Modifier.weight(1f),
                        )
                        // Reuses the existing primary capsule style
                        // (CompactPrimaryActionButton: PrimaryStrong fill,
                        // 22dp radius, 48dp min height — the app's touch
                        // target floor), no new style invented.
                        CompactPrimaryActionButton(
                            text = uiText("+ 添加链接", "+ Add link", "+ Добавить ссылку"),
                            enabled = true,
                            onClick = onAdd,
                        )
                    }
                }
            }
            // b2: in manual order the drag gesture needs discovering —
            // one caption line under the AppBar says how.
            if (showManualHint) {
                item {
                    Text(
                        text = uiText("长按卡片上下拖动，可调整订阅顺序。", "Long-press a card and drag it up or down to reorder.", "Нажмите и удерживайте карточку и перетащите её, чтобы изменить порядок."),
                        color = TextSecondary,
                        fontSize = TypeScale.Meta,
                        lineHeight = TypeScale.MetaLine,
                    )
                }
            }
            if (!message.isNullOrBlank()) {
                item {
                    // "失败 N 项" opens the per-subscription details; any
                    // other message is plain text.
                    NoteBox(
                        text = message,
                        onClick = if (refreshFailures.size > 1) {
                            { showRefreshFailureDetails = true }
                        } else {
                            null
                        },
                    )
                }
            }
            items(sorted, key = { it.id }, contentType = { "subscription" }) { subscription ->
                val refreshable = subscription.autoUpdate && !subscription.sourceUrl.isNullOrBlank()
                val refreshing = refreshingIds.contains(subscription.id)
                val failed = subscription.status.contains("失败")
                var menuOpen by rememberSaveable { mutableStateOf(false) }
                // P3-B (FLIP): the placement spring glides rows on insert /
                // delete / reorder; fade in on add (Card token), shorter fade
                // out on delete (60% of enter, Exit easing).
                // FlClash profiles.dart:503 — card radius AppCorner.xl
                // (24); the nearest P1 token is Radius.XLarge (22dp).
                // b2 drag: while a drag is in flight the placement spring
                // is off — otherwise the dragged card would animate toward
                // its new slot AND be translated by the finger, jumping
                // twice. The dragged card draws above its neighbours
                // (zIndex) and follows the finger (translationY); the
                // others snap to their new slots instantly.
                val isDragged = dragId == subscription.id
                SurfaceCard(
                    shape = Radius.XLargeShape,
                    modifier = Modifier
                        .then(if (dragId == null) Modifier.animateItem(
                            placementSpec = motionSpring(),
                            fadeInSpec = motionSpec(MotionDuration.Card),
                            fadeOutSpec = motionSpec(
                                MotionDuration.Card * MotionDuration.ExitRatioNumerator / MotionDuration.ExitRatioDenominator,
                                MotionEasing.Exit,
                            ),
                        ) else Modifier)
                        .zIndex(if (isDragged) 1f else 0f)
                        .graphicsLayer { translationY = if (isDragged) dragOffsetPx else 0f }
                        .pointerInput(sort, subscription.id) {
                            if (sort != SubscriptionSort.Manual) {
                                // FlClash profiles.dart:500 — ContextMenuRegion:
                                // long-press opens the same overflow menu as ⋮.
                                detectTapGestures(onLongPress = { menuOpen = true })
                            } else {
                                // FlClash ReorderableProfilesSheet
                                // (profiles.dart:84,600): long-press drag.
                                // The list does not auto-scroll at the
                                // edges — a long list is dragged within the
                                // visible area; the order commits on release.
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { dragId = subscription.id; dragOffsetPx = 0f },
                                    onDragCancel = { dragId = null; dragOffsetPx = 0f },
                                    onDragEnd = {
                                        dragId = null
                                        dragOffsetPx = 0f
                                        onReorderSubscriptions(manualOrder)
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffsetPx += dragAmount.y
                                        val info = listState.layoutInfo.visibleItemsInfo
                                        val dragged = info.firstOrNull { it.key == subscription.id }
                                            ?: return@detectDragGesturesAfterLongPress
                                        val center = dragged.offset + dragOffsetPx + dragged.size / 2
                                        val target = info.firstOrNull {
                                            it.key is String && it.key != subscription.id &&
                                                center >= it.offset && center <= it.offset + it.size
                                        } ?: return@detectDragGesturesAfterLongPress
                                        val fromIndex = manualOrder.indexOf(subscription.id)
                                        val toIndex = manualOrder.indexOf(target.key as String)
                                        if (fromIndex < 0 || toIndex < 0 || fromIndex == toIndex) return@detectDragGesturesAfterLongPress
                                        // Keep the card under the finger: its
                                        // home moved by (target - dragged).
                                        dragOffsetPx += (dragged.offset - target.offset)
                                        manualOrder = manualOrder.toMutableList().also {
                                            it.add(toIndex, it.removeAt(fromIndex))
                                        }
                                    },
                                )
                            }
                        },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.ContentPadding),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RowIcon(icon = Icons.Rounded.Inventory2, tint = if (failed) Error else Primary)
                        Column(modifier = Modifier.weight(1f)) {
                            // Expiry chip gives way (FlClash ChipTitle._fitsExpire,
                            // chip_title.dart:52-64): the chip is shown only when
                            // the row still leaves the title at least half its
                            // width — otherwise a long name gets squeezed into
                            // a slit. Measured with TextMeasurer, not guessed.
                            BoxWithConstraints(
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                val density = LocalDensity.current
                                val maxWidthPx = with(density) { maxWidth.toPx() }
                                val measurer = rememberTextMeasurer()
                                val name = uiText(subscription.name)
                                val chip = subscription.usage?.let { expiryChip(it, nowMs) }
                                val hasOverride = subscription.configOverrideJson.isNotBlank()
                                val showChip = if (chip == null) {
                                    false
                                } else {
                                    val (date, _) = chip
                                    val titleWidthPx = remember(name, measurer) {
                                        measurer.measure(
                                            text = AnnotatedString(name),
                                            style = TextStyle(fontSize = TypeScale.CardTitle, fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            constraints = Constraints(maxWidth = Constraints.Infinity),
                                        ).size.width.toFloat()
                                    }
                                    // Chip width = date text + StatusPill compact
                                    // horizontal padding (2 × Medium) + the
                                    // title/chip gap (Small).
                                    val chipWidthPx = remember(date, measurer) {
                                        measurer.measure(
                                            text = AnnotatedString(date),
                                            style = TextStyle(fontSize = TypeScale.Tiny, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                                            maxLines = 1,
                                            constraints = Constraints(maxWidth = Constraints.Infinity),
                                        ).size.width.toFloat() + with(density) { (Spacing.Medium * 2 + Spacing.Small).toPx() }
                                    }
                                    // The override pill sits in the same row
                                    // after the chip, so it eats width too:
                                    // same measure, 0 when there is no
                                    // override to show.
                                    val overridePillWidthPx = if (!hasOverride) {
                                        0f
                                    } else {
                                        val overrideText = uiText("覆写", "Override", "Переопр.")
                                        remember(overrideText, measurer) {
                                            measurer.measure(
                                                text = AnnotatedString(overrideText),
                                                style = TextStyle(fontSize = TypeScale.Tiny, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                                                maxLines = 1,
                                                constraints = Constraints(maxWidth = Constraints.Infinity),
                                            ).size.width.toFloat() + with(density) { (Spacing.Medium * 2 + Spacing.Small).toPx() }
                                        }
                                    }
                                    maxWidthPx - chipWidthPx - overridePillWidthPx >= min(titleWidthPx, maxWidthPx / 2f)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
                                ) {
                                    Text(
                                        text = name,
                                        color = TextPrimary,
                                        // FlClash profiles.dart:371 — headline
                                        // 17sp semibold.
                                        fontSize = TypeScale.CardTitle,
                                        lineHeight = TypeScale.CardTitleLine,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    // Expiry chip (FlClash profiles.dart:402-420):
                                    // the provider-reported date, red once
                                    // expired. The usage line below is traffic
                                    // only, so the date is not repeated.
                                    if (showChip) {
                                        chip?.let { (date, expired) ->
                                            StatusPill(
                                                text = date,
                                                color = if (expired) Error else Primary,
                                                background = (if (expired) Error else Primary).copy(alpha = 0.12f),
                                                compact = true,
                                            )
                                        }
                                    }
                                    // Per-subscription override active (a3):
                                    // the pill lives in the title row next
                                    // to the expiry chip, so an overridden
                                    // card stays the same height as a plain
                                    // one; the name has weight(1f) +
                                    // Ellipsis, so the pill never wraps.
                                    if (hasOverride) {
                                        StatusPill(
                                            text = uiText("覆写", "Override", "Переопр."),
                                            color = Primary,
                                            background = Primary.copy(alpha = 0.12f),
                                            compact = true,
                                        )
                                    }
                                }
                            }
                            Text(
                                // FlClash profiles.dart:388-400,412-418 —
                                // subtitle is node count + relative
                                // last-update time; traffic already has its
                                // own usage block below the row, and the
                                // source type (link/file/snapshot) is
                                // visible in the overflow menu items.
                                text = listOf(
                                    uiText("${subscription.nodes} 个节点", "${subscription.nodes} nodes", "Узлов: ${subscription.nodes}"),
                                    uiText(formatRelativeSyncTime(subscription.updatedAtMs, subscription.updatedAt, nowMs)),
                                ).joinToString(" · "),
                                color = TextSecondary,
                                fontSize = TypeScale.Meta,
                                lineHeight = TypeScale.MetaLine,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = tabularNums,
                            )
                        }
                        // FlClash profiles.dart:402-420 — the trailing is
                        // a state, not a second value column: a 24dp
                        // spinner while this row refreshes, the failed
                        // pill on failure, else the 24dp check badge on
                        // the active subscription (profiles.dart:520,
                        // SelectionBadge size 24, glyph = size − 6).
                        if (refreshing) {
                            CircularProgressIndicator(
                                color = Primary,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(24.dp),
                            )
                        } else if (failed) {
                            StatusPill(
                                text = subscription.status,
                                color = Error,
                                background = Error.copy(alpha = 0.12f),
                                compact = true,
                            )
                        } else if (subscription.id == activeSubscriptionId) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(Primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = uiText("当前订阅", "Current subscription", "Текущая подписка"),
                                    tint = AccentContentColor,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        // One visible entry point (⋮) for the secondary
                        // actions that used to be a 5-action FlowRow under
                        // every card; the card itself stays name + usage +
                        // time. 48dp hit area (CompactIconAction).
                        Box {
                            CompactIconAction(
                                icon = Icons.Rounded.MoreVert,
                                tint = TextSecondary,
                                contentDescription = uiText("更多操作", "More actions", "Ещё"),
                                onClick = { menuOpen = true },
                            )
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                if (refreshable) {
                                    DropdownMenuItem(
                                        text = { Text(uiText(if (refreshing) "刷新中…" else "刷新", "Refresh", "Обновить")) },
                                        enabled = !refreshing,
                                        onClick = { menuOpen = false; onRefresh(subscription.id) },
                                    )
                                }
                                if (!subscription.sourceUrl.isNullOrBlank()) {
                                    DropdownMenuItem(
                                        text = { Text(uiText("订阅链接", "Subscription link", "Ссылка подписки")) },
                                        onClick = { menuOpen = false; linkShownId = subscription.id },
                                    )
                                }
                                subscription.webPageUrl?.let { site ->
                                    DropdownMenuItem(
                                        text = { Text(uiText("官网", "Website", "Сайт")) },
                                        onClick = { menuOpen = false; onOpenWebPage(site) },
                                    )
                                }
                                // Links that work only once: stop fetching them, keep the nodes.
                                if (!subscription.sourceUrl.isNullOrBlank()) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                uiText(
                                                    if (subscription.autoUpdate) "不再刷新" else "恢复刷新",
                                                    if (subscription.autoUpdate) "Stop refreshing" else "Resume refresh",
                                                    if (subscription.autoUpdate) "Не обновлять" else "Возобновить обновление",
                                                ),
                                            )
                                        },
                                        enabled = !refreshing,
                                        onClick = { menuOpen = false; onSetAutoUpdate(subscription.id, !subscription.autoUpdate) },
                                    )
                                }
                                // Per-subscription config override (a3):
                                // patch the generated Xray config for this
                                // subscription's nodes, without touching
                                // the subscription itself.
                                DropdownMenuItem(
                                    text = { Text(uiText("配置覆写", "Config override", "Переопределение")) },
                                    onClick = { menuOpen = false; onOpenOverride(subscription.id) },
                                )
                                DropdownMenuItem(
                                    text = { Text(uiText("删除", "Delete", "Удалить"), color = Error) },
                                    onClick = {
                                        menuOpen = false
                                        deleteTargetId = subscription.id
                                    },
                                )
                            }
                        }
                    }
                    subscription.usage?.let { usage -> SubscriptionUsageBlock(usage) }
                }
            }
            if (subscriptions.isEmpty()) {
                item {
                    // P3-B: the empty state fades in instead of popping.
                    // FlClash NullStatus: illustration + one sentence + ONE
                    // add button. The capsule row only renders when the
                    // list is non-empty, so while the list is empty this
                    // centered button is the only add action (without it
                    // an empty Config page would have no way to add the
                    // first subscription).
                    AnimatedVisibility(
                        visible = true,
                        enter = fadeIn(animationSpec = motionSpec(MotionDuration.Card)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = Spacing.XXXLarge),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(Spacing.XLarge),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(Primary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.Inventory2,
                                    contentDescription = null,
                                    tint = Primary,
                                    modifier = Modifier.size(36.dp),
                                )
                            }
                            Text(
                                text = uiText(
                                    "还没有订阅，添加一个就能开始选节点。",
                                    "No subscriptions yet. Add one to start picking nodes.",
                                    "Подписок пока нет. Добавьте одну, чтобы выбирать узлы.",
                                ),
                                color = TextSecondary,
                                fontSize = TypeScale.Body,
                                lineHeight = TypeScale.BodyLine,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Spacing.XLarge),
                            )
                            CompactPrimaryActionButton(
                                text = uiText("添加订阅", "Add subscription", "Добавить подписку"),
                                enabled = true,
                                onClick = onAdd,
                            )
                        }
                    }
                }
            }
        }
        // No floating add button: the only add entry on a populated
        // page is the "+ 添加链接" capsule on the "上次全部更新"
        // row (user feedback 2026-12-04 19:54). The bottom-right
        // Hiddify-style extended FAB was removed with it.
    }

    deleteTarget?.let { target ->
        val intro = uiText(
            "删除「${target.name}」会同时删除其中的 ${target.nodes} 个节点。",
            "Deleting “${target.name}” also removes its ${target.nodes} nodes.",
            "Удаление «${target.name}» удалит и её узлы: ${target.nodes}.",
        )
        val inUseHeader = uiText("正在使用它：", "It is in use by:", "Сейчас используется:")
        ConfirmDeleteDialog(
            title = uiText("删除订阅", "Delete subscription", "Удалить подписку"),
            message = buildString {
                append(intro)
                if (deleteUsages.isNotEmpty()) {
                    append("\n")
                    append(inUseHeader)
                    deleteUsages.forEach { usage -> append("\n• $usage") }
                }
            },
            confirmText = "删除",
            onConfirm = {
                deleteTargetId = null
                onDelete(target.id)
            },
            onDismiss = { deleteTargetId = null },
        )
    }

    if (showRefreshFailureDetails && refreshFailures.size > 1) {
        AlertDialog(
            onDismissRequest = { showRefreshFailureDetails = false },
            title = {
                Text(uiText(
                    "更新失败 ${refreshFailures.size} 项",
                    "${refreshFailures.size} subscriptions failed to update",
                    "Не удалось обновить подписок: ${refreshFailures.size}",
                ))
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Spacing.Medium),
                ) {
                    refreshFailures.forEach { (name, error) ->
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
                            Text(
                                text = uiText(name),
                                color = TextPrimary,
                                fontSize = TypeScale.Body,
                                lineHeight = TypeScale.BodyLine,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = uiText(error),
                                color = TextSecondary,
                                fontSize = TypeScale.Meta,
                                lineHeight = TypeScale.MetaLine,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRefreshFailureDetails = false }) {
                    Text(uiText("知道了", "OK", "Понятно"))
                }
            },
        )
    }
}
