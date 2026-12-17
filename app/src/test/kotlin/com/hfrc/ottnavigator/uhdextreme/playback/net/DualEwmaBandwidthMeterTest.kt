package com.hfrc.ottnavigator.uhdextreme.playback.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DualEwmaBandwidthMeterTest {

    @Test
    fun `meter starts at the hlsjs default estimate and exposes a transfer listener`() {
        val meter = DualEwmaBandwidthMeter(clock = { 0L })
        assertEquals(500_000L, meter.bitrateEstimate)
        assertNotNull(meter.transferListener)
        assertEquals(0L, meter.sampleCount())
    }

    @Test
    fun `sample feeds the estimator and is visible through the BandwidthMeter contract`() {
        val meter = DualEwmaBandwidthMeter(clock = { 0L })
        assertTrue(meter.sample(1000L, 125_000L))
        assertEquals(1_000_000L, meter.bitrateEstimate)
        assertEquals(1L, meter.sampleCount())
    }

    @Test
    fun `short sample is rejected by the meter`() {
        val meter = DualEwmaBandwidthMeter(clock = { 0L })
        assertTrue(!meter.sample(40L, 125_000L))
        assertEquals(500_000L, meter.bitrateEstimate)
    }
}
