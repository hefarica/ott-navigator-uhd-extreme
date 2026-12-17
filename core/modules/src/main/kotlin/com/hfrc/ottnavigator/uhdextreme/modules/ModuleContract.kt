package com.hfrc.ottnavigator.uhdextreme.modules

/**
 * The contract every [Module] must pass, expressed as a reusable template instead of a base
 * class.
 *
 * [verify] drives one module through availability, start, start-again, stop and stop-again and
 * returns the violations it found; an empty list means the module honours the contract. It is
 * plain Kotlin with no test-framework dependency, so any module's test source can call it, and a
 * deliberately broken module can be proven to fail it.
 *
 * The template mutates the module and leaves it stopped.
 */
object ModuleContract {
    /**
     * Check [module] against the contract, using [context] for the availability and start calls.
     *
     * Checks, in order:
     * - an unavailable module must give a reason and must not be running;
     * - `stop()` must stop it, and a second `stop()` must be harmless;
     * - `start()` must start it, and a second `start()` must be harmless;
     * - the module must be stoppable again afterwards.
     */
    fun verify(module: Module, context: ModuleContext): List<String> {
        val violations = mutableListOf<String>()
        val availability = module.availability(context)
        if (!availability.available) {
            if (availability.reason.isNullOrBlank()) {
                violations += "unavailable module '" + module.id + "' has no reason"
            }
            module.stop()
            if (module.running) violations += "unavailable module '" + module.id + "' is running"
            return violations
        }
        module.stop()
        if (module.running) violations += "stop() did not stop '" + module.id + "'"
        module.stop()
        if (module.running) violations += "a second stop() started '" + module.id + "'"
        module.start(context)
        if (!module.running) violations += "start() did not start '" + module.id + "'"
        module.start(context)
        if (!module.running) violations += "a second start() stopped '" + module.id + "'"
        module.stop()
        if (module.running) violations += "the final stop() did not stop '" + module.id + "'"
        return violations
    }
}
