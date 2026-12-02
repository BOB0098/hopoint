package io.github.bob0098.nodepick.speedtest

import io.github.bob0098.nodepick.data.ProxyNode

/**
 * 真实延迟批量测速（MVP 功能表 M3）。
 * 要求：200 节点批量真实延迟可完成、可按延迟排序、失效过滤；
 * 测速 URL / 并发数可配（对标 v2rayNG 已核实的做法），TCPing 作为辅助。
 * 实现路径：经核心对每个 outbound 做 URL 延迟测试（骨架占位）。
 */
class DelayTester(
    private val concurrency: Int = 8,
    private val testUrl: String = "https://www.gstatic.com/generate_204"
) {
    suspend fun testAll(nodes: List<ProxyNode>): List<ProxyNode> {
        // TODO(M3): 并发调度 + 结果回填 delayMs + 失效标记
        return nodes
    }
}
