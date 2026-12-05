package com.mallocgfw.app.xray

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.core.content.ContextCompat
import com.mallocgfw.app.model.ConnectionStatus
import com.mallocgfw.app.model.ServerNode
import java.net.Socket

object VpnServiceController {
    fun isRunning(): Boolean {
        if (XrayVpnService.isRunning()) return true
        return VpnRuntimeStore.snapshot.value.status != ConnectionStatus.Disconnected
    }

    fun protectSocket(socket: Socket): Boolean {
        return if (XrayVpnService.isRunning()) XrayVpnService.protectSocket(socket) else false
    }

    fun isActuallyRunning(context: Context): Boolean {
        if (XrayVpnService.isRunning()) return true
        val systemVpnActive = runCatching {
            val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val activeNetwork = connectivityManager.activeNetwork ?: return@runCatching false
            val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return@runCatching false
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        }.getOrDefault(false)
        return systemVpnActive
    }

    /**
     * True when a VPN other than ours is the active network. Android allows
     * only one VPN at a time, so establishing ours would tear the other one
     * down — automatic connects and reconnects must check this first and
     * stand down. When our own service runs, the active network IS ours and
     * this is false. A manual connect (the user tapped) always overrides it.
     */
    fun isAnotherVpnActive(context: Context): Boolean {
        if (XrayVpnService.isRunning()) return false
        return isSystemVpnNetworkActive(context)
    }

    /** Raw check: the active network is a VPN tunnel, whoever owns it. */
    fun isSystemVpnNetworkActive(context: Context): Boolean = runCatching {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNetwork = connectivityManager.activeNetwork ?: return@runCatching false
        val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return@runCatching false
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }.getOrDefault(false)

    /**
     * [automatic]: not started by the user tapping something. Automatic
     * connects stand down at [XrayVpnService.beginConnect] when another
     * app's VPN owns the slot; manual connects always go through.
     */
    fun start(context: Context, server: ServerNode, automatic: Boolean = false, settingsChange: Boolean = false) {
        ContextCompat.startForegroundService(
            context,
            connectIntent(context, server, automatic, settingsChange),
        )
    }

    fun connectIntent(context: Context, server: ServerNode, automatic: Boolean = false, settingsChange: Boolean = false): Intent {
        return XrayVpnService.connectIntent(context, server.id, automatic, settingsChange)
    }

    /** The user turning the VPN off; refused in lockdown mode (see [manualDisconnectBlocked]). */
    fun disconnect(context: Context) {
        context.startService(XrayVpnService.disconnectIntent(context))
    }

    /** The first half of the app's own reconnect (disconnect, then connect). */
    fun disconnectForReconnect(context: Context) {
        disconnectInternal(context)
    }

    /**
     * The app's own disconnect, not the user's: a reconnect's first half, or
     * the node the VPN ran on was removed and no usable one is left. Allowed
     * in lockdown mode.
     */
    fun disconnectInternal(context: Context) {
        context.startService(XrayVpnService.disconnectIntent(context, internal = true))
    }

    fun manualDisconnectBlocked(): Boolean = XrayVpnService.manualDisconnectBlocked()

    fun lockdownDisconnectMessage(): String = XrayVpnService.lockdownDisconnectMessage()

    /** Measures the speed again in the running VPN; does nothing when it isn't running. */
    @Suppress("UNUSED_PARAMETER")
    fun refreshSpeedMeasurement(context: Context) {
        XrayVpnService.requestSpeedRefresh()
    }
}
