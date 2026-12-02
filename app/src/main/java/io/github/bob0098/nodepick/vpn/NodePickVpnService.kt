package io.github.bob0098.nodepick.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import io.github.bob0098.nodepick.R
import io.github.bob0098.nodepick.core.ConfigConverter
import io.github.bob0098.nodepick.core.CoreBridge
import io.github.bob0098.nodepick.core.NodeUriParser
import io.github.bob0098.nodepick.data.NodeSelectionStore
import io.github.bob0098.nodepick.data.ProxyNode
import io.github.bob0098.nodepick.ui.state.VpnState
import io.github.bob0098.nodepick.ui.state.VpnStateStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * VPN 服务。
 *
 * 链路：Builder 建 TUN → fd 直接交给 Xray 核心（原生 TUN inbound）→ 核心按路由分流。
 * 不使用 hev-socks5-tunnel（其 AAR 要求 minSdk 29，与项目 24 冲突）。
 *
 * Android 上必须给 tun inbound 指定物理网卡名（[ConfigConverter.Options.interfaceName]），
 * 否则 Xray 自己的出站会绕回 TUN 形成死循环——这是 Xray 官方文档明确写的约束。
 *
 * 状态同步：每次状态变化都写入 [VpnStateStore]，界面读的是服务的真实状态，
 * 而不是"用户点过按钮"这个记忆。
 */
class NodePickVpnService : VpnService() {

    private var tunFd: ParcelFileDescriptor? = null
    private var currentNode: ProxyNode? = null
    private var lastInterface: String? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopVpn()

            ACTION_RESTART -> {
                // 换节点：先拆掉旧隧道，再用新 URI 重建。不能只改字段，
                // 因为旧核心实例还在跑着旧配置。
                teardown()
                startVpn(intent.getStringExtra(EXTRA_NODE_URI))
            }

            else -> {
                // START_STICKY 重启时 intent 为 null：用上次选中的节点恢复。
                // 直接报"未选择节点"会让系统重启后永远连不上。
                val uri = intent?.getStringExtra(EXTRA_NODE_URI) ?: NodeSelectionStore.currentUri(this)
                startVpn(uri)
            }
        }
        return START_STICKY
    }

    private fun startVpn(nodeUri: String?) {
        if (tunFd != null) return // 已在运行

        // 必须尽早 startForeground：Android 8+ 要求 startForegroundService 后 5 秒内
        // 进入前台，否则抛 ANR/RemoteServiceException。核心初始化可能超过 5 秒。
        startForeground(NOTIFICATION_ID, buildNotification("正在连接…"))
        VpnStateStore.set(VpnState.Connecting(NodeSelectionStore.currentName(this)))

        if (nodeUri.isNullOrBlank()) {
            fail("尚未选择节点，请先在节点页选择节点")
            return
        }

        val parsed = NodeUriParser.parse(nodeUri)
        if (parsed == null) {
            fail("节点配置无法解析")
            return
        }
        val node = ProxyNode(
            id = "current",
            name = parsed.remark ?: "${parsed.address}:${parsed.port}",
            protocol = parsed.protocol,
            address = parsed.address,
            port = parsed.port,
            rawUri = nodeUri,
            groupId = "current"
        )

        if (!CoreBridge.ensureInit(this)) {
            fail("核心初始化失败")
            return
        }

        val interfaceName = activeInterfaceName()

        val config = try {
            ConfigConverter.toXrayJson(
                node,
                ConfigConverter.Options(interfaceName = interfaceName)
            )
        } catch (t: Throwable) {
            fail("配置生成失败：${t.message}")
            return
        }

        val builder = Builder()
            .setSession("NodePick")
            .addAddress("10.10.0.2", 32)
            .addRoute("0.0.0.0", 0)
            .addDnsServer("1.1.1.1")
            .setMtu(MTU)
        // TODO(M5): 分应用代理（allow/disallow 名单 + Bypass Mode）、绕过局域网路由

        val fd = builder.establish()
        if (fd == null) {
            fail("TUN 建立失败（可能未获得 VPN 授权）")
            return
        }

        tunFd = fd
        currentNode = node
        lastInterface = interfaceName

        if (!CoreBridge.startCore(config, fd.fd)) {
            cleanupTun()
            currentNode = null
            fail("核心启动失败")
            return
        }

        updateNotification("已连接：${node.name}")
        VpnStateStore.set(VpnState.Connected(node.name, System.currentTimeMillis()))
        registerNetworkMonitor()
    }

    /**
     * 网络切换后重建核心。
     *
     * 为什么不是简单重连：配置里的 outbound 服务器域名是在建配置时解析的，
     * 旧网络解析出的地址在新网络可能不可用（v2rayNG 的同款处理，源码注释亦如此说明）。
     * 因此必须重建配置、重新解析域名，而 TUN fd 与 VPN 界面保持不变，用户无感。
     */
    private fun reloadCore(interfaceName: String) {
        val fd = tunFd ?: return
        val node = currentNode ?: return
        scope.launch {
            val config = try {
                ConfigConverter.toXrayJson(
                    node,
                    ConfigConverter.Options(interfaceName = interfaceName)
                )
            } catch (t: Throwable) {
                return@launch
            }
            CoreBridge.stopCore()
            CoreBridge.startCore(config, fd.fd)
        }
    }

    private fun registerNetworkMonitor() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val iface = cm.getLinkProperties(network)?.interfaceName ?: return
                if (iface == lastInterface) return
                lastInterface = iface
                // 让系统知道 VPN 的底层网络，路由恢复更快
                setUnderlyingNetworks(arrayOf(network))
                reloadCore(iface)
            }
        }
        try {
            cm.registerDefaultNetworkCallback(callback)
            networkCallback = callback
        } catch (_: Exception) {
            // 注册失败不致命，只是失去自动恢复能力
        }
    }

    /** 主动停止：拆隧道 + 退前台 + 结束服务 + 状态归零。 */
    private fun stopVpn() {
        teardown()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        VpnStateStore.idle()
    }

    /** 只拆资源，不结束服务。换节点 / 网络重连时复用。 */
    private fun teardown() {
        networkCallback?.let { cb ->
            try {
                getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(cb)
            } catch (_: Exception) {
                // 忽略
            }
        }
        networkCallback = null
        CoreBridge.stopCore()
        cleanupTun()
        currentNode = null
        lastInterface = null
    }

    private fun cleanupTun() {
        try {
            tunFd?.close()
        } catch (_: Exception) {
            // 忽略
        }
        tunFd = null
    }

    private fun fail(message: String) {
        updateNotification(message)
        VpnStateStore.set(VpnState.Failed(message))
        teardown()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() {
        // 用户在系统里撤销 VPN 授权：必须明确告诉界面"被撤销了"，
        // 而不是静默变成未连接，否则用户会以为是自己点错了。
        stopVpn()
        VpnStateStore.set(VpnState.Failed("VPN 授权已被系统撤销"))
        super.onRevoke()
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }

    private fun activeInterfaceName(): String? {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return null
        val network = cm.activeNetwork ?: return null
        return cm.getLinkProperties(network)?.interfaceName
    }

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java)
            ?.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun buildNotification(text: String): Notification {
        val channelId = CHANNEL_ID
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "VPN 状态",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
        return Notification.Builder(this, channelId)
            .setContentTitle("NodePick 节点优选")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_tile)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "nodepick_vpn"
        private const val NOTIFICATION_ID = 1
        private const val MTU = 1500
        const val ACTION_STOP = "io.github.bob0098.nodepick.STOP"
        const val ACTION_RESTART = "io.github.bob0098.nodepick.RESTART"
        const val EXTRA_NODE_URI = "io.github.bob0098.nodepick.NODE_URI"

        fun start(context: Context, nodeUri: String) {
            dispatch(context, Intent(context, NodePickVpnService::class.java).putExtra(EXTRA_NODE_URI, nodeUri))
        }

        /** 使用上次选中的节点启动；没有选中节点时进入服务后给出明确提示，而不是静默失败。 */
        fun start(context: Context) {
            start(context, NodeSelectionStore.currentUri(context).orEmpty())
        }

        /** 换节点：服务内部拆旧隧道再用新 URI 重建，避免 stop 与 start 的竞态。 */
        fun restart(context: Context, nodeUri: String) {
            dispatch(
                context,
                Intent(context, NodePickVpnService::class.java)
                    .setAction(ACTION_RESTART)
                    .putExtra(EXTRA_NODE_URI, nodeUri)
            )
        }

        fun stop(context: Context) {
            dispatch(
                context,
                Intent(context, NodePickVpnService::class.java).setAction(ACTION_STOP)
            )
        }

        /**
         * Android 8+ 必须用 startForegroundService，否则服务内 startForeground 会抛异常。
         * 这里不做版本分支的"兼容写法"，而是直接按版本分流——两者语义不同，不能混用。
         */
        private fun dispatch(context: Context, intent: Intent) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
