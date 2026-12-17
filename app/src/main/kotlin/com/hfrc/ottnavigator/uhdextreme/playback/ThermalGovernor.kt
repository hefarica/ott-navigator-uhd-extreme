package com.hfrc.ottnavigator.uhdextreme.playback

import com.hfrc.ottnavigator.uhdextreme.compat.ThermalPolicy
import com.hfrc.ottnavigator.uhdextreme.compat.ThermalStatus
import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics

/** One decision of the thermal watchdog. */
data class ThermalTick(
    val rung: Int,
    val changed: Boolean,
    val reason: String?,
)

/**
 * The sustained-thermal watchdog, kept free of Android types so its exact step-down and recovery
 * arithmetic is unit-testable.
 *
 * Rules, all from the compatibility profile / mechanics contract:
 * - a status at or above the profile thermal ceiling held for `stepDownSeconds` steps the ladder
 *   down exactly `stepDownRungs` rungs;
 * - the ladder never goes below the ceiling rung (0) and never past the last preset;
 * - at most [Mechanics.Director.max_switches] switches are spent per
 *   [Mechanics.Conformance.sample_interval_seconds] window, so a flapping status cannot thrash;
 * - after [Mechanics.Director.recovery_clean] seconds at a status below the ceiling, one rung is
 *   recovered (never more than one per clean window).
 *
 * A profile without a `stepDownSeconds` rule (no probe-confirmed thermal status) never steps down;
 * it only reports the rung it was given.
 */
class ThermalGovernor(
    private val policy: ThermalPolicy,
    private val presetCount: Int,
) {
    var rung: Int = 0
        private set

    private var severeSinceMs: Long? = null
    private var cleanSinceMs: Long? = null
    private val switchTimes = ArrayDeque<Long>()

    private val windowMs: Long =
        Mechanics.Conformance.sample_interval_seconds.toLong() * MILLIS_PER_SECOND
    private val maxSwitchesPerWindow: Int = Mechanics.Director.max_switches

    /** Feed one sampled status. Returns the (possibly unchanged) rung for this sample. */
    fun onTick(nowMs: Long, status: ThermalStatus): ThermalTick {
        if (presetCount <= 1) return ThermalTick(rung, false, null)

        val stepDownSeconds = policy.stepDownSeconds
        val stepDownRungs = policy.stepDownRungs ?: 0
        val atOrAboveCeiling = status.ordinal >= policy.ceiling.ordinal

        if (stepDownSeconds != null && stepDownRungs > 0 && atOrAboveCeiling) {
            cleanSinceMs = null
            val since = severeSinceMs
            if (since == null) {
                severeSinceMs = nowMs
                return ThermalTick(rung, false, null)
            }
            val heldMs = nowMs - since
            if (heldMs < stepDownSeconds.toLong() * MILLIS_PER_SECOND) {
                return ThermalTick(rung, false, null)
            }
            val next = rung + stepDownRungs
            if (next > presetCount - 1) {
                return ThermalTick(rung, false, null)
            }
            if (!canSwitch(nowMs)) {
                return ThermalTick(rung, false, null)
            }
            severeSinceMs = nowMs
            rung = next
            recordSwitch(nowMs)
            return ThermalTick(rung, true, "severe_held_" + stepDownSeconds + "s")
        }

        severeSinceMs = null
        if (rung <= 0) {
            cleanSinceMs = null
            return ThermalTick(rung, false, null)
        }
        val cleanSince = cleanSinceMs
        if (cleanSince == null) {
            cleanSinceMs = nowMs
            return ThermalTick(rung, false, null)
        }
        val cleanMs = nowMs - cleanSince
        if (cleanMs < Mechanics.Director.recovery_clean.toLong() * MILLIS_PER_SECOND) {
            return ThermalTick(rung, false, null)
        }
        if (!canSwitch(nowMs)) {
            return ThermalTick(rung, false, null)
        }
        cleanSinceMs = nowMs
        rung -= 1
        recordSwitch(nowMs)
        return ThermalTick(rung, true, "recovered_" + Mechanics.Director.recovery_clean + "s_clean")
    }

    /**
     * Manual quality cycle (PROG_BLUE): move one preset down the fixed ladder and wrap to the
     * ceiling. This is user input, not a thermal decision, so it does not spend the switch
     * budget; it only resets the sustained-status timers so the next step-down window starts
     * fresh.
     */
    fun cycleManual(): Int {
        severeSinceMs = null
        cleanSinceMs = null
        rung = (rung + 1) % presetCount
        return rung
    }

    private fun canSwitch(nowMs: Long): Boolean {
        while (switchTimes.isNotEmpty() && nowMs - switchTimes.first() > windowMs) {
            switchTimes.removeFirst()
        }
        return switchTimes.size < maxSwitchesPerWindow
    }

    private fun recordSwitch(nowMs: Long) {
        switchTimes.addLast(nowMs)
    }

    private companion object {
        const val MILLIS_PER_SECOND: Long = 1000L
    }
}
