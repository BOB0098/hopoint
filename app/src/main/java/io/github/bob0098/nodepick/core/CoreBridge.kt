package io.github.bob0098.nodepick.core

import android.content.Context
import android.util.Log
import go.Seq
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import java.io.File
import java.util.UUID

/**
 * 壳层与 Xray 核心（AndroidLibXrayLite / libv2ray v26.11.9）之间的唯一桥。
 *
 * 实测确认的 API（见 /tmp 解包的 libv2ray-sources.jar）：
 * - Libv2ray.initCoreEnv(envPath, xudpKey)
 * - Libv2ray.newCoreController(handler) → CoreController
 * - CoreController.startLoop(configJson, tunFd)
 * - CoreController.stopLoop()
 * - CoreController.measureDelay(url)            已连接时测隧道延迟
 * - Libv2ray.measureOutboundDelay(config, url)  未连接时测单节点真实延迟
 *
 * 架构：走 Xray **原生 TUN**（tunFd 直接交给核心），不使用 hev-socks5-tunnel。
 * 依据：Xray-core 的 proxy/tun 在 Android 上直接读环境变量 xray.tun.fd 接管 TUN；
 * hev 的 AAR 声明 minSdk=29，与项目 minSdk=24 冲突（已实测清单合并失败）。
 */
object CoreBridge {

    private const val TAG = "NodePickCore"
    const val ASSET_DIR_NAME = "geo"
    private const val PREFS = "nodepick_core"
    private const val KEY_XUDP = "xudp_base_key"

    @Volatile
    var assetDir: File? = null
        private set

    @Volatile
    private var controller: CoreController? = null

    @Volatile
    var isRunning: Boolean = false
        private set

    private val initLock = Any()
    private var initialized = false

    /**
     * 初始化核心环境（幂等）。必须在任何 startLoop / measureOutboundDelay 之前调用。
     *
     * @return 是否可用。false 表示 so 未加载或初始化失败，调用方应降级而不是崩溃。
     */
    fun ensureInit(context: Context): Boolean {
        if (initialized) return true
        synchronized(initLock) {
            if (initialized) return true
            return try {
                // gobind 需要 Context 才能读取 APK assets
                Seq.setContext(context.applicationContext)
                val dir = prepareAssets(context)
                Libv2ray.initCoreEnv(dir.absolutePath, xudpBaseKey(context))
                initialized = true
                Log.i(TAG, "core env initialized, asset=${dir.absolutePath}")
                true
            } catch (t: Throwable) {
                Log.e(TAG, "core env init failed", t)
                false
            }
        }
    }

    /**
     * 准备资产目录。
     *
     * 运行时覆盖方案：Xray 的 asset 读取逻辑是"先读 xray.location.asset 指向的真实文件，
     * 不存在才回退 APK 内置 assets"（见 AndroidLibXrayLite 的 libv2ray_assets.go）。
     * 因此把 v2fly dlc.dat 放进本目录即可盖住 AAR 内置的 Loyalsoldier 数据。
     */
    fun prepareAssets(context: Context): File {
        val dir = File(context.filesDir, ASSET_DIR_NAME).apply { mkdirs() }
        assetDir = dir
        return dir
    }

    /**
     * 启动核心。
     *
     * @param tunFd TUN 文件描述符；0 表示不接管 TUN（仅 SOCKS 模式）
     * @return 核心是否真的在运行（以 isRunning 为准，不以 startLoop 是否抛异常为准）
     */
    fun startCore(configJson: String, tunFd: Int): Boolean {
        if (isRunning) {
            Log.w(TAG, "core already running")
            return true
        }
        return try {
            val c = controller ?: Libv2ray.newCoreController(callbackHandler).also {
                controller = it
            }
            c.startLoop(configJson, tunFd)
            isRunning = c.isRunning
            Log.i(TAG, "core started, running=$isRunning, tunFd=$tunFd")
            isRunning
        } catch (t: Throwable) {
            Log.e(TAG, "startLoop failed", t)
            isRunning = false
            false
        }
    }

    fun stopCore() {
        try {
            controller?.takeIf { it.isRunning }?.stopLoop()
        } catch (t: Throwable) {
            Log.e(TAG, "stopLoop failed", t)
        } finally {
            isRunning = false
        }
    }

    /**
     * 当前隧道延迟（仅在已连接时有效）。失败返回 -1。
     * 注意：这是"经当前隧道访问 URL"的延迟，不是 TCPing。
     */
    fun measureCurrentDelay(url: String): Long =
        try {
            controller?.takeIf { it.isRunning }?.measureDelay(url) ?: -1L
        } catch (t: Throwable) {
            Log.w(TAG, "measureDelay failed: ${t.message}")
            -1L
        }

    /**
     * 单节点真实延迟（不需要已连接、不需要 VPN 权限）。失败返回 -1。
     *
     * 内部会临时起一个 Xray 实例、走该 outbound 发一次 HTTP 请求再销毁。
     * 注意：这是阻塞调用，必须在 IO 线程执行；并发过高会互相拖慢（native 层共享资源）。
     */
    fun measureOutboundDelay(configJson: String, url: String): Long =
        try {
            Libv2ray.measureOutboundDelay(configJson, url)
        } catch (t: Throwable) {
            Log.w(TAG, "measureOutboundDelay failed: ${t.message}")
            -1L
        }

    /** 核心版本，用于诊断与"关于"页面。 */
    fun version(): String =
        try {
            Libv2ray.checkVersionX()
        } catch (t: Throwable) {
            "unknown"
        }

    // —— 内部 ——

    private val callbackHandler = object : CoreCallbackHandler {
        override fun onEmitStatus(p0: Long, p1: String?): Long {
            if (p1 != null && p1.isNotBlank()) Log.d(TAG, p1)
            return 0L
        }

        override fun shutdown(): Long {
            isRunning = false
            return 0L
        }

        override fun startup(): Long {
            isRunning = true
            return 0L
        }
    }

    /**
     * XUDP 基础密钥：本机生成一次随机值并持久化。
     * 不使用 ANDROID_ID 等系统标识，避免引入可关联设备的稳定 ID。
     */
    private fun xudpBaseKey(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.getString(KEY_XUDP, null)?.let { return it }
        val generated = UUID.randomUUID().toString().replace("-", "")
        prefs.edit().putString(KEY_XUDP, generated).apply()
        return generated
    }
}
