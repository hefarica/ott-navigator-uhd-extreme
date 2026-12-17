package com.hfrc.ottnavigator.uhdextreme.playback.net

import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics
import kotlin.random.Random

/**
 * Exponential backoff with jitter and a ceiling, derived only from the frozen mechanics contract:
 *
 * - attempts: [Mechanics.Buffering.retry_times];
 * - base delay: [Mechanics.Buffering.quick_switch] (ms);
 * - ceiling: base shifted by (attempts-1), i.e. the last nominal delay; jitter never lifts a
 *   delay above the ceiling;
 * - jitter: a bounded random addition of up to half the base delay.
 *
 * No product number is invented here. Only 5xx, timeout and network failures are retried; 403 and
 * 404 go through the injectable URL hooks instead, and other 4xx/unknown failures fail fast.
 */
class HttpRetryPolicy(
    val maxRetries: Int = Mechanics.Buffering.retry_times,
    val baseDelayMs: Long = Mechanics.Buffering.quick_switch.toLong(),
    private val random: Random = Random.Default,
) {
    init {
        require(maxRetries >= 0) { "maxRetries must be >= 0" }
        require(baseDelayMs >= 0) { "baseDelayMs must be >= 0" }
    }

    /** Nominal ceiling of the exponential sequence; 0 when no retry is configured. */
    val ceilingMs: Long =
        if (maxRetries <= 0 || baseDelayMs == 0L) 0L else baseDelayMs shl (maxRetries - 1)

    /** Jitter bound: half the base delay, i.e. a number the contract already fixes. */
    val jitterBoundMs: Long = baseDelayMs / 2

    fun shouldRetry(failure: HttpFailure): Boolean = when (failure.kind) {
        HttpFailureKind.SERVER_ERROR,
        HttpFailureKind.TIMEOUT,
        HttpFailureKind.NETWORK,
        -> true
        else -> false
    }

    /**
     * Delay before retry number [retryIndex] (0 = the first retry). The random addition stays
     * within [jitterBoundMs] and the result is clamped to [ceilingMs].
     */
    fun delayMs(retryIndex: Int): Long {
        if (maxRetries <= 0 || retryIndex < 0 || retryIndex >= maxRetries) return 0L
        val nominal = baseDelayMs shl retryIndex
        val jitter = if (jitterBoundMs > 0L) random.nextLong(0L, jitterBoundMs + 1L) else 0L
        return minOf(ceilingMs, nominal + jitter)
    }
}
