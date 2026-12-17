package com.hfrc.ottnavigator.uhdextreme.ui

import org.junit.Assert.*
import org.junit.Test

class Plazo924Test {
    @Test fun noConfirmationCannotApply() {
        val timer = Plazo924()
        assertFalse(timer.take(10000))
        timer.cancel()
        assertFalse(timer.confirm(12000))
        assertFalse(timer.take(23000))
    }
    @Test fun allowsExactlyOneCommitAfterTenSeconds() {
        val timer = Plazo924()
        assertTrue(timer.confirm(50))
        assertFalse(timer.confirm(51))
        assertEquals(10000L,timer.remaining(50))
        assertEquals(1L,timer.remaining(10049))
        assertFalse(timer.take(10049))
        assertTrue(timer.take(10050))
        assertFalse(timer.take(10050))
        assertFalse(timer.confirm(10051))
    }
    @Test fun cancelBeforeTimeoutPreventsLateCommit() {
        val timer = Plazo924()
        assertTrue(timer.confirm(300))
        assertEquals(1L,timer.remaining(10299))
        timer.cancel()
        assertFalse(timer.take(10300))
        assertFalse(timer.take(15000))
    }
    @Test fun dismissedActivityOrRepeatedKeyCannotTriggerDeletion() {
        val timer = Plazo924()
        assertTrue(timer.confirm(1000))
        assertFalse(timer.confirm(9000))
        timer.cancel()
        timer.cancel()
        assertFalse(timer.take(11000))
        assertFalse(timer.confirm(12000))
    }
}
