package io.github.bob0098.nodepick.speedtest

import io.github.bob0098.nodepick.core.ConfigConverter
import io.github.bob0098.nodepick.core.CoreBridge
import io.github.bob0098.nodepick.core.NodeUriParser
import io.github.bob0098.nodepick.data.ProxyNode
import io.github.bob0098.nodepick.domain.model.FailureType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * 测速结果状态。任务书 §8 明文要求：连接失败与测试超时不得混为一类。
 */
enum class DelayStatus {
    SUCCESS,
    TIMEOUT,
    FAILED
}

/**
 * 单个节点的测速结果。
 *
 * [tcpConnectMs] 与 [proxyLatencyMs] 是两种完全不同的东西：
 * 前者只证明"端口能连上"，后者才证明"代理能出网"。
 * UI 上展示"延迟"必须用后者；前者只能作为诊断信息。
 */
data class DelayResult(
    val nodeId: String,
    val status: DelayStatus,
    val tcpConnectMs: Int?,
    val proxyLatencyMs: Int?,
    val failure: FailureType?
) {
    val isUsable: Boolean get() = status == DelayStatus.SUCCESS && proxyLatencyMs != null

    /** 排序键：可用节点按真实延迟升序，其余一律沉底。 */
    internal val sortKey: Long
        get() = if (isUsable) proxyLatencyMs!!.toLong() else Long.MAX_VALUE
}

/**
 * 真实延迟批量测速（MVP M3）。
 *
 * 三级策略（对照 v2rayNG 的实测实现）：
 * 1. **TCP 预筛**：1 秒超时。连不上直接判失败，不做昂贵的真实测试。
 *    12,007 个节点若每个都起一次核心实例，手机会被拖死，预筛能把绝大多数死节点挡在门外。
 * 2. **真实代理延迟**：`Libv2ray.measureOutboundDelay`，临时起实例走 outbound 发 HTTP。
 * 3. **当前隧道延迟**：已连接时用 `CoreController.measureDelay`（见 [measureCurrent]）。
 *
 * 调用前必须已执行 `CoreBridge.ensureInit(context)`，否则第 2 步会全部失败。
 */
class DelayTester(
    /** 并发数。默认 4：过高会因 native 层共享资源互相拖慢，测出的延迟反而失真。 */
    private val concurrency: Int = 4,
    private val testUrl: String = DEFAULT_TEST_URL,
    /** TCP 预筛超时。 */
    private val tcpTimeoutMs: Int = 1000,
    /** 判定"超时"的耗时阈值（真实测量无法直接拿到超时信号，用耗时近似）。 */
    private val timeoutHeuristicMs: Long = 8_000L,
    /** 核心就绪检查（通常是 `{ CoreBridge.ensureInit(context) }`）。返回 false 时整批判失败。 */
    private val ensureReady: (() -> Boolean)? = null
) {

    init {
        require(concurrency >= 1) { "concurrency must be >= 1" }
        require(testUrl.startsWith("http")) { "testUrl must be an http(s) url" }
    }

    /** 批量测速，返回按延迟升序排列的结果（失败节点在末尾）。 */
    suspend fun testAll(
        nodes: List<ProxyNode>,
        onResult: (DelayResult) -> Unit = {}
    ): List<DelayResult> = coroutineScope {
        if (ensureReady != null && !ensureReady()) {
            // 核心不可用：如实报告失败，绝不返回"看起来测过了"的结果
            return@coroutineScope nodes.map {
                DelayResult(it.id, DelayStatus.FAILED, null, null, FailureType.UNKNOWN)
            }
        }
        val gate = Semaphore(concurrency)
        val results = nodes.map { node ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    testOne(node).also(onResult)
                }
            }
        }.awaitAll()
        sort(results)
    }

    /**
     * 单节点测速。
     *
     * 失败分类规则：
     * - DNS 解析失败 → DNS_FAILURE
     * - 连接被拒 → CONNECTION_REFUSED
     * - 连接超时 → TIMEOUT
     * - 网络上不可达 → UNREACHABLE
     * - TCP 通但代理测不出 → 按耗时区分 TIMEOUT / PROXY_ACCESS_FAILED
     */
    suspend fun testOne(node: ProxyNode): DelayResult {
        if (!ConfigConverter.canConvert(node.rawUri)) {
            return DelayResult(
                nodeId = node.id,
                status = DelayStatus.FAILED,
                tcpConnectMs = null,
                proxyLatencyMs = null,
                failure = if (NodeUriParser.isSupported(node.rawUri)) {
                    FailureType.PROTOCOL_ERROR
                } else {
                    FailureType.UNKNOWN // 不在支持范围（如 Hysteria2），不是节点坏了
                }
            )
        }

        val parsed = NodeUriParser.parse(node.rawUri)
        val address = parsed?.address ?: node.address
        val port = parsed?.port ?: node.port

        // —— 第 1 级：TCP 预筛（只做一次，结果复用）——
        val tcp = tcpProbe(address, port)
        when (tcp) {
            is TcpProbe.Ok -> Unit
            TcpProbe.Timeout -> return fail(node.id, null, FailureType.TIMEOUT, DelayStatus.TIMEOUT)
            TcpProbe.Refused -> return fail(node.id, null, FailureType.CONNECTION_REFUSED)
            TcpProbe.Dns -> return fail(node.id, null, FailureType.DNS_FAILURE)
            TcpProbe.Unreachable -> return fail(node.id, null, FailureType.UNREACHABLE)
        }
        val tcpMs = (tcp as TcpProbe.Ok).elapsedMs

        // —— 第 2 级：真实代理延迟 ——
        val config = try {
            ConfigConverter.toSpeedtestJson(node)
        } catch (t: Throwable) {
            return fail(node.id, tcpMs, FailureType.PROTOCOL_ERROR)
        }

        val start = System.currentTimeMillis()
        val measured = CoreBridge.measureOutboundDelay(config, testUrl)
        val elapsed = System.currentTimeMillis() - start

        return if (measured > 0) {
            DelayResult(
                nodeId = node.id,
                status = DelayStatus.SUCCESS,
                tcpConnectMs = tcpMs,
                proxyLatencyMs = measured.toInt(),
                failure = null
            )
        } else {
            val timedOut = elapsed >= timeoutHeuristicMs
            DelayResult(
                nodeId = node.id,
                status = if (timedOut) DelayStatus.TIMEOUT else DelayStatus.FAILED,
                tcpConnectMs = tcpMs,
                proxyLatencyMs = null,
                failure = if (timedOut) FailureType.TIMEOUT else FailureType.PROXY_ACCESS_FAILED
            )
        }
    }

    /** 当前隧道延迟（仅在 VPN 已连接时可用）。 */
    fun measureCurrent(): Long = CoreBridge.measureCurrentDelay(testUrl)

    /** 排序：可用节点按真实延迟升序，失败/超时一律沉底（不按 0 参与排序）。 */
    fun sort(results: List<DelayResult>): List<DelayResult> =
        results.sortedWith(
            compareBy<DelayResult> { it.sortKey }.thenBy { it.nodeId }
        )

    // —— 内部 ——

    private fun tcpProbe(address: String, port: Int): TcpProbe {
        var socket: Socket? = null
        val start = System.nanoTime()
        return try {
            socket = Socket()
            socket.connect(InetSocketAddress(address, port), tcpTimeoutMs)
            TcpProbe.Ok(((System.nanoTime() - start) / 1_000_000).toInt())
        } catch (e: SocketTimeoutException) {
            TcpProbe.Timeout
        } catch (e: ConnectException) {
            TcpProbe.Refused
        } catch (e: UnknownHostException) {
            TcpProbe.Dns
        } catch (e: Exception) {
            TcpProbe.Unreachable
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
                // 忽略关闭异常
            }
        }
    }

    private fun fail(
        nodeId: String,
        tcpMs: Int?,
        failure: FailureType,
        status: DelayStatus = DelayStatus.FAILED
    ) = DelayResult(nodeId, status, tcpMs, null, failure)

    private sealed class TcpProbe {
        data class Ok(val elapsedMs: Int) : TcpProbe()
        data object Timeout : TcpProbe()
        data object Refused : TcpProbe()
        data object Dns : TcpProbe()
        data object Unreachable : TcpProbe()
    }

    companion object {
        /** 与 FlClash / mihomo 默认一致，返回 204 且体积极小，不浪费流量。 */
        const val DEFAULT_TEST_URL = "https://www.gstatic.com/generate_204"
    }
}
