package com.mallocgfw.app.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * U4: the REALITY post-quantum verify key (share-link `pqv`, Xray JSON
 * `mldsa65Verify`) must survive the whole chain — link parse, draft,
 * generated outbound, share-link re-export — and an empty uTLS fingerprint
 * on a REALITY node must converge on one default ("chrome", the value the
 * codebase's Clash conversions already force for REALITY), while an
 * explicit fp is never overwritten. All keys/ids below are fake test data.
 */
class RealityPqvFingerprintTest {

    private val uuid = "11111111-2222-3333-4444-555555555555"
    private val publicKey = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"
    private val pqv = "FAKE-MLDSA65-VERIFY-KEY-FOR-TESTS"

    private fun realityLink(extraQuery: String = ""): String =
        "vless://$uuid@203.0.113.10:443?security=reality&encryption=none&flow=xtls-rprx-vision" +
            "&pbk=$publicKey&sid=0123abcd&sni=www.example.com&type=tcp&pqv=$pqv$extraQuery#PQTest"

    private fun realitySettingsOf(node: ServerNode): JSONObject {
        val outbound = ManualNodeFactory.buildOutboundConfig(node)
            ?: error("no outbound built for ${node.name}")
        return outbound.getJSONObject("streamSettings").getJSONObject("realitySettings")
    }

    @Test
    fun pqvSurvivesLinkParseIntoTheGeneratedConfig() {
        val node = ManualNodeFactory.buildNodeFromShareLink(realityLink())
        val reality = realitySettingsOf(node)
        assertEquals(pqv, reality.getString("mldsa65Verify"))
        assertEquals(publicKey, reality.getString("publicKey"))
        assertEquals("0123abcd", reality.getString("shortId"))
    }

    @Test
    fun emptyFingerprintDefaultsToChromeForReality() {
        val node = ManualNodeFactory.buildNodeFromShareLink(realityLink())
        assertEquals("chrome", realitySettingsOf(node).getString("fingerprint"))
    }

    @Test
    fun explicitFingerprintIsNeverOverwritten() {
        val node = ManualNodeFactory.buildNodeFromShareLink(realityLink("&fp=firefox"))
        val reality = realitySettingsOf(node)
        assertEquals("firefox", reality.getString("fingerprint"))
        assertEquals(pqv, reality.getString("mldsa65Verify"))
    }

    @Test
    fun pqvSurvivesDraftRoundTripThroughStoredOutbound() {
        val node = ManualNodeFactory.buildNodeFromShareLink(realityLink())
        // The edit path: stored outbound JSON -> draft -> rebuilt node.
        val draft = ManualNodeFactory.prefillFromServerNode(node)
        assertEquals(pqv, draft.realityMldsa65Verify)
        val rebuilt = ManualNodeFactory.buildServerNode(draft)
        assertEquals(pqv, realitySettingsOf(rebuilt).getString("mldsa65Verify"))
    }

    @Test
    fun pqvIsWrittenBackIntoSharedLinks() {
        val node = ManualNodeFactory.buildNodeFromShareLink(realityLink())
        val shared = NodeShare.of(node) ?: error("node was not shareable")
        assertEquals(NodeShare.Kind.Link, shared.kind)
        assertTrue("shared link lost pqv: ${shared.text}", shared.text.contains("pqv=$pqv"))
        // And the shared link parses back into the same pqv.
        val reparsed = ManualNodeFactory.prefillFromShareLink(shared.text)
        assertEquals(pqv, reparsed.realityMldsa65Verify)
    }
}
