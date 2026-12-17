package com.hfrc.ottnavigator.uhdextreme.player

import com.hfrc.ottnavigator.uhdextreme.compat.CompatibilityPolicy
import com.hfrc.ottnavigator.uhdextreme.compat.DeviceFacts
import com.hfrc.ottnavigator.uhdextreme.compat.DeviceProfile

/** Deterministic player fixtures; no device and no player SDK are involved. */
object PlayerTestProfile {
    fun profile(): DeviceProfile = CompatibilityPolicy.conservativeProfile(
        DeviceFacts(
            sdkInt = 30,
            manufacturer = "test",
            model = "test-device",
            isTelevision = true,
            totalRamMb = 2048,
        ),
    )
}

/** A surface handle for the tests: the same abstraction :app implements over SurfaceView. */
class TestSurface(
    override val id: String = "test-surface",
    override val widthPx: Int = 1920,
    override val heightPx: Int = 1080,
) : VideoSurface
