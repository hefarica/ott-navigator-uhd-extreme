package com.hfrc.ottnavigator.uhdextreme

import com.hfrc.ottnavigator.uhdextreme.compat.AudioEncoding
import com.hfrc.ottnavigator.uhdextreme.compat.AudioSinkFacts
import com.hfrc.ottnavigator.uhdextreme.compat.CompatibilityPolicy
import com.hfrc.ottnavigator.uhdextreme.compat.DecodeFacts
import com.hfrc.ottnavigator.uhdextreme.compat.DeviceFacts
import com.hfrc.ottnavigator.uhdextreme.compat.DeviceProfile
import com.hfrc.ottnavigator.uhdextreme.compat.ThermalFacts
import com.hfrc.ottnavigator.uhdextreme.compat.ThermalSource
import com.hfrc.ottnavigator.uhdextreme.compat.ThermalStatus
import com.hfrc.ottnavigator.uhdextreme.compat.VideoCodecFacts

/**
 * The two deterministic device profiles the pure tests resolve through the real
 * `CompatibilityPolicy`. They are measurements only; no Android API is touched.
 */
internal object TestFacts {

    fun twoGigabyteFacts(): DeviceFacts = DeviceFacts(
        sdkInt = 30,
        manufacturer = "Test",
        model = "2G Test Box",
        isTelevision = true,
        totalRamMb = 1997,
        availableRamMb = 900,
        gmsPresent = false,
        decode = DecodeFacts(
            hevc = true,
            av1 = false,
            maxWidth = 1920,
            maxHeight = 1080,
            maxFps = 60,
            codecs = listOf(
                VideoCodecFacts(
                    mime = "video/hevc",
                    maxWidth = 1920,
                    maxHeight = 1080,
                    maxFps = 60,
                    hdr10 = false,
                    hlg = false,
                    dolbyVision = false,
                    maxSupportedInstances = 1,
                ),
            ),
        ),
        thermal = ThermalFacts(status = ThermalStatus.NONE, source = ThermalSource.PLATFORM_STATUS),
        audio = AudioSinkFacts(announced = setOf(AudioEncoding.AC3), passthroughAllowed = true),
        memoryClassMb = 192,
        displayWidthPx = 1920,
        displayHeightPx = 1080,
        wideColorGamut = false,
        device = "test2gb",
        abi = "arm64-v8a",
    )

    fun twoGigabyteProfile(): DeviceProfile = CompatibilityPolicy.profile(twoGigabyteFacts())

    fun xiaomiFacts(): DeviceFacts = DeviceFacts(
        sdkInt = 30,
        manufacturer = "Xiaomi",
        model = "MiTV-AFMU1",
        isTelevision = true,
        totalRamMb = 1997,
        availableRamMb = 900,
        gmsPresent = true,
        decode = DecodeFacts(
            hevc = true,
            av1 = false,
            maxWidth = 3840,
            maxHeight = 2160,
            maxFps = 60,
            codecs = listOf(
                VideoCodecFacts(
                    mime = "video/hevc",
                    maxWidth = 3840,
                    maxHeight = 2160,
                    maxFps = 60,
                    hdr10 = true,
                    hlg = false,
                    dolbyVision = false,
                    maxSupportedInstances = 1,
                ),
            ),
        ),
        thermal = ThermalFacts(
            status = ThermalStatus.NONE,
            source = ThermalSource.PLATFORM_STATUS,
            headroomCelsius = 40,
        ),
        audio = AudioSinkFacts(
            announced = setOf(AudioEncoding.AC3, AudioEncoding.E_AC3),
            passthroughAllowed = true,
        ),
        memoryClassMb = 256,
        displayWidthPx = 3840,
        displayHeightPx = 2160,
        wideColorGamut = true,
        device = "mitv-afmu1",
        abi = "arm64-v8a",
    )

    fun xiaomiProfile(): DeviceProfile = CompatibilityPolicy.profile(xiaomiFacts())
}
