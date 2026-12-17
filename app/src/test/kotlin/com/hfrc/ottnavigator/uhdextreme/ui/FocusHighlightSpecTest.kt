package com.hfrc.ottnavigator.uhdextreme.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T16 · numeric contract of the focus fill, replacing the invented ring of t3.
 *
 * Every value asserted here is the one measured on the original APK (REA t14): the focus is a
 * FILLED rounded rectangle (`bg_rounded_light`: radius 2 dp, `solid=?attr/bg_light`, no stroke),
 * with `fg_highlight` as the focused ink. The rendered `bg_light` of the reference capture is
 * #163A5D at ~0.63 alpha; `style/AppTheme` declares #FFA0A0A0 and both are pinned.
 */
class FocusHighlightSpecTest {

    @Test
    fun `transition is a declared port decision inside the 80-120 ms window`() {
        assertEquals(100, FocusHighlightSpec.FOCUS_TRANSITION_MS)
        assertTrue(FocusHighlightSpec.FOCUS_TRANSITION_MS in 80..120)
    }

    @Test
    fun `unfocused treatment paints nothing and keeps the measured radius`() {
        val idle = FocusHighlightSpec.treatment(active = false)
        assertFalse(idle.active)
        assertEquals(FocusHighlightSpec.TRANSPARENT_ARGB, idle.fillArgb)
        assertEquals(2f, idle.cornerRadiusDp, 0.001f)
    }

    @Test
    fun `focused treatment is the measured fill with a 2dp radius and nothing else`() {
        val active = FocusHighlightSpec.treatment(active = true)
        assertTrue(active.active)
        // corner radius of bg_rounded_light.xml
        assertEquals(2f, active.cornerRadiusDp, 0.001f)
        // T27: opaque, so the fill does not depend on the surface underneath
        assertEquals(0xFFL, (active.fillArgb shr 24) and 0xFF)
        // Measured reference colour, kept as the declared token.
        assertEquals(0xFF163A5DL, FocusHighlightSpec.FOCUS_FILL_RGB)
        // Painted colour = the measured rendered pixel #14283E.
        assertEquals(0xFF14283EL, FocusHighlightSpec.FOCUS_RENDERED_RGB)
        assertEquals(0x14L, (active.fillArgb shr 16) and 0xFF)
        assertEquals(0x28L, (active.fillArgb shr 8) and 0xFF)
        assertEquals(0x3EL, active.fillArgb and 0xFF)
        // The translucent pre-mix of t16 stays documented as the formula that produced that pixel.
        assertEquals(0xFF0D2D50L, FocusHighlightSpec.FOCUS_FILL_PREMIX_RGB)
        // The theme token is documented, not used for the fill.
        assertEquals(0xFFA0A0A0L, FocusHighlightSpec.THEME_BG_LIGHT_RGB)
        assertEquals(0.63f, FocusHighlightSpec.FOCUS_FILL_ALPHA, 0.001f)
    }

    @Test
    fun `the opaque fill renders the measured pixel on every surface`() {
        // T27: the fill is opaque, so every surface renders the SAME colour (primary and secondary
        // tiles compose over different bases; measured #112840 vs #0E233A with the t16 pre-mix).
        val bases = listOf(
            0xFF202020L, // ?attr/bg_dark
            0xFF10161BL, // wallpaper dark
            0xFF606060L, // ?attr/bg_normal
            0xFF110909L, // reference capture base
        )
        for (base in bases) {
            val composite = composite(FocusHighlightSpec.FOCUS_FILL_ARGB, base)
            assertEquals(
                "fill over ${hex(base)} must be the measured pixel, got ${hex(composite)}",
                0,
                delta(composite, 0xFF14283EL),
            )
            assertTrue("composite ${hex(composite)} outside the measured window", withinCompositeWindow(composite))
        }
    }

    @Test
    fun `focused ink stays fg_normal like the original`() {
        // launcher_item.xml: textColor=?0x7f040229 = attr/fg_normal = #fff0f0f0. fg_highlight is for
        // subtitles, never for the focused title.
        assertEquals(0xFFF0F0F0L, FocusHighlightSpec.inkArgb(true))
        assertEquals(0xFFF0F0F0L, FocusHighlightSpec.inkArgb(false))
        assertEquals(0xFFF0F0F0L, FocusHighlightSpec.iconInkArgb(true, FocusHighlightSpec.ICON_ALPHA))
        assertEquals(0xFFF0F0F0L, FocusHighlightSpec.iconInkArgb(true, FocusHighlightSpec.ICON_ALPHA_STRONG))
        assertEquals(0xB3L, (FocusHighlightSpec.iconInkArgb(false, FocusHighlightSpec.ICON_ALPHA) shr 24) and 0xFF)
        // secondary ink: fg_normal at the measured icon alpha (0.7 -> 0xB3)
        assertEquals(0xB3L, (FocusHighlightSpec.dimInkArgb() shr 24) and 0xFF)
        assertEquals(0xF0L, (FocusHighlightSpec.dimInkArgb() shr 16) and 0xFF)
        assertEquals(0.7f, FocusHighlightSpec.ICON_ALPHA, 0.001f)
        assertEquals(0.8f, FocusHighlightSpec.ICON_ALPHA_STRONG, 0.001f)
        assertEquals(0.9f, FocusHighlightSpec.CLOCK_ALPHA, 0.001f)
    }

    @Test
    fun `theme tokens keep their measured values`() {
        assertEquals(0xFF202020L, FocusHighlightSpec.BG_DARK_RGB)
        assertEquals(0xFF606060L, FocusHighlightSpec.BG_NORMAL_RGB)
        assertEquals(0xFFF0F0F0L, FocusHighlightSpec.FG_NORMAL_RGB)
        assertEquals(0xFFB0D0FFL, FocusHighlightSpec.FG_HIGHLIGHT_RGB)
        assertEquals(0xFFF0F0F0L, OriginalPalettes.APP_THEME.fgNormal)
        assertEquals(0xFFA0A0A0L, OriginalPalettes.APP_THEME.bgLight)
        assertEquals(0xFF163A5DL, OriginalPalettes.DEFAULT.bgLight)
    }

    @Test
    fun `palette catalogue is the source of the five tokens`() {
        val names = OriginalPalettes.ALL.map { it.name }
        assertTrue("the catalogue must contain the measured palettes", names.size >= 30)
        assertEquals("names are unique", names.size, names.distinct().size)
        for (palette in OriginalPalettes.ALL) {
            assertTrue("${palette.name} bgLight alpha is implausible", ((palette.bgLight shr 24) and 0xFF) >= 0x10)
            assertTrue("${palette.name} must declare the five tokens", palette.bgDark != 0L && palette.fgNormal != 0L)
        }
        // measured values from the REA table
        assertEquals(0xFF546E7AL, OriginalPalettes.resolve("BlueGray").bgLight)
        assertEquals(0xFF222D32L, OriginalPalettes.resolve("Dark").bgLight)
        assertEquals(0xFF8E8268L, OriginalPalettes.resolve("EclecticShades").bgLight)
        assertEquals(OriginalPalettes.DEFAULT, OriginalPalettes.resolve("no-such-palette"))
        assertEquals(OriginalPalettes.DEFAULT, OriginalPalettes.resolve(null))
    }

    @Test
    fun `typography folds every size into the measured scale`() {
        assertEquals(listOf(11f, 12f, 13f, 15f, 17f, 22f), OriginalType.SCALE_SP)
        assertEquals(11f, OriginalType.snap(7), 0.001f)   // IngestScreen 7sp outlier
        assertEquals(22f, OriginalType.snap(24), 0.001f)  // stray 24sp
        assertEquals(17f, OriginalType.snap(18), 0.001f)
        assertEquals(15f, OriginalType.snap(14), 0.001f)  // tie -> larger
        assertEquals(22f, OriginalType.snap(26), 0.001f)
        assertEquals(11f, OriginalType.snap(9), 0.001f)
        for (size in listOf(7, 9, 10, 14, 16, 18, 19, 20, 24, 26, 30)) {
            assertTrue("snap($size) is off-scale", OriginalType.snap(size) in OriginalType.SCALE_SP)
        }
        assertEquals(15f, OriginalType.snap(15f), 0.001f)
        assertEquals("sans-serif-condensed", OriginalType.FAMILY)
    }

    // ------------------------------------------------------------------ helpers

    private fun composite(fillArgb: Long, backgroundArgb: Long): Long {
        val alpha = ((fillArgb shr 24) and 0xFF) / 255.0
        fun channel(shift: Int): Long {
            val f = (fillArgb shr shift) and 0xFF
            val b = (backgroundArgb shr shift) and 0xFF
            return Math.round(alpha * f + (1 - alpha) * b)
        }
        return (0xFFL shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    private fun delta(a: Long, b: Long): Int =
        (0..2).sumOf { shift ->
            kotlin.math.abs(((a shr (shift * 8)) and 0xFF) - ((b shr (shift * 8)) and 0xFF)).toInt()
        }

    private fun withinCompositeWindow(argb: Long): Boolean {
        fun inRange(shift: Int, low: Long, high: Long): Boolean {
            val value = (argb shr shift) and 0xFF
            return value in low..high
        }
        return inRange(16, 0x11, 0x16) && inRange(8, 0x25, 0x2A) && inRange(0, 0x3D, 0x40)
    }

    private fun hex(argb: Long): String = "#" + argb.toString(16).padStart(8, '0')
}
