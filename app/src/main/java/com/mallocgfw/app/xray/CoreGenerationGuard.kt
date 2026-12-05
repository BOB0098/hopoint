package com.mallocgfw.app.xray

/**
 * A2: ownership generations for the single libXray core instance.
 *
 * The temporary-core latency probe (UDP-like nodes, VPN off) used to be
 * check-then-act: it checked "VPN not running", started a standalone
 * core, and its `finally` called `stop()` unconditionally. If a VPN
 * connect landed in the window between the check and the finally, the
 * probe's stop killed the VPN's just-started core — the singleton has
 * only one instance, so "stop" always stops whatever is newest.
 *
 * Every successful core start takes the next generation here (the VPN's
 * starts included, via the shared start path), and every explicit stop
 * invalidates the current generation. A temporary-core owner may stop
 * the core only while [mayStop] holds for the generation *its own*
 * start produced: if anything else started (or stopped) in between, the
 * generation has moved on and the owner's stop is a no-op.
 *
 * Pure and synchronized so the guard itself is unit-testable without
 * the native core.
 */
class CoreGenerationGuard {
    private var generation = 0L

    /** A new core instance started; returns its generation. */
    @Synchronized
    fun beginInstance(): Long = ++generation

    /** The generation of the instance believed to be running (0 = none ever started). */
    @Synchronized
    fun current(): Long = generation

    /** Something stopped the core outside an owner's guarded stop: the running instance's generation is retired. */
    @Synchronized
    fun invalidate() {
        generation++
    }

    /** True only while [ownerGeneration] is still the running instance's generation. */
    @Synchronized
    fun mayStop(ownerGeneration: Long): Boolean = ownerGeneration != 0L && ownerGeneration == generation
}
