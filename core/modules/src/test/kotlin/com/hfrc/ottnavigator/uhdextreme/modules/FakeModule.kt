package com.hfrc.ottnavigator.uhdextreme.modules

/**
 * A module that honours the contract, with counters so a test can prove what the registry did.
 *
 * `start` and `stop` are idempotent in the sense the contract cares about: the module ends in the
 * state the call asks for, and calling again is harmless.
 */
class FakeModule(
    override val id: ModuleId,
    private val availability: ModuleAvailability = ModuleAvailability.available(),
    private val failOnStart: Boolean = false,
) : Module {

    var availabilityCalls: Int = 0
        private set

    var startCalls: Int = 0
        private set

    var stopCalls: Int = 0
        private set

    var lastContext: ModuleContext? = null
        private set

    override var running: Boolean = false
        private set

    override fun availability(context: ModuleContext): ModuleAvailability {
        availabilityCalls++
        lastContext = context
        return availability
    }

    override fun start(context: ModuleContext) {
        startCalls++
        lastContext = context
        if (failOnStart) throw IllegalStateException("fake start failure for " + id.wire)
        running = true
    }

    override fun stop() {
        stopCalls++
        running = false
    }
}
