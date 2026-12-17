package com.hfrc.ottnavigator.uhdextreme.ui

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure text contract for the Home clock. The displayed patterns never change; the runtime only
 * shrinks the font when the measured text is wider than its fixed semantic box.
 *
 * Known limitation (t149/t153): the fit is based on measured text width inside the existing
 * clockWidth/dateWidth boxes. It does not move bounds, tags, HomeFocus or colors, and it is not a
 * visual-fidelity PASS.
 */
internal object ClockTextFormatter {

    const val TIME_PATTERN: String = "HH:mm"
    const val DATE_PATTERN: String = "EEEE, d MMMM"
    const val MIN_SCALE: Float = 0.5f

    private val locale = Locale("es", "ES")

    fun formatTime(date: Date): String = SimpleDateFormat(TIME_PATTERN, locale).format(date)

    fun formatDate(date: Date): String = SimpleDateFormat(DATE_PATTERN, locale).format(date)

    /**
     * 1.0 when the text already fits; otherwise shrink with a small safety margin. Never returns
     * more than 1.0, and never less than [MIN_SCALE].
     */
    fun fitScale(textWidthPx: Float, boxWidthPx: Float): Float {
        if (textWidthPx <= 0f || boxWidthPx <= 0f) return 1f
        if (textWidthPx <= boxWidthPx * 0.98f) return 1f
        return (boxWidthPx / textWidthPx * 0.96f).coerceIn(MIN_SCALE, 1f)
    }
}
