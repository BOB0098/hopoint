package com.mallocgfw.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RequestLogParserTest {

    @Test
    fun parsesProxyLineWithInboundArrow() {
        val entry = parseXrayAccessLine(
            "2026/08/14 10:15:30 from 127.0.0.1:53124 accepted tcp:example.com:443 [socks -> proxy]",
        )!!
        assertEquals("2026/08/14 10:15:30", entry.time)
        assertEquals("example.com:443", entry.destination)
        assertEquals("tcp", entry.network)
        assertEquals("proxy", entry.outbound)
        assertTrue(entry.accepted)
    }

    @Test
    fun parsesPrefixedSourceAndSingleTag() {
        val entry = parseXrayAccessLine(
            "2026/08/14 10:15:31 from tcp:127.0.0.1:53125 accepted udp:8.8.8.8:53 [direct]",
        )!!
        assertEquals("8.8.8.8:53", entry.destination)
        assertEquals("udp", entry.network)
        assertEquals("direct", entry.outbound)
        assertTrue(entry.accepted)
    }

    @Test
    fun parsesRejectedLineAndIgnoresTrailingEmail() {
        val entry = parseXrayAccessLine(
            "2026/08/14 10:15:32 from 127.0.0.1:53126 rejected tcp:bad.example.com:443 [proxy] user@example.com",
        )!!
        assertEquals("bad.example.com:443", entry.destination)
        assertEquals("proxy", entry.outbound)
        assertTrue(!entry.accepted)
    }

    @Test
    fun malformedLinesReturnNull() {
        assertNull(parseXrayAccessLine(""))
        assertNull(parseXrayAccessLine("2026/08/14 10:15:30 [Warning] dial tcp: i/o timeout"))
        assertNull(parseXrayAccessLine("2026/08/14 10:15:30 from 127.0.0.1:53124 accepted tcp:example.com:443 [proxy"))
        assertNull(parseXrayAccessLine("garbage line with no structure at all"))
        assertNull(parseXrayAccessLine("2026/08/14 10:15:30 from 127.0.0.1:53124 accepted tcp:example.com:443 []"))
    }

    @Test
    fun tailSkipsMalformedLinesAndCapsAt200() {
        val file = File.createTempFile("xray-access", ".log").apply { deleteOnExit() }
        val lines = buildString {
            appendLine("2026/08/14 10:15:30 [Warning] dial tcp: i/o timeout")
            repeat(210) { i ->
                appendLine(
                    "2026/08/14 10:15:30 from 127.0.0.1:53124 accepted tcp:host$i.example.com:443 [proxy]",
                )
            }
            appendLine("trailing garbage")
        }
        file.writeText(lines)
        val tail = readRequestLogTail(file)
        assertEquals(MAX_REQUEST_LOG_ROWS, tail.size)
        assertEquals("host10.example.com:443", tail.first().destination)
        assertEquals("host209.example.com:443", tail.last().destination)
    }

    @Test
    fun emptyOrMissingFileReadsEmpty() {
        val file = File.createTempFile("xray-access-empty", ".log").apply { deleteOnExit() }
        assertTrue(readRequestLogTail(file).isEmpty())
        assertTrue(readRequestLogTail(File(file.parentFile, "does-not-exist.log")).isEmpty())
    }
}
