package com.hfrc.ottnavigator.uhdextreme.module.shaders

import androidx.media3.common.Effect
import androidx.media3.effect.Presentation

/** Low-cost live pass for a device where full separable convolutions missed the frame deadline.
 * The geometry and target are still provided by the application's UHD planner. */
object UhdRealtime {
    fun edge(width: Int, height: Int, budget: LiveFrameBudget): Effect = EasuEffect(width, height, budget)
    fun fit(width: Int, height: Int): Effect =
        Presentation.createForWidthAndHeight(width, height, Presentation.LAYOUT_SCALE_TO_FIT)
}
