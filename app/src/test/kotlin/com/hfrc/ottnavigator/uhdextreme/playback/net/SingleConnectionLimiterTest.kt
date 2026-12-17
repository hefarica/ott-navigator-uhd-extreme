package com.hfrc.ottnavigator.uhdextreme.playback.net

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SingleConnectionLimiterTest {

    @Test
    fun `one permit serializes a second acquisition`() {
        val limiter = SingleConnectionLimiter(1)
        assertTrue(limiter.acquire(1000L))
        assertEquals(1, limiter.active)
        assertFalse("second slot must wait and time out", limiter.acquire(100L))
        limiter.release()
        assertEquals(0, limiter.active)
        assertTrue(limiter.acquire(1000L))
        limiter.release()
    }

    @Test
    fun `active count never exceeds the permit count under contention`() {
        val limiter = SingleConnectionLimiter(1)
        val maxObserved = AtomicInteger(0)
        val start = CountDownLatch(1)
        val done = CountDownLatch(2)
        repeat(2) {
            Thread {
                start.await()
                try {
                    if (limiter.acquire(2000L)) {
                        val active = limiter.active
                        maxObserved.updateAndGet { previous -> maxOf(previous, active) }
                        Thread.sleep(120L)
                        limiter.release()
                    }
                } finally {
                    done.countDown()
                }
            }.start()
        }
        start.countDown()
        assertTrue(done.await(5, TimeUnit.SECONDS))
        assertEquals("only one live connection", 1, maxObserved.get())
        assertEquals(0, limiter.active)
    }

    @Test
    fun `multiple permits allow the configured concurrency`() {
        val limiter = SingleConnectionLimiter(2)
        assertTrue(limiter.acquire(1000L))
        assertTrue(limiter.acquire(1000L))
        assertEquals(2, limiter.active)
        assertFalse(limiter.acquire(100L))
        limiter.release()
        limiter.release()
        assertEquals(0, limiter.active)
    }
}
