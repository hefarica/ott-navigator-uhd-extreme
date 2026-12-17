package com.hfrc.ottnavigator.uhdextreme.player

import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics

/** One deterministic switch from the engine in use to the next candidate. */
data class EngineSwitch(
    val from: EngineId,
    val to: EngineId,
)

/**
 * Chooses the engine to use and owns the fallback decision.
 *
 * The policy is deterministic: [candidates] is an ordered preference list whose first entry is
 * the primary engine, and after [Mechanics.Player.engine_fallback_failures] consecutive failures
 * on the engine in use the selector moves to the next candidate. A success resets the counter but
 * does not move back; [reset] returns to the primary engine. With no candidates the selector
 * reports no engine, and the caller must stay stopped instead of guessing.
 */
interface PlayerEngineSelector {
    /** The candidate engines in preference order; the first entry is the primary engine. */
    val candidates: List<EngineId>

    /** The engine that should be used now, or null when no candidate was supplied. */
    fun current(): EngineId?

    /** Record one failed attempt on [current] and return the engine to use next. */
    fun recordFailure(): EngineId?

    /** Record one success on [current]; the consecutive-failure counter resets. */
    fun recordSuccess()

    /** How many consecutive failures are recorded on [current]. */
    fun consecutiveFailures(): Int

    /** The switches that happened, oldest first, for the diagnostics log. */
    fun switches(): List<EngineSwitch>

    /** Return to the primary engine and clear the counter and the switch history. */
    fun reset()
}

/**
 * The deterministic fallback policy described by [PlayerEngineSelector].
 *
 * It holds only the counter and the choice: it never instantiates, starts or stops an engine.
 * [failureThreshold] defaults to [Mechanics.Player.engine_fallback_failures] and is exposed so a
 * test or the diagnostics screen can quote the value it actually used.
 */
class FallbackEngineSelector(
    override val candidates: List<EngineId>,
    val failureThreshold: Int = Mechanics.Player.engine_fallback_failures,
) : PlayerEngineSelector {

    private var index: Int = 0
    private var failures: Int = 0
    private val history: MutableList<EngineSwitch> = mutableListOf()

    override fun current(): EngineId? = candidates.getOrNull(index)

    override fun recordFailure(): EngineId? {
        val active = current() ?: return null
        failures++
        if (failures < failureThreshold) return active
        failures = 0
        val next = candidates.getOrNull(index + 1) ?: return active
        index++
        history += EngineSwitch(active, next)
        return next
    }

    override fun recordSuccess() {
        failures = 0
    }

    override fun consecutiveFailures(): Int = failures

    override fun switches(): List<EngineSwitch> = history.toList()

    override fun reset() {
        index = 0
        failures = 0
        history.clear()
    }
}
