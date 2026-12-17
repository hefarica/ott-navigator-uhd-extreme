package com.hfrc.ottnavigator.uhdextreme.ui

/**
 * T16 · the design tokens of the original OTT Navigator 1.6.9.4, measured with `aapt2` in
 * `docs/coordination/deepseek/T190-FOCUS/REA-ORIGINAL-FOCUS.md` (t14). Nothing here is invented:
 * every value comes from `style/AppTheme` or from the `style/Palette.*` catalogue of the APK.
 *
 * The five tokens the UI uses are `bg_light` (focus fill), `bg_dark`, `bg_normal`, `fg_normal` and
 * `fg_highlight`. `bg_light` is a THEME ATTRIBUTE, so its value depends on the active palette: the
 * manifest theme (`AppTheme`) declares `#FFA0A0A0`, while the reference capture renders `#163A5D`
 * at ~0.63 alpha. [DEFAULT] is the palette that reproduces the measured render.
 */
internal data class PaletteTokens(
    val name: String,
    /** `?attr/bg_light` — the focus fill. */
    val bgLight: Long,
    /** `?attr/bg_dark` — panel and rail background. */
    val bgDark: Long,
    /** `?attr/bg_normal` — unfocused cell background. */
    val bgNormal: Long,
    /** `?attr/fg_highlight` — focused/highlighted text. */
    val fgHighlight: Long,
    /** `?attr/fg_normal` — normal text. */
    val fgNormal: Long = OriginalPalettes.FG_NORMAL_DEFAULT,
)

internal object OriginalPalettes {

    /** `style/AppTheme` (`android:theme` of the manifest) — the default the app ships with. */
    const val FG_NORMAL_DEFAULT: Long = 0xFFF0F0F0L

    /** `style/AppTheme` token values, measured. */
    val APP_THEME: PaletteTokens = PaletteTokens(
        name = "AppTheme",
        bgLight = FocusHighlightSpec.THEME_BG_LIGHT_RGB, // #FFA0A0A0
        bgDark = 0xFF202020L,
        bgNormal = 0xFF606060L,
        fgHighlight = 0xFFB0D0FFL,
        fgNormal = FG_NORMAL_DEFAULT,
    )

    /**
     * The palette the operator's reference capture renders: `bg_light` #163A5D. Its other tokens are
     * the measured AppTheme ones because the capture's rail and text match them.
     */
    val CAPTURED: PaletteTokens = PaletteTokens(
        name = "CapturedDefault",
        bgLight = FocusHighlightSpec.FOCUS_FILL_RGB, // #FF163A5D
        bgDark = 0xFF202020L,
        bgNormal = 0xFF606060L,
        fgHighlight = 0xFFB0D0FFL,
        fgNormal = FG_NORMAL_DEFAULT,
    )

    /** Palette used by the UI: the one that reproduces the measured pixels. */
    val DEFAULT: PaletteTokens = CAPTURED

    /**
     * `style/Palette.*` as measured in the APK (30 of the 61 palettes that declare `bg_light`; the
     * full table and the reproduction script live in the REA document, §B.2/B.4).
     */
    val ALL: List<PaletteTokens> = listOf(
        APP_THEME,
        CAPTURED,
        PaletteTokens("BerryBlues", 0xFF4D648DL, 0xFF1E1F26L, 0xFF283655L, 0xFFB0D1F9L),
        PaletteTokens("BlueGray", 0xFF546E7AL, 0xFF13191CL, 0xFF37474FL, 0xFFB0D0FFL),
        PaletteTokens("BlueMintGlass", 0xE0506070L, 0xD0152535L, 0xD0425262L, 0xFF749EEAL),
        PaletteTokens("Brilax", 0xFF6C697DL, 0xFF2D2843L, 0xFF4C495DL, 0xFFD0ABFFL),
        PaletteTokens("Brown", 0xFF6D4C41L, 0xFF1F1311L, 0xFF4E342EL, 0xFFF0D0D0L),
        PaletteTokens("Browny", 0xFFA6452CL, 0xFF301B28L, 0xFF523634L, 0xFFFDD5A2L),
        PaletteTokens("CharcoalSienna", 0xFF376E6FL, 0xFF2E151BL, 0xFF2F4454L, 0xFFDA7B93L),
        PaletteTokens("Contrast", 0xFF606060L, 0xFF000000L, 0xFF181818L, 0xFFF0A0F0L),
        PaletteTokens("Cyan", 0xFF00ACC1L, 0xFF003032L, 0xFF00838FL, 0xFFA0D0F0L),
        PaletteTokens("Dark", 0xFF222D32L, 0xFF070912L, 0xFF1B2227L, 0xFF7F9F7FL),
        PaletteTokens("DeepPurple", 0xFF5E35B1L, 0xFF180D49L, 0xFF4527A0L, 0xFFF0D0EFL),
        PaletteTokens("EclecticShades", 0xFF8E8268L, 0xFF484953L, 0xFF743D26L, 0xFF96C3E1L),
        PaletteTokens("ForestGreenGlass", 0xD028A428L, 0xD00A280AL, 0xA0196519L, 0xFFB0FFB0L),
        PaletteTokens("FruitGarden", 0xFFB38540L, 0xFF563E20L, 0xFF7E7B15L, 0xFFEBDF00L),
        PaletteTokens("Gray", 0xFF757575L, 0xFF151515L, 0xFF424242L, 0xFFD0B0B0L),
        PaletteTokens("Green", 0xFF43A047L, 0xFF0D2F10L, 0xFF2E7D32L, 0xFFD0FFD0L),
        PaletteTokens("IcelandBeauty", 0xFF598234L, 0xFF505160L, 0xFF68829EL, 0xFFBEDD48L),
        PaletteTokens("LightBlue", 0xFF039BE5L, 0xFF012B4DL, 0xFF0277BDL, 0xFFA0D0FFL),
        PaletteTokens("MilkChoko", 0xFFA08070L, 0xFF503020L, 0xFF806153L, 0xFFF0D0C0L),
        PaletteTokens("ModernContrast", 0xFF61892FL, 0xFF222629L, 0xFF474B4FL, 0xFF96D242L),
        PaletteTokens("NavyGlass", 0xD00000CCL, 0xD0000032L, 0xA0000080L, 0xFFC0C0FFL),
        PaletteTokens("Pink", 0xFFD81B60L, 0xFF440727L, 0xFF880E4FL, 0xFFE0E0FFL),
        PaletteTokens("Purple", 0xFF8E24AAL, 0xFF250746L, 0xFF6A1B9AL, 0xFFD0B0F0L),
        PaletteTokens("Red", 0xFFC62828L, 0xFF5B0E0EL, 0xFF971C1CL, 0xFFF0B0B0L),
        PaletteTokens("RedClay", 0xFF742810L, 0xFF46211AL, 0xFF693D3DL, 0xFFDA7556L),
        PaletteTokens("Teal", 0xFF00897BL, 0xFF002620L, 0xFF00695CL, 0xFFA0E0D0L),
        PaletteTokens("Vermautumn", 0xFF9B4F0FL, 0xFF1E434CL, 0xFF5D130FL, 0xFFC99E10L),
        PaletteTokens("VividBlues", 0xFF29648AL, 0xFF25274DL, 0xFF464866L, 0xFF2E9CCAL),
        PaletteTokens("WateryGreen", 0xFF2C7873L, 0xFF021C1EL, 0xFF004445L, 0xFF6FB98FL),
    )

    /**
     * Resolves a palette by name. An unknown or absent name falls back to [DEFAULT] (the measured
     * capture), never to a value invented at the call site.
     *
     * KNOWN HOLE (declared, not hidden): the "Estilo visual" row of Ajustes is where the original
     * offers this catalogue, but wiring a selector would create new UI, which the operator excluded
     * from this task. The catalogue and this resolver exist and are tested; the selector is pending.
     */
    fun resolve(name: String?): PaletteTokens =
        ALL.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: DEFAULT
}

/**
 * T16 · typography as design: the original uses `sans-serif-condensed` at a fixed scale of
 * 22/17/15/13/12/11 sp. The port already bundles Roboto Condensed (`Fira`), which is that family on
 * Android. [snap] folds any size into the measured scale so no off-scale value survives, without
 * touching the structure of any screen.
 */
internal object OriginalType {

    /** The measured scale, smallest first. */
    val SCALE_SP: List<Float> = listOf(11f, 12f, 13f, 15f, 17f, 22f)

    const val XXS: Float = 11f
    const val XS: Float = 12f
    const val S: Float = 13f
    const val M: Float = 15f
    const val L: Float = 17f
    const val XL: Float = 22f

    /** Name of the measured family; the port serves it with the bundled Roboto Condensed. */
    const val FAMILY: String = "sans-serif-condensed"

    /** Nearest measured size. Exact ties go to the larger size, so text never shrinks by accident. */
    fun snap(sizeSp: Float): Float {
        if (SCALE_SP.isEmpty()) return sizeSp
        var best = SCALE_SP.first()
        var bestDistance = kotlin.math.abs(sizeSp - best)
        for (candidate in SCALE_SP) {
            val distance = kotlin.math.abs(sizeSp - candidate)
            if (distance < bestDistance || (distance == bestDistance && candidate > best)) {
                best = candidate
                bestDistance = distance
            }
        }
        return best
    }

    fun snap(sizeSp: Int): Float = snap(sizeSp.toFloat())
}
