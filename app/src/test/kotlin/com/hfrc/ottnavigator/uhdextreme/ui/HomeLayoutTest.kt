package com.hfrc.ottnavigator.uhdextreme.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLayoutTest {

    private fun is16x9(w: Int, h: Int): Boolean =
        kotlin.math.abs(w * 9f - h * 16f) <= 8f

    private val resolutions = listOf(
        1280 to 720,
        1920 to 1080,
        2560 to 1440,
        3840 to 2160,
        1280 to 900,
    )

    @Test
    fun `rail clock and group rectangles match the measured contract`() {
        val layout = HomeLayout(1280f, 900f)
        assertEquals(48f, layout.railWidth, 0.001f)
        assertEquals(36f, layout.railIconSize, 0.001f)
        assertEquals(1236f, layout.clockRight, 0.001f)
        assertEquals(32f, layout.clockTop, 0.001f)
        assertEquals(484f, layout.mainGroupLeft, 0.001f)
        assertEquals(346f, layout.mainGroupTop, 0.001f)
        assertEquals(360f, layout.mainGroupWidth, 0.001f)
        assertEquals(148f, layout.mainGroupHeight, 0.001f)
        assertEquals(72f, layout.primaryIconSize, 0.001f)
        assertEquals(532f, layout.secondaryGroupLeft, 0.001f)
        assertEquals(730f, layout.secondaryGroupTop, 0.001f)
        assertEquals(264f, layout.secondaryGroupWidth, 0.001f)
        assertEquals(78f, layout.secondaryGroupHeight, 0.001f)
        assertEquals(38f, layout.secondaryIconSize, 0.001f)
    }

    @Test
    fun `primary centers preserve the 120 px pitch at every resolution`() {
        for ((w, h) in resolutions) {
            val layout = HomeLayout(w.toFloat(), h.toFloat())
            val pitch = layout.primaryTileWidth
            assertEquals(w * 0.09375f, pitch, 0.001f)
            (0..2).forEach { i ->
                assertEquals(layout.mainGroupLeft + pitch * (i + 0.5f), layout.primaryCenterX(i), 0.001f)
            }
            val expectedCenterY = if (is16x9(w, h)) {
                (260f + 139f / 2f) * (h / 720f)
            } else {
                h * (420f / 900f)
            }
            assertEquals(expectedCenterY, layout.primaryCenterY, 0.001f)
        }
    }

    @Test
    fun `secondary centers preserve the 88 px pitch at every resolution`() {
        for ((w, h) in resolutions) {
            val layout = HomeLayout(w.toFloat(), h.toFloat())
            assertEquals(w * (88f / 1280f), layout.secondaryTileWidth, 0.001f)
            (0..2).forEach { i ->
                assertEquals(
                    layout.secondaryGroupLeft + layout.secondaryTileWidth * (i + 0.5f),
                    layout.secondaryCenterX(i),
                    0.001f,
                )
            }
            val expectedCenterY = if (is16x9(w, h)) {
                593f * (h / 720f)
            } else {
                h * (769f / 900f)
            }
            assertEquals(expectedCenterY, layout.secondaryCenterY, 0.001f)
        }
    }

    @Test
    fun `icons keep their ratio and do not overlap`() {
        val layout = HomeLayout(1280f, 900f)
        assertEquals(72f / 38f, layout.primaryIconSize / layout.secondaryIconSize, 0.0001f)
        val primaryRight = layout.mainGroupLeft + layout.mainGroupWidth
        val secondaryRight = layout.secondaryGroupLeft + layout.secondaryGroupWidth
        assertTrue(primaryRight <= 1280f)
        assertTrue(secondaryRight <= 1280f)
        assertTrue(layout.mainGroupTop + layout.mainGroupHeight < layout.secondaryGroupTop)
    }

    @Test
    fun `same aspect scales linearly`() {
        val a = HomeLayout(1280f, 900f)
        val b = HomeLayout(3840f, 2700f)
        assertEquals(3f, b.mainGroupWidth / a.mainGroupWidth, 0.001f)
        assertEquals(3f, b.primaryIconSize / a.primaryIconSize, 0.001f)
        assertEquals(3f, b.secondaryIconSize / a.secondaryIconSize, 0.001f)
    }
}
