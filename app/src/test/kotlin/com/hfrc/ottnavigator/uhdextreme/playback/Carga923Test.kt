package com.hfrc.ottnavigator.uhdextreme.playback

import org.junit.Assert.*
import org.junit.Test

/** Exercises the Media3-facing reserve, independently of the transport ledger. */
class Carga923Test {
    private fun reserve(goal: Int): LiveReserve =
        LiveReserve(240000, 5000, 8000000).apply {
            reset()
            profile(goal, 900, 1800)
            protect(90000, 4000000, false, 1000)
        }

    @Test fun refillsEarlyWithoutChangingSelectedStartupAndReturn() {
        for ((goal, gap) in listOf(3000 to 250, 6000 to 250, 9000 to 375,
                12000 to 500, 24000 to 500, 180000 to 500)) {
            val r = reserve(goal)
            assertEquals(goal, r.target)
            assertFalse(r.ready(899L, false, 0))
            assertTrue(r.ready(900L, false, 0))
            assertFalse(r.load(goal.toLong(), 0))
            assertFalse(r.load(goal-gap+1L, 0))
            assertTrue(r.load(goal-gap+0L, 0))
            assertTrue(r.load(goal-1L, 0))
            assertFalse(r.load(goal.toLong(), 0))
            assertFalse(r.ready(1799L, true, 0))
            assertTrue(r.ready(1800L, true, 0))
        }
    }

    @Test fun measuredVisualDemandAndMemoryLimits() {
        val r = reserve(12000)
        assertEquals(180, r.visualLead(180))
        assertFalse(r.load(12000, 0))
        assertFalse(r.load(11681, 0))
        assertTrue(r.load(11680, 0))
        assertFalse(r.load(12000, 0))
        assertEquals(250, r.visualLead(750))
        assertFalse(r.load(11751, 0))
        assertTrue(r.load(11750, 0))
        assertFalse(r.load(3000, 4000000))
        assertFalse(r.ready(0, true, 4000000))
        assertTrue(r.load(3000, 3900000))
    }
}
