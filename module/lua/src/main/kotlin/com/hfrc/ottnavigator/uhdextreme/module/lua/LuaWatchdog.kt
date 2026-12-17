package com.hfrc.ottnavigator.uhdextreme.module.lua

import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics

/** The outcome of measuring one script callback against the cooperative budget. */
sealed class WatchdogResult {
    /** The callback identity. */
    abstract val scriptId: String

    /** The measured wall time in milliseconds. */
    abstract val elapsedMs: Long

    /** The callback returned inside the budget. */
    data class Ok(
        override val scriptId: String,
        override val elapsedMs: Long,
    ) : WatchdogResult()

    /** The callback returned after the budget; the host unloads the script. */
    data class Violated(
        override val scriptId: String,
        override val elapsedMs: Long,
        val budgetMs: Long,
    ) : WatchdogResult()
}

/**
 * The cooperative per-callback watchdog.
 *
 * Lua cannot be preemptively aborted from the host: there is no way to interrupt a Lua callback
 * that is stuck in a loop (mpv's Lua has no debug hook installed for us, and the sandbox prelude
 * runs inside the same interpreter). The watchdog therefore measures around the callback
 * wrapper and, when the budget is exceeded, unloads the script as soon as the callback returns —
 * the player stays alive, the offending script does not. The limitation is documented in
 * docs/LUA.md.
 *
 * The budget comes from [Mechanics.Lua.callback_budget_ms] (250 ms); the clock is injectable so
 * the JVM tests are deterministic.
 */
class LuaWatchdog(
    val budgetMs: Long = Mechanics.Lua.callback_budget_ms.toLong(),
    private val nanoTime: () -> Long = System::nanoTime,
) {
    init {
        require(budgetMs > 0L) { "the callback budget must be positive" }
    }

    /** Measure [callback]; [scriptId] is only used for the result and the logs. */
    fun measure(scriptId: String, callback: () -> Unit): WatchdogResult {
        val start = nanoTime()
        callback()
        val elapsedNanos = nanoTime() - start
        val elapsedMs = elapsedNanos / NANOS_PER_MILLISECOND
        return if (elapsedNanos > budgetMs * NANOS_PER_MILLISECOND) {
            WatchdogResult.Violated(scriptId, elapsedMs, budgetMs)
        } else {
            WatchdogResult.Ok(scriptId, elapsedMs)
        }
    }

    companion object {
        /** Nanoseconds in one millisecond; a unit conversion, not a policy value. */
        const val NANOS_PER_MILLISECOND: Long = 1_000_000L
    }
}
