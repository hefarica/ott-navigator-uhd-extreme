package com.hfrc.ottnavigator.uhdextreme.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThermalWindowTest {
    private val window = ThermalWindow()

    private fun reportSustainedHeat() {
        for (i in 0..5) assertFalse(window.sample(i * 5_000L, 3 + i % 4))
        assertFalse(window.sample(29_999L, 3))
        assertEquals(29_999L, window.hotMs)
        assertTrue(window.sample(30_000L, 3))
        assertTrue(window.sustained)
        assertEquals(30_000L, window.hotMs)
        assertEquals(0L, window.coolMs)
    }

    @Test fun isolatedPeaksDoNotAccumulate() {
        for (i in 0..100) {
            assertFalse(window.sample(i * 2_000L, 6))
            assertFalse(window.sample(i * 2_000L + 1_000L, 2))
        }
        assertEquals(0L, window.hotMs)
        assertFalse(window.sustained)
    }

    @Test fun boundariesUseElapsedTimeAndAllowChangesWithinEachBand() {
        reportSustainedHeat()
        for (i in 0..11) assertTrue(window.sample(31_000L + i * 5_000L, i % 3))
        assertEquals(0L, window.hotMs)
        assertTrue(window.sample(90_999L, 0))
        assertEquals(59_999L, window.coolMs)
        assertFalse(window.sample(91_000L, 2))
        assertEquals(60_000L, window.coolMs)
        assertFalse(window.sustained)
    }

    @Test fun aNewPeakInterruptsCoolingWithoutClearingTheReport() {
        reportSustainedHeat()
        for (i in 0..11) assertTrue(window.sample(31_000L + i * 5_000L, 0))
        assertTrue(window.sample(90_000L, 3))
        assertEquals(0L, window.coolMs)
        assertTrue(window.sample(91_000L, 0))
        assertEquals(0L, window.coolMs)
        assertTrue(window.sample(94_000L, 1))
        assertEquals(3_000L, window.coolMs)
    }

    @Test fun missingReadingsAndTimeDiscontinuitiesCannotReportFalseHeat() {
        for (i in 0..5) assertFalse(window.sample(i * 5_000L, 4))
        assertFalse(window.sample(30_001L, 4))
        assertEquals(0L, window.hotMs)
        assertFalse(window.sample(34_001L, 4))
        assertFalse(window.sample(32_000L, 4))
        assertEquals(0L, window.hotMs)
        assertFalse(window.sample(35_000L, 5))
        assertFalse(window.sample(36_000L, -1))
        assertFalse(window.sample(37_000L, 5))
        assertEquals(0L, window.hotMs)
        repeat(100) { assertFalse(window.sample(37_000L, 3)) }
        assertEquals(0L, window.hotMs)
    }

    @Test fun missingReadingsAndTimeDiscontinuitiesDoNotClearTheReport() {
        reportSustainedHeat()
        for (i in 0..11) assertTrue(window.sample(31_000L + i * 5_000L, 0))
        assertTrue(window.sample(91_001L, 0))
        assertEquals(0L, window.coolMs)
        assertTrue(window.sample(96_001L, 1))
        assertTrue(window.sample(90_000L, 0))
        assertEquals(0L, window.coolMs)
        assertTrue(window.sample(94_000L, 0))
        assertTrue(window.sample(95_000L, 7))
        assertEquals(0L, window.coolMs)
        assertTrue(window.sample(97_000L, 0))
        assertTrue(window.sample(-1L, 0))
        assertTrue(window.sample(100_000L, 0))
        assertEquals(0L, window.coolMs)
        assertTrue(window.sustained)
    }
}
