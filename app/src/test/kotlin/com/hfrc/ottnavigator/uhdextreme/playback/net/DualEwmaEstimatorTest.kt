package com.hfrc.ottnavigator.uhdextreme.playback.net

import com.hfrc.ottnavigator.uhdextreme.playback.AbrCalibration
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DualEwmaEstimatorTest {

    @Test
    fun `default estimate is 500 kbps until enough weight exists`() {
        val estimator = DualEwmaEstimator()
        assertEquals(500_000L, estimator.estimateBps())
        assertFalse(estimator.canEstimate())
        assertEquals(0L, estimator.sampleCount)
    }

    @Test
    fun `short samples are filtered`() {
        val estimator = DualEwmaEstimator()
        assertFalse("49 ms is below the 50 ms minDelay", estimator.sample(49L, 125_000L))
        assertFalse("zero bytes", estimator.sample(1000L, 0L))
        assertFalse("zero duration", estimator.sample(0L, 125_000L))
        assertEquals(500_000L, estimator.estimateBps())
        assertFalse(estimator.canEstimate())
        assertEquals(0L, estimator.sampleCount)
    }

    @Test
    fun `one valid sample produces exactly its bitrate after bias correction`() {
        val estimator = DualEwmaEstimator()
        // 125_000 bytes in 1000 ms = 1_000_000 bits/s.
        assertTrue(estimator.sample(1000L, 125_000L))
        assertTrue(estimator.canEstimate())
        assertEquals(1_000_000L, estimator.fastEstimateBps())
        assertEquals(1_000_000L, estimator.slowEstimateBps())
        assertEquals(1_000_000L, estimator.estimateBps())
        assertEquals(1L, estimator.sampleCount)
    }

    @Test
    fun `final estimate is min of fast and slow`() {
        val estimator = DualEwmaEstimator()
        // Fast rise then a drop: the two tracks differ, and the estimate must be their minimum.
        assertTrue(estimator.sample(1000L, 500_000L)) // 4 Mbps
        assertTrue(estimator.sample(1000L, 125_000L)) // 1 Mbps
        assertTrue(estimator.fastEstimateBps() != estimator.slowEstimateBps())
        assertEquals(
            minOf(estimator.fastEstimateBps(), estimator.slowEstimateBps()),
            estimator.estimateBps(),
        )
        assertTrue(estimator.estimateBps() < 4_000_000L)
    }

    @Test
    fun `weight is the duration in seconds and both tracks accumulate it`() {
        val estimator = DualEwmaEstimator()
        assertTrue(estimator.sample(1000L, 125_000L))
        assertTrue(estimator.sample(3000L, 500_000L))
        val alphaFast = exp(-ln(2.0) / AbrCalibration.FAST_HALF_LIFE_SECONDS)
        val alphaSlow = exp(-ln(2.0) / AbrCalibration.SLOW_HALF_LIFE_SECONDS)
        assertEquals(alphaFast.pow(3.0) * 1.0 + 3.0, estimator.fastTotalWeight(), 1e-12)
        assertEquals(alphaSlow.pow(3.0) * 1.0 + 3.0, estimator.slowTotalWeight(), 1e-12)
    }

    @Test
    fun `a rising sequence does not let the fast estimate exceed the slow one silently`() {
        val estimator = DualEwmaEstimator()
        assertTrue(estimator.sample(1000L, 125_000L))
        assertTrue(estimator.sample(1000L, 500_000L))
        // Fast is more reactive, so on a rise it can be above slow; min() must still pick slow.
        assertEquals(
            minOf(estimator.fastEstimateBps(), estimator.slowEstimateBps()),
            estimator.estimateBps(),
        )
    }

    @Test
    fun `canEstimate becomes true after a valid sample`() {
        val estimator = DualEwmaEstimator()
        assertFalse(estimator.canEstimate())
        estimator.sample(1000L, 1L)
        assertTrue(estimator.canEstimate())
    }
}
