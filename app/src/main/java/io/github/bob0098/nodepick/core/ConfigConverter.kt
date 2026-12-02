package io.github.bob0098.nodepick.core

import io.github.bob0098.nodepick.data.ProxyNode

/**
 * URI → Xray JSON 转换层（MVP 功能表 M9）。
 * 要求：VLESS Reality / Vision、VMess WS、SS、Trojan、Socks5 的 transport 参数逐项完整；
 * 用 BOB0098/nodes 的节点样本做回归测试。骨架占位，逐协议实现。
 */
object ConfigConverter {

    fun toXrayJson(node: ProxyNode, socksPort: Int): String {
        // TODO(M9): 按 node.protocol 分发到各协议的 outbound 构造器，拼完整配置
        // （inbounds: socks/http；outbounds: 节点 + direct + block；routing: dlc.dat 规则 + 自维护预设）
        throw NotImplementedError("骨架占位：${node.protocol} 转换待实现")
    }
}
