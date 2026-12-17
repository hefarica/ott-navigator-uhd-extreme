package com.hfrc.ottnavigator.uhdextreme.playback.net

import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpFailureRetryPolicyTest {

    @Test
    fun `status classification covers the contract cases`() {
        assertEquals(HttpFailureKind.FORBIDDEN, HttpFailureClassifier.fromStatus(403).kind)
        assertEquals(HttpFailureKind.NOT_FOUND, HttpFailureClassifier.fromStatus(404).kind)
        assertEquals(HttpFailureKind.CLIENT_ERROR, HttpFailureClassifier.fromStatus(418).kind)
        assertEquals(HttpFailureKind.SERVER_ERROR, HttpFailureClassifier.fromStatus(503).kind)
        assertEquals(HttpFailureKind.UNEXPECTED, HttpFailureClassifier.fromStatus(200).kind)
        assertEquals(503, HttpFailureClassifier.fromStatus(503).statusCode)
    }

    @Test
    fun `exception classification distinguishes timeout from network`() {
        assertEquals(HttpFailureKind.TIMEOUT, HttpFailureClassifier.fromException(SocketTimeoutException()).kind)
        assertEquals(HttpFailureKind.TIMEOUT, HttpFailureClassifier.fromException(InterruptedIOException()).kind)
        assertEquals(HttpFailureKind.NETWORK, HttpFailureClassifier.fromException(IOException("reset")).kind)
        assertEquals(HttpFailureKind.UNEXPECTED, HttpFailureClassifier.fromException(IllegalStateException()).kind)
    }

    @Test
    fun `only server timeout and network failures are retryable`() {
        val policy = HttpRetryPolicy(maxRetries = 3, baseDelayMs = 800L)
        assertTrue(policy.shouldRetry(HttpFailure(HttpFailureKind.SERVER_ERROR, 503)))
        assertTrue(policy.shouldRetry(HttpFailure(HttpFailureKind.TIMEOUT)))
        assertTrue(policy.shouldRetry(HttpFailure(HttpFailureKind.NETWORK)))
        assertFalse(policy.shouldRetry(HttpFailure(HttpFailureKind.FORBIDDEN, 403)))
        assertFalse(policy.shouldRetry(HttpFailure(HttpFailureKind.NOT_FOUND, 404)))
        assertFalse(policy.shouldRetry(HttpFailure(HttpFailureKind.CLIENT_ERROR, 418)))
    }

    @Test
    fun `defaults come from the mechanics contract`() {
        val policy = HttpRetryPolicy()
        assertEquals(com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics.Buffering.retry_times, policy.maxRetries)
        assertEquals(
            com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics.Buffering.quick_switch.toLong(),
            policy.baseDelayMs,
        )
    }

    @Test
    fun `backoff is exponential, jittered and capped`() {
        val policy = HttpRetryPolicy(maxRetries = 3, baseDelayMs = 800L, random = Random(7))
        val first = policy.delayMs(0)
        val second = policy.delayMs(1)
        val third = policy.delayMs(2)
        assertTrue(first in 800L..1200L)
        assertTrue(second in 1600L..2000L)
        assertEquals(policy.ceilingMs, third)
        assertEquals(3200L, policy.ceilingMs)
        assertEquals(400L, policy.jitterBoundMs)
        assertEquals(0L, policy.delayMs(-1))
        assertEquals(0L, policy.delayMs(3))
    }

    @Test
    fun `no retry policy never delays`() {
        val policy = HttpRetryPolicy(maxRetries = 0, baseDelayMs = 800L)
        assertEquals(0L, policy.ceilingMs)
        assertEquals(0L, policy.delayMs(0))
    }
}
