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

    // Limit only the first attempts after a live cut. Persistently slow paths
    // still get the original budget. A redirect belongs to the same attempt.
    private var consecutiveReturns = 0
    @Synchronized fun liveConnectBudget(configuredMs: Int, recovery: Boolean): Int {
        if (!recovery) consecutiveReturns = 0
        if (!recovery || configuredMs <= 0) return configuredMs
        consecutiveReturns = minOf(consecutiveReturns + 1, 3)
        return when (consecutiveReturns) {
            1 -> minOf(configuredMs, 1500)
            2 -> minOf(configuredMs, 2250)
            else -> configuredMs
        }
    }
    @Synchronized fun liveConnected() { consecutiveReturns = 0 }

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
            val start = System.nanoTime()
            var success=false
            do {
                val available = if (com.hfrc.ottnavigator.uhdextreme.net.TomaNet.enabled)
                    minOf(permits,com.hfrc.ottnavigator.uhdextreme.net.TomaNet.parallel,4) else permits
                val busy = activeCounter.get()
                if (busy < available && semaphore.tryAcquire()) {
                    if (activeCounter.compareAndSet(busy,busy+1)) success=true else semaphore.release()
                }
                if (!success) Thread.sleep(minOf(timeoutMs,5L))
            } while (!success && System.nanoTime()-start<TimeUnit.MILLISECONDS.toNanos(timeoutMs))
            success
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
