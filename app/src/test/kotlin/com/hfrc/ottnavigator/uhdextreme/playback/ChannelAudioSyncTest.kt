package com.hfrc.ottnavigator.uhdextreme.playback

import org.junit.Assert.*
import org.junit.Test

class ChannelAudioSyncTest {
    @Test fun zeroNeverTouchesTimingAndDelayDoesNotAccumulate() {
        val a = PcmAdjustment()
        repeat(300) { assertEquals(0,a.delta(0,48000,1024)) }
        repeat(5) { assertEquals(1920,a.delta(200,48000,1024)) }
        repeat(200) { assertEquals(0,a.delta(200,48000,1024)) }
        assertEquals(9600L,a.appliedFrames)
    }
    @Test fun advanceNeverDropsMoreThanOneInputAndUndoWorks() {
        val a = PcmAdjustment()
        repeat(4) { assertEquals(-1024,a.delta(-100,44100,1024)) }
        assertEquals(-314,a.delta(-100,44100,1024))
        repeat(4) { a.delta(0,44100,1024) }
        assertEquals(0L,a.appliedFrames)
    }
    @Test fun boundAndResetBetweenChannels() {
        val a = PcmAdjustment()
        repeat(350) { a.delta(Int.MAX_VALUE,48000,100) }
        assertEquals(576000L,a.appliedFrames)
        a.clear()
        assertEquals(0,a.delta(0,48000,100))
    }
}
