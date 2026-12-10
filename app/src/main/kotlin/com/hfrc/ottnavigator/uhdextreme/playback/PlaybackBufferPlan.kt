package com.hfrc.ottnavigator.uhdextreme.playback

import com.hfrc.ottnavigator.uhdextreme.compat.BudgetPolicy
import com.hfrc.ottnavigator.uhdextreme.compat.PlaybackBudget
import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics

/**
 * The exact numbers handed to Media3's `DefaultLoadControl`.
 *
 * Every field derives from [BudgetPolicy] / [Mechanics]; no new policy number is introduced:
 *
 * - [minBufferMs] = the contract floor (30 s);
 * - [maxBufferMs] = `BudgetPolicy.bufferPlan` seconds, i.e. the 90 s intent with the RAM/cache
 *   ceiling applied, clamped to the contract floor (on a 2 GB profile that is the 32 MiB cache
 *   result, not 90 s);
 * - [bufferForPlaybackMs] and [bufferForPlaybackAfterRebufferMs] = the contract panic seconds
 *   (15 s), which is the pre-roll this app uses;
 * - [targetBufferBytes] = the explicit positive byte count from `BudgetPolicy`; `-1` is impossible.
 */
data class LoadControlPlan(
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val bufferForPlaybackMs: Int,
    val bufferForPlaybackAfterRebufferMs: Int,
    val targetBufferBytes: Int,
)

object PlaybackBufferPlan {

    fun forProfile(budget: PlaybackBudget, targetBitrateBps: Long): LoadControlPlan {
        val plan = BudgetPolicy.bufferPlan(budget, targetBitrateBps)
        val floorMs = Mechanics.Budget.target_buffer_seconds_floor * MILLIS_PER_SECOND
        val capMs = Mechanics.Budget.target_buffer_seconds_cap * MILLIS_PER_SECOND
        val maxMs = minOf(plan.targetBufferSeconds * MILLIS_PER_SECOND, capMs).coerceAtLeast(floorMs)
        val preRollMs = plan.panicBufferSeconds * MILLIS_PER_SECOND
        require(plan.targetBufferBytes > 0L) {
            "BudgetPolicy produced a non-positive targetBufferBytes"
        }
        require(plan.targetBufferBytes <= Int.MAX_VALUE.toLong()) {
            "targetBufferBytes does not fit Media3's int LoadControl API"
        }
        require(maxMs in floorMs..capMs) { "maxBufferMs escaped the mechanics floor/cap" }
        require(preRollMs <= floorMs) { "pre-roll must not exceed the minimum buffer" }
        return LoadControlPlan(
            minBufferMs = floorMs,
            maxBufferMs = maxMs,
            bufferForPlaybackMs = preRollMs,
            bufferForPlaybackAfterRebufferMs = preRollMs,
            targetBufferBytes = plan.targetBufferBytes.toInt(),
        )
    }

    private const val MILLIS_PER_SECOND: Int = 1000
}
