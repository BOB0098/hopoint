package io.github.bob0098.nodepick.ui.screen

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.bob0098.nodepick.domain.ranking.RankSection
import io.github.bob0098.nodepick.ui.AppUiState
import io.github.bob0098.nodepick.ui.SpeedTestUi
import io.github.bob0098.nodepick.ui.model.DomesticRow
import io.github.bob0098.nodepick.ui.model.NodeBadge
import io.github.bob0098.nodepick.ui.model.NodeRow
import io.github.bob0098.nodepick.ui.model.SectionUi

/**
 * 节点页。
 *
 * 两个签页刻意分开：
 * - "全部节点"按证据强弱分区，**包含失败与未测**，按任务书 §7 不隐藏任何候选
 * - "国内口碑"只放真正拿到国内样本的节点，空就是空
 *
 * 把两者混在一张榜里，是这类应用最常见的误导来源：用户会以为排在前面的是"国内快"，
 * 而实际上那只是某个海外探测点 ping 得通。
 */
@Composable
fun NodesScreen(
    state: AppUiState,
    onSelect: (String) -> Unit,
    onSync: () -> Unit,
    onSpeedTest: () -> Unit,
    onDismissSpeedTest: () -> Unit
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        Header(state, onSync, onSpeedTest)
        SpeedTestBanner(state.speedTest, onDismissSpeedTest)
        TabRow(selectedTabIndex = tab) {
            Tab(
                selected = tab == 0,
                onClick = { tab = 0 },
                text = { Text("本机与探测") }
            )
            Tab(
                selected = tab == 1,
                onClick = { tab = 1 },
                text = {
                    Text(
                        if (state.domesticRows.isEmpty()) "国内口碑" else "国内口碑 ${state.domesticRows.size}"
                    )
                }
            )
        }
        if (tab == 0) {
            NodeSections(state, onSelect)
        } else {
            DomesticSection(state, onSelect)
        }
    }
}

@Composable
private fun Header(state: AppUiState, onSync: () -> Unit, onSpeedTest: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (state.hasNodes) "共 ${state.totalNodes} 个节点" else "节点库为空",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = if (state.hasNodes) {
                    "本机优选 ${state.localBestCount} 个 · 海外检测仅作初筛"
                } else {
                    "点击右侧更新，从节点池拉取"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(onClick = onSpeedTest, enabled = state.hasNodes && state.speedTest !is SpeedTestUi.Running) {
            Text("测速")
        }
        IconButton(onClick = onSync, enabled = !state.syncing) {
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = "更新节点库",
                tint = if (state.syncing) {
                    MaterialTheme.colorScheme.outline
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )
        }
    }
}

@Composable
private fun SpeedTestBanner(speedTest: SpeedTestUi, onDismiss: () -> Unit) {
    when (speedTest) {
        SpeedTestUi.Idle -> Unit

        is SpeedTestUi.Running -> Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Text(
                "正在测速 ${speedTest.done}/${speedTest.total}（真实代理延迟，非 TCP 握手）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = {
                    if (speedTest.total == 0) 0f else speedTest.done.toFloat() / speedTest.total
                },
                modifier = Modifier.fillMaxWidth()
            )
        }

        is SpeedTestUi.Finished -> ResultCard(
            text = "测速完成：成功 ${speedTest.success} 个，失败 ${speedTest.failed} 个",
            isError = false,
            onDismiss = onDismiss
        )

        is SpeedTestUi.Failed -> ResultCard(
            text = speedTest.reason,
            isError = true,
            onDismiss = onDismiss
        )
    }
}

@Composable
private fun ResultCard(text: String, isError: Boolean, onDismiss: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isError) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.secondaryContainer
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onDismiss) { Text("知道了") }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NodeSections(state: AppUiState, onSelect: (String) -> Unit) {
    val visible = state.sections.filter { it.rows.isNotEmpty() }
    if (visible.isEmpty()) {
        EmptyState(
            title = if (state.initializing) "正在读取节点库…" else "还没有节点",
            body = if (state.initializing) {
                "首次打开需要从节点池同步，稍等片刻"
            } else {
                "点右上角刷新按钮更新节点库。节点库由公开仓库 BOB0098/nodes 提供，不含任何账号信息。"
            }
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        visible.forEach { section ->
            stickyHeader(key = "header-${section.section.name}") {
                SectionHeader(section)
            }
            items(section.rows, key = { it.nodeId }) { row ->
                NodeItem(row, onClick = { onSelect(row.nodeId) })
            }
        }
    }
}

@Composable
private fun SectionHeader(section: SectionUi) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = section.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "${section.total}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = section.hint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun NodeItem(row: NodeRow, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (row.selected) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = row.name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (row.selected) {
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "当前节点",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = row.metaText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = row.statusText,
                style = MaterialTheme.typography.labelSmall,
                color = statusColor(row)
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = row.latencyText ?: "—",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(2.dp))
            BadgeChip(row.badge)
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant, thickness = 0.5.dp)
}

@Composable
private fun statusColor(row: NodeRow) = when {
    row.badge == NodeBadge.LOCAL && row.level?.isPositive == true -> MaterialTheme.colorScheme.primary
    row.badge == NodeBadge.LOCAL -> MaterialTheme.colorScheme.error
    row.badge == NodeBadge.PROBE -> MaterialTheme.colorScheme.tertiary
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
private fun DomesticSection(state: AppUiState, onSelect: (String) -> Unit) {
    if (state.domesticRows.isEmpty()) {
        EmptyState(
            title = "暂无国内口碑数据",
            body = "这里只会出现真正拿到国内用户样本的节点。" +
                "当前版本还没有接入反馈后端，所以没有数据可展示 —— " +
                "这不是节点不可用，而是我们没有可验证的国内结论，不会用海外检测结果充数。"
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)
    ) {
        items(state.domesticRows, key = { it.nodeId }) { row ->
            DomesticItem(row, onClick = { onSelect(row.nodeId) })
        }
    }
}

@Composable
private fun DomesticItem(row: DomesticRow, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(row.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                row.metaText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(row.evidenceText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = row.scoreText ?: "—",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = row.latencyText ?: "—",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant, thickness = 0.5.dp)
}

@Composable
private fun EmptyState(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(56.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("·", style = MaterialTheme.typography.headlineMedium)
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
