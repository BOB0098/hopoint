package com.mallocgfw.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.ui.theme.IsLightTheme
import com.mallocgfw.app.ui.theme.Primary
import com.mallocgfw.app.ui.theme.TextPrimary
import com.mallocgfw.app.ui.theme.TextSecondary

/**
 * Manual nodes, managed from Settings (Settings → 高级 → 手动节点).
 *
 * The Local group used to render on the Nodes page next to the
 * subscription groups; it moved here so the Nodes page shows
 * subscriptions only and stays clean for users who never add nodes
 * by hand. Storage is untouched: manual nodes still live in the Local
 * group ([com.mallocgfw.app.model.ImportParser.LOCAL_GROUP_ID]), and
 * pasted single-node links still land there — they are managed here
 * afterwards.
 *
 * Rows reuse [ServerCard] (same name / protocol / latency presentation
 * as the Nodes page). Tap opens the node detail screen, which already
 * owns edit ("编辑节点") and delete ("删除节点") for Local nodes — this
 * screen adds nothing of its own. The + action opens the existing
 * [LocalNodeBuilderScreen] form; it is the only manual-add entry point.
 */
@Composable
internal fun ManualNodesScreen(
    padding: PaddingValues,
    nodes: List<ServerNode>,
    selectedServerId: String,
    latencyTestingIds: Set<String>,
    downloadTestingIds: Set<String> = emptySet(),
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onTestLatency: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        state = rememberRetainedLazyListState(),
        contentPadding = screenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.XSmall),
    ) {
        item(key = "manual-nodes-topbar") {
            AppTopBar(
                title = "手动节点",
                subtitle = "Local",
                onBack = onBack,
                onAction = onAdd,
                actionIcon = Icons.Rounded.Add,
                actionContentDescription = uiText("新建节点", "Add a node", "Добавить узел"),
            )
        }
        if (nodes.isEmpty()) {
            item(key = "manual-nodes-empty") {
                SurfaceCard(
                    contentArrangement = Arrangement.spacedBy(Spacing.Large),
                    modifier = Modifier.padding(bottom = Spacing.XXLarge),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.ContentPadding),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(Radius.MediumShape)
                                .background(Primary.copy(alpha = if (IsLightTheme) 0.12f else 0.20f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Dns,
                                contentDescription = null,
                                tint = Primary,
                                modifier = Modifier.size(IconSize.Standard),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(Spacing.TightGap),
                        ) {
                            Text(
                                text = uiText("还没有手动节点", "No manual nodes yet", "Пока нет узлов вручную"),
                                color = TextPrimary,
                                fontSize = TypeScale.CardTitle,
                                lineHeight = TypeScale.CardTitleLine,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = uiText(
                                    "点右上角 + 新建，或粘贴节点链接导入。",
                                    "Tap + at the top right to create one, or paste a node link to import it.",
                                    "Нажмите + вверху справа, чтобы создать узел, или вставьте ссылку на узел для импорта.",
                                ),
                                color = TextSecondary,
                                fontSize = TypeScale.Meta,
                                lineHeight = TypeScale.MetaLine,
                            )
                        }
                    }
                }
            }
        } else {
            items(nodes, key = { it.id }, contentType = { "manual-node" }) { server ->
                ServerCard(
                    server = server,
                    selected = selectedServerId == server.id,
                    latencyTesting = latencyTestingIds.contains(server.id),
                    onClick = { onOpenDetail(server.id) },
                    onTestLatency = { onTestLatency(server.id) },
                    downloadTesting = downloadTestingIds.contains(server.id),
                )
            }
        }
    }
}
