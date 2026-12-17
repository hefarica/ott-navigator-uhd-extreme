package com.hfrc.ottnavigator.uhdextreme.playback

import com.hfrc.ottnavigator.uhdextreme.module.shaders.ContourPass
import org.junit.Assert.*
import org.junit.Test

class ContourLabTest {
    @Test fun reaReservesInputAndTwoOutputTexturesPlusMargin() {
        assertEquals(128_751_616L,ContourLab.textureBytes(3840,2160,3840,2160))
        assertEquals(44_770_816L,ContourLab.textureBytes(1920,1080,1920,1080))
        assertEquals(Long.MAX_VALUE,ContourLab.textureBytes(0,480,1280,720))
        assertEquals(Long.MAX_VALUE,ContourLab.textureBytes(Int.MAX_VALUE,Int.MAX_VALUE,3840,2160))
    }

    @Test fun bothModesIncludeAllGradients() {
        for (m in 1..2) for (hdr in listOf(false,true)) {
            for(h in 350..2160) {
                assertTrue(ContourLab.policy(m,true,h,hdr))
                val gain=ContourLab.gain(h,m==2,hdr)
                assertTrue(gain in .50f..1.11f)
                if(h>350)assertTrue(gain<=ContourLab.gain(h-1,m==2,hdr))
            }
            for(h in listOf(-1,0,349,2161))assertFalse(ContourLab.policy(m,true,h,hdr))
        }
        assertEquals(166338560L,ContourLab.hdrBytes(3840,2160))
    }

    @Test fun originalAndOtherCatalogsNeverArm() {
        assertFalse(ContourLab.policy(0,true,720,false))
        assertFalse(ContourLab.policy(1,false,720,false))
        assertFalse(ContourLab.policy(3,true,720,false))
    }

    @Test fun eligibilityDependsOnSignalOnly() {
        for (direct in listOf(false,true)) for (supported in listOf(false,true))
        for (restricted in listOf(false,true)) for (sdr in listOf(false,true)) {
            val actual = ContourWindow.state(direct,supported,restricted,sdr)
            assertEquals(!direct && supported && !restricted && sdr, actual=="ARMED")
        }
        assertEquals("PROTECTED",ContourWindow.state(false,true,true,true))
        assertEquals("NATIVE",ContourWindow.state(true,true,false,true))
        assertEquals("TRANSFER_UNKNOWN",ContourWindow.state(false,true,false,false))
    }

    @Test fun aPassStaysArmedAcrossDroppedFramesHighCostAndTemperature() {
        val previous = ContourPass.current
        try {
            ContourPass.current = ContourPass(.32f,.20f)
            val budget = com.hfrc.ottnavigator.uhdextreme.module.shaders.LiveFrameBudget()
            budget.tune(0f,.16f)
            assertTrue(budget.sharpness>.16f)
            assertEquals(0f,budget.nativeFallbackRate(),0f)
            for (fps in listOf(25f,50f,60f)) {
                budget.newStream(fps)
                for (heat in 0..6) {
                    budget.thermalStatus(heat)
                    budget.dropped(50)
                    budget.sample(99_000_000)
                    budget.sample(99_000_000)
                    assertEquals(99_000_000L, budget.lastCostNs)
                    assertTrue(budget.level.ordinal > 0)
                    budget.sample(null)
                    assertNull(budget.lastCostNs)
                    assertTrue(budget.level.ordinal > 0)
                }
            }
        } finally { ContourPass.current = previous }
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
