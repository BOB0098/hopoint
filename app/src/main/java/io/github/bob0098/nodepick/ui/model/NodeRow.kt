package io.github.bob0098.nodepick.ui.model

import io.github.bob0098.nodepick.domain.model.QualityLevel
import io.github.bob0098.nodepick.domain.ranking.RankSection
import io.github.bob0098.nodepick.domain.ranking.RankedNode
import io.github.bob0098.nodepick.domain.ranking.RankedSection
import io.github.bob0098.nodepick.domain.ranking.RegionalRecommendation
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 节点行上"这条结论是从哪来的"。
 *
 * 这个字段是任务书 §3 三层检测在界面上的唯一体现，**不允许省略**：
 * 用户看到"通过"时必须能分辨是"你手机上真连过"还是"一台海外机器 ping 得通"。
 */
enum class NodeBadge(val label: String) {
    /** 本机有实测样本。 */
    LOCAL("本机实测"),

    /** 只有海外基础检测结果。 */
    PROBE("海外探测"),

    /** 没有任何数据。 */
    NONE("无数据")
}

/**
 * 列表项的展示模型。
 *
 * 刻意**不含 rawUri / address / uuid**：界面层与状态快照都不该持有连接凭据，
 * 否则一次崩溃日志或一张截图就可能把节点送人。选中节点只需要 nodeId，
 * 真正的 URI 由 ViewModel 在连接那一刻从数据库取。
 */
data class NodeRow(
    val nodeId: String,
    val name: String,
    val protocolLabel: String,
    val regionLabel: String,
    val statusText: String,
    val metaText: String,
    val badge: NodeBadge,
    val latencyText: String?,
    val level: QualityLevel?,
    val selected: Boolean
)

/** 一个分区在界面上的样子。 */
data class SectionUi(
    val section: RankSection,
    val title: String,
    val hint: String,
    val rows: List<NodeRow>,
    val total: Int
) {
    val isEmpty: Boolean get() = rows.isEmpty()
}

/**
 * 节点行构造。纯函数，全部可单测——"什么情况下显示什么字"是这套质量体系里
 * 最容易被随手改坏、又最容易被用户当真的部分。
 */
object NodeRowFactory {

    fun build(ranked: RankedNode, selectedNodeId: String?): NodeRow {
        val node = ranked.node
        val local = ranked.localScore
        val level = local?.level

        val status = when {
            // 只有本机等级是正向时，才敢说"验证通过 / 稳定"。
            local != null && level != null && level.isPositive -> level.label
            // 有样本但没通过：说清失败次数，比一句"不可用"更有信息量。
            local != null && local.sampleCount > 0 -> "本机 ${local.sampleCount} 次未通过"
            ranked.probeOk == true -> "海外探测通过 · 本机未测"
            ranked.probeOk == false -> "海外探测未通过 · 本机未测"
            else -> "尚未检测"
        }

        val badge = when {
            local != null && local.sampleCount > 0 -> NodeBadge.LOCAL
            ranked.probeOk != null -> NodeBadge.PROBE
            else -> NodeBadge.NONE
        }

        return NodeRow(
            nodeId = node.nodeId,
            name = node.name.ifBlank { "${node.address}:${node.port}" },
            protocolLabel = protocolLabel(node.protocol),
            regionLabel = node.region,
            statusText = status,
            metaText = buildString {
                append(protocolLabel(node.protocol))
                append(" · ")
                append(node.region)
                if (local != null && local.sampleCount > 0) {
                    append(" · ")
                    append(local.sampleCount)
                    append(" 样本")
                }
            },
            badge = badge,
            latencyText = UiFormat.latency(local?.meanLatencyMs),
            level = level,
            selected = node.nodeId == selectedNodeId
        )
    }

    fun buildSection(section: RankedSection, selectedNodeId: String?): SectionUi = SectionUi(
        section = section.section,
        title = section.section.title,
        hint = hintOf(section.section),
        rows = section.nodes.map { build(it, selectedNodeId) },
        total = section.size
    )

    /**
     * 分区说明。每一句都在纠正一种典型误读：
     * "海外通过 ≠ 国内能用"、"没测过 ≠ 不能用"、"海外没过 ≠ 不能用"。
     */
    fun hintOf(section: RankSection): String = when (section) {
        RankSection.LOCAL_BEST -> "这台手机上真实连通过的节点，优先使用"
        RankSection.PROBE_CANDIDATE -> "海外探测点连得上，尚未在本机验证"
        RankSection.UNTESTED -> "没有检测数据，不代表不可用"
        RankSection.PROBE_FAILED -> "海外探测未通过，不代表国内不可用"
        RankSection.LOCAL_FAILED -> "本机多次失败，通常可以放弃"
    }

    /** 协议名统一大小写，避免 VMESS / vmess / Vmess 三种写法混在列表里。 */
    fun protocolLabel(raw: String): String = when (raw.lowercase(Locale.US)) {
        "vmess" -> "VMess"
        "vless" -> "VLESS"
        "ss", "shadowsocks" -> "SS"
        "trojan" -> "Trojan"
        "socks5", "socks" -> "SOCKS5"
        "hysteria2", "hy2" -> "Hysteria2"
        else -> raw.uppercase(Locale.US)
    }
}

/**
 * 国内口碑榜的一行。
 *
 * 只收"已经有国内样本、且达到推荐等级"的节点——没有国内数据的节点**不会**出现在这里，
 * 哪怕它在海外探测里全绿。缺失就是缺失，不拿别的体系补位。
 */
data class DomesticRow(
    val nodeId: String,
    val name: String,
    val metaText: String,
    val levelLabel: String,
    val evidenceText: String,
    val scoreText: String?,
    val latencyText: String?
)

object DomesticRowFactory {

    fun build(ranked: RegionalRecommendation.Ranked): DomesticRow {
        val node = ranked.node
        val score = ranked.score
        return DomesticRow(
            nodeId = node.nodeId,
            name = node.name.ifBlank { "${node.address}:${node.port}" },
            metaText = "${NodeRowFactory.protocolLabel(node.protocol)} · ${node.region}",
            levelLabel = score.level.label,
            evidenceText = "${score.sampleCount} 样本 · ${score.uniqueUserCount} 位用户 · " +
                "覆盖 ${score.periodCount} 天",
            scoreText = score.score?.let { String.format(Locale.US, "%.2f", it) },
            latencyText = UiFormat.latency(score.meanLatencyMs)
        )
    }
}

/** 数值格式化。null 一律显示"—"，绝不显示 0 —— 0 ms 会被读成"极快"。 */object UiFormat {

    fun latency(ms: Double?): String? = when {
        ms == null -> null
        ms < 1.0 -> "<1 ms"
        ms < 1_000.0 -> "${ms.roundToInt()} ms"
        else -> String.format(Locale.US, "%.1f s", ms / 1_000.0)
    }

    fun speed(bytesPerSecond: Double?): String? = when {
        bytesPerSecond == null -> null
        bytesPerSecond < 1_024.0 -> "${bytesPerSecond.roundToInt()} B/s"
        bytesPerSecond < 1_048_576.0 -> "${(bytesPerSecond / 1_024.0).roundToInt()} KB/s"
        else -> String.format(Locale.US, "%.1f MB/s", bytesPerSecond / 1_048_576.0)
    }

    /** 相对时间，用于"上次更新"。超过 30 天按日期显示，避免出现"63 天前"这种没意义的数字。 */
    fun relativeTime(atMillis: Long, now: Long): String {
        if (atMillis <= 0L) return "从未"
        val delta = now - atMillis
        if (delta < 0) return "刚刚"
        val minute = 60_000L
        val hour = 60 * minute
        val day = 24 * hour
        return when {
            delta < minute -> "刚刚"
            delta < hour -> "${delta / minute} 分钟前"
            delta < day -> "${delta / hour} 小时前"
            delta < 30 * day -> "${delta / day} 天前"
            else -> String.format(Locale.US, "%tF", atMillis)
        }
    }
}
