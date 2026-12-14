package com.hfrc.ottnavigator.uhdextreme.uhd.vpp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CadenceWindowTest {
    private val window = CadenceWindow()

    private fun ticks(first: Int, last: Int) {
        for (i in first..last) window.frame(i * 20_000_000L)
    }

    @Test fun uiPercentileAndMissedPeriodsAreIndependentOfDecoderDrops() {
        window.sample(50_000, 50.0, 100, 9)
        ticks(0, 44)
        ticks(46, 46)
        ticks(48, 48)
        ticks(50, 50)
        val stats = window.sample(51_000, 50.0, 125, 10)
        assertEquals(47, stats.uiFrames)
        assertEquals(40.0, stats.uiP95Ms!!, 0.001)
        assertEquals(3, stats.uiMissed)
        assertEquals(25, stats.videoRendered)
        assertEquals(1, stats.videoDropped)
        assertEquals(25.0, stats.videoFps!!, 0.001)

        // The boundary interval belongs exactly once to the new window.
        ticks(51, 100)
        val next = window.sample(52_000, 50.0, 150, 10)
        assertEquals(50, next.uiFrames)
        assertEquals(20.0, next.uiP95Ms!!, 0.001)
        assertEquals(0, next.uiMissed)
        assertEquals(0, next.videoDropped)
    }

    @Test fun absentOrResetCountersCannotGenerateZeroDrops() {
        assertNull(window.sample(0, null, 0, 0).videoDropped)
        assertNull(window.sample(1000, null, 0, 0).videoDropped)
        assertNull(window.sample(2000, null, null, null).videoFps)
        assertNull(window.sample(3000, null, 120, 2).videoDropped)
        assertNull(window.sample(4000, null, 130, 0).videoFps)
        assertNull(window.sample(5000, null, 3, 0).videoDropped)
        val resumed = window.sample(6250, null, 33, 0)
        assertEquals(24.0, resumed.videoFps!!, 0.001)
        assertNull(resumed.uiMissed)
        assertEquals(0.0, window.sample(7250, null, 33, 0).videoFps!!, 0.001)
        window.reset()
        assertNull(window.sample(8250, null, 1000, 0).videoRendered)
    }

    @Test fun refreshSwitchAndSuspendedUiInvalidateOnlyUiEvidence() {
        window.sample(0, 60.0, 0, 0)
        ticks(0, 50)
        val switched = window.sample(1000, 50.0, 25, 2)
        assertNull(switched.uiMissed)
        assertNull(switched.uiP95Ms)
        assertEquals(2, switched.videoDropped)
        ticks(51, 55)
        assertNull(window.sample(2000, 50.0, 50, 2).uiMissed)
        ticks(101, 150)
        assertEquals(0, window.sample(3000, 50.0, 75, 2).uiMissed)
    }

    @Test fun unknownRefreshNeverAssumesSixtyHz() {
        window.sample(0, null, 1, 0)
        ticks(0, 50)
        val stats = window.sample(1000, Double.NaN, 26, 0)
        assertNull(stats.refreshHz)
        assertNull(stats.uiMissed)
        assertEquals(20.0, stats.uiP95Ms!!, 0.001)
    }

    @Test fun overflowOrNonMonotonicTimeIsNotAValidMeasurement() {
        window.sample(0, 50.0, 10, 0)
        repeat(520) { window.frame(it * 2_000_000L) }
        assertNull(window.sample(1000, 50.0, 35, 0).uiP95Ms)
        ticks(51, 70)
        ticks(70, 100)
        assertNull(window.sample(2000, 50.0, 60, 1).uiMissed)
        assertNull(window.sample(2000, 50.0, 65, 1).videoFps)
        assertNull(window.sample(8000, 50.0, 90, 1).videoFps)
    }
}
