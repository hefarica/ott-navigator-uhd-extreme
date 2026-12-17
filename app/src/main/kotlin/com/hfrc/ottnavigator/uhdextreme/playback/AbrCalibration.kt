package com.hfrc.ottnavigator.uhdextreme.playback

import androidx.media3.exoplayer.upstream.BandwidthMeter
import com.hfrc.ottnavigator.uhdextreme.playback.net.DualEwmaBandwidthMeter

/**
 * hls.js ABR calibration values, mapped to the Media3 APIs that actually exist.
 *
 * hls.js defaults (see `hlsDefaultConfig` and `ewma-bandwidth-estimator.ts`):
 * `abrEwmaFastLive/VoD=3`, `abrEwmaSlowLive/VoD=9`, `abrEwmaDefaultEstimate=500000`,
 * `abrBandWidthFactor=0.95`, `abrBandWidthUpFactor=0.7`.
 *
 * Media3 does not expose `abrBandWidthUpFactor` separately: `AdaptiveTrackSelection` uses one
 * bandwidth fraction for format filtering and applies duration thresholds to upgrades/downgrades.
 * The mapping here is therefore partial and is documented in `docs/ABR_CALIBRATION.md`.
 */
object AbrCalibration {

    /** hls.js `abrEwmaFastLive` / `abrEwmaFastVoD`. */
    const val FAST_HALF_LIFE_SECONDS: Double = 3.0

    /** hls.js `abrEwmaSlowLive` / `abrEwmaSlowVoD`. */
    const val SLOW_HALF_LIFE_SECONDS: Double = 9.0

    /** hls.js `abrEwmaDefaultEstimate`, bits/s (500 kbps). */
    const val DEFAULT_ESTIMATE_BPS: Long = 500_000L

    /** hls.js internal `minDelayMs_`. */
    const val MIN_DELAY_MS: Long = 50L

    /** hls.js internal `minWeight_`. */
    const val MIN_WEIGHT_SECONDS: Double = 0.001

    /** hls.js `abrBandWidthFactor`; Media3's `AdaptiveTrackSelection` bandwidth fraction. */
    const val BANDWIDTH_FRACTION: Float = 0.95f

    /** hls.js `abrBandWidthUpFactor`: not a 1:1 Media3 concept, kept for the decision helper. */
    const val UP_FACTOR: Double = 0.7

    /** Media3 conservative upgrade delay, in the same units as its factory. */
    const val MIN_DURATION_FOR_QUALITY_INCREASE_MS: Int = 10_000

    /** Media3 conservative downgrade delay. */
    const val MAX_DURATION_FOR_QUALITY_DECREASE_MS: Int = 25_000

    /**
     * Build the wiring contract consumed by `PlaybackController`: the exact meter is passed to
     * `ExoPlayer.Builder.setBandwidthMeter`, while the threshold values go to
     * `AdaptiveTrackSelection.Factory`.
     */
    fun plan(meter: BandwidthMeter = DualEwmaBandwidthMeter()): AbrPlan = AbrPlan(
        meter = meter,
        bandwidthFraction = BANDWIDTH_FRACTION,
        minDurationForQualityIncreaseMs = MIN_DURATION_FOR_QUALITY_INCREASE_MS,
        maxDurationForQualityDecreaseMs = MAX_DURATION_FOR_QUALITY_DECREASE_MS,
    )

    /**
     * hls.js `_findBestLevel` upgrade veto: a higher level is refused while
     * `estimate * abrBandWidthUpFactor < levelBitrate`.
     *
     * This helper documents the hls.js rule; Media3's selector does not call it (Media3 has no
     * per-upgrade factor). It is unit-tested but not used to override Media3's selection.
     */
    fun upgradeVetoed(levelBitrateBps: Long, estimateBps: Long): Boolean =
        estimateBps.toDouble() * UP_FACTOR < levelBitrateBps.toDouble()
}

data class AbrPlan(
    val meter: BandwidthMeter,
    val bandwidthFraction: Float,
    val minDurationForQualityIncreaseMs: Int,
    val maxDurationForQualityDecreaseMs: Int,
)
