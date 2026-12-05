package com.mallocgfw.app.xray

import android.content.Context
import android.net.VpnService
import com.mallocgfw.app.core.AppController
import com.mallocgfw.app.wifi.WifiAccess
import com.mallocgfw.app.wifi.WifiRules
import com.mallocgfw.app.wifi.WifiRulesConfig

/**
 * Boot/update-only auto-connect (v2rayNG / Throne mode — the peer consensus).
 *
 * The trigger is BOOT_COMPLETED / MY_PACKAGE_REPLACED, delivered to the
 * already-registered [com.mallocgfw.app.wifi.WifiRuleBootReceiver]; opening
 * the app never starts a connection. The setting stays default-on
 * ([com.mallocgfw.app.model.AppSettings.autoConnectOnLaunch], default true)
 * and [com.mallocgfw.app.model.AppSettings.resumeConnectionOnLaunch] still
 * records "the user was connected and never tapped disconnect", so the boot
 * path only restores a line the user had running.
 *
 * Order inside [maybeAutoConnect] (each step copies one peer, see
 * PEER-RESEARCH-VPN-CONFLICT.md §8):
 * 1. Adopt (FlClash `_restoreStatus` / Hiddify `isAlreadyRunning`): our own
 *    service already running — nothing to start; the UI re-binds to it via
 *    [VpnRuntimeStore] when opened. [VpnServiceController.isRunning] is the
 *    in-process instance-or-snapshot check; the system TRANSPORT_VPN state
 *    is consulted by the guard in step 3, which is why the old on-open
 *    effect (which only used `isRunning()`) could not see another VPN.
 * 2. VPN permission: without it `establish()` would fail; the user must
 *    connect once manually first (same rule as `AppController.connect`).
 * 3. Guard (Hopoint-only — no peer has it): another app owns the slot, so
 *    stand down and log it. No retry loop: the next trigger is the next
 *    boot / update. A manual tap still connects and overrides the guard.
 * 4. Home Wi-Fi (T1-2): the Wi-Fi rule wants the proxy OFF on a home
 *    network, so auto-connect must not fire while already there —
 *    connecting would be undone ~3s later when the watcher settles
 *    (boot, where lastZone was cleared) or left on forever (update,
 *    where lastZone is not cleared and the watcher sees Home -> Home ->
 *    None). Only a positively-identified home SSID skips; an unreadable
 *    name does not skip — the watcher sorts it out.
 */
object VpnBootAutoConnect {
    private const val TAG = "VpnBootAutoConnect"

    fun maybeAutoConnect(context: Context) {
        val state = runCatching { AppController.load(context) }.getOrNull() ?: return
        val settings = state.settings
        if (!settings.autoConnectOnLaunch || !settings.resumeConnectionOnLaunch) return
        val server = state.servers.firstOrNull { it.id == settings.lastConnectedServerId } ?: return
        // 1. Adopt: our own service already running — do not start a new one.
        if (VpnServiceController.isRunning()) {
            AppLogManager.append(context, TAG, "开机自动连接：自家 VPN 已在运行，沿用。")
            return
        }
        // 2. No VPN permission yet — nothing to establish with.
        if (VpnService.prepare(context) != null) {
            AppLogManager.append(context, TAG, "开机自动连接：未授予 VPN 权限，跳过。")
            return
        }
        // 3. Another app's VPN owns the slot — stand down, don't fight it.
        if (VpnServiceController.isAnotherVpnActive(context)) {
            AppLogManager.append(context, TAG, "开机自动连接：检测到已有 VPN 在运行，跳过。")
            return
        }
        // 4. Already on a home Wi-Fi network — the Wi-Fi rule wants the
        // proxy OFF there, so don't connect; the watcher confirms once it
        // settles (and on update there is no lastZone reset to save us).
        if (shouldSkipForHomeWifi(WifiRules.load(context), WifiAccess.currentWifiName(context))) {
            AppLogManager.append(context, TAG, "开机自动连接：当前在家用 Wi-Fi，按 Wi-Fi 规则不连接。")
            return
        }
        AppLogManager.append(context, TAG, "开机自动连接：正在连接 ${server.name}。")
        runCatching { VpnServiceController.start(context, server, automatic = true) }
            .onFailure { AppLogManager.append(context, TAG, "开机自动连接：启动失败：${it.message}") }
    }

    /**
     * T1-2: pure decision for the Home skip. Only a positively-identified
     * home SSID skips; an unreadable name (null) or disabled rules never
     * skip — the watcher sorts those out once it settles.
     */
    internal fun shouldSkipForHomeWifi(rules: WifiRulesConfig, currentWifiName: String?): Boolean =
        rules.enabled && currentWifiName != null && currentWifiName in rules.homeNetworks
}
