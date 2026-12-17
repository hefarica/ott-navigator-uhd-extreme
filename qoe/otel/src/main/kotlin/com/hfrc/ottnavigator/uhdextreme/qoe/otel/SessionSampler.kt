package com.hfrc.ottnavigator.uhdextreme.qoe.otel

import java.security.MessageDigest

/**
 * Deterministic session sampler for the OpenTelemetry QoE sink.
 *
 * Successful sessions are exported with a fixed probability (`ratio`, 0.1 = 10%); sessions that
 * saw any error are exported at 100% by [ErrorSink] regardless of this sampler.
 *
 * The decision derives from a SHA-256 of the session id instead of `Random`, so it is stable
 * across processes, restarts and test runs: the same session id always gets the same decision.
 * The bucket is uniform in `0 until 10_000`, so a ratio of 0.1 selects exactly the 1,000
 * smallest buckets.
 */
object SessionSampler {

    private const val BUCKETS = 10_000L

    /** Whether [sessionId] is sampled for [ratio] (0.0 never, 1.0 always). */
    fun sample(sessionId: String, ratio: Double): Boolean {
        if (ratio <= 0.0) return false
        if (ratio >= 1.0) return true
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(sessionId.toByteArray(Charsets.UTF_8))
        var value = 0L
        for (index in 0 until 8) {
            value = (value shl 8) or (digest[index].toLong() and 0xFFL)
        }
        val bucket = (value ushr 1) % BUCKETS
        return bucket < (ratio * BUCKETS).toLong()
    }
}
