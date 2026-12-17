package com.hfrc.ottnavigator.uhdextreme.module.shaders

import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics
import kotlin.math.ceil

/**
 * The monotonic time source for [FrameBudgetEvent] timestamps.
 *
 * It is injectable so the controller stays deterministic in tests; production passes
 * [SYSTEM]. It is not used for the frame durations themselves (those are measured by the
 * caller), only for event timestamps and the log.
 */
fun interface FrameClock {
    fun nanos(): Long

    companion object {
        /** The process monotonic clock. */
        val SYSTEM: FrameClock = FrameClock { System.nanoTime() }
    }
}

/** One action the controller took on the chain. */
sealed class FrameBudgetEvent {
    /** Monotonic event sequence, starting at 1. */
    abstract val sequence: Long

    /** The [FrameClock] timestamp of the event. */
    abstract val atNanos: Long

    /** The controller disabled [disabledPass] because the p95 exceeded [budgetNanos]. */
    data class Reverted(
        override val sequence: Long,
        override val atNanos: Long,
        val disabledPass: ShaderPass,
        val p95Nanos: Long,
        val budgetNanos: Long,
    ) : FrameBudgetEvent()

    /** A full clean window followed a revert, so [restoredPass] was appended back. */
    data class Recovered(
        override val sequence: Long,
        override val atNanos: Long,
        val restoredPass: ShaderPass,
    ) : FrameBudgetEvent()
}

/**
 * Guards the chain against a GPU/CPU that cannot keep up.
 *
 * Policy (all from [Mechanics.Shader], never a literal here):
 * - a rolling window of [windowFrames] frame durations;
 * - the p95 of a full window is compared with [budgetNanos] = nominal frame interval x
 *   [budgetRatio];
 * - on a breach the **last appended pass** is disabled (the newest, most expensive step), an
 *   event is emitted and the action is logged;
 * - recovery only after a full clean window (every frame of a complete window is within budget);
 *   the disabled pass is appended back, an event is emitted and logged;
 * - while reverted no further revert happens (hysteresis: one pass at a time), and an empty
 *   chain is left alone.
 *
 * The controller never throws on a timing: a pathological duration can only produce an event.
 * Frame times are measurements, so the whole policy is device-independent and unit-testable;
 * measuring them on a real device stays BLOCKED until a target is attached.
 */
class FrameBudgetController(
    chain: ShaderChain,
    nominalFrameIntervalNanos: Long,
    val windowFrames: Int = Mechanics.Shader.frame_window_frames,
    val p95Quantile: Double = Mechanics.Shader.frame_p95_quantile,
    val budgetRatio: Double = Mechanics.Shader.frame_budget_ratio,
    private val clock: FrameClock = FrameClock.SYSTEM,
    private val log: (String) -> Unit = {},
) {
    init {
        require(nominalFrameIntervalNanos > 0L) { "a nominal frame interval must be positive" }
        require(windowFrames > 0) { "the frame window must be positive" }
        require(p95Quantile > 0.0 && p95Quantile <= 1.0) { "the p95 quantile must be in (0, 1]" }
        require(budgetRatio > 0.0) { "the budget ratio must be positive" }
    }

    private val original: ShaderChain = chain
    private val passes: MutableList<ShaderPass> = chain.passes.toMutableList()

    /** The frame budget in nanoseconds, derived from the nominal interval and the ratio. */
    val budgetNanos: Long = (nominalFrameIntervalNanos * budgetRatio).toLong()

    private val samples: ArrayDeque<Long> = ArrayDeque(windowFrames)
    private val eventLog: MutableList<FrameBudgetEvent> = mutableListOf()
    private var sequence: Long = 0L
    private var disabled: ShaderPass? = null

    /** The chain the player should apply now: shorter by the disabled pass while reverted. */
    val current: ShaderChain
        get() = original.copy(passes = passes.toList())

    /** The pass the controller disabled, or null while the full chain is in use. */
    val disabledPass: ShaderPass?
        get() = disabled

    /** Whether the controller is currently in the reverted state. */
    val reverted: Boolean
        get() = disabled != null

    /** Every revert/recover event, oldest first. */
    val events: List<FrameBudgetEvent>
        get() = eventLog.toList()

    /** Record one measured frame duration. Never throws. */
    fun recordFrame(durationNanos: Long) {
        samples.addLast(durationNanos)
        if (samples.size > windowFrames) samples.removeFirst()
        if (samples.size < windowFrames) return

        val p95 = percentile95(samples)
        if (p95 > budgetNanos) {
            if (!reverted) disableLastPass(p95)
        } else if (reverted && samples.all { it <= budgetNanos }) {
            restoreDisabledPass()
        }
    }

    /** Forget the samples and the event history; the chain returns to its original passes. */
    fun reset() {
        samples.clear()
        eventLog.clear()
        sequence = 0L
        if (disabled != null) {
            passes += requireNotNull(disabled)
            disabled = null
        }
    }

    private fun disableLastPass(p95: Long) {
        val pass = passes.removeLastOrNull() ?: return
        disabled = pass
        sequence++
        val event = FrameBudgetEvent.Reverted(
            sequence = sequence,
            atNanos = clock.nanos(),
            disabledPass = pass,
            p95Nanos = p95,
            budgetNanos = budgetNanos,
        )
        eventLog += event
        log("shader chain reverted: disabled pass '" + pass.id + "' p95=" + p95 + "ns budget=" + budgetNanos + "ns")
    }

    private fun restoreDisabledPass() {
        val pass = disabled ?: return
        disabled = null
        passes += pass
        sequence++
        val event = FrameBudgetEvent.Recovered(
            sequence = sequence,
            atNanos = clock.nanos(),
            restoredPass = pass,
        )
        eventLog += event
        log("shader chain recovered: restored pass '" + pass.id + "' after a clean window")
    }

    private fun percentile95(values: Collection<Long>): Long {
        val sorted = values.toLongArray()
        sorted.sort()
        val rank = ceil(p95Quantile * sorted.size).toInt().coerceIn(1, sorted.size)
        return sorted[rank - 1]
    }

    companion object {
        /** Nanoseconds in one second; a unit conversion, not a policy value. */
        const val NANOS_PER_SECOND: Long = 1_000_000_000L

        /** A controller for a frame rate, using the mechanics policy defaults. */
        fun forFps(
            chain: ShaderChain,
            fps: Int,
            clock: FrameClock = FrameClock.SYSTEM,
            log: (String) -> Unit = {},
        ): FrameBudgetController {
            require(fps > 0) { "a frame rate must be positive" }
            return FrameBudgetController(
                chain = chain,
                nominalFrameIntervalNanos = NANOS_PER_SECOND / fps,
                clock = clock,
                log = log,
            )
        }
    }
}
