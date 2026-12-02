package io.github.bob0098.nodepick.subscription

import io.github.bob0098.nodepick.core.CanonicalNode
import io.github.bob0098.nodepick.core.CanonicalNodeParser
import io.github.bob0098.nodepick.data.db.NodeEntity
import io.github.bob0098.nodepick.data.NodeRegionGuesser

/** 单源导入结果。任何一个数字都能在 UI 上解释"为什么节点少了"。 */
data class SourceImportResult(
    val sourceId: String,
    val sourceName: String,
    val fetched: Boolean,
    /** 解码出的候选链接数（未去重）。 */
    val lineCount: Int,
    /** 解析成功并进入结果集的节点数。 */
    val accepted: Int,
    /** 与前面源/前面行重复而跳过的数量。 */
    val duplicate: Int,
    /** 解析失败的数量（协议不支持或格式残缺）。 */
    val rejected: Int,
    val error: String? = null
)

data class ImportReport(
    val sources: List<SourceImportResult>,
    val nodes: List<NodeEntity>
) {
    val fetchedSources: Int get() = sources.count { it.fetched }
    val acceptedNodes: Int get() = nodes.size
    val duplicateNodes: Int get() = sources.sumOf { it.duplicate }
    val rejectedLines: Int get() = sources.sumOf { it.rejected }

    /** 给日志/UI 用的一行摘要，避免把整份节点列表打进日志。 */
    fun summary(): String =
        "源 ${fetchedSources}/${sources.size} 成功，入库 $acceptedNodes 条，" +
            "去重跳过 $duplicateNodes 条，丢弃 $rejectedLines 条"
}

/**
 * 订阅导入：拉取 → 解码 → 解析 → 去重 → 生成 [NodeEntity]。
 *
 * 三条纪律：
 * 1. **不猜**：解析不出来的链接一律计入 rejected，不生成"看起来能用"的节点。
 * 2. **去重按指纹**：同一节点出现在多个源里只保留一条，指纹即 nodeId。
 * 3. **不写库**：本类只产出实体，落库由 [io.github.bob0098.nodepick.data.NodeRepository] 负责，
 *    这样导入逻辑可以在 JVM 上完整单测（不需要 Room、不需要设备）。
 *
 * @param fetch 单源抓取函数，返回正文或 null（失败）。注入而不是内置 OkHttp，便于测试与替换。
 * @param anonymousIdOf 把 nodeId（指纹）映射为对外匿名 ID。由本机盐派生，跨设备不可关联。
 */
class NodeImporter(
    private val fetch: suspend (String) -> String?,
    private val anonymousIdOf: (String) -> String,
    private val clock: () -> Long = System::currentTimeMillis,
    private val regionOf: (String) -> String = NodeRegionGuesser::guess
) {

    suspend fun import(sources: List<SubscriptionSource>): ImportReport {
        val now = clock()
        val seen = HashSet<String>()
        val nodes = ArrayList<NodeEntity>()
        val results = ArrayList<SourceImportResult>(sources.size)

        for (source in sources) {
            val payload = try {
                fetch(source.url)
            } catch (e: Exception) {
                null
            }

            if (payload == null) {
                results.add(
                    SourceImportResult(
                        sourceId = source.id,
                        sourceName = source.name,
                        fetched = false,
                        lineCount = 0,
                        accepted = 0,
                        duplicate = 0,
                        rejected = 0,
                        error = "抓取失败"
                    )
                )
                continue
            }

            val lines = SubscriptionCodec.decodeLines(payload)
            var accepted = 0
            var duplicate = 0
            var rejected = 0

            for (line in lines) {
                val canonical = CanonicalNodeParser.parse(line)
                if (canonical == null) {
                    rejected++
                    continue
                }
                if (!seen.add(canonical.fingerprint)) {
                    duplicate++
                    continue
                }
                nodes.add(toEntity(canonical, source, now))
                accepted++
            }

            results.add(
                SourceImportResult(
                    sourceId = source.id,
                    sourceName = source.name,
                    fetched = true,
                    lineCount = lines.size,
                    accepted = accepted,
                    duplicate = duplicate,
                    rejected = rejected
                )
            )
        }

        return ImportReport(results, nodes)
    }

    private fun toEntity(node: CanonicalNode, source: SubscriptionSource, now: Long): NodeEntity {
        val nodeId = node.fingerprint
        return NodeEntity(
            nodeId = nodeId,
            anonymousId = anonymousIdOf(nodeId),
            name = node.name.ifBlank { "${node.server}:${node.port}" },
            protocol = node.type,
            address = node.server,
            port = node.port,
            region = regionOf(node.name),
            source = "BUILTIN",
            groupId = source.id,
            rawUri = node.uri,
            firstSeenAt = now,
            lastSeenAt = now,
            enabled = true
        )
    }
}
