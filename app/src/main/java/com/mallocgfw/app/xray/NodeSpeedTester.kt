package com.mallocgfw.app.xray

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.mallocgfw.app.core.AppController
import com.mallocgfw.app.model.AppSettings
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.model.SpeedTestServers
import com.mallocgfw.app.model.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Download speed of one node: a real download through the node (and its
 * pre-proxy chain) in the :probe process, which is outside the VPN, so it
 * works connected or not and measures the node rather than the current route.
 *
 * At most [AppSettings.speedTestSizeMb] are downloaded, for at most
 * [DURATION_MS]. Downloads run one at a time — and that is a constraint
 * of the probe core, not just this mutex: libXray's `DownloadSpeed`
 * holds `coreServerMu` for the whole call (`xray-patches/
 * libxray-0002-download-speed.patch`: "it holds the same lock, so probes
 * and downloads take turns"), so concurrent calls would only queue
 * behind that lock in the :probe process and trip the client's 33 s
 * timeout (`LatencyProbeClient.downloadSpeed`: 8 s header + 10 s
 * duration + 15 s slack). A Kotlin Semaphore here would be fake
 * parallelism (S4 as specified assumed the mutex was the bottleneck;
 * it is not — see HIDDIFY-SPEED-B-LOG). Real parallel downloads need
 * a Go-side change to `DownloadSpeed` first; until then the S4 win is
 * the 5 MB default, which makes the serial default round far cheaper.
 *
 * B-F2: every download also runs under the process-wide
 * [SpeedTestArbiter] (see [measure]), so this mutex can only ever queue
 * a download behind the other downloads of the *same* arbiter run —
 * the cross-component unbounded queue the audit found (any entry point
 * piling onto the mutex at any time) is bounded by the arbiter's
 * one-run-at-a-time lease.
 */
object NodeSpeedTester {
    const val DURATION_MS = 10_000L
    const val HEADER_TIMEOUT_SECONDS = 8

    /**
     * T2-4: real per-node wall-clock ceiling — the 8 s header wait plus
     * the 10 s download window. The estimate and the user-facing copy used
     * to say 10 s, which is only the download half; a slow node burns the
     * full 18 s, so a 20-node round was underestimated by ~2.7 min (and a
     * 332-node round by ~44 min).
     */
    const val MAX_SECONDS_PER_NODE = HEADER_TIMEOUT_SECONDS + DURATION_MS / 1000
    private val mutex = Mutex()

    /** Nodes without an Xray outbound (saved by an older build) can't be probed this way. */
    fun supports(context: Context, node: ServerNode): Boolean = probeConfig(context, node) != null

    fun unsupportedMessage(): String = tr(
        "当前版本不支持的协议（TUIC、AnyTLS、Snell 等）无法测速。",
        "Nodes run by the compatibility core (TUIC, AnyTLS, Snell…) can't be download-tested yet.",
        "Узлы ядра совместимости (TUIC, AnyTLS, Snell…) пока нельзя проверить загрузкой.",
    )

    /** The most data one test may use. */
    fun maxBytes(settings: AppSettings): Long = settings.speedTestSizeMb.toLong() * 1024L * 1024L

    /**
     * Bytes per second; throws with a readable message when the test
     * fails. Runs under the [SpeedTestArbiter] slot for [owner]: one
     * speed-test run at a time process-wide, other foreground runs
     * queue, background runs yield. A caller already inside a run (its
     * lease rides the coroutine context, or it owns the active lease)
     * measures directly.
     */
    suspend fun measure(context: Context, node: ServerNode, settings: AppSettings, owner: SpeedTestOwner = SpeedTestOwner.UI): Long {
        SpeedTestArbiter.bindRuntimeStore(context)
        return SpeedTestArbiter.withSlot(owner, ArbiterKind.DOWNLOAD) {
            measureLocked(context, node, settings)
        }!!
    }

    private suspend fun measureLocked(context: Context, node: ServerNode, settings: AppSettings): Long = withContext(Dispatchers.IO) {
        val config = probeConfig(context, node) ?: error(unsupportedMessage())
        val maxBytes = maxBytes(settings)
        val url = SpeedTestServers.url(settings.speedTestServer, maxBytes)
            ?: SpeedTestServers.url(SpeedTestServers.CLOUDFLARE, maxBytes)!!
        val result = mutex.withLock {
            try {
                LatencyProbeClient.downloadSpeed(context, config, url, maxBytes, DURATION_MS, HEADER_TIMEOUT_SECONDS)
            } catch (error: LatencyProbeClient.ProbeUnavailable) {
                error(tr("测速进程无法运行：${error.message}", "The test process couldn't run: ${error.message}", "Процесс проверки не запустился: ${error.message}"))
            }
        }
        result.error?.let { reason ->
            val tidy = reason.replace(Regex("^[A-Za-z]+ \"[^\"]*\": "), "").take(120)
            error(tr("经节点下载失败：$tidy", "Download through the node failed: $tidy", "Загрузка через узел не удалась: $tidy"))
        }
        result.bytesPerSecond.coerceAtLeast(1L)
    }

    /** Whether the phone is on Wi-Fi or another unmetered network (download tests use data). */
    fun onUnmeteredNetwork(context: Context): Boolean = runCatching {
        val connectivity = context.getSystemService(ConnectivityManager::class.java) ?: return@runCatching false
        @Suppress("DEPRECATION")
        connectivity.allNetworks.any { network ->
            val caps = connectivity.getNetworkCapabilities(network) ?: return@any false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                // A phone's hotspot is Wi-Fi too, but metered: go by the flag.
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        }
    }.getOrDefault(false)

    private fun probeConfig(context: Context, node: ServerNode): String? = runCatching {
        XrayConfigFactory.buildProbeOutbounds(node, AppController.load(context).servers)
    }.getOrNull()
}
