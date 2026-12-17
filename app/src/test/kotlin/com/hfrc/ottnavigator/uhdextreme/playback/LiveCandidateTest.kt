package com.hfrc.ottnavigator.uhdextreme.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveCandidateTest {
    @Test fun onlyValidNewKeyCanClearMovingFloor() {
        val c = LiveCandidate(false)
        c.sample(true,false,1_000_000)
        c.sample(true,true,1_100_000,false)
        c.sample(true,true,-1)
        assertFalse(c.ready(null))
        c.sample(true,true,1_200_000)
        assertTrue(c.ready(null))
        assertTrue(c.ready(1_199_999))
        assertFalse(c.ready(1_200_000))
        c.sample(true,false,1_400_000)
        assertFalse(c.ready(1_300_000))
        c.sample(true,true,1_500_000)
        assertTrue(c.ready(1_300_000))
    }

    @Test fun audioBeforeOrAfterKeyMustMatchWithinQuarterSecond() {
        for (offset in listOf(-250_000L,0L,250_000L)) for (before in listOf(true,false)) {
            val c = LiveCandidate(true)
            if (before) c.sample(false,false,2_000_000+offset)
            c.sample(true,true,2_000_000)
            if (!before) c.sample(false,false,2_000_000+offset)
            assertTrue(c.ready(1_500_000))
        }
        val c = LiveCandidate(true)
        c.sample(false,true,749_999)
        c.sample(true,true,1_000_000)
        c.sample(false,false,1_250_001)
        c.sample(false,false,1_000_001,false)
        assertFalse(c.ready(null))
        c.sample(false,false,1_000_001)
        assertTrue(c.ready(null))
        c.sample(true,true,2_000_000)
        assertFalse(c.ready(null))
    }

    @Test fun senderWrapIsNotAResetAndAudioCanStraddleWrap() {
        val wrap = LiveEdgeClock.WRAP_US
        val c = LiveCandidate(true)
        c.sample(false,false,wrap-50_000)
        c.sample(true,true,40_000)
        assertTrue(c.ready(wrap-80_000))
        assertFalse(c.ready(wrap+90_000))
    }

    @Test fun discontinuityNeedsDistinctAdvancingVideoTimesInTheSameEpoch() {
        for (floor in listOf(1_000_000L,201_000_000L)) {
            val c = LiveCandidate(true)
            c.sample(true,true,101_000_000)
            c.sample(false,false,101_010_000)
            c.sample(true,false,101_020_000,false)
            c.sample(true,false,101_000_000)
            c.sample(true,false,100_980_000)
            assertFalse(c.ready(floor))
            c.sample(true,false,101_040_000)
            assertTrue(c.ready(floor))
            assertFalse(c.ready(191_000_000))
        }
    }

    @Test fun exactWindowAndBoundedAudioHistory() {
        val c = LiveCandidate(true)
        repeat(5000) { c.sample(false,false,it * 20_000L) }
        c.sample(true,true,100_000_000)
        assertTrue(c.ready(10_000_000))
        assertFalse(c.ready(9_999_999))
        c.sample(true,true,100_040_000)
        assertTrue(c.ready(9_999_999))
        c.sample(true,false,201_000_000)
        assertFalse(c.ready(null))
    }

    @Test fun segmentWindowIsSeparateFromTheShortIdleRetryDelay() {
        val p = BufferPolicy(24000,1500,3000)
        org.junit.Assert.assertEquals(4750,LiveReconnect.readWindow(p))
        org.junit.Assert.assertEquals(4500,LiveReconnect.readWindow(null))
        org.junit.Assert.assertEquals(6500,LiveReconnect.readWindow(p.copy(segmentMs=9000)))
        org.junit.Assert.assertEquals(500L,LiveReconnect.idle(8000L,5,1220L,p))
        org.junit.Assert.assertEquals(1000L,LiveReconnect.idle(8000L,999,0L,p))
    }

    @Test fun rollingRequiresVideoOverlapAndWatchdogRequiresFreshProgress() {
        val c = LiveCandidate(false)
        c.sample(true,true,2_000_000)
        assertFalse(c.mayRoll(null))
        assertFalse(c.mayRoll(2_900_000))
        c.sample(true,false,2_300_000)
        assertTrue(c.progressing(2_900_000))
        assertFalse(c.progressing(2_900_000))
        c.sample(true,false,2_450_000)
        assertTrue(c.progressing(2_900_000))
        c.sample(true,true,3_000_000)
        assertTrue(c.ready(2_900_000))
        c.sample(true,false,4_500_000)
        assertFalse(c.mayRoll(2_900_000))
    }
}
