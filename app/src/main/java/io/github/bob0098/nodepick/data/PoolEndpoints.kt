package io.github.bob0098.nodepick.data

/**
 * 节点池对外发布的只读端点（公开仓库，不含任何凭据）。
 *
 * 这些地址是**已发布的事实**，不是配置项；改动只能来自节点池仓库本身的变化。
 */
object PoolEndpoints {

    /** 海外基础检测结果（每轮 1,200 条抽样，只含指纹与结果，不含 URI）。 */
    const val NODECHECK = "https://raw.githubusercontent.com/BOB0098/nodes/main/data/nodecheck.json"

    /** 全量脱敏索引（12,007 条，只有名称/协议/地区/地址）。当前未使用，留给阶段 4 做"未在订阅中出现的节点"展示。 */
    const val NODES_INDEX = "https://raw.githubusercontent.com/BOB0098/nodes/main/data/nodes.json"

    /**
     * 地区质量聚合（按 用户地区 × 节点 的统计值，不含逐条样本）。
     *
     * **截至本阶段，这个文件尚未发布。** 抓取失败会按"无数据"处理，
     * 国内分保持 INSUFFICIENT —— 这是当前的真实状态，不是缺陷。
     * 服务端设计见 docs/反馈后端设计与API契约.md。
     */
    const val CROWD_AGGREGATE =
        "https://raw.githubusercontent.com/BOB0098/nodes/main/data/quality_aggregate.json"
}
