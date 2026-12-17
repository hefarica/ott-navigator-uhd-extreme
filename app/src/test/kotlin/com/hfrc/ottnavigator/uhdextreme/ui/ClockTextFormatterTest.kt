package com.hfrc.ottnavigator.uhdextreme.ui

import java.util.Calendar
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClockTextFormatterTest {

    @Test
    fun `time pattern is exactly HH mm`() {
        val date = Calendar.getInstance(Locale("es", "ES")).apply {
            set(2026, Calendar.DECEMBER, 12, 14, 5, 0)
        }.time
        val time = ClockTextFormatter.formatTime(date)
        assertTrue("expected HH:mm, got $time", Regex("^\\d{2}:\\d{2}$").matches(time))
        assertEquals(5, time.length)
        assertEquals(ClockTextFormatter.TIME_PATTERN, "HH:mm")
    }

    @Test
    fun `date pattern keeps the month and weekday`() {
        val date = Calendar.getInstance(Locale("es", "ES")).apply {
            set(2026, Calendar.DECEMBER, 12, 14, 5, 0)
        }.time
        val dateText = ClockTextFormatter.formatDate(date)
        assertTrue("expected December in $dateText", dateText.contains("diciembre", ignoreCase = true))
        assertTrue(dateText.contains("12"))
        assertEquals(ClockTextFormatter.DATE_PATTERN, "EEEE, d MMMM")
    }

    @Test
    fun `fit scale shrinks only when the measured text exceeds its box`() {
        assertEquals(1f, ClockTextFormatter.fitScale(40f, 50f), 0.001f)
        assertEquals(1f, ClockTextFormatter.fitScale(49f, 50f), 0.001f)
        assertEquals(0.8f, ClockTextFormatter.fitScale(120f, 100f), 0.001f)
        assertEquals(ClockTextFormatter.MIN_SCALE, ClockTextFormatter.fitScale(1000f, 100f), 0.001f)
        assertEquals(1f, ClockTextFormatter.fitScale(0f, 0f), 0.001f)
    }
}
