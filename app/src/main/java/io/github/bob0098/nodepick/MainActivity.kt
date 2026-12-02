package io.github.bob0098.nodepick

import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.bob0098.nodepick.ui.LicensesActivity
import io.github.bob0098.nodepick.ui.NodePickTheme
import io.github.bob0098.nodepick.vpn.NodePickVpnService

/**
 * 空壳首页（对标 FlClash 的仪表盘式布局）：状态卡 + 大连接按钮 + 底部导航。
 * MVP 功能表 M1：一键连接，冷启动到可连接 ≤ 3 步。
 * 当前为骨架：连接按钮走完 VPN 授权流程并启停服务，核心接线在 CoreBridge 完成。
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            NodePickTheme {
                HomeScreen()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen() {
    val context = LocalContext.current
    var connected by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(0) }

    val vpnPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            NodePickVpnService.start(context)
            connected = true
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.app_name)) }) },
        bottomBar = {
            NavigationBar {
                listOf("首页", "节点", "设置").forEachIndexed { index, label ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = { tab = index },
                        icon = { Text("•") },
                        label = { Text(label) }
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when (tab) {
                0 -> {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = if (connected) "已连接" else "未连接",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "当前节点：优选分组 · 自动（待接入节点池）",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "延迟：— ms · 今日流量：—",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    Button(
                        onClick = {
                            if (connected) {
                                NodePickVpnService.stop(context)
                                connected = false
                            } else {
                                val intent = VpnService.prepare(context)
                                if (intent != null) vpnPermission.launch(intent) else {
                                    NodePickVpnService.start(context)
                                    connected = true
                                }
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .size(width = 200.dp, height = 56.dp)
                    ) {
                        Text(if (connected) "断开" else "连接")
                    }
                }
                1 -> Text("节点页：优选 / 稳定 / 低延迟 / 高速 / 地区分组（骨架占位，见 MVP 功能表 M2/M3）")
                else -> {
                    Text("设置页占位：分应用代理、开机自启、测速设置（见 MVP 功能表 M5/M7/M8）")
                    OutlinedButton(onClick = {
                        context.startActivity(Intent(context, LicensesActivity::class.java))
                    }) {
                        Text(stringResource(R.string.licenses_title))
                    }
                }
            }
        }
    }
}
