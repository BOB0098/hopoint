package com.mallocgfw.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import com.mallocgfw.app.ui.theme.Success
import com.mallocgfw.app.model.RuleUrlPresets
import com.mallocgfw.app.model.RuleTextHelper
import com.mallocgfw.app.model.tr
import com.mallocgfw.app.model.RuleTargetPolicy
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.foundation.layout.widthIn
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mallocgfw.app.model.RuleSourceKind
import com.mallocgfw.app.model.AppGeoRoutingRegion
import com.mallocgfw.app.model.RuleSourceDetailSummary
import com.mallocgfw.app.model.RuleSourceItem
import com.mallocgfw.app.model.RuleSourceType
import com.mallocgfw.app.model.RuleSourceManager
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.ui.theme.Error
import com.mallocgfw.app.ui.theme.Primary
import com.mallocgfw.app.ui.theme.SurfaceHigh
import com.mallocgfw.app.ui.theme.SurfaceLow
import com.mallocgfw.app.ui.theme.TextPrimary
import com.mallocgfw.app.ui.theme.TextSecondary
import com.mallocgfw.app.ui.theme.Warning
import com.mallocgfw.app.xray.GeoDataSnapshot

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun RuleSourceDetailScreen(
    padding: PaddingValues,
    summary: RuleSourceDetailSummary?,
    updating: Boolean,
    message: String?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    // P3-A: shared-transition scopes + key prefix captured when the detail
    // was opened ("custom" / "default"), null from any other call site.
    // See sharedElementOrSelf in MallocGfwApp.kt.
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    sharedKeyPrefix: String? = null,
) {
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = rememberRetainedLazyListState(),
        contentPadding = screenPadding(),
        // Between cards 24dp = 2x the 12dp gaps inside a card
        // (better-layout: group with space, not lines).
        verticalArrangement = Arrangement.spacedBy(Spacing.SectionGap),
    ) {
        item {
            AppTopBar(title = "规则详情", subtitle = "规则来源", onBack = onBack)
        }
        item {
            // P3-A: the shared pair with the RuleSourceCard title that opened
            // this page (key "rule-<prefix>-<id>"). No summary yet: plain
            // header, no shared element.
            Box(
                modifier = Modifier.sharedElementOrSelf(
                    key = summary?.metadata?.id?.let { id -> sharedKeyPrefix?.let { "rule-$it-$id" } },
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                ),
            ) {
                ScreenHeader(
                    title = summary?.metadata?.name ?: "未选择规则源",
                    subtitle = "查看来源和转换结果。",
                )
            }
        }
        item {
            SurfaceCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Eyebrow("规则类型")
                        Text(
                            uiText(summary?.metadata?.type?.displayName() ?: "--"),
                            fontSize = TypeScale.CardTitle,
                            lineHeight = TypeScale.CardTitleLine,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            uiText(if (summary?.metadata?.sourceKind == RuleSourceKind.LocalText) {
                                "本地文本规则"
                            } else {
                                summary?.metadata?.url ?: "暂无 URL"
                            }),
                            color = TextSecondary,
                            modifier = Modifier.padding(top = Spacing.Medium),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    StatusPill(
                        text = if (updating) "更新中" else summary?.metadata?.status?.displayName() ?: "未选择",
                        color = if (updating) Primary else summary?.metadata?.status?.accent() ?: TextSecondary,
                        background = if (updating) Primary.copy(alpha = 0.14f) else (summary?.metadata?.status?.accent()
                            ?: TextSecondary).copy(alpha = 0.14f),
                    )
                }
                Spacer(Modifier.height(Spacing.XLarge))
                val isLocalText = summary?.metadata?.sourceKind == RuleSourceKind.LocalText
                TwoColumnInfoGrid(
                    items = buildList {
                        if (!isLocalText) {
                            add("最后更新时间" to (summary?.metadata?.updatedAt?.let { uiText(it) } ?: "--"))
                        }
                        addAll(listOf(
                        "本地规则条数" to "${summary?.metadata?.totalRules ?: 0}",
                        "成功转换数" to "${summary?.metadata?.convertedRules ?: 0}",
                        "跳过数" to "${summary?.metadata?.skippedRules ?: 0}",
                        ))
                    },
                )
            }
        }
        item {
            SurfaceCard {
                DetailRow(
                    label = if (summary?.metadata?.sourceKind == RuleSourceKind.LocalText) "规则内容" else "完整 URL",
                    value = if (summary?.metadata?.sourceKind == RuleSourceKind.LocalText) {
                        summary.metadata.content.lineSequence().firstOrNull { it.isNotBlank() } ?: uiText("暂无")
                    } else {
                        summary?.fullUrl ?: uiText("暂无")
                    },
                    trailing = summary?.metadata?.type?.displayName() ?: "--",
                )
                Spacer(Modifier.height(Spacing.Large))
                DetailRow(
                    label = "域名规则",
                    value = uiText("${summary?.domainRuleCount ?: 0} 条", "${summary?.domainRuleCount ?: 0} rules", "Правил: ${summary?.domainRuleCount ?: 0}"),
                    trailing = "IP ${summary?.ipRuleCount ?: 0}",
                )
                Spacer(Modifier.height(Spacing.Large))
                DetailRow(
                    label = "最近错误",
                    value = summary?.metadata?.lastError ?: uiText("最近一次更新没有错误。"),
                    trailing = if (summary?.metadata?.systemDefault == true) "系统内置" else "用户添加",
                )
            }
        }
        if (!message.isNullOrBlank()) {
            item { NoteBox(text = message) }
        }
        item {
            if (summary?.metadata?.sourceKind == RuleSourceKind.LocalText) {
                ButtonRow(
                    primaryText = "编辑文本规则",
                    onPrimary = onEdit,
                    secondaryText = "删除规则源",
                    onSecondary = { showDeleteDialog = true },
                )
            } else {
                ButtonRow(
                    primaryText = if (updating) "正在更新…" else "立即更新",
                    onPrimary = onRefresh,
                    secondaryText = "编辑名称或 URL",
                    onSecondary = onEdit,
                    tertiaryText = if (summary?.metadata?.systemDefault == true) "恢复默认" else "删除规则源",
                    onTertiary = { showDeleteDialog = true },
                )
            }
        }
    }

    if (showDeleteDialog && summary != null) {
        ConfirmDeleteDialog(
            title = if (summary.metadata.systemDefault) "恢复默认规则" else "删除规则源",
            message = if (summary.metadata.systemDefault) {
                uiText("确认把“${summary.metadata.name}”恢复为系统默认状态？已缓存的规则统计会被清空。", "Reset \"${summary.metadata.name}\" to its default state? Cached rule stats will be cleared.", "Сбросить «${summary.metadata.name}» к состоянию по умолчанию? Кэшированная статистика правил будет очищена.")
            } else {
                uiText("确认删除“${summary.metadata.name}”？本地保存的转换规则也会一起移除。", "Delete \"${summary.metadata.name}\"? Its locally saved converted rules will also be removed.", "Удалить «${summary.metadata.name}»? Локально сохранённые преобразованные правила тоже будут удалены.")
            },
            confirmText = if (summary.metadata.systemDefault) "恢复默认" else "删除",
            onConfirm = {
                onDelete()
                showDeleteDialog = false
                onBack()
            },
            onDismiss = { showDeleteDialog = false },
        )
    }
}

// Shared with WifiRulesScreen (scan 3.2/3.60): the one input colour block.
@Composable
internal fun ruleFieldColors() = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
    focusedContainerColor = SurfaceHigh,
    unfocusedContainerColor = SurfaceHigh,
    focusedBorderColor = Primary.copy(alpha = 0.3f),
    unfocusedBorderColor = Color.Transparent,
    cursorColor = Primary,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
)

@Composable
private fun SectionTitle(text: String) {
    Text(text = text, fontSize = TypeScale.CardTitle, lineHeight = TypeScale.CardTitleLine, fontWeight = FontWeight.Bold)
}

@Composable
private fun SectionHint(text: String) {
    Text(
        text = text,
        color = TextSecondary,
        fontSize = TypeScale.Meta,
        lineHeight = TypeScale.MetaLine,
        modifier = Modifier.padding(top = Spacing.XSmall),
    )
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
    ) {
        content()
        // Trailing peek (scan 3.8): the last chip can run past the edge, so a
        // scrollable chip row reads as scrollable instead of cut off.
        Spacer(Modifier.width(Spacing.XLarge))
    }
}

@Composable
private fun RuleTextHelper.Match.label(): String = when (this) {
    RuleTextHelper.Match.Suffix -> uiText("整个网站", "Whole site", "Весь сайт")
    RuleTextHelper.Match.Exact -> uiText("仅此域名", "This domain only", "Только этот домен")
    RuleTextHelper.Match.Keyword -> uiText("包含关键词", "Contains keyword", "Содержит слово")
    RuleTextHelper.Match.IpRange -> uiText("IP / IP 段", "IP / range", "IP / диапазон")
}

@Composable
private fun RuleTextHelper.Action.label(): String = when (this) {
    RuleTextHelper.Action.Proxy -> uiText("走代理", "Proxy", "Через прокси")
    RuleTextHelper.Action.Direct -> uiText("直连", "Direct", "Напрямую")
    RuleTextHelper.Action.Reject -> uiText("拦截", "Block", "Блокировать")
}

@Composable
private fun RuleTargetPolicy.label(): String = when (this) {
    RuleTargetPolicy.Proxy -> uiText("走代理", "Proxy", "Через прокси")
    RuleTargetPolicy.Direct -> uiText("直连", "Direct", "Напрямую")
    RuleTargetPolicy.Block -> uiText("拦截", "Block", "Блокировать")
}

@Composable
private fun RuleTextHelper.LineView.describe(): String = when (kind) {
    RuleTextHelper.Kind.Suffix -> uiText("$target 及其所有子域名", "$target and all its subdomains", "$target и все поддомены")
    RuleTextHelper.Kind.Exact -> uiText("仅 $target", "Only $target", "Только $target")
    RuleTextHelper.Kind.Keyword -> uiText("域名包含“$target”", "Domains containing \"$target\"", "Домены со словом «$target»")
    RuleTextHelper.Kind.IpRange -> uiText("IP 段 $target", "IP range $target", "Диапазон IP $target")
    RuleTextHelper.Kind.GeoIp -> if (target.equals("CN", ignoreCase = true)) {
        uiText("中国的 IP", "IPs in China", "IP Китая")
    } else {
        uiText("$target 的 IP", "IPs in $target", "IP региона $target")
    }
    RuleTextHelper.Kind.Regex -> uiText("符合正则 $target", "Matching pattern $target", "По шаблону $target")
    RuleTextHelper.Kind.Other -> raw
}

private val templateLabels = mapOf(
    "ai" to Triple("AI 服务走代理", "AI services via proxy", "ИИ-сервисы через прокси"),
    "google" to Triple("Google 与 YouTube 走代理", "Google & YouTube via proxy", "Google и YouTube через прокси"),
    "telegram" to Triple("Telegram 走代理", "Telegram via proxy", "Telegram через прокси"),
    "github" to Triple("GitHub 走代理", "GitHub via proxy", "GitHub через прокси"),
    "apple" to Triple("苹果服务直连", "Apple services direct", "Сервисы Apple напрямую"),
    "cn" to Triple("中国 IP 直连", "China IPs direct", "IP Китая напрямую"),
)

/** Chip whose unselected state is still visible on a card. */
@Composable
private fun OptionChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = text,
        color = if (selected) AccentContentColor else TextPrimary,
        fontSize = TypeScale.Meta,
        lineHeight = TypeScale.MetaLine,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        maxLines = 1,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) Primary else SurfaceHigh)
            .heightIn(min = TouchTarget.Min)
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.Large, vertical = Spacing.Medium),
    )
}

/** "+ something" chip that adds a set of rules. */
@Composable
private fun AddChip(text: String, onClick: () -> Unit) {
    Text(
        text = "+ $text",
        color = Primary,
        fontSize = TypeScale.Meta,
        lineHeight = TypeScale.MetaLine,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = Modifier
            .clip(CircleShape)
            .background(Primary.copy(alpha = 0.14f))
            .heightIn(min = TouchTarget.Min)
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.Large, vertical = Spacing.Medium),
    )
}

private enum class NodePickerPurpose { InsertIntoText, QuickAdd }

private sealed interface LinkCheck {
    data object Idle : LinkCheck
    data object Checking : LinkCheck
    data class Ok(val rules: Int, val skipped: Int) : LinkCheck
    data class Failed(val message: String) : LinkCheck
}

@Composable
internal fun AddRuleSourceScreen(
    padding: PaddingValues,
    editingSource: RuleSourceItem?,
    sourceKind: RuleSourceKind,
    servers: List<ServerNode>,
    onBack: () -> Unit,
    onSubmit: (String, String, RuleSourceType, RuleSourceKind, RuleTargetPolicy) -> Unit,
    /** Editing the top-priority rules: fixed name, and a warning on top. */
    topPriority: Boolean = false,
    /** Called after an exit auto-save, so the caller can toast "已自动保存". */
    onAutoSaved: () -> Unit = {},
    /** Delete this source (null when creating a new one: nothing saved yet). Called after the in-screen confirm dialog. */
    onDelete: (() -> Unit)? = null,
) {
    val effectiveKind = if (topPriority) RuleSourceKind.LocalText else editingSource?.sourceKind ?: sourceKind
    val isText = effectiveKind == RuleSourceKind.LocalText
    var name by rememberSaveable(editingSource?.id) { mutableStateOf(editingSource?.name.orEmpty()) }
    var input by rememberSaveable(editingSource?.id, effectiveKind, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(if (isText) editingSource?.content.orEmpty() else editingSource?.url.orEmpty()))
    }
    var type by rememberSaveable(editingSource?.id) { mutableStateOf(editingSource?.type ?: RuleSourceType.Auto) }
    var policy by rememberSaveable(editingSource?.id) { mutableStateOf(editingSource?.policy ?: RuleTargetPolicy.Proxy) }
    var saveError by rememberSaveable { mutableStateOf<String?>(null) }
    var nodePicker by rememberSaveable { mutableStateOf<NodePickerPurpose?>(null) }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    val visibleServers = servers.filterNot { it.hiddenUnsupported }
    val language = LocalAppLanguage.current

    fun updateInput(value: TextFieldValue) {
        input = value
        saveError = null
    }

    // Text rules: live check and a readable list.
    val validation = remember(input.text, type, isText) {
        if (isText && input.text.isNotBlank()) RuleSourceManager.validateTextRules(input.text, type) else null
    }
    val errorLines = validation?.errorLineNumbers.orEmpty()
    val lineViews = remember(input.text, isText) { if (isText) RuleTextHelper.describe(input.text) else emptyList() }
    val missingNodeLabels = remember(input.text, visibleServers) {
        if (isText) RuleSourceManager.missingNodePolicyLabels(input.text, visibleServers) else emptyList()
    }
    var advancedOpen by rememberSaveable(editingSource?.id) { mutableStateOf(false) }
    var templateMessage by rememberSaveable { mutableStateOf<String?>(null) }

    // Quick add.
    var quickTarget by rememberSaveable { mutableStateOf("") }
    var quickMatch by rememberSaveable { mutableStateOf(RuleTextHelper.Match.Suffix) }
    var quickAction by rememberSaveable { mutableStateOf<RuleTextHelper.Action?>(RuleTextHelper.Action.Proxy) }
    // The picked node survives rotation as its id; the node itself is
    // re-resolved from the current server list (scan 3.4).
    var quickNodeId by rememberSaveable { mutableStateOf<String?>(null) }
    val quickNode = visibleServers.firstOrNull { it.id == quickNodeId }
    val quickLine = RuleTextHelper.buildLine(quickTarget, quickMatch, quickAction, quickNode?.let(RuleSourceManager::nodePolicyToken))

    // URL rules.
    val scope = rememberCoroutineScope()
    var linkCheck by remember { mutableStateOf<LinkCheck>(LinkCheck.Idle) }
    val normalizedUrl = RuleUrlPresets.normalizeUrl(input.text)

    // W4 item 7 (Hiddify RulePage onExit): no Save button — leaving the
    // editor auto-saves. The initial values are the baseline for "changed";
    // trySave is the old Save-button logic, moved here unchanged.
    val initialName = editingSource?.name.orEmpty()
    val initialInput = if (isText) editingSource?.content.orEmpty() else editingSource?.url.orEmpty()
    val initialType = editingSource?.type ?: RuleSourceType.Auto
    val initialPolicy = editingSource?.policy ?: RuleTargetPolicy.Proxy
    val isDirty = name != initialName || input.text != initialInput || type != initialType || policy != initialPolicy
    val emptyName = uiText("我的规则", "My rules", "Мои правила")
    val missingText = uiText("还没有规则，请先添加。", "No rules yet. Add some first.", "Правил пока нет. Сначала добавьте их.")
    val missingUrl = uiText("请输入规则 URL。")
    val badUrl = uiText("规则 URL 必须以 http:// 或 https:// 开头。")

    /** Validates and submits; false when there is nothing valid to save (the error is shown inline). */
    fun trySave(): Boolean {
        if (isText) {
            saveError = when {
                input.text.isBlank() -> missingText
                validation != null && !validation.valid -> validation.message
                else -> null
            }
            if (saveError != null) return false
            val finalName = if (topPriority) {
                "最高优先级规则"
            } else {
                name.trim().ifBlank { RuleTextHelper.suggestName(input.text) ?: emptyName }
            }
            onSubmit(finalName, input.text, type, effectiveKind, policy)
            return true
        } else {
            val url = normalizedUrl
            saveError = when {
                url.isBlank() -> missingUrl
                !(url.startsWith("http://") || url.startsWith("https://")) -> badUrl
                else -> null
            }
            if (saveError != null) return false
            val fileName = url.substringAfterLast('/').substringBefore('?').substringBeforeLast('.')
            val finalName = name.trim().ifBlank { fileName.ifBlank { emptyName } }
            onSubmit(finalName, url, type, effectiveKind, policy)
            return true
        }
    }

    /**
     * Back, top-bar or system: unchanged exits as-is; changed + valid
     * auto-saves and exits (the caller toasts "已自动保存"); changed +
     * invalid stays on screen with the error, and the bottom row offers an
     * explicit "放弃修改" way out — nothing is silently discarded.
     */
    fun exitAttempt() {
        if (nodePicker != null) {
            nodePicker = null
            return
        }
        if (!isDirty) {
            onBack()
            return
        }
        if (trySave()) onAutoSaved()
    }
    // This handler is composed after (deeper than) the root one, so it wins
    // the system-back press while the editor is open.
    BackHandler { exitAttempt() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = rememberRetainedLazyListState(),
        contentPadding = screenPadding(),
        // Between cards 24dp = 2x the 12dp gaps inside a card
        // (better-layout: group with space, not lines).
        verticalArrangement = Arrangement.spacedBy(Spacing.SectionGap),
    ) {
        item {
            AppTopBar(
                title = when {
                    topPriority -> uiText("最高优先级规则", "Top-priority rules", "Правила высшего приоритета")
                    editingSource == null -> "新增规则源"
                    else -> "编辑规则源"
                },
                subtitle = if (isText) "本地文本规则" else "规则来源",
                // W4 item 7: back auto-saves (exitAttempt), it never just drops edits.
                onBack = { exitAttempt() },
            )
        }
        if (topPriority) {
            item { TopRuleWarning() }
        }
        item {
            ScreenHeader(
                title = when {
                    isText && editingSource == null -> uiText("添加文本规则")
                    isText -> uiText("编辑文本规则")
                    editingSource == null -> uiText("添加规则 URL")
                    else -> uiText("修改规则 URL")
                },
                subtitle = if (isText) {
                    uiText(
                        "告诉 App 哪些网站走代理、哪些直连或拦截。用“快速添加”或模板就行，不需要懂规则格式。",
                        "Tell the app which sites use the proxy, go direct or are blocked. Use Quick add or a template; no rule syntax needed.",
                        "Укажите, какие сайты идут через прокси, напрямую или блокируются. Используйте быстрое добавление или шаблон — знать синтаксис не нужно.",
                    )
                } else {
                    uiText(
                        "订阅一份别人维护的规则列表，会自动定期更新。可以直接选下面的常用规则源。",
                        "Subscribe to a rule list someone maintains; it updates automatically. Pick a common source below to start.",
                        "Подпишитесь на поддерживаемый список правил — он обновляется сам. Можно выбрать готовый источник ниже.",
                    )
                },
            )
        }
        if (!topPriority || !isText) item {
            SurfaceCard {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                    textStyle = compactInputTextStyle(),
                    label = { CompactInputLabel("规则名称") },
                    placeholder = {
                        CompactInputPlaceholder(uiText("可不填，会自动命名", "Optional; named automatically", "Необязательно, назовём сами"))
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ruleFieldColors(),
                    singleLine = true,
                )
                if (!isText) {
                    Spacer(Modifier.height(Spacing.Large))
                    OutlinedTextField(
                        value = input,
                        onValueChange = {
                            updateInput(it)
                            linkCheck = LinkCheck.Idle
                        },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = compactInputTextStyle(),
                        minLines = 2,
                        maxLines = 4,
                        label = { CompactInputLabel("规则 URL") },
                        placeholder = { CompactInputPlaceholder("https://raw.githubusercontent.com/...") },
                        shape = RoundedCornerShape(14.dp),
                        colors = ruleFieldColors(),
                    )
                    if (normalizedUrl != input.text.trim() && normalizedUrl.isNotBlank()) {
                        SectionHint(uiText("GitHub 网页链接会自动换成原始文件链接：$normalizedUrl", "GitHub page links are switched to the raw file: $normalizedUrl", "Ссылка на страницу GitHub заменится прямой ссылкой: $normalizedUrl"))
                    }
                }
            }
        }

        if (isText) {
            // Quick add: one rule from a link, domain or IP.
            item {
                SurfaceCard {
                    SectionTitle(uiText("快速添加一条规则", "Quick add a rule", "Быстро добавить правило"))
                    SectionHint(uiText("粘贴网址、域名或 IP，选好怎么处理，点“添加”。", "Paste a link, domain or IP, choose what to do, tap Add.", "Вставьте ссылку, домен или IP, выберите действие и нажмите «Добавить»."))
                    Spacer(Modifier.height(Spacing.Large))
                    OutlinedTextField(
                        value = quickTarget,
                        onValueChange = {
                            quickTarget = it
                            quickMatch = RuleTextHelper.detectMatch(it, quickMatch)
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                        textStyle = compactInputTextStyle(),
                        label = { CompactInputLabel(uiText("网址、域名或 IP", "Link, domain or IP", "Ссылка, домен или IP")) },
                        placeholder = { CompactInputPlaceholder("chatgpt.com") },
                        shape = RoundedCornerShape(14.dp),
                        colors = ruleFieldColors(),
                        singleLine = true,
                    )
                    Spacer(Modifier.height(Spacing.Large))
                    Eyebrow(uiText("匹配范围", "Match", "Охват"))
                    Spacer(Modifier.height(Spacing.Small))
                    ChipRow {
                        RuleTextHelper.Match.entries.forEach { match ->
                            OptionChip(text = match.label(), selected = quickMatch == match, onClick = { quickMatch = match })
                        }
                    }
                    Spacer(Modifier.height(Spacing.Large))
                    Eyebrow(uiText("命中后", "Then", "Затем"))
                    Spacer(Modifier.height(Spacing.Small))
                    ChipRow {
                        RuleTextHelper.Action.entries.forEach { action ->
                            OptionChip(
                                text = action.label(),
                                selected = quickNode == null && quickAction == action,
                                onClick = {
                                    quickAction = action
                                    quickNodeId = null
                                },
                            )
                        }
                        if (visibleServers.isNotEmpty()) {
                            OptionChip(
                                text = quickNode?.let { uiText("节点：${it.name}", "Node: ${it.name}", "Узел: ${it.name}") }
                                    ?: uiText("指定节点…", "Pick a node…", "Выбрать узел…"),
                                selected = quickNode != null,
                                onClick = { nodePicker = NodePickerPurpose.QuickAdd },
                            )
                        }
                    }
                    Spacer(Modifier.height(Spacing.Large))
                    Text(
                        text = when {
                            quickTarget.isBlank() -> uiText("例如：chatgpt.com、https://claude.ai/new、1.2.3.4", "e.g. chatgpt.com, https://claude.ai/new, 1.2.3.4", "например: chatgpt.com, https://claude.ai/new, 1.2.3.4")
                            quickLine == null -> uiText("这个地址不太对，请检查（整个网站和仅此域名需要带“.”的域名，IP 段需要 IP）。", "That doesn't look right. Whole-site and single-domain rules need a domain with a dot; IP rules need an IP.", "Похоже, адрес неверный: для сайта или домена нужен домен с точкой, для IP — IP-адрес.")
                            else -> uiText("将添加：$quickLine", "Will add: $quickLine", "Будет добавлено: $quickLine")
                        },
                        color = if (quickTarget.isNotBlank() && quickLine == null) Error else TextSecondary,
                        fontSize = TypeScale.Meta,
                        lineHeight = TypeScale.MetaLine,
                    )
                    Spacer(Modifier.height(Spacing.Large))
                    CompactPrimaryActionButton(
                        text = uiText("添加", "Add", "Добавить"),
                        enabled = quickLine != null,
                        onClick = {
                            val line = quickLine ?: return@CompactPrimaryActionButton
                            val (next, added) = RuleTextHelper.appendLines(input.text, listOf(line))
                            updateInput(TextFieldValue(next, TextRange(next.length)))
                            templateMessage = if (added == 0) tr("这条规则已经在列表里了。", "That rule is already in the list.", "Это правило уже есть в списке.") else null
                            quickTarget = ""
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            // Templates.
            item {
                SurfaceCard {
                    SectionTitle(uiText("常用模板", "Templates", "Шаблоны"))
                    SectionHint(uiText("点一下就加入一组常用规则，已有的不会重复添加。", "One tap adds a set of common rules; nothing is added twice.", "Одно нажатие добавляет набор правил; повторы пропускаются."))
                    Spacer(Modifier.height(Spacing.Large))
                    ChipRow {
                        RuleTextHelper.templates.forEach { template ->
                            val label = templateLabels[template.id]
                            AddChip(
                                text = label?.let { uiText(it.first, it.second, it.third) } ?: template.id,
                                onClick = {
                                    val (next, added) = RuleTextHelper.appendLines(input.text, template.lines)
                                    updateInput(TextFieldValue(next, TextRange(next.length)))
                                    templateMessage = if (added == 0) {
                                        tr("这些规则已经都在了。", "These rules are already there.", "Эти правила уже есть.")
                                    } else {
                                        tr("已添加 $added 条规则。", "Added $added rules.", "Добавлено правил: $added.")
                                    }
                                },
                            )
                        }
                    }
                    templateMessage?.let {
                        Text(it, color = Primary, fontSize = TypeScale.Meta, lineHeight = TypeScale.MetaLine, modifier = Modifier.padding(top = Spacing.Medium))
                    }
                }
            }
            // Readable list.
            item {
                SurfaceCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle(uiText("规则列表 · ${lineViews.size} 条", "Rules · ${lineViews.size}", "Правила · ${lineViews.size}"))
                    }
                    if (errorLines.isNotEmpty()) {
                        SectionHint(uiText("有 ${errorLines.size} 条无法识别（红色），修改或删除后才能保存。", "${errorLines.size} can't be recognized (red). Fix or delete them to save.", "Не распознано: ${errorLines.size} (красные). Исправьте или удалите их, чтобы сохранить."))
                    } else {
                        SectionHint(uiText("从上往下匹配，先命中的规则生效。", "Checked top to bottom; the first match wins.", "Проверяются сверху вниз, срабатывает первое совпадение."))
                    }
                    Spacer(Modifier.height(Spacing.Large))
                    if (lineViews.isEmpty()) {
                        Text(
                            uiText("还没有规则。用上面的“快速添加”或模板开始。", "No rules yet. Start with Quick add or a template above.", "Правил пока нет. Начните с быстрого добавления или шаблона."),
                            color = TextSecondary,
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Medium)) {
                        lineViews.forEach { view ->
                            RuleLineRow(
                                view = view,
                                broken = view.lineNumber in errorLines,
                                onDelete = {
                                    val next = RuleTextHelper.removeLine(input.text, view.lineNumber)
                                    updateInput(TextFieldValue(next, TextRange(next.length)))
                                },
                            )
                        }
                    }
                }
            }
            // Raw text, for people who know the format.
            item {
                val advancedChevron by animateFloatAsState(
                    targetValue = if (advancedOpen) 180f else 0f,
                    animationSpec = motionSpec(MotionDuration.Icon),
                    label = "advanced-chevron",
                )
                // uiText is @Composable, so it cannot run inside the semantics
                // block below (a plain lambda); resolve it here instead.
                val advancedStateDescription = if (advancedOpen) uiText("已展开", "Expanded", "Развёрнуто") else uiText("已收起", "Collapsed", "Свёрнуто")
                SurfaceCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = TouchTarget.Min)
                            .clickable { advancedOpen = !advancedOpen }
                            .semantics {
                                role = Role.Button
                                stateDescription = advancedStateDescription
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            SectionTitle(uiText("高级：直接编辑文本", "Advanced: edit the text", "Дополнительно: редактировать текст"))
                            SectionHint(uiText("Shadowrocket / Surge 格式，每行一条。", "Shadowrocket / Surge format, one rule per line.", "Формат Shadowrocket / Surge, по одному правилу в строке."))
                        }
                        TextAction(text = if (advancedOpen) uiText("收起", "Hide", "Скрыть") else uiText("展开", "Show", "Показать"), onClick = { advancedOpen = !advancedOpen })
                        Icon(
                            Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier
                                .size(IconSize.Standard)
                                // P4-W1: advancedChevron is an
                                // animateFloatAsState value; the old
                                // .rotate(value) read it in Composition
                                // and recomposed this item on every frame
                                // of the 200ms turn. The graphicsLayer
                                // lambda reads it in the Draw phase only.
                                .graphicsLayer { rotationZ = advancedChevron },
                        )
                    }
                    if (advancedOpen) {
                        Spacer(Modifier.height(Spacing.Large))
                        Text(
                            text = uiText("每行一条规则：规则类型,匹配内容,策略。支持 DOMAIN-SUFFIX、DOMAIN、DOMAIN-KEYWORD、URL-REGEX、IP-CIDR、IP-CIDR6、GEOIP。策略支持 DIRECT、PROXY、REJECT，也可以用下方节点菜单插入 NODE 策略。IP 规则可追加 no-resolve。"),
                            color = TextSecondary,
                            fontSize = TypeScale.Meta,
                            lineHeight = TypeScale.MetaLine,
                        )
                        Spacer(Modifier.height(Spacing.Large))
                        OutlinedTextField(
                            value = input,
                            onValueChange = ::updateInput,
                            modifier = Modifier.fillMaxWidth(),
                            textStyle = compactInputTextStyle(),
                            minLines = 8,
                            maxLines = 24,
                            visualTransformation = if (errorLines.isNotEmpty()) RuleErrorLineVisualTransformation(errorLines) else VisualTransformation.None,
                            label = { CompactInputLabel("规则文本") },
                            placeholder = { CompactInputPlaceholder("DOMAIN-SUFFIX,example.com,PROXY") },
                            shape = RoundedCornerShape(14.dp),
                            colors = ruleFieldColors(),
                        )
                        Spacer(Modifier.height(Spacing.Large))
                        RuleTextAutocompleteBar(value = input, onValueChange = ::updateInput)
                        Spacer(Modifier.height(Spacing.Large))
                        CompactPrimaryActionButton(
                            text = "插入节点策略",
                            enabled = visibleServers.isNotEmpty(),
                            onClick = { nodePicker = NodePickerPurpose.InsertIntoText },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        SectionHint(uiText("选择节点会把可识别的 NODE 策略插入到光标位置。订阅刷新后会优先按稳定节点信息重新绑定；找不到节点时默认走 PROXY。"))
                        Spacer(Modifier.height(Spacing.Large))
                        Eyebrow(uiText("格式（一般选自动）", "Format (Auto is fine)", "Формат (обычно «Авто»)"))
                        Spacer(Modifier.height(Spacing.Small))
                        ChipRow {
                            listOf(RuleSourceType.Auto, RuleSourceType.Shadowrocket, RuleSourceType.Surge).forEach { candidate ->
                                OptionChip(text = uiText(candidate.displayName()), selected = type == candidate, onClick = { type = candidate })
                            }
                        }
                    }
                    if (missingNodeLabels.isNotEmpty()) {
                        Text(
                            text = uiText(
                                "以下节点不存在，命中后将默认走代理，建议重新绑定：${missingNodeLabels.joinToString("、")}",
                                "Missing nodes will use PROXY by default. Rebind them: ${missingNodeLabels.joinToString(", ")}", "Отсутствующие узлы по умолчанию идут через PROXY. Привяжите заново: ${missingNodeLabels.joinToString(", ")}",
                            ),
                            color = Error,
                            modifier = Modifier.padding(top = Spacing.Large),
                        )
                    }
                }
            }
        } else {
            // URL: common sources.
            item {
                SurfaceCard {
                    SectionTitle(uiText("常用规则源", "Common sources", "Популярные источники"))
                    SectionHint(uiText("点一下自动填好名称、链接和处理方式（来自 blackmatrix7 规则库）。", "One tap fills in the name, link and action (from the blackmatrix7 rule collection).", "Одно нажатие заполнит название, ссылку и действие (из коллекции blackmatrix7)."))
                    Spacer(Modifier.height(Spacing.Large))
                    ChipRow {
                        RuleUrlPresets.all.forEach { preset ->
                            OptionChip(
                                text = uiText(preset.name),
                                selected = normalizedUrl == preset.url,
                                onClick = {
                                    updateInput(TextFieldValue(preset.url, TextRange(preset.url.length)))
                                    policy = preset.policy
                                    if (name.isBlank() || RuleUrlPresets.all.any { it.name == name || appText(it.name, language) == name }) {
                                        name = appText(preset.name, language)
                                    }
                                    linkCheck = LinkCheck.Idle
                                },
                            )
                        }
                    }
                }
            }
            // URL: action for lines without one.
            item {
                SurfaceCard {
                    SectionTitle(uiText("命中后怎么处理", "When a rule matches", "При совпадении"))
                    SectionHint(uiText("大多数规则列表只写网站、不写处理方式，就按这里处理；写了的以列表为准。", "Most lists only name sites; those use this. Lines that say what to do keep their own action.", "Большинство списков содержат только сайты — к ним применяется это действие. Строки со своим действием сохраняют его."))
                    Spacer(Modifier.height(Spacing.Large))
                    ChipRow {
                        listOf(RuleTargetPolicy.Proxy, RuleTargetPolicy.Direct, RuleTargetPolicy.Block).forEach { candidate ->
                            OptionChip(text = candidate.label(), selected = policy == candidate, onClick = { policy = candidate })
                        }
                    }
                    Spacer(Modifier.height(Spacing.Large))
                    Eyebrow(uiText("格式（一般选自动）", "Format (Auto is fine)", "Формат (обычно «Авто»)"))
                    Spacer(Modifier.height(Spacing.Small))
                    ChipRow {
                        listOf(RuleSourceType.Auto, RuleSourceType.Shadowrocket, RuleSourceType.Surge).forEach { candidate ->
                            OptionChip(text = uiText(candidate.displayName()), selected = type == candidate, onClick = { type = candidate })
                        }
                    }
                }
            }
            // URL: check before saving.
            item {
                SurfaceCard {
                    SectionTitle(uiText("检测链接", "Check the link", "Проверить ссылку"))
                    SectionHint(uiText("先下载试试，看能识别多少条规则。", "Download it once to see how many rules are recognized.", "Скачать один раз и посмотреть, сколько правил распознано."))
                    Spacer(Modifier.height(Spacing.Large))
                    OutlinedActionButton(
                        text = if (linkCheck == LinkCheck.Checking) uiText("检测中…", "Checking…", "Проверка…") else uiText("检测链接", "Check link", "Проверить"),
                        enabled = linkCheck != LinkCheck.Checking && (normalizedUrl.startsWith("http://") || normalizedUrl.startsWith("https://")),
                        onClick = {
                            linkCheck = LinkCheck.Checking
                            val url = normalizedUrl
                            scope.launch {
                                linkCheck = runCatching { RuleSourceManager.previewUrl(url, type, policy) }.fold(
                                    onSuccess = { LinkCheck.Ok(it.convertedRules, it.skippedRules) },
                                    onFailure = { LinkCheck.Failed(it.message ?: "") },
                                )
                            }
                        },
                    )
                    when (val check = linkCheck) {
                        is LinkCheck.Ok -> Text(
                            text = if (check.skipped == 0) {
                                uiText("可用：识别到 ${check.rules} 条规则。", "Works: ${check.rules} rules recognized.", "Работает: распознано правил: ${check.rules}.")
                            } else {
                                uiText("可用：识别到 ${check.rules} 条，另有 ${check.skipped} 条本 App 不支持会被跳过。", "Works: ${check.rules} recognized; ${check.skipped} unsupported will be skipped.", "Работает: распознано ${check.rules}, неподдерживаемых будет пропущено: ${check.skipped}.")
                            },
                            color = Success,
                            modifier = Modifier.padding(top = Spacing.Large),
                        )
                        is LinkCheck.Failed -> Text(
                            text = uiText("无法使用：${check.message}", "Can't use it: ${check.message}", "Не удалось: ${check.message}"),
                            color = Error,
                            modifier = Modifier.padding(top = Spacing.Large),
                        )
                        else -> Unit
                    }
                }
            }
        }

        item {
            // W4 item 7: no Save button — leaving auto-saves (exitAttempt).
            // The error only appears when an exit tried to save invalid
            // content; "放弃修改" next to it is the explicit way out.
            saveError?.let { error ->
                Text(text = error, color = Error, modifier = Modifier.padding(bottom = Spacing.Medium))
                TextAction(
                    text = uiText("放弃修改并返回", "Discard changes and go back", "Отменить изменения и выйти"),
                    onClick = onBack,
                )
            }
            Text(
                text = uiText("离开此页时自动保存。", "Saved automatically when you leave this page.", "Сохраняется автоматически при выходе."),
                color = TextSecondary,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
                modifier = Modifier.padding(top = if (saveError != null) Spacing.Large else Spacing.Medium),
            )
            // Delete lives here now that the list opens the editor directly
            // (the detail screen is no longer on the path). New sources show
            // no row: nothing is saved yet. Wording mirrors the detail screen.
            if (editingSource != null && onDelete != null) {
                Spacer(Modifier.height(Spacing.XLarge))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = TouchTarget.Min)
                        .clip(CircleShape)
                        .background(Error.copy(alpha = 0.10f))
                        .clickable { showDeleteDialog = true }
                        .padding(horizontal = Spacing.ContentPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = uiText(
                            if (editingSource?.systemDefault == true) "恢复默认" else "删除规则源",
                            if (editingSource?.systemDefault == true) "Reset to default" else "Delete rule source",
                            if (editingSource?.systemDefault == true) "Сбросить" else "Удалить источник",
                        ),
                        color = Error,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = TypeScale.Meta,
                        lineHeight = TypeScale.MetaLine,
                    )
                }
            }
        }
    }

    if (showDeleteDialog) {
        editingSource?.let { source ->
            ConfirmDeleteDialog(
                title = if (source.systemDefault) "恢复默认规则" else "删除规则源",
                message = if (source.systemDefault) {
                    uiText("确认把“${source.name}”恢复为系统默认状态？已缓存的规则统计会被清空。", "Reset \"${source.name}\" to its default state? Cached rule stats will be cleared.", "Сбросить «${source.name}» к состоянию по умолчанию? Кэшированная статистика правил будет очищена.")
                } else {
                    uiText("确认删除“${source.name}”？本地保存的转换规则也会一起移除。", "Delete \"${source.name}\"? Its locally saved converted rules will also be removed.", "Удалить «${source.name}»? Локально сохранённые преобразованные правила тоже будут удалены.")
                },
                confirmText = if (source.systemDefault) "恢复默认" else "删除",
                onConfirm = {
                    showDeleteDialog = false
                    onDelete?.invoke()
                },
                onDismiss = { showDeleteDialog = false },
            )
        }
    }

    nodePicker?.let { purpose ->
        NodePolicyPickerDialog(
            servers = visibleServers,
            onDismiss = { nodePicker = null },
            onSelect = { server ->
                when (purpose) {
                    NodePickerPurpose.InsertIntoText -> updateInput(input.insertText(RuleSourceManager.nodePolicyToken(server)))
                    NodePickerPurpose.QuickAdd -> quickNodeId = server.id
                }
                nodePicker = null
            },
        )
    }
}

@Composable
private fun RuleLineRow(
    view: RuleTextHelper.LineView,
    broken: Boolean,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(Radius.MediumShape)
            .background(if (broken) Error.copy(alpha = 0.10f) else SurfaceHigh)
            .padding(start = Spacing.Large, top = Spacing.Medium, bottom = Spacing.Medium, end = Spacing.XSmall),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (broken) uiText("第 ${view.lineNumber} 行无法识别", "Line ${view.lineNumber} isn't recognized", "Строка ${view.lineNumber} не распознана") else view.describe(),
                color = if (broken) Error else TextPrimary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = view.raw,
                color = TextSecondary,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!broken) {
            val (label, color) = when {
                view.nodeLabel != null -> uiText("节点 ${view.nodeLabel}", "Node ${view.nodeLabel}", "Узел ${view.nodeLabel}") to Primary
                view.action == RuleTextHelper.Action.Direct -> view.action.label() to Success
                view.action == RuleTextHelper.Action.Reject -> view.action.label() to Error
                else -> RuleTextHelper.Action.Proxy.label() to Primary
            }
            Text(
                text = label,
                color = color,
                fontSize = TypeScale.Tiny,
                lineHeight = TypeScale.TinyLine,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier
                    .widthIn(max = 120.dp)
                    .clip(Radius.SmallShape)
                    .background(color.copy(alpha = 0.14f))
                    .padding(horizontal = Spacing.Medium, vertical = Spacing.XSmall),
            )
        }
        CompactIconAction(
            icon = Icons.Rounded.Close,
            tint = TextSecondary,
            // TalkBack name (was unnamed): deletes this parsed rule line.
            contentDescription = uiText("删除这条规则", "Delete this rule", "Удалить правило"),
            onClick = onDelete,
        )
    }
}

private fun TextFieldValue.insertText(text: String): TextFieldValue {
    val start = selection.start.coerceIn(0, this.text.length)
    val end = selection.end.coerceIn(0, this.text.length)
    val rangeStart = minOf(start, end)
    val rangeEnd = maxOf(start, end)
    val nextText = this.text.replaceRange(rangeStart, rangeEnd, text)
    val nextCursor = rangeStart + text.length
    return copy(text = nextText, selection = TextRange(nextCursor))
}

private class RuleErrorLineVisualTransformation(
    private val errorLineNumbers: Set<Int>,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val builder = AnnotatedString.Builder(text)
        var lineNumber = 1
        var lineStart = 0
        val rawText = text.text

        while (lineStart <= rawText.length) {
            val lineEnd = rawText.indexOf('\n', lineStart).let { if (it < 0) rawText.length else it }
            if (errorLineNumbers.contains(lineNumber)) {
                builder.addStyle(
                    style = SpanStyle(color = Error),
                    start = lineStart,
                    end = lineEnd,
                )
            }
            if (lineEnd == rawText.length) break
            lineStart = lineEnd + 1
            lineNumber += 1
        }

        return TransformedText(builder.toAnnotatedString(), OffsetMapping.Identity)
    }
}

@Composable
private fun NodePolicyPickerDialog(
    servers: List<ServerNode>,
    onDismiss: () -> Unit,
    onSelect: (ServerNode) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val filteredServers = remember(query, servers) {
        val keyword = query.trim()
        if (keyword.isBlank()) {
            servers
        } else {
            servers.filter { server ->
                server.policyNodeSearchText().contains(keyword, ignoreCase = true)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(uiText("选择策略节点"), fontWeight = FontWeight.ExtraBold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.Large)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = ButtonHeight.Large),
                    textStyle = compactInputTextStyle(),
                    label = { CompactInputLabel("搜索节点") },
                    placeholder = { CompactInputPlaceholder("输入节点名、订阅、协议") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SurfaceLow,
                        unfocusedContainerColor = SurfaceLow,
                        focusedBorderColor = Primary.copy(alpha = 0.3f),
                        unfocusedBorderColor = Color.Transparent,
                        cursorColor = Primary,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                )
                Text(
                    text = uiText("点击节点后会插入可长期识别的 NODE 策略。"),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                )
                if (filteredServers.isEmpty()) {
                    Text(
                        text = uiText("没有匹配的节点。"),
                        color = TextSecondary,
                        modifier = Modifier.padding(vertical = Spacing.XLarge),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(Spacing.Medium),
                    ) {
                        items(filteredServers, key = { it.id }, contentType = { "server" }) { server ->
                            NodePolicyPickerRow(
                                server = server,
                                onClick = { onSelect(server) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(uiText("关闭"), color = Primary, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = SurfaceHigh,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
    )
}

@Composable
private fun NodePolicyPickerRow(
    server: ServerNode,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(Radius.MediumShape)
            .background(SurfaceLow)
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.Large, vertical = Spacing.Large),
    ) {
        Text(
            text = server.name,
            color = TextPrimary,
            fontSize = TypeScale.Body,
            lineHeight = TypeScale.BodyLine,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = uiText(server.policyNodeSubtitle()),
            color = TextSecondary,
            fontSize = TypeScale.Meta,
            lineHeight = TypeScale.MetaLine,
            modifier = Modifier.padding(top = Spacing.XSmall),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun ServerNode.policyNodeSubtitle(): String {
    return listOf(
        subscription.ifBlank { "本地节点" },
        protocol,
        transport,
        listOf(address, port).filter { it.isNotBlank() }.joinToString(":"),
    ).filter { it.isNotBlank() }.joinToString(" · ")
}

private fun ServerNode.policyNodeSearchText(): String {
    return listOf(
        name,
        subscription,
        protocol,
        transport,
        region,
        address,
        port,
    ).joinToString(" ")
}

@Composable
private fun RuleTextAutocompleteBar(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
) {
    val suggestions = remember(value.text, value.selection) { value.ruleTextCompletions() }
    if (suggestions.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Medium)) {
        Text(
            text = uiText("自动补全"),
            color = TextSecondary,
            fontSize = TypeScale.Meta,
            lineHeight = TypeScale.MetaLine,
            fontWeight = FontWeight.Bold,
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
        ) {
            suggestions.forEach { suggestion ->
                ModeChip(
                    text = suggestion.label,
                    selected = false,
                ) {
                    onValueChange(value.replaceCurrentRuleToken(suggestion.insertion, suggestion.cursorOffset))
                }
            }
        }
    }
}

private data class RuleCompletion(
    val label: String,
    val insertion: String,
    val cursorOffset: Int? = null,
)

private fun TextFieldValue.ruleTextCompletions(): List<RuleCompletion> {
    val context = currentRuleTokenContext()
    val token = context.token.uppercase()
    val typeSuggestions = listOf(
        "DOMAIN-SUFFIX",
        "DOMAIN",
        "DOMAIN-KEYWORD",
        "URL-REGEX",
        "IP-CIDR",
        "IP-CIDR6",
        "GEOIP",
    )
    val policySuggestions = listOf("DIRECT", "PROXY", "REJECT", "no-resolve")
    return when (context.partIndex) {
        0 -> typeSuggestions
            .filter { token.isBlank() || it.startsWith(token) }
            .map { RuleCompletion(label = it, insertion = "$it,") }

        1 -> when (context.ruleType) {
            "DOMAIN-SUFFIX", "DOMAIN" -> listOf(
                RuleCompletion("example.com", "example.com,"),
                RuleCompletion("google.com", "google.com,"),
                RuleCompletion("openai.com", "openai.com,"),
            )
            "DOMAIN-KEYWORD" -> listOf(
                RuleCompletion("openai", "openai,"),
                RuleCompletion("google", "google,"),
                RuleCompletion("youtube", "youtube,"),
            )
            "URL-REGEX" -> listOf(
                RuleCompletion("^(.+\\.)?example\\.com$", "^(.+\\.)?example\\.com$,"),
                RuleCompletion(".*\\.googlevideo\\.com$", ".*\\.googlevideo\\.com$,"),
            )
            "IP-CIDR" -> listOf(
                RuleCompletion("8.8.8.8/32", "8.8.8.8/32,"),
                RuleCompletion("1.1.1.1/32", "1.1.1.1/32,"),
                RuleCompletion("192.168.0.0/16", "192.168.0.0/16,"),
            )
            "IP-CIDR6" -> listOf(
                RuleCompletion("2001:4860:4860::8888/128", "2001:4860:4860::8888/128,"),
            )
            "GEOIP" -> listOf(
                RuleCompletion("CN", "CN,"),
                RuleCompletion("US", "US,"),
                RuleCompletion("JP", "JP,"),
            )
            else -> emptyList()
        }.filter { token.isBlank() || it.insertion.uppercase().startsWith(token) }

        else -> policySuggestions
            .filter { token.isBlank() || it.uppercase().startsWith(token) }
            .map { RuleCompletion(label = it, insertion = it) }
    }
}

private data class RuleTokenContext(
    val start: Int,
    val end: Int,
    val token: String,
    val partIndex: Int,
    val ruleType: String,
)

private fun TextFieldValue.currentRuleTokenContext(): RuleTokenContext {
    val cursor = selection.start.coerceIn(0, text.length)
    val lineStart = text.lastIndexOf('\n', (cursor - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
    val lineEnd = text.indexOf('\n', cursor).let { if (it < 0) text.length else it }
    val line = text.substring(lineStart, lineEnd)
    val relativeCursor = cursor - lineStart
    val tokenStartInLine = line.lastIndexOf(',', (relativeCursor - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
    val tokenEndInLine = line.indexOf(',', relativeCursor).let { if (it < 0) line.length else it }
    val partIndex = line.take(tokenStartInLine).count { it == ',' }
    val ruleType = line.substringBefore(",").trim().uppercase()
    return RuleTokenContext(
        start = lineStart + tokenStartInLine,
        end = lineStart + tokenEndInLine,
        token = text.substring(lineStart + tokenStartInLine, lineStart + tokenEndInLine).trim(),
        partIndex = partIndex,
        ruleType = ruleType,
    )
}

private fun TextFieldValue.replaceCurrentRuleToken(
    insertion: String,
    cursorOffset: Int? = null,
): TextFieldValue {
    val context = currentRuleTokenContext()
    val prefixWhitespace = text.substring(context.start, context.end).takeWhile { it.isWhitespace() }
    val replacement = prefixWhitespace + insertion
    val nextText = text.replaceRange(context.start, context.end, replacement)
    val nextCursor = context.start + (cursorOffset ?: replacement.length)
    return copy(text = nextText, selection = TextRange(nextCursor.coerceIn(0, nextText.length)))
}

@Composable
private fun InactiveRulesHint() {
    Text(
        text = uiText("全局模式下不生效"),
        color = TextSecondary,
        fontSize = TypeScale.Tiny,
        lineHeight = TypeScale.TinyLine,
    )
}

/** Warning at the top of the top-priority rule editor. */
@Composable
private fun TopRuleWarning() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(Radius.LargeShape)
            .background(Warning.copy(alpha = 0.12f))
            .padding(Spacing.Large),
    ) {
        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = Warning, modifier = Modifier.size(IconSize.Standard))
        Spacer(Modifier.width(Spacing.Large))
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.XSmall)) {
            Text(
                text = uiText("请谨慎设置", "Set with care", "Задавайте осторожно"),
                color = TextPrimary,
                fontSize = TypeScale.ListTitle,
                lineHeight = TypeScale.ListTitleLine,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = uiText(
                    "这里的规则排在所有规则之前，包括分应用节点、自定义规则、流媒体分流，全局代理模式下也照样生效。连接只要匹配就按这里走，下面的规则不会再看。写错一条，可能让某些网站、App 甚至全部网络无法使用。",
                    "These rules come before every other rule, per-app nodes, custom rules and media routing included, and they still apply in global mode. A connection that matches goes the way set here, and no rule below is looked at. One wrong line can break some sites, apps or the whole network.",
                    "Эти правила идут раньше всех остальных, включая узлы приложений, свои правила и медиа-маршрутизацию, и действуют даже в глобальном режиме. Совпавшее соединение идёт так, как задано здесь, правила ниже не проверяются. Одна ошибочная строка может сломать сайты, приложения или всю сеть.",
                ),
                color = TextPrimary,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
            )
        }
    }
}
