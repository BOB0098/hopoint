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
 *   (5/10/25/50): Hiddify's 1 MB was never an option — the store clamps
 *   to the list — and 100 MB is left in Settings only.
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
    onTestLatency: (List<String>) -> Unit,
    onTestDownload: (groupId: String, nodeIds: List<String>) -> Unit,
    onDismiss: () -> Unit,
    /** Opening test type. Callers preset it (the nodes action row's
     * "测上下行" opens on download); the key resets the choice when the
     * preset changes, and the user can still switch inside the dialog. */
    initialTestType: String = "latency",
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
    // recommended first-run scope: 20 nodes x 5 MB = ~100 MB, well under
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
    val chosen = when (scope) {
        "top5" -> byLatency.take(5)
        "top10" -> byLatency.take(10)
        "top20" -> byLatency.take(20)
        else -> nodes
    }
    val includesDownload = testType != "latency"
    val includesLatency = testType != "download"
    val downloadBytes = chosen.size.toLong() * chosenSizeMb * 1024L * 1024L
    val downloadMinutes = (chosen.size * 12 + 59) / 60
    // Research §4.5: the estimate turns warning orange at ≥ 500 MB.
    val estimateOverBudget = includesDownload && downloadBytes >= 500L * 1024L * 1024L
    ChoiceDialogFrame(
        icon = Icons.Rounded.Speed,
        title = uiText("测速", "Test nodes", "Проверить узлы"),
        subtitle = uiText("先看清要花多少流量，再开始。", "See the data cost before you start.", "Сначала посмотрите, сколько трафика уйдёт."),
        note = null,
        canSave = chosen.isNotEmpty(),
        saveText = uiText("开始测试", "Start test", "Начать"),
        onDismiss = onDismiss,
        onSave = {
            if (includesDownload && chosenSizeMb != sizeMb) onSizeChange(chosenSizeMb)
            if (includesLatency) onTestLatency(chosen.map { it.id })
            if (includesDownload) {
                // The engine's download entry is per-group; the flat list
                // has no group, so the first chosen node's group is the
                // progress-display key (the test itself runs on the ids).
                val groupId = chosen.firstOrNull()?.groupId.orEmpty()
                onTestDownload(groupId, chosen.map { it.id })
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.Large)) {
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
            if (includesDownload) {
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
            Text(
                text = uiText("测哪些代理", "Which proxies", "Какие прокси"),
                color = TextPrimary,
                fontSize = TypeScale.Body,
                lineHeight = TypeScale.BodyLine,
                fontWeight = FontWeight.SemiBold,
            )
            SegmentedControl(
                options = buildList {
                    if (byLatency.size >= 5) add("top5" to uiText("最快 5 个", "Fastest 5", "Быстрые: 5"))
                    if (byLatency.size >= 10) add("top10" to uiText("最快 10 个", "Fastest 10", "Быстрые: 10"))
                    if (byLatency.size >= 20) add("top20" to uiText("最快 20 个", "Fastest 20", "Быстрые: 20"))
                    add("all" to uiText("全部", "All", "Все"))
                },
                selected = scope,
                onSelect = { scope = it },
            )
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
                            "${chosen.size} 个代理：下载各最多 $chosenSizeMb MB、约 10 秒，另加延迟检测（每次一个小请求）。不支持的节点会跳过。",
                            "${chosen.size} proxies: each downloads at most $chosenSizeMb MB in about 10 s, plus a latency probe (one small request each). Unsupported nodes are skipped.",
                            "${chosen.size} прокси: каждый качает до $chosenSizeMb МБ (~10 с) плюс проверка задержки (один маленький запрос). Неподдерживаемые пропускаются.",
                        )
                        includesDownload -> uiText(
                            "${chosen.size} 个代理各最多下载 $chosenSizeMb MB、约 10 秒。不支持的节点会跳过。",
                            "${chosen.size} proxies, each downloads at most $chosenSizeMb MB in about 10 s. Unsupported nodes are skipped.",
                            "${chosen.size} прокси, каждый качает до $chosenSizeMb МБ (~10 с). Неподдерживаемые пропускаются.",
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
        }
    }
}
