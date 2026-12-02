package io.github.bob0098.nodepick.ui.screen

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.bob0098.nodepick.BuildConfig
import io.github.bob0098.nodepick.domain.model.Carrier
import io.github.bob0098.nodepick.domain.model.Region
import io.github.bob0098.nodepick.ui.AppUiState
import io.github.bob0098.nodepick.ui.LicensesActivity

/**
 * 设置页。
 *
 * 这一页只放"用户必须能自己决定"的东西：我在哪、要不要贡献数据、我的数据怎么删。
 * 每一项都配一句"为什么要这个"，因为地区/运营商这类字段一旦被默默采集，
 * 就成了隐私问题；说明白用途，用户才能做出真实选择。
 */
@Composable
fun SettingsScreen(
    state: AppUiState,
    onRegionChange: (Region?) -> Unit,
    onCarrierChange: (Carrier?) -> Unit,
    onConsentChange: (Boolean) -> Unit,
    onSync: () -> Unit,
    onClearData: () -> Unit
) {
    val context = LocalContext.current
    var showRegion by remember { mutableStateOf(false) }
    var showCarrier by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        SettingsGroup("我的网络")

        ListItem(
            headlineContent = { Text("所在地区") },
            supportingContent = {
                Text(
                    if (state.profile.region == null) {
                        "未声明 · 测速结果不会进入任何地区统计"
                    } else {
                        "用于把你的测速结果归到对应地区，不采集精确位置"
                    }
                )
            },
            trailingContent = { Text(regionLabel(state.profile.region), color = MaterialTheme.colorScheme.primary) },
            modifier = Modifier.clickable { showRegion = true }
        )
        ListItem(
            headlineContent = { Text("运营商") },
            supportingContent = { Text("选填。只用于解释同地区不同线路的差异，不做 IP 猜测") },
            trailingContent = { Text(carrierLabel(state.profile.carrier), color = MaterialTheme.colorScheme.primary) },
            modifier = Modifier.clickable { showCarrier = true }
        )

        SettingsGroup("数据贡献")

        ListItem(
            headlineContent = { Text("贡献匿名测速样本") },
            supportingContent = {
                Column {
                    Text("只有开启后，测速样本才可能用于生成国内口碑；样本不含节点密码、IP、浏览记录")
                    if (state.profile.feedbackConsent && state.profile.region == null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "未声明地区：样本会被丢弃，不进入任何统计",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            trailingContent = {
                Switch(
                    checked = state.profile.feedbackConsent,
                    onCheckedChange = onConsentChange
                )
            }
        )
        Text(
            text = "当前版本尚未接入反馈后端：开启后样本只保存在本机，用于本机排序与回看；" +
                "后端上线后才会按此授权上传，届时会再次确认隐私条款。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )

        SettingsGroup("节点库")

        ListItem(
            headlineContent = { Text("更新节点与检测数据") },
            supportingContent = {
                Text("节点来自公开仓库 BOB0098/nodes；检测数据只含指纹与结果，不含连接凭据")
            },
            trailingContent = {
                TextButton(onClick = onSync, enabled = !state.syncing) {
                    Text(if (state.syncing) "更新中…" else "更新")
                }
            }
        )

        SettingsGroup("隐私与数据")

        ListItem(
            headlineContent = { Text("删除我的本机数据") },
            supportingContent = { Text("清除测速样本、质量快照、地区声明与匿名标识；节点库保留") },
            modifier = Modifier.clickable { confirmClear = true }
        )
        ListItem(
            headlineContent = { Text("开源声明") },
            supportingContent = { Text("Xray / AndroidLibXrayLite / OkHttp / Room 等组件许可证") },
            modifier = Modifier.clickable {
                context.startActivity(Intent(context, LicensesActivity::class.java))
            }
        )

        Spacer(Modifier.height(24.dp))
        Text(
            text = "NodePick ${BuildConfig.VERSION_NAME} · 闭源客户端，节点池公开",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
            modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }

    if (showRegion) {
        ChoiceDialog(
            title = "你所在的地区",
            options = Region.entries.filter { it.isDeclared },
            selected = state.profile.region,
            labelOf = { regionLabel(it) },
            onDismiss = { showRegion = false },
            onPick = {
                onRegionChange(it)
                showRegion = false
            },
            allowClear = true,
            clearLabel = "暂不声明"
        )
    }

    if (showCarrier) {
        ChoiceDialog(
            title = "你的运营商",
            options = Carrier.entries.filter { it != Carrier.UNKNOWN },
            selected = state.profile.carrier,
            labelOf = { carrierLabel(it) },
            onDismiss = { showCarrier = false },
            onPick = {
                onCarrierChange(it)
                showCarrier = false
            },
            allowClear = true,
            clearLabel = "不填"
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("删除本机数据？") },
            text = {
                Text(
                    "将删除：全部测速样本、质量快照、当前选中节点、地区与运营商声明、匿名标识。\n\n" +
                        "删除后无法恢复；匿名标识重置后，此前产生的样本将无法与本机关联。\n\n" +
                        "节点库不会被删除。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onClearData()
                    confirmClear = false
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun SettingsGroup(title: String) {
    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp)
    )
}

@Composable
private fun <T> ChoiceDialog(
    title: String,
    options: List<T>,
    selected: T?,
    labelOf: (T) -> String,
    onDismiss: () -> Unit,
    onPick: (T?) -> Unit,
    allowClear: Boolean,
    clearLabel: String
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.selectableGroup()) {
                if (allowClear) {
                    ChoiceRow(
                        label = clearLabel,
                        selected = selected == null,
                        onClick = { onPick(null) }
                    )
                }
                options.forEach { option ->
                    ChoiceRow(
                        label = labelOf(option),
                        selected = option == selected,
                        onClick = { onPick(option) }
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

private fun regionLabel(region: Region?): String = when (region) {
    Region.MAINLAND -> "中国大陆"
    Region.ASIA_OTHER -> "亚洲其他地区"
    Region.NORTH_AMERICA -> "北美"
    Region.EUROPE -> "欧洲"
    Region.OTHER -> "其他地区"
    Region.UNKNOWN, null -> "未声明"
}

private fun carrierLabel(carrier: Carrier?): String = when (carrier) {
    Carrier.TELECOM -> "中国电信"
    Carrier.UNICOM -> "中国联通"
    Carrier.MOBILE -> "中国移动"
    Carrier.BROADBAND -> "家庭宽带"
    Carrier.UNKNOWN, null -> "未填写"
}
