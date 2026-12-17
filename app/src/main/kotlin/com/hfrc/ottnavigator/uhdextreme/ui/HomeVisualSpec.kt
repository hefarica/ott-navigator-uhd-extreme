package com.hfrc.ottnavigator.uhdextreme.ui

import androidx.compose.ui.graphics.Color

/**
 * Appearance-only corrections measured by t128. Geometry, semantic tags and focus are untouched:
 * these values change the drawn glyph/text ink inside the existing boxes.
 *
 * Known limitation (t131): rail slots 2/3/7 still use Material Icons, not the original proprietary
 * glyph set. This correction improves scale and ink only; it is not a visual-fidelity PASS and no
 * exact glyph identity is claimed.
 */
internal object HomeVisualSpec {

    /** Per-slot rail glyph font sizes at 1280x720; boxes stay 38x48/36. */
    val railGlyphSizes: List<Float> = listOf(23f, 21f, 23f, 25f, 24f, 24f, 21f)

    /** 32 sp -> ~22 sp: the reference clock is 48x15 vs the candidate's 70x23. */
    const val CLOCK_TIME_SCALE: Float = 0.69f

    /** Date keeps the 32 dp box; +2 sp and negative tracking reduce 186x20 to ~160x23. */
    const val DATE_FONT_ADD: Float = 2f
    const val DATE_LETTER_SPACING: Float = -2f

    const val RAIL_INK_RGB: Long = 0xFF9A9A9AL
    const val PRIMARY_INK_RGB: Long = 0xFF9A9A9AL
    const val SECONDARY_INK_RGB: Long = 0xFF727272L
    const val CLOCK_INK_RGB: Long = 0xFFA2A2A2L

    val railInk: Color = Color(RAIL_INK_RGB)
    val primaryInk: Color = Color(PRIMARY_INK_RGB)
    val secondaryInk: Color = Color(SECONDARY_INK_RGB)
    val clockInk: Color = Color(CLOCK_INK_RGB)

    fun railGlyphSize(index: Int, layout: HomeLayout): Float {
        require(index in railGlyphSizes.indices) { "rail slot index out of range: $index" }
        val is16x9 = kotlin.math.abs(layout.widthDp * 9f - layout.heightDp * 16f) <= 8f
        return if (is16x9) {
            railGlyphSizes[index] * (layout.widthDp / 1280f)
        } else {
            layout.railIconSize
        }
    }

    fun clockTimeSize(layout: HomeLayout): Float = layout.clockTimeSize * CLOCK_TIME_SCALE

    fun dateFontSize(layout: HomeLayout): Float = layout.clockDateSize + DATE_FONT_ADD
}
