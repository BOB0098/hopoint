package com.mallocgfw.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * T2-7: [maxAutoSelectRoundTrafficMb] — the auto-select footnote used to
 * say a round costs N candidates x size (default 5 x 5 MB = 25 MB), but
 * the runner also tests the node in use when it is not already among the
 * top-N candidates (AutoSelectRunner.runDownloadTests), so a round can
 * use (N+1) x size (default 30 MB). The +1 is the fix; these tests pin it.
 */
class AutoSelectTrafficTest {

    @Test
    fun `default round costs 30 MB not 25`() {
        // 5 candidates at 5 MB, plus the node in use.
        assertEquals(30, maxAutoSelectRoundTrafficMb(speedCandidates = 5, sizeMb = 5))
    }

    @Test
    fun `one candidate plus the node in use`() {
        assertEquals(10, maxAutoSelectRoundTrafficMb(speedCandidates = 1, sizeMb = 5))
    }

    @Test
    fun `ten candidates at 10 MB`() {
        assertEquals(110, maxAutoSelectRoundTrafficMb(speedCandidates = 10, sizeMb = 10))
    }

    @Test
    fun `zero candidates still tests the node in use`() {
        assertEquals(5, maxAutoSelectRoundTrafficMb(speedCandidates = 0, sizeMb = 5))
    }
}
