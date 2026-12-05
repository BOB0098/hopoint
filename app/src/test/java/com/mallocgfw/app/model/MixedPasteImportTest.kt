package com.mallocgfw.app.model

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.Base64
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T3-3 (2026-12-05): a mixed paste (or an all-URL file) with one
 * subscription URL that fails to fetch used to fail the WHOLE import —
 * `buildPastedPreview` mapped every URL with `fetchSubscriptionPreview`
 * and no per-URL try/catch, so one dead link discarded the good
 * subscription's nodes and the good pasted nodes with it. The fix fetches
 * each URL on its own: the good nodes still import and the failed URL is
 * reported in the summary. These tests pin that with two local servers
 * (one good subscription, one HTTP 500), so a single bad URL can never
 * sink the batch again. (The batch path in MallocGfwApp already did
 * per-URL runCatching; this is the same rule for the mixed-paste and
 * all-URL-file paths.)
 */
class MixedPasteImportTest {
    private val trojanA = "trojan://pw@a.example.com:443?security=tls&sni=a.example.com#A"
    private val trojanB = "trojan://pw@b.example.com:443?security=tls&sni=b.example.com#B"

    private fun base64(text: String) = Base64.getEncoder().encodeToString(text.toByteArray())

    /** Serves a good subscription at /good and HTTP 500 at /bad. */
    private fun <T> mixedPanel(block: (good: String, bad: String) -> T): T {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/good") { exchange ->
            val bytes = base64(trojanA).toByteArray()
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.createContext("/bad") { exchange ->
            val bytes = "boom".toByteArray()
            exchange.sendResponseHeaders(500, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        return try {
            val port = server.address.port
            block("http://127.0.0.1:$port/good", "http://127.0.0.1:$port/bad")
        } finally {
            server.stop(0)
        }
    }

    /** The failure label, in whichever language the test JVM resolves. */
    private fun hasFailureLabel(text: String): Boolean {
        return "拉取失败" in text || "failed to fetch" in text
    }

    @Test
    fun oneBadSubscriptionDoesNotSinkTheGoodNodes() {
        var badUrl = ""
        val preview = mixedPanel { good, bad ->
            badUrl = bad
            runBlocking { ImportParser.buildPreview("$good\n$bad\n$trojanB") }
        }
        // The good subscription's node and the pasted node both import —
        // on the old code this threw and nothing imported.
        assertEquals(listOf("A", "B"), preview.nodes.map { it.name })
        // The failed URL is reported in the summary, not swallowed.
        assertTrue("bad URL should be reported in the summary", badUrl in preview.summary)
        assertTrue("failure should be labelled in the summary", hasFailureLabel(preview.summary))
    }

    @Test
    fun allSubscriptionsFailingStillErrors() {
        val error = mixedPanel { _, bad ->
            runCatching { runBlocking { ImportParser.buildPreview(bad) } }.exceptionOrNull()
        }
        // A single bad subscription on its own still errors (fetch-first:
        // it must not silently become a single HTTP node). The error
        // reports the HTTP status; the URL itself is the input, so it is
        // not repeated in the message.
        assertTrue(error != null)
        assertTrue("HTTP status should be reported", "500" in (error?.message.orEmpty()))
    }

    @Test
    fun allUrlsFailingInAMixedPasteStillErrors() {
        var badUrl = ""
        val error = mixedPanel { _, bad ->
            badUrl = bad
            runCatching { runBlocking { ImportParser.buildPreview("$bad\n$bad") } }.exceptionOrNull()
        }
        // Every URL failed and there is no other content: the import
        // errors, and the error names the failed URL.
        assertTrue(error != null)
        assertTrue("bad URL should be named in the error", badUrl in (error?.message.orEmpty()))
        assertTrue("failure should be labelled in the error", hasFailureLabel(error?.message.orEmpty()))
    }
}
