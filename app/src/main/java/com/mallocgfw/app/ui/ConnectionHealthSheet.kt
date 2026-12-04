package com.mallocgfw.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mallocgfw.app.model.ConnectionStatus
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.ui.theme.Error
import com.mallocgfw.app.ui.theme.TextPrimary
import com.mallocgfw.app.ui.theme.TextSecondary

/**
 * F5: connection health sheet (Hiddify's connection_health_sheet):
 * the current node vs the fastest tested node, each with its live
 * status and a retry, plus a one-tap "use the fastest" switch. It
 * reads only state the home and nodes pages already show (the
 * selected node + the fastest latency in the store) — no new data
 * source, no new measurement. The switch goes through the same
 * select + connect path as tapping a row on the nodes page.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ConnectionHealthSheet(
    currentServer: ServerNode?,
    fastestServer: ServerNode?,
    connectionStatus: ConnectionStatus,
    activeServerId: String?,
    latencyTesting: Boolean,
    onRetestCurrent: () -> Unit,
    onRetestNode: (String) -> Unit,
    onSwitchToFastest: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // How much faster the fastest node is than the current one, when
    // both have a real measurement; null otherwise (no invented gap).
    val fasterByMs = if (currentServer != null && fastestServer != null &&
        currentServer.latencyMs > 0 && fastestServer.latencyMs > 0
    ) {
        currentServer.latencyMs - fastestServer.latencyMs
    } else {
        null
    }
    val fastestIsCurrent = fastestServer != null && fastestServer.id == currentServer?.id
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ModalSurfaceColor,
        scrimColor = ModalScrimColor,
        shape = RoundedCornerShape(topStart = Radius.XXLarge, topEnd = Radius.XXLarge),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = Spacing.XXLarge, end = Spacing.XXLarge, top = Spacing.Medium, bottom = Spacing.XXLarge),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.padding(start = Spacing.XSmall, bottom = Spacing.Small),
                verticalArrangement = Arrangement.spacedBy(Spacing.XSmall),
            ) {
                Text(
                    text = uiText("连接健康", "Connection health", "Состояние подключения"),
                    color = TextPrimary,
                    fontSize = TypeScale.SectionTitle,
                    lineHeight = TypeScale.SectionTitleLine,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = uiText(
                        "现在连的是不是最快的，一眼就能看到。",
                        "See at a glance whether the current node is the fastest.",
                        "Сразу видно, самый ли быстрый узел сейчас подключён.",
                    ),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                )
            }
            HealthNodeRow(
                eyebrow = uiText("当前选中", "Current", "Текущий"),
                server = currentServer,
                connected = connectionStatus == ConnectionStatus.Connected && activeServerId == currentServer?.id,
            )
            CompactOutlinedActionButton(
                text = if (latencyTesting) uiText("检测中…", "Testing…", "Проверка…") else uiText("重新测延迟", "Retest latency", "Проверить задержку"),
                onClick = { if (!latencyTesting) onRetestCurrent() },
                modifier = Modifier.fillMaxWidth(),
            )
            HealthNodeRow(
                eyebrow = uiText("最快", "Fastest", "Самый быстрый"),
                server = fastestServer,
            )
            if (fastestServer == null) {
                Text(
                    text = uiText(
                        "还没有测过延迟的节点——先去节点页测一次延迟，最快那条就出来了。",
                        "No node has a latency result yet — run a latency test on the nodes page and the fastest one will show up here.",
                        "Задержки ещё не измерялись — проверьте узлы на странице узлов, и самый быстрый появится здесь.",
                    ),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                )
            } else {
                CompactOutlinedActionButton(
                    text = uiText("重新测延迟", "Retest latency", "Проверить задержку"),
                    onClick = { onRetestNode(fastestServer.id) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            when {
                fastestServer == null || currentServer == null -> Unit
                fastestIsCurrent -> Text(
                    text = uiText("当前已是最快。", "Already on the fastest node.", "Уже подключён самый быстрый узел."),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                )
                else -> {
                    if (fasterByMs != null && fasterByMs > 0) {
                        Text(
                            text = uiText(
                                "比当前快 $fasterByMs ms。",
                                "$fasterByMs ms faster than the current node.",
                                "На $fasterByMs мс быстрее текущего.",
                            ),
                            color = TextSecondary,
                            fontSize = TypeScale.Meta,
                            lineHeight = TypeScale.MetaLine,
                        )
                    }
                    PrimaryActionButton(
                        // E11: same offer as the home-card row ("用最快的"
                        // → "Switch to fastest"); the Russian already
                        // matched, the English did not ("Use the fastest").
                        text = uiText("用最快的", "Switch to fastest", "Перейти на самый быстрый"),
                        onClick = { onSwitchToFastest(fastestServer.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun HealthNodeRow(
    eyebrow: String,
    server: ServerNode?,
    connected: Boolean = false,
) {
    SurfaceCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Eyebrow(eyebrow)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = server?.name ?: uiText("暂无节点", "No node", "Нет узла"),
                    color = TextPrimary,
                    fontSize = TypeScale.ListTitle,
                    lineHeight = TypeScale.ListTitleLine,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = when {
                        server == null -> uiText("先导入订阅或手动添加节点。", "Import a subscription or add a node first.", "Сначала импортируйте подписку или добавьте узел.")
                        connected -> uiText("${protocolDisplayName(server.protocol)} · 当前已连接", "${protocolDisplayName(server.protocol)} · connected", "${protocolDisplayName(server.protocol)} · подключён")
                        else -> listOfNotNull(
                            protocolDisplayName(server.protocol).takeIf { it.isNotBlank() },
                            uiText(server.subscription).takeIf { it.isNotBlank() },
                        ).joinToString(" · ")
                    },
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            when {
                server == null -> Unit
                server.latencyMs > 0 -> LatencyText(latencyMs = server.latencyMs)
                server.latencyTestedAtMs > 0L -> Text(
                    text = latencyFailureShortLabel(server.latencyError),
                    color = Error,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                else -> Text(
                    text = uiText("未测试", "Not tested", "Не проверялось"),
                    color = TextSecondary,
                    fontSize = TypeScale.Meta,
                    lineHeight = TypeScale.MetaLine,
                )
            }
        }
    }
}
