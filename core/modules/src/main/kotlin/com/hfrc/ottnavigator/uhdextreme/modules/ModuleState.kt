package com.hfrc.ottnavigator.uhdextreme.modules

/**
 * The registry's resolved state for one module: whether this build may run it, whether it is
 * switched on, and the sentence a person reads otherwise.
 *
 * Invariants: an unavailable module is never enabled, every disabled or unavailable module
 * carries a reason, and only a module that is both available and enabled has no reason. The
 * `require` blocks below make those invariants impossible to forget in a new call site.
 *
 * @property available whether this build and device may run the module.
 * @property enabled whether the persisted flag (or the default) switches it on.
 * @property reason why it is not startable, or null when it is available and enabled.
 */
data class ModuleState(
    val available: Boolean,
    val enabled: Boolean,
    val reason: String?,
) {
    init {
        require(available || !enabled) { "an unavailable module cannot be enabled" }
        require(enabled || !reason.isNullOrBlank()) { "a disabled module needs a reason" }
        require(!enabled || reason == null) { "an enabled module has no reason" }
    }
}
