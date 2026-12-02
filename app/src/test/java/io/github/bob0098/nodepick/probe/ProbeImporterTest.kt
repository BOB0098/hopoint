package io.github.bob0098.nodepick.probe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProbeImporterTest {

    private val json = """
        {
          "schema": 2,
          "updated": "2026-12-02 12:16",
          "env": "ci",
          "summary": {"tested": 3, "ok": 1},
          "nodes": {
            "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa": {"ok": true, "ms": 120, "err": null, "proto": "vless"},
            "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb": {"ok": false, "ms": null, "err": "tls:TLS 握手失败", "proto": "vmess"},
            "cccccccccccccccccccccccccccccccc": {"ok": true, "ms": 88, "err": null, "proto": "ss"}
          }
        }
    """.trimIndent()

    @Test
    fun `only records for known local nodes are imported`() {
        val known = setOf("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb")
        val report = ProbeImporter.parse(json, known, fallbackTime = 0L)

        assertEquals(3, report.total)
        assertEquals(2, report.matched)
        assertEquals(1, report.success)
        assertTrue(report.results.none { it.nodeId.startsWith("cccc") })
    }

    @Test
    fun `failure reason is preserved verbatim instead of being rewritten`() {
        val report = ProbeImporter.parse(json, setOf("bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"), 0L)
        val failed = report.results.single()
        assertEquals(false, failed.probeSuccess)
        assertNull(failed.probeLatencyMs)
        // 原样保留池子的描述，不做二次归类：改写会丢信息，也会引入猜测
        assertEquals("tls:TLS 握手失败", failed.probeFailureReason)
    }

    @Test
    fun `probe region is honestly marked unknown`() {
        val report = ProbeImporter.parse(json, setOf("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"), 0L)
        assertEquals(ProbeImporter.DEFAULT_PROBE_REGION, report.probeRegion)
        // 不能编造"美国""欧洲"这类具体地区
        assertTrue(report.probeRegion.contains("UNKNOWN"))
    }

    @Test
    fun `probe time is parsed in Beijing time`() {
        val report = ProbeImporter.parse(json, emptySet(), 0L)
        val time = report.probeTime
        assertTrue(time > 0)
        // 2026-12-02 12:16 GMT+8
        val formatted = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("GMT+8")
        }.format(java.util.Date(time))
        assertEquals("2026-12-02 12:16", formatted)
    }

    @Test
    fun `malformed json does not crash the sync`() {
        val report = ProbeImporter.parse("not json at all", setOf("x"), 123L)
        assertEquals(0, report.total)
        assertNotNull(report.probeRegion)
    }

    @Test
    fun `missing nodes object is treated as empty`() {
        val report = ProbeImporter.parse("""{"schema":2,"updated":"2026-12-02 12:16"}""", setOf("x"), 0L)
        assertEquals(0, report.matched)
        assertTrue(report.results.isEmpty())
    }
}
