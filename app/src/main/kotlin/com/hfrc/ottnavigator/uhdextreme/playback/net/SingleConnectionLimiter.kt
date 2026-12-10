package com.hfrc.ottnavigator.uhdextreme.playback.net

import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Serializes HTTP connections when the panel advertises `max_connections = 1`.
 *
 * One permit is held from `open` until `close`; with `maxConnections = 1` a second data source
 * (another HLS segment, another channel) waits for the first one to release. The limiter is shared
 * by every data source built by the same playback factory, and its [active] counter is the test
 * evidence that only one connection is alive at a time.
 */
class SingleConnectionLimiter(maxConnections: Int) {

    val permits: Int = maxConnections.coerceAtLeast(1)

    private val semaphore = Semaphore(permits, true)
    private val activeCounter = AtomicInteger(0)

    /** Live connections right now. */
    val active: Int
        get() = activeCounter.get()

    /**
     * Acquire one connection slot. Returns false on timeout or interrupt; a cancelled playback
     * must not block forever waiting for a stale slot.
     */
    fun acquire(timeoutMs: Long): Boolean {
        if (timeoutMs <= 0L) return false
        return try {
            val acquired = semaphore.tryAcquire(timeoutMs, TimeUnit.MILLISECONDS)
            if (acquired) activeCounter.incrementAndGet()
            acquired
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
    }

    /** Release a slot acquired with [acquire]; never go negative or release more than permits. */
    fun release() {
        if (semaphore.availablePermits() < permits) {
            activeCounter.updateAndGet { current -> if (current > 0) current - 1 else 0 }
            semaphore.release()
        }
    }
}
