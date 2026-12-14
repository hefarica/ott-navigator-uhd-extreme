package com.hfrc.ottnavigator.uhdextreme.playback

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.roundToLong

class AdaptiveCadenceTest {
    private fun feed(target: AdaptiveCadence, rate: Double, frames: Int = 150) {
        repeat(frames) {
            val timestamp = (it * 1_000_000 / rate).roundToLong()
            target.onFrame(timestamp, timestamp / 1000)
        }
    }
    @Test fun preservesRatesAndFractions() {
        for (rate in listOf(24000.0/1001, 24.0, 25.0, 30000.0/1001, 30.0, 50.0, 60000.0/1001, 60.0)) {
            val c = AdaptiveCadence()
            feed(c, rate)
            assertEquals(rate, requireNotNull(c.observed((149_000 / rate).toLong())), 0.002)
        }
    }
    @Test fun shortStaleAndMixedSamplesCannotClaimAStableCadence() {
        val c = AdaptiveCadence()
        feed(c, 60.0, 50)
        assertNull(c.observed(850))
        c.reset(); feed(c, 50.0)
        assertNull(c.observed(5000))
        c.reset()
        var pts = 0L
        repeat(180) { pts += if (it % 2 == 0) 16000 else 30000; c.onFrame(pts, pts / 1000) }
        assertNull(c.observed(pts / 1000))
    }
    @Test fun newChannelOrInvalidPtsResetsEvidence() {
        val c = AdaptiveCadence()
        feed(c, 50.0); assertNotNull(c.observed(3000)); c.reset(); assertNull(c.observed(3000))
        feed(c, 60.0); c.onFrame(0, 2500); assertNull(c.observed(2500))
    }
    @Test fun multiplesDistinguishFractionalFromInteger() {
        assertEquals(true, AdaptiveCadence.nearMultiple(25.0, 50.0))
        assertEquals(true, AdaptiveCadence.nearMultiple(60000.0/1001, 59.94))
        assertEquals(false, AdaptiveCadence.nearMultiple(60000.0/1001, 60.0))
        assertEquals(false, AdaptiveCadence.nearMultiple(25.0, 60.0))
        assertNull(AdaptiveCadence.nearMultiple(null, 60.0))
    }
    @Test fun switchingTracksAndClockGapsClearEvidence() {
        val monitor = AdaptiveCadence()
        for (i in 0..80) monitor.onFrame(20_000L * i, i * 20L, "track-1")
        assertEquals(50.0, requireNotNull(monitor.observed(1600)), 0.001)
        monitor.onFrame(1_620_000L, 1620L, "track-2")
        assertNull(monitor.observed(1620L))
        for (i in 0..90) monitor.onFrame(2_000_000L + (i * 1e6 / 60).roundToLong(), 2000L + i * 16L, "track-2")
        assertEquals(60.0, requireNotNull(monitor.observed(3460)), 0.005)
        monitor.onFrame(3_516_666L, 5200, "track-2")
        assertNull(monitor.observed(5200))
    }
}
