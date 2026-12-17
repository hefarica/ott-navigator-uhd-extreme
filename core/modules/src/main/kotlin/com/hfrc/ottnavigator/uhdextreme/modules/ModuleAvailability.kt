package com.hfrc.ottnavigator.uhdextreme.modules

/**
 * Whether a module may run in this build and device, and why not when it may not.
 *
 * @property available whether the module may start.
 * @property reason the sentence a person reads when [available] is false; it is mandatory then.
 */
data class ModuleAvailability(
    val available: Boolean,
    val reason: String? = null,
) {
    init {
        require(available || !reason.isNullOrBlank()) {
            "an unavailable module needs a human-readable reason"
        }
    }

    companion object {
        /** An available module. */
        fun available(): ModuleAvailability = ModuleAvailability(true)

        /** An unavailable module with the sentence that explains it. */
        fun unavailable(reason: String): ModuleAvailability = ModuleAvailability(false, reason)
    }
}
