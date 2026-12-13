package com.hfrc.ottnavigator.uhdextreme.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp

/**
 * T190 · Dynamic Visual Focus Highlighting — the only focus-highlight primitive of the app.
 *
 * The single source of truth is the REAL Compose focus of the node that paints the treatment:
 * [trackFocus] observes `FocusState.isFocused` of that node and [focusHighlight] paints it. No
 * highlight can be produced from `focusedHomeId`, `restoreHomeId`, a panel identity or a constant.
 *
 * Exclusivity is structural, not coordinated: the treatment is a pure function of one node's own
 * focus, and Compose keeps at most one focused node per focus tree, so at most one node can draw
 * the active treatment. A composable never receives another node's focus as an input.
 *
 * Geometry contract: [focusHighlight] only draws. `drawBehind`, `background` and `border` add no
 * layout node, no size, no padding and no offset, so the 38-element Home contract and every
 * measured box stay byte-identical.
 */
internal object FocusHighlightSpec {

    /**
     * Declared transition for every focus highlight. The contract window is 80..120 ms; 100 ms
     * keeps the ring legible on a 60 Hz TV panel without ever delaying DPAD input: the animation
     * is draw-only and the key event is consumed synchronously by the focus node.
     */
    const val FOCUS_TRANSITION_MS: Int = 100

    /** Semi-transparent shaded background, alpha 0x24 = 14% inside the required 10%..18% band. */
    const val FILL_ARGB: Long = 0x24E8F4FFL

    /** Ice-blue outline (#E8F4FF), fully opaque while focused. */
    const val OUTLINE_ARGB: Long = 0xFFE8F4FFL

    /** 2 dp outline drawn inside the node bounds; `Modifier.border` never changes layout. */
    const val OUTLINE_WIDTH_DP: Float = 2f

    /** Soft outer shadow: drawn, never laid out. */
    const val GLOW_RADIUS_DP: Float = 7f
    const val GLOW_ALPHA: Float = 0.30f
    const val GLOW_STEPS: Int = 3

    /** Moderate ink boost for icon+label: 22% of the distance to white, never a blowout. */
    const val INK_BOOST_FRACTION: Float = 0.22f

    const val TRANSPARENT_ARGB: Long = 0x00000000L

    /** Everything the primitive draws, resolved from the node's own real focus. */
    fun treatment(active: Boolean): FocusHighlightTreatment = FocusHighlightTreatment(
        fillArgb = if (active) FILL_ARGB else TRANSPARENT_ARGB,
        outlineArgb = if (active) OUTLINE_ARGB else TRANSPARENT_ARGB,
        outlineWidthDp = OUTLINE_WIDTH_DP,
        glowAlpha = if (active) GLOW_ALPHA else 0f,
        glowRadiusDp = GLOW_RADIUS_DP,
        inkBoostFraction = if (active) INK_BOOST_FRACTION else 0f,
    )

    /**
     * Moves the ink of an icon or a label towards white while its node owns the focus. Pure ARGB
     * maths so the same value can be unit-tested and reused for every ink token.
     */
    fun boostInkArgb(baseRgb: Long, active: Boolean): Long {
        if (!active) return baseRgb
        val alpha = (baseRgb shr 24) and 0xFFL
        val red = boostChannel((baseRgb shr 16) and 0xFFL)
        val green = boostChannel((baseRgb shr 8) and 0xFFL)
        val blue = boostChannel(baseRgb and 0xFFL)
        return (alpha shl 24) or (red shl 16) or (green shl 8) or blue
    }

    private fun boostChannel(channel: Long): Long =
        channel + ((0xFFL - channel) * INK_BOOST_FRACTION).toLong()
}

/** Resolved (non-animated) treatment for one focus state. Plain data: unit-testable without UI. */
internal data class FocusHighlightTreatment(
    val fillArgb: Long,
    val outlineArgb: Long,
    val outlineWidthDp: Float,
    val glowAlpha: Float,
    val glowRadiusDp: Float,
    val inkBoostFraction: Float,
) {
    val active: Boolean get() = outlineArgb != FocusHighlightSpec.TRANSPARENT_ARGB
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
 * The one highlight painter. [active] must come from [trackFocus] of THIS node's chain.
 *
 * Draws, in this order and without touching layout:
 * 1. a soft outer shadow (`drawBehind`, painted outside the bounds when the parent does not clip);
 * 2. a semi-transparent shaded background (`background`);
 * 3. a 2 dp ice-blue outline (`border`, drawn inside the bounds).
 *
 * All three values animate with [FocusHighlightSpec.FOCUS_TRANSITION_MS]; nothing animates size,
 * padding or position, and no animation is awaited before the key event is processed.
 */
@Composable
internal fun Modifier.focusHighlight(active: Boolean): Modifier {
    val treatment = FocusHighlightSpec.treatment(active)
    val spec = tween<Color>(durationMillis = FocusHighlightSpec.FOCUS_TRANSITION_MS)
    val glowSpec = tween<Float>(durationMillis = FocusHighlightSpec.FOCUS_TRANSITION_MS)
    val fill by animateColorAsState(Color(treatment.fillArgb), spec, label = "focus-fill")
    val outline by animateColorAsState(Color(treatment.outlineArgb), spec, label = "focus-outline")
    val glow by animateFloatAsState(treatment.glowAlpha, glowSpec, label = "focus-glow")
    return this
        .drawBehind {
            if (glow > MIN_DRAWABLE_GLOW) {
                drawSoftOuterGlow(glow, FocusHighlightSpec.GLOW_RADIUS_DP.dp.toPx())
            }
        }
        .background(fill)
        .border(treatment.outlineWidthDp.dp, outline)
}

/** Below this value the shadow is invisible; skipping it keeps unfocused frames free of draws. */
private const val MIN_DRAWABLE_GLOW: Float = 0.01f

/** Soft outer shadow: [FocusHighlightSpec.GLOW_STEPS] translucent rings outside the node bounds. */
private fun DrawScope.drawSoftOuterGlow(alpha: Float, maxRadiusPx: Float) {
    if (maxRadiusPx <= 0f) return
    val layers = FocusHighlightSpec.GLOW_STEPS
    val color = Color(FocusHighlightSpec.OUTLINE_ARGB)
    for (layer in layers downTo 1) {
        val spread = maxRadiusPx * layer.toFloat() / layers.toFloat()
        drawRect(
            color = color,
            alpha = alpha / (layer + 1).toFloat(),
            topLeft = Offset(-spread, -spread),
            size = Size(size.width + spread * 2f, size.height + spread * 2f),
        )
    }
}
