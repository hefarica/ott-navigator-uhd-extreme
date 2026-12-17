package com.hfrc.ottnavigator.uhdextreme.uhd.effects

import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.AspectRatio
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.UhdBand
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.UhdGeometryResolver
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.UhdSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T3/P5: the chain must be derived from the resolver (not hardcoded), keep the fixed filter order,
 * use the geometry ladder's exact stage count/filters, scale HDR too, and fall back by dropping a
 * stage while preserving the final 4K target.
 */
class UhdEffectChainTest {

    private val allFacts = UhdEffectFacts(
        interlaced = true,
        denoise = true,
        deblock = true,
        deband = true,
        hdr = false,
    )

    private fun chainFor(
        width: Int,
        height: Int,
        facts: UhdEffectFacts = allFacts,
        sar: AspectRatio = AspectRatio(1, 1),
        dar: AspectRatio? = null,
    ): UhdEffectChain {
        val plan = UhdGeometryResolver.resolve(UhdSource(width, height, sar, dar))
        return UhdEffectChainBuilder.build(plan, facts)
    }

    @Test
    fun `the chain is derived from the resolver geometry and keeps its exact ladder`() {
        val plan = UhdGeometryResolver.resolve(UhdSource(1280, 720))
        val chain = UhdEffectChainBuilder.build(plan, allFacts)

        assertEquals(plan, chain.geometry)
        assertEquals(plan.stages, chain.scaleStageCount)
        assertEquals(plan.ladder.size, chain.stages.count { it.kind == UhdEffectKind.SCALE })
        val scales = chain.stages.filter { it.kind == UhdEffectKind.SCALE }
        assertEquals(
            plan.ladder.map { listOf(it.fromWidth, it.fromHeight, it.toWidth, it.toHeight) },
            scales.map { listOf(it.fromWidth, it.fromHeight, it.toWidth, it.toHeight) },
        )
        assertEquals(3840, chain.finalWidth)
        assertEquals(2160, chain.finalHeight)
    }

    @Test
    fun `480p and 720p use at least two scale stages, 1080p and 1440p exactly one`() {
        val sd480 = chainFor(720, 480, sar = AspectRatio(8, 9))
        val hd720 = chainFor(1280, 720)
        val hd1080 = chainFor(1920, 1080)
        val qhd1440 = chainFor(2560, 1440)

        assertTrue("480p needs >=2 stages", sd480.scaleStageCount >= 2)
        assertTrue("720p needs >=2 stages", hd720.scaleStageCount >= 2)
        assertEquals(1, hd1080.scaleStageCount)
        assertEquals(1, qhd1440.scaleStageCount)
        assertEquals(2880, sd480.geometry.activeRegion.width)
        assertEquals(2160, sd480.geometry.activeRegion.height)
        assertEquals(3840, sd480.finalWidth)
        assertEquals(2160, sd480.finalHeight)
    }

    @Test
    fun `sub 480p uses three stages with deband between them`() {
        val plan = UhdGeometryResolver.resolve(UhdSource(640, 360))
        val chain = UhdEffectChainBuilder.build(plan, allFacts)
        val scaleIndexes = chain.stages.indices.filter { chain.stages[it].kind == UhdEffectKind.SCALE }

        assertEquals(UhdBand.P5_5, plan.band)
        assertEquals(3, chain.scaleStageCount)
        assertEquals(3840, chain.finalWidth)
        assertEquals(2160, chain.finalHeight)
        assertTrue(
            "sub-480p must insert DEBAND after the first scale stage",
            chain.stages.subList(scaleIndexes[0] + 1, scaleIndexes.last()).any {
                it.kind == UhdEffectKind.DEBAND
            },
        )
    }

    @Test
    fun `fixed order is DNR then deblock deband deinterlace then scale then sharpen then CAS RCAS`() {
        val chain = chainFor(1280, 720)
        val kinds = chain.stages.map { it.kind }
        val firstScale = chain.stages.indexOfFirst { it.kind == UhdEffectKind.SCALE }
        val lastScale = chain.stages.indexOfLast { it.kind == UhdEffectKind.SCALE }
        val sharpen = chain.stages.indexOfFirst { it.kind == UhdEffectKind.SHARPEN }
        val cas = chain.casIndex

        assertTrue(chain.stages.indexOfFirst { it.kind == UhdEffectKind.DNR } < firstScale)
        assertTrue(chain.stages.indexOfFirst { it.kind == UhdEffectKind.DEBLOCK } < firstScale)
        assertTrue(chain.stages.indexOfFirst { it.kind == UhdEffectKind.DEBAND } < firstScale)
        assertTrue(chain.stages.indexOfFirst { it.kind == UhdEffectKind.DEINTERLACE } < firstScale)
        assertTrue(sharpen > lastScale)
        assertTrue(cas > sharpen)
        assertTrue(chain.stages.map { it.kind }.indexAfter(cas, UhdEffectKind.RCAS) > cas)
        assertFalse("CAS must never be before a scale stage", cas < lastScale)
        assertEquals(kinds.take(4), listOf(
            UhdEffectKind.DNR,
            UhdEffectKind.DEBLOCK,
            UhdEffectKind.DEBAND,
            UhdEffectKind.DEINTERLACE,
        ))
    }

    @Test
    fun `the final scale uses Lanczos-3 and every intermediate uses bicubic`() {
        val chain = chainFor(1280, 720)
        val scales = chain.stages.filter { it.kind == UhdEffectKind.SCALE }

        assertTrue(scales.size >= 2)
        assertEquals(UhdScaleFilter.LANCZOS3, scales.last().filter)
        scales.dropLast(1).forEach {
            assertEquals(UhdScaleFilter.BICUBIC_BSPLINE, it.filter)
        }
    }

    @Test
    fun `HDR uses the same ladder and still scales`() {
        val sdr = chainFor(1280, 720, allFacts.copy(hdr = false))
        val hdr = chainFor(1280, 720, allFacts.copy(hdr = true))

        assertTrue(hdr.hdr)
        assertEquals(sdr.scaleStageCount, hdr.scaleStageCount)
        assertEquals(sdr.finalWidth, hdr.finalWidth)
        assertEquals(sdr.finalHeight, hdr.finalHeight)
        assertTrue(hdr.stages.any { it.kind == UhdEffectKind.SCALE })
    }

    @Test
    fun `fallback drops an optional stage but keeps final resolution and the ladder`() {
        val chain = chainFor(720, 480, sar = AspectRatio(8, 9))
        val reduced = chain.fallback("test pressure")

        assertTrue(reduced.fallback)
        assertNotNull(reduced.fallbackCause)
        assertTrue(reduced.stages.size < chain.stages.size)
        assertEquals(chain.scaleStageCount, reduced.scaleStageCount)
        assertEquals(chain.finalWidth, reduced.finalWidth)
        assertEquals(chain.finalHeight, reduced.finalHeight)
        assertEquals(chain.geometry, reduced.geometry)
        assertTrue(
            "CAS must remain after the last scale after fallback",
            reduced.casIndex > reduced.stages.indexOfLast { it.kind == UhdEffectKind.SCALE },
        )
    }

    @Test
    fun `fallback without optional stages is explicit and does not fabricate a reduction`() {
        val chain = chainFor(1280, 720, UhdEffectFacts(hdr = true))
        val once = chain.fallback("no options")
        assertTrue(once.stages.size < chain.stages.size)

        val twice = once.fallback("again")
        assertTrue(twice.fallback)
        assertTrue(twice.fallbackCause!!.contains("no optional stage"))
        assertEquals(once.stages.size, twice.stages.size)
        assertEquals(once.finalWidth, twice.finalWidth)
    }

    private fun List<UhdEffectKind>.indexAfter(fromExclusive: Int, kind: UhdEffectKind): Int {
        for (index in (fromExclusive + 1) until size) {
            if (this[index] == kind) return index
        }
        return -1
    }
}
