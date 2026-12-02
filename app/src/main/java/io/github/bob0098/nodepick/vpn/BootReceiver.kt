package io.github.bob0098.nodepick.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 开机自启（MVP 功能表 M7）：设置开关开启且上次处于连接状态时，恢复 VPN。骨架占位。 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        // TODO(M7): 读 DataStore 开关与上次状态；满足条件时 NodePickVpnService.start(context)
        // 注意：开机时若 VPN 未授权，系统会拦下，需在主界面引导重新授权。
    }
}
