package com.hfrc.ottnavigator.uhdextreme.playback.net

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow

/**
 * One exponentially-weighted moving average, as implemented by hls.js `src/utils/ewma.ts`:
 *
 * ```
 * alpha      = exp(-ln(2) / halfLife)
 * adjAlpha   = alpha^weight
 * estimate   = (1 - adjAlpha) * value + adjAlpha * estimate
 * totalWeight= adjAlpha * totalWeight + weight
 * getEstimate= estimate / (1 - alpha^totalWeight)   // bias correction
 * ```
 *
 * `weight` is the sample duration in seconds. The bias correction matters for the first samples:
 * without it a single sample would be scaled down by its own weight.
 */
class Ewma(
    val halfLifeSeconds: Double,
    initialEstimate: Double = 0.0,
    initialWeight: Double = 0.0,
) {
    init {
        require(halfLifeSeconds > 0.0) { "halfLifeSeconds must be > 0" }
        require(initialEstimate >= 0.0) { "initialEstimate must be >= 0" }
        require(initialWeight >= 0.0) { "initialWeight must be >= 0" }
    }

    /** Decay constant: a sample one half-life old keeps half its weight. */
    val alpha: Double = exp(-ln(2.0) / halfLifeSeconds)

    private var rawEstimate: Double = initialEstimate
    var totalWeight: Double = initialWeight
        private set

    fun sample(weight: Double, value: Double) {
        require(weight > 0.0) { "weight must be > 0" }
        require(value >= 0.0) { "value must be >= 0" }
        val adjustedAlpha = alpha.pow(weight)
        rawEstimate = (1.0 - adjustedAlpha) * value + adjustedAlpha * rawEstimate
        totalWeight = adjustedAlpha * totalWeight + weight
    }

    /** Bias-corrected estimate. Returns 0 until the first sample. */
    fun getEstimate(): Double {
        if (totalWeight <= 0.0) return 0.0
        val zeroFactor = 1.0 - alpha.pow(totalWeight)
        return if (zeroFactor <= 0.0) 0.0 else rawEstimate / zeroFactor
    }
}
