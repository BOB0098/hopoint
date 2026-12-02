package io.github.bob0098.nodepick.crowd

import io.github.bob0098.nodepick.domain.model.Region
import io.github.bob0098.nodepick.domain.quality.AggregateStat
import io.github.bob0098.nodepick.domain.quality.CrowdAggregate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

/**
 * 解析服务端下发的地区质量聚合文件。
 *
 * 设计立场：**宁可丢弃，不可猜补。**
 * - 地区名不认识 → 丢弃整块，并报告是哪个字符串
 * - 统计值自相矛盾（ok > n / users > n / 负数）→ 丢弃该节点
 * - schema 不是 1 → 整份拒收（未来格式变了，旧客户端不该按旧规则解读）
 *
 * 这个文件在服务端上线前不存在（404）。抓不到时上游返回 null，
 * 国内分保持"无数据"状态——这是诚实的结果，不是故障。
 */
object CrowdAggregateParser {

    const val SCHEMA = 1

    /** 单份文件的条目上限。防止异常/恶意文件把 12,000 节点的内存预算打穿。 */
    const val MAX_ENTRIES = 50_000

    data class Result(
        val aggregate: CrowdAggregate?,
        val issues: List<String>,
        /** 成功解析的节点-地区条目数。 */
        val accepted: Int,
        /** 因字段非法被丢弃的条目数。 */
        val droppedInvalid: Int,
        /** 因地区名不认识被丢弃的条目数。 */
        val droppedUnknownRegion: Int,
        /** 因超过 [MAX_ENTRIES] 被截断的条目数（其余未读取）。 */
        val truncated: Int
    ) {
        fun summary(): String = buildString {
            if (aggregate == null) {
                append("聚合数据不可用")
            } else {
                append("聚合数据 ${aggregate.regions.size} 个地区 / $accepted 条")
                append("（丢弃非法 $droppedInvalid")
                if (droppedUnknownRegion > 0) append("，未知地区 $droppedUnknownRegion")
                if (truncated > 0) append("，超限截断 $truncated")
                append("）")
            }
            if (issues.isNotEmpty()) append("；${issues.first()}")
        }
    }

    fun parse(json: String): Result {
        val root = try {
            Json.parseToJsonElement(json).jsonObject
        } catch (e: Exception) {
            return Result(null, listOf("JSON 解析失败：${e.message ?: e::class.simpleName}"), 0, 0, 0, 0)
        }

        val schema = root["schema"]?.let { (it as? JsonPrimitive)?.intOrNull }
        if (schema != SCHEMA) {
            return Result(
                null,
                listOf("schema 不匹配（期望 $SCHEMA，实际 ${schema ?: "缺失"}）"),
                0, 0, 0, 0
            )
        }

        val generatedAt = parseTimeOrNull(root["generatedAt"])
            ?: return Result(null, listOf("generatedAt 缺失或无法解析"), 0, 0, 0, 0)

        val windowDays = root["windowDays"]?.let { (it as? JsonPrimitive)?.intOrNull } ?: 0
        if (windowDays <= 0) {
            return Result(null, listOf("windowDays 非法（$windowDays）"), 0, 0, 0, 0)
        }

        val regionsJson = root["regions"] as? JsonObject
            ?: return Result(null, listOf("regions 缺失"), 0, 0, 0, 0)

        val issues = mutableListOf<String>()
        val regions = LinkedHashMap<Region, Map<String, AggregateStat>>()
        var accepted = 0
        var droppedInvalid = 0
        var droppedUnknownRegion = 0
        var truncated = 0

        for ((rawRegion, regionValue) in regionsJson) {
            val region = Region.entries.firstOrNull { it.name == rawRegion }
            val nodesJson = regionValue as? JsonObject

            // 未声明地区（UNKNOWN）不接受任何数据：它没有统计意义，只会污染口径。
            if (region == null || !region.isDeclared || nodesJson == null) {
                droppedUnknownRegion += (nodesJson?.size ?: 1)
                issues += "忽略无法识别的地区：$rawRegion"
                continue
            }

            val stats = LinkedHashMap<String, AggregateStat>()
            for ((fingerprint, statValue) in nodesJson) {
                if (accepted + stats.size >= MAX_ENTRIES) {
                    truncated += nodesJson.size - stats.size
                    issues += "条目超过上限 $MAX_ENTRIES，已截断"
                    break
                }
                val stat = parseStat(statValue)
                if (stat == null) {
                    droppedInvalid++
                } else {
                    stats[fingerprint] = stat
                    accepted++
                }
            }
            if (stats.isNotEmpty()) regions[region] = stats
        }

        val aggregate = CrowdAggregate(
            schema = schema,
            generatedAtMillis = generatedAt,
            windowDays = windowDays,
            regions = regions
        )
        return Result(aggregate, issues, accepted, droppedInvalid, droppedUnknownRegion, truncated)
    }

    private fun parseStat(value: JsonElement): AggregateStat? {
        val obj = value as? JsonObject ?: return null
        val n = obj.int("n") ?: return null
        val ok = obj.int("ok") ?: return null
        val users = obj.int("users") ?: return null
        val days = obj.int("days") ?: return null
        val lastAt = parseTimeOrNull(obj["lastAt"]) ?: return null

        return AggregateStat.ofOrNull(
            sampleCount = n,
            successCount = ok,
            uniqueUsers = users,
            periodCount = days,
            // 缺省即为"没有该维度数据"，不是 0：0 会被归一化成一个真实存在的极差值。
            latencyMeanMs = obj.double("latMs"),
            latencyStdDevMs = obj.double("latStdMs"),
            speedMeanBytesPerSec = obj.double("bps"),
            lastSampleAtMillis = lastAt
        )
    }

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.intOrNull

    private fun JsonObject.double(key: String): Double? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.doubleOrNull

    /**
     * 接受两种时间写法：epoch 毫秒（数字）与 ISO-8601 字符串。
     *
     * 不依赖 java.time：项目 minSdk = 24，而 java.time 需要 API 26（除非开启 desugaring，
     * 那会给整个构建引入额外复杂度，为一个时间解析不值当）。
     */
    private fun parseTimeOrNull(element: JsonElement?): Long? {
        val primitive = element as? JsonPrimitive ?: return null
        if (primitive is JsonNull) return null
        primitive.longOrNull?.let { return it }
        val raw = primitive.contentOrNull?.trim() ?: return null
        return isoToMillis(raw)
    }

    private val ISO = Regex(
        """^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2}):(\d{2})(?:\.(\d{1,9}))?(Z|[+-]\d{2}:?\d{2})?$"""
    )

    private fun isoToMillis(raw: String): Long? {
        val m = ISO.matchEntire(raw) ?: return null
        val (y, mo, d, h, mi, s) = m.destructured
        val millis = m.groupValues[7].takeIf { it.isNotEmpty() }
            ?.let { (it + "000").substring(0, 3).toInt() } ?: 0
        val zone = m.groupValues[8]

        val cal: Calendar = GregorianCalendar(TimeZone.getTimeZone("UTC"))
        cal.clear()
        cal.set(
            y.toInt(), mo.toInt() - 1, d.toInt(),
            h.toInt(), mi.toInt(), s.toInt()
        )
        cal.set(Calendar.MILLISECOND, millis)
        var epoch = cal.timeInMillis

        // "Z"/空 = UTC；"+08:00" 表示本地时间比 UTC 早 8 小时，需减去偏移
        if (zone.isNotEmpty() && zone != "Z") {
            val sign = if (zone[0] == '-') -1 else 1
            val digits = zone.drop(1).replace(":", "")
            val offsetMinutes = digits.substring(0, 2).toInt() * 60 + digits.substring(2, 4).toInt()
            epoch -= sign * offsetMinutes * 60_000L
        }
        return epoch
    }
}
