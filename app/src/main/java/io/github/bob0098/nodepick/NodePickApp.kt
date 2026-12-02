package io.github.bob0098.nodepick

import android.app.Application
import io.github.bob0098.nodepick.core.CoreBridge

/** 应用入口：进程启动时准备核心资产（运行时覆盖 AAR 内置 dat，见 CoreBridge）。 */
class NodePickApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CoreBridge.prepareAssets(this)
    }
}
