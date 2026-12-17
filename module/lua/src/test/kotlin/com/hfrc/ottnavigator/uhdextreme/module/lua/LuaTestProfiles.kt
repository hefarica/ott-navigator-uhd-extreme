package com.hfrc.ottnavigator.uhdextreme.module.lua

import com.hfrc.ottnavigator.uhdextreme.compat.CompatibilityPolicy
import com.hfrc.ottnavigator.uhdextreme.compat.DeviceFacts
import com.hfrc.ottnavigator.uhdextreme.modules.Flavor
import com.hfrc.ottnavigator.uhdextreme.modules.ModuleContext

/** Deterministic module contexts for the Lua tests; no device is involved. */
object LuaTestProfiles {
    fun context(flavor: Flavor = Flavor.FULL): ModuleContext = ModuleContext(
        profile = CompatibilityPolicy.conservativeProfile(
            DeviceFacts(
                sdkInt = 30,
                manufacturer = "test",
                model = "test-device",
                isTelevision = true,
                totalRamMb = 2048,
            ),
        ),
        flavor = flavor,
    )
}
