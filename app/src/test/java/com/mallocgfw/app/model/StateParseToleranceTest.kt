package com.mallocgfw.app.model

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T1-3: [AppStateStore.parseState] must skip a single unreadable entry
 * instead of discarding the whole saved state. Before the fix, every item
 * parser used throwing getString("id") inside a List builder, so one entry
 * missing its id threw out of parseState and the single runCatching in
 * loadWithStartupCleanup reset EVERYTHING (nodes, subscriptions, rules,
 * settings) to defaults. The bad entry's only trace was a backup key no
 * code ever read.
 */
class StateParseToleranceTest {

    private fun nodeJson(id: String?, name: String = "n"): JSONObject =
        JSONObject().apply {
            if (id != null) put("id", id)
            put("groupId", "g")
            put("name", name)
            put("code", "vless://x")
            put("subscription", "Local")
        }

    private fun stateJson(vararg entries: Pair<String, Any>): JSONObject =
        JSONObject().apply { entries.forEach { (key, value) -> put(key, value) } }

    @Test
    fun `node missing id is skipped, other nodes survive`() {
        val json = stateJson(
            "servers" to JSONArray().apply {
                put(nodeJson("good1"))
                put(nodeJson(null, "Bad")) // no id
                put(nodeJson("good2"))
            },
        )
        val restored = AppStateStore.parseState(json)
        assertEquals(listOf("good1", "good2"), restored.servers.map { it.id })
    }

    @Test
    fun `node missing a non-id field is kept with a default`() {
        // A node without a name is still identifiable by its id: keep it.
        val json = stateJson(
            "servers" to JSONArray().apply {
                put(JSONObject().apply {
                    put("id", "n1")
                    put("groupId", "g")
                    put("code", "vless://x")
                    put("subscription", "Local")
                })
            },
        )
        val restored = AppStateStore.parseState(json)
        assertEquals(listOf("n1"), restored.servers.map { it.id })
        assertEquals("", restored.servers.first().name)
    }

    @Test
    fun `non-object entry is skipped, other nodes survive`() {
        val json = stateJson(
            "servers" to JSONArray().apply {
                put(nodeJson("good1"))
                put("not-an-object")
                put(nodeJson("good2"))
            },
        )
        val restored = AppStateStore.parseState(json)
        assertEquals(listOf("good1", "good2"), restored.servers.map { it.id })
    }

    @Test
    fun `group and subscription missing id are skipped, others survive`() {
        val json = stateJson(
            "serverGroups" to JSONArray().apply {
                put(JSONObject().apply { put("id", "g1"); put("name", "G1") })
                put(JSONObject().apply { put("name", "NoId") })
            },
            "subscriptions" to JSONArray().apply {
                put(JSONObject().apply { put("id", "s1"); put("name", "S1") })
                put(JSONObject().apply { put("name", "NoId") })
            },
        )
        val restored = AppStateStore.parseState(json)
        assertEquals(listOf("g1"), restored.serverGroups.map { it.id })
        assertEquals(listOf("s1"), restored.subscriptions.map { it.id })
    }

    @Test
    fun `rule source and protected app missing id are skipped, others survive`() {
        val json = stateJson(
            "ruleSources" to JSONArray().apply {
                put(JSONObject().apply { put("id", "r1"); put("name", "R1") })
                put(JSONObject().apply { put("name", "NoId") })
            },
            "protectedApps" to JSONArray().apply {
                put(JSONObject().apply { put("id", "a1"); put("name", "A1") })
                put(JSONObject().apply { put("name", "NoId") })
            },
        )
        val restored = AppStateStore.parseState(json)
        assertEquals(listOf("r1"), restored.ruleSources.map { it.id })
        assertEquals(listOf("a1"), restored.protectedApps.map { it.id })
    }

    @Test
    fun `settings still parse when a node is bad`() {
        // The whole point: one bad node must not cost the settings too.
        val json = stateJson(
            "servers" to JSONArray().apply { put(nodeJson(null, "Bad")) },
            "settings" to JSONObject().apply { put("speedTestSizeMb", 25) },
        )
        val restored = AppStateStore.parseState(json)
        assertTrue(restored.servers.isEmpty())
        assertEquals(25, restored.settings.speedTestSizeMb)
    }
}
