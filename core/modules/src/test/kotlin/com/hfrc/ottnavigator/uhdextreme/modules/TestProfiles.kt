package com.hfrc.ottnavigator.uhdextreme.modules

import com.hfrc.ottnavigator.uhdextreme.compat.CompatibilityPolicy
import com.hfrc.ottnavigator.uhdextreme.compat.DeviceFacts
import com.hfrc.ottnavigator.uhdextreme.compat.DeviceProfile
import com.hfrc.ottnavigator.uhdextreme.compat.ModuleAvailabilityFact

/** Deterministic profile fixtures for the registry tests; no device is involved. */
object TestProfiles {
    fun profile(
        moduleStates: Map<String, ModuleAvailabilityFact> = emptyMap(),
        moduleFlags: Map<String, Boolean> = emptyMap(),
    ): DeviceProfile = CompatibilityPolicy.conservativeProfile(
        DeviceFacts(
            sdkInt = 30,
            manufacturer = "test",
            model = "test-device",
            isTelevision = true,
            totalRamMb = 2048,
        ),
    ).copy(
        moduleStates = moduleStates,
        moduleFlags = moduleFlags,
    )
}
