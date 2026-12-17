package com.hfrc.ottnavigator.uhdextreme.playback.net

import com.hfrc.ottnavigator.uhdextreme.playback.AbrCalibration
import kotlin.math.min
import kotlin.math.roundToLong

/**
 * Dual-track EWMA bandwidth estimator following hls.js `EwmaBandWidthEstimator`:
 *
 * - `fast` half-life 3 s (responsive), `slow` half-life 9 s (stable);
 * - final estimate is `min(fast, slow)`, so bandwidth drops are followed quickly and upgrades are
 *   conservative;
 * - before [canEstimate] the hls.js default estimate (500 kbps) is returned;
 * - samples shorter than [minDelayMs] are ignored. This is deliberately stricter than hls.js,
 *   which clamps the duration to `min(50 ms, bytes/100000)`; the task for this slice asked for a
 *   short-sample filter, and filtering avoids a tiny sample deforming the average.
 *
 * The estimator is pure Kotlin/Java (no Android types), so every formula is unit-testable.
 */
class DualEwmaEstimator(
    fastHalfLifeSeconds: Double = AbrCalibration.FAST_HALF_LIFE_SECONDS,
    slowHalfLifeSeconds: Double = AbrCalibration.SLOW_HALF_LIFE_SECONDS,
    val defaultEstimateBps: Long = AbrCalibration.DEFAULT_ESTIMATE_BPS,
    val minDelayMs: Long = AbrCalibration.MIN_DELAY_MS,
    val minWeightSeconds: Double = AbrCalibration.MIN_WEIGHT_SECONDS,
) {
    private val fast = Ewma(fastHalfLifeSeconds)
    private val slow = Ewma(slowHalfLifeSeconds)

    var sampleCount: Long = 0L
        private set

    /**
     * Feed one download sample. Returns true when it was accepted, false when it was filtered
     * (non-positive bytes or a duration below [minDelayMs]).
     *
     * @param durationMs observed download duration in milliseconds.
     * @param bytes bytes transferred.
     */
    fun sample(durationMs: Long, bytes: Long): Boolean {
        if (bytes <= 0L || durationMs < minDelayMs || durationMs <= 0L) return false
        val durationSeconds = durationMs / 1000.0
        val bandwidthBps = bytes * 8.0 / durationSeconds
        fast.sample(durationSeconds, bandwidthBps)
        slow.sample(durationSeconds, bandwidthBps)
        sampleCount++
        return true
    }

    /** hls.js returns the default estimate until at least [minWeightSeconds] of samples exist. */
    fun canEstimate(): Boolean = fast.totalWeight >= minWeightSeconds

    /** `min(fast, slow)` with hls.js default fallback; always a non-negative bitrate. */
    fun estimateBps(): Long {
        if (!canEstimate()) return defaultEstimateBps
        return min(fastEstimateBps(), slowEstimateBps()).coerceAtLeast(0L)
    }

    fun fastEstimateBps(): Long = fast.getEstimate().roundToLong().coerceAtLeast(0L)

    fun slowEstimateBps(): Long = slow.getEstimate().roundToLong().coerceAtLeast(0L)

    fun fastTotalWeight(): Double = fast.totalWeight

    fun slowTotalWeight(): Double = slow.totalWeight
}
