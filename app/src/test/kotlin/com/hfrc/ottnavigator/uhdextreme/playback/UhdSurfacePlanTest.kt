package com.hfrc.ottnavigator.uhdextreme.playback

import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.AspectRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T28 option B: a 480p source keeps a fixed 16:9 1920x1080 surface via PlayerView FIT while the
 * shader canvas is 3840x2160. 4:3 is pillarboxed inside that canvas by the resolver, not by layout.
 */
class UhdSurfacePlanTest {

    @Test
    fun `480p 4 by 3 uses a 16 by 9 surface and pillarboxes inside the 4K canvas`() {
        val plan = UhdSurfacePolicy.planFor(720, 480, sar = AspectRatio(8, 9))
        assertNotNull(plan)
        plan!!

        assertEquals(1920, plan.surfaceWidth)
        assertEquals(1080, plan.surfaceHeight)
        assertEquals(3840, plan.canvasWidth)
        assertEquals(2160, plan.canvasHeight)
        assertEquals(2880, plan.activeRegion.width)
        assertEquals(2160, plan.activeRegion.height)
        assertEquals(480, plan.activeRegion.x)
        assertEquals(480, plan.pillarboxPx)
        assertEquals(0, plan.letterboxPx)
        assertEquals(2.0, plan.supersampleFactor, 1e-9)
        assertFalse(plan.canvasLimited)
        assertEquals(2_073_600L, plan.surfacePixels)
        assertEquals(8_294_400L, plan.canvasPixels)
        assertEquals(16, plan.playerView.aspectRatioNumerator)
        assertEquals(9, plan.playerView.aspectRatioDenominator)
        assertEquals(UhdResizeMode.FIT, plan.playerView.resizeMode)
        assertEquals(16f / 9f, plan.playerView.aspectRatio, 0f)
    }

    @Test
    fun `480p 16 by 9 keeps the full 4K active region`() {
        val plan = UhdSurfacePolicy.planFor(854, 480)
        assertNotNull(plan)
        plan!!

        assertEquals(1920, plan.surfaceWidth)
        assertEquals(1080, plan.surfaceHeight)
        assertEquals(3840, plan.canvasWidth)
        assertEquals(2160, plan.canvasHeight)
        assertEquals(3840, plan.activeRegion.width)
        assertEquals(2160, plan.activeRegion.height)
        assertEquals(0, plan.activeRegion.x)
        assertEquals(0, plan.pillarboxPx)
        assertEquals(0, plan.letterboxPx)
        assertEquals(2.0, plan.supersampleFactor, 1e-9)
        assertFalse(plan.canvasLimited)
    }

    @Test
    fun `surface plan only applies to 480p and below`() {
        assertTrue(UhdSurfacePolicy.appliesTo(480))
        assertTrue(UhdSurfacePolicy.appliesTo(360))
        assertFalse(UhdSurfacePolicy.appliesTo(576))
        assertNull(UhdSurfacePolicy.planFor(1280, 720))
        assertNull(UhdSurfacePolicy.planFor(1920, 1080))
    }

    @Test
    fun `the option B constants are exactly the requested surface and canvas`() {
        assertEquals(1920, UhdSurfacePolicy.SURFACE_WIDTH)
        assertEquals(1080, UhdSurfacePolicy.SURFACE_HEIGHT)
        assertEquals(3840, UhdSurfacePolicy.CANVAS_WIDTH)
        assertEquals(2160, UhdSurfacePolicy.CANVAS_HEIGHT)
        assertEquals(16, UhdSurfacePolicy.ASPECT_NUMERATOR)
        assertEquals(9, UhdSurfacePolicy.ASPECT_DENOMINATOR)
    }
}
