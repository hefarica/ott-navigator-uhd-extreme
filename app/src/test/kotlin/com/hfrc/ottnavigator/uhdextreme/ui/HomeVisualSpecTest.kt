package com.hfrc.ottnavigator.uhdextreme.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeVisualSpecTest {

    @Test
    fun `rail glyphs shrink per slot at 720p and scale at 1080p`() {
        val base = HomeLayout(1280f, 720f)
        val expected = listOf(23f, 21f, 23f, 25f, 24f, 24f, 21f)
        for (index in expected.indices) {
            assertEquals(expected[index], HomeVisualSpec.railGlyphSize(index, base), 0.001f)
            assertTrue(HomeVisualSpec.railGlyphSize(index, base) < base.railIconSize)
        }
        val hd = HomeLayout(1920f, 1080f)
        assertEquals(expected[3] * 1.5f, HomeVisualSpec.railGlyphSize(3, hd), 0.001f)
    }

    @Test
    fun `legacy 1280x900 keeps the existing rail glyph size`() {
        val legacy = HomeLayout(1280f, 900f)
        for (index in 0..6) {
            assertEquals(legacy.railIconSize, HomeVisualSpec.railGlyphSize(index, legacy), 0.001f)
        }
    }

    @Test
    fun `clock and date keep their exact contract boxes`() {
        val h720 = HomeLayout(1280f, 720f)
        val h900 = HomeLayout(1280f, 900f)
        assertEquals(50f, h720.clockWidth, 0.001f)
        assertEquals(167f, h720.dateWidth, 0.001f)
        assertEquals(72f, h900.clockWidth, 0.001f)
        assertEquals(187f, h900.dateWidth, 0.001f)
        assertEquals(25f, h720.clockHeight, 0.001f)
        assertEquals(38f, h900.clockHeight, 0.001f)
        assertEquals(32f, h720.dateHeight, 0.001f)
        assertEquals(32f, h900.dateHeight, 0.001f)
        assertEquals(32f, h720.clockDateHeight, 0.001f)
        assertEquals(38f, h900.clockDateHeight, 0.001f)
    }

    @Test
    fun `900 clock and date boxes land on the contract edges`() {
        val layout = HomeLayout(1280f, 900f)
        val clockLeft = layout.clockRight - layout.clockWidth
        val dateLeft = layout.clockRight - layout.dateWidth
        val clockBottom = layout.clockTop + layout.clockHeight
        val dateTop = clockBottom
        val dateBottom = dateTop + layout.dateHeight
        assertEquals(1164f, clockLeft, 0.001f)
        assertEquals(32f, layout.clockTop, 0.001f)
        assertEquals(70f, clockBottom, 0.001f)
        assertEquals(1049f, dateLeft, 0.001f)
        assertEquals(70f, dateTop, 0.001f)
        assertEquals(102f, dateBottom, 0.001f)
    }

    @Test
    fun `clock and date corrections preserve their box`() {
        val layout = HomeLayout(1280f, 720f)
        assertEquals(32f * 0.69f, HomeVisualSpec.clockTimeSize(layout), 0.001f)
        assertEquals(24f, HomeVisualSpec.dateFontSize(layout), 0.001f)
        assertEquals(-2f, HomeVisualSpec.DATE_LETTER_SPACING, 0.001f)
        assertEquals(32f, layout.clockDateHeight, 0.001f)
    }

    @Test
    fun `home ink hierarchy uses the measured grey levels`() {
        assertEquals(0x9AL, (HomeVisualSpec.RAIL_INK_RGB shr 16) and 0xFFL)
        assertEquals(0x9AL, (HomeVisualSpec.PRIMARY_INK_RGB shr 16) and 0xFFL)
        assertEquals(0x72L, (HomeVisualSpec.SECONDARY_INK_RGB shr 16) and 0xFFL)
        assertEquals(0xA2L, (HomeVisualSpec.CLOCK_INK_RGB shr 16) and 0xFFL)
    }
}
