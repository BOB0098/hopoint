package io.github.bob0098.nodepick.data

/** 节点与分组的数据模型（骨架）。持久化用 Room/DataStore 在联调阶段接上。 */
data class ProxyNode(
    val id: String,
    val name: String,
    val protocol: String, // vmess / vless / shadowsocks / trojan / socks5 / hysteria2(MVP 不支持，导入时标注)
    val address: String,
    val port: Int,
    val rawUri: String,
    val groupId: String,
    val delayMs: Int = -1 // -1 表示未测/失效待过滤
)

data class NodeGroup(
    val id: String,
    val name: String, // 优选 / 稳定 / 验证通过 / 低延迟 / 高速 / 地区组 / 用户订阅
    val sourceUrl: String,
    val nodeCount: Int = 0,
    val successRate: Double = 0.0, // M10：节点源信息展示（可用数 / 更新时间 / 成功率）
    val updatedAt: Long = 0L
)
