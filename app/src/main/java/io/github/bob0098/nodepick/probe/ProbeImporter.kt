package io.github.bob0098.nodepick.probe

import io.github.bob0098.nodepick.data.db.ProbeResultEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * 海外基础检测结果导入。
 *
 * 数据来源：节点池的 `data/nodecheck.json`（每轮 GitHub Actions 用 mihomo 真握手，
 * 只抽 1,200 条）。它**只有指纹和结果，没有凭据**，所以可以直接拉取。
 *
 * 这张表（probe_results）刻意不含任何分数字段：海外探测结论只能用于候选池初筛，
 * 从结构上就不可能流入国内质量分或本机质量分。这不是"约定"，是表结构保证。
 *
 * 关于 probeRegion：节点池没有发布探测机所在地区（CI runner 位置不固定），
 * 因此统一记为 [DEFAULT_PROBE_REGION] 并**如实标注为未知地域**，
 * 绝不编造一个"美国"或"欧洲"。这直接决定 UI 上只能写"海外探测点结果"，
 * 不能写"美国节点质量"。
 */
object ProbeImporter {

    /** 探测点地域未知（CI 环境）。写成常量而不是空串，是为了让 UI 必须显式处理它。 */
    const val DEFAULT_PROBE_REGION = "OVERSEAS_CI_UNKNOWN"

    /** 探测方式：mihomo 真握手（拿到 204 才算通过），不是 TCP 端口探测。 */
    const val PROBE_METHOD = "PROTOCOL_HANDSHAKE"

    data class Report(
        val probeRegion: String,
        val probeTime: Long,
        /** 文件里的探测条数。 */
        val total: Int,
        /** 能对上本机节点的条数。 */
        val matched: Int,
        /** 匹配上的里面通过的数量。 */
        val success: Int,
        val results: List<ProbeResultEntity>
    ) {
        fun summary(): String =
            "探测记录 $total 条，匹配本机节点 $matched 条（通过 $success 条）"
    }

    /** 抓取或解析失败时的空报告。保留时间戳，便于 UI 显示"上次尝试时间"。 */
    fun empty(fallbackTime: Long): Report =
        Report(DEFAULT_PROBE_REGION, fallbackTime, 0, 0, 0, emptyList())

    /**
     * @param knownNodeIds 本机已有节点的 nodeId 集合（即指纹）。只导入能对上的，
     *                     避免把几万条对不上的记录塞进库里。
     * @param fallbackTime 文件里的时间解析失败时使用。
     */
    fun parse(
        json: String,
        knownNodeIds: Set<String>,
        fallbackTime: Long
    ): Report {
        val root = try {
            Json.parseToJsonElement(json).jsonObject
        } catch (e: Exception) {
            // 池子换格式、被 CDN 注入 HTML、代理返回半截内容……都不该让整轮同步崩掉。
            // 返回空报告 + 明确的总数为 0，让上层显示"本轮无新检测数据"，而不是谎报成功。
            return Report(DEFAULT_PROBE_REGION, fallbackTime, 0, 0, 0, emptyList())
        }
        val updated = root.stringOrNull("updated")
        val probeTime = parseTime(updated) ?: fallbackTime
        val nodes = root["nodes"] as? JsonObject ?: return Report(
            DEFAULT_PROBE_REGION, probeTime, 0, 0, 0, emptyList()
        )

        val results = ArrayList<ProbeResultEntity>(minOf(nodes.size, knownNodeIds.size))
        var success = 0

        for ((fingerprint, element) in nodes) {
            if (fingerprint !in knownNodeIds) continue
            val obj = element as? JsonObject ?: continue
            val ok = obj.primitive("ok")?.booleanOrNull ?: false
            if (ok) success++
            results.add(
                ProbeResultEntity(
                    nodeId = fingerprint,
                    probeRegion = DEFAULT_PROBE_REGION,
                    probeTime = probeTime,
                    probeMethod = PROBE_METHOD,
                    probeLatencyMs = obj.primitive("ms")?.intOrNull,
                    probeSuccess = ok,
                    // 原样保留池子的失败描述（如 "tls:TLS 握手失败"），
                    // 不在这里改写成我们自己的分类——改写会丢信息，也会引入猜测。
                    probeFailureReason = obj.stringOrNull("err")
                )
            )
        }

        return Report(
            probeRegion = DEFAULT_PROBE_REGION,
            probeTime = probeTime,
            total = nodes.size,
            matched = results.size,
            success = success,
            results = results
        )
    }

    private fun JsonObject.stringOrNull(key: String): String? =
        primitive(key)?.contentOrNull?.takeIf { it.isNotBlank() }

    /** 只取标量；遇到对象/数组返回 null，避免 .jsonPrimitive 抛异常把整轮导入打断。 */
    private fun JsonObject.primitive(key: String): JsonPrimitive? = this[key] as? JsonPrimitive

    /** 池子时间格式固定为 `yyyy-MM-dd HH:mm`，时区 Asia/Shanghai（GMT+8）。 */
    internal fun parseTime(text: String?): Long? {
        if (text.isNullOrBlank()) return null
        val pattern = if (text.length <= 16) "yyyy-MM-dd HH:mm" else "yyyy-MM-dd HH:mm:ss"
        return try {
            SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("GMT+8")
                isLenient = false
            }.parse(text)?.time
        } catch (e: Exception) {
            null
        }
    }
}
