package com.hfrc.ottnavigator.uhdextreme

import com.hfrc.ottnavigator.uhdextreme.compat.ThermalPolicy
import com.hfrc.ottnavigator.uhdextreme.compat.ThermalStatus
import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics
import com.hfrc.ottnavigator.uhdextreme.playback.ThermalGovernor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The sustained-thermal arithmetic: one rung down after the configured SEVERE window, one rung
 * back after the clean window, never past either end, and no motion when the profile has no rule.
 */
class ThermalGovernorTest {

    private val stepSeconds = Mechanics.Thermal.severe_stepdown_seconds.toLong()
    private val recoverySeconds = Mechanics.Director.recovery_clean.toLong()

    private fun governor(): ThermalGovernor = ThermalGovernor(
        ThermalPolicy(
            ceiling = ThermalStatus.SEVERE,
            stepDownSeconds = Mechanics.Thermal.severe_stepdown_seconds,
            stepDownRungs = Mechanics.Thermal.severe_stepdown_rungs,
            usesApi28Proxy = false,
        ),
        presetCount = 3,
    )

    @Test
    fun `steps down exactly one rung after the severe window`() {
        val governor = governor()
        assertEquals(0, governor.onTick(0L, ThermalStatus.NONE).rung)
        assertEquals(0, governor.onTick(0L, ThermalStatus.SEVERE).rung)
        assertEquals(0, governor.onTick(stepSeconds * 1000L - 1L, ThermalStatus.SEVERE).rung)
        val tick = governor.onTick(stepSeconds * 1000L, ThermalStatus.SEVERE)
        assertTrue("the step-down must fire at the window", tick.changed)
        assertEquals(1, tick.rung)
        assertEquals("severe_held_" + stepSeconds + "s", tick.reason)
    }

    @Test
    fun `recovers one rung after a clean window`() {
        val governor = governor()
        governor.onTick(0L, ThermalStatus.SEVERE)
        governor.onTick(stepSeconds * 1000L, ThermalStatus.SEVERE)
        assertEquals(1, governor.rung)
        val cleanStart = stepSeconds * 1000L + 1L
        governor.onTick(cleanStart, ThermalStatus.NONE)
        assertEquals(1, governor.onTick(cleanStart + recoverySeconds * 1000L - 1L, ThermalStatus.NONE).rung)
        val recovered = governor.onTick(cleanStart + recoverySeconds * 1000L, ThermalStatus.NONE)
        assertTrue(recovered.changed)
        assertEquals(0, recovered.rung)
    }

    @Test
    fun `never steps below the last preset or above the ceiling`() {
        val governor = ThermalGovernor(
            ThermalPolicy(
                ThermalStatus.SEVERE,
                Mechanics.Thermal.severe_stepdown_seconds,
                Mechanics.Thermal.severe_stepdown_rungs,
                false,
            ),
            presetCount = 2,
        )
        governor.onTick(0L, ThermalStatus.SEVERE)
        governor.onTick(stepSeconds * 1000L, ThermalStatus.SEVERE)
        assertEquals(1, governor.rung)
        governor.onTick(
            stepSeconds * 1000L + Mechanics.Conformance.sample_interval_seconds.toLong() * 1000L + stepSeconds * 1000L,
            ThermalStatus.SEVERE,
        )
        assertTrue("rung stays inside the ladder", governor.rung in 0..1)
    }

    @Test
    fun `a profile without a step-down rule never steps down`() {
        val governor = ThermalGovernor(ThermalPolicy(ThermalStatus.SEVERE, null, null, false), 3)
        assertEquals(0, governor.onTick(0L, ThermalStatus.SEVERE).rung)
        assertEquals(0, governor.onTick(600_000L, ThermalStatus.SEVERE).rung)
    }

    @Test
    fun `manual quality cycle moves one rung and resets the timers`() {
        val governor = governor()
        assertEquals(1, governor.cycleManual())
        assertEquals(2, governor.cycleManual())
        assertEquals(0, governor.cycleManual())
        assertFalse("a manual cycle is not a thermal decision", governor.onTick(0L, ThermalStatus.NONE).changed)
    }
}
