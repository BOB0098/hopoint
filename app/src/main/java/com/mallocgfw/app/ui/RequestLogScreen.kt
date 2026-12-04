package com.mallocgfw.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mallocgfw.app.model.ConnectionStatus
import com.mallocgfw.app.ui.theme.Error
import com.mallocgfw.app.ui.theme.Primary
import com.mallocgfw.app.ui.theme.Success
import com.mallocgfw.app.ui.theme.TextPrimary
import com.mallocgfw.app.ui.theme.TextSecondary
import com.mallocgfw.app.xray.AppLogManager
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Rows kept on screen; the file itself is capped at 256 KB by [AppLogManager]. */
internal const val MAX_REQUEST_LOG_ROWS = 200

private const val REQUEST_LOG_POLL_MS = 1_500L

/**
 * One accepted/rejected connection from the Xray access log. The log
 * carries no rule name, no node name and no per-app process — those
 * fields are left out rather than invented (FlClash's Requests rows
 * show rule + chain + speeds because the Clash core reports live
 * connections; Xray only writes this file).
 */
internal data class RequestLogEntry(
    val time: String,
    val destination: String,
    val network: String,
    val outbound: String,
    val accepted: Boolean,
)

// Xray access-log line, e.g.
//   2026/08/14 10:15:30 from 127.0.0.1:53124 accepted tcp:example.com:443 [socks -> proxy]
// Variants: the source may carry a `tcp:`/`udp:` prefix, the bracket may
// hold a single tag (`[proxy]`), and an email may trail the bracket.
private val ACCESS_LINE = Regex(
    """^(\d{4}/\d{2}/\d{2} \d{2}:\d{2}:\d{2}) from (?:tcp:|udp:)?(\S+) (accepted|rejected) (tcp|udp):(\S+) \[(?:([^\]\[]*?) -> )?([^\]\[]+)\]""",
)

/** Parses one access-log line; null for anything malformed — never throws. */
internal fun parseXrayAccessLine(line: String): RequestLogEntry? {
    val match = ACCESS_LINE.find(line) ?: return null
    val destination = match.groupValues[5]
    val outbound = match.groupValues[7].trim()
    if (destination.isBlank() || outbound.isBlank()) return null
    return RequestLogEntry(
        time = match.groupValues[1],
        destination = destination,
        network = match.groupValues[4],
        outbound = outbound,
        accepted = match.groupValues[3] == "accepted",
    )
}

/** The last [maxEntries] parsed rows of [file], file order (oldest first). */
internal fun readRequestLogTail(
    file: File,
    maxEntries: Int = MAX_REQUEST_LOG_ROWS,
): List<RequestLogEntry> {
    if (!file.exists() || file.length() == 0L) return emptyList()
    val text = runCatching { file.readText() }.getOrNull() ?: return emptyList()
    return text.lines().mapNotNull(::parseXrayAccessLine).takeLast(maxEntries)
}

/**
 * Request log (a1): a live tail of the Xray access log, newest first.
 * Reached from Settings → 日志 → 请求日志 (moved up from 高级 → 诊断,
 * b5). Polls the file every ~1.5 s while recording is on; while off it
 * reads once per visit (manual refresh still re-reads) and does not
 * poll. Rows are real log lines only.
 *
 * The recording switch is the screen's enabler, not decoration: the
 * access log is only written while the Xray log level is Info
 * ([AppLogManager.recordsAccessLog]), and the level is baked at Warning
 * otherwise — without the switch this screen could never show a row.
 * Toggling it reconnects once when connected, since the access-log path
 * is baked into the Xray config at core start.
 */
@Composable
internal fun RequestLogScreen(
    padding: PaddingValues,
    connectionStatus: ConnectionStatus,
    accessLoggingEnabled: Boolean,
    onBack: () -> Unit,
    onToggleRecording: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf(emptyList<RequestLogEntry>()) }
    var refreshTick by remember { mutableStateOf(0) }
    var clearMessage by remember { mutableStateOf<String?>(null) }
    // uiText is @Composable: read the string here, not inside the IO launch below.
    val clearFailedMessage = uiText("清空失败，记录还在，请稍后再试。", "Couldn't clear the log — the entries are still there. Try again later.", "Не удалось очистить журнал — записи остались. Попробуйте позже.")
    LaunchedEffect(accessLoggingEnabled, refreshTick) {
        // D9: when recording is off the file never grows — read once (so
        // the refresh button still works and the toggle-off state shows
        // what is actually in the file) and stop polling, instead of
        // re-reading the same file every 1.5 s.
        entries = withContext(Dispatchers.IO) {
            readRequestLogTail(AppLogManager.xrayAccessLogFile(context))
        }
        if (!accessLoggingEnabled) return@LaunchedEffect
        while (true) {
            delay(REQUEST_LOG_POLL_MS)
            entries = withContext(Dispatchers.IO) {
                readRequestLogTail(AppLogManager.xrayAccessLogFile(context))
            }
        }
    }
    RequestLogContent(
        padding = padding,
        entries = entries,
        connectionStatus = connectionStatus,
        accessLoggingEnabled = accessLoggingEnabled,
        clearMessage = clearMessage,
        onBack = onBack,
        onToggleRecording = onToggleRecording,
        onRefresh = { clearMessage = null; refreshTick++ },
        onClear = {
            scope.launch(Dispatchers.IO) {
                // D9: don't blank the rows first — a failed clear used
                // to leave the screen empty for 1.5 s until the poll
                // "resurrected" the old rows. Read back from the file
                // instead: empty on success, the old rows on failure,
                // plus a message saying so.
                if (AppLogManager.clearAccessLog(context)) {
                    clearMessage = null
                    entries = readRequestLogTail(AppLogManager.xrayAccessLogFile(context))
                } else {
                    clearMessage = clearFailedMessage
                    entries = readRequestLogTail(AppLogManager.xrayAccessLogFile(context))
                }
            }
        },
    )
}

/** Pure presentation of [RequestLogScreen]; screenshot tests drive this. */
@Composable
internal fun RequestLogContent(
    padding: PaddingValues,
    entries: List<RequestLogEntry>,
    connectionStatus: ConnectionStatus,
    accessLoggingEnabled: Boolean,
    onBack: () -> Unit,
    onToggleRecording: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onClear: () -> Unit,
    /** D9: shown when clearing the file failed; null otherwise. */
    clearMessage: String? = null,
) {
    // Rows are dense (0.dp): each row carries its own Small vertical
    // padding plus a GroupDivider, so a screen fits 6–7 requests. The
    // 24dp SectionGap is a GROUP gap and only separates the header
    // sections (top bar / switch card / count caption) via spacers.
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = rememberRetainedLazyListState(),
        contentPadding = screenPadding(),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item(key = "request-log-topbar") {
            AppTopBar(
                title = "请求日志",
                subtitle = "实时路由记录",
                onBack = onBack,
                actions = {
                    IconButtonCard(
                        icon = Icons.Rounded.Sync,
                        contentDescription = uiText("刷新", "Refresh", "Обновить"),
                        onClick = onRefresh,
                    )
                    IconButtonCard(
                        icon = Icons.Rounded.Delete,
                        contentDescription = uiText("清空", "Clear", "Очистить"),
                        onClick = onClear,
                    )
                },
            )
        }
        item(key = "request-log-gap-1") {
            Spacer(modifier = Modifier.fillMaxWidth().height(Spacing.SectionGap))
        }
        if (clearMessage != null) {
            item(key = "request-log-clear-message") {
                Text(
                    text = clearMessage,
                    color = Error,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                )
            }
            item(key = "request-log-gap-1b") {
                Spacer(modifier = Modifier.fillMaxWidth().height(Spacing.SectionGap))
            }
        }
        item(key = "request-log-recording") {
            SurfaceCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = Spacing.Large)) {
                        Text(
                            text = uiText("记录请求", "Record requests", "Записывать запросы"),
                            color = TextPrimary,
                            fontSize = TypeScale.ListTitle,
                            lineHeight = TypeScale.ListTitleLine,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = uiText(
                                "开启后，Xray 会把每次请求的去向写入本机日志，仅保存在本机；切换时如已连接会重连一次。",
                                "When on, Xray writes where each request went to an on-device log; toggling reconnects once if connected.",
                                "Когда включено, Xray записывает, куда ушёл каждый запрос, в журнал на устройстве; переключение переподключает VPN, если он активен.",
                            ),
                            color = TextSecondary,
                            fontSize = TypeScale.Meta,
                            lineHeight = TypeScale.MetaLine,
                        )
                    }
                    TogglePill(
                        checked = accessLoggingEnabled,
                        onClick = { onToggleRecording(!accessLoggingEnabled) },
                    )
                }
            }
        }
        item(key = "request-log-gap-2") {
            Spacer(modifier = Modifier.fillMaxWidth().height(Spacing.SectionGap))
        }
        if (entries.isEmpty()) {
            item(key = "request-log-empty") {
                SurfaceCard {
                    Text(
                        text = uiText("暂无请求", "No requests yet", "Запросов пока нет"),
                        color = TextPrimary,
                        fontSize = TypeScale.CardTitle,
                        lineHeight = TypeScale.CardTitleLine,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = requestLogEmptyReason(accessLoggingEnabled, connectionStatus),
                        color = TextSecondary,
                        fontSize = TypeScale.Body,
                        lineHeight = TypeScale.BodyLine,
                    )
                }
            }
        } else {
            item(key = "request-log-count") {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.TightGap)) {
                    Text(
                        text = uiText(
                            "最近 ${entries.size} 条（最多保留 $MAX_REQUEST_LOG_ROWS 条）",
                            "Latest ${entries.size} entries (keeps at most $MAX_REQUEST_LOG_ROWS)",
                            "Последние ${entries.size} записей (хранится не более $MAX_REQUEST_LOG_ROWS)",
                        ),
                        color = TextSecondary,
                        fontSize = TypeScale.Meta,
                        lineHeight = TypeScale.MetaLine,
                    )
                    Text(
                        text = uiText(
                            "出口标签来自 Xray 访问日志；不含规则与节点名。",
                            "Outbound tags come from the Xray access log; rules and node names are not recorded there.",
                            "Теги выходов — из журнала доступа Xray; правила и имена узлов там не записываются.",
                        ),
                        color = TextSecondary,
                        fontSize = TypeScale.Meta,
                        lineHeight = TypeScale.MetaLine,
                    )
                }
            }
            item(key = "request-log-gap-3") {
                Spacer(modifier = Modifier.fillMaxWidth().height(Spacing.SectionGap))
            }
            // File-order index is the stable key: new lines only append,
            // so existing rows keep their key across polls.
            val indexed = entries.withIndex().toList().asReversed()
            items(indexed, key = { it.index }, contentType = { "request-row" }) { (index, entry) ->
                RequestLogRow(entry = entry)
                if (index != 0) {
                    GroupDivider(startIndent = 0.dp)
                }
            }
        }
    }
}

@Composable
private fun requestLogEmptyReason(
    accessLoggingEnabled: Boolean,
    connectionStatus: ConnectionStatus,
): String {
    return when {
        !accessLoggingEnabled -> uiText(
            "请求记录未开启：Xray 没有把请求去向写入本机日志。打开上方的“记录请求”，如已连接会重连一次，之后的请求会实时出现在这里。",
            "Request recording is off: Xray is not writing request destinations to the on-device log. Turn on \"Record requests\" above — it reconnects once if connected — and later requests will appear here live.",
            "Запись запросов выключена: Xray не пишет назначения запросов в журнал на устройстве. Включите «Записывать запросы» выше — при активном VPN будет одно переподключение, — и следующие запросы появятся здесь.",
        )
        connectionStatus != ConnectionStatus.Connected -> uiText(
            "VPN 未连接。连接后，产生的请求会实时出现在这里。",
            "VPN is not connected. Requests will appear here live once connected.",
            "VPN не подключён. После подключения запросы будут появляться здесь.",
        )
        else -> uiText(
            "已连接，还没有产生请求。打开浏览器或应用产生流量后，这里会实时出现记录。",
            "Connected, with no requests yet. Generate traffic in a browser or app and records will appear here live.",
            "Подключено, запросов пока нет. Откройте браузер или приложение, и записи появятся здесь.",
        )
    }
}

@Composable
private fun RequestLogRow(entry: RequestLogEntry) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.Small),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = entry.destination,
                modifier = Modifier.weight(1f).padding(end = Spacing.Large),
                color = TextPrimary,
                fontSize = TypeScale.ListTitle,
                lineHeight = TypeScale.ListTitleLine,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = outboundLabel(entry.outbound),
                color = outboundColor(entry),
                fontSize = TypeScale.Meta,
                lineHeight = TypeScale.MetaLine,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
        Text(
            text = entry.time.takeLast(8) + " · " + entry.network.uppercase() + rejectedSuffix(entry),
            color = TextSecondary,
            fontSize = TypeScale.Meta,
            lineHeight = TypeScale.MetaLine,
        )
    }
}

@Composable
private fun rejectedSuffix(entry: RequestLogEntry): String {
    return if (!entry.accepted) uiText(" · 已拒绝", " · rejected", " · отклонено") else ""
}

@Composable
private fun outboundLabel(tag: String): String {
    return when (tag) {
        "proxy" -> uiText("代理", "Proxy", "Прокси")
        "direct" -> uiText("直连", "Direct", "Напрямую")
        "block" -> uiText("拦截", "Blocked", "Заблокировано")
        else -> tag
    }
}

@Composable
private fun outboundColor(entry: RequestLogEntry): androidx.compose.ui.graphics.Color {
    return when {
        !entry.accepted || entry.outbound == "block" -> Error
        entry.outbound == "direct" -> Success
        entry.outbound == "proxy" -> Primary
        else -> TextSecondary
    }
}
