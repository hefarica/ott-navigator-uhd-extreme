package com.hfrc.ottnavigator.uhdextreme.playback

import com.hfrc.ottnavigator.uhdextreme.module.shaders.GlesSupport
import com.hfrc.ottnavigator.uhdextreme.module.shaders.UhdShaderPlanner
import com.hfrc.ottnavigator.uhdextreme.module.shaders.UhdShaderStageKind
import com.hfrc.ottnavigator.uhdextreme.module.shaders.UhdShaderStageSpec
import com.hfrc.ottnavigator.uhdextreme.uhd.effects.UhdEffectChain
import com.hfrc.ottnavigator.uhdextreme.uhd.effects.UhdEffectChainBuilder
import com.hfrc.ottnavigator.uhdextreme.uhd.effects.UhdEffectFacts
import com.hfrc.ottnavigator.uhdextreme.uhd.effects.UhdEffectKind
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.AspectRatio
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.UhdGeometryResolver
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.UhdSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UhdShaderPlannerTest {

    private fun chain(width: Int, height: Int) = UhdEffectChainBuilder.build(
        UhdGeometryResolver.resolve(UhdSource(width, height)),
        UhdEffectFacts(),
    )

    private fun plan(chain: UhdEffectChain, support: GlesSupport) = UhdShaderPlanner.plan(
        stages = chain.stages.map { stage ->
            UhdShaderStageSpec(
                kind = UhdShaderStageKind.valueOf(stage.kind.name),
                toWidth = stage.toWidth,
                toHeight = stage.toHeight,
            )
        },
        support = support,
        finalWidth = chain.finalWidth,
        finalHeight = chain.finalHeight,
    )

    @Test
    fun `480p and 720p keep every scale stage and CAS after the ladder`() {
        assertEquals(3, chain(854, 480).scaleStageCount)
        assertEquals(2, chain(1280, 720).scaleStageCount)
        for (chain in listOf(chain(854, 480), chain(1280, 720))) {
            val gles = plan(chain, GlesSupport(true, null))
            assertTrue(gles.supported)
            assertEquals(chain.stages.size, gles.effects.size)
            val kinds = chain.stages.map { it.kind }
            assertTrue(kinds.indexOf(UhdEffectKind.CAS) > kinds.lastIndexOf(UhdEffectKind.SCALE))
            assertTrue(kinds.indexOf(UhdEffectKind.RCAS) > kinds.indexOf(UhdEffectKind.CAS))
        }
    }

    @Test
    fun `the 480p 4 by 3 chain keeps the 4K canvas target`() {
        val geometry = UhdGeometryResolver.resolve(UhdSource(720, 480, sar = AspectRatio(8, 9)))
        val chain = UhdEffectChainBuilder.build(geometry, UhdEffectFacts())
        val gles = plan(chain, GlesSupport(true, null))
        assertEquals(3840, gles.finalWidth)
        assertEquals(2160, gles.finalHeight)
        assertEquals(3, chain.scaleStageCount)
    }

    @Test
    fun `HDR uses the same staged plan, not a separate fixed chain`() {
        val sdr = UhdEffectChainBuilder.build(
            UhdGeometryResolver.resolve(UhdSource(1280, 720)),
            UhdEffectFacts(hdr = false),
        )
        val hdr = UhdEffectChainBuilder.build(
            UhdGeometryResolver.resolve(UhdSource(1280, 720)),
            UhdEffectFacts(hdr = true),
        )
        val sdrPlan = plan(sdr, GlesSupport(true, null))
        val hdrPlan = plan(hdr, GlesSupport(true, null))
        assertEquals(sdr.stages.map { it.kind }, hdr.stages.map { it.kind })
        assertEquals(sdrPlan.effects.size, hdrPlan.effects.size)
        assertTrue(hdr.hdr)
    }

    @Test
    fun `unsupported GLES returns no effects and the original reason`() {
        val gles = plan(chain(1280, 720), GlesSupport(false, "GLES 2.0 missing"))
        assertFalse(gles.supported)
        assertTrue(gles.effects.isEmpty())
        assertEquals("GLES 2.0 missing", gles.reason)
    }
}
