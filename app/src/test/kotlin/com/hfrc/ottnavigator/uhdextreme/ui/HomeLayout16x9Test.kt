package com.hfrc.ottnavigator.uhdextreme.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeLayout16x9Test {

    @Test
    fun `1280x720 uses the measured t86 16x9 rectangles`() {
        val layout = HomeLayout(1280f, 720f)
        assertEquals(48f, layout.railWidth, 0.001f)
        assertEquals(38f, layout.railSlotWidth, 0.001f)
        assertEquals(48f, layout.railItemHeight, 0.001f)
        assertEquals(36f, layout.railIconSize, 0.001f)
        assertEquals(5f, layout.railTopInset, 0.001f)
        assertEquals(2f, layout.railGap, 0.001f)

        assertEquals(484f, layout.mainGroupLeft, 0.001f)
        assertEquals(260f, layout.mainGroupTop, 0.001f)
        assertEquals(360f, layout.mainGroupWidth, 0.001f)
        assertEquals(139f, layout.mainGroupHeight, 0.001f)
        assertEquals(120f, layout.primaryTileWidth, 0.001f)
        assertEquals(139f, layout.primaryTileHeight, 0.001f)
        assertEquals(72f, layout.primaryIconSize, 0.001f)
        assertEquals(112f, layout.primaryLabelWidth, 0.001f)
        assertEquals(43f, layout.primaryLabelHeight, 0.001f)
        assertEquals(20f, layout.primaryIconTop, 0.001f)
        assertEquals(84f, layout.primaryLabelTop, 0.001f)
        assertEquals(329.5f, layout.primaryCenterY, 0.001f)

        assertEquals(532f, layout.secondaryGroupLeft, 0.001f)
        assertEquals(558f, layout.secondaryGroupTop, 0.001f)
        assertEquals(264f, layout.secondaryGroupWidth, 0.001f)
        assertEquals(70f, layout.secondaryGroupHeight, 0.001f)
        assertEquals(88f, layout.secondaryTileWidth, 0.001f)
        assertEquals(70f, layout.secondaryTileHeight, 0.001f)
        assertEquals(38f, layout.secondaryIconSize, 0.001f)
        assertEquals(84f, layout.secondaryLabelWidth, 0.001f)
        assertEquals(30f, layout.secondaryLabelHeight, 0.001f)
        assertEquals(2f, layout.secondaryIconTop, 0.001f)
        assertEquals(38f, layout.secondaryLabelTop, 0.001f)
        assertEquals(593f, layout.secondaryCenterY, 0.001f)

        assertEquals(1236f, layout.clockRight, 0.001f)
        assertEquals(32f, layout.clockTop, 0.001f)
        assertEquals(32f, layout.clockTimeSize, 0.001f)
        assertEquals(22f, layout.clockDateSize, 0.001f)
        assertEquals(32f, layout.clockDateHeight, 0.001f)
    }

    @Test
    fun `16x9 centers match the contract`() {
        val layout = HomeLayout(1280f, 720f)
        assertEquals(544f, layout.primaryCenterX(0), 0.001f)
        assertEquals(664f, layout.primaryCenterX(1), 0.001f)
        assertEquals(784f, layout.primaryCenterX(2), 0.001f)
        assertEquals(576f, layout.secondaryCenterX(0), 0.001f)
        assertEquals(664f, layout.secondaryCenterX(1), 0.001f)
        assertEquals(752f, layout.secondaryCenterX(2), 0.001f)
    }

    @Test
    fun `16x9 scales equivalence at 1080p and 4k`() {
        val base = HomeLayout(1280f, 720f)
        val hd = HomeLayout(1920f, 1080f)
        val uhd = HomeLayout(3840f, 2160f)
        for ((scale, layout) in listOf(1.5f to hd, 3f to uhd)) {
            assertEquals(base.railWidth * scale, layout.railWidth, 0.001f)
            assertEquals(base.railItemHeight * scale, layout.railItemHeight, 0.001f)
            assertEquals(base.railIconSize * scale, layout.railIconSize, 0.001f)
            assertEquals(base.mainGroupTop * scale, layout.mainGroupTop, 0.001f)
            assertEquals(base.mainGroupHeight * scale, layout.mainGroupHeight, 0.001f)
            assertEquals(base.secondaryGroupTop * scale, layout.secondaryGroupTop, 0.001f)
            assertEquals(base.primaryIconSize * scale, layout.primaryIconSize, 0.001f)
            assertEquals(base.secondaryIconSize * scale, layout.secondaryIconSize, 0.001f)
        }
    }

    @Test
    fun `1280x900 keeps the legacy 19 by 12 measurements`() {
        val layout = HomeLayout(1280f, 900f)
        assertEquals(48f, layout.railWidth, 0.001f)
        assertEquals(48f, layout.railItemHeight, 0.001f)
        assertEquals(36f, layout.railIconSize, 0.001f)
        assertEquals(346f, layout.mainGroupTop, 0.001f)
        assertEquals(148f, layout.mainGroupHeight, 0.001f)
        assertEquals(730f, layout.secondaryGroupTop, 0.001f)
        assertEquals(78f, layout.secondaryGroupHeight, 0.001f)
        assertEquals(52f, layout.primaryLabelHeight, 0.001f)
        assertEquals(38f, layout.secondaryLabelHeight, 0.001f)
        assertEquals(1236f, layout.clockRight, 0.001f)
        assertEquals(38f, layout.clockDateHeight, 0.001f)
    }
}
