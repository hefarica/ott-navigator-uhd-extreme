package com.hfrc.ottnavigator.uhdextreme.uhd.policy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The ten cases fixed by the T10 table. Each test asserts the route, the canvas and the recorded
 * causes, so a regression in any rule fails by name.
 */
class UhdPresentationPolicyTest {

    private fun decide(
        width: Int,
        height: Int,
        band: SourceBand,
        color: ColorClass,
        tunnelSupported: Boolean,
        pressure: UhdPressure = UhdPressure.NONE,
    ) = UhdPresentationPolicy.decide(
        UhdPolicyInput(
            presented = UhdPresented(width, height),
            band = band,
            color = color,
            tunnelSupported = tunnelSupported,
            pressure = pressure,
        ),
    )

    @Test
    fun `B480 SDR at 1080 renders a 4K canvas`() {
        val decision = decide(1920, 1080, SourceBand.B480, ColorClass.SDR,
            tunnelSupported = true)
        assertEquals(UhdPresentationPath.GL_CHAIN, decision.path)
        assertEquals(3840, decision.canvasWidth)
        assertEquals(2160, decision.canvasHeight)
        assertFalse(decision.canvasLimited)
        assertNull(decision.canvasLimitedCause)
        assertNull(decision.routeCause)
    }

    @Test
    fun `B480 HDR tunnels at the presented resolution`() {
        val decision = decide(1920, 1080, SourceBand.B480, ColorClass.HDR,
            tunnelSupported = true)
        assertEquals(UhdPresentationPath.TUNNEL, decision.path)
        assertEquals(1920, decision.canvasWidth)
        assertEquals(1080, decision.canvasHeight)
        assertFalse(decision.canvasLimited)
        assertNull(decision.routeCause)
    }

    @Test
    fun `B1080 SDR tunnels`() {
        val decision = decide(1920, 1080, SourceBand.B1080, ColorClass.SDR,
            tunnelSupported = true)
        assertEquals(UhdPresentationPath.TUNNEL, decision.path)
        assertEquals(1920, decision.canvasWidth)
        assertEquals(1080, decision.canvasHeight)
        assertFalse(decision.canvasLimited)
    }

    @Test
    fun `B1080 without tunnel support falls back to GL with the cause recorded`() {
        val decision = decide(1920, 1080, SourceBand.B1080, ColorClass.SDR,
            tunnelSupported = false)
        assertEquals(UhdPresentationPath.FALLBACK_GL, decision.path)
        assertEquals(3840, decision.canvasWidth)
        assertEquals(2160, decision.canvasHeight)
        assertFalse(decision.canvasLimited)
        assertEquals(UhdPresentationPolicy.CAUSE_TUNNEL_UNAVAILABLE, decision.routeCause)
    }

    @Test
    fun `B720 SDR uses the GL chain even when the tunnel is supported`() {
        val decision = decide(1280, 720, SourceBand.B720, ColorClass.SDR,
            tunnelSupported = true)
        assertEquals(UhdPresentationPath.GL_CHAIN, decision.path)
        assertEquals(2560, decision.canvasWidth)
        assertEquals(1440, decision.canvasHeight)
        assertTrue(decision.canvasLimited)
        assertEquals(UhdPresentationPolicy.CAUSE_CANVAS_BELOW_4K, decision.canvasLimitedCause)
    }

    @Test
    fun `B480 at 1280x720 doubles to 2560x1440 and marks the canvas limited`() {
        val decision = decide(1280, 720, SourceBand.B480, ColorClass.SDR,
            tunnelSupported = true)
        assertEquals(UhdPresentationPath.GL_CHAIN, decision.path)
        assertEquals(2560, decision.canvasWidth)
        assertEquals(1440, decision.canvasHeight)
        assertTrue(decision.canvasLimited)
        assertEquals(UhdPresentationPolicy.CAUSE_CANVAS_BELOW_4K, decision.canvasLimitedCause)
    }

    @Test
    fun `drop pressure lowers the factor to 1_5 and yields 2880x1620`() {
        val decision = decide(1920, 1080, SourceBand.B480, ColorClass.SDR,
            tunnelSupported = true, pressure = UhdPressure.DROPS)
        assertEquals(UhdPresentationPath.GL_CHAIN, decision.path)
        assertEquals(1.5, UhdPresentationPolicy.factorFor(UhdPressure.DROPS), 0.0)
        assertEquals(2880, decision.canvasWidth)
        assertEquals(1620, decision.canvasHeight)
        assertTrue(decision.canvasLimited)
        assertEquals(UhdPresentationPolicy.CAUSE_CANVAS_BELOW_4K, decision.canvasLimitedCause)
    }

    @Test
    fun `B576 at 4K keeps 4K`() {
        val decision = decide(3840, 2160, SourceBand.B576, ColorClass.SDR,
            tunnelSupported = true)
        assertEquals(UhdPresentationPath.GL_CHAIN, decision.path)
        assertEquals(3840, decision.canvasWidth)
        assertEquals(2160, decision.canvasHeight)
        assertFalse(decision.canvasLimited)
        assertNull(decision.canvasLimitedCause)
    }

    @Test
    fun `GE2160 without tunnel support falls back to GL with the cause recorded`() {
        val decision = decide(3840, 2160, SourceBand.GE2160, ColorClass.SDR,
            tunnelSupported = false)
        assertEquals(UhdPresentationPath.FALLBACK_GL, decision.path)
        assertEquals(3840, decision.canvasWidth)
        assertEquals(2160, decision.canvasHeight)
        assertFalse(decision.canvasLimited)
        assertEquals(UhdPresentationPolicy.CAUSE_TUNNEL_UNAVAILABLE, decision.routeCause)
    }

    @Test
    fun `canvas never exceeds 4K across bands colors and pressures`() {
        val presented = listOf(854 to 480, 720 to 576, 1280 to 720, 1920 to 1080,
            2560 to 1440, 3840 to 2160)
        var checked = 0
        for ((width, height) in presented) {
            for (band in SourceBand.entries) {
                for (color in ColorClass.entries) {
                    for (pressure in UhdPressure.entries) {
                        for (tunnel in listOf(true, false)) {
                            val decision = decide(width, height, band, color, tunnel, pressure)
                            // The factor is 2.0, 1.5 or the 1.0 floor; it can never go lower.
                            assertEquals(1.0, UhdPresentationPolicy.MIN_FACTOR, 0.0)
                            assertTrue(UhdPresentationPolicy.factorFor(pressure) >=
                                UhdPresentationPolicy.MIN_FACTOR)
                            assertTrue(
                                "canvas width ${decision.canvasWidth} > 3840",
                                decision.canvasWidth <= UHD_CANVAS_WIDTH,
                            )
                            assertTrue(
                                "canvas height ${decision.canvasHeight} > 2160",
                                decision.canvasHeight <= UHD_CANVAS_HEIGHT,
                            )
                            assertEquals(0, decision.canvasWidth % 2)
                            assertEquals(0, decision.canvasHeight % 2)
                            if (decision.path == UhdPresentationPath.TUNNEL) {
                                assertEquals(width, decision.canvasWidth)
                                assertEquals(height, decision.canvasHeight)
                                assertFalse(decision.canvasLimited)
                                assertNull(decision.routeCause)
                            } else {
                                assertTrue(decision.canvasWidth >= width)
                                assertTrue(decision.canvasHeight >= height)
                                if (decision.canvasWidth < UHD_CANVAS_WIDTH ||
                                    decision.canvasHeight < UHD_CANVAS_HEIGHT
                                ) {
                                    assertTrue(decision.canvasLimited)
                                    assertNotNull(decision.canvasLimitedCause)
                                } else {
                                    assertFalse(decision.canvasLimited)
                                    assertNull(decision.canvasLimitedCause)
                                }
                                if (decision.path == UhdPresentationPath.FALLBACK_GL) {
                                    assertEquals(UhdPresentationPolicy.CAUSE_TUNNEL_UNAVAILABLE,
                                        decision.routeCause)
                                } else {
                                    assertNull(decision.routeCause)
                                }
                            }
                            checked++
                        }
                    }
                }
            }
        }
        assertEquals(6 * 6 * 2 * 3 * 2, checked)

        // The 1.5 factor also applies to thermal pressure (rule: DROPS/THERMAL).
        assertEquals(1.5, UhdPresentationPolicy.factorFor(UhdPressure.THERMAL), 0.0)
        val thermal = decide(1920, 1080, SourceBand.B720, ColorClass.SDR,
            tunnelSupported = true, pressure = UhdPressure.THERMAL)
        assertEquals(2880, thermal.canvasWidth)
        assertEquals(1620, thermal.canvasHeight)
    }
}
