package com.hfrc.ottnavigator.uhdextreme.compat

import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics

/**
 * The RAM class of the device, from the measured total only.
 *
 * The boundaries are the mechanics contract's own: [Mechanics.Budget.ram_class_2gb_max_mb] is
 * the top of the 2 GB class and [Mechanics.Budget.ram_class_4gb_min_mb] the bottom of the 4 GB
 * class. Everything between them is [MID].
 */
enum class RamClass {
    TWO_GB,
    MID,
    FOUR_GB_PLUS,
}

/**
 * The bitrate-independent playback budget the app may use.
 *
 * Every field is derived from measured [DeviceFacts] and the mechanics contract; nothing here
 * is keyed to a model name.
 *
 * @property maxWidth widest decoded frame allowed.
 * @property maxHeight tallest decoded frame allowed.
 * @property maxFps frame-rate ceiling.
 * @property allowTunneled whether tunneled playback may be used. False unless proven.
 * @property thermalCeiling thermal status at or above which playback degrades.
 * @property ramClass the RAM class the budget was built for.
 * @property cacheBudgetBytes the media-cache budget in bytes, never an invented default.
 * @property targetBufferBytes the explicit `targetBufferBytes` to configure. It is always an
 *   explicit positive byte count, never `-1`, which is what
 *   [Mechanics.Budget.target_buffer_bytes_never_negative] demands on a 2 GB box.
 * @property panicBufferSeconds the refill floor used when playback is already starving.
 * @property maxPanels how many simultaneous video panels the box may render.
 * @property allowPip whether picture-in-picture may be offered.
 * @property allowSixK whether a 6K rung may ever be offered. Never on 2 GB.
 */
data class PlaybackBudget(
    val maxWidth: Int,
    val maxHeight: Int,
    val maxFps: Int,
    val allowTunneled: Boolean,
    val thermalCeiling: ThermalStatus,
    val ramClass: RamClass,
    val cacheBudgetBytes: Long,
    val targetBufferBytes: Long,
    val panicBufferSeconds: Int,
    val maxPanels: Int,
    val allowPip: Boolean,
    val allowSixK: Boolean,
) {
    /** Convenience for callers that only want to know whether this is the 2 GB class. */
    val isTwoGigabyteClass: Boolean
        get() = ramClass == RamClass.TWO_GB
}

/**
 * The buffer plan for one playback session.
 *
 * @property targetBufferSeconds `min(cap, cacheBudgetBytes * bitsPerByte / targetBitrateBps)`
 *   clamped to the contract's floor and cap.
 * @property targetBufferBytes the explicit byte count to hand to Media3 / ExoPlayer.
 * @property panicBufferSeconds the refill floor used when playback is already starving.
 */
data class BufferPlan(
    val targetBufferSeconds: Int,
    val targetBufferBytes: Long,
    val panicBufferSeconds: Int,
)

/**
 * The RAM, thermal and bitrate policy. Pure functions of the measured facts plus a target
 * bitrate, so every boundary is unit-testable without a device.
 *
 * LAW reminders encoded here:
 * - a 2 GB box is capped at 1080p60, and 4K there is an SR upscale unless the codec *and*
 *   thermal facts sustain native 4K;
 * - 6K is refused on 2 GB no matter what the decoder claims;
 * - `targetBufferBytes` is always explicit, never `-1`.
 */
object BudgetPolicy {

    /** The RAM class for a measured total, using the contract's two class boundaries. */
    fun ramClassFor(totalRamMb: Int): RamClass = when {
        totalRamMb <= Mechanics.Budget.ram_class_2gb_max_mb -> RamClass.TWO_GB
        totalRamMb >= Mechanics.Budget.ram_class_4gb_min_mb -> RamClass.FOUR_GB_PLUS
        else -> RamClass.MID
    }

    /** The cache budget in mebibytes for a measured total. */
    fun cacheBudgetMbFor(totalRamMb: Int): Int = when (ramClassFor(totalRamMb)) {
        RamClass.TWO_GB -> Mechanics.Budget.cache_budget_2gb_mb
        RamClass.MID -> Mechanics.Budget.cache_budget_mid_mb
        RamClass.FOUR_GB_PLUS -> Mechanics.Budget.cache_budget_4gb_mb
    }

    /** The cache budget in bytes. */
    fun cacheBudgetBytesFor(totalRamMb: Int): Long =
        cacheBudgetMbFor(totalRamMb).toLong() * Mechanics.Budget.bytes_per_megabyte

    /** How many simultaneous panels the box may render. */
    fun maxPanelsFor(ramClass: RamClass): Int = when (ramClass) {
        RamClass.TWO_GB -> Mechanics.Decoder.multiview_max_panels_2gb
        else -> Mechanics.Decoder.multiview_max_panels_default
    }

    /** The budget for [facts], with every ceiling derived from the measured facts. */
    fun budget(facts: DeviceFacts): PlaybackBudget {
        val ramClass = ramClassFor(facts.totalRamMb)
        val cacheBytes = cacheBudgetBytesFor(facts.totalRamMb)
        val declaredWidth = facts.decode.maxWidth ?: Mechanics.Probe.fallback_max_width_px
        val declaredHeight = facts.decode.maxHeight ?: Mechanics.Probe.fallback_max_height_px
        val declaredFps = facts.decode.maxFps ?: Mechanics.Probe.fallback_max_fps

        val native4kSustained = claims4k(declaredWidth, declaredHeight) && thermalSustains4k(facts)
        val twoGbCapped = ramClass == RamClass.TWO_GB && !native4kSustained

        val maxWidth = if (twoGbCapped) minOf(declaredWidth, Mechanics.Decoder.two_gb_max_width_px) else declaredWidth
        val maxHeight = if (twoGbCapped) minOf(declaredHeight, Mechanics.Decoder.two_gb_max_height_px) else declaredHeight
        val maxFps = if (twoGbCapped) minOf(declaredFps, Mechanics.Decoder.two_gb_max_fps) else declaredFps

        return PlaybackBudget(
            maxWidth = maxWidth,
            maxHeight = maxHeight,
            maxFps = maxFps,
            allowTunneled = Mechanics.Probe.tunnel_default_enabled || facts.decode.tunneled == true,
            thermalCeiling = ThermalStatus.SEVERE,
            ramClass = ramClass,
            cacheBudgetBytes = cacheBytes,
            targetBufferBytes = cacheBytes,
            panicBufferSeconds = Mechanics.Budget.target_buffer_seconds_panic,
            maxPanels = maxPanelsFor(ramClass),
            allowPip = Mechanics.Decoder.pip_enabled,
            allowSixK = sixKAllowed(facts, ramClass, declaredWidth),
        )
    }

    /**
     * The buffer plan for [budget] at [targetBitrateBps].
     *
     * `targetBufferSeconds = min(cap, cacheBudgetBytes * bitsPerByte / targetBitrateBps)`,
     * never below the contract's floor, never above its cap. A bitrate the caller does not
     * know yet (zero or negative) gets the floor, not a divide-by-zero.
     */
    fun bufferPlan(budget: PlaybackBudget, targetBitrateBps: Long): BufferPlan {
        val cap = Mechanics.Budget.target_buffer_seconds_cap
        val floor = Mechanics.Budget.target_buffer_seconds_floor
        val computed = if (targetBitrateBps <= 0L) {
            floor.toLong()
        } else {
            budget.cacheBudgetBytes * Mechanics.Budget.bits_per_byte / targetBitrateBps
        }
        val seconds = computed.coerceIn(floor.toLong(), cap.toLong()).toInt()
        return BufferPlan(
            targetBufferSeconds = seconds,
            targetBufferBytes = budget.targetBufferBytes,
            panicBufferSeconds = budget.panicBufferSeconds,
        )
    }

    /** The buffer plan for [facts] at [targetBitrateBps]. */
    fun bufferPlan(facts: DeviceFacts, targetBitrateBps: Long): BufferPlan =
        bufferPlan(budget(facts), targetBitrateBps)

    /** Whether the declared width/height reach the contract's 4K classification thresholds. */
    fun claims4k(declaredWidth: Int, declaredHeight: Int): Boolean =
        declaredWidth >= Mechanics.Ladder.resolution_4k_min_px ||
            declaredHeight >= Mechanics.Player.res_class_4k_min_h

    /** Whether the declared width reaches the contract's 6K classification threshold. */
    fun claims6k(declaredWidth: Int): Boolean =
        declaredWidth >= Mechanics.Ladder.resolution_6k_min_px

    /**
     * Whether a 6K rung may ever be offered.
     *
     * Two independent gates, both from the contract: the RAM class must reach
     * [Mechanics.Budget.sixk_min_ram_mb] and the decoder must declare
     * [Mechanics.Ladder.resolution_6k_min_px]. A 2 GB box therefore never gets 6K.
     */
    fun sixKAllowed(facts: DeviceFacts, ramClass: RamClass, declaredWidth: Int): Boolean =
        ramClass == RamClass.FOUR_GB_PLUS &&
            facts.totalRamMb >= Mechanics.Budget.sixk_min_ram_mb &&
            claims6k(declaredWidth)

    /**
     * Whether the thermal facts sustain native 4K on a 2 GB box.
     *
     * The platform status is preferred; when the platform does not expose it (API 21 .. 28)
     * the measured headroom is compared against [Mechanics.Director.thermal_margin]. No
     * reading at all means "not sustained": silence is never a yes.
     */
    fun thermalSustains4k(facts: DeviceFacts): Boolean {
        val status = facts.thermal.status
        if (status != null) {
            return status == ThermalStatus.NONE || status == ThermalStatus.LIGHT
        }
        val headroom = facts.thermal.headroomCelsius
        if (headroom != null) {
            return headroom >= Mechanics.Director.thermal_margin
        }
        return false
    }
}
