package io.github.bob0098.nodepick.domain.quality

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Wilson 下界的性质测试。
 * 核心命题（任务书 §5.4）：样本少时不能给高分。
 */
class WilsonTest {

    @Test
    fun `one single success is heavily penalised`() {
        val v = Wilson.lowerBound(1.0, 1.0)
        // 1 次成功：点估计 100%，但下界只有约 20.7%
        assertTrue("unexpected lower bound: $v", v in 0.15..0.30)
    }

    @Test
    fun `thirty successes approach but never reach one`() {
        val v = Wilson.lowerBound(30.0, 30.0)
        assertTrue("unexpected lower bound: $v", v > 0.85 && v < 1.0)
    }

    @Test
    fun `lower bound increases monotonically with sample size`() {
        val values = listOf(1, 3, 5, 10, 30, 100)
            .map { Wilson.lowerBound(it.toDouble(), it.toDouble()) }
        assertEquals(values.sorted(), values)
    }

    @Test
    fun `half success rate stays below half`() {
        // 全 50% 成功率的样本，下界必然低于 0.5（保守估计）
        listOf(4, 10, 30, 100).forEach { n ->
            val half = n / 2.0
            assertTrue(Wilson.lowerBound(half, n.toDouble()) < 0.5)
        }
    }

    @Test
    fun `zero samples yields zero`() {
        assertEquals(0.0, Wilson.lowerBound(0.0, 0.0), 0.0)
    }

    @Test
    fun `weighted real valued samples are supported`() {
        // 时间衰减后有效样本数可能不是整数，公式必须仍然成立
        val v = Wilson.lowerBound(2.5, 5.0)
        assertTrue("unexpected lower bound: $v", v > 0.0 && v < 0.5)
    }
}
