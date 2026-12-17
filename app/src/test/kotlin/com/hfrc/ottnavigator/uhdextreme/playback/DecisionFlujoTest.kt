package com.hfrc.ottnavigator.uhdextreme.playback

import org.junit.Test
import org.junit.Assert.*

class DecisionFlujoTest {
    @Test fun oldPanelAndTransportKeepSingleOwner() {
        for (i in 0 until 256) {
            fun bit(n:Int) = (i and (1 shl n)) != 0
            val ok = DecisionFlujo.allow(bit(0),bit(1),bit(2),bit(3),bit(4),
                if(bit(5)) 3 else 2,if(bit(6)) 751L else 750L,bit(7))
            assertEquals(bit(2) && !bit(3) && !bit(4) &&
                (bit(0) || (bit(1) && !bit(5) && (!bit(6)||!bit(7)))),ok)
        }
    }
    @Test fun radioHistoryNeedsActualDemand() {
        assertEquals("NO_CONCLUSION",DecisionFlujo.reason(0,0,false,false,"QUEUE_NOT_SERVED","EXCLUDED",false))
        assertEquals("DELIVERY_BLOCKED",DecisionFlujo.reason(0,0,false,true,"QUEUE_NOT_SERVED","STALL",true))
        assertEquals("MEDIA_NOT_ADVANCING",DecisionFlujo.reason(0,0,false,true,"SERVED_NO_GROWTH","STALL",true))
        for (code in listOf(401,403,407,429)) assertEquals("HTTP_REJECTED",
            DecisionFlujo.reason(code,0,false,true,"QUEUE_NOT_SERVED","STALL",true))
        assertEquals("CHECK_ACCOUNTING",DecisionFlujo.reason(0,1,false,true,"MOVING","PROGRESS",false))
    }
    @Test fun llIsBoundedAndOnlyAfterConfirmation() {
        assertEquals(180,DecisionFlujo.target(180,false,360,200,5))
        assertEquals(3,DecisionFlujo.target(180,true,360,200,5))
        assertEquals(8,DecisionFlujo.target(180,true,360,2000,5000))
        assertEquals(4,DecisionFlujo.target(30,true,4,1500,1500))
    }
    @Test fun noCrossTalkBetweenPtsAndSchedule() {
        val p=PulsoVideo()
        assertNull(p.read())
        p.accept(100L,9000L,1000000L)
        p.accept(20100L,9999L,2000000L)
        assertArrayEquals(longArrayOf(2,100,20100,2000000,9999,0,0,20000,1000000),p.read())
        assertNull(p.read())
        p.accept(20100L,5555L,2100000L)
        p.accept(20000L,7777L,2200000L)
        assertArrayEquals(longArrayOf(2,20100,20000,2200000,7777,1,1,0,100000),p.read())
        assertNull(PulsoVideo().read())
    }
    @Test fun reserveHoldsImportedTargetAcrossForecastAndReleasesOnZap() {
        val r=LiveReserve(180000,1000,1000000)
        r.profile(24000,400,1200)
        r.protect(180000,999999,false,750)
        assertEquals(24000,r.target)
        assertFalse(r.ready(399,false,0))
        assertTrue(r.ready(400,false,0))
        assertFalse(r.load(24000,2000))
        assertTrue(r.load(22500,2000))
        assertFalse(r.load(3000,1000000))
        r.reset(false)
        r.configure(1500,3000,90000)
        assertEquals(90000,r.target)
    }
    @Test fun neverChargeAnotherSourceOrAnUnmeasuredFrame() {
        val a=longArrayOf(10,1600,2)
        assertNull(DecisionFlujo.work(null,a,true))
        assertNull(DecisionFlujo.work(a,longArrayOf(0,0,2),true))
        assertNull(DecisionFlujo.work(a,longArrayOf(50,4000,1),true))
        assertNull(DecisionFlujo.work(a,a,false))
        assertNull(DecisionFlujo.work(a,longArrayOf(11,-1,2),true))
        assertArrayEquals(longArrayOf(2,375),DecisionFlujo.work(a,longArrayOf(12,1975,2),true))
    }
    @Test fun earlierRefillRespectsCapAndReset() {
        val r=LiveReserve(12000,1000,90000)
        r.protect(12000,90000,false,1000)
        assertFalse(r.load(12000,0))
        assertFalse(r.load(11150,0))
        assertEquals(180,r.visualLead(180))
        assertTrue(r.load(11150,0))
        assertFalse(r.load(11150,90000))
        assertEquals(750,r.visualLead(1600))
        r.reset()
        r.protect(12000,90000,false,1000)
        assertFalse(r.load(12000,0))
        assertFalse(r.load(11150,0))
        r.protect(12000,90000,true,250)
        assertEquals(0,r.visualLead(500))
        assertFalse(r.load(11800,0))
        assertTrue(r.load(11750,0))
    }
}
