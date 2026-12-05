package com.mallocgfw.app.xray

import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B-F2: the process-wide speed-test gate ([SpeedTestGate]).
 *
 * - one run at a time across owners; a second foreground run queues
 *   instead of overlapping;
 * - a background run yields (tryAcquire / withSlot background) instead
 *   of queueing behind a user run;
 * - inFlight follows lease start/end (this is what VpnRuntimeStore
 *   mirrors and statistics() reports);
 * - cancellation handles are per-lease: cancelling one run's handle
 *   never touches another run's job.
 */
class SpeedTestArbiterTest {

    @Test
    fun secondForegroundRunQueuesUntilFirstReleases() = runBlocking {
        val gate = SpeedTestGate()
        val first = gate.acquire(SpeedTestOwner.UI, ArbiterKind.LATENCY, nowMs = 100L)
        var secondAcquired = false
        val second = async {
            val lease = gate.acquire(SpeedTestOwner.AUTO_SELECT, ArbiterKind.MIXED, nowMs = 200L)
            secondAcquired = true
            lease
        }
        // Give the second run every chance to barge in; it must wait.
        repeat(5) { yield(); delay(10) }
        assertFalse(secondAcquired)
        assertEquals(first.id, gate.currentLease()?.id)
        gate.release(first)
        val secondLease = second.await()
        assertTrue(secondAcquired)
        assertEquals(secondLease.id, gate.currentLease()?.id)
        gate.release(secondLease)
        assertNull(gate.currentLease())
    }

    @Test
    fun backgroundRunYieldsWhileBusy() = runBlocking {
        val gate = SpeedTestGate()
        val lease = gate.acquire(SpeedTestOwner.UI, ArbiterKind.DOWNLOAD, nowMs = 1L)
        // tryAcquire (heartbeat/monitor shape): no slot, no queue.
        assertNull(gate.tryAcquire(SpeedTestOwner.HEARTBEAT, ArbiterKind.LATENCY, nowMs = 2L))
        var ran = false
        val result = gate.withSlot(SpeedTestOwner.MONITOR, ArbiterKind.LATENCY, background = true, nowMs = 3L) {
            ran = true
            42
        }
        assertNull(result)
        assertFalse(ran)
        gate.release(lease)
        // Free again: the background run now gets in.
        val bg = gate.tryAcquire(SpeedTestOwner.HEARTBEAT, ArbiterKind.LATENCY, nowMs = 4L)
        assertTrue(bg != null)
        gate.release(bg!!)
    }

    @Test
    fun inFlightFollowsLeaseStartAndEnd() = runBlocking {
        val gate = SpeedTestGate()
        val transitions = mutableListOf<Boolean>()
        gate.onInFlightChanged = { transitions += it }
        assertFalse(gate.inFlight.value)
        val lease = gate.acquire(SpeedTestOwner.MCP, ArbiterKind.LATENCY, nowMs = 10L)
        assertTrue(gate.inFlight.value)
        gate.release(lease)
        assertFalse(gate.inFlight.value)
        assertEquals(listOf(true, false), transitions)
        // withSlot drives the same transitions for the duration of the block.
        gate.withSlot(SpeedTestOwner.UI, ArbiterKind.LATENCY, nowMs = 11L) {
            assertTrue(gate.inFlight.value)
        }
        assertFalse(gate.inFlight.value)
        assertEquals(listOf(true, false, true, false), transitions)
    }

    @Test
    fun cancelCancelsOnlyTheLeasesOwnJob() = runBlocking {
        val gate = SpeedTestGate()
        val lease = gate.acquire(SpeedTestOwner.UI, ArbiterKind.DOWNLOAD, nowMs = 1L)
        val ownJob = launch { delay(60_000) }
        val otherJob = launch { delay(60_000) }
        gate.attachJob(lease, ownJob)
        // A different (fabricated) lease's handle must stay untouched.
        val otherLease = SpeedTestGate.Lease(999L, SpeedTestOwner.AUTO_SELECT, ArbiterKind.MIXED, 0L)
        gate.attachJob(otherLease, otherJob)
        assertTrue(gate.cancel(lease.id))
        assertTrue(ownJob.isCancelled)
        assertFalse(otherJob.isCancelled)
        assertFalse(gate.cancel(123456L))
        otherJob.cancel()
        gate.release(lease)
    }

    @Test
    fun sameOwnerNestsUnderActiveLease() = runBlocking {
        val gate = SpeedTestGate()
        val lease = gate.acquire(SpeedTestOwner.UI, ArbiterKind.LATENCY, nowMs = 1L)
        // A probe issued by the same owner while its run holds the slot
        // runs immediately (the run's workers share the run's lease).
        val value = gate.withSlot(SpeedTestOwner.UI, ArbiterKind.LATENCY, nowMs = 2L) { 7 }
        assertEquals(7, value)
        // A different owner still has to wait / yield.
        assertNull(gate.tryAcquire(SpeedTestOwner.AUTO_SELECT, ArbiterKind.MIXED, nowMs = 3L))
        gate.release(lease)
    }
}

/**
 * A2: the temporary-core generation guard ([CoreGenerationGuard]).
 * A probe may stop the core only while its own start's generation is
 * still current; a VPN start (or any stop) in between moves the
 * generation on and the probe's stop becomes a no-op.
 */
class CoreGenerationGuardTest {

    @Test
    fun ownerMayStopWhileGenerationCurrent() {
        val guard = CoreGenerationGuard()
        val mine = guard.beginInstance()
        assertTrue(guard.mayStop(mine))
    }

    @Test
    fun newerStartSupersedesTempCoreOwner() {
        val guard = CoreGenerationGuard()
        val tempCore = guard.beginInstance()
        // The VPN starts its own core in the probe's check-then-act window.
        val vpnCore = guard.beginInstance()
        assertFalse(guard.mayStop(tempCore))
        assertTrue(guard.mayStop(vpnCore))
    }

    @Test
    fun explicitStopRetiresGeneration() {
        val guard = CoreGenerationGuard()
        val mine = guard.beginInstance()
        guard.invalidate()
        assertFalse(guard.mayStop(mine))
        assertFalse(guard.mayStop(0L))
    }
}
