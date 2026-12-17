package com.hfrc.ottnavigator.uhdextreme.module.lua

import com.hfrc.ottnavigator.uhdextreme.modules.Module
import com.hfrc.ottnavigator.uhdextreme.modules.ModuleAvailability
import com.hfrc.ottnavigator.uhdextreme.modules.ModuleContext
import com.hfrc.ottnavigator.uhdextreme.modules.ModuleId

/**
 * The engine seam the module contract talks to.
 *
 * [LuaScriptHost] implements it when a bridge exists; [UnavailableLuaEngine] is the truthful
 * default for this tree, where no libmpv.so exists.
 */
interface LuaEngine {
    /** Whether the engine can run on this build/device, with a reason when it cannot. */
    fun availability(context: ModuleContext): ModuleAvailability

    /** Start the engine (load the host). A no-op when unavailable. */
    fun start(context: ModuleContext)

    /** Stop the engine and unload every script. */
    fun stop()
}

/**
 * The real host on this host: unavailable.
 *
 * Lua is embedded in mpv and `libmpv.so` was never produced (see [UnavailableMpvBridge.REASON]
 * and docs/NATIVE_ENGINE.md). This engine reports that instead of pretending to start.
 */
object UnavailableLuaEngine : LuaEngine {
    override fun availability(context: ModuleContext): ModuleAvailability =
        ModuleAvailability.unavailable(UnavailableMpvBridge.REASON)

    override fun start(context: ModuleContext) = Unit

    override fun stop() = Unit
}

/**
 * `:module:lua` as a registry [Module].
 *
 * Availability is delegated to the engine: on this tree the real engine reports UNAVAILABLE with
 * the exact libmpv reason, the base flavor reports that libmpv is full-flavor only, and the
 * registry (t17) never starts an unavailable module. `start`/`stop` are idempotent, so the module
 * passes the shared [com.hfrc.ottnavigator.uhdextreme.modules.ModuleContract] template.
 */
class LuaModule(
    private val engine: LuaEngine = UnavailableLuaEngine,
) : Module {

    override val id: ModuleId = ModuleId.LUA

    override var running: Boolean = false
        private set

    override fun availability(context: ModuleContext): ModuleAvailability = engine.availability(context)

    override fun start(context: ModuleContext) {
        if (running) return
        if (!availability(context).available) return
        engine.start(context)
        running = true
    }

    override fun stop() {
        if (!running) return
        engine.stop()
        running = false
    }

    companion object {
        /** The module id declared by the Gradle wiring; matches `ModuleId.LUA.wire`. */
        const val MODULE_ID: String = "module-lua"
    }
}
