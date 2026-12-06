package com.mallocgfw.app.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import com.mallocgfw.app.model.FakeRepository
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.ripple
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.produceState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.mallocgfw.app.model.AppDnsMode
import kotlin.math.roundToInt
import com.mallocgfw.app.model.AppLanguage
import com.mallocgfw.app.model.AppLogLevel
import com.mallocgfw.app.model.AppSettings
import com.mallocgfw.app.model.AutoRegionMode
import com.mallocgfw.app.model.ConnectionStatus
import com.mallocgfw.app.model.DiagnosticStep
import com.mallocgfw.app.model.ImportParser
import com.mallocgfw.app.model.ProtectedApp
import com.mallocgfw.app.model.ProxyMode
import com.mallocgfw.app.model.ServerGroup
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.model.ServerGroupType
import com.mallocgfw.app.model.StreamingMediaManager
import com.mallocgfw.app.model.StreamingMediaService
import com.mallocgfw.app.model.StreamingRegion
import com.mallocgfw.app.model.StreamingRouteSelection
import com.mallocgfw.app.update.AppUpdateInfo
import com.mallocgfw.app.update.AppUpdateStatus
import com.mallocgfw.app.update.AppUpdateUiState
import com.mallocgfw.app.ui.theme.Error
import com.mallocgfw.app.ui.theme.Primary
import com.mallocgfw.app.ui.theme.Secondary
import com.mallocgfw.app.ui.theme.Success
import com.mallocgfw.app.ui.theme.SurfaceHigh
import com.mallocgfw.app.ui.theme.TextPrimary
import com.mallocgfw.app.ui.theme.TextSecondary
import com.mallocgfw.app.xray.XrayCoreStatus

private const val PER_APP_TAB_INSTALLED = "__installed__"
private const val PER_APP_TAB_ALL = "__all__"

/**
 * FlClash grouped-list row container (FLCLASH-SETTINGS.md §6): rows sit
 * flush inside the 28dp-corner container with hairline dividers between
 * them — no 16dp vertical dead space at the top/bottom of the group.
 * Text-content groups (licences, release notes) keep the default 16dp.
 */
internal val SettingsRowGroupPadding = PaddingValues(horizontal = Spacing.XLarge, vertical = 0.dp)

/** Tabular figures for live-changing values (better-typography). */
private val tabularNums = TextStyle(fontFeatureSettings = "tnum")

private fun installedPackageIds(context: android.content.Context, apps: List<ProtectedApp>): Set<String> =
    apps.mapNotNull { app ->
        app.id.takeIf {
            runCatching { context.packageManager.getApplicationInfo(it, 0) }.isSuccess
        }
    }.toSet()

@Composable
internal fun PerAppScreen(
    padding: PaddingValues,
    proxyMode: ProxyMode,
    search: String,
    apps: List<ProtectedApp>,
    hasPendingChanges: Boolean,
    applyEnabled: Boolean,
    onBack: () -> Unit,
    onModeChange: (ProxyMode) -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleApp: (String) -> Unit,
    onSetApps: (List<String>, Boolean) -> Unit,
    onApplyChanges: () -> Unit,
    serverNames: Map<String, String> = emptyMap(),
    onOpenApp: (String) -> Unit = {},
    /** Always-on VPN with "Block connections without VPN" is on for this app. */
    lockdownActive: Boolean = false,
    globalProxyEnabled: Boolean = false,
    /** Bypass mode: every app uses the VPN except [bypassApps]. */
    bypassMode: Boolean = false,
    bypassApps: Set<String> = emptySet(),
    onBypassModeChange: (Boolean) -> Unit = {},
    onToggleBypassApp: (String) -> Unit = {},
) {
    val language = LocalAppLanguage.current
    val context = LocalContext.current
    // Which presets are on this phone (visible through <queries> in the manifest).
    // Keyed on the app list (scan 3.34): a fresh list recomputes the set
    // instead of serving the once-computed cache. The resume effect
    // below still refreshes it for installs while backgrounded.
    var installedIds by remember(apps) { mutableStateOf(installedPackageIds(context, apps)) }
    LifecycleResumeEffect(apps.size) {
        installedIds = installedPackageIds(context, apps)
        onPauseOrDispose { }
    }
    // Tab: INSTALLED, ALL or a category; opens on the installed apps when there are any.
    var tab by rememberSaveable { mutableStateOf(if (installedIds.isNotEmpty()) PER_APP_TAB_INSTALLED else PER_APP_TAB_ALL) }
    val normalizedSearch = search.trim().lowercase()
    val filteredApps = remember(apps, normalizedSearch, language, tab, installedIds) {
        val scoped = when {
            normalizedSearch.isNotBlank() -> apps
            tab == PER_APP_TAB_INSTALLED -> apps.filter { it.id in installedIds }
            tab == PER_APP_TAB_ALL -> apps
            else -> apps.filter { it.category == tab }
        }
        val matched = if (normalizedSearch.isBlank()) {
            scoped
        } else {
            scoped.filter { app ->
                app.name.lowercase().contains(normalizedSearch) ||
                    app.id.lowercase().contains(normalizedSearch) ||
                    app.category.lowercase().contains(normalizedSearch) ||
                    appText(app.category, language).lowercase().contains(normalizedSearch)
            }
        }
        // Installed apps first within each category; categories in preset order.
        matched.sortedWith(
            compareBy<ProtectedApp> { FakeRepository.protectedAppCategories.indexOf(it.category).let { i -> if (i < 0) Int.MAX_VALUE else i } }
                .thenBy { if (it.id in installedIds) 0 else 1 },
        )
    }
    val grouped = tab == PER_APP_TAB_ALL || tab == PER_APP_TAB_INSTALLED || normalizedSearch.isNotBlank()
    // Switched off, the selection below does nothing: grey it out. It stays
    // editable so apps can be picked before turning the switch on.
    val listModifier = if (proxyMode == ProxyMode.PerApp) Modifier else Modifier.alpha(0.4f)
    // Read off the main thread, once the bypass list is shown.
    val launchableApps by produceState<List<LaunchableApp>?>(initialValue = null, bypassMode) {
        if (bypassMode) value = withContext(Dispatchers.IO) { runCatching { loadLaunchableApps(context) }.getOrDefault(emptyList()) }
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = rememberRetainedLazyListState(),
        contentPadding = screenPadding(),
        // Kept at 16dp, not SectionGap: this is a long app list, and 24dp
        // between every app card would waste scroll. The section headers
        // below carry the grouping here instead.
        verticalArrangement = Arrangement.spacedBy(Spacing.XLarge),
    ) {
        item(key = "perapp-topbar") {
            AppTopBar(title = "分应用代理", subtitle = "应用选择", onBack = onBack)
        }
        if (lockdownActive && (proxyMode == ProxyMode.PerApp || bypassMode)) {
            item(key = "perapp-lockdown") {
                SurfaceCard {
                    Text(
                        text = uiText(
                            "系统已开启“屏蔽未使用 VPN 的连接”。分应用模式下，没有选中的应用不经过 VPN，会被系统完全断网。要让它们正常联网，请在系统 VPN 设置中关闭这个开关，或改用智能分流。",
                            "Android's \"Block connections without VPN\" is on. In per-app mode, apps that aren't selected don't use the VPN, so the system cuts them off entirely. To let them online, turn that switch off in system VPN settings, or use smart routing.",
                            "В Android включено «Блокировать соединения без VPN». В режиме по приложениям невыбранные приложения не используют VPN, и система полностью отключает им сеть. Выключите этот переключатель в настройках VPN или используйте умную маршрутизацию.",
                        ),
                        color = Error,
                        fontSize = TypeScale.Meta,
                        lineHeight = TypeScale.MetaLine,
                    )
                }
            }
        }
        if (globalProxyEnabled && proxyMode == ProxyMode.PerApp) {
            item(key = "perapp-global-note") {
                NoteBox(
                    text = uiText(
                        "全局代理模式下，所有应用都经过 VPN，下方的应用选择暂不生效；给应用单独指定的节点仍然有效。",
                        "In global proxy mode every app uses the VPN, so the app selection below is paused. Nodes set for single apps still apply.",
                        "В режиме глобального прокси все приложения идут через VPN, поэтому выбор приложений ниже не действует. Узлы, заданные отдельным приложениям, по-прежнему работают.",
                    ),
                )
            }
        }
        item(key = "perapp-mode") {
            // Two ways, at most one on: only the picked apps use the VPN, or all but the picked ones.
            SettingsGroup(title = "模式", contentPadding = SettingsRowGroupPadding, compactHeader = true) {
                SettingToggleRow(
                    title = "只代理选中的应用",
                    subtitle = "仅选中的应用进入 VPN，其余应用直接联网。",
                    checked = proxyMode == ProxyMode.PerApp,
                    onToggle = {
                        onModeChange(if (proxyMode == ProxyMode.PerApp) ProxyMode.Smart else ProxyMode.PerApp)
                    },
                )
                GroupDivider(startIndent = 0.dp)
                SettingToggleRow(
                    title = "选中的应用不走 VPN",
                    subtitle = "适合银行、支付和游戏等应用：选中的应用直接联网，其余应用照常代理。全局代理下也生效。",
                    checked = bypassMode,
                    onToggle = { onBypassModeChange(!bypassMode) },
                )
            }
        }
        // Only while connected with changes not yet applied: otherwise the next
        // connection picks them up and there is nothing to press.
        if (applyEnabled) {
            item(key = "perapp-apply") { PendingApplyCard(onApply = onApplyChanges) }
        }
        if (bypassMode) {
            item(key = "perapp-search-bypass") {
                SearchField(
                    search = search,
                    placeholder = "搜索应用名称或分类…",
                    onValueChange = onSearchChange,
                )
            }
            bypassAppItems(launchableApps, bypassApps, search, onToggleBypassApp)
        } else {
        item(key = "perapp-search") {
            Box(modifier = listModifier) {
                SearchField(
                    search = search,
                    placeholder = "搜索应用名称或分类…",
                    onValueChange = onSearchChange,
                )
            }
        }
        item(key = "perapp-tabs") {
            Row(
                modifier = listModifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
            ) {
                val tabs = buildList {
                    if (installedIds.isNotEmpty()) add(PER_APP_TAB_INSTALLED to installedIds.size)
                    add(PER_APP_TAB_ALL to apps.size)
                    FakeRepository.protectedAppCategories.forEach { category ->
                        val count = apps.count { it.category == category }
                        if (count > 0) add(category to count)
                    }
                }
                tabs.forEach { (id, count) ->
                    val label = when (id) {
                        PER_APP_TAB_INSTALLED -> uiText("已安装")
                        PER_APP_TAB_ALL -> uiText("全部")
                        else -> uiText(id)
                    }
                    ChoiceChip(text = "$label $count", selected = tab == id && normalizedSearch.isBlank(), onClick = { tab = id })
                }
                // Trailing peek (scan 3.41): the last tab can run past the edge.
                Spacer(Modifier.width(Spacing.XLarge))
            }
        }
        item(key = "perapp-hint") {
            Row(
                modifier = listModifier
                    .fillMaxWidth()
                    .clip(Radius.MediumShape)
                    .background(Primary.copy(alpha = 0.10f))
                    .padding(horizontal = Spacing.Large, vertical = Spacing.Large),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.Large),
            ) {
                Icon(Icons.Rounded.TouchApp, contentDescription = null, tint = Primary, modifier = Modifier.size(IconSize.Standard))
                Text(
                    text = uiText(
                        "点应用可单独选择节点；右侧开关决定是否代理。",
                        "Tap an app to pick its own node; the switch turns its proxy on or off.",
                        "Нажмите на приложение, чтобы выбрать узел; переключатель включает прокси.",
                    ),
                    color = TextPrimary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                )
            }
        }
        val sections = if (grouped) {
            filteredApps.groupBy { it.category }.toList()
        } else {
            listOf((filteredApps.firstOrNull()?.category ?: tab) to filteredApps)
        }
        sections.forEach { (category, sectionApps) ->
            item(key = "header_$category") {
                val allOn = sectionApps.all { it.enabled }
                Row(
                    modifier = listModifier.fillMaxWidth().padding(top = Spacing.XSmall),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${uiText(category)} · ${sectionApps.count { it.enabled }}/${sectionApps.size}",
                        color = TextSecondary,
                        // 13sp SemiBold (was the ~16sp default): section
                        // headers now sit a clear step below the 16sp app
                        // names (better-typography "Heading sizes
                        // descend"). Tabular digits keep the "n/m" count
                        // from shifting; weight + ellipsis keep a long
                        // category name from pushing the action off at
                        // 320dp (adaptive "Hold structure until it
                        // breaks").
                        fontSize = TypeScale.Meta,
                        lineHeight = TypeScale.MetaLine,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                        style = tabularNums,
                    )
                    TextAction(
                        text = if (allOn) "全部关闭" else "全部开启",
                        onClick = { onSetApps(sectionApps.map { it.id }, !allOn) },
                    )
                }
            }
            items(sectionApps, key = { it.id }, contentType = { "app" }) { app ->
                val installed = app.id in installedIds
                val route = when {
                    !app.enabled -> uiText("不代理", "Not proxied", "Без прокси")
                    app.serverId.isBlank() -> uiText("默认节点", "Default node", "Узел по умолчанию")
                    else -> serverNames[app.serverId]?.let { uiText("节点：$it", "Node: $it", "Узел: $it") }
                        ?: uiText("默认节点（原节点已删除）", "Default node (its node was deleted)", "Узел по умолчанию (свой удалён)")
                }
                SurfaceCard(modifier = listModifier.clickable { onOpenApp(app.id) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.Large),
                        ) {
                            GlassBadge(
                                icon = Icons.Rounded.Apps,
                                modifier = Modifier.size(44.dp),
                                // Glyph 22dp (IconSize.Standard) in the
                                // 44dp badge (was 12dp): the icon now fills
                                // half its badge instead of looking lost in
                                // it (better-ui icon sizing / optical
                                // alignment).
                                innerPadding = IconSize.Standard,
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(Spacing.XSmall)) {
                                Text(
                                    text = app.name,
                                    fontSize = TypeScale.ListTitle,
                                    lineHeight = TypeScale.ListTitleLine,
                                    fontWeight = FontWeight.Bold,
                                    color = if (installed) TextPrimary else TextSecondary,
                                    // One line, ellipsized (was unbounded):
                                    // a long app name wraps and stretches
                                    // the row instead of clipping the
                                    // toggle at 320dp.
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
                                ) {
                                    Text(
                                        text = if (installed) uiText("已安装") else uiText("未安装"),
                                        color = if (installed) Success else TextSecondary,
                                        fontSize = TypeScale.Meta,
                                        lineHeight = TypeScale.MetaLine,
                                        maxLines = 1,
                                    )
                                    // Looks like a button so people know the row opens the node choice.
                                    Row(
                                        modifier = Modifier
                                            .weight(1f, fill = false)
                                            .clip(CircleShape)
                                            .background(if (app.enabled) Primary.copy(alpha = 0.14f) else ControlSurfaceStrongColor)
                                            .padding(start = Spacing.Large, end = Spacing.XSmall, top = Spacing.XSmall, bottom = Spacing.XSmall),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = route,
                                            color = if (app.enabled) Primary else TextSecondary,
                                            fontSize = TypeScale.Meta,
                                            lineHeight = TypeScale.MetaLine,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        Icon(
                                            Icons.Rounded.ChevronRight,
                                            contentDescription = uiText("选择节点", "Choose a node", "Выбрать узел"),
                                            tint = if (app.enabled) Primary else TextSecondary,
                                            modifier = Modifier.size(IconSize.Small),
                                        )
                                    }
                                }
                            }
                        }
                        TogglePill(checked = app.enabled, onClick = { onToggleApp(app.id) })
                    }
                }
            }
        }
        if (filteredApps.isEmpty()) {
            item(key = "perapp-empty") {
                NoteBox(text = "没有匹配到应用。")
            }
        }
        }
    }
}

@Composable
internal fun DiagnosticsScreen(
    padding: PaddingValues,
    steps: List<DiagnosticStep>,
    connectionStatus: ConnectionStatus,
    onBack: () -> Unit,
    onRerun: () -> Unit,
    onChangeServer: () -> Unit,
    onCopySummary: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = rememberRetainedLazyListState(),
        contentPadding = screenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.SectionGap),
    ) {
        item(key = "diag-topbar") {
            AppTopBar(title = "系统诊断", subtitle = "故障分析", onBack = onBack)
        }
        items(steps, key = { it.key }, contentType = { "diagnostic-step" }) { step ->
            DiagnosticCard(step = step)
        }
        item(key = "diag-actions") {
            ButtonRow(
                primaryText = "重新测试",
                onPrimary = onRerun,
                secondaryText = "切换线路",
                onSecondary = onChangeServer,
                tertiaryText = "复制诊断摘要",
                onTertiary = onCopySummary,
            )
        }
        item(key = "diag-note") {
            NoteBox(
                text = connectionStatus.diagnosticsSummary(),
            )
        }
    }
}

@Composable
internal fun SettingsScreen(
    padding: PaddingValues,
    onBack: () -> Unit,
    onOpenGeneral: () -> Unit,
    onOpenAdvanced: () -> Unit,
    onViewLogs: () -> Unit = {},
    onOpenRequestLog: () -> Unit = {},
    /** Apple redo: backup and reset each got their own sub-page; the root rows only navigate there. */
    onOpenBackup: () -> Unit = {},
    onOpenReset: () -> Unit = {},
) {
    // Root page = entry rows only (Apple-style grouped list): every row
    // navigates to a sub-page, no inline actions live here. 通用 and 高级
    // are the two setting doors; Logs is the one exception that sits at
    // the root (b5, FlClash navigation.dart:51 puts Logs in the nav
    // "more" menu instead of burying it in settings): the two log rows
    // moved up here from Settings → 高级 → 诊断, so a user chasing
    // "打不开" reaches them in two taps from the tab bar. Backup and
    // reset likewise open their own pages (BackupSettingsScreen /
    // ResetSettingsScreen below). No subtitle — the old "偏好与高级"
    // (research §7 item 10) is gone, and no row here points at a
    // deleted setting.
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = rememberRetainedLazyListState(),
        contentPadding = screenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.SectionGap),
    ) {
        item(key = "settings-topbar") {
            AppTopBar(title = uiText("设置"), onBack = onBack)
        }
        item(key = "settings-doors") {
            // One section mechanism, same as General/Advanced: untitled
            // group (FlClash Tools' first group has no header), two
            // navigation rows — the only rows in Settings that carry
            // leading icons, because they navigate to sub-pages
            // (FLCLASH-SETTINGS.md §7.3). The divider starts at the title
            // edge, past the icon badge.
            SettingsGroup(title = null, contentPadding = PaddingValues(0.dp), compactHeader = true) {
                ListRow(
                    title = uiText("通用", "General", "Общие"),
                    subtitle = uiText("语言、外观、连接、测速", "Language, appearance, connection, speed test", "Язык, оформление, подключение, скорость"),
                    icon = Icons.Rounded.Tune,
                    onClick = onOpenGeneral,
                )
                GroupDivider(startIndent = ListRowIconTitleIndent)
                ListRow(
                    title = uiText("高级", "Advanced", "Расширенные"),
                    subtitle = uiText("网络、路由、节点、数据备份", "Network, routing, nodes, data & backup", "Сеть, маршрутизация, узлы, данные и копии"),
                    icon = Icons.Rounded.Build,
                    onClick = onOpenAdvanced,
                )
            }
        }
        item(key = "settings-logs") {
            // Moved up from 高级 → 诊断 (b5): the log viewer and the
            // request log are the first thing a user needs when a site
            // won't open, so they live one tap from the tab bar. The
            // Advanced 诊断 group keeps 系统诊断 / VPN 权限 / 核心资产;
            // the two log rows live in exactly one place, here.
            SettingsGroup(title = uiText("日志", "Logs", "Журналы"), contentPadding = PaddingValues(0.dp), compactHeader = true) {
                ListRow(
                    title = uiText("查看日志", "View logs", "Просмотр журналов"),
                    subtitle = uiText("本机保存的运行日志。", "Logs saved on this phone.", "Журналы, сохранённые на телефоне."),
                    icon = Icons.Rounded.Article,
                    onClick = onViewLogs,
                )
                GroupDivider(startIndent = ListRowIconTitleIndent)
                ListRow(
                    title = uiText("请求日志", "Request log", "Журнал запросов"),
                    subtitle = uiText("每次请求的去向与出口。", "Where each request went, and via which outbound.", "Куда ушёл каждый запрос и через какой выход."),
                    icon = Icons.Rounded.ReceiptLong,
                    onClick = onOpenRequestLog,
                )
            }
        }
        item(key = "settings-data") {
            // Backup & reset (Hiddify settings_page.dart:146-173 keeps
            // them one tap from the root): both rows navigate — export /
            // restore live on BackupSettingsScreen, the destructive
            // confirm on ResetSettingsScreen. The full-backup capability
            // itself is unchanged (same callbacks as the Advanced backup
            // group, wired by the coordinator on the sub-pages).
            SettingsGroup(title = uiText("备份与重置", "Backup & reset", "Резервная копия и сброс"), contentPadding = PaddingValues(0.dp), compactHeader = true) {
                ListRow(
                    title = uiText("配置备份", "Settings backup", "Копия настроек"),
                    subtitle = uiText(
                        "把节点、订阅、规则和设置导出成文件，或从文件恢复。",
                        "Export nodes, subscriptions, rules and settings to a file, or restore from one.",
                        "Экспорт узлов, подписок, правил и настроек в файл или восстановление из файла.",
                    ),
                    icon = Icons.Rounded.Backup,
                    onClick = onOpenBackup,
                )
                GroupDivider(startIndent = ListRowIconTitleIndent)
                ListRow(
                    title = uiText("重置设置", "Reset settings", "Сбросить настройки"),
                    subtitle = uiText("把所有设置恢复成默认值；订阅、节点和规则都不动。", "Restores all settings to their defaults; subscriptions, nodes and rules are untouched.", "Возвращает все настройки к значениям по умолчанию; подписки, узлы и правила не трогаются."),
                    icon = Icons.Rounded.RestartAlt,
                    onClick = onOpenReset,
                )
            }
        }
    }
}

/**
 * 配置备份 sub-page (Apple redo): the root row only navigates here; the
 * export / restore actions themselves live on this page. The callbacks
 * are the same full-backup capability the Advanced backup group uses.
 */
@Composable
internal fun BackupSettingsScreen(
    padding: PaddingValues,
    onBack: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = rememberRetainedLazyListState(),
        contentPadding = screenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.SectionGap),
    ) {
        item(key = "backup-topbar") {
            AppTopBar(title = uiText("配置备份"), onBack = onBack)
        }
        item(key = "backup-info") {
            SettingsGroup(title = null, contentPadding = SettingsRowGroupPadding, compactHeader = true) {
                SettingInfoRow(
                    title = uiText("配置备份", "Settings backup", "Копия настроек"),
                    subtitle = uiText(
                        "把节点、订阅、规则和设置导出成文件，或从文件恢复。",
                        "Export nodes, subscriptions, rules and settings to a file, or restore from one.",
                        "Экспорт узлов, подписок, правил и настроек в файл или восстановление из файла.",
                    ),
                )
            }
        }
        item(key = "backup-actions") {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.Large)) {
                PrimaryActionButton(
                    text = uiText("导出备份", "Export backup", "Экспорт копии"),
                    onClick = onExportBackup,
                )
                OutlinedActionButton(
                    text = uiText("从文件恢复", "Restore from file", "Восстановить из файла"),
                    onClick = onImportBackup,
                )
            }
        }
        item(key = "backup-footnote") {
            Text(
                text = uiText(
                    "备份文件包含节点密码和订阅链接，请妥善保管。",
                    "The backup file contains node passwords and subscription links — keep it safe.",
                    "Файл копии содержит пароли узлов и ссылки подписок — храните его в безопасности.",
                ),
                color = TextSecondary,
                fontSize = SettingsTokens.FootnoteSize,
                lineHeight = SettingsTokens.FootnoteLine,
            )
        }
    }
}

/**
 * 重置设置 sub-page (Apple redo): the full warning text that used to sit
 * inside the root page's confirm dialog is the page copy here; the
 * destructive button still opens that same confirm dialog before
 * anything is reset.
 */
@Composable
internal fun ResetSettingsScreen(
    padding: PaddingValues,
    onBack: () -> Unit,
    onResetSettings: () -> Unit,
) {
    var showResetConfirm by rememberSaveable { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = rememberRetainedLazyListState(),
        contentPadding = screenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.SectionGap),
    ) {
        item(key = "reset-topbar") {
            AppTopBar(title = uiText("重置设置"), onBack = onBack)
        }
        item(key = "reset-info") {
            SettingsGroup(title = null, contentPadding = SettingsRowGroupPadding, compactHeader = true) {
                SettingInfoRow(
                    title = uiText("重置设置", "Reset settings", "Сбросить настройки"),
                    subtitle = uiText(
                        "所有设置恢复成默认值，订阅、节点和规则都不动。这个操作不能撤销。\n\n将被清除的内容包括：Tailscale 密钥、WebDAV 服务器账号和密码（自动备份随之关闭）、以及手写自定义配置文本——这些都没有备份，清除后无法恢复。",
                        "All settings go back to their defaults. Subscriptions, nodes and rules are untouched. This can't be undone.\n\nThis also clears your Tailscale key, WebDAV server account and password (automatic backup stops with it), and hand-written custom config text — none of these are backed up, and they can't be recovered after clearing.",
                        "Все настройки вернутся к значениям по умолчанию. Подписки, узлы и правила не трогаются. Отменить нельзя.\n\nПри этом будут удалены ключ Tailscale, учётная запись и пароль сервера WebDAV (автобэкап тоже отключится) и ручная пользовательская конфигурация — их резервной копии нет, восстановить не получится.",
                    ),
                )
            }
        }
        item(key = "reset-actions") {
            // Destructive action: PrimaryActionButton takes no colour
            // override and OutlinedActionButton no text colour, so this
            // is OutlinedActionButton's exact shape/tokens with the
            // label dyed Error.
            Button(
                onClick = { showResetConfirm = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = ButtonHeight.Medium),
                shape = Radius.SmallShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ControlSurfaceStrongColor,
                    contentColor = Error,
                ),
            ) {
                Text(
                    uiText("重置设置", "Reset settings", "Сбросить настройки"),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = TypeScale.Body,
                )
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(uiText("重置设置？", "Reset settings?", "Сбросить настройки?")) },
            text = {
                Text(
                    uiText(
                        "所有设置恢复成默认值，订阅、节点和规则都不动。这个操作不能撤销。\n\n将被清除的内容包括：Tailscale 密钥、WebDAV 服务器账号和密码（自动备份随之关闭）、以及手写自定义配置文本——这些都没有备份，清除后无法恢复。",
                        "All settings go back to their defaults. Subscriptions, nodes and rules are untouched. This can't be undone.\n\nThis also clears your Tailscale key, WebDAV server account and password (automatic backup stops with it), and hand-written custom config text — none of these are backed up, and they can't be recovered after clearing.",
                        "Все настройки вернутся к значениям по умолчанию. Подписки, узлы и правила не трогаются. Отменить нельзя.\n\nПри этом будут удалены ключ Tailscale, учётная запись и пароль сервера WebDAV (автобэкап тоже отключится) и ручная пользовательская конфигурация — их резервной копии нет, восстановить не получится.",
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirm = false
                        onResetSettings()
                    },
                ) {
                    Text(uiText("重置", "Reset", "Сбросить"), color = Error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(uiText("取消", "Cancel", "Отмена"))
                }
            },
        )
    }
}

/** Host part of a delay-test URL for the settings subtitle; falls back to the raw value when it doesn't parse. */
private fun delayTestHost(url: String): String =
    runCatching { java.net.URI(url.trim()).host }.getOrNull().orEmpty().ifBlank { url }

/** G4: whether Android currently ignores battery optimizations for this app — the same value WifiRulesScreen.kt:269 reads. */
private fun isBatteryUnrestricted(context: Context): Boolean =
    runCatching {
        (context.getSystemService(Context.POWER_SERVICE) as PowerManager)
            .isIgnoringBatteryOptimizations(context.packageName)
    }.getOrDefault(false)

/** G4: opens the system battery-optimization page for this app (same target as WifiRulesScreen's requestUnrestrictedBattery). */
@SuppressLint("BatteryLife")
private fun requestUnrestrictedBattery(context: Context) {
    val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
    if (!openSystemSettings(context, direct)) openSystemSettings(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
}

/** G4: start a system settings page from the UI context (mirrors WifiRulesScreen.openSettings). */
private fun openSystemSettings(context: Context, intent: Intent): Boolean = runCatching {
    val activity = context.findActivity()
    if (activity != null) activity.startActivity(intent) else context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}.isSuccess

/** G4: the UI's context can be a wrapper (the app's language), not the activity itself. */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Outbound-mode labels (same product words as the Home quick-settings sheet's picker). */
@Composable
private fun proxyModeTitle(mode: ProxyMode): String = when (mode) {
    ProxyMode.Smart -> uiText("智能分流", "Smart routing", "Умная маршрутизация")
    ProxyMode.Global -> uiText("全局代理", "Global proxy", "Глобальный прокси")
    ProxyMode.PerApp -> uiText("分应用代理", "Per-app proxy", "Прокси по приложениям")
}

@Composable
private fun proxyModeDescription(mode: ProxyMode): String = when (mode) {
    ProxyMode.Smart -> uiText("按规则自动分流", "Routes by rules automatically", "Маршрутизация по правилам автоматически")
    ProxyMode.Global -> uiText("所有流量都走代理", "All traffic goes through the proxy", "Весь трафик идёт через прокси")
    ProxyMode.PerApp -> uiText("只代理选中的应用", "Only the picked apps use the proxy", "Только выбранные приложения используют прокси")
}

/** Outbound-mode picker (settings reorg): the same three modes as the Home quick-settings sheet, picking one applies it at once. */
@Composable
private fun ProxyModeDialog(
    selected: ProxyMode,
    onDismiss: () -> Unit,
    onSelect: (ProxyMode) -> Unit,
) {
    ChoiceDialogFrame(
        icon = Icons.Rounded.Tune,
        title = uiText("出站模式", "Outbound mode", "Исходящий режим"),
        subtitle = uiText("流量怎么走代理。", "How traffic goes through the proxy.", "Как трафик идёт через прокси."),
        note = null,
        // Tapping a card applies it at once (like the quick-settings
        // sheet's picker); the only button closes the dialog.
        canSave = true,
        onDismiss = onDismiss,
        onSave = onDismiss,
        saveText = uiText("完成", "Done", "Готово"),
        dismissText = null,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.Medium)) {
            ChoiceOptionCard(
                icon = Icons.Rounded.Tune,
                title = proxyModeTitle(ProxyMode.Smart),
                subtitle = proxyModeDescription(ProxyMode.Smart),
                selected = selected == ProxyMode.Smart,
                onClick = { onSelect(ProxyMode.Smart) },
            )
            ChoiceOptionCard(
                icon = Icons.Rounded.Public,
                title = proxyModeTitle(ProxyMode.Global),
                subtitle = proxyModeDescription(ProxyMode.Global),
                selected = selected == ProxyMode.Global,
                onClick = { onSelect(ProxyMode.Global) },
            )
            ChoiceOptionCard(
                icon = Icons.Rounded.Apps,
                title = proxyModeTitle(ProxyMode.PerApp),
                subtitle = proxyModeDescription(ProxyMode.PerApp),
                selected = selected == ProxyMode.PerApp,
                onClick = { onSelect(ProxyMode.PerApp) },
            )
        }
    }
}

@Composable
internal fun GeneralSettingsScreen(
    padding: PaddingValues,
    settings: AppSettings,
    lightThemeEnabled: Boolean,
    appVersion: String,
    updateBadge: Boolean = false,
    message: String?,
    onBack: () -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onToggleTheme: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenAutoSelect: () -> Unit = {},
    onOpenSystemVpnSettings: () -> Unit = {},
    onDelayTestChange: (String, Int) -> Unit = { _, _ -> },
    /** Settings reorg: canonical home for the auto-connect switch that used to live only in the Home quick-settings sheet (same value, two entries). Auto-reconnect left the UI in the 2026-12-06 settings subtraction (#2, baked on). */
    onAutoConnectChange: (Boolean) -> Unit = {},
    /** G1: opens the speed-test dialog (B track's settingsMode; the coordinator wires it at merge — this call must not depend on that parameter existing). */
    onOpenSpeedTest: () -> Unit = {},
    /** 2026-12-05: the hide-timeout-nodes switch moved here from the Nodes top bar, into the Speed test group next to the test defaults. */
    onHideTimeoutChange: (Boolean) -> Unit = {},
    /** Layout audit 2026-12-05 (IA regroup): Wi-Fi auto connect/disconnect rules moved here from Advanced → Network — same family as the auto-connect toggles above. */
    onOpenWifiRules: () -> Unit = {},
    /** Layout audit 2026-12-05 (IA regroup): the quick-settings tile row moved here from Advanced → Network — it is a system integration, not a network setting. */
    onAddQuickSettingsTile: () -> Unit = {},
    /**
     * F7 anchor: when non-null, scrolls once to the item with this key
     * (e.g. "general-speed-test"); the caller clears it via
     * [onScrollTargetConsumed].
     */
    scrollToItemKey: String? = null,
    onScrollTargetConsumed: () -> Unit = {},
) {
    var showAlwaysOnDialog by rememberSaveable { mutableStateOf(false) }
    var showLanguageDialog by rememberSaveable { mutableStateOf(false) }
    var showDelayTestDialog by rememberSaveable { mutableStateOf(false) }
    var showQuickTileDialog by rememberSaveable { mutableStateOf(false) }

    // G4: battery-optimization status, refreshed whenever the page resumes
    // (the user comes back from the system page with it changed).
    val context = LocalContext.current
    var batteryUnrestricted by remember { mutableStateOf(isBatteryUnrestricted(context)) }
    LifecycleResumeEffect(Unit) {
        batteryUnrestricted = isBatteryUnrestricted(context)
        onPauseOrDispose { }
    }

    // Auto-select state for the nav row below (moved here from the Nodes
    // page: it is a connection-behaviour setting, not a node-list action).
    val autoSelectSubtitle = when {
        !settings.autoSelect.enabled -> uiText(
            "已关闭，手动选择节点。",
            "Off — pick a node by hand.",
            "Выкл. — узел выбирается вручную.",
        )
        settings.autoSelect.manualPaused -> uiText(
            "已启用 · 手动选择已暂停切最优",
            "On · manual choice paused better-switch",
            "Вкл. · ручной выбор приостановил переход на лучший",
        )
        settings.autoSelect.regionMode == AutoRegionMode.Preferred && settings.autoSelect.regions.isNotEmpty() ->
            uiText(
                "已启用 · 优先 ${settings.autoSelect.regions.joinToString("、")}",
                "On · prefer ${settings.autoSelect.regions.joinToString(", ")}",
                "Вкл. · сначала ${settings.autoSelect.regions.joinToString(", ")}",
            )
        settings.autoSelect.regionMode == AutoRegionMode.KeepCurrent -> uiText(
            "已启用 · 保持当前地区",
            "On · keep the current region",
            "Вкл. · текущий регион",
        )
        else -> uiText(
            "已启用 · 全部地区",
            "On · all regions",
            "Вкл. · все регионы",
        )
    }

    // F7 anchor: the list state is captured so a scroll target (e.g. the
    // Speed test group) can be jumped to once on entry. After the
    // 2026-12-05 IA regroup the group sits after topbar, the optional
    // message banner, appearance-language and connection — index 3
    // without the banner, 4 with it. Keep in sync with the item order
    // below.
    val generalListState = rememberRetainedLazyListState()
    LaunchedEffect(scrollToItemKey) {
        if (scrollToItemKey == "general-speed-test") {
            generalListState.scrollToItem(3 + if (!message.isNullOrBlank()) 1 else 0)
            onScrollTargetConsumed()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = generalListState,
        contentPadding = screenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.SectionGap),
    ) {
        item(key = "general-topbar") {
            AppTopBar(title = uiText("通用"), onBack = onBack)
        }
        if (!message.isNullOrBlank()) {
            item(key = "general-message") {
                NoteBox(text = message)
            }
        }
        // Grouping (layout audit 2026-12-05, IA regroup): items are
        // clustered by function type — appearance & language, connection
        // behaviour, speed tests, system integrations, about. Headers
        // name the function family, not the single row inside them.
        item(key = "general-appearance-language") {
            SettingsGroup(title = uiText("外观与语言", "Appearance & language", "Оформление и язык"), contentPadding = SettingsRowGroupPadding, compactHeader = true) {
                SettingActionRow(
                    title = uiText("界面语言"),
                    subtitle = if (settings.language == AppLanguage.System) {
                        uiText("使用 Android 系统语言。")
                    } else {
                        languageNativeName(settings.language)
                    },
                    actionText = uiText("更改", "Change", "Изменить"),
                    onAction = { showLanguageDialog = true },
                )
                GroupDivider(startIndent = 0.dp)
                SettingToggleRow(
                    title = uiText("深色模式", "Dark mode", "Тёмная тема"),
                    subtitle = uiText(
                        "没选过就跟随手机；点一下固定为深色或浅色。",
                        "Follows the phone until you pick one; tap to pin dark or light.",
                        "Пока не выбрано — как в телефоне; нажмите, чтобы закрепить тёмную или светлую.",
                    ),
                    checked = !lightThemeEnabled,
                    onToggle = onToggleTheme,
                )
            }
        }
        item(key = "general-connection") {
            SettingsGroup(title = uiText("连接", "Connection", "Подключение"), contentPadding = SettingsRowGroupPadding, compactHeader = true) {
                // Moved from the Nodes page (ServersScreen): auto-select is
                // connection behaviour — FlClash General's Connection
                // section (general.dart:412-417) holds the same kind of
                // item. First in the section: it affects every connection.
                // A nav row with no leading icon: FlClash's General page
                // carries no icons on any row (§7.3).
                SettingNavRow(
                    title = uiText("自动选择节点", "Auto-select node", "Автовыбор узла"),
                    subtitle = autoSelectSubtitle,
                    onClick = onOpenAutoSelect,
                )
                GroupDivider(startIndent = 0.dp)
                // Settings reorg: these two switches lived only in the
                // Home quick-settings sheet. The sheet keeps them as
                // shortcuts; this is their canonical home. Copy is
                // post-2026-12-04-13:08: the trigger is boot/update only,
                // opening the app no longer auto-connects (the sheet's
                // "打开应用时恢复上次线路" subtitle is stale — flagged in
                // HIDDIFY-SETTINGS-LOG.md for the coordinator, MainScreens
                // is C-track's file).
                SettingToggleRow(
                    title = uiText("启动后自动连接", "Auto-connect on launch", "Автоподключение"),
                    subtitle = uiText(
                        "开机或更新后自动连接上次的节点。",
                        "Connects to the last node after boot or an update.",
                        "После загрузки или обновления подключается к последнему узлу.",
                    ),
                    checked = settings.autoConnectOnLaunch,
                    onToggle = { onAutoConnectChange(!settings.autoConnectOnLaunch) },
                )
                GroupDivider(startIndent = 0.dp)
                // IA regroup 2026-12-05: moved from Advanced → Network.
                // Auto connect/disconnect by Wi-Fi is connection behaviour,
                // the same family as the two toggles above — it was the
                // odd one out among DNS / Tailscale rows.
                SettingActionRow(
                    title = uiText("按 Wi-Fi 自动连接或断开", "Auto by Wi-Fi", "Авто по Wi-Fi"),
                    subtitle = wifiRulesSummary(),
                    actionText = uiText("设置", "Set up", "Настроить"),
                    onAction = onOpenWifiRules,
                )
            }
        }
        item(key = "general-speed-test") {
            SettingsGroup(title = uiText("测速", "Speed test", "Проверка скорости"), contentPadding = SettingsRowGroupPadding, compactHeader = true) {
                SettingActionRow(
                    // a8 (FlClash general delayTestTimeout + per-group
                    // testUrl): the delay-test probe address + timeout.
                    // The subtitle shows the host, not the full URL — a
                    // long URL would squeeze the row. IA regroup
                    // 2026-12-05: moved here from the Connection group so
                    // both kinds of test live in one group.
                    title = uiText("延迟测速", "Latency test", "Проверка задержки"),
                    subtitle = uiText(
                        "测速地址 ${delayTestHost(settings.delayTestUrl)}。",
                        "Test URL ${delayTestHost(settings.delayTestUrl)}.",
                        "Адрес проверки ${delayTestHost(settings.delayTestUrl)}.",
                    ),
                    actionText = uiText("设置", "Set up", "Настроить"),
                    onAction = { showDelayTestDialog = true },
                )
                GroupDivider(startIndent = 0.dp)
                // G1 (Hiddify general_page.dart:119-130): one summary row for
                // the speed-test defaults, opening the dialog. Since
                // 2026-12-05 the dialog's settingsMode persists size, scope
                // and the retest switch (the whole adjustment page moved
                // into Settings), so the row quotes size + scope — both
                // stored values, never a value that isn't stored.
                SettingNavRow(
                    title = uiText("测速", "Speed test", "Проверка скорости"),
                    subtitle = uiText(
                        "每代理数据量 ${settings.speedTestSizeMb} MB · ${
                            when (settings.speedTestScope) {
                                com.mallocgfw.app.model.SpeedTestScope.Top5 -> "最快 5 个"
                                com.mallocgfw.app.model.SpeedTestScope.Top10 -> "最快 10 个"
                                com.mallocgfw.app.model.SpeedTestScope.Top20 -> "最快 20 个"
                                com.mallocgfw.app.model.SpeedTestScope.All -> "全部"
                            }
                        }",
                        "Data per proxy: ${settings.speedTestSizeMb} MB · ${
                            when (settings.speedTestScope) {
                                com.mallocgfw.app.model.SpeedTestScope.Top5 -> "fastest 5"
                                com.mallocgfw.app.model.SpeedTestScope.Top10 -> "fastest 10"
                                com.mallocgfw.app.model.SpeedTestScope.Top20 -> "fastest 20"
                                com.mallocgfw.app.model.SpeedTestScope.All -> "all"
                            }
                        }",
                        "Трафик на прокси: ${settings.speedTestSizeMb} МБ",
                    ),
                    onClick = onOpenSpeedTest,
                )
                GroupDivider(startIndent = 0.dp)
                // 2026-12-05 (user decision): the hide-timeout switch
                // moved here from the Nodes top bar, in the same group
                // as the speed-test defaults above. Same stored value
                // (settings.hideTimeoutProxies) and same semantics —
                // display filter only, nodes stay stored, untested
                // nodes still show.
                SettingToggleRow(
                    title = uiText("隐藏超时节点", "Hide timed-out nodes", "Скрывать узлы с таймаутом"),
                    subtitle = uiText(
                        "延迟测速超时的节点不在列表里显示；未测过的照常显示。",
                        "Nodes whose latency test timed out are hidden from the list; untested nodes still show.",
                        "Узлы, чья проверка задержки истекла по тайм-ауту, скрываются из списка; непроверенные показываются.",
                    ),
                    checked = settings.hideTimeoutProxies,
                    onToggle = { onHideTimeoutChange(!settings.hideTimeoutProxies) },
                )
            }
        }
        item(key = "general-system") {
            // IA regroup 2026-12-05: the three rows that leave the app for
            // a system surface (Always-on VPN, battery whitelist, system
            // quick-settings tile) form their own group, apart from the
            // in-app connection behaviour above. This also separates the
            // two near-identical names — 开机自动连接 (system Always-on
            // VPN, here) vs 启动后自动连接 (app behaviour, Connection
            // group) — which used to sit two rows apart in one group.
            SettingsGroup(title = uiText("系统", "System", "Система"), contentPadding = SettingsRowGroupPadding, compactHeader = true) {
                SettingActionRow(
                    title = uiText("开机自动连接", "Connect on boot", "Подключение при загрузке"),
                    subtitle = uiText(
                        "系统设置：使用系统的“始终开启的 VPN”，开机后自动连接上次的节点。",
                        "System setting: uses Android's Always-on VPN to connect to the last node after the phone starts.",
                        "Системная настройка: использует «Постоянную VPN» Android: после загрузки подключается к последнему узлу.",
                    ),
                    actionText = uiText("设置", "Set up", "Настроить"),
                    onAction = { showAlwaysOnDialog = true },
                )
                GroupDivider(startIndent = 0.dp)
                // G4 (Hiddify BatteryOptimizationWidget): the same system
                // setting and the same status WifiRulesScreen.kt:269 shows
                // deep in the diagnostics page — a second entry on purpose
                // (a1 request-log precedent), so a user whose VPN gets
                // killed in the background finds it here first.
                SettingActionRow(
                    title = uiText("电池优化", "Battery optimization", "Оптимизация батареи"),
                    subtitle = if (batteryUnrestricted) {
                        uiText("已设为不受限制，后台连接更可靠。", "Unrestricted: the connection stays up in the background.", "Без ограничений: соединение в фоне надёжнее.")
                    } else {
                        uiText("建议设为不受限制，否则系统可能在后台断开 VPN。", "Recommended: otherwise Android may stop the VPN in the background.", "Рекомендуется: иначе Android может отключить VPN в фоне.")
                    },
                    actionText = if (batteryUnrestricted) uiText("已设置", "Done", "Готово") else uiText("设置", "Set", "Настроить"),
                    actionEnabled = !batteryUnrestricted,
                    onAction = { requestUnrestrictedBattery(context) },
                )
                GroupDivider(startIndent = 0.dp)
                SettingActionRow(
                    title = "快捷开关",
                    subtitle = "添加到系统下拉菜单。",
                    actionText = "添加",
                    onAction = { showQuickTileDialog = true },
                )
            }
        }
        item(key = "general-about") {
            SettingsGroup(title = uiText("关于", "About", "О приложении"), contentPadding = SettingsRowGroupPadding, compactHeader = true) {
                SettingActionRow(
                    title = uiText("关于 $APP_BRAND_NAME", "About $APP_BRAND_NAME", "О $APP_BRAND_NAME"),
                    subtitle = uiText(
                        "版本 $appVersion · 检查更新、开源许可",
                        "Version $appVersion · updates, licenses",
                        "Версия $appVersion · обновления, лицензии",
                    ),
                    actionText = uiText("查看", "Open", "Открыть"),
                    onAction = onOpenAbout,
                    badge = updateBadge,
                )
            }
        }
    }

    if (showAlwaysOnDialog) {
        AlwaysOnVpnDialog(
            onDismiss = { showAlwaysOnDialog = false },
            onOpenSettings = {
                showAlwaysOnDialog = false
                onOpenSystemVpnSettings()
            },
        )
    }

    if (showLanguageDialog) {
        LanguageDialog(
            selected = settings.language,
            onDismiss = { showLanguageDialog = false },
            onConfirm = { language ->
                onLanguageChange(language)
                showLanguageDialog = false
            },
        )
    }

    if (showDelayTestDialog) {
        DelayTestSettingsDialog(
            initialUrl = settings.delayTestUrl,
            onDismiss = { showDelayTestDialog = false },
            onConfirm = { url ->
                showDelayTestDialog = false
                // The timeout is built in now (#4); pass the stored value
                // through unchanged so this save only moves the URL.
                onDelayTestChange(url, settings.delayTestTimeoutSeconds)
            },
        )
    }

    if (showQuickTileDialog) {
        QuickTileDialog(
            // Android 13+ lets apps ask to add a tile; older versions need the manual steps.
            canRequest = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU,
            onDismiss = { showQuickTileDialog = false },
            onContinue = {
                showQuickTileDialog = false
                onAddQuickSettingsTile()
            },
        )
    }
}
@Composable
internal fun AdvancedSettingsScreen(
    padding: PaddingValues,
    settings: AppSettings,
    coreVersion: String?,
    coreAbi: String?,
    coreStatus: XrayCoreStatus,
    systemVersion: String,
    appVersion: String,
    syncInFlight: Boolean,
    mcpRunning: Boolean,
    message: String?,
    onBack: () -> Unit,
    onSyncNow: () -> Unit,
    onOpenRules: () -> Unit,
    onOpenPerApp: () -> Unit,
    onDnsChange: (AppDnsMode, String) -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenPermission: () -> Unit,
    onOpenTailscale: () -> Unit,
    onOpenMcp: () -> Unit,
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onSaveWebDavConfig: (String, String, String) -> Unit = { _, _, _ -> },
    onClearWebDav: () -> Unit = {},
    onToggleWebDavAutoBackup: (Boolean) -> Unit = {},
    onTestWebDav: () -> Unit = {},
    onBackupToWebDav: () -> Unit = {},
    onRestoreFromWebDav: () -> Unit = {},
    /** F6: anonymous settings export / import (ConfigBackup exportSettingsAnonymized / parseSettings); wired by the coordinator. */
    onExportSettingsAnonymized: () -> Unit = {},
    onImportSettingsAnonymized: () -> Unit = {},
    /** Manual (Local-group) nodes; the row opens Settings → 手动节点. */
    manualNodeCount: Int = 0,
    onOpenManualNodes: () -> Unit = {},
    onOpenCustomConfig: () -> Unit = {},
    onOpenConfigPreview: () -> Unit = {},
    /** b4: opens the Developer screen; only shown when developer mode is on. */
    onOpenDeveloper: () -> Unit = {},
    /** Settings reorg: the outbound-mode picker lived only in the Home quick-settings sheet; this is its canonical home (same value, two entries). Wired by the coordinator to the current proxyMode + updateProxyMode. */
    proxyMode: ProxyMode = ProxyMode.Smart,
    onSelectProxyMode: (ProxyMode) -> Unit = {},
    /** KeepTop pool info (the switch itself was removed by the 2026-12-06 settings subtraction, #13: baked on). Pool size 0 means no fresh results yet. */
    keepTopCount: Int = 5,
    keepTopPoolSize: Int = 0,
    /** D7: the pool is only "in use" while connected — disconnected, the copy says what the next connect will use. */
    vpnConnected: Boolean = false,
    keepTopRetestEnabled: Boolean = false,
    onRetestKeepTop: () -> Unit = {},
) {
    var showDnsDialog by rememberSaveable { mutableStateOf(false) }
    var showExportDialog by rememberSaveable { mutableStateOf(false) }
    var showWebDavDialog by rememberSaveable { mutableStateOf(false) }
    var showProxyModeDialog by rememberSaveable { mutableStateOf(false) }
    // D6: disconnecting WebDAV wipes the saved server account and
    // password (unrecoverable) and stops auto-backup — confirm first.
    var showClearWebDavConfirm by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = rememberRetainedLazyListState(),
        contentPadding = screenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.SectionGap),
    ) {
        item(key = "advanced-topbar") {
            AppTopBar(title = uiText("高级"), onBack = onBack)
        }
        if (!message.isNullOrBlank()) {
            item(key = "advanced-message") {
                NoteBox(text = message)
            }
        }
        item(key = "advanced-network") {
            SettingsGroup(title = uiText("网络", "Network", "Сеть"), contentPadding = SettingsRowGroupPadding, compactHeader = true) {
                SettingActionRow(
                    title = "自定义 DNS",
                    subtitle = uiText("当前 ${settings.dnsSummary()}。", "Current ${uiText(settings.dnsSummary())}.", "Сейчас ${uiText(settings.dnsSummary())}."),
                    actionText = "编辑",
                    onAction = { showDnsDialog = true },
                )
                GroupDivider(startIndent = 0.dp)
                SettingActionRow(
                    title = "Tailscale",
                    subtitle = if (settings.tailscaleEnabled) uiText("内网穿透与出口节点。", "Tailnet access and exit nodes.", "Доступ к tailnet и выходные узлы.") else uiText("未启用，点击进入设置。", "Not enabled — tap to set up.", "Не включено — нажмите для настройки."),
                    actionText = uiText("进入", "Open", "Открыть"),
                    onAction = onOpenTailscale,
                )
                if (mcpRunning) {
                    GroupDivider(startIndent = 0.dp)
                    SettingActionRow(
                        title = uiText("AI 远程控制（MCP）", "AI remote control (MCP)", "Удалённое управление ИИ (MCP)"),
                        subtitle = mcpSettingsSubtitle(),
                        actionText = uiText("进入", "Open", "Открыть"),
                        onAction = onOpenMcp,
                    )
                }
            }
        }
        item(key = "advanced-rules") {
            SettingsGroup(title = uiText("路由与规则", "Routing & rules", "Маршрутизация и правила"), contentPadding = SettingsRowGroupPadding, compactHeader = true) {
                // Settings reorg: the outbound-mode picker lived only in
                // the Home quick-settings sheet; the Rules group is its
                // canonical home (the sheet keeps it as a shortcut).
                SettingActionRow(
                    title = uiText("出站模式", "Outbound mode", "Исходящий режим"),
                    // Already localized by the helpers; no uiText() wrap.
                    subtitle = "${proxyModeTitle(proxyMode)} · ${proxyModeDescription(proxyMode)}",
                    actionText = uiText("更改", "Change", "Изменить"),
                    onAction = { showProxyModeDialog = true },
                )
                SettingActionRow(
                    title = uiText("路由", "Routing", "Маршрутизация"),
                    subtitle = uiText("哪些网站直连、哪些走代理。", "Which sites go direct and which use the proxy.", "Какие сайты напрямую, а какие через прокси."),
                    actionText = uiText("进入", "Open", "Открыть"),
                    onAction = onOpenRules,
                )
                GroupDivider(startIndent = 0.dp)
                SettingActionRow(
                    title = uiText("分应用代理", "Per-app proxy", "Прокси по приложениям"),
                    subtitle = uiText("选哪些应用走代理。", "Choose which apps use the proxy.", "Выберите приложения, которые идут через прокси."),
                    actionText = uiText("进入", "Open", "Открыть"),
                    onAction = onOpenPerApp,
                )
            }
        }
        item(key = "advanced-manual-nodes") {
            // Manual nodes moved out of the Nodes page (user decision
            // 2026-12-04): the Nodes page shows subscription groups only,
            // and hand-added nodes live here as their own entry, so the
            // page stays clean for subscription-only users. The count
            // keeps the row honest about what is waiting inside.
            SettingsGroup(title = uiText("节点", "Nodes", "Узлы"), contentPadding = SettingsRowGroupPadding, compactHeader = true) {
                // IA regroup 2026-12-05: KeepTop is node-pool behaviour —
                // it moved here from the 路由与规则 group to sit with the
                // other node item （手动节点）. Auto-select stays in
                // General → Connection as the everyday control.
                // KeepTop moved here from the Nodes page footer (user
                // decision 2026-12-04): the page stays clean, the control
                // lives with the other outbound/routing behaviour. Same
                // StateOps value the footer switch wrote — no second copy.
                // Only Round robin is kept (user decision 2026-12-04), so
                // there is no strategy picker anymore.
                SettingInfoRow(
                    title = uiText(
                        "只留最快的 $keepTopCount 个在跑",
                        "Only the fastest $keepTopCount stay running",
                        "Только $keepTopCount самых быстрых остаются в работе",
                    ),
                    subtitle = when {
                        keepTopPoolSize >= 2 -> if (vpnConnected) uiText(
                            "正在用最快的 $keepTopPoolSize 个节点轮流分流；下次连接时按最新测速结果重新选。",
                            "Balancing across the fastest $keepTopPoolSize nodes in turn; the pool is re-picked on the next connect from the latest results.",
                            "Балансировка по $keepTopPoolSize самым быстрым узлам по очереди; пул пересобирается при следующем подключении по свежим замерам.",
                        ) else uiText(
                            // D7: nothing is running while disconnected —
                            // the pool size is what the next connect will use.
                            "下次连接时将用最快的 $keepTopPoolSize 个节点轮流分流；按最新测速结果重新选。",
                            "The next connect will balance across the fastest $keepTopPoolSize nodes in turn; the pool is re-picked from the latest results.",
                            "При следующем подключении балансировка пойдёт по $keepTopPoolSize самым быстрым узлам по очереди; пул пересобирается по свежим замерам.",
                        )
                        keepTopPoolSize == 1 -> if (vpnConnected) uiText(
                            "只有 1 个节点有新鲜测速结果，暂用单节点连接；点“重新测试”测一轮，凑够 2 个就开始分流。",
                            "Only one node has a fresh result, so this runs as a single node for now; tap “Test again” to measure a round — balancing starts once two nodes are measured.",
                            "Свежий замер есть только у одного узла — пока одиночное подключение; нажмите «Проверить снова» — балансировка начнётся, когда будет измерено два узла.",
                        ) else uiText(
                            "只有 1 个节点有新鲜测速结果，下次连接时暂用单节点连接；点“重新测试”测一轮，凑够 2 个就开始分流。",
                            "Only one node has a fresh result, so the next connect runs as a single node for now; tap “Test again” to measure a round — balancing starts once two nodes are measured.",
                            "Свежий замер есть только у одного узла — следующее подключение будет одиночным; нажмите «Проверить снова» — балансировка начнётся, когда будет измерено два узла.",
                        )
                        else -> uiText(
                            "暂无新鲜测速结果，测一轮后再看；凑够 2 个就开始分流。",
                            "No fresh results yet — run a round first; balancing starts once two nodes are measured.",
                            "Свежих замеров пока нет — сначала проверьте узлы; балансировка начнётся, когда будет измерено два узла.",
                        )
                    },
                )
                // Settings subtraction #13: KeepTop is baked on, so the
                // retest action that used to sit under the switch is
                // always shown.
                GroupDivider(startIndent = 0.dp)
                // "重新测试": the footer's retest path — a batch latency
                // run over all subscription nodes (manual runs always
                // test the full set — 问题四). The pool is rebuilt on
                // the next connect from these results.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(ButtonHeight.Small)
                        .clip(Radius.PillShape)
                        .background(if (keepTopRetestEnabled) SurfaceHigh else ControlSurfaceColor)
                        .then(if (keepTopRetestEnabled) Modifier.clickable(onClick = onRetestKeepTop) else Modifier)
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
                            tint = if (keepTopRetestEnabled) Primary else TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = uiText("重新测试", "Test again", "Проверить снова"),
                            color = if (keepTopRetestEnabled) TextPrimary else TextSecondary,
                            fontSize = TypeScale.Body,
                            lineHeight = TypeScale.BodyLine,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }

                GroupDivider(startIndent = 0.dp)
                SettingActionRow(
                    title = uiText("手动节点", "Manual nodes", "Узлы вручную"),
                    subtitle = if (manualNodeCount > 0) {
                        uiText("共 $manualNodeCount 个手动节点。", "$manualNodeCount manual nodes.", "Узлов вручную: $manualNodeCount.")
                    } else {
                        uiText("还没有手动节点，点进入添加。", "No manual nodes yet — tap to add one.", "Пока нет узлов, добавленных вручную.")
                    },
                    actionText = uiText("进入", "Open", "Открыть"),
                    onAction = onOpenManualNodes,
                )
            }
        }
        // 用户定 2026-12-04：自定义配置对高级用户可见，不进开发者门控；
        // 只有运行时预览是调试入口，仍只在开发者模式开启时出现。
        item(key = "advanced-custom-config") {
            // Hand-written full Xray config + runtime preview (a4, FlClash
            // custom profile / preview): the editor replaces the generated
            // config wholesale; the preview shows what the core runs.
            SettingsGroup(title = uiText("高级配置", "Advanced config", "Расширенная конфигурация"), contentPadding = SettingsRowGroupPadding, compactHeader = true) {
                SettingActionRow(
                    title = uiText("自定义配置", "Custom config", "Пользовательская конфигурация"),
                    subtitle = if (settings.customConfigEnabled) {
                        uiText("已启用：核心使用手写配置。", "Enabled: the core uses your hand-written config.", "Включено: ядро использует вашу конфигурацию.")
                    } else {
                        uiText("手写完整 Xray 配置，替代自动生成。", "Write the full Xray config yourself, replacing the generated one.", "Напишите полную конфигурацию Xray сами вместо сгенерированной.")
                    },
                    actionText = uiText("进入", "Open", "Открыть"),
                    onAction = onOpenCustomConfig,
                )
                if (settings.developerMode) {
                    GroupDivider(startIndent = 0.dp)
                    SettingActionRow(
                        title = uiText("运行时预览", "Runtime preview", "Предпросмотр"),
                        subtitle = uiText("查看核心实际运行的配置。", "See the config the core is actually running.", "Посмотреть конфигурацию, которую реально выполняет ядро."),
                        actionText = uiText("查看", "View", "Просмотр"),
                        onAction = onOpenConfigPreview,
                    )
                }
            }
        }
        item(key = "advanced-diagnostics") {
            // Was "界面": these rows are diagnostics and core build
            // info, not interface settings. FlClash's equivalent is the
            // "Logs and diagnostics" section (general.dart:421). The log
            // rows used to live here too; b5 moved them up to the
            // Settings root (one tap from the tab bar), so they are not
            // duplicated — 查看日志 / 请求日志 live in exactly one place.
            // The core assets info row stays here rather than moving to
            // About: FlClash puts core links in About, but Hopoint users
            // already find the build here, and moving it would change
            // where it lives.
            SettingsGroup(title = uiText("诊断", "Diagnostics", "Диагностика"), contentPadding = SettingsRowGroupPadding, compactHeader = true) {
                SettingActionRow(
                    title = uiText("VPN 权限", "VPN permission", "Разрешение VPN"),
                    subtitle = uiText("系统 VPN 授权状态。", "System VPN authorization status.", "Статус разрешения системного VPN."),
                    actionText = uiText("进入", "Open", "Открыть"),
                    onAction = onOpenPermission,
                )
                // 用户定 2026-12-04：系统诊断也进开发者门控——它是调试入口，
                // 不再是新手的“修连接”路径。IA regroup 2026-12-05: moved
                // below VPN 权限 — the one diagnostics row everyday users
                // actually need comes first now.
                if (settings.developerMode) {
                    GroupDivider(startIndent = 0.dp)
                    SettingActionRow(
                        title = uiText("系统诊断", "System diagnostics", "Системная диагностика"),
                        subtitle = uiText("故障分析与连接检查。", "Fault analysis and connection checks.", "Анализ неисправностей и проверка соединения."),
                        actionText = uiText("进入", "Open", "Открыть"),
                        onAction = onOpenDiagnostics,
                    )
                }
                // b4: the developer entry only exists while developer mode
                // is on (FlClash tools.dart:57 shows its developer item the
                // same way). 系统诊断 is gated the same way (user decision
                // 2026-12-04): it is a debugging entry, not the
                // beginner's "fix my connection" path.
                if (settings.developerMode) {
                    GroupDivider(startIndent = 0.dp)
                    SettingActionRow(
                        title = uiText("开发者模式", "Developer mode", "Режим разработчика"),
                        subtitle = uiText("调试入口：日志级别、运行时预览与系统诊断。", "Debug entry: log level, runtime preview and system diagnostics.", "Отладка: уровень журнала, предпросмотр и системная диагностика."),
                        actionText = uiText("进入", "Open", "Открыть"),
                        onAction = onOpenDeveloper,
                    )
                }
                GroupDivider(startIndent = 0.dp)
                SettingInfoRow(
                    title = "核心资产",
                    subtitle = buildString {
                        append(uiText("官方编译产物 · "))
                        append((coreVersion ?: "Xray").trim())
                        append(" · ")
                        append(coreAbi ?: uiText("未初始化"))
                        append(" · ")
                        append(uiText(coreStatus.label()))
                        append('\n')
                        append(systemVersion)
                        append(" · ")
                        append(APP_BRAND_NAME)
                        append(' ')
                        append(appVersion)
                    },
                )
            }
        }
        item(key = "advanced-backup") {
            SettingsGroup(title = uiText("数据与备份", "Data & backup", "Данные и резервная копия"), contentPadding = SettingsRowGroupPadding, compactHeader = true) {
                // IA regroup 2026-12-05: resource sync moved here from
                // the 路由与规则 group — syncing subscriptions / rules /
                // Geo data is a data operation, like backup below.
                SettingActionRow(
                    title = "规则资源同步",
                    subtitle = if (syncInFlight) {
                        "正在后台同步。"
                    } else {
                        "同步订阅、规则和 Geo。"
                    },
                    actionText = if (syncInFlight) "同步中" else "同步",
                    onAction = onSyncNow,
                    actionEnabled = !syncInFlight,
                )
                GroupDivider(startIndent = 0.dp)
                SettingDualActionRow(
                    title = uiText("配置备份", "Settings backup", "Копия настроек"),
                    subtitle = uiText(
                        "把节点、订阅、规则和设置导出成文件，或从文件恢复。",
                        "Export nodes, subscriptions, rules and settings to a file, or restore from one.",
                        "Экспорт узлов, подписок, правил и настроек в файл или восстановление из файла.",
                    ),
                    primaryActionText = uiText("导出", "Export", "Экспорт"),
                    onPrimaryAction = { showExportDialog = true },
                    secondaryActionText = uiText("恢复", "Restore", "Восстановить"),
                    onSecondaryAction = onImportBackup,
                )
                GroupDivider(startIndent = 0.dp)
                // F6 (Hiddify ExportSettingsTile / ImportSettingsTile):
                // settings only, private values stripped — safe to share
                // for troubleshooting. The full backup above and WebDAV
                // below are untouched.
                SettingDualActionRow(
                    title = uiText("匿名导出设置", "Anonymous settings export", "Анонимный экспорт настроек"),
                    subtitle = uiText(
                        "只导出设置，不含订阅链接、密钥和账号；可以发给别人看或排错。",
                        "Exports settings only — no subscription links, keys or accounts — safe to share or send for troubleshooting.",
                        "Только настройки, без ссылок подписок, ключей и аккаунтов: можно показать другим или отправить для разбора.",
                    ),
                    primaryActionText = uiText("导出", "Export", "Экспорт"),
                    onPrimaryAction = onExportSettingsAnonymized,
                    secondaryActionText = uiText("导入", "Import", "Импорт"),
                    onSecondaryAction = onImportSettingsAnonymized,
                )
                GroupDivider(startIndent = 0.dp)
                // WebDAV is the same backup over a sync transport (FlClash
                // parity): the file export above stays the offline base.
                val webDavConfigured = settings.webDavServerUrl.isNotBlank() &&
                    settings.webDavUsername.isNotBlank() && settings.webDavPassword.isNotEmpty()
                val webDavHost = webDavHost(settings.webDavServerUrl)
                val webDavLastBackup = webDavLastBackupText(settings.webDavLastBackupMs)
                SettingActionRow(
                    title = uiText("WebDAV 同步", "WebDAV sync", "Синхронизация WebDAV"),
                    subtitle = if (webDavConfigured) {
                        uiText("服务器 $webDavHost · $webDavLastBackup", "Server $webDavHost · $webDavLastBackup", "Сервер $webDavHost · $webDavLastBackup")
                    } else {
                        uiText(
                            "把备份同步到你自己的 WebDAV 服务器（坚果云、Nextcloud 等），换手机直接恢复。",
                            "Sync backups to your own WebDAV server (Jianguoyun, Nextcloud, …) and restore them on a new phone.",
                            "Синхронизация копий с вашим сервером WebDAV (Jianguoyun, Nextcloud, …) для восстановления на новом телефоне.",
                        )
                    },
                    actionText = uiText("设置", "Set up", "Настроить"),
                    onAction = { showWebDavDialog = true },
                )
                if (webDavConfigured) {
                    GroupDivider(startIndent = 0.dp)
                    SettingActionRow(
                        title = uiText("测试连接", "Test connection", "Проверка соединения"),
                        subtitle = uiText("检查服务器是否连得通、备份目录是否可读写。", "Checks that the server answers and the backup folder is readable.", "Проверяет, отвечает ли сервер и доступна ли папка копий."),
                        actionText = uiText("测试", "Test", "Проверить"),
                        onAction = onTestWebDav,
                    )
                    GroupDivider(startIndent = 0.dp)
                    SettingDualActionRow(
                        title = uiText("WebDAV 备份", "WebDAV backup", "Копия WebDAV"),
                        subtitle = uiText("上传当前配置，或从服务器下载备份恢复。", "Upload the current settings, or download a backup from the server to restore.", "Загрузка текущих настроек или скачивание копии с сервера для восстановления."),
                        primaryActionText = uiText("备份", "Back up", "Сохранить"),
                        onPrimaryAction = onBackupToWebDav,
                        secondaryActionText = uiText("恢复", "Restore", "Восстановить"),
                        onSecondaryAction = onRestoreFromWebDav,
                    )
                    GroupDivider(startIndent = 0.dp)
                    SettingToggleRow(
                        title = uiText("每天自动备份", "Daily auto-backup", "Ежедневный автобэкап"),
                        subtitle = uiText("每天在 Wi-Fi 下充电时，自动把最新配置备份到 WebDAV。", "Automatically backs up the latest settings to WebDAV once a day, on Wi-Fi while charging.", "Автоматически сохраняет последние настройки в WebDAV раз в день, по Wi-Fi во время зарядки."),
                        checked = settings.webDavAutoBackup,
                        onToggle = { onToggleWebDavAutoBackup(!settings.webDavAutoBackup) },
                    )
                    GroupDivider(startIndent = 0.dp)
                    SettingActionRow(
                        title = uiText("断开 WebDAV", "Disconnect WebDAV", "Отключить WebDAV"),
                        subtitle = uiText("清除已保存的服务器地址和账号，自动备份也会关闭。", "Clears the saved server address and account, and turns off auto-backup.", "Очищает сохранённый адрес сервера и аккаунт и выключает автобэкап."),
                        actionText = uiText("断开", "Disconnect", "Отключить"),
                        onAction = { showClearWebDavConfirm = true },
                    )
                }
            }
        }
    }

    if (showDnsDialog) {
        DnsSettingsDialog(
            initialMode = settings.dnsMode,
            initialCustomDns = settings.customDnsValue,
            region = settings.geoRoutingRegion,
            onDismiss = { showDnsDialog = false },
            onConfirm = { dnsMode, customDns ->
                onDnsChange(dnsMode, customDns)
                showDnsDialog = false
            },
        )
    }

    // D6: the row already says what disconnecting does; this is the
    // confirmation before the password is wiped (unrecoverable) and
    // auto-backup stops.
    if (showClearWebDavConfirm) {
        AlertDialog(
            onDismissRequest = { showClearWebDavConfirm = false },
            title = { Text(uiText("断开 WebDAV？", "Disconnect WebDAV?", "Отключить WebDAV?")) },
            text = {
                Text(
                    uiText(
                        "将清除已保存的 WebDAV 服务器地址、账号和密码，并关闭每天自动备份。密码清除后无法找回，需要重新填写才能再用。",
                        "This clears the saved WebDAV server address, account and password, and turns off daily auto-backup. The password can't be recovered after clearing; you'll have to enter it again to use WebDAV.",
                        "Будут удалены сохранённый адрес сервера WebDAV, учётная запись и пароль, а ежедневный автобэкап выключится. Пароль восстановить не получится — чтобы снова пользоваться WebDAV, придётся ввести его заново.",
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearWebDavConfirm = false
                        onClearWebDav()
                    },
                ) {
                    Text(uiText("断开", "Disconnect", "Отключить"), color = Error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearWebDavConfirm = false }) {
                    Text(uiText("取消", "Cancel", "Отмена"))
                }
            },
        )
    }

    if (showProxyModeDialog) {
        ProxyModeDialog(
            selected = proxyMode,
            onDismiss = { showProxyModeDialog = false },
            onSelect = { mode ->
                showProxyModeDialog = false
                onSelectProxyMode(mode)
            },
        )
    }


    if (showExportDialog) {
        ExportBackupDialog(
            onDismiss = { showExportDialog = false },
            onContinue = {
                showExportDialog = false
                onExportBackup()
            },
        )
    }

    if (showWebDavDialog) {
        WebDavSettingsDialog(
            initialServerUrl = settings.webDavServerUrl,
            initialUsername = settings.webDavUsername,
            initialPassword = settings.webDavPassword,
            onDismiss = { showWebDavDialog = false },
            onConfirm = { serverUrl, username, password ->
                showWebDavDialog = false
                onSaveWebDavConfig(serverUrl, username, password)
            },
        )
    }
}

/** Host part of a WebDAV server URL for the settings row; falls back to the raw value when it doesn't parse. */
private fun webDavHost(serverUrl: String): String =
    runCatching { java.net.URI(serverUrl.trim()).host }.getOrNull().orEmpty().ifBlank { serverUrl.trim() }

@Composable
private fun webDavLastBackupText(lastBackupMs: Long): String {
    if (lastBackupMs <= 0L) return uiText("还没有备份过", "No backup yet", "Пока нет копий")
    val minutes = ((System.currentTimeMillis() - lastBackupMs) / 60_000L).coerceAtLeast(0L)
    val ago = when {
        minutes < 1 -> uiText("刚刚", "just now", "только что")
        minutes < 60 -> uiText("$minutes 分钟前", "$minutes min ago", "$minutes мин назад")
        minutes < 60 * 24 -> uiText("${minutes / 60} 小时前", "${minutes / 60} h ago", "${minutes / 60} ч назад")
        else -> uiText("${minutes / (60 * 24)} 天前", "${minutes / (60 * 24)} d ago", "${minutes / (60 * 24)} дн назад")
    }
    return uiText("上次备份：$ago", "Last backup: $ago", "Последняя копия: $ago")
}

@Composable
internal fun OpenSourceLicensesScreen(
    padding: PaddingValues,
    onBack: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = rememberRetainedLazyListState(),
        contentPadding = screenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.SectionGap),
    ) {
        item {
            AppTopBar(title = "开源许可", subtitle = "Third-party notices", onBack = onBack)
        }
        item {
            ScreenHeader(
                title = "第三方组件",
                subtitle = "落点使用了多个开源组件；各组件保留自己的许可证与版权声明。",
            )
        }
        item {
            SettingsGroup(title = "Xray", compactHeader = true) {
                SelectionContainer {
                    Text(
                        text = """
                            Project: XTLS/Xray-core
                            Source: https://github.com/XTLS/Xray-core
                            落点使用 Xray 作为代理核心。请查看上游项目获取源码和许可证详情。
                        """.trimIndent(),
                        color = TextSecondary,
                        fontSize = TypeScale.Body,
                        lineHeight = TypeScale.BodyLine,
                    )
                }
            }
        }
        item {
            SettingsGroup(title = "Tailscale", compactHeader = true) {
                SelectionContainer {
                    Text(
                        text = """
                            Project: Tailscale
                            Version: v1.104.7
                            License: BSD 3-Clause
                            Source: https://github.com/tailscale/tailscale/tree/v1.104.7
                            落点在进程内运行 Tailscale userspace 节点，
                            并将其本地 SOCKS5 接口交给 Xray 做 Tailnet 分流。
                            BSD 3-Clause 全文已随 APK 打包在
                            assets/licenses/Tailscale-BSD-3-Clause.txt。
                        """.trimIndent(),
                        color = TextSecondary,
                        fontSize = TypeScale.Body,
                        lineHeight = TypeScale.BodyLine,
                    )
                }
            }
        }
        item {
            SettingsGroup(title = "Backdrop", compactHeader = true) {
                SelectionContainer {
                    Text(
                        text = """
                            Project: Kyant0/AndroidLiquidGlass (backdrop)
                            Version: 2.0.1
                            License: Apache License 2.0
                            Source: https://github.com/Kyant0/AndroidLiquidGlass
                            底部导航栏的液态玻璃效果基于该库及其示例代码改写。
                        """.trimIndent(),
                        color = TextSecondary,
                        fontSize = TypeScale.Body,
                        lineHeight = TypeScale.BodyLine,
                    )
                }
            }
        }
    }
}

@Composable
internal fun UpdateScreen(
    padding: PaddingValues,
    state: AppUpdateUiState,
    currentVersionName: String,
    currentVersionCode: Int,
    onBack: () -> Unit,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = rememberRetainedLazyListState(),
        contentPadding = screenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.SectionGap),
    ) {
        item {
            AppTopBar(title = "检查更新", subtitle = "GitHub Release", onBack = onBack)
        }
        state.message?.takeIf { it.isNotBlank() }?.let { message ->
            item(key = "update-message") {
                NoteBox(text = message)
            }
        }
        item {
            SettingsGroup(title = "版本状态", compactHeader = true) {
                UpdateStatusContent(
                    state = state,
                    currentVersionName = currentVersionName,
                    currentVersionCode = currentVersionCode,
                )
            }
        }
        val info = state.info
        if (info != null) {
            item {
                ReleaseNotes(
                    info = info,
                    isCurrentVersion = state.status == AppUpdateStatus.Latest,
                )
            }
        }
        item {
            UpdateAction(
                state = state,
                onCheck = onCheck,
                onDownload = onDownload,
                onInstall = onInstall,
            )
        }
    }
}

@Composable
private fun UpdateStatusContent(
    state: AppUpdateUiState,
    currentVersionName: String,
    currentVersionCode: Int,
) {
    val info = state.info
    val title = when (state.status) {
        AppUpdateStatus.Idle -> "尚未检查更新"
        AppUpdateStatus.Checking -> "正在检查更新"
        AppUpdateStatus.Latest -> "当前版本"
        AppUpdateStatus.Available -> "可更新版本"
        AppUpdateStatus.Downloading -> "正在下载更新"
        AppUpdateStatus.Downloaded -> "安装包已下载"
        AppUpdateStatus.Failed -> "检查更新失败"
    }
    SettingInfoRow(
        title = uiText(title),
        subtitle = if (info == null) {
            uiText(
                "当前 $currentVersionName · versionCode $currentVersionCode",
                "Current $currentVersionName · versionCode $currentVersionCode", "Текущая версия $currentVersionName · versionCode $currentVersionCode",
            )
        } else {
            "${info.releaseName} · ${info.tagName}" +
                (info.versionCode?.let { " · versionCode $it" } ?: "")
        },
    )
    if (state.status == AppUpdateStatus.Downloading) {
        Spacer(Modifier.height(Spacing.Large))
        val total = state.totalBytes.takeIf { it > 0L } ?: state.info?.apkSizeBytes ?: 0L
        LinearProgressIndicator(
            progress = {
                if (total > 0L) {
                    (state.downloadedBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
            },
            modifier = Modifier.fillMaxWidth(),
            color = Primary,
        )
        Spacer(Modifier.height(Spacing.Medium))
        Text(
            text = "${formatByteCount(state.downloadedBytes)} / ${formatByteCount(total)}",
            color = TextSecondary,
            // 13sp tabular (was the ~16sp default): a changing byte
            // count, so its digits must not shift as it updates.
            fontSize = TypeScale.Meta,
            lineHeight = TypeScale.MetaLine,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = tabularNums,
        )
    }
}

@Composable
private fun ReleaseNotes(
    info: AppUpdateInfo,
    isCurrentVersion: Boolean,
) {
    val publishedPrefix = uiText("发布于 ", "Published ")
    val emptyReleaseNotes = uiText("此版本没有填写更新说明。")
    SettingsGroup(title = uiText(if (isCurrentVersion) "当前版本描述" else "更新版本描述"), compactHeader = true) {
        SettingInfoRow(
            title = if (isCurrentVersion) {
                uiText("当前已安装：${info.releaseName}", "Installed: ${info.releaseName}", "Установлено: ${info.releaseName}")
            } else {
                uiText("可升级到：${info.releaseName}", "Available: ${info.releaseName}", "Доступно: ${info.releaseName}")
            },
            subtitle = buildString {
                append(publishedPrefix)
                append(info.publishedAt.ifBlank { "GitHub Release" })
                if (info.apkSizeBytes > 0L) {
                    append(" · ")
                    append(formatByteCount(info.apkSizeBytes))
                }
            },
        )
        Spacer(Modifier.height(Spacing.Large))
        SelectionContainer {
            Text(
                text = info.body.ifBlank { emptyReleaseNotes },
                color = TextPrimary,
                fontFamily = FontFamily.Default,
                // On the type scale (was the ~16sp Material default).
                fontSize = TypeScale.Body,
                lineHeight = TypeScale.BodyLine,
            )
        }
    }
}

@Composable
private fun UpdateAction(
    state: AppUpdateUiState,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
) {
    when (state.status) {
        AppUpdateStatus.Checking -> OutlinedActionButton(
            text = "检查中",
            enabled = false,
            onClick = {},
        )
        AppUpdateStatus.Downloading -> OutlinedActionButton(
            text = "下载中",
            enabled = false,
            onClick = {},
        )
        AppUpdateStatus.Available -> PrimaryActionButton(
            text = "下载更新",
            onClick = onDownload,
        )
        AppUpdateStatus.Downloaded -> PrimaryActionButton(
            text = "安装",
            onClick = onInstall,
        )
        AppUpdateStatus.Latest,
        AppUpdateStatus.Failed,
        AppUpdateStatus.Idle -> PrimaryActionButton(
            text = "重新检查",
            onClick = onCheck,
        )
    }
}

/** Country tab of the media routing list; kept while the node picker is open. null: all. */
private val mediaRoutingRegion = mutableStateOf<StreamingRegion?>(null)

/**
 * Shown only while the VPN is connected and changes wait to be applied:
 * applying reconnects the VPN once for all of them.
 */
@Composable
private fun PendingApplyCard(
    onApply: () -> Unit,
    title: String = uiText("有修改尚未生效", "Some changes aren't applied yet", "Есть непримененные изменения"),
    buttonText: String = uiText("应用（会重连 VPN）", "Apply (reconnects the VPN)", "Применить (VPN переподключится)"),
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CardRadius))
            .background(PendingBannerColor)
            .padding(Spacing.PageMargin),
        verticalArrangement = Arrangement.spacedBy(Spacing.Large),
    ) {
        Text(
            text = title,
            color = TextPrimary,
            fontSize = TypeScale.ListTitle,
            lineHeight = TypeScale.ListTitleLine,
            fontWeight = FontWeight.SemiBold,
        )
        PrimaryActionButton(text = buttonText, onClick = onApply)
    }
}

@Composable
internal fun MediaRoutingScreen(
    padding: PaddingValues,
    enabled: Boolean,
    connectionStatus: ConnectionStatus,
    hasPendingChanges: Boolean,
    services: List<StreamingMediaService>,
    selections: List<StreamingRouteSelection>,
    currentServer: ServerNode?,
    servers: List<ServerNode>,
    onBack: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onApplyChanges: () -> Unit,
    onOpenService: (String) -> Unit,
    unappliedServiceIds: Set<String> = emptySet(),
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = rememberRetainedLazyListState(),
        contentPadding = screenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.SectionGap),
    ) {
        item {
            AppTopBar(title = "流媒体分流", subtitle = "按服务指定出口", onBack = onBack)
        }
        val unappliedNames = services.filter { it.id in unappliedServiceIds }.map { it.name }
        if (enabled && connectionStatus == ConnectionStatus.Connected && unappliedNames.isNotEmpty()) {
            item {
                NoteBox(
                    text = uiText(
                        "以下服务的规则下载失败，暂未生效，流量按普通规则走：${unappliedNames.joinToString("、")}。连接后会自动重试一次，也可以点下方“重试下载规则”。",
                        "These services' rules couldn't be downloaded, so they aren't in effect yet and follow the normal rules: ${unappliedNames.joinToString(", ")}. Hopoint retries once after connecting; you can also tap Retry below.",
                        "Правила этих сервисов не загрузились, поэтому пока не действуют и идут по обычным правилам: ${unappliedNames.joinToString(", ")}. После подключения будет одна повторная попытка; можно также нажать «Повторить» ниже.",
                    ),
                )
            }
        }
        item {
            SettingsGroup(title = "总开关", compactHeader = true) {
                SettingToggleRow(
                    title = "启用流媒体分流",
                    subtitle = if (connectionStatus == ConnectionStatus.Connected) {
                        "应用设置后生效。"
                    } else {
                        "未指定时走默认线路。"
                    },
                    checked = enabled,
                    onToggle = { onEnabledChange(!enabled) },
                )
            }
        }
        // Only while connected and there is something to do: changes to apply,
        // or rules to download again.
        val connected = connectionStatus == ConnectionStatus.Connected
        val retryable = enabled && unappliedServiceIds.isNotEmpty()
        if (connected && hasPendingChanges) {
            item(key = "media-apply") { PendingApplyCard(onApply = onApplyChanges) }
        } else if (connected && retryable) {
            item {
                PendingApplyCard(
                    title = uiText("部分服务的规则还没下载成功", "Some services' rules aren't downloaded yet", "Правила некоторых сервисов ещё не загружены"),
                    buttonText = uiText("重试下载规则", "Retry rules download", "Повторить загрузку правил"),
                    onApply = onApplyChanges,
                )
            }
        }
        item {
            SettingsGroup(title = "流媒体列表", compactHeader = true) {
                var region by mediaRoutingRegion
                // In a country tab, that country's own services come before global ones.
                val shown = region?.let { tab ->
                    services.filter { tab in it.regions }.sortedBy { if (it.regions.first() == tab) 0 else 1 }
                } ?: services
                // Switched off, the list does nothing: grey it out like the
                // per-app list.
                val listModifier = if (enabled) Modifier else Modifier.alpha(0.4f)
                Row(
                    modifier = listModifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
                ) {
                    ChoiceChip(
                        text = "${uiText("全部", "All", "Все")} ${services.size}",
                        selected = region == null,
                        onClick = { region = null },
                    )
                    StreamingRegion.entries.forEach { option ->
                        val count = services.count { option in it.regions }
                        if (count > 0) {
                            ChoiceChip(
                                text = "${option.flag} ${uiText(option.zh, option.en, option.ru)} $count",
                                selected = region == option,
                                onClick = { region = option },
                            )
                        }
                    }
                    // Trailing peek (scan 3.41): the last region can run past the edge.
                    Spacer(Modifier.width(Spacing.XLarge))
                }
                Spacer(Modifier.height(Spacing.Large))
                shown.forEachIndexed { index, service ->
                    MediaRoutingServiceRow(
                        modifier = listModifier,
                        service = service,
                        enabled = enabled,
                        selectedNodeLabel = mediaRoutingSelectionLabel(
                            serviceId = service.id,
                            selections = selections,
                            currentServer = currentServer,
                            servers = servers,
                        ),
                        onClick = { onOpenService(service.id) },
                    )
                    if (index != shown.lastIndex) {
                        Spacer(Modifier.height(Spacing.Large))
                    }
                }
            }
        }
    }
}

@Composable
internal fun MediaRoutingNodePickerScreen(
    padding: PaddingValues,
    service: StreamingMediaService?,
    currentServer: ServerNode?,
    groups: List<ServerGroup>,
    servers: List<ServerNode>,
    selectedServerId: String,
    onBack: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val sections = remember(groups, servers) {
        groupedServers(groups, servers, filter = "all", search = "")
            .filter { it.servers.isNotEmpty() }
    }
    val selectedGroupId = remember(sections, selectedServerId) {
        sections.firstOrNull { section -> section.servers.any { it.id == selectedServerId } }?.group?.id
    }
    val expandedGroups = remember(service?.id) { mutableStateMapOf<String, Boolean>() }
    LaunchedEffect(service?.id, sections, selectedGroupId) {
        val validIds = sections.map { it.group.id }.toSet()
        expandedGroups.keys.toList()
            .filterNot { it in validIds }
            .forEach(expandedGroups::remove)
        sections.forEach { section ->
            if (expandedGroups[section.group.id] == null) {
                expandedGroups[section.group.id] =
                    section.group.id == ImportParser.LOCAL_GROUP_ID || section.group.id == selectedGroupId
            }
        }
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = rememberRetainedLazyListState(),
        contentPadding = screenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.SectionGap),
    ) {
        item {
            AppTopBar(
                title = service?.name ?: "选择节点",
                subtitle = "单独出口",
                onBack = onBack,
            )
        }
        item {
            ScreenHeader(
                title = uiText(
                    "选择 ${service?.name ?: "流媒体"} 出口",
                    "Select ${service?.name ?: "media"} exit", "Выход для ${service?.name ?: "медиа"}",
                ),
                subtitle = service?.let {
                    uiText(
                        "${uiText(it.suggestedRegion)} · 默认走当前节点；也可以单独指定节点，或者直连。",
                        "${uiText(it.suggestedRegion)} · Uses the selected node by default; you can pick its own node or go direct.",
                        "${uiText(it.suggestedRegion)} · По умолчанию — выбранный узел; можно задать свой узел или напрямую.",
                    )
                } ?: uiText("选择一个出口节点。"),
            )
        }
        item {
            SettingsGroup(title = uiText("基本", "Basics", "Основное"), compactHeader = true) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.Large)) {
                    MediaRoutingNodeRow(
                        title = uiText("默认节点", "Default node", "Узел по умолчанию"),
                        subtitle = currentServer?.name?.let { uiText("当前：$it", "Now: $it", "Сейчас: $it") } ?: uiText("当前还没有选中线路"),
                        selected = selectedServerId.isBlank(),
                        onClick = { onSelect("") },
                    )
                    MediaRoutingNodeRow(
                        title = uiText("直连", "Direct", "Напрямую"),
                        subtitle = uiText(
                            "不走代理，直接用手机网络访问。",
                            "Skips the proxy and uses the phone's own network.",
                            "Без прокси, через сеть телефона.",
                        ),
                        selected = selectedServerId == StreamingMediaManager.DIRECT,
                        onClick = { onSelect(StreamingMediaManager.DIRECT) },
                    )
                }
            }
        }
        item {
            SettingsGroup(title = uiText("指定节点", "Its own node", "Свой узел"), compactHeader = true) {
                if (sections.isEmpty()) {
                    Text(uiText("当前还没有 Local 或订阅节点可选。"), color = TextSecondary)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Large)) {
                        sections.forEach { section ->
                            MediaRoutingGroupCard(
                                section = section,
                                expanded = expandedGroups[section.group.id] ?: false,
                                selectedServerId = selectedServerId,
                                onToggleGroup = {
                                    expandedGroups[section.group.id] = !(expandedGroups[section.group.id] ?: false)
                                },
                                onSelectServer = onSelect,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Per-app route: not proxied, the selected node, or a node of its own. */
@Composable
internal fun PerAppNodePickerScreen(
    padding: PaddingValues,
    app: ProtectedApp?,
    currentServer: ServerNode?,
    groups: List<ServerGroup>,
    servers: List<ServerNode>,
    onBack: () -> Unit,
    onSelect: (enabled: Boolean, serverId: String) -> Unit,
) {
    val selectedServerId = app?.serverId.orEmpty().takeIf { id -> servers.any { it.id == id } }.orEmpty()
    val sections = remember(groups, servers) {
        groupedServers(groups, servers, filter = "all", search = "")
            .filter { it.servers.isNotEmpty() }
    }
    val selectedGroupId = remember(sections, selectedServerId) {
        sections.firstOrNull { section -> section.servers.any { it.id == selectedServerId } }?.group?.id
    }
    val expandedGroups = remember(app?.id) { mutableStateMapOf<String, Boolean>() }
    LaunchedEffect(app?.id, sections, selectedGroupId) {
        sections.forEach { section ->
            if (expandedGroups[section.group.id] == null) {
                expandedGroups[section.group.id] =
                    section.group.id == ImportParser.LOCAL_GROUP_ID || section.group.id == selectedGroupId
            }
        }
    }
    val proxied = app?.enabled == true
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = rememberRetainedLazyListState(),
        contentPadding = screenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.SectionGap),
    ) {
        item {
            AppTopBar(title = app?.name ?: uiText("选择节点"), subtitle = uiText("分应用代理", "Per-app proxy", "Прокси по приложениям"), onBack = onBack)
        }
        item {
            ScreenHeader(
                title = uiText("${app?.name.orEmpty()} 走哪条线路", "Route for ${app?.name.orEmpty()}", "Маршрут для ${app?.name.orEmpty()}"),
                subtitle = uiText(
                    "默认跟随当前选中的节点；也可以单独指定，或者不代理。",
                    "Follows the selected node by default; you can pick its own node or not proxy it.",
                    "По умолчанию — выбранный узел; можно задать свой узел или не проксировать.",
                ),
            )
        }
        item {
            SettingsGroup(title = uiText("基本", "Basics", "Основное"), compactHeader = true) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.Large)) {
                    MediaRoutingNodeRow(
                        title = uiText("默认节点", "Default node", "Узел по умолчанию"),
                        subtitle = currentServer?.name?.let { uiText("当前：$it", "Now: $it", "Сейчас: $it") } ?: uiText("当前还没有选中线路"),
                        selected = proxied && selectedServerId.isBlank(),
                        onClick = { onSelect(true, "") },
                    )
                    MediaRoutingNodeRow(
                        title = uiText("不代理", "Don't proxy", "Не проксировать"),
                        subtitle = uiText("这个应用不进 VPN，直接用手机网络。", "This app stays outside the VPN and uses the phone's network.", "Приложение не идёт через VPN и использует сеть телефона."),
                        selected = !proxied,
                        onClick = { onSelect(false, "") },
                    )
                }
            }
        }
        item {
            SettingsGroup(title = uiText("指定节点", "Its own node", "Свой узел"), compactHeader = true) {
                if (sections.isEmpty()) {
                    Text(uiText("当前还没有 Local 或订阅节点可选。"), color = TextSecondary)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Large)) {
                        sections.forEach { section ->
                            MediaRoutingGroupCard(
                                section = section,
                                expanded = expandedGroups[section.group.id] ?: false,
                                selectedServerId = if (proxied) selectedServerId else "",
                                onToggleGroup = {
                                    expandedGroups[section.group.id] = !(expandedGroups[section.group.id] ?: false)
                                },
                                onSelectServer = { id -> onSelect(true, id) },
                            )
                        }
                    }
                }
            }
        }
        item {
            NoteBox(
                text = uiText(
                    "单独指定的节点只在“仅代理选中应用”模式下生效，该应用的流量（局域网除外）都会走这个节点。",
                    "An app's own node applies in per-app mode; all its traffic (except the local network) uses that node.",
                    "Свой узел действует в режиме по приложениям; весь трафик приложения (кроме локальной сети) идёт через него.",
                ),
            )
        }
    }
}

@Composable
internal fun MediaRoutingGroupCard(
    section: ServerSection,
    expanded: Boolean,
    selectedServerId: String,
    onToggleGroup: () -> Unit,
    onSelectServer: (String) -> Unit,
) {
    // Ripple clip matches the card's own 20dp corner (was 28dp): the
    // pressed ripple no longer rounds past the card edge (better-ui
    // "Outer radius = inner radius + padding").
    val headerShape = RoundedCornerShape(CardRadius)
    val interactionSource = remember { MutableInteractionSource() }
    SurfaceCard {
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(headerShape)
                    .indication(
                        interactionSource = interactionSource,
                        indication = ripple(bounded = true),
                    ),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // 48dp hit area (was content height, ~25dp: pill +
                    // title only) so the group header is a real touch
                    // target (better-accessibility "Minimum hit area").
                    .heightIn(min = TouchTarget.Min)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onToggleGroup,
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.Large),
                    ) {
                        StatusPill(
                            text = if (section.group.type == ServerGroupType.Subscription) "订阅" else "Local",
                            color = if (section.group.type == ServerGroupType.Subscription) Primary else Secondary,
                            background = if (section.group.type == ServerGroupType.Subscription) {
                                Primary.copy(alpha = 0.14f)
                            } else {
                                Secondary.copy(alpha = 0.14f)
                            },
                        )
                        Text(
                            text = section.group.name,
                            fontSize = TypeScale.ListTitle,
                            lineHeight = TypeScale.ListTitleLine,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                    Text(
                        text = uiText("${section.servers.size} 个节点"),
                        color = TextSecondary,
                        // 13sp (was the ~16sp default): the count is
                        // metadata under the 16sp ExtraBold group name, not
                        // a second title (better-typography "Heading sizes
                        // descend"). Tabular digits; tighter 4dp gap above.
                        fontSize = TypeScale.Meta,
                        lineHeight = TypeScale.MetaLine,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = Spacing.XSmall),
                        style = tabularNums,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = TextSecondary,
                )
            }
        }

        if (expanded) {
            Spacer(Modifier.height(Spacing.Large))
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.Large)) {
                section.servers.forEach { node ->
                    MediaRoutingNodeRow(
                        title = node.name,
                        subtitle = "${uiText(node.subscription)} · ${uiText(node.region)}",
                        selected = selectedServerId == node.id,
                        onClick = { onSelectServer(node.id) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun LogViewerScreen(
    padding: PaddingValues,
    logs: String,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
) {
    // The log level lives here now, as a display filter (research §7b item
    // 8; Hiddify: "only next to the logs does it make sense"). The Xray
    // level itself is set on the Developer screen (updateLogLevel) and by
    // the Request Log screen's recording switch (Info/Warning) — it is not
    // baked at Warning. Xray error lines carry a bracketed level
    // ("[Warning]", "[Error]" …); plain app lines carry none and only
    // show under 全部.
    var filterName by rememberSaveable { mutableStateOf<String?>(null) }
    val filter = filterName?.let { runCatching { AppLogLevel.valueOf(it) }.getOrNull() }
    val shownLogs = remember(logs, filter) {
        if (filter == null) {
            logs
        } else {
            val marker = "[${filter.wireValue}]"
            logs.lines().filter { line ->
                line.isBlank() || line.startsWith("=====") || line.contains(marker, ignoreCase = true)
            }.joinToString("\n")
        }
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = rememberRetainedLazyListState(),
        contentPadding = screenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.SectionGap),
    ) {
        item {
            AppTopBar(
                title = "日志查看",
                subtitle = "最新日志",
                onBack = onBack,
                onAction = onRefresh,
                actionIcon = Icons.Rounded.Sync,
            )
        }
        item(key = "logviewer-filter") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
            ) {
                ChoiceChip(
                    text = uiText("全部", "All", "Все"),
                    selected = filter == null,
                    onClick = { filterName = null },
                )
                AppLogLevel.entries.forEach { level ->
                    val label = when (level) {
                        AppLogLevel.Error -> uiText("错误", "Error", "Ошибки")
                        AppLogLevel.Warning -> uiText("警告", "Warning", "Предупреждения")
                        AppLogLevel.Info -> uiText("信息", "Info", "Информация")
                        AppLogLevel.Debug -> uiText("调试", "Debug", "Отладка")
                    }
                    ChoiceChip(
                        text = label,
                        selected = filter == level,
                        onClick = { filterName = level.name },
                    )
                }
                // Trailing peek: the last chip can run past the edge.
                Spacer(Modifier.width(Spacing.XLarge))
            }
        }
        item {
            SurfaceCard {
                SelectionContainer {
                    Text(
                        text = shownLogs.ifBlank { "暂无日志。" },
                        color = TextPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = TypeScale.Code,
                        lineHeight = TypeScale.CodeLine,
                    )
                }
            }
        }
    }
}
