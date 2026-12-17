package com.hfrc.ottnavigator.uhdextreme.playback

import com.ape.crystalagent.quality.QualityMaster
import org.junit.Assert.*
import org.junit.Test

class ApePolicyTest {
    private val master = checkNotNull(QualityMaster.parse(javaClass.classLoader!!
        .getResourceAsStream("quality-master.json")!!.use { it.readBytes() }))
    private val policy = ApePolicy(master)
    private fun sample(at: Long, state: String="PLAYING", pos: Long=at, frames: Int=(at/20).toInt(),
                       buffer: Long=18000, epoch: Long=1, id: String="P4", target: Int=30000) =
        policy.evaluate(ApePolicy.Sample(epoch,id,at,state,pos,frames,buffer,target,null),1700000000L)
    @Test fun floorCannotOverrideLabTarget() {
        assertEquals("HOLD",sample(0)!!.decision)
        val low=sample(1000,buffer=3000)!!
        assertEquals(13333,low.floor)
        assertTrue(low.refill(3500))
        assertFalse(low.refill(3501))
        assertFalse(low.refill(999))
        assertEquals(6000,sample(2000,target=6000)!!.floor)
        assertNull(sample(3000,id="unknown"))
    }
    @Test fun audioProgressAloneIsNotVideo() {
        for (i in 0L..3) assertFalse(sample(i*1000,frames=80)!!.videoStill)
        val r=sample(4000,frames=80)!!
        assertTrue(r.videoStill)
        assertTrue(r.frozen(4000))
        assertFalse(r.frozen(6600))
        assertFalse(sample(5000,frames=80,epoch=2)!!.videoStill)
    }
    @Test fun frozenPlayerAndFreshReceipts() {
        for (i in 0L..3) assertFalse(sample(i*1000,pos=500,frames=10)!!.frozen(i*1000))
        val r=sample(4000,pos=500,frames=10)!!
        assertEquals("RECOVER_ZAP",r.decision)
        assertTrue(r.frozen(4000))
        assertFalse(sample(5000,"PAUSED",500,10)!!.frozen(5000))
    }
    @Test fun bufferingBeginsAtEachCutNotAtStartup() {
        for (i in 0L..16) sample(i*1000)
        for (i in 17L..28L) assertEquals("BUFFERING",sample(i*1000,"BUFFERING",16000,800)!!.state)
        assertEquals("STALLED",sample(29000,"BUFFERING",16000,800)!!.state)
        assertEquals("PLAYING",sample(30000)!!.state)
        assertEquals("BUFFERING",sample(31000,"BUFFERING")!!.state)
    }
    @Test fun pausedAndMissingCountersNeverInventProgress() {
        for (i in 0L..16L) assertFalse(sample(i*1000,"PAUSED",1000,50)!!.frozen(i*1000))
        for (i in 17L..25L) assertFalse(sample(i*1000,pos=-1,frames=-1)!!.frozen(i*1000))
    }
}
