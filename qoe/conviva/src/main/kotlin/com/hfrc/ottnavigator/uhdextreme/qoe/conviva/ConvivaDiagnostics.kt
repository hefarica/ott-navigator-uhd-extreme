package com.hfrc.ottnavigator.uhdextreme.qoe.conviva

/**
 * Why the Conviva sink is enabled or disabled. Diagnostics only: the customer key is never part
 * of this object (only where it came from).
 *
 * @property enabled whether the real Conviva sensor pipeline is active.
 * @property reason human-readable reason; when disabled it names every missing prerequisite.
 * @property keySource `runtime-encrypted-store`, `build-config` or `missing`.
 * @property customerKeyConfigured whether a non-blank key was resolved (the value is not kept).
 * @property sensorClassesPresent whether `com.conviva.sensor.ConvivaSensor` was loadable.
 */
data class ConvivaDiagnostics(
    val enabled: Boolean,
    val reason: String,
    val keySource: String,
    val customerKeyConfigured: Boolean,
    val sensorClassesPresent: Boolean,
) {
    companion object {
        const val KEY_SOURCE_RUNTIME_STORE: String = "runtime-encrypted-store"
        const val KEY_SOURCE_BUILD_CONFIG: String = "build-config"
        const val KEY_SOURCE_MISSING: String = "missing"
    }
}
