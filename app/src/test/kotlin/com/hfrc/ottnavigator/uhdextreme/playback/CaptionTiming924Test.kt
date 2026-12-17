package com.hfrc.ottnavigator.uhdextreme.playback

import org.junit.Assert.*
import org.junit.Test

class CaptionTiming924Test {
    @Test fun delayAndAdvanceOnlyMoveTheTextClock() {
        assertEquals(20_000_000L,CaptionTiming924.textPositionUs(20_000_000L,0))
        assertEquals(19_900_000L,CaptionTiming924.textPositionUs(20_000_000L,100))
        assertEquals(20_100_000L,CaptionTiming924.textPositionUs(20_000_000L,-100))
    }
    @Test fun boundsAndSentinels() {
        assertEquals(0L,CaptionTiming924.textPositionUs(200_000L,5000))
        assertEquals(5_000_000L,CaptionTiming924.textPositionUs(10_000_000L,5200))
        assertEquals(15_000_000L,CaptionTiming924.textPositionUs(10_000_000L,-5200))
        assertEquals(Long.MIN_VALUE,CaptionTiming924.textPositionUs(Long.MIN_VALUE,5000))
    }
    @Test fun audioAndVideoReferenceAreOneBoundedTrim() {
        assertEquals(100,CaptionTiming924.manualAudioMs(50,50,false,false))
        assertEquals(0,CaptionTiming924.manualAudioMs(50,50,true,false))
        assertEquals(0,CaptionTiming924.manualAudioMs(500,50,true,true))
        assertEquals(12000,CaptionTiming924.manualAudioMs(11950,-1000,true,false))
        assertEquals(-12000,CaptionTiming924.manualAudioMs(-11950,-1000,false,false))
    }
}
