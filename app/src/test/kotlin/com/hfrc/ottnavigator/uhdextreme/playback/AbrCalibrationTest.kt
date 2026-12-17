package com.hfrc.ottnavigator.uhdextreme.playback

import com.hfrc.ottnavigator.uhdextreme.playback.net.DualEwmaBandwidthMeter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AbrCalibrationTest {

    @Test
    fun `calibration values are the documented hlsjs defaults`() {
        assertEquals(3.0, AbrCalibration.FAST_HALF_LIFE_SECONDS, 0.0)
        assertEquals(9.0, AbrCalibration.SLOW_HALF_LIFE_SECONDS, 0.0)
        assertEquals(500_000L, AbrCalibration.DEFAULT_ESTIMATE_BPS)
        assertEquals(50L, AbrCalibration.MIN_DELAY_MS)
        assertEquals(0.001, AbrCalibration.MIN_WEIGHT_SECONDS, 0.0)
        assertEquals(0.95f, AbrCalibration.BANDWIDTH_FRACTION)
        assertEquals(0.7, AbrCalibration.UP_FACTOR, 0.0)
        assertEquals(10_000, AbrCalibration.MIN_DURATION_FOR_QUALITY_INCREASE_MS)
        assertEquals(25_000, AbrCalibration.MAX_DURATION_FOR_QUALITY_DECREASE_MS)
    }

    @Test
    fun `plan carries the exact meter instance into the Media3 wiring contract`() {
        val meter = DualEwmaBandwidthMeter(clock = { 0L })
        val plan = AbrCalibration.plan(meter)
        assertSame("PlaybackController passes this exact instance to setBandwidthMeter", meter, plan.meter)
        assertEquals(0.95f, plan.bandwidthFraction)
        assertEquals(10_000, plan.minDurationForQualityIncreaseMs)
        assertEquals(25_000, plan.maxDurationForQualityDecreaseMs)
    }

    @Test
    fun `default plan uses the dual EWMA meter`() {
        val plan = AbrCalibration.plan()
        assertTrue(plan.meter is DualEwmaBandwidthMeter)
        assertEquals(500_000L, plan.meter.bitrateEstimate)
    }

    @Test
    fun `upgrade veto needs the hlsjs up-factor headroom`() {
        // estimate * 0.7 < levelBitrate => veto.
        assertTrue(AbrCalibration.upgradeVetoed(levelBitrateBps = 1_000_000L, estimateBps = 1_400_000L))
        assertTrue(AbrCalibration.upgradeVetoed(1_000_000L, 700_000L))
        assertFalse(AbrCalibration.upgradeVetoed(1_000_000L, 1_500_000L))
        assertFalse(AbrCalibration.upgradeVetoed(1_000_000L, 2_000_000L))
    }
}
