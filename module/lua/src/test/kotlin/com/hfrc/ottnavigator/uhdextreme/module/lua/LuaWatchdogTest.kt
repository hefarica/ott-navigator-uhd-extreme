package com.hfrc.ottnavigator.uhdextreme.module.lua

import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The cooperative watchdog: budget from Mechanics, violation unload, reload path. */
class LuaWatchdogTest {

    @Test
    fun `the budget comes from the mechanics contract`() {
        assertEquals(250L, Mechanics.Lua.callback_budget_ms.toLong())
        assertEquals(Mechanics.Lua.callback_budget_ms.toLong(), LuaWatchdog().budgetMs)
    }

    @Test
    fun `a callback inside the budget passes`() {
        var now = 0L
        val watchdog = LuaWatchdog(nanoTime = { now })

        val result = watchdog.measure("safe") { now += 100 * LuaWatchdog.NANOS_PER_MILLISECOND }

        val ok = result as WatchdogResult.Ok
        assertEquals(100L, ok.elapsedMs)
        assertEquals("safe", ok.scriptId)
    }

    @Test
    fun `a callback over the budget is a violation`() {
        var now = 0L
        val watchdog = LuaWatchdog(nanoTime = { now })

        val result = watchdog.measure("timeout_loop") { now += 400 * LuaWatchdog.NANOS_PER_MILLISECOND }

        val violated = result as WatchdogResult.Violated
        assertEquals(400L, violated.elapsedMs)
        assertEquals(watchdog.budgetMs, violated.budgetMs)
    }

    @Test
    fun `a real long-running callback is unloaded, logged and the player survives`() {
        val bridge = FakeMpvBridge()
        val logs = mutableListOf<String>()
        val host = LuaScriptHost(LuaFixtures.repository(), bridge, LuaWatchdog(), logs::add)
        host.load("safe")

        val result = host.runGuarded("safe") { Thread.sleep(350) }

        val violation = result as GuardedCallbackResult.Violation
        assertTrue("the reason must name the budget: " + violation.reason, violation.reason.contains("budget"))
        assertTrue(violation.elapsedMs >= 250L)
        assertTrue("the violating script must be unloaded", bridge.loaded.isEmpty())
        assertEquals(ScriptState.VIOLATED, host.status("safe")?.state)
        assertTrue(logs.any { it.contains("watchdog violation") })
    }

    @Test
    fun `a script can be reloaded after a watchdog violation`() {
        var now = 0L
        val bridge = FakeMpvBridge()
        val host = LuaScriptHost(LuaFixtures.repository(), bridge, LuaWatchdog(nanoTime = { now }), {})
        host.load("safe")
        val first = host.runGuarded("safe") { now += 500 * LuaWatchdog.NANOS_PER_MILLISECOND }
        assertTrue(first is GuardedCallbackResult.Violation)

        val reloaded = host.reload("safe")

        assertEquals(ScriptLoadResult.Loaded("safe"), reloaded)
        assertEquals(ScriptState.LOADED, host.status("safe")?.state)
        assertTrue(bridge.isLoaded("safe"))
    }

    @Test
    fun `a callback inside the budget keeps the script loaded`() {
        var now = 0L
        val bridge = FakeMpvBridge()
        val host = LuaScriptHost(LuaFixtures.repository(), bridge, LuaWatchdog(nanoTime = { now }), {})
        host.load("safe")

        val result = host.runGuarded("safe") { now += 10 * LuaWatchdog.NANOS_PER_MILLISECOND }

        assertTrue(result is GuardedCallbackResult.Ok)
        assertTrue(bridge.isLoaded("safe"))
    }
}
