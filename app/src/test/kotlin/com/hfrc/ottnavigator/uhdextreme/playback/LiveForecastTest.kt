package com.hfrc.ottnavigator.uhdextreme.playback

import org.junit.Assert.*
import org.junit.Test

class LiveForecastTest {
    private val p = BufferPolicy(24000,1500,3000,minMs=15000,stallMs=750,
        floorBps=24700000, targetBps=38000000, maxBps=57000000)
    private val f = LiveForecast()
    private fun tick(t: Long, level: Long, bytes: Long = 1000*t, last: Long = t, load: Boolean = true,
                     returning: Boolean = false, key: String = "P1", rule: BufferPolicy = p) =
        f.sample(key,rule,t,bytes,last,t,level,load,true,returning,false,false,30000,false)

    @Test fun forecastBeforeLastSecondAndNeverDuringPlannedRest() {
        tick(0,8000)
        tick(500,7500,100,0)
        tick(1000,7000,100,0)
        val r = tick(1500,6500,100,0)
        assertTrue(r.prepare)
        assertEquals(12,r.reads)
        assertTrue(r.urgent)
        assertTrue(r.drainMs in 6000L..12000L)
        assertFalse(tick(2000,6000,100,0,false).prepare)
        assertFalse(tick(2500,5000,100,0,returning=true).prepare)
        assertEquals(1,tick(3000,30000,load=false).reads)
    }
    @Test fun learnsBoundedCostPerProfileWithoutChangingPreroll() {
        f.recovered("P1",51000)
        assertEquals(30000,tick(500,10000).goal)
        f.reset()
        assertEquals(24000,tick(1000,10000,key="P3").goal)
        assertEquals(24000,tick(1500,10000,rule=p.copy(lowLatency=true)).goal)
    }
    @Test fun sourcePacingIsLimitedToRealSustainedShortfall() {
        for (n in 0L..10L) assertFalse(tick(n*1000,7000).paced)
        assertTrue(tick(11000,7000).paced)
        assertFalse(tick(12000,21000).paced)
        assertFalse(tick(13000,2000,returning=true).paced)
    }
    @Test fun noIdleEightSecondsAfterOneAnomalousReplyWithOneSecondLeft() {
        assertEquals(350L,LiveReconnect.cooldown(1,1216,p))
        assertEquals(350L,LiveReconnect.cooldown(1,1880,p))
        assertEquals(1000L,LiveReconnect.cooldown(1,16350,p))
        assertEquals(1000L,LiveReconnect.cooldown(2,1216,p))
    }
    @Test fun oneSecondCeilingEvenWhenTheQueueIsEmpty() {
        val r = LiveReturn()
        for (n in 1..600) {
            val delay = checkNotNull(r.retryDelay(n*1000L,3,true))
            val idle = LiveReconnect.idle(delay,n,0,p)
            assertTrue(idle in 0..1000L)
            if (n <= 8) assertTrue(idle <= 500L)
            if (n == 1) assertEquals(0L,idle)
        }
    }
    @Test fun memoryIsNotReportedAsFullAndRefillStartsOnceFree() {
        val b = LiveReserve(30000,15000,10000)
        b.configure(1500,3000,24000)
        b.protect(27000,8000,true,750)
        assertFalse(b.load(7000,8000))
        assertEquals(LiveReserve.Phase.MEMORY,b.phase)
        assertTrue(b.load(7000,7500))
        assertFalse(b.load(27000,7800))
        assertEquals(LiveReserve.Phase.CRUISE,b.phase)
        assertFalse(b.load(26999,7800))
        assertTrue(b.load(26750,7800))
    }
    @Test fun headersAreAllowlistedWithEffectiveBounds() {
        assertNull(LiveHeaders.normalized("Authorization","anything"))
        assertNull(LiveHeaders.normalized("Range","bytes=200-"))
        assertNull(LiveHeaders.normalized("Accept","*/*\r\nInjected: x"))
        assertEquals("ultra-high", LiveHeaders.normalized("X-Request-Priority","ultra-high,high"))
        val rule = LabRule("P1",2160,24000,1500,3000,0f,2160,p,mapOf("X-Prefetch-Segments" to "30"))
        val h = LiveHeaders.build(rule,true,24000)
        assertEquals("6",h["X-Prefetch-Segments"])
        assertEquals("24000",h["X-Buffer-Target"])
        assertEquals("48000",h["X-Buffer-Max"])
        assertEquals("u=0, i",h["Priority"])
    }
}
