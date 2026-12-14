package com.hfrc.ottnavigator.uhdextreme.playback

import com.hfrc.ottnavigator.uhdextreme.module.shaders.ContourPass
import org.junit.Assert.*
import org.junit.Test

class ContourLabTest {
    private val w = ContourWindow()
    private fun sample(time: Long, frames: Int, drops: Int=0, reserve: Long=7200L,
                       hot: Boolean=false, playing: Boolean=true) =
        w.check(time,frames,180,drops,reserve,24000,hot,playing)

    @Test fun reaReservesInputAndTwoOutputTexturesPlusMargin() {
        assertEquals(128_751_616L,ContourLab.textureBytes(3840,2160,3840,2160))
        assertEquals(44_770_816L,ContourLab.textureBytes(1920,1080,1920,1080))
        assertEquals(Long.MAX_VALUE,ContourLab.textureBytes(0,480,1280,720))
        assertEquals(Long.MAX_VALUE,ContourLab.textureBytes(Int.MAX_VALUE,Int.MAX_VALUE,3840,2160))
    }

    @Test fun fourKRequiresExplicitTrialAndSdr() {
        assertTrue(ContourLab.policy(1,true,1080,false))
        assertFalse(ContourLab.policy(1,true,2160,false))
        assertTrue(ContourLab.policy(2,true,2160,false))
        assertFalse(ContourLab.policy(2,true,2160,true))
        assertFalse(ContourLab.policy(2,true,2161,false))
        assertFalse(ContourLab.policy(1,true,0,false))
    }

    @Test fun originalAndOtherCatalogsNeverArm() {
        assertFalse(ContourLab.policy(0,true,720,false))
        assertFalse(ContourLab.policy(1,false,720,false))
        assertFalse(ContourLab.policy(3,true,720,false))
    }

    @Test fun actualFrameCountRequiredAfterAPauseOrReset() {
        assertEquals("WARMUP",sample(0,100))
        assertEquals("WARMUP",sample(180000,279))
        assertEquals("ARMED",sample(180020,280))
        assertEquals("PAUSED",sample(180040,280,playing=false))
        assertEquals("WARMUP",sample(180100,620))
        assertEquals("COUNTERS",sample(180120,0))
        assertEquals("WARMUP",sample(180140,200))
    }

    @Test fun reserveThermalAndDropHoldSixtySeconds() {
        assertEquals("RESERVE",sample(0,0,reserve=7199))
        assertEquals("THERMAL",sample(500,25,hot=true))
        assertEquals("DROPS",sample(1000,50,drops=1))
        assertEquals("COOLDOWN",sample(2000,100))
        assertEquals("COOLDOWN",sample(60999,3049))
        assertEquals("ARMED",sample(61000,3050))
    }

    @Test fun grainClassesLimitTheSamePassAndNeverInjectGrain() {
        assertEquals(0f,GrainX("G0_clean",0.045,0f,0.25f).amount(0.3f),0f)
        assertEquals(0.192f,GrainX("G1_light",0.060,1.2f,0.45f).amount(0.35f),0.0001f)
        assertEquals(0.128f,GrainX("G2_heavy",0.070,0.8f,0.3f).amount(0.35f),0.0001f)
        val p1 = GrainX("G3_upscale",0.075,2.5f,0.2f)
        assertEquals(0.32f,p1.amount(0.32f),0f)
        assertEquals(0.2f,p1.detail(0.23f),0f)
    }

    @Test fun noBandwidthSubstitutionForTrackBpp() {
        val g = GrainX("G3_upscale",0.075,2.5f,0.2f)
        assertEquals("OK",g.verdict(g.bpp(31_104_000,3840,2160,50.0)))
        assertEquals("GRAIN_RISK",g.verdict(g.bpp(31_103_999,3840,2160,50.0)))
        assertEquals("NO_DATA",g.verdict(g.bpp(-1,3840,2160,50.0)))
        assertEquals("NO_DATA",g.verdict(g.bpp(31_104_000,0,2160,50.0)))
        assertEquals("NO_DATA",g.verdict(g.bpp(31_104_000,3840,2160,Double.NaN)))
    }

    @Test fun retiredDrawIsNotAttributedToNewSession() {
        val a=ContourPass(0.3f,0.18f)
        val b=ContourPass(0.4f,0.2f)
        a.draws.incrementAndGet()
        assertEquals(0L,b.draws.get())
        assertTrue(runCatching { ContourPass(0.5f,0.1f) }.isFailure)
        assertTrue(runCatching { ContourPass(0.3f,0.26f) }.isFailure)
    }
}
