package com.hfrc.ottnavigator.uhdextreme.module.shaders
import com.hfrc.ottnavigator.uhdextreme.module.shaders.LiveFrameBudget.Level
import org.junit.Test
import org.junit.Assert.*

class LiveFrameBudgetTest {
    @Test fun highRateSwitchSkipsHistoryOnlyWhenTimersAreUnavailable() {
        val budget = LiveFrameBudget(50f)
        assertTrue(budget.spatialOnly(1920,1080))
        assertFalse(budget.spatialOnly(960,540))
        budget.sample(3000L)
        assertFalse(budget.spatialOnly(1920,1080))
        budget.newStream(25f)
        assertFalse(budget.spatialOnly(1920,1080))
    }

    @Test fun noTimerRequires120MeasuredFramesAndNeverPromotesDetail() {
        val b = LiveFrameBudget(50f)
        b.dropped(2)
        fun feed(n: Int) {
            b.sample(null)
            b.observeCadence(n*20_000L,n*20_000_000L)
        }
        repeat(119,::feed)
        assertEquals(Level.FIT,b.level)
        b.dropped(1)
        for (i in 119..237) feed(i)
        assertEquals(Level.FIT,b.level)
        feed(238)
        assertEquals(Level.MOBILE,b.level)
        for (i in 239..600) feed(i)
        assertEquals(Level.MOBILE,b.level)
        assertNull(b.lastCostNs)
    }

    @Test fun thermalOrSlowCadenceNeverPromotes() {
        val b = LiveFrameBudget(50f)
        b.thermalStatus(4)
        repeat(240) { b.observeCadence(it*20_000L,it*20_000_000L) }
        assertEquals(Level.FIT,b.level)
        b.thermalStatus(0)
        repeat(240) { b.observeCadence(it*20_000L,it*33_000_000L) }
        assertEquals(Level.FIT,b.level)
    }

    @Test fun estimatesMissingRateFromSteadyPtsOnly() {
        val b = LiveFrameBudget()
        b.newStream(-1f)
        repeat(9) { b.frame(it * 20_000L) }
        assertEquals(16_000_000L,b.limitNs)
        b.newStream(25f)
        repeat(15) { b.frame(it * 20_000L) }
        assertEquals(32_000_000L,b.limitNs)
    }
    @Test fun twoConsecutiveOverBudgetAnd120Stable() {
        val b = LiveFrameBudget(50f)
        assertEquals(16_000_000L,b.limitNs)
        b.sample(16_000_001)
        b.sample(16_000_000)
        b.sample(16_000_001)
        assertEquals(Level.MOBILE,b.level)
        b.sample(16_000_001)
        assertEquals(Level.FIT,b.level)
        repeat(119) { b.sample(200_000) }
        assertEquals(Level.FIT,b.level)
        b.sample(200_000)
        assertEquals(Level.MOBILE,b.level)
        repeat(120) { b.sample(200_000) }
        assertEquals(Level.DETAIL,b.level)
    }
    @Test fun thermalCapsDoNotOscillateOrPromoteOnCooling() {
        val b = LiveFrameBudget()
        repeat(120) { b.sample(1) }
        b.thermalStatus(3)
        b.thermalStatus(3)
        repeat(240) { b.sample(1) }
        assertEquals(Level.MOBILE,b.level)
        b.thermalStatus(4)
        repeat(120) { b.sample(1) }
        assertEquals(Level.FIT,b.level)
        b.thermalStatus(0)
        assertEquals(Level.FIT,b.level)
        repeat(120) { b.sample(1) }
        assertEquals(Level.MOBILE,b.level)
    }
    @Test fun missingTimingCannotPromoteAndNewStreamResetsHistory() {
        val b = LiveFrameBudget(60f)
        repeat(119) { b.sample(800) }
        b.sample(null)
        b.sample(800)
        assertEquals(Level.MOBILE,b.level)
        b.dropped(2)
        assertEquals(Level.FIT,b.level)
        b.newStream(24f)
        assertEquals(33_333_333L,b.limitNs)
        b.newStream(Float.NaN)
        assertEquals(26_666_666L,b.limitNs)
        b.sample(Long.MAX_VALUE)
        b.sample(null)
        b.sample(Long.MAX_VALUE)
        assertEquals(Level.MOBILE,b.level)
    }
}
