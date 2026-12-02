package io.github.bob0098.nodepick.crowd

import io.github.bob0098.nodepick.domain.model.Region
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrowdAggregateParserTest {

    @Test
    fun `parses regions and stats`() {
        val result = CrowdAggregateParser.parse(
            """
            {
              "schema": 1,
              "generatedAt": "2026-12-02T10:00:00Z",
              "windowDays": 14,
              "regions": {
                "MAINLAND": {
                  "fp1": {"n": 40, "ok": 38, "users": 12, "days": 5,
                          "latMs": 128.5, "latStdMs": 31.0, "bps": 2400000,
                          "lastAt": "2026-12-02T09:30:00Z"}
                },
                "EUROPE": {
                  "fp2": {"n": 8, "ok": 8, "users": 4, "days": 3,
                          "latMs": 45.0, "latStdMs": 6.5, "bps": 5200000,
                          "lastAt": 1796205600000}
                }
              }
            }
            """.trimIndent()
        )

        val aggregate = result.aggregate
        assertNotNull(aggregate)
        aggregate!!
        assertEquals(1, aggregate.schema)
        assertEquals(14, aggregate.windowDays)
        assertEquals(1796205600000L, aggregate.generatedAtMillis)
        assertEquals(2, aggregate.regions.size)

        val mainland = aggregate.regions.getValue(Region.MAINLAND).getValue("fp1")
        assertEquals(40, mainland.sampleCount)
        assertEquals(38, mainland.successCount)
        assertEquals(12, mainland.uniqueUsers)
        assertEquals(5, mainland.periodCount)
        assertEquals(128.5, mainland.latencyMeanMs!!, 1e-9)
        assertEquals(31.0, mainland.latencyStdDevMs!!, 1e-9)
        assertEquals(2400000.0, mainland.speedMeanBytesPerSec!!, 1e-9)

        assertEquals(0, result.droppedInvalid)
        assertEquals(2, result.accepted)
    }

    @Test
    fun `epoch millis and iso string are equivalent`() {
        val iso = CrowdAggregateParser.parse(envelope("\"2026-12-02T10:00:00Z\""))
        val epoch = CrowdAggregateParser.parse(envelope("1796205600000"))
        assertEquals(
            iso.aggregate!!.generatedAtMillis,
            epoch.aggregate!!.generatedAtMillis
        )

        // 带时区偏移的写法必须换算成同一时刻
        val offset = CrowdAggregateParser.parse(envelope("\"2026-12-02T18:00:00+08:00\""))
        assertEquals(1796205600000L, offset.aggregate!!.generatedAtMillis)
    }

    @Test
    fun `unknown region name is dropped with a message`() {
        val result = CrowdAggregateParser.parse(
            envelope("\"2026-12-02T10:00:00Z\"").replace("\"MAINLAND\"", "\"MARS\"")
        )
        assertNotNull(result.aggregate)
        assertTrue(result.aggregate!!.regions.isEmpty())
        assertTrue(result.droppedUnknownRegion > 0)
        assertTrue(result.issues.any { it.contains("MARS") })
    }

    @Test
    fun `undeclared region bucket is refused`() {
        // 服务端不该下发 UNKNOWN，收到了也不能用：它没有统计意义
        val result = CrowdAggregateParser.parse(
            envelope("\"2026-12-02T10:00:00Z\"").replace("\"MAINLAND\"", "\"UNKNOWN\"")
        )
        assertTrue(result.aggregate!!.regions.isEmpty())
        assertTrue(result.droppedUnknownRegion > 0)
    }

    @Test
    fun `contradictory stat is dropped not repaired`() {
        val json = envelope("\"2026-12-02T10:00:00Z\"").replace("\"ok\": 8", "\"ok\": 99")
        val result = CrowdAggregateParser.parse(json)
        assertEquals(1, result.droppedInvalid)
        assertTrue(result.aggregate!!.regions.values.all { it.isEmpty() })
    }

    @Test
    fun `stat without lastAt is dropped`() {
        val json = Regex("""\s*,\s*"lastAt":\s*"[^"]*"""")
            .replace(envelope("\"2026-12-02T10:00:00Z\""), "")
        val result = CrowdAggregateParser.parse(json)
        assertEquals(1, result.droppedInvalid)
    }

    @Test
    fun `schema mismatch rejects the whole file`() {
        val result = CrowdAggregateParser.parse(
            envelope("\"2026-12-02T10:00:00Z\"").replace("\"schema\": 1", "\"schema\": 2")
        )
        assertNull(result.aggregate)
        assertTrue(result.issues.first().contains("schema"))
    }

    @Test
    fun `broken json is reported not thrown`() {
        val result = CrowdAggregateParser.parse("{ not json")
        assertNull(result.aggregate)
        assertEquals(0, result.accepted)
        assertTrue(result.issues.isNotEmpty())
    }

    @Test
    fun `missing windowDays rejects the file`() {
        val result = CrowdAggregateParser.parse(
            envelope("\"2026-12-02T10:00:00Z\"").replace("\"windowDays\": 14,", "")
        )
        assertNull(result.aggregate)
    }

    private fun envelope(generatedAt: String): String =
        """
        {
          "schema": 1,
          "generatedAt": $generatedAt,
          "windowDays": 14,
          "regions": {
            "MAINLAND": {
              "fp1": {"n": 10, "ok": 8, "users": 5, "days": 3,
                      "latMs": 120.0, "latStdMs": 20.0, "bps": 2000000,
                      "lastAt": "2026-12-02T09:30:00Z"}
            }
          }
        }
        """.trimIndent()
}
