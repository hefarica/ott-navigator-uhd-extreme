package com.hfrc.ottnavigator.uhdextreme.compat

/**
 * Fixtures for the compatibility tests.
 *
 * Every fixture is deliberately explicit about what the probe measured and what it did not:
 * a test that wants "unknown" leaves the field out, and the policy must then fall back rather
 * than assume. No fixture encodes a policy number; the tests assert against [Mechanics].
 */
object TestFacts {

    /** A generic coherent 2 GB box: 1080p60 HEVC, HDR10 available, AC3/E-AC3 sink passthrough. */
    fun probed2Gb(): DeviceFacts = DeviceFacts(
        sdkInt = 30,
        manufacturer = "Generic",
        model = "GenericBox2G",
        isTelevision = true,
        totalRamMb = 2048,
        displayWidthPx = 1920,
        displayHeightPx = 1080,
        wideColorGamut = true,
        device = "genericbox2g",
        abi = "arm64-v8a",
        decode = DecodeFacts(
            hevc = true,
            av1 = false,
            maxWidth = 1920,
            maxHeight = 1080,
            maxFps = 60,
            tunneled = null,
            codecs = listOf(
                VideoCodecFacts(
                    mime = VideoMime.HEVC,
                    maxWidth = 1920,
                    maxHeight = 1080,
                    maxFps = 60,
                    hdr10 = true,
                    hlg = false,
                    dolbyVision = false,
                    maxSupportedInstances = 2,
                ),
            ),
        ),
        thermal = ThermalFacts(
            status = ThermalStatus.NONE,
            headroomCelsius = 20,
            source = ThermalSource.PLATFORM_STATUS,
        ),
        audio = AudioSinkFacts(
            announced = setOf(AudioEncoding.AC3, AudioEncoding.E_AC3),
            passthroughAllowed = true,
        ),
    )

    /** A generic coherent 4 GB box: 4K60 HEVC with HDR10 and Dolby Vision, no 6K row. */
    fun probed4Gb(): DeviceFacts = DeviceFacts(
        sdkInt = 33,
        manufacturer = "Generic",
        model = "GenericBox4G",
        isTelevision = true,
        totalRamMb = 4096,
        displayWidthPx = 3840,
        displayHeightPx = 2160,
        wideColorGamut = true,
        device = "genericbox4g",
        abi = "arm64-v8a",
        decode = DecodeFacts(
            hevc = true,
            av1 = true,
            maxWidth = 3840,
            maxHeight = 2160,
            maxFps = 60,
            codecs = listOf(
                VideoCodecFacts(
                    mime = VideoMime.HEVC,
                    maxWidth = 3840,
                    maxHeight = 2160,
                    maxFps = 60,
                    hdr10 = true,
                    dolbyVision = true,
                    maxSupportedInstances = 4,
                ),
                VideoCodecFacts(
                    mime = VideoMime.AV1,
                    maxWidth = 3840,
                    maxHeight = 2160,
                    maxFps = 60,
                    hdr10 = true,
                ),
            ),
        ),
        thermal = ThermalFacts(
            status = ThermalStatus.NONE,
            headroomCelsius = 25,
            source = ThermalSource.PLATFORM_STATUS,
        ),
        audio = AudioSinkFacts(
            announced = setOf(AudioEncoding.AC3, AudioEncoding.E_AC3, AudioEncoding.ATMOS),
            passthroughAllowed = true,
        ),
    )

    /** A coherent 8 GB box that declares a 6K-capable HEVC decoder. */
    fun probed6kCapable(): DeviceFacts = probed4Gb().copy(
        totalRamMb = 8192,
        displayWidthPx = 6016,
        displayHeightPx = 3384,
        decode = probed4Gb().decode.copy(
            maxWidth = 6016,
            maxHeight = 3384,
            codecs = listOf(
                VideoCodecFacts(
                    mime = VideoMime.HEVC,
                    maxWidth = 6016,
                    maxHeight = 3384,
                    maxFps = 60,
                    hdr10 = true,
                ),
            ),
        ),
    )

    /** A coherent 2 GB Fire TV Stick 4K (AFTKA) with no Play services. */
    fun fireTv(): DeviceFacts = DeviceFacts(
        sdkInt = 28,
        manufacturer = "Amazon",
        model = "AFTKA",
        isTelevision = true,
        totalRamMb = 2048,
        gmsPresent = false,
        displayWidthPx = 3840,
        displayHeightPx = 2160,
        wideColorGamut = true,
        device = "aftka",
        abi = "armeabi-v7a",
        decode = DecodeFacts(
            hevc = true,
            av1 = true,
            maxWidth = 3840,
            maxHeight = 2160,
            maxFps = 60,
            tunneled = true,
            codecs = listOf(
                VideoCodecFacts(
                    mime = VideoMime.HEVC,
                    maxWidth = 3840,
                    maxHeight = 2160,
                    maxFps = 60,
                    hdr10 = true,
                    dolbyVision = true,
                    maxSupportedInstances = 4,
                ),
                VideoCodecFacts(
                    mime = VideoMime.AV1,
                    maxWidth = 3840,
                    maxHeight = 2160,
                    maxFps = 60,
                ),
            ),
        ),
        thermal = ThermalFacts(
            proxyCelsiusTenths = 380,
            source = ThermalSource.API28_PROXY,
        ),
        audio = AudioSinkFacts(
            announced = setOf(AudioEncoding.AC3, AudioEncoding.E_AC3),
            passthroughAllowed = true,
        ),
    )

    /** A coherent 2 GB Xiaomi Mi TV Stick 4K (MiTV-AFMU1) that reports platform thermal status. */
    fun xiaomi(): DeviceFacts = DeviceFacts(
        sdkInt = 30,
        manufacturer = "Xiaomi",
        model = "MiTV-AFMU1",
        isTelevision = true,
        totalRamMb = 2048,
        gmsPresent = true,
        displayWidthPx = 1920,
        displayHeightPx = 1080,
        wideColorGamut = true,
        device = "mitv-afmu1",
        abi = "arm64-v8a",
        decode = DecodeFacts(
            hevc = true,
            av1 = false,
            maxWidth = 1920,
            maxHeight = 1080,
            maxFps = 60,
            tunneled = true,
            codecs = listOf(
                VideoCodecFacts(
                    mime = VideoMime.HEVC,
                    maxWidth = 1920,
                    maxHeight = 1080,
                    maxFps = 60,
                    hdr10 = true,
                    maxSupportedInstances = 3,
                ),
            ),
        ),
        thermal = ThermalFacts(
            status = ThermalStatus.LIGHT,
            headroomCelsius = 12,
            source = ThermalSource.PLATFORM_STATUS,
        ),
        audio = AudioSinkFacts(
            announced = setOf(AudioEncoding.AC3),
            passthroughAllowed = true,
        ),
    )

    /** Nothing was probed: the conservative fallback has to take over. */
    fun unprobed(): DeviceFacts = DeviceFacts(
        sdkInt = 30,
        manufacturer = "Generic",
        model = "GenericBox",
        isTelevision = true,
        totalRamMb = 2048,
    )
}
