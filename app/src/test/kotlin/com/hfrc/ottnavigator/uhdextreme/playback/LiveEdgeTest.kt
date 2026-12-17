package com.hfrc.ottnavigator.uhdextreme.playback

import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class LiveEdgeTest {
    @Test fun renderedFloorDoesNotFollowTwentySecondsOfQueuedVideo() {
        val first = LiveEdgeClock()
        first.map(0,-200_000_000L,true,true,256)
        first.submitted(2_000_000L)
        first.map(22_000_000L,-200_000_000L,true,true,256)
        assertEquals(202_000_000L,first.submittedUs)
        val next = LiveEdgeClock(first.submittedUs)
        assertEquals(10_000L,next.map(10_000,-204_000_000L,true,true,100))
        next.submitted(10_000)
        assertEquals(2_010_000L,next.firstDeltaUs())
    }

    @Test fun exactReplayAndLateAudioAreRejectedUntilNextRandomAccessPoint() {
        val gate = LiveEdgeClock(203_000_000L)
        for (i in 0L..4L) {
            val t = i * 1_000_000
            assertNull(gate.map(t,-200_000_000L,true,i <= 3,200))
            assertNull(gate.map(t,-200_000_000L,false,true,20))
        }
        assertEquals(10,gate.skipped)
        assertEquals(0L,gate.map(5_000_000L,-200_000_000L,true,true,200))
        assertNull(gate.map(4_900_000L,-200_000_000L,false,true,20))
        assertEquals(20_000L,gate.map(5_020_000L,-200_000_000L,false,true,20))
        gate.submitted(0)
        gate.submitted(40_000)
        assertEquals(2_000_000L,gate.firstDeltaUs())
        assertEquals(205_040_000L,gate.submittedUs)
    }

    @Test fun wrapsAndClockResetsAreDifferent() {
        val wrap = LiveEdgeClock(LiveEdgeClock.WRAP_US - 20_000)
        wrap.map(0,0,true,true,500)
        wrap.submitted(0)
        assertEquals(20_000L,wrap.firstDeltaUs())
        val reset = LiveEdgeClock(900_000_000L)
        assertEquals(0L,reset.map(0,0,true,true,500))
        reset.submitted(0)
        assertTrue(reset.discontinuity)
        assertNull(reset.firstDeltaUs())
    }

    @Test(expected = IOException::class) fun repeatedBodyCannotExhaustAllocator() {
        val clock = LiveEdgeClock(3_000_000L)
        repeat(14) { clock.map(0,0,true,true,1024*1024) }
    }

    @Test fun immediateThenBoundedAndResetOnlyOnHealthyProgress() {
        val r = LiveReturn()
        assertEquals(0L,r.retryDelay(200,3))
        assertEquals(250L,r.retryDelay(300,3))
        assertEquals(950L,r.firstFrame(1150))
        assertNull(r.firstFrame(1151))
        r.progress(1200,true)
        r.progress(5000,false)
        assertEquals(750L,r.retryDelay(15000,3))
        assertNull(r.retryDelay(19000,3))
        r.firstFrame(20000)
        r.progress(21000,true)
        r.progress(36000,true)
        assertEquals(0L,r.retryDelay(37000,3))
    }

    @Test fun shortRebufferAndPauseCancelPendingWatchdog() {
        val r = LiveUnderflow()
        assertFalse(r.expired(100,true))
        assertFalse(r.expired(499,true))
        assertFalse(r.expired(510,false))
        assertFalse(r.expired(520,true))
        assertTrue(r.expired(920,true))
        assertFalse(r.expired(1000,false))
    }

    @Test fun reconnectRespectsProfileResumeEvenWhenMedia3ReportsAnInitialStart() {
        val r = LiveReserve(24000,3000,500000)
        r.configure(1500,3000,24000)
        r.reset(true)
        assertFalse(r.ready(349,false,0))
        assertFalse(r.ready(350,false,0))
        assertFalse(r.ready(465,false,0))
        assertFalse(r.ready(2999,false,0))
        assertTrue(r.ready(3000,false,0))
        assertFalse(r.ready(350,true,0))
        assertTrue(r.load(18000,0))
        assertFalse(r.load(24000,0))
        r.reset()
        assertFalse(r.ready(350,false,0))
        assertTrue(r.ready(1500,false,0))
    }

    @Test fun repeatedPlaylistCannotRestartThePreviousSegment() {
        val floor = PlaylistPoint("a",6,12_000L)
        assertFalse(floor.newer("a",6,null))
        assertFalse(floor.newer("b",90,11_000))
        assertTrue(floor.newer("a",7,null))
        assertTrue(floor.newer("b",1,12_001))
        assertTrue(floor.newer("b",1,null))
    }

    @Test fun networkAndEofAreNotNormalVodEndOrRangeResumes() {
        val wrapped = LiveBody(object : DataSource {
            var calls = 0
            override fun addTransferListener(transferListener: TransferListener) = Unit
            override fun open(dataSpec: DataSpec) = error("unneeded")
            override fun close() = Unit
            override fun getUri(): android.net.Uri? = null
            override fun read(buffer: ByteArray,offset:Int,length:Int): Int =
                when (++calls) { 1 -> length; 2 -> -1; else -> throw IOException() }
        })
        val b = ByteArray(188)
        assertEquals(0,wrapped.read(b,0,0))
        assertEquals(188,wrapped.read(b,0,188))
        listOf("eof","read").forEach { kind ->
            try { wrapped.read(b,0,188); fail("must signal a fresh live open") }
            catch(e: LiveBodyCut) { assertEquals(kind,e.kind) }
        }
    }

    @Test fun notifyOnReadWithoutWaitingForBufferToEmpty() {
        val events = mutableListOf<String>()
        val source = object : DataSource {
            override fun addTransferListener(transferListener: TransferListener) = Unit
            override fun open(dataSpec: DataSpec) = error("unneeded")
            override fun close() { events.add("release") }
            override fun getUri(): android.net.Uri? = null
            override fun read(buffer: ByteArray,offset:Int,length:Int): Int = -1
        }
        val wrapped = LiveBody(source,onCut = { events.add(it) })
        repeat(4) { assertEquals(-1,wrapped.read(ByteArray(188),0,188)) }
        assertEquals(listOf("release","eof"),events)
    }
}
