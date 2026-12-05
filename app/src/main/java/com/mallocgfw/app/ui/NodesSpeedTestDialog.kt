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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.model.measurementAgeMs
import com.mallocgfw.app.model.SpeedTestSizeOptionsMb
import com.mallocgfw.app.xray.NodeSpeedTester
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
 * E8: the estimate is pure logic — partition, caps, budget — extracted so
 * it has unit tests. The dialog itself is a thin view over this result.
 * (The old Paparazzi snapshot of the dialog was a blank 461×1000 frame:
 * the content lives in a real Dialog window, which Paparazzi never
 * captures — the test file's claim that dialogs render as real windows
 * was contradicted by the golden's own bytes — so the snapshot test is
 * gone and this is what pins the behaviour.)
 */
internal data class DownloadEstimate(
    val toTest: List<ServerNode>,
    val unsupportedCount: Int,
    val skippedCount: Int,
    val downloadBytes: Long,
    val estimateSeconds: Long,
    val overBudget: Boolean,
) {
    /** Start stays disabled when nothing will actually run. */
    val canStart: Boolean get() = toTest.isNotEmpty()
}

/**
 * The run set is the SUPPORTED subset of [chosen], not the chosen list
 * itself — testGroupDownload filters out unsupported nodes (TUIC/AnyTLS/…)
 * after this same partition (E3), so counting them here inflated the
 * count, the data and the time. Unsupported nodes are dropped from the
 * run set itself; [DownloadEstimate.unsupportedCount] lists them
 * separately, so the estimate only ever describes what will really run.
 * S8: nodes whose download was tested in the last 15 minutes are skipped
 * unless [forceRetest] is on — the engine partitions the same way.
 */
internal fun computeDownloadEstimate(
    chosen: List<ServerNode>,
    sizeMb: Int,
    forceRetest: Boolean,
    nowMs: Long,
    supports: (ServerNode) -> Boolean,
): DownloadEstimate {
    val supported = chosen.filter(supports)
    val toTest = if (forceRetest) {
        supported
    } else {
        // Future-dated stamps count as not recently tested (B-F4), same
        // as the real run's partition in MallocGfwApp.
        supported.filter { measurementAgeMs(it.downloadTestedAtMs, nowMs)?.let { age -> age >= LATENCY_RECENT_SKIP_MS } ?: true }
    }
    val sizeBytes = sizeMb.toLong() * 1024L * 1024L
    // Upper bound: failed nodes download less than the full size.
    val downloadBytes = toTest.size.toLong() * sizeBytes
    // Serial wall-clock math, one term per node that will actually run:
    // size ÷ that node's last measured download speed, capped at the
    // real per-node ceiling (NodeSpeedTester.MAX_SECONDS_PER_NODE: the 8 s
    // header wait + the 10 s download window — T2-4, was 10 s, which is
    // only the download half); never-measured nodes count the full
    // ceiling, and no node counts 0 s (a download never takes 0 s — the
    // 1 s floor is the handshake/setup).
    val estimateSeconds = toTest.sumOf { node ->
        if (node.downloadBps > 0) {
            minOf(sizeBytes / node.downloadBps, NodeSpeedTester.MAX_SECONDS_PER_NODE).coerceAtLeast(1L)
        } else {
            NodeSpeedTester.MAX_SECONDS_PER_NODE
        }
    }
    return DownloadEstimate(
        toTest = toTest,
        unsupportedCount = chosen.size - supported.size,
        skippedCount = supported.size - toTest.size,
        downloadBytes = downloadBytes,
        estimateSeconds = estimateSeconds,
        // Research §4.5: the estimate turns warning orange at ≥ 500 MB.
        overBudget = downloadBytes >= 500L * 1024L * 1024L,
    )
}

/**
 * Which nodes a download run covers under [scope] (user decision
 * 2026-12-05: the standing default is the fastest 10 at 5 MB — a first
 * full-group run must not silently become what every later tap does).
 *
 * TopN ranks by fresh latency (`latencyMs > 0 && stable`, tested within
 * [freshMs]), fastest first — the same ranking the dialog used. With
 * no fresh latency results yet, TopN falls back to the first N nodes
 * in group order, so a first tap tests the first N instead of nothing.
 * Pure logic, unit-tested next to [computeDownloadEstimate].
 */
internal fun selectSpeedTestScope(
    nodes: List<ServerNode>,
    scope: com.mallocgfw.app.model.SpeedTestScope,
    freshMs: Long,
    nowMs: Long,
): List<ServerNode> {
    val count = scope.count ?: return nodes
    val byLatency = nodes
        .filter { it.latencyMs > 0 && it.stable && measurementAgeMs(it.latencyTestedAtMs, nowMs)?.let { age -> age <= freshMs } == true }
        .sortedBy { it.latencyMs }
    return if (byLatency.isNotEmpty()) byLatency.take(count) else nodes.take(count)
}

/**
 * Speed-test dialog (peer research §5 pattern 2, Hiddify
 * `lib/features/proxy/widget/upload_test_dialog.dart` — the only one of
 * the three researched apps that shows the traffic cost before testing):
 * two segmented groups — data per proxy, which proxies — plus a live
 * cost-estimate card and Cancel / Start via [ChoiceDialogFrame].
 *
 * Download-only since 2026-12-04 (user feedback): latency has its own
 * entry — the top-bar bolt tests the current group in one tap — so the
 * dialog no longer offers a test-type choice. Mapped onto the real
 * engine: download is NodeSpeedTester (up to [sizeMb] per node, 10 s
 * max — [com.mallocgfw.app.xray.NodeSpeedTester.DURATION_MS]).
 *
 * Two documented deviations from Hiddify:
 * - No upload option: the engine has no upload test, so "上传" is not
 *   offered.
 * - Sizes are the full [SpeedTestSizeOptionsMb] (1/5/10/25/50): 5 MB
 *   is the default since 2026-12-04 (user decision, replacing the 1 MB
 *   Hiddify-parity default: 1 MB measures mostly connection noise on
 *   fast nodes — a fast node finishes in ~0.3 s — while 5 MB separates
 *   fast from slow). 100 MB was offered until 2026-12-05 and removed
 *   the same day (user decision: too much traffic); a stored 100 falls
 *   back to the 5 MB default at load, so the option set stays closed
 *   under the stored values that can actually occur.
 * - Downloads are strictly serial, one node after another: the probe
 *   core holds one lock per download (see [com.mallocgfw.app.xray.NodeSpeedTester]),
 *   so the estimate below is serial wall-clock math, not a placeholder.
 *
 * Scope ranks by the latest latency results (only fresh `latencyMs > 0 &&
 * stable` nodes count, so "最快 N 个" never picks an untested or stale node).
 * The estimate is computed ONLY from the nodes that will actually run:
 * nodes whose download was tested in the last 15 minutes are skipped
 * unless "重测已测节点" is on (S8 — the engine partitions the same way
 * in testGroupDownload, so the dialog count and the real run agree).
 * Traffic is the upper bound (to-test count × [sizeMb]; failed nodes
 * download less); time sums one term per node to test — size ÷ that
 * node's last measured downloadBps, capped at 10 s per node, 10 s for
 * never-measured nodes (at least 1 s each: a download never takes 0 s).
 * When the download total reaches 500 MB the estimate turns [Warning]
 * orange (research requirement). When nothing will run, the estimate
 * says so and Start is disabled instead of showing a fake cost.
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
    /**
     * B4: how fresh a latency result must be to count for "fastest N"
     * (the scope tiers). The shared auto-select window from the call
     * site; default (no window) keeps the screenshot tests compiling
     * unchanged.
     */
    freshMs: Long = Long.MAX_VALUE,
    onSizeChange: (Int) -> Unit,
    onClearResults: (() -> Unit)?,
    /** Download run: group id (progress-display key), the ids that will
     * actually run, and the S8 forceRetest flag ("重测已测节点"). */
    onTestDownload: (groupId: String, nodeIds: List<String>, forceRetest: Boolean) -> Unit,
    onDismiss: () -> Unit,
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
     * is hidden, the primary button is "完成" (saves the defaults and
     * closes) and the secondary is "关闭".
     *
     * 2026-12-05 (user decision): the whole adjustment page moved into
     * Settings — size, scope and the retest switch are all persisted
     * run defaults now, edited here; the Nodes top-bar button runs a
     * test directly with them and no longer opens this dialog. Only
     * the cost estimate (a per-run readout) stays hidden in this mode.
     * Default false keeps every normal call compiling unchanged.
     */
    settingsMode: Boolean = false,
    /** The persisted run defaults, shown as the initial selection. */
    initialScope: com.mallocgfw.app.model.SpeedTestScope = com.mallocgfw.app.model.SpeedTestScope.Top10,
    initialForceRetest: Boolean = false,
    /** Settings mode save: persist the scope + retest defaults. */
    onRunDefaultsChange: (com.mallocgfw.app.model.SpeedTestScope, Boolean) -> Unit = { _, _ -> },
) {
    // B4: "fastest N" only counts fresh results — a 3-day-old 100 ms is
    // not the fastest node, it is an old measurement. Same window as the
    // sort (A3/A4), passed in by the caller.
    val byLatency = remember(nodes, freshMs) {
        val nowMs = System.currentTimeMillis()
        nodes.filter { it.latencyMs > 0 && it.stable && measurementAgeMs(it.latencyTestedAtMs, nowMs)?.let { age -> age <= freshMs } == true }.sortedBy { it.latencyMs }
    }
    // Download-only since 2026-12-04 (user feedback): latency has its own
    // entry — the top-bar bolt tests the current group in one tap — so
    // there is no test-type choice left in this dialog.
    var chosenSizeMb by rememberSaveable(sizeMb) { mutableStateOf(sizeMb) }
    // Default scope is the persisted run default (2026-12-05: fastest
    // 10 out of the box), not a guess from what happens to be available
    // — the old dynamic default (top20 when 20+ nodes had latency, else
    // "all") meant a first full-group run made "全部" the standing
    // default, so every later tap re-tested the whole group.
    var scope by rememberSaveable(initialScope) {
        mutableStateOf(
            when (initialScope) {
                com.mallocgfw.app.model.SpeedTestScope.Top5 -> "top5"
                com.mallocgfw.app.model.SpeedTestScope.Top10 -> "top10"
                com.mallocgfw.app.model.SpeedTestScope.Top20 -> "top20"
                com.mallocgfw.app.model.SpeedTestScope.All -> "all"
            },
        )
    }
    // "已清除" check state (Hiddify behavior): the dialog stays open so
    // the user can still start a fresh test right after clearing.
    var resultsCleared by rememberSaveable { mutableStateOf(false) }
    // T2-6: confirm before clearing — the clear is global (all groups)
    // and irreversible, so it must not fire on a single tap.
    var showClearConfirm by rememberSaveable { mutableStateOf(false) }
    // The full option set (1/5/10/25/50 — 100 MB removed 2026-12-05);
    // a stored value is always in it because load/save clamp out-of-set
    // values to the 5 MB default, so a segment is always selected.
    val sizeOptions = remember { SpeedTestSizeOptionsMb }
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
    // S8: off by default — nodes whose download was tested in the last
    // 15 minutes are skipped (the engine partitions the same way in
    // testGroupDownload, so this count is what will really be skipped).
    // "实际要测" is the chosen list minus those — the estimate below is
    // computed from it only, never from the chosen count.
    //
    // E3: the run set is the SUPPORTED subset of the chosen list, not the
    // chosen list itself — testGroupDownload filters out unsupported
    // nodes (TUIC/AnyTLS/…) after this same partition, so counting them
    // here inflated the count, the data and the time (an all-unsupported
    // group read "最多 100MB · 约3分钟" for a 0-node run). Unsupported
    // nodes are dropped from the run set itself, and listed separately
    // below, so the estimate only ever describes what will really run.
    var forceRetest by rememberSaveable(initialForceRetest) { mutableStateOf(initialForceRetest) }
    val context = LocalContext.current
    // E8: the estimate is the pure [computeDownloadEstimate]; the dialog
    // only renders it (and the run set it hands to the engine is the same
    // toTest, so the headline can never describe nodes that won't run).
    val estimate = remember(chosen, chosenSizeMb, forceRetest, context) {
        computeDownloadEstimate(chosen, chosenSizeMb, forceRetest, System.currentTimeMillis()) {
            NodeSpeedTester.supports(context, it)
        }
    }
    val toTest = estimate.toTest
    val unsupportedCount = estimate.unsupportedCount
    val skippedCount = estimate.skippedCount
    val downloadBytes = estimate.downloadBytes
    val estimateSeconds = estimate.estimateSeconds
    val estimateOverBudget = estimate.overBudget
    val estimateTimeText = if (estimateSeconds < 60) {
        uiText("约 $estimateSeconds 秒", "about $estimateSeconds s", "~$estimateSeconds с")
    } else {
        val minutes = (estimateSeconds + 59) / 60
        uiText("约 $minutes 分钟", "about $minutes min", "~$minutes мин")
    }
    ChoiceDialogFrame(
        icon = Icons.Rounded.Speed,
        title = uiText("测速", "Test nodes", "Проверить узлы"),
        subtitle = if (settingsMode) {
            uiText("改好默认值，下次测速就按这个来。", "Set the defaults; the next test uses them.", "Настройте значения по умолчанию для следующих проверок.")
        } else {
            uiText("先看清要花多少流量，再开始。", "See the data cost before you start.", "Сначала посмотрите, сколько трафика уйдёт.")
        },
        note = null,
        // Nothing will actually run (everything recently download-tested
        // and no retest): Start stays disabled instead of showing a
        // fake cost — see the estimate card below.
        canSave = if (settingsMode) true else estimate.canStart,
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
                // The whole page is defaults now (2026-12-05): size,
                // scope and the retest switch all persist; no test runs.
                // The raw `scope` state is what persists — effectiveScope
                // is a run-time fallback and must not rewrite the stored
                // default just because this group's latency data is thin.
                if (chosenSizeMb != sizeMb) onSizeChange(chosenSizeMb)
                onRunDefaultsChange(
                    when (scope) {
                        "top5" -> com.mallocgfw.app.model.SpeedTestScope.Top5
                        "top20" -> com.mallocgfw.app.model.SpeedTestScope.Top20
                        "all" -> com.mallocgfw.app.model.SpeedTestScope.All
                        else -> com.mallocgfw.app.model.SpeedTestScope.Top10
                    },
                    forceRetest,
                )
                onDismiss()
            } else if (toTest.isNotEmpty()) {
                if (chosenSizeMb != sizeMb) onSizeChange(chosenSizeMb)
                // The engine's download entry is per-group; the flat list
                // has no group, so the first node to test's group is the
                // progress-display key (the test itself runs on the ids).
                // Only the nodes that will actually run are passed —
                // the recently-tested ones stay out, exactly as estimated.
                val groupId = toTest.firstOrNull()?.groupId.orEmpty()
                onTestDownload(groupId, toTest.map { it.id }, forceRetest)
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.Large)) {
            // G1 settings mode: scope is a per-run choice, not a persisted
            // default — only the size section shows.
            Text(
                text = uiText("每代理数据量", "Data per proxy", "Трафик на прокси"),
                color = TextPrimary,
                fontSize = TypeScale.Body,
                lineHeight = TypeScale.BodyLine,
                fontWeight = FontWeight.SemiBold,
            )
            // F-TRUNC: 6 options at Body (15sp) cut "100 MB" to "100 …"
            // on a 360dp phone (~43dp per segment, ~44dp label) — Meta
            // (13sp) fits. T2-5: the scope control below (4 options) has
            // the same problem — "最快 20 个" (~68dp) overflows its ~65dp
            // segment at Body — so it moves to Meta too.
            SegmentedControl(
                options = sizeOptions.map { it to uiText("$it MB") },
                selected = chosenSizeMb,
                onSelect = { chosenSizeMb = it },
                fontSize = TypeScale.Meta,
            )
            if (settingsMode) {
                Text(
                    text = uiText(
                        "这里改的都是默认值：节点页点下载测速就按这个来，不再弹窗。",
                        "These are the defaults: the Nodes download button tests with them directly, no dialog.",
                        "Это значения по умолчанию: кнопка проверки загрузки на странице узлов работает сразу, без диалога.",
                    ),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                )
            }
            // Scope + retest show in both modes (2026-12-05: they are
            // persisted defaults edited in Settings); the estimate card
            // below is the only per-run readout, so it alone stays
            // normal-mode only.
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
                // Settings mode edits a stored default, so no tier is
                // ever disabled there and the raw selection is shown.
                selected = if (settingsMode) scope else effectiveScope,
                onSelect = { scope = it },
                // T2-5: Meta (13sp) like the size group above — "最快 20 个"
                // (~68dp) overflows its ~65dp segment at Body (15sp).
                fontSize = TypeScale.Meta,
                disabledOptions = if (settingsMode) {
                    emptySet()
                } else {
                    buildSet {
                        if (byLatency.size < 5) add("top5")
                        if (byLatency.size < 10) add("top10")
                        if (byLatency.size < 20) add("top20")
                    }
                },
            )
            if (settingsMode) {
                Text(
                    text = uiText(
                        "“最快 N 个”按延迟排名取；还没有延迟结果时，按列表顺序取前 N 个。",
                        "“Fastest N” ranks by latency; with no latency results yet it takes the first N in list order.",
                        "«Самые быстрые N» — по задержке; пока результатов задержки нет — первые N по списку.",
                    ),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                )
            }
            if (!settingsMode && byLatency.size < 20) {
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
            // S8: "重测已测节点" — off by default, the engine skips nodes
            // whose download was tested in the last 15 minutes (same
            // window as the latency path). The shared SettingToggleRow
            // keeps the switch semantics (role + state) in one place.
            // Scope ("全部" / fastest-N) is which nodes; this switch is
            // whether recently-tested ones run again — different axes,
            // so both stay (user question 2026-12-04).
            SettingToggleRow(
                title = uiText("重测已测节点", "Retest tested nodes", "Перепроверить проверенные"),
                subtitle = uiText("包括 15 分钟内已测过的节点，全部重测", "Include nodes tested in the last 15 minutes — retest them all", "Включая узлы, проверенные за последние 15 минут, — проверить все заново"),
                checked = forceRetest,
                onToggle = { forceRetest = !forceRetest },
            )
            if (!settingsMode && !forceRetest && skippedCount > 0) {
                Text(
                    text = uiText(
                        "其中 $skippedCount 个 15 分钟内已测过，将跳过",
                        "$skippedCount of these were tested in the last 15 minutes and will be skipped",
                        "Из них $skippedCount уже проверялись за последние 15 минут и будут пропущены",
                    ),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                )
            }
            // E3: unsupported nodes are listed separately — they never
            // reach the engine, so they must not hide inside the
            // "recently tested" skip count above.
            if (!settingsMode && unsupportedCount > 0) {
                Text(
                    text = uiText(
                        "其中 $unsupportedCount 个不支持下载测速，将跳过",
                        "$unsupportedCount of these don't support download testing and will be skipped",
                        "Из них $unsupportedCount не поддерживают проверку загрузки и будут пропущены",
                    ),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                )
            }
            // Live estimate card: updates as the choices change.
            // Settings mode hides it — it describes a run, not a default.
            if (!settingsMode) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(Radius.MediumShape)
                    .background(SurfaceLow)
                    .padding(Spacing.Large),
                verticalArrangement = Arrangement.spacedBy(Spacing.TightGap),
            ) {
                Text(
                    text = if (chosen.isEmpty()) {
                        // E5: an empty group is not "all skipped" — there
                        // was never anything to test.
                        uiText("该分组暂无节点", "This group has no nodes", "В этой группе нет узлов")
                    } else if (toTest.isEmpty()) {
                        uiText("将全部跳过，无需测试", "All will be skipped — nothing to test", "Всё будет пропущено — проверять нечего")
                    } else {
                        uiText("最多 ${formatByteCount(downloadBytes)} · $estimateTimeText", "Up to ${formatByteCount(downloadBytes)} · $estimateTimeText", "До ${formatByteCount(downloadBytes)} · $estimateTimeText")
                    },
                    color = if (estimateOverBudget) Warning else TextPrimary,
                    fontSize = TypeScale.CardTitle,
                    lineHeight = TypeScale.CardTitleLine,
                    fontWeight = FontWeight.Bold,
                    style = tabularNums,
                )
                Text(
                    text = if (chosen.isEmpty()) {
                        // E5: "这 0 个代理 15 分钟内都已测过" is nonsense —
                        // the group simply has no nodes.
                        uiText(
                            "该分组暂无节点，所以没有可测的代理。",
                            "This group has no nodes, so there is nothing to test.",
                            "В этой группе нет узлов, поэтому проверять нечего.",
                        )
                    } else if (toTest.isEmpty()) {
                        // E3: an all-unsupported group is not "all tested
                        // in the last 15 minutes" — it is nothing to test.
                        if (chosen.isNotEmpty() && unsupportedCount == chosen.size) {
                            uiText(
                                "这 ${chosen.size} 个代理都不支持下载测速，无需测试。",
                                "None of these ${chosen.size} proxies support download testing — nothing to test.",
                                "Ни один из этих ${chosen.size} прокси не поддерживает проверку загрузки — проверять нечего.",
                            )
                        } else {
                            uiText(
                                "这 ${chosen.size} 个代理 15 分钟内都已测过下载，打开“重测已测节点”可全部重测。",
                                "All ${chosen.size} proxies had their download tested in the last 15 minutes; turn on “Retest tested nodes” to test them all.",
                                "Все ${chosen.size} прокси уже проверялись на загрузку за последние 15 минут; включите «Перепроверить проверенные», чтобы проверить все заново.",
                            )
                        }
                    } else {
                        uiText(
                            "${toTest.size} 个代理，下载一个接一个，各最多 $chosenSizeMb MB、单节点最多 ${NodeSpeedTester.MAX_SECONDS_PER_NODE} 秒；时间按各节点上次测到的速度估算，没测过速度的按 ${NodeSpeedTester.MAX_SECONDS_PER_NODE} 秒算。不支持的节点会跳过。",
                            "${toTest.size} proxies, downloads run one after another, each at most $chosenSizeMb MB and at most ${NodeSpeedTester.MAX_SECONDS_PER_NODE} s per node; time is estimated from each node's last measured speed (${NodeSpeedTester.MAX_SECONDS_PER_NODE} s for unmeasured ones). Unsupported nodes are skipped.",
                            "${toTest.size} прокси, загрузки одна за другой, до $chosenSizeMb МБ и не более ${NodeSpeedTester.MAX_SECONDS_PER_NODE} с на узел; время оценено по последней измеренной скорости каждого узла (${NodeSpeedTester.MAX_SECONDS_PER_NODE} с для непроверенных). Неподдерживаемые пропускаются.",
                        )
                    },
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                    style = tabularNums,
                )
            }
            } // if (!settingsMode): estimate card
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
                            .clickable(onClick = { showClearConfirm = true })
                            .padding(vertical = Spacing.Medium),
                    )
                }
            }
        }
    }
    // T2-6: the clear is global and irreversible — confirm first, and
    // state the full scope in the dialog (all groups, latency + download
    // speed + auto-select's learned history), so a tap on the red row in
    // one group's dialog can never silently wipe everything.
    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(uiText("清除全部测速结果？", "Clear all test results?", "Очистить все результаты проверки?")) },
            text = {
                Text(
                    uiText(
                        "将清除全部分组的全部测速结果：延迟、下载速度，以及自动选择的学习记录。此操作不可撤销。",
                        "This clears every group's test results: latency, download speed, and auto-select's learned history. This can't be undone.",
                        "Будут удалены результаты всех групп: задержка, скорость загрузки и история обучения автовыбора. Отменить нельзя.",
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        // Non-null here: the confirm dialog is only opened
                        // from the clear row, which only exists when
                        // onClearResults != null — but the parameter is
                        // nullable, so invoke safely.
                        onClearResults?.invoke()
                        resultsCleared = true
                    },
                ) {
                    Text(uiText("清除", "Clear", "Очистить"), color = Error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(uiText("取消", "Cancel", "Отмена"))
                }
            },
        )
    }
}
