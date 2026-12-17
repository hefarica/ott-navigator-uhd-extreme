package com.hfrc.ottnavigator.uhdextreme.compat

import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics

/**
 * A corrective device quirk.
 *
 * Every quirk is *corrective*: it can lower a capability, forbid a chain or switch a
 * requirement on. None of them can raise a resolution, frame-rate, HDR or codec ceiling, and
 * every one of them needs two independent things to be true before it may act:
 *
 * 1. the model identifier must match, and
 * 2. the probe must have confirmed the capability in [confirmationRequirement].
 *
 * @property id the stable identifier, taken from the mechanics contract.
 * @property confirmationRequirement the capability fact the probe has to confirm first.
 * @property evidenceDescription why the correction is needed, for `DEVICE_QUIRKS.md`.
 * @property testId the unit test that pins this quirk's effect.
 */
data class Quirk(
    val id: String,
    val confirmationRequirement: String,
    val evidenceDescription: String,
    val testId: String,
)

/**
 * What a quirk changes. Every field is null when the quirk does not touch it, and every
 * non-null field can only make the profile *more* restrictive:
 *
 * - booleans are combined with AND ([surfaceViewRequired] is the exception: a requirement is
 *   combined with OR, because requiring a rendering path never grants a capability);
 * - integer limits keep the smaller value;
 * - [sharpenChains] intersects and [forbiddenMlModels] unions.
 */
data class QuirkCorrections(
    val tunneledPlayback: Boolean? = null,
    val operatingRateAllowed: Boolean? = null,
    val maxDecoderInstances: Int? = null,
    val thermalStepDownSeconds: Int? = null,
    val thermalStepDownRungs: Int? = null,
    val mlUpscaling: Boolean? = null,
    val mlX4Chain: Boolean? = null,
    val sharpenChains: Set<String>? = null,
    val forbiddenMlModels: Set<String>? = null,
    val hdr10: Boolean? = null,
    val hlg: Boolean? = null,
    val dolbyVision: Boolean? = null,
    val av1: Boolean? = null,
    val surfaceViewRequired: Boolean? = null,
    val gmsMediaSession: Boolean? = null,
)

/**
 * A quirk that matched: the quirk itself, its corrections, and the two facts that let it in.
 *
 * @property matchEvidence the model identifier that matched and the confirmation that was seen.
 */
data class AppliedQuirk(
    val quirk: Quirk,
    val corrections: QuirkCorrections,
    val matchEvidence: String,
)

/**
 * The quirk table, gated on probe confirmation.
 *
 * The identifiers and confirmation requirements come from the mechanics contract
 * ([Mechanics.Conformance.quirk_firetv_aftka_id] and friends) so `DEVICE_QUIRKS.md` and the
 * code cannot drift apart.
 */
object QuirkPolicy {

    /** The Fire TV Stick 4K model identifier (`AFTKA`) as the build reports it. */
    const val FIRE_TV_MODEL: String = "aftka"

    /** The Xiaomi Mi TV Stick 4K model identifier (`MiTV-AFMU1`) as the build reports it. */
    const val XIAOMI_MODEL: String = "mitv-afmu1"

    /** Contrast-adaptive sharpening: allowed everywhere, including 2 GB boxes. */
    const val SHARPEN_CAS: String = "CAS"

    /** Robust contrast-adaptive sharpening: allowed everywhere, including 2 GB boxes. */
    const val SHARPEN_RCAS: String = "RCAS"

    /** The neural x4 model the 2 GB quirk forbids outright. */
    const val REAL_ESRGAN_X4: String = "real-esrgan-x4"

    /** Fire TV Stick 4K: no Play services, so no GMS MediaSession, no AV1 and no DV. */
    val FIRE_TV: Quirk = Quirk(
        id = Mechanics.Conformance.quirk_firetv_aftka_id,
        confirmationRequirement = Mechanics.Conformance.quirk_firetv_aftka_confirms,
        evidenceDescription = "Fire TV Stick 4K (AFTKA) runs Fire OS without Google Play services. " +
            "Tunneled playback is off, the player keeps the SurfaceView + direct MediaCodec path, " +
            "HEVC Main10 stays the top accepted decoder, AV1 and Dolby Vision are corrected off, " +
            "HDR10 stays available, and no GMS MediaSession is created.",
        testId = "QuirkPolicyTest#the Fire TV quirk needs the no-GMS confirmation and lowers AV1 and DV",
    )

    /** Xiaomi Mi TV Stick 4K: thermal step-down, no operating rate, one decoder instance. */
    val XIAOMI: Quirk = Quirk(
        id = Mechanics.Conformance.quirk_xiaomi_mitv_id,
        confirmationRequirement = Mechanics.Conformance.quirk_xiaomi_mitv_confirms,
        evidenceDescription = "Xiaomi Mi TV Stick 4K (MiTV-AFMU1) reports platform thermal status and " +
            "throttles under sustained load. Tunneled playback is off, KEY_OPERATING_RATE is never " +
            "set, the concurrent decoder limit is one, and a SEVERE status held for " +
            Mechanics.Thermal.severe_stepdown_seconds + " s steps the ladder down one rung.",
        testId = "QuirkPolicyTest#the Xiaomi quirk needs thermal status and applies the step-down",
    )

    /** Any 2 GB box: no ML x4 chain, CAS + RCAS only, real-esrgan-x4 forbidden. */
    val ANY_2GB: Quirk = Quirk(
        id = Mechanics.Conformance.quirk_any_2gb_id,
        confirmationRequirement = Mechanics.Conformance.quirk_any_2gb_confirms,
        evidenceDescription = "On a 2 GB box the neural x4 chain does not fit the RAM budget: the x4 " +
            "chain is off, the sharpen chain is limited to CAS + RCAS, and real-esrgan-x4 is " +
            "forbidden. For this quirk the model identifier and the confirmation are the same " +
            "measured fact, the RAM total.",
        testId = "QuirkPolicyTest#the 2 GB quirk forbids the x4 chain and real-esrgan-x4",
    )

    private val FIRE_TV_CORRECTIONS: QuirkCorrections = QuirkCorrections(
        tunneledPlayback = false,
        av1 = false,
        dolbyVision = false,
        surfaceViewRequired = true,
        gmsMediaSession = false,
    )

    private val XIAOMI_CORRECTIONS: QuirkCorrections = QuirkCorrections(
        tunneledPlayback = false,
        operatingRateAllowed = false,
        maxDecoderInstances = Mechanics.Decoder.max_instances_quirk_box,
        thermalStepDownSeconds = Mechanics.Thermal.severe_stepdown_seconds,
        thermalStepDownRungs = Mechanics.Thermal.severe_stepdown_rungs,
    )

    private val ANY_2GB_CORRECTIONS: QuirkCorrections = QuirkCorrections(
        mlX4Chain = false,
        sharpenChains = setOf(SHARPEN_CAS, SHARPEN_RCAS),
        forbiddenMlModels = setOf(REAL_ESRGAN_X4),
    )

    /**
     * Every quirk that may act on [facts], in table order. The list is empty when the probe did
     * not confirm what a quirk needs, which is the normal case on an unprobed device.
     */
    fun applicable(facts: DeviceFacts): List<AppliedQuirk> {
        val applied = mutableListOf<AppliedQuirk>()
        if (Mechanics.Probe.quirks_require_probe_confirmation) {
            matchedFireTv(facts)?.let { applied += it }
            matchedXiaomi(facts)?.let { applied += it }
            matchedTwoGigabyte(facts)?.let { applied += it }
        }
        return applied
    }

    /** Fire TV: model match AND confirmed absence of Play services. */
    private fun matchedFireTv(facts: DeviceFacts): AppliedQuirk? {
        if (!modelMatches(facts, FIRE_TV_MODEL)) return null
        if (facts.gmsPresent != false) return null
        return AppliedQuirk(
            quirk = FIRE_TV,
            corrections = FIRE_TV_CORRECTIONS,
            matchEvidence = "model " + facts.model + " matched " + FIRE_TV_MODEL +
                "; probe confirmed gms_present=false",
        )
    }

    /** Xiaomi: model match AND a platform thermal-status reading. */
    private fun matchedXiaomi(facts: DeviceFacts): AppliedQuirk? {
        if (!modelMatches(facts, XIAOMI_MODEL)) return null
        if (!facts.thermal.statusSupported) return null
        return AppliedQuirk(
            quirk = XIAOMI,
            corrections = XIAOMI_CORRECTIONS,
            matchEvidence = "model " + facts.model + " matched " + XIAOMI_MODEL +
                "; probe confirmed thermal_status_supported=true",
        )
    }

    /** Any 2 GB box: the RAM total is both the model identifier and the confirmation. */
    private fun matchedTwoGigabyte(facts: DeviceFacts): AppliedQuirk? {
        val limit = Mechanics.Budget.ram_class_2gb_max_mb
        if (facts.totalRamMb > limit) return null
        return AppliedQuirk(
            quirk = ANY_2GB,
            corrections = ANY_2GB_CORRECTIONS,
            matchEvidence = "RAM total " + facts.totalRamMb + " MB <= " + limit +
                " MB confirmed by the probe",
        )
    }

    /**
     * Model identifiers are compared after normalising both sides: trim, lowercase, and strip
     * every non-alphanumeric character. Vendors spell the same device `MiTV-AFMU1`,
     * `MiTV_AFMU1` or `MiTV AFMU1`, and the quirk must not depend on which separator the build
     * happened to use.
     *
     * Normalisation decides only *which* corrective quirk may be considered. The probe
     * confirmation in [matchedFireTv] and [matchedXiaomi] still has to hold, and a quirk can
     * only lower a capability, so this never becomes a model-name ceiling.
     */
    private fun modelMatches(facts: DeviceFacts, identifier: String): Boolean {
        val wanted = normaliseModel(identifier)
        if (wanted.isEmpty()) return false
        return normaliseModel(facts.model) == wanted || normaliseModel(facts.device) == wanted
    }

    /** Lowercase alphanumerics only: case, hyphens, underscores and spaces collapse away. */
    private fun normaliseModel(value: String): String =
        value.filter { it.isLetterOrDigit() }.lowercase()
}
