package com.hfrc.ottnavigator.uhdextreme.playback

import org.junit.Assert.*
import org.junit.Test

class LiveOverlapTest {
    @Test fun prefixOfNextFrameSurvivesDiscard() {
        val b = OverlapBuffer(8192)
        repeat(80) {
            b.append(ByteArray(5000) { 2 },0,5000)
            b.append(byteArrayOf(8,9,10),0,3)
            b.discard(3)
            assertArrayEquals(byteArrayOf(8,9,10),b.bytes.copyOf(b.size))
        }
        assertTrue(b.bytes.size <= 8192)
    }

    @Test(expected=StaleLiveTransport::class) fun brokenReaderCannotGrowWithoutBound() {
        val b = OverlapBuffer(1024)
        repeat(3) { b.append(ByteArray(512),0,512) }
    }

    @Test fun largeOverlapIsConsumedOnceUntilFreshKeyAndAlignedAudio() {
        val c = LiveEdgeClock(20_000_000L)
        repeat(1001) {
            assertNull(c.map(it * 20_000L,0,true,it%50==0,40_000,true))
            assertNull(c.map(it * 20_000L,0,false,true,512,true))
        }
        assertTrue(c.discardedBytes > 38L*1024*1024)
        assertNull(c.map(20_020_000,0,true,false,10,true))
        assertEquals(0L,c.map(21_000_000,0,true,true,100,true))
        assertEquals(20_000L,c.map(21_020_000,0,false,true,150,true))
        c.submitted(0)
        assertEquals(1_000_000L,c.firstDeltaUs())
    }

    @Test(expected=StaleLiveTransport::class) fun duplicateFramesStillBreakOutOfDeadBody() {
        val c = LiveEdgeClock(20_000_000L)
        repeat(14) { c.map(0,0,true,true,1024*1024,true) }
    }

    @Test fun partialBufferCannotWaitForeverAndPauseDoesNotTrigger() {
        val w = LiveBufferWatch()
        assertFalse(w.expired(0,true,9000,700))
        assertFalse(w.expired(4900,true,9000,900))
        assertFalse(w.expired(6000,true,9000,900))
        assertTrue(w.expired(9900,true,9000,900))
        assertFalse(w.expired(20000,false,9000,900))
        assertFalse(w.expired(30000,true,9000,900))
        assertFalse(w.expired(35000,true,10100,500))
    }
    @Test fun anomalousProtocolHasProgressiveCooldown() {
        assertEquals(listOf(8000L,15000L,30000L,30000L),(1..4).map(LiveReconnect::serviceWait))
    }
}
