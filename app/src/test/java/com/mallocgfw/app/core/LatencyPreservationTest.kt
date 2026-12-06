package com.mallocgfw.app.core

import com.mallocgfw.app.model.AppStateStore
import com.mallocgfw.app.model.ManualNodeFactory
import com.mallocgfw.app.model.PersistedAppState
import com.mallocgfw.app.model.ProxyMode
import com.mallocgfw.app.model.ServerGroup
import com.mallocgfw.app.model.ServerGroupType
import com.mallocgfw.app.model.ServerNode
import com.mallocgfw.app.model.SubscriptionItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * G (2026-12-06): a failed probe never erases the last good latency.
 * The rule lives in the single write-back funnel
 * ([StateOps.setNodeLatencies]) so every writer — UI batch/single
 * tests, the monitor heartbeat, auto-select, the service's health and
 * connect-failure recorders, MCP — inherits it. Before this fix a
 * failure wrote latencyMs = 0, and the home hero flipped
 * number -> "--" -> number as writers alternated during a batch run.
 */
class LatencyPreservationTest {
    private val uuid = "0b4f8e8c-4c8a-4c34-9d36-0d2a5c1d7a11"

    private fun node(id: String): ServerNode =
        ManualNodeFactory.buildNodeFromShareLink("vless://$uuid@$id.example.com:443?security=tls#$id")
            .copy(id = id, groupId = "sub1", name = id)

    private fun state(n: ServerNode) = PersistedAppState(
        serverGroups = listOf(ServerGroup("sub1", "Airport", ServerGroupType.Subscription, sourceUrl = "https://sub.example.com/x", updatedAt = "刚刚")),
        servers = listOf(n),
        subscriptions = listOf(SubscriptionItem("sub1", "Airport", "Subscription", 1, "刚刚", nextSync = "手动", status = "已同步", autoUpdate = true, sourceUrl = "https://sub.example.com/x")),
        ruleSources = emptyList(),
        recentImports = emptyList(),
        protectedApps = emptyList(),
        selectedServerId = n.id,
        proxyMode = ProxyMode.Smart,
        settings = AppStateStore.defaultSettings(),
    )

    private fun only(state: PersistedAppState) = state.servers.single()

    // Success -> failure -> success: the value survives the failure;
    // only the freshness/failure markers move (stamp, error, stable).
    @Test
    fun successFailureSuccessKeepsValueThroughFailure() {
        var s = state(node("a"))
        s = StateOps.setNodeLatency(s, "a", 234, nowMs = 1_000L, startedAtMs = 1_000L)
        assertEquals(234, only(s).latencyMs)
        assertNull(only(s).latencyError)
        assertTrue(only(s).stable)

        s = StateOps.setNodeLatency(s, "a", null, error = "连接超时", nowMs = 2_000L, startedAtMs = 2_000L)
        assertEquals(234, only(s).latencyMs) // NOT erased
        assertEquals("连接超时", only(s).latencyError) // failure marker moved
        assertEquals(2_000L, only(s).latencyTestedAtMs) // attempt stamp moved
        assertFalse(only(s).stable)

        s = StateOps.setNodeLatency(s, "a", 180, nowMs = 3_000L, startedAtMs = 3_000L)
        assertEquals(180, only(s).latencyMs)
        assertNull(only(s).latencyError)
        assertTrue(only(s).stable)
    }

    // A failure on a never-measured node still records the failure (and
    // no value appears out of thin air): "--" territory stays "--".
    @Test
    fun failureOnNeverMeasuredKeepsZero() {
        var s = state(node("a"))
        s = StateOps.setNodeLatency(s, "a", null, error = "连接超时", nowMs = 1_000L, startedAtMs = 1_000L)
        assertEquals(0, only(s).latencyMs)
        assertEquals("连接超时", only(s).latencyError)
        assertEquals(1_000L, only(s).latencyTestedAtMs)
    }

    // The B-F2 late-result guard still applies on top: a failure whose
    // measurement started before a newer success landed is skipped
    // entirely — it neither erases nor marks.
    @Test
    fun lateFailureDoesNotTouchNewerSuccess() {
        var s = state(node("a"))
        s = StateOps.setNodeLatency(s, "a", 120, nowMs = 5_000L, startedAtMs = 5_000L)
        s = StateOps.setNodeLatency(s, "a", null, error = "连接超时", nowMs = 6_000L, startedAtMs = 4_000L)
        assertEquals(120, only(s).latencyMs)
        assertNull(only(s).latencyError)
        assertEquals(5_000L, only(s).latencyTestedAtMs)
    }
}
