package com.hfrc.ottnavigator.uhdextreme.module.shaders

import com.hfrc.ottnavigator.uhdextreme.module.shaders.LiveFrameBudget.Level
import org.junit.Assert.*
import org.junit.Test

/** No GPU timer query is needed: wall cost and presented cadence both drive the fail-safe. */
class LiveBudgetStallTest {

    @Test
    fun `wall cost steps down then stalls once at FIT`() {
        val b = LiveFrameBudget(50f)
        var stalls = 0
        b.stallListener = { stalls++ }
        assertEquals(Level.MOBILE, b.level)
        repeat(3) { b.sampleWall(20_000_000L) }
        assertEquals(Level.FIT, b.level)
        repeat(12) { b.sampleWall(20_000_000L) }
        assertEquals(1, stalls)
        assertTrue(b.stalled)
        repeat(40) { b.sampleWall(20_000_000L) }
        assertEquals(1, stalls)
    }

    @Test
    fun `wall cost is ignored when GPU timings exist`() {
        val b = LiveFrameBudget(50f)
        b.sample(1L)
        repeat(20) { b.sampleWall(90_000_000L) }
        assertEquals(Level.MOBILE, b.level)
    }

    @Test
    fun `low presented cadence steps down and stalls at FIT`() {
        val b = LiveFrameBudget(50f)
        var stalls = 0
        b.stallListener = { stalls++ }
        repeat(2) { b.presented(10f, 50f) }
        assertEquals(Level.MOBILE, b.level)
        b.presented(10f, 50f)
        assertEquals(Level.FIT, b.level)
        repeat(12) { b.presented(2f, 50f) }
        assertEquals(1, stalls)
        b.resetStall()
        assertFalse(b.stalled)
    }

    @Test
    fun `healthy cadence never stalls`() {
        val b = LiveFrameBudget(50f)
        var stalls = 0
        b.stallListener = { stalls++ }
        repeat(600) { b.presented(50f, 50f) }
        assertEquals(Level.MOBILE, b.level)
        assertEquals(0, stalls)
    }

    @Test
    fun `new stream re-arms the stall detector`() {
        val b = LiveFrameBudget(50f)
        repeat(3) { b.sampleWall(90_000_000L) }
        repeat(12) { b.sampleWall(90_000_000L) }
        assertTrue(b.stalled)
        b.newStream(25f)
        assertFalse(b.stalled)
    }
}
