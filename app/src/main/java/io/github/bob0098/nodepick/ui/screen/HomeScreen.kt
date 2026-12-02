package io.github.bob0098.nodepick.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.bob0098.nodepick.ui.AppUiState
import io.github.bob0098.nodepick.ui.SpeedTestUi
import io.github.bob0098.nodepick.ui.model.NodeBadge
import io.github.bob0098.nodepick.ui.state.VpnState
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * 首页：状态 → 大按钮 → 当前节点。
 *
 * 三条信息必须同时可见，且口径不能混：
 * - 连接状态来自服务真实状态，不是按钮记忆
 * - 延迟是本机实测的代理延迟，不是 TCP 握手时间
 * - 节点标签要标清数据来源（本机 / 海外探测 / 无数据）
 */
@Composable
fun HomeScreen(
    state: AppUiState,
    vpn: VpnState,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onGoNodes: () -> Unit,
    onSync: () -> Unit,
    onSpeedTest: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        StatusCard(state, vpn)
        Spacer(Modifier.height(20.dp))
        ConnectButton(vpn, onConnect, onDisconnect)
        Spacer(Modifier.height(12.dp))
        Text(
            text = statusHint(vpn),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        CurrentNodeCard(state, vpn, onGoNodes)
        Spacer(Modifier.height(12.dp))
        QuickActions(state, onSync, onSpeedTest)
        Spacer(Modifier.height(20.dp))
        DataProvenanceNote()
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun StatusCard(state: AppUiState, vpn: VpnState) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = when (vpn) {
                is VpnState.Connected -> MaterialTheme.colorScheme.primaryContainer
                is VpnState.Failed -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusColor(vpn))
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = statusTitle(vpn),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = when (vpn) {
                    is VpnState.Connected -> "代理已接管流量 · ${elapsedText(vpn.sinceMillis)}"
                    is VpnState.Connecting -> "正在初始化核心并建立 TUN"
                    is VpnState.Failed -> vpn.reason
                    VpnState.Idle -> if (state.hasNodes) {
                        "未连接，流量未经过代理"
                    } else {
                        "节点库为空，请先更新节点"
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ConnectButton(vpn: VpnState, onConnect: () -> Unit, onDisconnect: () -> Unit) {
    val connected = vpn.isConnected
    val busy = vpn.isBusy
    val container = when {
        connected -> MaterialTheme.colorScheme.errorContainer
        busy -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.primary
    }
    val content = when {
        connected -> MaterialTheme.colorScheme.onErrorContainer
        busy -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onPrimary
    }

    Surface(
        modifier = Modifier
            .size(172.dp)
            .clip(CircleShape)
            .clickable(enabled = !busy) {
                if (connected) onDisconnect() else onConnect()
            },
        shape = CircleShape,
        color = container,
        contentColor = content,
        tonalElevation = 4.dp,
        shadowElevation = 6.dp
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    color = content,
                    strokeWidth = 3.dp
                )
                Spacer(Modifier.height(10.dp))
                Text("连接中", style = MaterialTheme.typography.titleMedium)
            } else {
                Text(
                    text = if (connected) "断开" else "连接",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (connected) "点击停止代理" else "点击开始代理",
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@Composable
private fun CurrentNodeCard(state: AppUiState, vpn: VpnState, onGoNodes: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("当前节点", style = MaterialTheme.typography.labelLarge)
                TextButton(onClick = onGoNodes) { Text("选择") }
            }
            val row = state.selectedRow
            val name = row?.name ?: state.selectedNodeName
            if (name == null) {
                Text(
                    "尚未选择节点",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "去节点页挑一个延迟低的，或先跑一次本机测速",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(name, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = row?.metaText ?: "—",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (row != null) {
                        Spacer(Modifier.width(8.dp))
                        BadgeChip(row.badge)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = state.selectedLatencyText ?: "—",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "代理延迟",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                if (state.selectedLatencyText == null) {
                    Text(
                        "还没有本机实测数据，测一次才知道这个节点在你这里多快",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (vpn is VpnState.Connected) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "实际使用中：${vpn.nodeName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun QuickActions(state: AppUiState, onSync: () -> Unit, onSpeedTest: () -> Unit) {
    val running = state.speedTest is SpeedTestUi.Running
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FilledTonalButton(
            onClick = onSync,
            enabled = !state.syncing,
            modifier = Modifier.weight(1f)
        ) {
            Text(if (state.syncing) "更新中…" else "更新节点库")
        }
        FilledTonalButton(
            onClick = onSpeedTest,
            enabled = !running && state.hasNodes,
            modifier = Modifier.weight(1f)
        ) {
            Text(if (running) "测速中…" else "本机测速")
        }
    }
    if (state.speedTest is SpeedTestUi.Running) {
        val p = state.speedTest
        Spacer(Modifier.height(8.dp))
        Text(
            "已测 ${p.done}/${p.total}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DataProvenanceNote() {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text("结论从哪来", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            Text(
                "· 本机实测：你手机上真实连通过的记录，只影响这台设备的排序\n" +
                    "· 海外基础检测：只说明海外探测点能连上，不代表国内可用\n" +
                    "· 国内口碑：需要用户授权后的匿名样本，后端尚未上线",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun BadgeChip(badge: NodeBadge) {
    val color = when (badge) {
        NodeBadge.LOCAL -> MaterialTheme.colorScheme.primary
        NodeBadge.PROBE -> MaterialTheme.colorScheme.tertiary
        NodeBadge.NONE -> MaterialTheme.colorScheme.outline
    }
    Surface(
        color = color.copy(alpha = 0.14f),
        contentColor = color,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = badge.label,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun statusColor(vpn: VpnState): Color = when (vpn) {
    is VpnState.Connected -> Color(0xFF2E7D32)
    is VpnState.Connecting -> Color(0xFFF9A825)
    is VpnState.Failed -> MaterialTheme.colorScheme.error
    VpnState.Idle -> MaterialTheme.colorScheme.outline
}

private fun statusTitle(vpn: VpnState): String = when (vpn) {
    is VpnState.Connected -> "已连接"
    is VpnState.Connecting -> "连接中"
    is VpnState.Failed -> "连接失败"
    VpnState.Idle -> "未连接"
}

private fun statusHint(vpn: VpnState): String = when (vpn) {
    is VpnState.Connected -> "所有应用流量已经走代理"
    is VpnState.Connecting -> "首次连接需要初始化核心，稍等几秒"
    is VpnState.Failed -> "可换一个节点再试，或到节点页跑一次测速"
    VpnState.Idle -> "连接后才代理流量；不连接时本应用不拦截任何流量"
}

/** 已连接时长。每秒刷新，只在连接状态下组合，断开后自动停止。 */
@Composable
private fun elapsedText(sinceMillis: Long): String {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(sinceMillis) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val total = ((now - sinceMillis) / 1_000).coerceAtLeast(0)
    return String.format(
        Locale.US,
        "%02d:%02d:%02d",
        total / 3_600,
        total % 3_600 / 60,
        total % 60
    )
}
