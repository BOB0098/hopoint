package io.github.bob0098.nodepick.ui.state

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * VPN 的真实状态。
 *
 * 之所以要有这一层，而不是在界面里 `var connected by remember`：
 * 服务的生命周期由系统决定（可能被回收、可能被用户在系统设置里撤销授权、可能核心崩溃退出），
 * 界面上的局部布尔值只记得"我点过按钮"，不记得"服务现在到底在不在跑"。
 * 那会导致最坏的一种误导：界面显示"已连接"，实际流量根本没走代理。
 */
sealed interface VpnState {

    /** 未连接，也没有正在进行的连接动作。 */
    data object Idle : VpnState

    /** 已收到启动指令，正在初始化核心 / 建立 TUN。 */
    data class Connecting(val nodeName: String?) : VpnState

    /** 隧道已建立且核心在运行。 */
    data class Connected(val nodeName: String, val sinceMillis: Long) : VpnState

    /** 启动失败或运行中异常退出，[reason] 是给人看的原因，不是错误码。 */
    data class Failed(val reason: String) : VpnState

    val isConnected: Boolean get() = this is Connected
    val isBusy: Boolean get() = this is Connecting
}

/**
 * 进程内状态单例。
 *
 * 服务与界面同进程（清单里没有为服务声明 `android:process`），所以用内存状态即可，
 * 不需要 Binder、不需要广播、不需要绑定服务。进程被杀后状态自然回到 [VpnState.Idle]，
 * 这恰好符合事实——服务也一起没了。
 */
object VpnStateStore {

    private val _state = MutableStateFlow<VpnState>(VpnState.Idle)
    val state: StateFlow<VpnState> = _state.asStateFlow()

    fun set(value: VpnState) {
        _state.value = value
    }

    fun idle() {
        _state.value = VpnState.Idle
    }
}
