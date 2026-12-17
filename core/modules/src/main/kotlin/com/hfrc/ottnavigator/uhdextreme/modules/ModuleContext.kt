package com.hfrc.ottnavigator.uhdextreme.modules

import com.hfrc.ottnavigator.uhdextreme.compat.DeviceProfile

/** The Gradle flavor this build was compiled for; a module can exist in only one of them. */
enum class Flavor {
    /** Compliance build: no mpv, no Conviva, no native player payloads. */
    BASE,

    /** The full build with every planned module. */
    FULL,
}

/**
 * What a module gets when the registry asks about it or starts it.
 *
 * @property profile the resolved device profile: every module must obey its ceilings.
 * @property flavor the flavor this build was compiled for.
 */
data class ModuleContext(
    val profile: DeviceProfile,
    val flavor: Flavor,
)
