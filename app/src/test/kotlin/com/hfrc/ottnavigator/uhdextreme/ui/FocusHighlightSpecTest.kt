package com.hfrc.ottnavigator.uhdextreme.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T190 · numeric contract of the one focus-highlight primitive.
 *
 * These values are the target of the 80..120 ms transition and of the simultaneous visual
 * treatment required by the task (shaded fill + ice outline + moderate ink boost + soft shadow).
 * They are asserted on the same functions the UI calls, so a change of the drawn treatment
 * without a change of this contract fails here.
 */
class FocusHighlightSpecTest {

    @Test
    fun `transition is declared and inside the 80-120 ms window`() {
        assertEquals(100, FocusHighlightSpec.FOCUS_TRANSITION_MS)
        assertTrue(
            "transition ${FocusHighlightSpec.FOCUS_TRANSITION_MS} ms is outside 80..120 ms",
            FocusHighlightSpec.FOCUS_TRANSITION_MS in 80..120,
        )
    }

    @Test
    fun `unfocused treatment paints nothing`() {
        val idle = FocusHighlightSpec.treatment(active = false)
        assertFalse(idle.active)
        assertEquals(FocusHighlightSpec.TRANSPARENT_ARGB, idle.fillArgb)
        assertEquals(FocusHighlightSpec.TRANSPARENT_ARGB, idle.outlineArgb)
        assertEquals(0f, idle.glowAlpha, 0f)
        assertEquals(0f, idle.inkBoostFraction, 0f)
        // The width is a constant of the modifier, it is not a paint amount.
        assertEquals(2f, idle.outlineWidthDp, 0.001f)
    }

    @Test
    fun `focused treatment combines fill, outline, glow and ink boost`() {
        val active = FocusHighlightSpec.treatment(active = true)
        assertTrue(active.active)

        // 1) semi-transparent shaded background, alpha 0.10..0.18
        val fillAlpha = ((active.fillArgb shr 24) and 0xFF) / 255f
        assertTrue("fill alpha $fillAlpha out of 0.10..0.18", fillAlpha in 0.10f..0.18f)
        assertEquals(0xE8L, (active.fillArgb shr 16) and 0xFF) // ice #E8F4FF
        assertEquals(0xF4L, (active.fillArgb shr 8) and 0xFF)
        assertEquals(0xFFL, active.fillArgb and 0xFF)

        // 2) visible ice-blue outline, 1..2 dp, fully opaque
        assertEquals(0xFFL, (active.outlineArgb shr 24) and 0xFF)
        assertTrue(active.outlineWidthDp in 1f..2f)

        // 3) soft outer shadow
        assertTrue(active.glowAlpha > 0f)
        assertTrue(active.glowRadiusDp > 0f)
        assertTrue(FocusHighlightSpec.GLOW_STEPS >= 2)

        // 4) moderate ink boost: brighter, never burned out
        assertTrue(active.inkBoostFraction > 0f)
        assertTrue(active.inkBoostFraction < 0.5f)
    }

    @Test
    fun `ink boost brightens every channel and keeps the alpha`() {
        val base = 0xFF9A9A9AL
        assertEquals("inactive ink is untouched", base, FocusHighlightSpec.boostInkArgb(base, false))

        val boosted = FocusHighlightSpec.boostInkArgb(base, true)
        assertEquals("alpha must not change", 0xFFL, (boosted shr 24) and 0xFF)
        for (shift in listOf(16, 8, 0)) {
            val before = (base shr shift) and 0xFF
            val after = (boosted shr shift) and 0xFF
            assertTrue("channel at $shift must brighten ($before -> $after)", after > before)
            assertTrue("channel at $shift is burned out ($after)", after < 0xFF)
        }
    }

    @Test
    fun `ink boost is bounded for every Home ink token`() {
        val tokens = listOf(
            HomeVisualSpec.RAIL_INK_RGB,
            HomeVisualSpec.PRIMARY_INK_RGB,
            HomeVisualSpec.SECONDARY_INK_RGB,
            HomeVisualSpec.CLOCK_INK_RGB,
        )
        for (token in tokens) {
            val boosted = FocusHighlightSpec.boostInkArgb(token, true)
            val delta = ((boosted shr 16) and 0xFF) - ((token shr 16) and 0xFF)
            assertTrue("token ${token.toString(16)} must brighten", delta > 0)
            assertTrue("token ${token.toString(16)} boost is not moderate: $delta", delta <= 0x40)
        }
    }
}
