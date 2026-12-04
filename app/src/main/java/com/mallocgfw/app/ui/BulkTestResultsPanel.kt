package com.mallocgfw.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.ui.theme.Error
import com.mallocgfw.app.ui.theme.Primary
import com.mallocgfw.app.ui.theme.Success
import com.mallocgfw.app.ui.theme.SurfaceLow
import com.mallocgfw.app.ui.theme.TextPrimary
import com.mallocgfw.app.ui.theme.TextSecondary
import com.mallocgfw.app.ui.theme.Warning

// Tabular digits for counts and latencies (MainScreens' TabularNumbers is
// private to that file; NodesSpeedTestDialog keeps its own copy the same way).
private val bulkTabularNums = TextStyle(fontFeatureSettings = "tnum")

/** Rows shown in the results list before the "仅显示前 N 个" note. */
private const val BULK_RESULTS_MAX_ROWS = 30

/** Histogram bucket count: five latency ranges + failed. */
internal const val BULK_TEST_BUCKET_COUNT = 6

/** Index of the "failed" bucket in [bulkTestBucketCounts]: tested, no latency came back. */
internal const val BULK_TEST_FAILED_BUCKET = 5

/**
 * Pure aggregation of the bulk-test results (Throne pattern, aggregated
 * research §2.7): how many tested nodes fall in each latency bucket.
 * Buckets are `<200 / 200–500 / 500–1000 / 1000–1500 / >1500 / failed`,
 * counted ONLY from real measurements — never simulated latencies, never
 * a fabricated distribution. Untested nodes (`latencyTestedAtMs == 0`)
 * are skipped entirely: they have no latency and must never render as a
 * 0 ms bar. "Failed" is a tested node with no latency back
 * (`latencyTestedAtMs > 0 && latencyMs <= 0`), the same definition the
 * nodes summary header uses for its unavailable count.
 */
internal fun bulkTestBucketCounts(nodes: List<ServerNode>): IntArray {
    val counts = IntArray(BULK_TEST_BUCKET_COUNT)
    for (node in nodes) {
        if (node.latencyTestedAtMs <= 0L) continue
        when {
            node.latencyMs <= 0 -> counts[BULK_TEST_FAILED_BUCKET]++
            node.latencyMs < 200 -> counts[0]++
            node.latencyMs < 500 -> counts[1]++
            node.latencyMs < 1000 -> counts[2]++
            node.latencyMs < 1500 -> counts[3]++
            else -> counts[4]++
        }
    }
    return counts
}

/** Fastest node with a real measured latency; null when nothing usable was tested. */
internal fun bulkTestFastest(nodes: List<ServerNode>): ServerNode? =
    nodes.filter { it.latencyMs > 0 }
        .minWithOrNull(compareBy({ it.latencyMs }, { it.name }))

/**
 * Rows for the panel list. "latency" puts untested/failed nodes last
 * (same order as the nodes page); "name" is alphabetical. [hideUnavailable]
 * is a view-only filter — it hides failed/untested rows in this panel, it
 * never deletes nodes or clears results.
 */
internal fun bulkTestSortedRows(
    nodes: List<ServerNode>,
    sortKey: String,
    hideUnavailable: Boolean,
): List<ServerNode> {
    val list = if (hideUnavailable) nodes.filter { it.latencyMs > 0 } else nodes
    return when (sortKey) {
        "name" -> list.sortedBy { it.name.lowercase() }
        else -> list.sortedWith(compareBy({ it.latencyMs <= 0 }, { it.latencyMs }, { it.name.lowercase() }))
    }
}

/** Bar colour per bucket: green fast → red slow; failed is grey (it has no latency value). */
private fun bulkBucketColor(index: Int): Color {
    return when (index) {
        0 -> Success
        1 -> Primary
        2 -> Warning
        3 -> Error.copy(alpha = 0.6f)
        4 -> Error
        else -> TextSecondary
    }
}

/**
 * Bulk-test results panel (Throne pattern, aggregated research §2.7):
 * latency histogram + counts + fastest server + sort / hide-unavailable /
 * one-tap "连最快", built on the existing speed-test dialog's results.
 *
 * Everything derives from [nodes] — the same live node list the nodes
 * summary header counts — so the histogram, counts and fastest row update
 * live as results arrive during a running test. No state is copied: while
 * the test runs the panel recomposes on every latency result, exactly like
 * the summary card. Untested nodes show as "待测速", never as 0 ms.
 *
 * Entry points (both in ServersScreen): the panel opens automatically when
 * a bulk test started from the speed-test dialog finishes, and by hand from
 * the summary header's "查看测速结果" whenever any result exists.
 *
 * "连最快" is the dialog frame's save button: it selects the fastest
 * tested node and starts the connection through the existing
 * select+connect path ([onConnectFastest], wired to
 * `connectOrSwitchServer` in MallocGfwApp) — this panel never starts a VPN
 * itself. The button is disabled until at least one node has a measured
 * latency. Tapping a row only selects that node ([onSelectServer], the same
 * as tapping it in the list); it does not connect.
 *
 * No semantics block is added here on purpose: every row's meaning is
 * carried by its visible text (name + latency / "不可用" / "待测速"), and
 * the current codebase has just burned three rounds on semantics-block
 * import errors (see AGENTS.md compile-error lesson) — a plain clickable
 * row with visible text needs no extra semantics to be announced.
 */
@Composable
internal fun BulkTestResultsPanel(
    nodes: List<ServerNode>,
    testingCount: Int,
    selectedServerId: String,
    onSelectServer: (String) -> Unit,
    onConnectFastest: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    // Same definitions as the nodes summary header: tested = a latency
    // attempt was stamped, available = a latency came back.
    val testedCount = nodes.count { it.latencyTestedAtMs > 0L }
    val availableCount = nodes.count { it.latencyMs > 0 }
    val unavailableCount = testedCount - availableCount
    val untestedCount = nodes.size - testedCount
    val fastest = bulkTestFastest(nodes)
    val bucketCounts = bulkTestBucketCounts(nodes)
    val maxBucket = bucketCounts.maxOrNull() ?: 0
    val bucketLabels = listOf(
        "<200 ms",
        "200–500 ms",
        "500–1000 ms",
        "1000–1500 ms",
        ">1500 ms",
        uiText("失败", "Failed", "Не удалось"),
    )
    var sortKey by rememberSaveable { mutableStateOf("latency") }
    var hideUnavailable by rememberSaveable { mutableStateOf(false) }
    val rows = bulkTestSortedRows(nodes, sortKey, hideUnavailable)
    val shownRows = rows.take(BULK_RESULTS_MAX_ROWS)
    ChoiceDialogFrame(
        icon = Icons.Rounded.Speed,
        title = uiText("测速结果", "Test results", "Результаты проверки"),
        subtitle = if (testingCount > 0) {
            uiText("测速中 $testingCount 个…结果随时更新。", "Testing $testingCount… results update live.", "Проверка: $testingCount… результаты обновляются.")
        } else {
            uiText("已测 $testedCount / 共 ${nodes.size}", "Tested $testedCount / ${nodes.size}", "Проверено: $testedCount из ${nodes.size}")
        },
        note = null,
        canSave = fastest != null,
        saveText = uiText("连最快", "Connect fastest", "Подключиться к быстрому"),
        onDismiss = onDismiss,
        onSave = { fastest?.let { onConnectFastest(it.id) } },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.Large)) {
            Text(
                text = buildString {
                    append(uiText("可用 $availableCount", "Available $availableCount", "Доступно: $availableCount"))
                    append(" · ")
                    append(uiText("不可用 $unavailableCount", "Unavailable $unavailableCount", "Недоступно: $unavailableCount"))
                    append(" · ")
                    append(uiText("未测 $untestedCount", "Untested $untestedCount", "Не проверено: $untestedCount"))
                    fastest?.let { append(" · ${uiText("最快", "Fastest", "Мин. задержка")} ${it.latencyMs} ms") }
                },
                color = TextSecondary,
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
                style = bulkTabularNums,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (testingCount > 0) {
                Text(
                    text = uiText("测速中 $testingCount 个…", "Testing $testingCount…", "Проверка: $testingCount…"),
                    color = Primary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                    fontWeight = FontWeight.SemiBold,
                    style = bulkTabularNums,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // Histogram: one row per bucket, bar length relative to the
            // fullest bucket so the shape stays comparable as results
            // arrive. Empty buckets still show their track, so the shape
            // never jumps around while testing.
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.Medium)) {
                Text(
                    text = uiText("延迟分布", "Latency distribution", "Распределение задержки"),
                    color = TextPrimary,
                    fontSize = TypeScale.Body,
                    lineHeight = TypeScale.BodyLine,
                    fontWeight = FontWeight.SemiBold,
                )
                bucketCounts.forEachIndexed { index, count ->
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.TightGap)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = bucketLabels[index],
                                color = TextSecondary,
                                fontSize = TypeScale.Meta,
                                lineHeight = TypeScale.MetaLine,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "$count",
                                color = TextPrimary,
                                fontSize = TypeScale.Meta,
                                lineHeight = TypeScale.MetaLine,
                                fontWeight = FontWeight.SemiBold,
                                style = bulkTabularNums,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(Radius.MediumShape)
                                .background(SurfaceLow),
                        ) {
                            if (count > 0 && maxBucket > 0) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(count.toFloat() / maxBucket)
                                        .height(8.dp)
                                        .background(bulkBucketColor(index)),
                                )
                            }
                        }
                    }
                }
            }
            // Fastest server, highlighted: name + measured latency (+
            // download rate when one was measured). No fastest yet means
            // nothing usable was tested — said out loud, not a blank card.
            if (fastest != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(Radius.MediumShape)
                        .background(SurfaceLow)
                        .padding(Spacing.Large),
                    verticalArrangement = Arrangement.spacedBy(Spacing.TightGap),
                ) {
                    Text(
                        text = uiText("最快", "Fastest", "Самый быстрый"),
                        color = Primary,
                        fontSize = TypeScale.Meta,
                        lineHeight = TypeScale.MetaLine,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = fastest.name,
                        color = TextPrimary,
                        fontSize = TypeScale.CardTitle,
                        lineHeight = TypeScale.CardTitleLine,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LatencyText(
                            latencyMs = fastest.latencyMs,
                            fontSize = TypeScale.Body,
                            lineHeight = TypeScale.BodyLine,
                        )
                        if (fastest.downloadBps > 0) {
                            Text(
                                text = uiText(
                                    "下载 ${formatRate(fastest.downloadBps)}",
                                    "Download ${formatRate(fastest.downloadBps)}",
                                    "Загрузка ${formatRate(fastest.downloadBps)}",
                                ),
                                color = TextSecondary,
                                fontSize = TypeScale.Meta,
                                lineHeight = TypeScale.MetaLine,
                                style = bulkTabularNums,
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = uiText(
                        "还没有可用的测速结果：全部节点不是未测就是测不通。",
                        "No usable results yet: every node is untested or unreachable.",
                        "Пока нет доступных результатов: все узлы не проверены или недоступны.",
                    ),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                )
            }
            SegmentedControl(
                options = listOf(
                    "latency" to uiText("按延迟", "By latency", "По задержке"),
                    "name" to uiText("按名称", "By name", "По имени"),
                ),
                selected = sortKey,
                onSelect = { sortKey = it },
            )
            ChoiceChip(
                text = uiText("隐藏不可用", "Hide unavailable", "Скрыть недоступные"),
                selected = hideUnavailable,
                onClick = { hideUnavailable = !hideUnavailable },
            )
            if (shownRows.isEmpty()) {
                Text(
                    text = uiText("没有符合条件的节点。", "No nodes match.", "Подходящих узлов нет."),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.XSmall)) {
                    shownRows.forEach { node ->
                        val isFastest = fastest?.id == node.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = TouchTarget.Min)
                                .clip(Radius.MediumShape)
                                .then(if (isFastest) Modifier.background(Primary.copy(alpha = 0.10f)) else Modifier)
                                .clickable(onClick = { onSelectServer(node.id) })
                                .padding(horizontal = Spacing.Medium, vertical = Spacing.Small),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
                        ) {
                            Text(
                                text = node.name,
                                color = if (isFastest) Primary else TextPrimary,
                                fontSize = TypeScale.Body,
                                lineHeight = TypeScale.BodyLine,
                                fontWeight = if (isFastest) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (node.id == selectedServerId) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Primary,
                                    modifier = Modifier.size(IconSize.Small),
                                )
                            }
                            if (node.latencyMs > 0) {
                                LatencyText(latencyMs = node.latencyMs)
                            } else if (node.latencyTestedAtMs > 0L) {
                                Text(
                                    text = uiText("不可用", "Unavailable", "Недоступен"),
                                    color = Error,
                                    fontSize = TypeScale.Meta,
                                    lineHeight = TypeScale.MetaLine,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            } else {
                                Text(
                                    text = uiText("待测速", "Untested", "Не проверен"),
                                    color = TextSecondary,
                                    fontSize = TypeScale.Meta,
                                    lineHeight = TypeScale.MetaLine,
                                )
                            }
                        }
                    }
                }
                if (rows.size > shownRows.size) {
                    Text(
                        text = uiText(
                            "仅显示前 $BULK_RESULTS_MAX_ROWS 个，共 ${rows.size} 个。",
                            "Showing the first $BULK_RESULTS_MAX_ROWS of ${rows.size}.",
                            "Показаны первые $BULK_RESULTS_MAX_ROWS из ${rows.size}.",
                        ),
                        color = TextSecondary,
                        fontSize = TypeScale.Meta,
                        lineHeight = TypeScale.MetaLine,
                    )
                }
            }
        }
    }
}
