package com.hfrc.ottnavigator.uhdextreme.compat

import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics

/**
 * One explicit reason why a capability was lowered or refused.
 *
 * The app shows these; nothing is degraded silently. [code] is stable and machine-readable,
 * [detail] is the sentence a person reads.
 */
data class Degradation(
    val code: String,
    val detail: String,
)

/** The stable codes [Degradation.code] can take. */
object DegradationCode {
    const val UNSUPPORTED_API: String = "unsupported_api"
    const val PROBE_FAILED: String = "probe_failed"
    const val FACTS_INCOHERENT: String = "facts_incoherent"
    const val DECODE_LIMITS_UNKNOWN: String = "decode_limits_unknown"
    const val RAM_CLASS_CEILING: String = "ram_class_ceiling"
    const val SIX_K_REFUSED: String = "six_k_refused"
    const val HDR_NOT_PROVEN: String = "hdr_not_proven"
    const val HLG_NOT_PROVEN: String = "hlg_not_proven"
    const val DOLBY_VISION_NOT_PROVEN: String = "dolby_vision_not_proven"
    const val TUNNEL_NOT_PROVEN: String = "tunnel_not_proven"
    const val AUDIO_PASSTHROUGH_NOT_ANNOUNCED: String = "audio_passthrough_not_announced"
    const val ML_UPSCALING_DISABLED: String = "ml_upscaling_disabled"
    const val THERMAL_PROXY_SAMPLING: String = "thermal_proxy_sampling"
    const val QUIRK_APPLIED: String = "quirk_applied"
}

/**
 * ML capabilities, resolved from the probe and corrected by the quirks.
 *
 * @property upscaling whether ML upscaling may run at all.
 * @property x4Chain whether the neural x4 chain may run (never on a 2 GB box).
 * @property sharpenChains the sharpen chains that may be offered.
 * @property forbiddenModels ML model ids that must not be loaded on this device.
 */
data class MlCapabilities(
    val upscaling: Boolean,
    val x4Chain: Boolean,
    val sharpenChains: Set<String>,
    val forbiddenModels: Set<String>,
)

/**
 * The thermal policy for the device.
 *
 * @property ceiling thermal status at or above which playback degrades.
 * @property stepDownSeconds how long a SEVERE status must hold before the ladder steps down,
 *   or null when the device has no sustained-thermal rule.
 * @property stepDownRungs how many rungs one step-down moves.
 * @property usesApi28Proxy whether thermal readings come from the pre-API-29 battery proxy.
 */
data class ThermalPolicy(
    val ceiling: ThermalStatus,
    val stepDownSeconds: Int?,
    val stepDownRungs: Int?,
    val usesApi28Proxy: Boolean,
)

/**
 * Codec / HDR / audio capabilities, resolved from the measured facts and corrected only
 * downwards by the quirks.
 *
 * @property hdr10 whether HDR10 may be offered.
 * @property hlg whether HLG may be offered.
 * @property dolbyVision whether Dolby Vision may be offered.
 * @property hevcMain10 whether an HEVC Main10 decoder was confirmed.
 * @property av1 whether an AV1 decoder may be used for playback.
 * @property dynamicRange the label of the best dynamic range the profile allows.
 * @property native4k whether native 4K decoding is allowed.
 * @property upscaleTo4k whether 4K output is only allowed as an SR upscale.
 * @property operatingRateAllowed whether `KEY_OPERATING_RATE` may be set (never on Xiaomi).
 * @property maxDecoderInstances how many decoder instances may be held at once.
 * @property surfaceViewRequired whether the player must render through a SurfaceView.
 * @property gmsMediaSession whether a GMS-backed MediaSession may be created.
 * @property audioPassthrough the encodings that may be passed through, empty unless announced.
 */
data class ResolvedCapabilities(
    val hdr10: Boolean,
    val hlg: Boolean,
    val dolbyVision: Boolean,
    val hevcMain10: Boolean,
    val av1: Boolean,
    val dynamicRange: String,
    val native4k: Boolean,
    val upscaleTo4k: Boolean,
    val operatingRateAllowed: Boolean,
    val maxDecoderInstances: Int,
    val surfaceViewRequired: Boolean,
    val gmsMediaSession: Boolean,
    val audioPassthrough: Set<AudioEncoding>,
)

/**
 * What the probe measured about one planned module on this device.
 *
 * This is the transport-neutral shape `:core:modules` reads when it builds its own module state:
 * the profile carries the device verdict, the registry adds the flavour and flag rules. It lives
 * in the profile data model so a module can never be started on a device whose probe refused it.
 *
 * @property available whether the device can run the module at all.
 * @property reason the sentence a person reads when [available] is false. It is mandatory in
 *   that case: an unsupported module is never disabled silently.
 */
data class ModuleAvailabilityFact(
    val available: Boolean,
    val reason: String? = null,
) {
    init {
        require(available || !reason.isNullOrBlank()) {
            "an unavailable module needs a human-readable reason"
        }
    }
}

/**
 * The resolved profile for one device: what the app may enable, what it must disable, and why.
 *
 * It is built only from [DeviceFacts] and the mechanics contract. A model name appears in it
 * only through [quirks], and a quirk can only lower a capability.
 *
 * @property probeVersion the contract version the profile was resolved against.
 * @property coherent whether the facts behind it were coherent.
 * @property ramClass the RAM class the budget was built for.
 * @property budget the bitrate-independent playback budget.
 * @property capabilities codec / HDR / audio capabilities.
 * @property ml ML capabilities.
 * @property thermal the thermal policy.
 * @property quirks the quirks that actually matched and were applied.
 * @property degradations every explicit reason a capability was lowered or refused.
 * @property moduleStates what the probe measured about each planned module, keyed by the stable
 *   module id (see `:core:modules` `ModuleId.wire`). An absent key means the probe reported no
 *   device-level refusal; the module's own availability check still applies.
 * @property moduleFlags the persisted module on/off flags, keyed by the same stable module id.
 *   An absent key means the module's own default, which is off for every heavy module. This map
 *   is the serialization contract `:core:modules` `ModuleFlags` reads and writes.
 */
data class DeviceProfile(
    val probeVersion: Int,
    val coherent: Boolean,
    val ramClass: RamClass,
    val budget: PlaybackBudget,
    val capabilities: ResolvedCapabilities,
    val ml: MlCapabilities,
    val thermal: ThermalPolicy,
    val quirks: List<AppliedQuirk>,
    val degradations: List<Degradation>,
    val moduleStates: Map<String, ModuleAvailabilityFact> = emptyMap(),
    val moduleFlags: Map<String, Boolean> = emptyMap(),
) {
    /** Whether anything at all was lowered, i.e. whether the app should show a notice. */
    val degraded: Boolean
        get() = degradations.isNotEmpty()

    /** The degradation codes present, for tests and for the settings screen. */
    val degradationCodes: Set<String>
        get() = degradations.map { it.code }.toSet()

    /** Whether a given quirk id acted on this profile. */
    fun hasQuirk(id: String): Boolean = quirks.any { it.quirk.id == id }

    /** The buffer plan for one session of the profile at [targetBitrateBps]. */
    fun bufferPlan(targetBitrateBps: Long): BufferPlan = BudgetPolicy.bufferPlan(budget, targetBitrateBps)
}

/**
 * The encrypted-persistence contract for [DeviceProfile].
 *
 * The bytes handed to [write] are already encrypted by the platform implementation: on Android
 * that is the `:app` module's Keystore-backed store, which is why this module only declares the
 * seam and never sees plaintext at rest. The probe version travels in clear next to the
 * ciphertext, as associated data, so a stale blob can be rejected without decrypting it.
 */
data class StoredProfileBlob(
    val probeVersion: Int,
    val ciphertext: ByteArray,
)

/** The store the app implements. */
interface EncryptedProfileStore {
    /** The stored blob, or null when nothing is stored. */
    fun read(): StoredProfileBlob?

    /** Replace the stored blob. */
    fun write(blob: StoredProfileBlob)

    /** Remove the stored blob. */
    fun erase()
}

/** The result of loading a stored profile. */
sealed class ProfileLoad {
    /** A blob written against the current probe version. */
    data class Loaded(val blob: StoredProfileBlob) : ProfileLoad()

    /** Nothing was stored. */
    object Absent : ProfileLoad()

    /** A blob written against a different probe version; it has been erased and must be re-probed. */
    data class StaleProbeVersion(val stored: Int, val expected: Int) : ProfileLoad()
}

/**
 * Reads and writes the profile blob, and enforces the probe-version contract: a profile probed
 * against a different [Mechanics.Probe.probe_version] is stale and is dropped instead of used.
 *
 * @property store the app-provided encrypted store.
 * @property expectedProbeVersion the contract version this build speaks.
 */
class ProfileCache(
    private val store: EncryptedProfileStore,
    private val expectedProbeVersion: Int = Mechanics.Probe.probe_version,
) {
    /** Load, dropping and erasing a stale blob. */
    fun load(): ProfileLoad {
        val blob = store.read() ?: return ProfileLoad.Absent
        if (blob.probeVersion == expectedProbeVersion) return ProfileLoad.Loaded(blob)
        store.erase()
        return ProfileLoad.StaleProbeVersion(blob.probeVersion, expectedProbeVersion)
    }

    /** Store the profile's encrypted blob, stamped with the profile's own probe version. */
    fun store(profile: DeviceProfile, ciphertext: ByteArray) {
        store.write(StoredProfileBlob(profile.probeVersion, ciphertext))
    }

    /** Forget the stored profile. */
    fun erase() {
        store.erase()
    }
}
