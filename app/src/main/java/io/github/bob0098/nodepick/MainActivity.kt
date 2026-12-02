package io.github.bob0098.nodepick

import android.app.Activity
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.bob0098.nodepick.ui.AppViewModel
import io.github.bob0098.nodepick.ui.NodePickTheme
import io.github.bob0098.nodepick.ui.screen.HomeScreen
import io.github.bob0098.nodepick.ui.screen.NodesScreen
import io.github.bob0098.nodepick.ui.screen.SettingsScreen
import io.github.bob0098.nodepick.ui.state.VpnState
import io.github.bob0098.nodepick.ui.state.VpnStateStore
import io.github.bob0098.nodepick.vpn.NodePickVpnService
import kotlinx.coroutines.launch

/**
 * 单 Activity + 三个签页。
 *
 * 不用 Navigation Compose：只有三个平级页面、没有深链接层级，
 * 引入导航图后还要处理"返回栈里有两个首页"这类问题。一个 tab 变量更清楚。
 * （清单里的 nodepick:// 深链接目前只用于导入，落地页仍是首页。）
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            NodePickTheme {
                NodePickRoot()
            }
        }
    }
}

private val TAB_TITLES = listOf("NodePick", "节点", "设置")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NodePickRoot(vm: AppViewModel = viewModel()) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val state by vm.state.collectAsStateWithLifecycle()
    val vpn by VpnStateStore.state.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableIntStateOf(0) }

    // 首页/节点/设置之间没有返回栈语义，返回键统一回首页，再按一次才退出。
    BackHandler(enabled = tab != 0) { tab = 0 }

    val vpnPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = state.selectedNodeId?.let { vm.uriOf(it) }
            if (uri.isNullOrBlank()) {
                scope.launch { snackbar.showSnackbar("请先在节点页选择一个节点") }
            } else {
                NodePickVpnService.start(context, uri)
            }
        } else {
            scope.launch { snackbar.showSnackbar("未授权 VPN，无法建立隧道") }
        }
    }

    val connect: () -> Unit = {
        val prepare = VpnService.prepare(context)
        if (prepare != null) {
            vpnPermission.launch(prepare)
        } else {
            val uri = state.selectedNodeId?.let { vm.uriOf(it) }
            if (uri.isNullOrBlank()) {
                scope.launch { snackbar.showSnackbar("请先在节点页选择一个节点") }
            } else {
                NodePickVpnService.start(context, uri)
            }
        }
    }

    LaunchedEffect(state.notice) {
        state.notice?.let {
            snackbar.showSnackbar(it)
            vm.consumeNotice()
        }
    }
    LaunchedEffect(state.syncMessage) {
        state.syncMessage?.let {
            snackbar.showSnackbar(it)
            vm.consumeSyncMessage()
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(TAB_TITLES[tab]) }) },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(Icons.Default.Home, contentDescription = null) },
                    label = { Text("首页") }
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                    label = { Text("节点") }
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text("设置") }
                )
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                0 -> HomeScreen(
                    state = state,
                    vpn = vpn,
                    onConnect = connect,
                    onDisconnect = { NodePickVpnService.stop(context) },
                    onGoNodes = { tab = 1 },
                    onSync = vm::syncAll,
                    onSpeedTest = { vm.startSpeedTest() }
                )

                1 -> NodesScreen(
                    state = state,
                    onSelect = { nodeId ->
                        val ok = vm.select(nodeId)
                        if (!ok) {
                            scope.launch { snackbar.showSnackbar("该节点缺少可用的连接配置") }
                        } else if (vpn is VpnState.Connected) {
                            // 已连接时换节点必须重建隧道：只改字段的话旧核心还在跑旧配置。
                            vm.uriOf(nodeId)?.let { NodePickVpnService.restart(context, it) }
                        }
                    },
                    onSync = vm::syncAll,
                    onSpeedTest = { vm.startSpeedTest() },
                    onDismissSpeedTest = vm::dismissSpeedTestResult
                )

                else -> SettingsScreen(
                    state = state,
                    onRegionChange = vm::setRegion,
                    onCarrierChange = vm::setCarrier,
                    onConsentChange = vm::setFeedbackConsent,
                    onSync = vm::syncAll,
                    onClearData = vm::clearLocalData
                )
            }
        }
    }
}
