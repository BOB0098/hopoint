package com.mallocgfw.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.model.SpeedTestSizeOptionsMb
import com.mallocgfw.app.ui.theme.Error
import com.mallocgfw.app.ui.theme.SurfaceLow
import com.mallocgfw.app.ui.theme.TextPrimary
import com.mallocgfw.app.ui.theme.TextSecondary
import com.mallocgfw.app.ui.theme.Warning

// Tabular digits for the estimate headline (MainScreens' TabularNumbers is
// private to that file; ImportScreens/SettingsScreens keep their own copy
// the same way).
private val tabularNums = TextStyle(fontFeatureSettings = "tnum")

/**
 * Speed-test dialog (peer research §5 pattern 2, Hiddify
 * `lib/features/proxy/widget/upload_test_dialog.dart` — the only one of
 * the three researched apps that shows the traffic cost before testing):
 * three segmented groups — test type, data per proxy, which proxies —
 * plus a live cost-estimate card and Cancel / Start via [ChoiceDialogFrame].
 *
 * Mapped onto the real engine: latency is NodeLatencyTester (one tiny
 * probe request per node, no data size); download is NodeSpeedTester (up
 * to [sizeMb] per node, 10 s max — [com.mallocgfw.app.xray.NodeSpeedTester.DURATION_MS]).
 *
 * Two documented deviations from Hiddify:
 * - No upload option: the engine has no upload test, so "上传" is not
 *   offered. Hiddify offers download / upload / both; Hopoint offers
 *   latency / download / both instead.
 * - Sizes are the real [SpeedTestSizeOptionsMb] filtered to ≤ 50 MB
 *   (1/5/10/25/50): 1 MB is the default since 2026-12-04
 *   (user-confirmed, Hiddify parity); 100 MB is left in Settings only.
 * - Downloads are strictly serial, one node after another: the probe
 *   core holds one lock per download (see [com.mallocgfw.app.xray.NodeSpeedTester]),
 *   so the estimate below uses the serial 12 s/node formula — it is
 *   the real wall-clock math, not a placeholder.
 *
 * Scope ranks by the latest latency results (only `latencyMs > 0 &&
 * stable` nodes count, so "最快 N 个" never picks an untested node).
 * The estimate is computed ONLY from the real selections: downloads run
 * one after another, each at most [sizeMb] and ~10 s (12 s per node incl.
 * overhead, the same formula the old group download dialog used);
 * latency is one small request per node — no MB number is claimed for it.
 * When the download total reaches 500 MB the estimate turns [Warning]
 * orange (research requirement).
 *
 * The segments use the shared [SegmentedControl] from CommonComponents
 * (selected segment filled Primary with AccentContentColor text,
 * unselected SurfaceTone, 48dp min height, pill shape) — it already
 * exists, so this file does not define its own.
 */
@Composable
internal fun NodesSpeedTestDialog(
    nodes: List<ServerNode>,
    sizeMb: Int,
    onSizeChange: (Int) -> Unit,
    onClearResults: (() -> Unit)?,
    /** S8: the Boolean is forceRetest — the dialog's "强制全测". */
    onTestLatency: (List<String>, Boolean) -> Unit,
    onTestDownload: (groupId: String, nodeIds: List<String>) -> Unit,
    onDismiss: () -> Unit,
    /** Opening test type. Callers preset it (the nodes action row's
     * "测上下行" opens on download); the key resets the choice when the
     * preset changes, and the user can still switch inside the dialog. */
    initialTestType: String = "latency",
    /**
     * F7 (Hiddify HISTORY.md v5.9.9): long-press the dialog title to open
     * the speed-test settings. Default no-op keeps the screenshot tests
     * and any other caller compiling; the real caller (ServersScreen,
     * wired in MallocGfwApp) navigates to the Settings page.
     */
    onOpenSpeedTestSettings: () -> Unit = {},
    /**
     * G1: settings mode — opened from the Settings page's "测速" summary
     * row (D track wires `settingsMode = true`). No test runs: "开始测试"
     * is hidden, the primary button is "完成" (saves the size default and
     * closes) and the secondary is "关闭". Only the per-proxy size is
     * editable here — test type and scope are per-run choices, not
     * persisted defaults, so they (and the cost estimate and the
     * clear-results row, which both describe a test run) are hidden.
     * Default false keeps every normal call compiling unchanged.
     */
    settingsMode: Boolean = false,
) {
    val byLatency = remember(nodes) { nodes.filter { it.latencyMs > 0 && it.stable }.sortedBy { it.latencyMs } }
    // Dialog choice survives rotation (scan 1.13). Default is latency-only
    // (user decision 2026-12-04): the first Start costs almost no data;
    // download is an explicit choice. The one-tap bolt is the FlClash
    // path for latency; this dialog is the Hiddify path for download.
    var testType by rememberSaveable(initialTestType) { mutableStateOf(initialTestType) }
    var chosenSizeMb by rememberSaveable(sizeMb) { mutableStateOf(sizeMb) }
    // Default scope follows what is actually available, fastest-first:
    // "top20" when at least 20 nodes have a latency result (the
    // recommended first-run scope: 20 nodes x 1 MB = ~20 MB, well under
    // the 500 MB warning), then "top10" / "top5", otherwise "all".
    // (The screenshot draft defaulted to "top10" whenever the list had
    // more than 10 nodes, even with fewer than 10 tested — then no segment
    // matched the selection.)
    var scope by rememberSaveable {
        mutableStateOf(
            when {
                byLatency.size >= 20 -> "top20"
                byLatency.size >= 10 -> "top10"
                byLatency.size >= 5 -> "top5"
                else -> "all"
            },
        )
    }
    // "已清除" check state (Hiddify behavior): the dialog stays open so
    // the user can still start a fresh test right after clearing.
    var resultsCleared by rememberSaveable { mutableStateOf(false) }
    val sizeOptions = remember { SpeedTestSizeOptionsMb.filter { it <= 50 } }
    // Safety clamp: a restored `scope` (rotation) can name a tier the
    // current latency data no longer supports; fall back to "全部"
    // instead of testing an empty list.
    val effectiveScope = when (scope) {
        "top5" -> if (byLatency.size >= 5) scope else "all"
        "top10" -> if (byLatency.size >= 10) scope else "all"
        "top20" -> if (byLatency.size >= 20) scope else "all"
        else -> scope
    }
    val chosen = when (effectiveScope) {
        "top5" -> byLatency.take(5)
        "top10" -> byLatency.take(10)
        "top20" -> byLatency.take(20)
        else -> nodes
    }
    val includesDownload = testType != "latency"
    val includesLatency = testType != "download"
    val downloadBytes = chosen.size.toLong() * chosenSizeMb * 1024L * 1024L
    val downloadMinutes = (chosen.size * 12 + 59) / 60
    // S8: off by default — nodes tested in the last 15 minutes are
    // skipped (the engine filters them in testGroupLatency). The count
    // below tells the user how many of the chosen nodes that is, so the
    // estimate stays honest about what will actually run.
    var forceRetest by rememberSaveable { mutableStateOf(false) }
    val recentlyTestedCount = remember(chosen) {
        val cutoff = System.currentTimeMillis() - LATENCY_RECENT_SKIP_MS
        chosen.count { it.latencyTestedAtMs > cutoff }
    }
    // Research §4.5: the estimate turns warning orange at ≥ 500 MB.
    val estimateOverBudget = includesDownload && downloadBytes >= 500L * 1024L * 1024L
    ChoiceDialogFrame(
        icon = Icons.Rounded.Speed,
        title = uiText("测速", "Test nodes", "Проверить узлы"),
        subtitle = if (settingsMode) {
            uiText("改好默认值，下次测速就按这个来。", "Set the defaults; the next test uses them.", "Настройте значения по умолчанию для следующих проверок.")
        } else {
            uiText("先看清要花多少流量，再开始。", "See the data cost before you start.", "Сначала посмотрите, сколько трафика уйдёт.")
        },
        note = null,
        canSave = if (settingsMode) true else chosen.isNotEmpty(),
        saveText = if (settingsMode) {
            uiText("完成", "Done", "Готово")
        } else {
            uiText("开始测试", "Start test", "Начать")
        },
        dismissText = if (settingsMode) uiText("关闭", "Close", "Закрыть") else "",
        onDismiss = onDismiss,
        onTitleLongClick = onOpenSpeedTestSettings,
        titleLongClickLabel = uiText("打开测速设置", "Open speed test settings", "Открыть настройки проверки скорости"),
        onSave = {
            if (settingsMode) {
                // G1: only the size default is persisted; no test runs.
                if (chosenSizeMb != sizeMb) onSizeChange(chosenSizeMb)
                onDismiss()
            } else {
                if (includesDownload && chosenSizeMb != sizeMb) onSizeChange(chosenSizeMb)
                if (includesLatency) onTestLatency(chosen.map { it.id }, forceRetest)
                if (includesDownload) {
                    // The engine's download entry is per-group; the flat list
                    // has no group, so the first chosen node's group is the
                    // progress-display key (the test itself runs on the ids).
                    val groupId = chosen.firstOrNull()?.groupId.orEmpty()
                    onTestDownload(groupId, chosen.map { it.id })
                }
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.Large)) {
            // G1 settings mode: test type and scope are per-run choices,
            // not persisted defaults — only the size section shows.
            if (!settingsMode) {
                Text(
                    text = uiText("测试项目", "What to test", "Что проверять"),
                    color = TextPrimary,
                    fontSize = TypeScale.Body,
                    lineHeight = TypeScale.BodyLine,
                    fontWeight = FontWeight.SemiBold,
                )
                SegmentedControl(
                    options = listOf(
                        "latency" to uiText("延迟", "Latency", "Задержка"),
                        "download" to uiText("下载速度", "Download", "Загрузка"),
                        "both" to uiText("两者", "Both", "Оба"),
                    ),
                    selected = testType,
                    onSelect = { testType = it },
                )
            }
            if (settingsMode || includesDownload) {
                Text(
                    text = uiText("每代理数据量", "Data per proxy", "Трафик на прокси"),
                    color = TextPrimary,
                    fontSize = TypeScale.Body,
                    lineHeight = TypeScale.BodyLine,
                    fontWeight = FontWeight.SemiBold,
                )
                SegmentedControl(
                    options = sizeOptions.map { it to uiText("$it MB") },
                    selected = chosenSizeMb,
                    onSelect = { chosenSizeMb = it },
                )
            }
            if (settingsMode) {
                Text(
                    text = uiText(
                        "测试项目与范围每次测速时再选，这里只改每代理数据量默认值。",
                        "Test type and scope are picked per test; only the per-proxy data default changes here.",
                        "Тип проверки и охват выбираются при каждой проверке; здесь меняется только объём данных на прокси по умолчанию.",
                    ),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                )
            }
            // G1 settings mode ends here: scope, estimate and
            // clear-results all describe a test run, not a default.
            if (!settingsMode) {
                Text(
                    text = uiText("测哪些代理", "Which proxies", "Какие прокси"),
                color = TextPrimary,
                fontSize = TypeScale.Body,
                lineHeight = TypeScale.BodyLine,
                fontWeight = FontWeight.SemiBold,
            )
            // §1.5(b) (user decision 2026-12-04 17:46): the fastest-N
            // tiers are ALWAYS shown — never Hiddify's silent no-op
            // (an offered tier that tests nothing). A tier with too few
            // tested nodes is greyed out, with the reason underneath.
            // "全部" is always available.
            SegmentedControl(
                options = listOf(
                    "top5" to uiText("最快 5 个", "Fastest 5", "Быстрые: 5"),
                    "top10" to uiText("最快 10 个", "Fastest 10", "Быстрые: 10"),
                    "top20" to uiText("最快 20 个", "Fastest 20", "Быстрые: 20"),
                    "all" to uiText("全部", "All", "Все"),
                ),
                selected = effectiveScope,
                onSelect = { scope = it },
                disabledOptions = buildSet {
                    if (byLatency.size < 5) add("top5")
                    if (byLatency.size < 10) add("top10")
                    if (byLatency.size < 20) add("top20")
                },
            )
            if (byLatency.size < 20) {
                Text(
                    text = if (byLatency.isEmpty()) {
                        uiText(
                            "先跑一次延迟，最快 N 个就出来了。",
                            "Run a latency test first — then the fastest-N options unlock.",
                            "Сначала проверьте задержку — тогда появятся варианты «самые быстрые».",
                        )
                    } else {
                        uiText(
                            "已测 ${byLatency.size} 个：再测一些，更多“最快 N 个”档位就出来了。",
                            "Tested ${byLatency.size}: test a few more to unlock more fastest-N tiers.",
                            "Проверено: ${byLatency.size}. Проверьте ещё несколько, чтобы открыть остальные варианты.",
                        )
                    },
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                )
            }
            // S8: "强制全测" — off by default, the engine skips nodes
            // tested in the last 15 minutes. The shared SettingToggleRow
            // keeps the switch semantics (role + state) in one place.
            SettingToggleRow(
                title = uiText("强制全测", "Force full test", "Принудительная проверка"),
                subtitle = uiText("忽略 15 分钟内已测的节点，全部重测", "Retest every node, ignoring results from the last 15 minutes", "Проверить все узлы заново, игнорируя результаты за последние 15 минут"),
                checked = forceRetest,
                onToggle = { forceRetest = !forceRetest },
            )
            if (!forceRetest && recentlyTestedCount > 0) {
                Text(
                    text = uiText(
                        "其中 $recentlyTestedCount 个 15 分钟内已测过，将跳过",
                        "$recentlyTestedCount of these were tested in the last 15 minutes and will be skipped",
                        "Из них $recentlyTestedCount уже проверялись за последние 15 минут и будут пропущены",
                    ),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                )
            }
            // Live estimate card: updates as the choices change.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(Radius.MediumShape)
                    .background(SurfaceLow)
                    .padding(Spacing.Large),
                verticalArrangement = Arrangement.spacedBy(Spacing.TightGap),
            ) {
                Text(
                    text = when {
                        includesDownload -> uiText("≈ ${formatByteCount(downloadBytes)} · 约 $downloadMinutes 分钟", "≈ ${formatByteCount(downloadBytes)} · about $downloadMinutes min", "≈ ${formatByteCount(downloadBytes)} · ~$downloadMinutes мин")
                        else -> uiText("几乎不耗流量", "Almost no data", "Почти без трафика")
                    },
                    color = if (estimateOverBudget) Warning else TextPrimary,
                    fontSize = TypeScale.CardTitle,
                    lineHeight = TypeScale.CardTitleLine,
                    fontWeight = FontWeight.Bold,
                    style = tabularNums,
                )
                Text(
                    text = when {
                        includesDownload && includesLatency -> uiText(
                            "${chosen.size} 个代理：下载一个接一个，各最多 $chosenSizeMb MB、约 10 秒，另加延迟检测（每次一个小请求）。不支持的节点会跳过。",
                            "${chosen.size} proxies: downloads run one after another, each at most $chosenSizeMb MB in about 10 s, plus a latency probe (one small request each). Unsupported nodes are skipped.",
                            "${chosen.size} прокси: загрузки идут одна за другой, до $chosenSizeMb МБ (~10 с) каждая, плюс проверка задержки (один маленький запрос). Неподдерживаемые пропускаются.",
                        )
                        includesDownload -> uiText(
                            "${chosen.size} 个代理，下载一个接一个，各最多 $chosenSizeMb MB、约 10 秒。不支持的节点会跳过。",
                            "${chosen.size} proxies, downloads run one after another, each at most $chosenSizeMb MB in about 10 s. Unsupported nodes are skipped.",
                            "${chosen.size} прокси, загрузки одна за другой, до $chosenSizeMb МБ (~10 с) каждая. Неподдерживаемые пропускаются.",
                        )
                        else -> uiText(
                            "${chosen.size} 个代理，每次一个小请求测延迟。",
                            "${chosen.size} proxies, one small request each for latency.",
                            "${chosen.size} прокси, по одному маленькому запросу на задержку.",
                        )
                    },
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                    style = tabularNums,
                )
            }
            if (onClearResults != null) {
                if (resultsCleared) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = TouchTarget.Min)
                            .padding(vertical = Spacing.Medium),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = uiText("已清除", "Cleared", "Очищено"),
                            color = TextSecondary,
                            fontSize = TypeScale.Body,
                            lineHeight = TypeScale.BodyLine,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = Spacing.TightGap),
                        )
                    }
                } else {
                    Text(
                        text = uiText("清除已保存的结果", "Clear saved results", "Очистить сохранённые результаты"),
                        color = Error,
                        fontSize = TypeScale.Body,
                        lineHeight = TypeScale.BodyLine,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = TouchTarget.Min)
                            .clickable(onClick = { onClearResults(); resultsCleared = true })
                            .padding(vertical = Spacing.Medium),
                    )
                }
            }
            } // if (!settingsMode): scope + estimate + clear-results
        }
    }
}
