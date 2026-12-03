package com.mallocgfw.app.model

import com.mallocgfw.app.xray.XrayConfigFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Nodes saved while a second core was bundled must survive every path a user's
 * data takes — save, backup, restore — with their configuration intact and a
 * reason shown. Never dropped, never silently made runnable.
 */
class LegacyNodeMigrationTest {
    private val legacyMap = """
        {"name":"Old SSR","type":"ssr","server":"a.example.com","port":8388,
         "cipher":"aes-256-cfb","password":"pw","obfs":"plain","protocol":"origin"}
    """.trimIndent()

    private fun legacy(id: String = "legacy") = ServerNode(
        id = id, groupId = ImportParser.LOCAL_GROUP_ID, name = "Old SSR", code = "", subscription = "Local",
        region = "", latencyMs = 0, protocol = "SHADOWSOCKSR", security = "SSR", transport = "tcp",
        description = "", address = "a.example.com", port = "8388", flow = "", stable = false,
        favorite = false, rawUri = "", mihomoProxyJson = legacyMap,
    )

    private fun modern(id: String = "modern") =
        ManualNodeFactory.buildNodeFromShareLink(
            "vless://0b4f8e8c-4c8a-4c34-9d36-0d2a5c1d7a11@b.example.com:443?security=tls&sni=b.example.com#New",
        ).copy(id = id, groupId = ImportParser.LOCAL_GROUP_ID)

    private fun state(vararg nodes: ServerNode) = AppStateStore.normalize(
        PersistedAppState(
            serverGroups = listOf(ServerGroup(ImportParser.LOCAL_GROUP_ID, "Local", ServerGroupType.Local, updatedAt = "刚刚")),
            servers = nodes.toList(),
            subscriptions = emptyList(),
            ruleSources = emptyList(),
            recentImports = emptyList(),
            protectedApps = emptyList(),
            selectedServerId = nodes.first().id,
            proxyMode = ProxyMode.Smart,
            settings = AppStateStore.defaultSettings(),
        ),
    )

    @Test
    fun theStoredConfigSurvivesSaveAndLoad() {
        val saved = AppStateStore.serializeState(state(legacy(), modern()))
        val restored = AppStateStore.parseState(saved)

        val node = restored.servers.single { it.id == "legacy" }
        assertEquals(legacyMap, node.mihomoProxyJson)
        assertEquals("SHADOWSOCKSR", node.protocol)
    }

    @Test
    fun theStoredConfigSurvivesABackupRoundTrip() {
        val text = ConfigBackup.export(state(legacy(), modern()), appVersion = "0.9.5.10", nowMs = 1_700_000_000_000L)
        val restored = ConfigBackup.parse(text)

        val node = restored.servers.single { it.id == "legacy" }
        assertEquals(legacyMap, node.mihomoProxyJson)
        // Still listed, and still says why it can't run.
        assertEquals("暂不支持 SHADOWSOCKSR 协议", NodeCompatibility.coreIncompatibility(node))
        assertFalse(ManualNodeFactory.isRunnable(node))
    }

    @Test
    fun aRestoredLegacyNodeIsKeptEvenThoughItIsHidden() {
        val restored = ConfigBackup.parse(
            ConfigBackup.export(state(legacy(), modern()), appVersion = "0.9.5.10", nowMs = 1_700_000_000_000L),
        )
        val node = restored.servers.single { it.id == "legacy" }
        // Hidden from the node list (the list is for nodes that can run), but the
        // record and its config stay, and the list header counts it.
        assertTrue(node.hiddenUnsupported)
        assertEquals(legacyMap, node.mihomoProxyJson)
        assertEquals("暂不支持 SHADOWSOCKSR 协议", NodeCompatibility.coreIncompatibility(node))
    }

    @Test
    fun aLegacyNodeKeepsItsReasonAcrossReloads() {
        var current = state(legacy())
        repeat(3) {
            val text = ConfigBackup.export(current, appVersion = "0.9.5.10", nowMs = 1_700_000_000_000L)
            current = ConfigBackup.parse(text)
            val node = current.servers.single()
            assertEquals("暂不支持 SHADOWSOCKSR 协议", NodeCompatibility.coreIncompatibility(node))
        }
    }

    @Test
    fun aLegacyNodeIsNeverUsedAsAPreProxyOrFallbackTarget() {
        val legacyNode = legacy()
        val exit = modern("exit").copy(preProxyNodeId = "legacy", fallbackNodeId = "legacy")
        val servers = listOf(legacyNode, exit)
        // The chain is refused with a reason; it never dials the exit directly.
        val problem = XrayConfigFactory.preProxyChain(exit, servers).problem
        assertTrue(problem.orEmpty(), problem.orEmpty().isNotBlank())
        assertFalse(ManualNodeFactory.supportsPreProxy(legacyNode))
    }

    @Test
    fun aLegacyNodeCannotBeSharedAsALinkItDoesNotHave() {
        val shared = NodeShare.of(legacy())
        // Shared as the Clash map it was stored as, so the configuration isn't lost.
        assertEquals(NodeShare.Kind.ClashYaml, shared?.kind)
        assertTrue(shared?.text.orEmpty(), shared?.text.orEmpty().contains("\"type\":\"ssr\""))
    }

    @Test
    fun aModernNodeIsUnaffected() {
        val node = modern()
        assertNull(NodeCompatibility.coreIncompatibility(node))
        assertTrue(ManualNodeFactory.isRunnable(node))
        assertTrue(node.mihomoProxyJson.isEmpty())
    }
}
