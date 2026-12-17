package com.hfrc.ottnavigator.uhdextreme.modules

/**
 * One module the registry can hold.
 *
 * The contract is deliberately small:
 * - [availability] is a pure check: may this build and device run the module? A false answer must
 *   carry a human-readable [ModuleAvailability.reason];
 * - [start] and [stop] are idempotent: starting a running module and stopping a stopped module
 *   are no-ops;
 * - [running] reports which state the module is in.
 *
 * The registry owns whether a module *should* run (device verdict, flavor, persisted flag); the
 * module owns whether it *can*. A module never decides to start itself.
 */
interface Module {
    /** The stable module identity. */
    val id: ModuleId

    /** Whether the module is currently started. */
    val running: Boolean

    /** Whether this build and device may run the module; false must give a reason. */
    fun availability(context: ModuleContext): ModuleAvailability

    /** Start the module. Idempotent: a second call on a running module is a no-op. */
    fun start(context: ModuleContext)

    /** Stop the module. Idempotent: a second call on a stopped module is a no-op. */
    fun stop()
}
