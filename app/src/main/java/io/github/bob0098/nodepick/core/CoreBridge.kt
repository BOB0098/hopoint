package io.github.bob0098.nodepick.core

import android.content.Context
import java.io.File

/**
 * 壳层与 Xray 核心（AndroidLibXrayLite / libv2ray）之间的唯一桥。
 *
 * 路由数据运行时覆盖（2026-12-02 复核定的方案）：
 * 官方 libv2ray.aar v26.11.9 内置了从 Loyalsoldier 拉取的 geoip.dat / geosite.dat
 * （已解包实证，见 docs/AAR核查记录.md），与本项目“禁用 Loyalsoldier 数据”的立场冲突。
 * 做法：壳层自带 v2fly dlc.dat（MIT）放进 filesDir/geo，初始化核心时把资产目录
 * 指向该目录（XRAY_LOCATION_ASSET / libv2ray 的 asset path），使 AAR 内置 dat 不被加载。
 * MVP 联调验收：验证路由实际读取的是本目录文件；失败则改自编译 AAR。
 */
object CoreBridge {

    const val ASSET_DIR_NAME = "geo"

    @Volatile
    var assetDir: File? = null
        private set

    /** 把壳层自带的 dlc.dat 等资产准备到 filesDir，返回资产目录。 */
    fun prepareAssets(context: Context): File {
        val dir = File(context.filesDir, ASSET_DIR_NAME).apply { mkdirs() }
        // TODO(资产): 将 assets/geo/dlc.dat（v2fly domain-list-community, MIT）拷入 dir；
        // geoip 只保留 cn+private（自生成并署名 MaxMind，或自维护清单）。
        assetDir = dir
        return dir
    }

    /**
     * TODO(核心接线): 用 libv2ray API 初始化并启动核心：
     * - 初始化时传入 assetDir 作为资产路径（覆盖 AAR 内置 dat）
     * - 由 ConfigConverter 生成的 Xray JSON 启动；TUN fd 经 hev-socks5-tunnel 转 SOCKS 入站
     * - observatory + balancer 编排实现自动选优/故障切换（MVP M4，自建）
     */
    fun startCore(configJson: String): Boolean = false // 骨架占位，未接线时返回 false

    fun stopCore() {
        // TODO(核心接线): 停止核心并释放 TUN
    }
}
