package io.github.bob0098.nodepick.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import io.github.bob0098.nodepick.R
import io.github.bob0098.nodepick.core.CoreBridge

/**
 * VPN 服务骨架（结构参考 AOSP ToyVPN 的公开思路自写，不含任何 GPL 代码）。
 * 通路：Builder 建 TUN → fd 交 hev-socks5-tunnel → 转 Xray SOCKS 入站 → CoreBridge 启动核心。
 * 通知栏显示实时速率（MVP M8）在联调阶段接核心统计。
 */
class NodePickVpnService : VpnService() {

    private var tunFd: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopVpn()
            else -> startVpn()
        }
        return START_STICKY
    }

    private fun startVpn() {
        startForeground(NOTIFICATION_ID, buildNotification("NodePick 已连接（骨架）"))
        val builder = Builder()
            .setSession("NodePick")
            .addAddress("10.10.0.2", 32)
            .addRoute("0.0.0.0", 0)
            .addDnsServer("1.1.1.1")
            .setMtu(1500)
        // TODO(M5): 分应用代理（allow/disallow 名单 + Bypass Mode）、绕过局域网路由
        tunFd = builder.establish()
        // TODO(联调): tunFd 交 hev-socks5-tunnel 启动转发；CoreBridge.startCore(当前节点配置)
    }

    private fun stopVpn() {
        CoreBridge.stopCore()
        tunFd?.close()
        tunFd = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() {
        stopVpn()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }

    private fun buildNotification(text: String): Notification {
        val channelId = "nodepick_vpn"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "VPN 状态", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
        return Notification.Builder(this, channelId)
            .setContentTitle("NodePick 节点优选")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_tile)
            .build()
    }

    companion object {
        private const val NOTIFICATION_ID = 1
        const val ACTION_STOP = "io.github.bob0098.nodepick.STOP"

        fun start(context: Context) {
            context.startService(Intent(context, NodePickVpnService::class.java))
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, NodePickVpnService::class.java).setAction(ACTION_STOP)
            )
        }
    }
}
