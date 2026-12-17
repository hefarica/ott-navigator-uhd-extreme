package com.hfrc.ottnavigator.uhdextreme.compat

import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics

/**
 * Resolves [DeviceFacts] into a [DeviceProfile]: ceilings from the probe, RAM/thermal/bitrate
 * budget from [BudgetPolicy], corrective quirks from [QuirkPolicy], and an explicit
 * [Degradation] for everything that had to be lowered.
 *
 * LAW: probe first, never a model-name ceiling. Resolution, frame-rate, HDR, codec and 6K
 * capability are computed from measured facts and the mechanics contract only. The model name
 * enters through [QuirkPolicy], which is gated on a probe confirmation and can only lower.
 *
 * Nothing here throws. A probe failure, an unsupported API level, a stale probe version or
 * contradictory facts all resolve to the conservative profile described by
 * [Mechanics.Probe] (1080p30 SDR, tunnel off, ML off) with the reasons attached.
 */
object CompatibilityPolicy {

    /**
     * The profile for [facts].
     *
     * Order of refusal, each with its own explicit reason:
     * 1. API level outside [Mechanics.Conformance.api_min] .. [Mechanics.Conformance.api_max];
     * 2. a probe step failed;
     * 3. the probe wrote a different [Mechanics.Probe.probe_version];
     * 4. the facts contradict each other ([DeviceFacts.coherence]).
     */
    fun profile(facts: DeviceFacts): DeviceProfile {
        if (!facts.isSupportedApi) {
            return fallback(
                facts,
                listOf(
                    Degradation(
                        DegradationCode.UNSUPPORTED_API,
                        "SDK " + facts.sdkInt + " is outside the supported range " +
                            Mechanics.Conformance.api_min + ".." + Mechanics.Conformance.api_max,
                    ),
                ),
            )
        }
        if (facts.probeFailed) {
            return fallback(
                facts,
                facts.probeFailures.map {
                    Degradation(DegradationCode.PROBE_FAILED, it.step + ": " + it.detail)
                },
            )
        }
        val expectedVersion = Mechanics.Probe.probe_version
        if (facts.probeVersion != expectedVersion) {
            return fallback(
                facts,
                listOf(
                    Degradation(
                        DegradationCode.PROBE_FAILED,
                        "probe wrote contract version " + facts.probeVersion +
                            " but this build speaks " + expectedVersion,
                    ),
                ),
            )
        }
        val coherence = facts.coherence()
        if (Mechanics.Probe.coherent_facts_required && !coherence.coherent) {
            return fallback(
                facts,
                coherence.findings.map { Degradation(DegradationCode.FACTS_INCOHERENT, it) },
            )
        }
        return resolve(facts)
    }

    /** The conservative profile, whatever the facts say. This is what a failed probe gets. */
    fun conservativeProfile(facts: DeviceFacts): DeviceProfile = fallback(facts, emptyList())

    // ---------------------------------------------------------------- coherent resolution

    private fun resolve(facts: DeviceFacts): DeviceProfile {
        val budget = BudgetPolicy.budget(facts)
        val declaredWidth = facts.decode.maxWidth ?: Mechanics.Probe.fallback_max_width_px
        val declaredHeight = facts.decode.maxHeight ?: Mechanics.Probe.fallback_max_height_px

        val wideColour = facts.wideColorGamut == true
        val hdr10 = wideColour && facts.decode.anyCodecHdr10()
        val hlg = wideColour && facts.decode.anyCodecHlg()
        val dolbyVision = wideColour && facts.decode.anyCodecDolbyVision()
        val hevcMain10 = facts.decode.hevc == true || facts.decode.codec(VideoMime.HEVC) != null
        val av1 = facts.decode.av1 == true || facts.decode.codec(VideoMime.AV1) != null

        val can4k = BudgetPolicy.claims4k(declaredWidth, declaredHeight)
        val native4k = can4k &&
            (budget.ramClass != RamClass.TWO_GB || BudgetPolicy.thermalSustains4k(facts))

        val baseCapabilities = ResolvedCapabilities(
            hdr10 = hdr10,
            hlg = hlg,
            dolbyVision = dolbyVision,
            hevcMain10 = hevcMain10,
            av1 = av1,
            dynamicRange = rangeLabel(hdr10, hlg, dolbyVision),
            native4k = native4k,
            upscaleTo4k = !native4k,
            operatingRateAllowed = true,
            maxDecoderInstances = facts.decode.reportedInstances
                ?: Mechanics.Decoder.max_instances_quirk_box,
            surfaceViewRequired = false,
            gmsMediaSession = true,
            audioPassthrough = facts.audio.usablePassthrough,
        )
        val baseMl = MlCapabilities(
            upscaling = true,
            x4Chain = true,
            sharpenChains = setOf(QuirkPolicy.SHARPEN_CAS, QuirkPolicy.SHARPEN_RCAS),
            forbiddenModels = emptySet(),
        )
        val baseThermal = ThermalPolicy(
            ceiling = ThermalStatus.SEVERE,
            stepDownSeconds = null,
            stepDownRungs = null,
            usesApi28Proxy = facts.inThermalProxyWindow,
        )

        val quirks = QuirkPolicy.applicable(facts)
        var capabilities = baseCapabilities
        var correctedBudget = budget
        var ml = baseMl
        var thermal = baseThermal
        for (applied in quirks) {
            val corrections = applied.corrections
            capabilities = capabilities.copy(
                hdr10 = and(capabilities.hdr10, corrections.hdr10),
                hlg = and(capabilities.hlg, corrections.hlg),
                dolbyVision = and(capabilities.dolbyVision, corrections.dolbyVision),
                av1 = and(capabilities.av1, corrections.av1),
                operatingRateAllowed = and(
                    capabilities.operatingRateAllowed,
                    corrections.operatingRateAllowed,
                ),
                maxDecoderInstances = lower(
                    capabilities.maxDecoderInstances,
                    corrections.maxDecoderInstances,
                ),
                surfaceViewRequired = capabilities.surfaceViewRequired ||
                    corrections.surfaceViewRequired == true,
                gmsMediaSession = and(capabilities.gmsMediaSession, corrections.gmsMediaSession),
            )
            correctedBudget = correctedBudget.copy(
                allowTunneled = and(correctedBudget.allowTunneled, corrections.tunneledPlayback),
            )
            ml = ml.copy(
                upscaling = and(ml.upscaling, corrections.mlUpscaling),
                x4Chain = and(ml.x4Chain, corrections.mlX4Chain),
                sharpenChains = corrections.sharpenChains
                    ?.let { ml.sharpenChains.intersect(it) }
                    ?: ml.sharpenChains,
                forbiddenModels = corrections.forbiddenMlModels
                    ?.let { ml.forbiddenModels + it }
                    ?: ml.forbiddenModels,
            )
            thermal = thermal.copy(
                stepDownSeconds = corrections.thermalStepDownSeconds ?: thermal.stepDownSeconds,
                stepDownRungs = corrections.thermalStepDownRungs ?: thermal.stepDownRungs,
            )
        }
        capabilities = capabilities.copy(
            dynamicRange = rangeLabel(
                capabilities.hdr10,
                capabilities.hlg,
                capabilities.dolbyVision,
            ),
        )

        val degradations = mutableListOf<Degradation>()
        if (facts.decode.maxWidth == null) {
            degradations += Degradation(
                DegradationCode.DECODE_LIMITS_UNKNOWN,
                "the probe did not measure decode width; the conservative 1080p ceiling is used",
            )
        }
        if (correctedBudget.ramClass == RamClass.TWO_GB) {
            degradations += Degradation(
                DegradationCode.RAM_CLASS_CEILING,
                "RAM class <= " + Mechanics.Budget.ram_class_2gb_max_mb + " MB: ceiling " +
                    correctedBudget.maxWidth + "x" + correctedBudget.maxHeight + "@" +
                    correctedBudget.maxFps,
            )
        }
        if (!correctedBudget.allowSixK) {
            degradations += Degradation(
                DegradationCode.SIX_K_REFUSED,
                if (BudgetPolicy.claims6k(declaredWidth)) {
                    "the decoder declares 6K but the RAM class refuses it"
                } else {
                    "the decoder does not declare the 6K width"
                },
            )
        }
        if (!capabilities.hdr10) {
            degradations += Degradation(
                DegradationCode.HDR_NOT_PROVEN,
                if (wideColour) "no codec row proves an HDR10 profile" else "the display is not wide colour",
            )
        }
        if (!capabilities.hlg) {
            degradations += Degradation(DegradationCode.HLG_NOT_PROVEN, "no codec row proves HLG")
        }
        if (!capabilities.dolbyVision) {
            degradations += Degradation(
                DegradationCode.DOLBY_VISION_NOT_PROVEN,
                "no codec row proves a Dolby Vision profile",
            )
        }
        if (!correctedBudget.allowTunneled) {
            degradations += Degradation(
                DegradationCode.TUNNEL_NOT_PROVEN,
                "tunneled playback stays off until the probe proves it",
            )
        }
        if (capabilities.audioPassthrough.isEmpty()) {
            degradations += Degradation(
                DegradationCode.AUDIO_PASSTHROUGH_NOT_ANNOUNCED,
                "the audio sink announced no usable passthrough encoding",
            )
        }
        if (!ml.upscaling) {
            degradations += Degradation(
                DegradationCode.ML_UPSCALING_DISABLED,
                "ML upscaling is off for this profile",
            )
        }
        if (baseThermal.usesApi28Proxy) {
            degradations += Degradation(
                DegradationCode.THERMAL_PROXY_SAMPLING,
                "API " + facts.sdkInt + " has no platform thermal status; the battery proxy is used",
            )
        }
        for (applied in quirks) {
            degradations += Degradation(
                DegradationCode.QUIRK_APPLIED,
                applied.quirk.id + ": " + applied.quirk.evidenceDescription,
            )
        }

        return DeviceProfile(
            probeVersion = facts.probeVersion,
            coherent = true,
            ramClass = correctedBudget.ramClass,
            budget = correctedBudget,
            capabilities = capabilities,
            ml = ml,
            thermal = thermal,
            quirks = quirks,
            degradations = degradations,
        )
    }

    // ---------------------------------------------------------------- conservative fallback

    /**
     * The conservative profile: 1080p30 SDR, tunnel off, ML off, one decoder instance, no
     * passthrough, with the RAM class still respected (a 2 GB box keeps its 32 MiB cache and
     * never gets 6K even here).
     */
    private fun fallback(facts: DeviceFacts, reasons: List<Degradation>): DeviceProfile {
        val ramClass = BudgetPolicy.ramClassFor(facts.totalRamMb)
        val cacheBytes = BudgetPolicy.cacheBudgetBytesFor(facts.totalRamMb)
        val budget = PlaybackBudget(
            maxWidth = Mechanics.Probe.fallback_max_width_px,
            maxHeight = Mechanics.Probe.fallback_max_height_px,
            maxFps = Mechanics.Probe.fallback_max_fps,
            allowTunneled = Mechanics.Probe.fallback_tunneled_playback,
            thermalCeiling = ThermalStatus.SEVERE,
            ramClass = ramClass,
            cacheBudgetBytes = cacheBytes,
            targetBufferBytes = cacheBytes,
            panicBufferSeconds = Mechanics.Budget.target_buffer_seconds_panic,
            maxPanels = BudgetPolicy.maxPanelsFor(ramClass),
            allowPip = Mechanics.Decoder.pip_enabled,
            allowSixK = false,
        )
        val capabilities = ResolvedCapabilities(
            hdr10 = false,
            hlg = false,
            dolbyVision = false,
            hevcMain10 = false,
            av1 = false,
            dynamicRange = Mechanics.Probe.fallback_dynamic_range,
            native4k = false,
            upscaleTo4k = false,
            operatingRateAllowed = false,
            maxDecoderInstances = Mechanics.Decoder.max_instances_quirk_box,
            surfaceViewRequired = false,
            gmsMediaSession = false,
            audioPassthrough = emptySet(),
        )
        val ml = MlCapabilities(
            upscaling = Mechanics.Probe.fallback_ml_upscaling,
            x4Chain = false,
            sharpenChains = setOf(QuirkPolicy.SHARPEN_CAS, QuirkPolicy.SHARPEN_RCAS),
            forbiddenModels = setOf(QuirkPolicy.REAL_ESRGAN_X4),
        )
        val thermal = ThermalPolicy(
            ceiling = ThermalStatus.SEVERE,
            stepDownSeconds = null,
            stepDownRungs = null,
            usesApi28Proxy = facts.inThermalProxyWindow,
        )
        val degradations = reasons.toMutableList()
        degradations += Degradation(
            DegradationCode.DECODE_LIMITS_UNKNOWN,
            "the conservative profile is " + budget.maxWidth + "x" + budget.maxHeight + "@" +
                budget.maxFps + " " + capabilities.dynamicRange,
        )
        degradations += Degradation(
            DegradationCode.TUNNEL_NOT_PROVEN,
            "tunneled playback is off in the conservative profile",
        )
        degradations += Degradation(
            DegradationCode.HDR_NOT_PROVEN,
            "SDR only in the conservative profile",
        )
        degradations += Degradation(
            DegradationCode.AUDIO_PASSTHROUGH_NOT_ANNOUNCED,
            "passthrough is off in the conservative profile",
        )
        degradations += Degradation(
            DegradationCode.ML_UPSCALING_DISABLED,
            "ML upscaling is off in the conservative profile",
        )
        return DeviceProfile(
            probeVersion = facts.probeVersion,
            // A conservative profile is never "resolved from coherent facts": the caller must
            // show the fallback notice, and the reasons below say exactly why.
            coherent = false,
            ramClass = ramClass,
            budget = budget,
            capabilities = capabilities,
            ml = ml,
            thermal = thermal,
            quirks = emptyList(),
            degradations = degradations,
        )
    }

    // ---------------------------------------------------------------- helpers

    /** The label of the best dynamic range the profile allows. SDR is the contract's fallback. */
    fun rangeLabel(hdr10: Boolean, hlg: Boolean, dolbyVision: Boolean): String = when {
        dolbyVision -> "DOLBY_VISION"
        hdr10 -> "HDR10"
        hlg -> "HLG"
        else -> Mechanics.Probe.fallback_dynamic_range
    }

    /** A correction can lower a flag or leave it alone; it can never raise it. */
    private fun and(current: Boolean, correction: Boolean?): Boolean =
        if (correction == null) current else current && correction

    /** A correction can lower a limit or leave it alone; it can never raise it. */
    private fun lower(current: Int, correction: Int?): Int =
        if (correction == null) current else minOf(current, correction)
}
