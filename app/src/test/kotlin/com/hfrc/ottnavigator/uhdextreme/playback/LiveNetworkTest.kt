package com.hfrc.ottnavigator.uhdextreme.playback

import com.hfrc.ottnavigator.uhdextreme.module.lua.LiveLuaPolicy
import java.io.File
import java.io.IOException
import java.io.ByteArrayInputStream
import org.junit.Assert.*
import org.junit.Test

class LiveNetworkTest {
    private fun script() = LiveLuaPolicy(File("../module/lua/src/main/assets/live-qoe.lua").readBytes())

    @Test fun lossEscalatesBeforeEmptyThenSettlesAfterRefill() {
        val window = LiveNetwork()
        val lua = script()
        val plan = RefillPlan(24000,6,24000,24700)
        fun at(t: Long,ms: Int, bytes: Long = 0, loading: Boolean = true) =
            window.step(lua,t,ms,24000,plan,bytes,if(bytes > 0) t else 0L,loading)
        assertEquals(1,at(0,9400).level)
        assertEquals(2,at(600,8800).level)
        assertEquals(3,at(1200,8200).level)
        assertEquals(6,at(1800,7600).reads)
        assertEquals(4,at(2400,7000).level)
        assertEquals(2,at(3000,10000,3000000).level)
        assertEquals(1,at(3600,21000,12000000).level)
        assertEquals(0,at(4200,24200,15000000,false).level)
    }

    @Test fun deliberateThrottleAndSuspendedSamplingCannotTriggerRenewal() {
        val window = LiveNetwork()
        val lua = script()
        for (i in 0..8) {
            val r = window.step(lua,i*600L,6800-i*600,24000,RefillPlan(24000),0,0,false)
            assertTrue(r.level < 3)
            assertEquals(0,r.silent)
        }
        assertTrue(window.step(lua,8900,500,24000,RefillPlan(24000),0,0,true).level < 3)
    }

    @Test fun serialPrefetchKeepsEveryByteEvenWhenBurstStops() {
        val input = ByteArray(600000) { (it%251).toByte() }
        val source = ByteArrayInputStream(input)
        val meter = LiveTraffic().apply { reads = 6 }
        val reader = LiveReadAhead(meter,source::available,source::read)
        val out = ByteArray(input.size)
        var done = reader.read(out,0,188)
        assertEquals(5L,meter.extraReads)
        assertEquals(6*32768,input.size-source.available())
        meter.reads = 1
        while (done < out.size) {
            val n = reader.read(out,done,minOf(137,out.size-done))
            assertTrue(n>0)
            done += n
        }
        assertEquals(-1,reader.read(out,0,1))
        assertArrayEquals(input,out)
    }

    @Test fun neverIssueAnExtraBlockingReadOrLoseBytesOnIOException() {
        val meter = LiveTraffic().apply { reads = 12 }
        var available = 0
        var calls = 0
        val reader = LiveReadAhead(meter,{available}) { _,_,_ ->
            if (++calls > 2) throw IOException()
            188
        }
        val out = ByteArray(188)
        assertEquals(188,reader.read(out,0,188))
        assertEquals(1,calls)
        available = 188
        assertEquals(188,reader.read(out,0,188))
        assertEquals(3,calls)
        try { reader.read(out,0,188); fail("deferred error") } catch (_: IOException) { }
    }

    @Test fun pumpingResumesInsideDeadbandButNeverAboveTheCap() {
        val control = LiveReserve(30000,15000,1000)
        control.configure(1500,3000,27000)
        assertFalse(control.load(27000,0))
        assertFalse(control.load(26500,0))
        control.demand(1,30000)
        assertTrue(control.load(26500,0))
        control.demand(2,40000)
        assertTrue(control.load(28500,0))
        assertFalse(control.load(29100,1000))
        assertFalse(control.load(30000,0))
        control.demand(0,30000)
        assertFalse(control.load(27000,0))
    }

    @Test fun noRateLimitOrDeniedAccessLoopAndOnlyFreshRequestsAccepted() {
        listOf(401,403,410,429).forEach { assertTrue(LiveAccess.refused(it)) }
        listOf(null,408,500,503).forEach { assertFalse(LiveAccess.refused(it)) }
        val r = LiveReturn()
        assertEquals(listOf(0L,250L,750L,2000L,4000L,8000L,8000L,null),
            (1..8).map { r.retryDelay(it*10000L,7) })
        val meter = LiveTraffic()
        meter.renewAt = 500
        assertTrue(meter.shouldRenew(600))
        assertFalse(meter.shouldRenew(1800))
        assertFalse(LiveTraffic().shouldRenew(600))
    }

    @Test fun cadenceIsMeasuredIndependentlyFromTheSenderClock() {
        val c = LiveEdgeClock()
        c.map(0,0,true,true,10)
        c.submitted(0,100000000L)
        c.submitted(40000,140000000L)
        c.submitted(80000,300000000L)
        assertEquals(160L,c.longestIntervalMs)
        assertEquals(80000L,c.submittedUs)
    }
}
