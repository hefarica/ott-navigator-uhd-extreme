package com.hfrc.ottnavigator.uhdextreme.uhd.geometry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UhdGeometryResolverTest {

    private fun source(
        width: Int,
        height: Int,
        sar: AspectRatio = AspectRatio(1, 1),
        dar: AspectRatio? = null,
    ) = UhdSource(width, height, sar, dar)

    @Test
    fun `480p 4 by 3 SAR is corrected before scaling and active region is 2880x2160`() {
        val plan = UhdGeometryResolver.resolve(source(720, 480, sar = AspectRatio(8, 9)))
        assertEquals(640, plan.squareWidth)
        assertEquals(480, plan.squareHeight)
        assertEquals(4.0 / 3.0, plan.dar.ratio, 0.0001)
        assertEquals(UhdBand.P5, plan.band)
        assertEquals(2880, plan.activeRegion.width)
        assertEquals(2160, plan.activeRegion.height)
        assertEquals(480, plan.activeRegion.x)
        assertEquals(0, plan.activeRegion.y)
        assertEquals(480, plan.pillarboxPx)
        assertEquals(0, plan.letterboxPx)
        assertFalse(plan.stretched)
        assertEquals(3, plan.ladder.size)
    }

    @Test
    fun `explicit DAR corrects the same 720x480 source`() {
        val bySar = UhdGeometryResolver.resolve(source(720, 480, sar = AspectRatio(8, 9)))
        val byDar = UhdGeometryResolver.resolve(
            source(720, 480, sar = AspectRatio(1, 1), dar = AspectRatio(4, 3)),
        )
        assertEquals(bySar.squareWidth, byDar.squareWidth)
        assertEquals(bySar.dar.ratio, byDar.dar.ratio, 0.0001)
        assertEquals(bySar.activeRegion, byDar.activeRegion)
    }

    @Test
    fun `720p uses exactly two stages 1280 to 1920 to 3840`() {
        val plan = UhdGeometryResolver.resolve(source(1280, 720))
        assertEquals(UhdBand.P3, plan.band)
        assertEquals(2, plan.stages)
        assertEquals(1280, plan.ladder[0].fromWidth)
        assertEquals(1920, plan.ladder[0].toWidth)
        assertEquals(3840, plan.ladder[1].toWidth)
        assertEquals(2160, plan.ladder[1].toHeight)
        assertTrue(plan.ladder.all { it.xFactor <= 2.0 + 1e-6 && it.yFactor <= 2.0 + 1e-6 })
    }

    @Test
    fun `1080p and 1440p use one stage`() {
        val hd = UhdGeometryResolver.resolve(source(1920, 1080))
        assertEquals(UhdBand.P2, hd.band)
        assertEquals(1, hd.stages)
        assertEquals(3840, hd.ladder.single().toWidth)
        assertEquals(2160, hd.ladder.single().toHeight)

        val qhd = UhdGeometryResolver.resolve(source(2560, 1440))
        assertEquals(UhdBand.P1, qhd.band)
        assertEquals(1, qhd.stages)
        assertEquals(1.5, qhd.ladder.single().xFactor, 0.001)
    }

    @Test
    fun `sub 480p uses three or more capped stages`() {
        val plan = UhdGeometryResolver.resolve(source(640, 360))
        assertEquals(UhdBand.P5_5, plan.band)
        assertEquals(3, plan.stages)
        assertEquals(3840, plan.ladder.last().toWidth)
        assertEquals(2160, plan.ladder.last().toHeight)
        assertTrue(plan.ladder.all { it.xFactor <= 2.0 + 1e-6 && it.yFactor <= 2.0 + 1e-6 })
    }

    @Test
    fun `no stage exceeds 2x on either axis for every tested band`() {
        val sources = listOf(
            source(320, 240),
            source(640, 360),
            source(720, 480, sar = AspectRatio(8, 9)),
            source(1024, 576),
            source(1280, 720),
            source(1920, 1080),
            source(2560, 1440),
        )
        for (source in sources) {
            val plan = UhdGeometryResolver.resolve(source)
            for (step in plan.ladder) {
                assertTrue("x step >2x for ${source.widthPx}x${source.heightPx}", step.xFactor <= 2.0 + 1e-6)
                assertTrue("y step >2x for ${source.widthPx}x${source.heightPx}", step.yFactor <= 2.0 + 1e-6)
            }
        }
    }

    @Test
    fun `active region preserves DAR instead of stretching`() {
        for (dar in listOf(AspectRatio(4, 3), AspectRatio(16, 9), AspectRatio(21, 9))) {
            val plan = UhdGeometryResolver.resolve(
                source(720, 480, sar = AspectRatio(1, 1), dar = dar),
            )
            val activeDar = plan.activeRegion.width.toDouble() / plan.activeRegion.height
            assertTrue("DAR drift for $dar", kotlin.math.abs(activeDar / dar.ratio - 1.0) <= 0.005)
        }
    }

    @Test
    fun `P0 already 4K needs no ladder and 16 by 9 has no bars`() {
        val plan = UhdGeometryResolver.resolve(source(3840, 2160))
        assertEquals(UhdBand.P0, plan.band)
        assertEquals(0, plan.stages)
        assertEquals(0, plan.pillarboxPx)
        assertEquals(0, plan.letterboxPx)
        assertEquals(3840, plan.activeRegion.width)
        assertEquals(2160, plan.activeRegion.height)
    }

    @Test
    fun `ten geometry vectors match the spec bands and active regions`() {
        data class Vector(
            val label: String,
            val source: UhdSource,
            val band: UhdBand,
            val activeWidth: Int,
            val activeHeight: Int,
            val stages: Int,
            val pillar: Int,
            val letter: Int,
        )

        val vectors = listOf(
            Vector("4k", source(3840, 2160), UhdBand.P0, 3840, 2160, 0, 0, 0),
            Vector("1440p", source(2560, 1440), UhdBand.P1, 3840, 2160, 1, 0, 0),
            Vector("1080p", source(1920, 1080), UhdBand.P2, 3840, 2160, 1, 0, 0),
            Vector("720p", source(1280, 720), UhdBand.P3, 3840, 2160, 2, 0, 0),
            Vector("576p", source(1024, 576), UhdBand.P4, 3840, 2160, 2, 0, 0),
            Vector("480p16x9", source(854, 480), UhdBand.P5, 3840, 2160, 3, 0, 0),
            Vector(
                "480p4x3",
                source(720, 480, sar = AspectRatio(8, 9)),
                UhdBand.P5,
                2880,
                2160,
                3,
                480,
                0,
            ),
            Vector(
                "576p4x3",
                source(720, 576, sar = AspectRatio(16, 15)),
                UhdBand.P4,
                2880,
                2160,
                2,
                480,
                0,
            ),
            Vector("360p", source(640, 360), UhdBand.P5_5, 3840, 2160, 3, 0, 0),
            Vector("1080p4x3", source(1440, 1080), UhdBand.P2, 2880, 2160, 1, 480, 0),
        )
        assertEquals(10, vectors.size)
        for (vector in vectors) {
            val plan = try {
                UhdGeometryResolver.resolve(vector.source)
            } catch (t: Throwable) {
                throw AssertionError("${vector.label}: ${t.message}", t)
            }
            assertEquals(vector.label, vector.band, plan.band)
            assertEquals(vector.label, vector.activeWidth, plan.activeRegion.width)
            assertEquals(vector.label, vector.activeHeight, plan.activeRegion.height)
            assertEquals(vector.label, vector.stages, plan.stages)
            assertEquals(vector.label, vector.pillar, plan.pillarboxPx)
            assertEquals(vector.label, vector.letter, plan.letterboxPx)
            assertEquals(vector.activeWidth, plan.ladder.lastOrNull()?.toWidth ?: vector.activeWidth)
            assertEquals(vector.activeHeight, plan.ladder.lastOrNull()?.toHeight ?: vector.activeHeight)
        }
    }

    @Test
    fun `one thousand property cases are capped, centred and DAR safe`() {
        val random = java.util.Random(0x4B46494DL)
        val sars = listOf(
            AspectRatio(1, 1),
            AspectRatio(8, 9),
            AspectRatio(16, 15),
            AspectRatio(4, 3),
        )
        val dars = listOf<AspectRatio?>(null, AspectRatio(4, 3), AspectRatio(16, 9), AspectRatio(37, 20))
        repeat(1_200) {
            val source = source(
                width = 160 + random.nextInt(3_800),
                height = 120 + random.nextInt(2_000),
                sar = sars[random.nextInt(sars.size)],
                dar = dars[random.nextInt(dars.size)],
            )
            val plan = UhdGeometryResolver.resolve(source)
            val active = plan.activeRegion
            val canLadder = plan.squareWidth <= active.width && plan.squareHeight <= active.height
            if (canLadder) {
                assertTrue(plan.stages >= plan.band.minimumStages)
            } else {
                assertEquals(0, plan.stages)
            }
            assertTrue(active.x >= 0 && active.y >= 0)
            assertTrue(active.x + active.width <= plan.canvasWidth)
            assertTrue(active.y + active.height <= plan.canvasHeight)
            val activeDar = active.width.toDouble() / active.height
            assertTrue(
                "DAR drift ${plan.dar} -> $activeDar",
                kotlin.math.abs(activeDar / plan.dar.ratio - 1.0) <= 0.005,
            )
            var previousWidth = plan.squareWidth
            var previousHeight = plan.squareHeight
            for (step in plan.ladder) {
                assertEquals(previousWidth, step.fromWidth)
                assertEquals(previousHeight, step.fromHeight)
                assertTrue(step.toWidth.toLong() <= step.fromWidth.toLong() * 2L)
                assertTrue(step.toHeight.toLong() <= step.fromHeight.toLong() * 2L)
                previousWidth = step.toWidth
                previousHeight = step.toHeight
            }
            if (plan.ladder.isEmpty()) {
                // A source already at/above the active region needs no upscale ladder.
                assertTrue(plan.squareWidth >= active.width || plan.squareHeight >= active.height)
            } else {
                assertEquals(active.width, plan.ladder.last().toWidth)
                assertEquals(active.height, plan.ladder.last().toHeight)
            }

            // Same input is deterministic/idempotent.
            assertEquals(plan, UhdGeometryResolver.resolve(source))
        }
    }
}
