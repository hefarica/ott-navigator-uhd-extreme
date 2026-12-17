package com.hfrc.ottnavigator.uhdextreme.uhd.fallback

import com.hfrc.ottnavigator.uhdextreme.uhd.capability.CodecSource
import com.hfrc.ottnavigator.uhdextreme.uhd.capability.Fact
import com.hfrc.ottnavigator.uhdextreme.uhd.capability.GlFacts
import com.hfrc.ottnavigator.uhdextreme.uhd.capability.GlSource
import com.hfrc.ottnavigator.uhdextreme.uhd.capability.MemoryFacts
import com.hfrc.ottnavigator.uhdextreme.uhd.capability.MemorySource
import com.hfrc.ottnavigator.uhdextreme.uhd.capability.UhdCapabilityProbe
import com.hfrc.ottnavigator.uhdextreme.uhd.capability.UhdCapabilityReport
import com.hfrc.ottnavigator.uhdextreme.uhd.capability.VideoCodecFact
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.ActiveRegion
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.UhdScaleStep
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresentationPath
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresented
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UhdFallbackControllerTest {

    private class Codecs(private val encoders: List<VideoCodecFact>) : CodecSource {
        override fun videoEncoders(): List<VideoCodecFact> = encoders
        override fun videoDecoders(): List<VideoCodecFact> = emptyList()
    }

    private fun probe(maxTexture: Int? = 16_384): UhdCapabilityReport = UhdCapabilityProbe(
        codecs = Codecs(
            listOf(
                VideoCodecFact(
                    componentName = "encoder",
                    mime = "video/avc",
                    maxWidth = 3840,
                    maxHeight = 2160,
                    maxFps = 30,
                    hardwareAccelerated = true,
                ),
            ),
        ),
        gl = GlSource { GlFacts(maxTextureSize = maxTexture, extensions = emptySet()) },
        memory = MemorySource { MemoryFacts(1_000_000_000L, 2_000_000_000L, false) },
    ).probe()

    private data class Receipt(
        override val presented: UhdPresented,
        override val presentationPath: UhdPresentationPath,
        override val canvas: UhdPresented,
        override val activeRegion: ActiveRegion,
        override val ladder: List<UhdScaleStep>,
        override val drops: Long,
        override val thermal: Boolean,
    ) : UhdFallbackReceipt

    private val ladder = listOf(
        UhdScaleStep(1280, 720, 1920, 1080),
        UhdScaleStep(1920, 1080, 3840, 2160),
    )

    private fun receipt(drops: Long = 0, thermal: Boolean = false) = Receipt(
        presented = UhdPresented(1920, 1080),
        presentationPath = UhdPresentationPath.GL_CHAIN,
        canvas = UhdPresented(3840, 2160),
        activeRegion = ActiveRegion(0, 0, 3840, 2160),
        ladder = ladder,
        drops = drops,
        thermal = thermal,
    )

    private fun input(
        drops: Long = 0,
        thermal: Boolean = false,
        stages: List<UhdEffectStage> = listOf(
            UhdEffectStage.DEBAND,
            UhdEffectStage.SCALE,
            UhdEffectStage.SHARPEN,
            UhdEffectStage.DITHER,
        ),
    ) = UhdFallbackInput(probe(), receipt(drops, thermal), stages)

    @Test
    fun `drop pressure removes exactly one optional stage and keeps the 4K target`() {
        val decision = UhdFallbackController.decide(input(drops = 3))
        assertTrue(decision.applied)
        assertEquals(UhdFallbackCause.DROPS, decision.cause)
        assertEquals(UhdEffectStage.SHARPEN, decision.removedStage)
        assertEquals(4, decision.stagesBefore)
        assertEquals(3, decision.stagesAfter)
        assertEquals(ladder, decision.ladder)
        assertTrue(decision.ladderUnchanged)
        assertEquals(3840, decision.finalTargetWidth)
        assertEquals(2160, decision.finalTargetHeight)
        assertEquals(UhdPresented(1920, 1080), decision.presented)
        assertFalse(decision.resolutionReduced)
    }

    @Test
    fun `thermal pressure removes exactly one optional stage`() {
        val decision = UhdFallbackController.decide(input(thermal = true))
        assertTrue(decision.applied)
        assertEquals(UhdFallbackCause.THERMAL, decision.cause)
        assertEquals(UhdEffectStage.SHARPEN, decision.removedStage)
        assertEquals(2160, decision.finalTargetHeight)
        assertFalse(decision.resolutionReduced)
    }

    @Test
    fun `both pressures record one combined cause and remove only one stage`() {
        val decision = UhdFallbackController.decide(input(drops = 1, thermal = true))
        assertEquals(UhdFallbackCause.DROPS_AND_THERMAL, decision.cause)
        assertEquals(3, decision.stagesAfter)
        assertFalse(decision.resolutionReduced)
    }

    @Test
    fun `no pressure leaves the chain and target untouched`() {
        val decision = UhdFallbackController.decide(input())
        assertFalse(decision.applied)
        assertEquals(UhdFallbackCause.NONE, decision.cause)
        assertNull(decision.removedStage)
        assertEquals(decision.effectStagesBefore, decision.effectStagesAfter)
        assertTrue(decision.ladderUnchanged)
        assertEquals(3840, decision.finalTargetWidth)
    }

    @Test
    fun `pressure without a removable stage is recorded but not applied`() {
        val decision = UhdFallbackController.decide(
            input(drops = 5, stages = listOf(UhdEffectStage.SCALE, UhdEffectStage.DITHER)),
        )
        assertFalse(decision.applied)
        assertEquals(UhdFallbackCause.DROPS, decision.cause)
        assertNull(decision.removedStage)
        assertEquals(listOf(UhdEffectStage.SCALE, UhdEffectStage.DITHER), decision.effectStagesAfter)
        assertFalse(decision.resolutionReduced)
    }

    @Test
    fun `only one occurrence of a stage is removed`() {
        val decision = UhdFallbackController.decide(
            input(
                drops = 1,
                stages = listOf(
                    UhdEffectStage.SHARPEN,
                    UhdEffectStage.SHARPEN,
                    UhdEffectStage.SCALE,
                ),
            ),
        )
        assertTrue(decision.applied)
        assertEquals(2, decision.stagesAfter)
        assertEquals(1, decision.effectStagesAfter.count { it == UhdEffectStage.SHARPEN })
        assertEquals(3840, decision.finalTargetWidth)
    }

    @Test
    fun `probe facts are carried through without inventing a value`() {
        val unknownTexture = UhdFallbackController.decide(
            UhdFallbackInput(
                probe = probe(maxTexture = null),
                receipt = receipt(drops = 1),
                effectStages = listOf(UhdEffectStage.DEBAND, UhdEffectStage.SCALE),
            ),
        )
        assertTrue(unknownTexture.probeMaxTextureSize is Fact.Unknown)
        assertTrue(unknownTexture.probeEncode4k is Fact.Measured)
        assertFalse(unknownTexture.resolutionReduced)
    }
}
