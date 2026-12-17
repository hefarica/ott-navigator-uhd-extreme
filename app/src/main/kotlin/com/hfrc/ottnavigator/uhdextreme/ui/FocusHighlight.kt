package com.hfrc.ottnavigator.uhdextreme.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

/**
 * T190/T192 · the ONE focus-highlight primitive: the real Compose focus of the node is the only
 * source of truth, and the drawn treatment is the one measured on the original APK.
 *
 * T16 · the treatment is no longer invented. REA of `studio.scillarium.ottnavigator` 1.6.9.4
 * (`docs/coordination/deepseek/T190-FOCUS/REA-ORIGINAL-FOCUS.md`, t14) measured:
 *  - `selector_menu.xml`: `state_focused|state_pressed|state_selected -> @drawable/bg_rounded_light`,
 *    default -> transparent. The focus of the original is a FILL of the view, not a ring.
 *  - `bg_rounded_light.xml`: shape rectangle, `corners radius=2dp`, `solid=?attr/bg_light`,
 *    NO stroke and NO padding.
 *  - `item_bg_selector.xml` (cells): focused/selected/pressed -> `bg_rounded_light`,
 *    unfocused -> `?attr/bg_normal`.
 *  - `focus_animator_normal` (scale 1.075/1.1) exists in the resources with NO duration and ZERO
 *    runtime references → not reproduced. No scale, no glow, no stroke here.
 *
 * `bg_light` is a theme ATTRIBUTE: `style/AppTheme` declares `#FFA0A0A0`, but the capture measured by
 * the operator renders the fill as **#163A5D at ~0.63 alpha** (compositing solved per channel over
 * 11.470 differing pixels: 0.562 / 0.6225 / 0.7055 — not identical, so the composite is not a plain
 * alpha-over; the acceptance is the resulting PIXEL, not the formula). Both values are declared: the
 * theme token ([THEME_BG_LIGHT_RGB]) and the rendered fill ([FOCUS_FILL_RGB]).
 */
internal object FocusHighlightSpec {

    /** Rendered focus fill measured on the reference capture (bg_light of the active palette). */
    const val FOCUS_FILL_RGB: Long = 0xFF163A5DL

    /**
     * Effective fill alpha measured on the reference capture. `border` and `glow` are gone: the
     * original draws a single filled rounded rectangle.
     */
    const val FOCUS_FILL_ALPHA: Float = 0.63f

    /**
     * Colour the reference capture RENDERS with the element focused: `0.63 * #163A5D + 0.37 *
     * #110909 = #14283E`. This is the target pixel (window #11253D..#162A40).
     */
    const val FOCUS_RENDERED_RGB: Long = 0xFF14283EL

    /**
     * Pre-mix that produced the rendered pixel with the measured 0.63 alpha. Kept as evidence of the
     * formula; the painter no longer uses it (see [FOCUS_FILL_ARGB]).
     *
     * T27: the alpha pre-mix made the fill DEPEND on the surface underneath, so the same focus
     * rendered #112840 on a primary tile and #0E233A on a secondary one (measured by t26 on the
     * emulator; the secondary base is darker). The operator reads that as "not the same colour".
     */
    const val FOCUS_FILL_PREMIX_RGB: Long = 0xFF0D2D50L

    /**
     * Fill actually painted: OPAQUE with the measured rendered colour.
     *
     * T27 formula: `fill = FOCUS_RENDERED_RGB` (alpha 0xFF), so `composite(fill, anyBase) = fill` and
     * every surface renders exactly #14283E. Uniformity is guaranteed by construction instead of
     * compensating a different pre-mix per group.
     */
    const val FOCUS_FILL_ARGB: Long = 0xFF14283EL

    /** `style/AppTheme` `bg_light` (documented; the capture renders the value above). */
    const val THEME_BG_LIGHT_RGB: Long = 0xFFA0A0A0L

    /** `bg_rounded_light.xml` `<corners android:radius="2dp">`. */
    const val CORNER_RADIUS_DP: Float = 2f

    /**
     * Transition. The original declares NO duration and never runs its scale animator at runtime
     * (0 references), so the 100 ms fade is a PORT DECISION, declared as NO COMPUTED in the REA.
     */
    const val FOCUS_TRANSITION_MS: Int = 100

    // ------------------------------------------------------------------ measured theme tokens
    /** `?attr/bg_dark` (AppTheme) — panel/rail background. */
    const val BG_DARK_RGB: Long = 0xFF202020L

    /** `?attr/bg_normal` (AppTheme) — the unfocused cell background. */
    const val BG_NORMAL_RGB: Long = 0xFF606060L

    /** `?attr/fg_normal` (AppTheme) — normal text. */
    const val FG_NORMAL_RGB: Long = 0xFFF0F0F0L

    /** `?attr/fg_highlight` (AppTheme) — highlighted text / subtitle. */
    const val FG_HIGHLIGHT_RGB: Long = 0xFFB0D0FFL

    /** Opacity of the measured icon drawables. */
    const val ICON_ALPHA: Float = 0.7f
    const val ICON_ALPHA_STRONG: Float = 0.8f

    /** Opacity of the measured clock drawable (it also carries a contour). */
    const val CLOCK_ALPHA: Float = 0.9f

    const val TRANSPARENT_ARGB: Long = 0x00000000L

    /** Everything the primitive draws, resolved from the node's own real focus. */
    fun treatment(active: Boolean): FocusHighlightTreatment = FocusHighlightTreatment(
        fillArgb = if (active) FOCUS_FILL_ARGB else TRANSPARENT_ARGB,
        cornerRadiusDp = CORNER_RADIUS_DP,
    )

    /**
     * Ink of a label for the current focus state.
     *
     * T27: the original does NOT change the title colour on focus. `res/layout/launcher_item.xml`
     * declares the tile title's `android:textColor=?0x7f040229`, and `0x7f040229` is
     * `attr/fg_normal` = `#fff0f0f0` in AppTheme; the reference capture shows the focused label in
     * white, not celeste. `fg_highlight` is reserved for subtitles/realce text. The focus signal is
     * the fill, so the title keeps [FG_NORMAL_RGB] in both states.
     */
    fun inkArgb(active: Boolean): Long = FG_NORMAL_RGB

    /** Ink for secondary text: `fg_normal` at the measured icon alpha. */
    fun dimInkArgb(): Long = withAlpha(FG_NORMAL_RGB, ICON_ALPHA)

    /**
     * Ink of an ICON. T27: the glyph keeps the same family as the title — opaque `fg_normal` while
     * focused and the measured idle alpha (0.7 / 0.8) otherwise. No `fg_highlight` on focus, so no
     * celeste icon either.
     */
    fun iconInkArgb(active: Boolean, idleAlpha: Float): Long =
        if (active) FG_NORMAL_RGB else withAlpha(FG_NORMAL_RGB, idleAlpha)

    /** A copy of [argb] with the given alpha in the top byte (rounded, like the constant above). */
    fun withAlpha(argb: Long, alpha: Float): Long {
        val a = Math.round(alpha.coerceIn(0f, 1f) * 255f).toLong()
        return (a shl 24) or (argb and 0xFFFFFFL)
    }
}

/** Resolved (non-animated) treatment for one focus state. Plain data: unit-testable without UI. */
internal data class FocusHighlightTreatment(
    val fillArgb: Long,
    val cornerRadiusDp: Float,
) {
    val active: Boolean get() = fillArgb != FocusHighlightSpec.TRANSPARENT_ARGB
}

/**
 * The one focus observer.
 *
 * ORDER IS THE MECHANISM: a `FocusEventModifierNode` only resolves a `FocusTargetNode` that sits
 * BELOW it in the modifier chain (Compose UI 1.6.8, `FocusEventModifierNodeKt.getFocusState` walks
 * children only). `Modifier.focusable().onFocusChanged { }` therefore observes `Inactive` forever
 * and the highlight freezes — the T190 defect. This helper must be inserted BEFORE the focus
 * target of the same chain:
 *
 * ```
 * Modifier.trackFocus { focused = it }   //  before
 *     .focusable()                       //  the focus target
 * ```
 */
internal fun Modifier.trackFocus(onFocusChange: (Boolean) -> Unit): Modifier =
    this.onFocusChanged { onFocusChange(it.isFocused) }

/**
 * The one highlight painter: a filled rounded rectangle, exactly like `bg_rounded_light`.
 *
 * Draws with `background(color, shape)` only — no stroke, no shadow, no scale, and no layout node,
 * so size, padding and position are untouched. [active] must come from [trackFocus] of THIS node.
 */
@Composable
internal fun Modifier.focusHighlight(active: Boolean): Modifier {
    val treatment = FocusHighlightSpec.treatment(active)
    val spec = tween<Color>(durationMillis = FocusHighlightSpec.FOCUS_TRANSITION_MS)
    val fill by animateColorAsState(Color(treatment.fillArgb), spec, label = "focus-fill")
    val shape: Shape = if (treatment.cornerRadiusDp > 0f) {
        RoundedCornerShape(treatment.cornerRadiusDp.dp)
    } else {
        RectangleShape
    }
    return this.background(fill, shape)
}
