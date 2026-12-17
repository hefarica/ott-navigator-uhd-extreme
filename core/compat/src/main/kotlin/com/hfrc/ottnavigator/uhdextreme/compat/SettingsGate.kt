package com.hfrc.ottnavigator.uhdextreme.compat

import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics

/**
 * One capability-dependent setting, resolved.
 *
 * @property id the stable setting id.
 * @property enabled whether the profile allows it.
 * @property reason why it is disabled, or null when it is enabled.
 */
data class SettingState(
    val id: String,
    val enabled: Boolean,
    val reason: String?,
)

/**
 * The outcome of gating a requested set of settings.
 *
 * @property enabled the requested ids that are allowed.
 * @property disabled the requested ids that were refused, each with its reason.
 * @property ungated requested ids this gate does not know; they are reported, not silently kept.
 */
data class SettingsGateResult(
    val enabled: Set<String>,
    val disabled: List<SettingState>,
    val ungated: Set<String>,
)

/**
 * Maps a [DeviceProfile] to supported / disabled settings.
 *
 * LAW: an unsupported option is never left enabled. [states] returns one entry for every
 * capability-dependent setting this module knows, and [resolve] can only ever return an enabled
 * set drawn from the supported states, so a caller that starts from [resolve] cannot enable
 * something the profile refused.
 */
object SettingsGate {

    const val TUNNELED_PLAYBACK: String = "tunneled_playback"
    const val ML_UPSCALING: String = "ml_upscaling"
    const val ML_CHAIN_X4: String = "ml_chain_x4"
    const val ML_MODEL_REAL_ESRGAN_X4: String = "ml_model_real_esrgan_x4"
    const val SHARPEN_CHAIN_CAS: String = "sharpen_chain_cas"
    const val SHARPEN_CHAIN_RCAS: String = "sharpen_chain_rcas"
    const val HDR10_OUTPUT: String = "hdr10_output"
    const val HLG_OUTPUT: String = "hlg_output"
    const val DOLBY_VISION_OUTPUT: String = "dolby_vision_output"
    const val HEVC_MAIN10: String = "hevc_main10"
    const val AV1_DECODE: String = "av1_decode"
    const val AUDIO_PASSTHROUGH_AC3: String = "audio_passthrough_ac3"
    const val AUDIO_PASSTHROUGH_EAC3: String = "audio_passthrough_eac3"
    const val AUDIO_PASSTHROUGH_ATMOS: String = "audio_passthrough_atmos"
    const val MULTIVIEW: String = "multiview"
    const val PICTURE_IN_PICTURE: String = "picture_in_picture"
    const val RESOLUTION_4K: String = "resolution_4k"
    const val UPSCALE_TO_4K: String = "upscale_to_4k"
    const val RESOLUTION_6K: String = "resolution_6k"
    const val OPERATING_RATE: String = "operating_rate"
    const val CAST_MEDIA_SESSION: String = "cast_media_session"

    /** Every id [states] can report, in a stable order. */
    val knownIds: List<String> = listOf(
        TUNNELED_PLAYBACK,
        ML_UPSCALING,
        ML_CHAIN_X4,
        ML_MODEL_REAL_ESRGAN_X4,
        SHARPEN_CHAIN_CAS,
        SHARPEN_CHAIN_RCAS,
        HDR10_OUTPUT,
        HLG_OUTPUT,
        DOLBY_VISION_OUTPUT,
        HEVC_MAIN10,
        AV1_DECODE,
        AUDIO_PASSTHROUGH_AC3,
        AUDIO_PASSTHROUGH_EAC3,
        AUDIO_PASSTHROUGH_ATMOS,
        MULTIVIEW,
        PICTURE_IN_PICTURE,
        RESOLUTION_4K,
        UPSCALE_TO_4K,
        RESOLUTION_6K,
        OPERATING_RATE,
        CAST_MEDIA_SESSION,
    )

    /** Every capability-dependent setting, supported or disabled with its reason. */
    fun states(profile: DeviceProfile): List<SettingState> {
        val budget = profile.budget
        val capabilities = profile.capabilities
        val ml = profile.ml
        val passthrough = capabilities.audioPassthrough
        val states = mutableListOf<SettingState>()

        states += gate(
            TUNNELED_PLAYBACK,
            budget.allowTunneled,
            "tunneled playback was not proven by the probe, or a quirk corrected it off",
        )
        states += gate(ML_UPSCALING, ml.upscaling, "ML upscaling is off for this profile")
        states += gate(ML_CHAIN_X4, ml.x4Chain, "the neural x4 chain does not fit this profile")
        states += gate(
            ML_MODEL_REAL_ESRGAN_X4,
            QuirkPolicy.REAL_ESRGAN_X4 !in ml.forbiddenModels,
            "real-esrgan-x4 is forbidden on this device",
        )
        states += gate(
            SHARPEN_CHAIN_CAS,
            QuirkPolicy.SHARPEN_CAS in ml.sharpenChains,
            "CAS is not in this profile's sharpen chain set",
        )
        states += gate(
            SHARPEN_CHAIN_RCAS,
            QuirkPolicy.SHARPEN_RCAS in ml.sharpenChains,
            "RCAS is not in this profile's sharpen chain set",
        )
        states += gate(HDR10_OUTPUT, capabilities.hdr10, "no codec row proved HDR10 on this display")
        states += gate(HLG_OUTPUT, capabilities.hlg, "no codec row proved HLG on this display")
        states += gate(
            DOLBY_VISION_OUTPUT,
            capabilities.dolbyVision,
            "Dolby Vision was not proven, or a quirk corrected it off",
        )
        states += gate(HEVC_MAIN10, capabilities.hevcMain10, "no HEVC Main10 decoder was confirmed")
        states += gate(
            AV1_DECODE,
            capabilities.av1,
            "no AV1 decoder may be used for playback on this device",
        )
        states += gate(
            AUDIO_PASSTHROUGH_AC3,
            AudioEncoding.AC3 in passthrough,
            "the audio sink did not announce AC3 passthrough",
        )
        states += gate(
            AUDIO_PASSTHROUGH_EAC3,
            AudioEncoding.E_AC3 in passthrough,
            "the audio sink did not announce E-AC3 passthrough",
        )
        states += gate(
            AUDIO_PASSTHROUGH_ATMOS,
            AudioEncoding.ATMOS in passthrough,
            "the audio sink did not announce Atmos passthrough",
        )
        states += gate(
            MULTIVIEW,
            budget.maxPanels >= Mechanics.Decoder.multiview_max_panels_2gb,
            "this device offers fewer panels than the " +
                Mechanics.Decoder.multiview_max_panels_2gb + "-panel base",
        )
        states += gate(
            PICTURE_IN_PICTURE,
            budget.allowPip,
            "picture-in-picture is not allowed on this profile",
        )
        states += gate(
            RESOLUTION_4K,
            capabilities.native4k,
            "native 4K is not sustained by the codec and thermal facts",
        )
        states += gate(
            UPSCALE_TO_4K,
            capabilities.upscaleTo4k,
            "4K output is native on this device, so no SR upscale is offered",
        )
        states += gate(
            RESOLUTION_6K,
            budget.allowSixK,
            "6K needs at least " + Mechanics.Budget.sixk_min_ram_mb + " MB of RAM and a 6K decoder",
        )
        states += gate(
            OPERATING_RATE,
            capabilities.operatingRateAllowed,
            "KEY_OPERATING_RATE must never be set on this device",
        )
        states += gate(
            CAST_MEDIA_SESSION,
            capabilities.gmsMediaSession,
            "no GMS MediaSession is created on this device",
        )
        return states
    }

    /**
     * Gate a requested set of settings.
     *
     * The enabled set is always a subset of the supported states, so a caller cannot end up with
     * an unsupported option switched on.
     */
    fun resolve(profile: DeviceProfile, requested: Set<String>): SettingsGateResult {
        val states = states(profile)
        val byId = states.associateBy { it.id }
        val enabled = requested.filterTo(linkedSetOf()) { byId[it]?.enabled == true }
        val disabled = requested.mapNotNull { byId[it] }
            .filter { !it.enabled }
            .sortedBy { it.id }
        val ungated = requested.filter { byId[it] == null }.toSet()
        return SettingsGateResult(enabled, disabled, ungated)
    }

    private fun gate(id: String, supported: Boolean, reason: String): SettingState =
        SettingState(id = id, enabled = supported, reason = if (supported) null else reason)
}
