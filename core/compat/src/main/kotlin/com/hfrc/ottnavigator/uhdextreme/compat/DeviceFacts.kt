package com.hfrc.ottnavigator.uhdextreme.compat

import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics

/**
 * MIME types the probe asks `MediaCodecList` about.
 *
 * They are strings, so no policy number hides here: every limit these rows are compared
 * against lives in the mechanics contract ([Mechanics]).
 */
object VideoMime {
    const val H264: String = "video/avc"
    const val HEVC: String = "video/hevc"
    const val AV1: String = "video/av01"
    const val DOLBY_VISION: String = "video/dolby-vision"
}

/**
 * One decoder capability row, exactly what the probe read for one MIME type.
 *
 * @property mime the MIME type the row describes, e.g. [VideoMime.HEVC].
 * @property maxWidth widest frame the decoder advertises, in pixels.
 * @property maxHeight tallest frame the decoder advertises, in pixels.
 * @property maxFps highest frame rate the decoder advertises.
 * @property hdr10 whether this row advertises an HDR10 profile.
 * @property hlg whether this row advertises an HLG profile.
 * @property dolbyVision whether this row advertises a Dolby Vision profile.
 * @property maxSupportedInstances `MediaFormat.KEY_MAX_SUPPORTED_INSTANCES` when the platform
 *   reported it, otherwise null. Null means "not reported", never "unlimited".
 */
data class VideoCodecFacts(
    val mime: String,
    val maxWidth: Int,
    val maxHeight: Int,
    val maxFps: Int,
    val hdr10: Boolean = false,
    val hlg: Boolean = false,
    val dolbyVision: Boolean = false,
    val maxSupportedInstances: Int? = null,
) {
    /**
     * A row whose measured limits are not positive cannot back any ceiling. Zero is used
     * here as "no frame at all", not as a policy value.
     */
    val isUsable: Boolean
        get() = maxWidth > 0 && maxHeight > 0 && maxFps > 0
}

/**
 * Hardware decoder facts as reported by `MediaCodecList` / `MediaCodecInfo`.
 *
 * The aggregate fields are the probe's own summary; [codecs] holds the per-MIME rows the
 * profile resolves capabilities from. A `null` means "not probed", and a `null` is never an
 * invitation to assume the best.
 *
 * @property hevc whether an HEVC decoder is present, or null when not probed.
 * @property av1 whether an AV1 decoder is present, or null when not probed.
 * @property maxWidth largest supported decoded width in pixels, or null when not probed.
 * @property maxHeight largest supported decoded height in pixels, or null when not probed.
 * @property maxFps largest supported frame rate, or null when not probed.
 * @property tunneled whether the probe proved tunneled playback works. It stays `null`
 *   (and therefore off) until a probe proves it: no tunnel default on these sticks.
 * @property codecs per-MIME capability rows, empty when the probe could not list them.
 */
data class DecodeFacts(
    val hevc: Boolean? = null,
    val av1: Boolean? = null,
    val maxWidth: Int? = null,
    val maxHeight: Int? = null,
    val maxFps: Int? = null,
    val tunneled: Boolean? = null,
    val codecs: List<VideoCodecFacts> = emptyList(),
) {
    /** The usable row for [mime], or null when the probe did not report one. */
    fun codec(mime: String): VideoCodecFacts? =
        codecs.firstOrNull { it.mime.equals(mime, ignoreCase = true) && it.isUsable }

    /** Highest `KEY_MAX_SUPPORTED_INSTANCES` any row reported, or null when none did. */
    val reportedInstances: Int?
        get() = codecs.mapNotNull { it.maxSupportedInstances }.maxOrNull()

    /** Whether any usable row advertises the given HDR flavour. */
    fun anyCodecHdr10(): Boolean = codecs.any { it.isUsable && it.hdr10 }

    fun anyCodecHlg(): Boolean = codecs.any { it.isUsable && it.hlg }

    fun anyCodecDolbyVision(): Boolean = codecs.any { it.isUsable && it.dolbyVision }
}

/**
 * Audio encodings the sink can take.
 *
 * [AudioSinkFacts.announced] is what the audio sink advertised; [AudioSinkFacts.passthroughAllowed]
 * is only honoured when the sink also announced at least one encoding, because "passthrough is
 * on" without an advert is exactly the assumption this layer must not make.
 */
enum class AudioEncoding {
    AC3,
    E_AC3,
    ATMOS,
    PCM_MULTICHANNEL,
}

/**
 * What the audio sink (HDMI receiver, soundbar, TV speakers) advertised.
 *
 * @property announced encodings the sink announced it can take.
 * @property passthroughAllowed whether bitstream passthrough was advertised as allowed.
 */
data class AudioSinkFacts(
    val announced: Set<AudioEncoding> = emptySet(),
    val passthroughAllowed: Boolean = false,
) {
    /** Passthrough encodings that may actually be used: none unless the sink announced them. */
    val usablePassthrough: Set<AudioEncoding>
        get() = if (passthroughAllowed) announced else emptySet()
}

/**
 * Android's `PowerManager.THERMAL_STATUS_*` values, mirrored here so :core:compat stays a
 * plain Kotlin/JVM module with no Android classes on its compile classpath.
 */
enum class ThermalStatus {
    NONE,
    LIGHT,
    MODERATE,
    SEVERE,
    CRITICAL,
    EMERGENCY,
    SHUTDOWN,
}

/**
 * Where a thermal reading came from.
 *
 * [PLATFORM_STATUS] is `PowerManager.getCurrentThermalStatus`, available from API 29.
 * [API28_PROXY] is the pre-29 path through the battery temperature sample, which is why the
 * mechanics contract carries an explicit proxy window ([Mechanics.Thermal.proxy_api_min] ..
 * [Mechanics.Thermal.proxy_api_max]).
 */
enum class ThermalSource {
    NONE,
    PLATFORM_STATUS,
    API28_PROXY,
}

/**
 * Thermal readings.
 *
 * @property status `PowerManager.getCurrentThermalStatus()` (API 29+) mapped to
 *   [ThermalStatus]; null on API 21 .. 28 and whenever the read failed.
 * @property headroomCelsius estimated headroom before throttling, or null when unavailable.
 * @property source which path produced the reading.
 * @property proxyCelsiusTenths the API 28 battery-temperature proxy, in tenths of a degree,
 *   or null when it was not sampled.
 */
data class ThermalFacts(
    val status: ThermalStatus? = null,
    val headroomCelsius: Int? = null,
    val source: ThermalSource = ThermalSource.NONE,
    val proxyCelsiusTenths: Int? = null,
) {
    /** Whether the platform thermal-status API answered. The Xiaomi quirk needs exactly this. */
    val statusSupported: Boolean
        get() = source == ThermalSource.PLATFORM_STATUS
}

/** One probe step that failed. A non-empty list on [DeviceFacts.probeFailures] means "no profile". */
data class ProbeFailure(
    val step: String,
    val detail: String,
)

/**
 * Whether the facts can be trusted.
 *
 * @property coherent true when every measured fact agrees with every other measured fact.
 * @property findings the exact contradictions, one line each, so the profile can quote them.
 */
data class Coherence(
    val coherent: Boolean,
    val findings: List<String>,
) {
    companion object {
        val OK: Coherence = Coherence(true, emptyList())
    }
}

/**
 * What the capability probe measured on the running device.
 *
 * LAW: probe first, never a model-name ceiling. Every field below is a measurement, and a
 * `null` means "not probed / not exposed on this device". Nothing in [CompatibilityPolicy] or
 * [BudgetPolicy] derives a resolution, frame-rate, HDR or codec ceiling from [manufacturer] or
 * [model]; only [QuirkPolicy] reads them, and only to lower a capability the probe confirmed.
 *
 * @property sdkInt `Build.VERSION.SDK_INT` reported by the device.
 * @property manufacturer build manufacturer, recorded for the evidence log and quirk matching.
 * @property model build model, recorded for the evidence log and quirk matching - never a cap.
 * @property isTelevision whether the device reports a television UI (Leanback / `uiMode` TV).
 * @property totalRamMb `ActivityManager.MemoryInfo.totalMem` in MiB.
 * @property availableRamMb available memory at probe time in MiB, or null when unread.
 * @property gmsPresent whether a Google Play services package is installed. On Fire OS this is
 *   `false`; the app must not depend on GMS either way.
 * @property decode decoder facts, one entry per measurement the probe could take.
 * @property thermal thermal readings, empty when the platform does not expose them.
 * @property audio what the audio sink advertised.
 * @property memoryClassMb `ActivityManager.getMemoryClass()` in MiB, or null when unread.
 * @property displayWidthPx the display's physical width in pixels, or null when unread.
 * @property displayHeightPx the display's physical height in pixels, or null when unread.
 * @property wideColorGamut whether the display reports a wide colour gamut, or null when unread.
 * @property device `Build.DEVICE`, recorded for the evidence log and quirk matching.
 * @property abi the primary `Build.SUPPORTED_ABI`, recorded for the evidence log.
 * @property probeVersion the contract version the probe was written against.
 * @property probeFailures probe steps that failed; a non-empty list forces the fallback profile.
 */
data class DeviceFacts(
    val sdkInt: Int,
    val manufacturer: String,
    val model: String,
    val isTelevision: Boolean,
    val totalRamMb: Int,
    val availableRamMb: Int? = null,
    val gmsPresent: Boolean? = null,
    val decode: DecodeFacts = DecodeFacts(),
    val thermal: ThermalFacts = ThermalFacts(),
    val audio: AudioSinkFacts = AudioSinkFacts(),
    val memoryClassMb: Int? = null,
    val displayWidthPx: Int? = null,
    val displayHeightPx: Int? = null,
    val wideColorGamut: Boolean? = null,
    val device: String = "unknown",
    val abi: String = "unknown",
    val probeVersion: Int = Mechanics.Probe.probe_version,
    val probeFailures: List<ProbeFailure> = emptyList(),
) {
    /** Whether this SDK level is inside the supported API range from the mechanics contract. */
    val isSupportedApi: Boolean
        get() = sdkInt in Mechanics.Conformance.api_min..Mechanics.Conformance.api_max

    /** Whether any probe step failed. */
    val probeFailed: Boolean
        get() = probeFailures.isNotEmpty()

    /**
     * Whether this SDK level is inside the API 21 .. 28 window where there is no platform
     * thermal status and the battery-temperature proxy has to be used instead.
     */
    val inThermalProxyWindow: Boolean
        get() = sdkInt in Mechanics.Thermal.proxy_api_min..Mechanics.Thermal.proxy_api_max

    /**
     * The coherent-facts rule from [Mechanics.Probe.coherent_facts_rule], evaluated.
     *
     * It reports contradictions, never a guess: a limit the probe did not take stays null and
     * is simply "unknown", which the policy handles by falling back, not by inventing a value.
     */
    fun coherence(): Coherence {
        val findings = mutableListOf<String>()
        if (totalRamMb <= 0) {
            findings += "total RAM was not measured (" + totalRamMb + " MiB)"
        }
        for (codec in decode.codecs) {
            if (!codec.isUsable) {
                findings += "codec " + codec.mime + " reports a non-positive limit (" +
                    codec.maxWidth + "x" + codec.maxHeight + "@" + codec.maxFps + ")"
            }
            val display = displayWidthPx
            if (display != null && codec.maxWidth > display) {
                findings += "codec " + codec.mime + " claims " + codec.maxWidth +
                    " px wide on a " + display + " px display"
            }
            val wide = wideColorGamut
            if (codec.hdr10 || codec.hlg || codec.dolbyVision) {
                if (wide != true) {
                    findings += "codec " + codec.mime + " declares HDR on a display that is " +
                        "not wide colour"
                }
            }
        }
        val aggregateWidth = decode.maxWidth
        val display = displayWidthPx
        if (aggregateWidth != null && display != null && aggregateWidth > display) {
            findings += "decoder claims " + aggregateWidth + " px wide on a " + display + " px display"
        }
        val widestRow = decode.codecs.filter { it.isUsable }.maxOfOrNull { it.maxWidth }
        if (aggregateWidth != null && widestRow != null && widestRow > aggregateWidth) {
            findings += "decoder summary (" + aggregateWidth + " px) is narrower than a codec row (" +
                widestRow + " px)"
        }
        val aggregateFps = decode.maxFps
        if (aggregateFps != null && aggregateFps <= 0) {
            findings += "decoder frame rate was not measured (" + aggregateFps + " fps)"
        }
        return Coherence(findings.isEmpty(), findings)
    }
}
