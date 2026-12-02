package io.github.bob0098.nodepick.domain.privacy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class AnonymousIdsTest {

    private val nodeId = "5dae67481741f7573bdef176728b4cbf"

    @Test
    fun `same salt is deterministic`() {
        assertEquals(
            AnonymousIds.nodeAnonymousId("salt-a", nodeId),
            AnonymousIds.nodeAnonymousId("salt-a", nodeId)
        )
    }

    @Test
    fun `different installs cannot be linked`() {
        val a = AnonymousIds.nodeAnonymousId("salt-a", nodeId)
        val b = AnonymousIds.nodeAnonymousId("salt-b", nodeId)
        assertNotEquals(a, b)
    }

    @Test
    fun `anonymous node id never equals the public fingerprint`() {
        // 指纹在节点池的 nodecheck.json 里是公开的，拿它当对外 ID
        // 等于让任何持有候选 URI 的人能反查某条反馈对应哪个凭据。
        assertNotEquals(nodeId, AnonymousIds.nodeAnonymousId("salt-a", nodeId))
    }

    @Test
    fun `sample ids differ within the same millisecond`() {
        val first = AnonymousIds.sampleId("s", "anon", 1_000L, 1)
        val second = AnonymousIds.sampleId("s", "anon", 1_000L, 2)
        assertNotEquals(first, second)
    }

    @Test
    fun `ids are fixed length hex`() {
        val id = AnonymousIds.nodeAnonymousId("salt", nodeId)
        assertEquals(16, id.length)
        assertEquals(true, id.all { it in "0123456789abcdef" })
    }
}
