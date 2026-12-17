package com.hfrc.ottnavigator.uhdextreme.uhd.hdr

import com.hfrc.ottnavigator.uhdextreme.uhd.effects.UhdEffectKind
import com.hfrc.ottnavigator.uhdextreme.uhd.effects.UhdEffectChainBuilder
import com.hfrc.ottnavigator.uhdextreme.uhd.effects.UhdEffectFacts
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.UhdGeometryResolver
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.UhdSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T7: HDR must use the same resolver ladder as SDR, preserve PQ/BT.2020 without tone mapping,
 * keep CAS after scaling in the perceptual domain, and never become an identity route below 4K.
 * These are plan tests only - no device/HDR verification claim.
 */
class UhdHdrRouteTest {

    private fun route(
        width: Int,
        height: Int,
        transfer: UhdHdrTransfer = UhdHdrTransfer.PQ,
        primaries: UhdHdrPrimaries = UhdHdrPrimaries.BT2020,
        bitDepth: Int = 10,
        facts: UhdEffectFacts = UhdEffectFacts(
            interlaced = false,
            denoise = true,
            deblock = true,
            deband = true,
            hdr = true,
        ),
    ) = UhdHdrRouteBuilder.build(
        UhdHdrInput(
            source = UhdSource(width, height),
            transfer = transfer,
            primaries = primaries,
            bitDepth = bitDepth,
            effects = facts,
        ),
    )

    @Test
    fun `HDR 720p uses the same multi-stage ladder as SDR`() {
        val hdr = route(1280, 720)
        val sdrPlan = UhdGeometryResolver.resolve(UhdSource(1280, 720))
        val sdrChain = UhdEffectChainBuilder.build(sdrPlan, UhdEffectFacts())

        assertTrue(hdr.supported)
        assertNotNull(hdr.chain)
        val chain = hdr.chain!!
        assertEquals(2, sdrPlan.stages)
        assertEquals(sdrChain.scaleStageCount, chain.scaleStageCount)
        assertEquals(2, chain.scaleStageCount)
        assertEquals(3840, chain.finalWidth)
        assertEquals(2160, chain.finalHeight)
        assertEquals(sdrPlan.ladder, chain.geometry.ladder)
        assertFalse("HDR must not be an identity route", hdr.isIdentity)
        assertTrue(chain.stages.any { it.kind == UhdEffectKind.SCALE })
    }

    @Test
    fun `HDR 480p also scales with at least two stages`() {
        val hdr = route(720, 480)
        assertTrue(hdr.supported)
        assertTrue(hdr.chain!!.scaleStageCount >= 2)
        assertEquals(3840, hdr.chain.finalWidth)
    }

    @Test
    fun `PQ and BT2020 are preserved and no tone mapping stage exists`() {
        val hdr = route(1280, 720)
        val color = hdr.color

        assertEquals(UhdHdrTransfer.PQ, color.transfer)
        assertEquals(UhdHdrPrimaries.BT2020, color.primaries)
        assertEquals(UhdToneMapping.NONE, color.toneMapping)
        assertEquals(UhdCasDomain.PERCEPTUAL, color.casDomain)
        // No tone-map transforms exist in this chain model; the only colour contract is preserved.
        assertFalse(hdr.chain!!.stages.any { it.note.contains("tone-map", ignoreCase = true) })
    }

    @Test
    fun `CAS is perceptual and always after the last scale stage`() {
        val hdr = route(1280, 720)
        val chain = hdr.chain!!
        val lastScale = chain.stages.indexOfLast { it.kind == UhdEffectKind.SCALE }
        val cas = chain.stages.indexOfFirst { it.kind == UhdEffectKind.CAS }

        assertTrue(hdr.casAfterScale)
        assertTrue(cas > lastScale)
        assertEquals(UhdCasDomain.PERCEPTUAL, hdr.color.casDomain)
    }

    @Test
    fun `dither is only requested for an 8-bit output`() {
        assertFalse("10-bit HDR10 output keeps dither off", route(1280, 720, bitDepth = 10).color.dither)
        assertTrue("8-bit output may dither", route(1280, 720, bitDepth = 8).color.dither)
        assertFalse("12-bit output keeps dither off", route(1280, 720, bitDepth = 12).color.dither)
    }

    @Test
    fun `non PQ or non BT2020 HDR is explicitly unsupported with no chain fabricated`() {
        val hlg = route(1280, 720, transfer = UhdHdrTransfer.HLG)
        val bt709 = route(1280, 720, primaries = UhdHdrPrimaries.BT709)

        assertFalse(hlg.supported)
        assertNull(hlg.chain)
        assertTrue(hlg.reason!!.contains("PQ/BT.2020"))
        assertFalse(bt709.supported)
        assertNull(bt709.chain)
    }

    @Test
    fun `a 4K HDR source has no ladder but still has the filter chain and is not identity`() {
        val hdr = route(3840, 2160)
        val chain = hdr.chain!!

        assertTrue(hdr.supported)
        assertEquals(0, chain.scaleStageCount)
        assertTrue(chain.stages.isNotEmpty())
        assertTrue(chain.stages.any { it.kind == UhdEffectKind.CAS })
        assertFalse(hdr.isIdentity)
    }

    @Test
    fun `track facts are carried into the HDR chain and HDR flag is set`() {
        val hdr = route(1280, 720, facts = UhdEffectFacts(
            interlaced = true,
            denoise = true,
            deblock = false,
            deband = true,
            hdr = false,
        ))
        val kinds = hdr.chain!!.stages.map { it.kind }

        assertTrue(hdr.chain.hdr)
        assertTrue(kinds.contains(UhdEffectKind.DNR))
        assertTrue(kinds.contains(UhdEffectKind.DEBAND))
        assertTrue(kinds.contains(UhdEffectKind.DEINTERLACE))
        assertFalse(kinds.contains(UhdEffectKind.DEBLOCK))
    }
}
