package com.hfrc.ottnavigator.uhdextreme.modules

import com.hfrc.ottnavigator.uhdextreme.compat.DeviceProfile

/** The outcome of asking the registry to start one module. */
sealed class ModuleStart {
    /** The module was started, or was already running (start is idempotent). */
    data class Started(val id: ModuleId) : ModuleStart()

    /** The registry refused: the module is unavailable or switched off. */
    data class Refused(val id: ModuleId, val reason: String) : ModuleStart()

    /** The module was allowed to start but its own `start()` threw. */
    data class Failed(val id: ModuleId, val cause: String) : ModuleStart()
}

/**
 * The explicit module registry.
 *
 * It is built with [builder], never with reflection: every module is registered by value, so the
 * compiled module graph and the registry cannot drift. It resolves one [ModuleState] per planned
 * [ModuleId] from four inputs:
 * 1. whether the module is compiled into this build and flavor ([ModuleId.fullFlavorOnly]);
 * 2. the probe verdict in [DeviceProfile.moduleStates] - an unavailable verdict always wins;
 * 3. the module's own [Module.availability] check;
 * 4. the persisted flag in [DeviceProfile.moduleFlags], or the module default (heavy off).
 *
 * It never starts a module whose state is unavailable or disabled, and every refusal carries the
 * human-readable reason from that state.
 *
 * @property context the profile and flavor every module is asked and started with.
 */
class ModuleRegistry private constructor(
    private val context: ModuleContext,
    private val storedFlags: Map<String, Boolean>,
    private val flags: Map<String, Boolean>,
    private val modules: List<Module>,
) {
    private val byId: Map<ModuleId, Module> = modules.associateBy { it.id }

    /** One state per planned module, in [ModuleId] order, whether it is registered or not. */
    fun states(): Map<ModuleId, ModuleState> {
        val out = LinkedHashMap<ModuleId, ModuleState>(ModuleId.entries.size)
        for (id in ModuleId.entries) out[id] = state(id)
        return out
    }

    /** The resolved state for [id]. */
    fun state(id: ModuleId): ModuleState {
        val module = byId[id] ?: return unavailable(notCompiledReason(id))
        if (id.fullFlavorOnly && context.flavor == Flavor.BASE) {
            return unavailable("only compiled into the full flavor")
        }
        val verdict = context.profile.moduleStates[id.wire]
        if (verdict != null && !verdict.available) {
            return unavailable(verdict.reason ?: "the device probe refused this module")
        }
        val availability = module.availability(context)
        if (!availability.available) {
            return unavailable(availability.reason ?: "the module reported itself unavailable")
        }
        val explicit = storedFlags[id.wire]
        val enabled = flags[id.wire] ?: id.defaultEnabled
        if (!enabled) {
            return ModuleState(
                available = true,
                enabled = false,
                reason = if (explicit == null) "heavy module: disabled by default" else "disabled in settings",
            )
        }
        return ModuleState(available = true, enabled = true, reason = null)
    }

    /** The module with [id], or null when this build does not compile it in. */
    fun module(id: ModuleId): Module? = byId[id]

    /** The ids of the modules that are available and switched on, in [ModuleId] order. */
    fun enabled(): List<ModuleId> = ModuleId.entries.filter { state(it).enabled }

    /** The ids currently running. */
    fun running(): Set<ModuleId> = modules.filter { it.running }.map { it.id }.toSet()

    /** Start [id] if and only if its state is available and enabled. */
    fun start(id: ModuleId): ModuleStart {
        val state = state(id)
        if (!state.available) return ModuleStart.Refused(id, state.reason ?: "unavailable")
        if (!state.enabled) return ModuleStart.Refused(id, state.reason ?: "disabled")
        val module = byId.getValue(id)
        return try {
            module.start(context)
            ModuleStart.Started(id)
        } catch (error: Exception) {
            ModuleStart.Failed(id, error.message ?: error.javaClass.simpleName)
        }
    }

    /** Start every enabled module, in [ModuleId] order. */
    fun startEnabled(): List<ModuleStart> = enabled().map { start(it) }

    /** Stop [id] when this build has it; stopping a stopped module is a no-op. */
    fun stop(id: ModuleId) {
        byId[id]?.stop()
    }

    /** Stop every registered module, newest registration first. */
    fun stopAll() {
        modules.asReversed().forEach { module -> if (module.running) module.stop() }
    }

    private fun unavailable(reason: String): ModuleState =
        ModuleState(available = false, enabled = false, reason = reason)

    private fun notCompiledReason(id: ModuleId): String =
        if (id.fullFlavorOnly && context.flavor == Flavor.BASE) {
            "only compiled into the full flavor"
        } else {
            "not compiled into this build"
        }

    /** Explicit builder: every module is registered by value, never discovered by reflection. */
    class Builder internal constructor(
        private val context: ModuleContext,
        private val storedFlags: Map<String, Boolean>,
        private val flags: Map<String, Boolean>,
    ) {
        private val modules = LinkedHashMap<ModuleId, Module>()

        /** Register one module. A duplicate id is a programming error, not a silent replace. */
        fun register(module: Module): Builder {
            require(!modules.containsKey(module.id)) {
                "module " + module.id + " is registered twice"
            }
            modules[module.id] = module
            return this
        }

        /** Register several modules. */
        fun registerAll(vararg newModules: Module): Builder {
            newModules.forEach { register(it) }
            return this
        }

        /** Freeze the registry. */
        fun build(): ModuleRegistry = ModuleRegistry(context, storedFlags, flags, modules.values.toList())
    }

    companion object {
        /**
         * A builder whose flags default to the persisted flags of [profile].
         *
         * [profile] is the only device input: the registry reads `moduleStates` and `moduleFlags`
         * from it, so the probe verdict and the user's opt-in travel in the same encrypted blob
         * as the rest of the profile.
         */
        fun builder(
            profile: DeviceProfile,
            flavor: Flavor,
            flags: Map<String, Boolean> = profile.moduleFlags,
        ): Builder {
            // Keep the stored ids separate from the resolved defaults: "absent" must report the
            // heavy-module default reason, "explicitly false" must report "disabled in settings".
            val stored = flags.filterKeys { ModuleId.fromWire(it) != null }
            return Builder(
                ModuleContext(profile = profile, flavor = flavor),
                stored,
                ModuleFlags.defaults() + stored,
            )
        }

        /** Build a registry for [profile] from an explicit module list. */
        fun from(
            profile: DeviceProfile,
            flavor: Flavor,
            modules: List<Module>,
        ): ModuleRegistry = builder(profile, flavor).registerAll(*modules.toTypedArray()).build()
    }
}
