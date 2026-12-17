package com.hfrc.ottnavigator.uhdextreme.module.shaders

import com.hfrc.ottnavigator.uhdextreme.compat.DeviceProfile
import com.hfrc.ottnavigator.uhdextreme.compat.RamClass

/**
 * The chain this module proposes for a resolved device profile, with the reason.
 *
 * @property chain the ordered chain to apply, or null when the device must hold native.
 * @property tier the selected device tier, or null when nothing was selected.
 * @property enabled whether [chain] may be applied.
 * @property reason the sentence logs/diagnostics show (also when enabled).
 */
data class ShaderChainSelection(
    val chain: ShaderChain?,
    val tier: ShaderProfileId?,
    val enabled: Boolean,
    val reason: String,
)

/**
 * Selects the shader chain from the *resolved* profile only.
 *
 * Rules (probe first, never a model-name ceiling):
 * - a non-coherent profile (probe failed or facts contradicted) gets the **conservative
 *   sharpen-only chain**: 1080p ceiling, CAS + RCAS, no SR. The GPU is still probed directly by
 *   `GlesSupportCheck`, and sharpen does not change resolution or claim a capability the probe
 *   failed to prove; SR would, so it is not offered on an unproven profile;
 * - the 2 GB RAM class always gets the 1080p chain (CAS + RCAS). The x4 SR and 6K chains are
 *   never selected on 2 GB, regardless of what a decoder row advertises;
 * - otherwise the tier follows the resolved budget height: >= 2160 -> 2160p, >= 1440 -> 1440p,
 *   else 1080p. [ShaderProfileId.TIER_6K] is never selected (the 6K rung is gated separately by
 *   `:core:compat` and this prototype never runs it).
 */
object ShaderChainSelector {

    /** The chain for [profile]. Pure: no Android API and no player state is read. */
    fun select(profile: DeviceProfile): ShaderChainSelection {
        if (!profile.coherent) {
            val tier = ShaderProfileId.TIER_1080P
            val sharpenOnly = ShaderChain(
                profile = tier,
                passes = ShaderChains.forProfile(tier).passes
                    .filter { it.kind != ShaderPassKind.SR_UPSCALE },
            )
            return ShaderChainSelection(
                chain = sharpenOnly,
                tier = tier,
                enabled = true,
                reason = "profile is not coherent (probe failed or facts contradicted): conservative" +
                    " 1080p ceiling, sharpen-only chain (CAS/RCAS, no SR); hold_native only if the" +
                    " GPU probe fails",
            )
        }
        val twoGigabyte = profile.ramClass == RamClass.TWO_GB
        val tier = when {
            twoGigabyte -> ShaderProfileId.TIER_1080P
            profile.budget.maxHeight >= FOUR_K_HEIGHT_PX -> ShaderProfileId.TIER_2160P
            profile.budget.maxHeight >= QHD_HEIGHT_PX -> ShaderProfileId.TIER_1440P
            else -> ShaderProfileId.TIER_1080P
        }
        val reason = when {
            twoGigabyte ->
                "2 GB class: 1080p chain (CAS + RCAS); x4 SR and the 6K chain are never selected"
            profile.budget.maxHeight >= SIX_K_HEIGHT_PX ->
                "6K is never selected; capped to the 2160p chain (CAS/RCAS/deband/tone-map)"
            else -> "tier from the resolved budget height " + profile.budget.maxHeight + " px"
        }
        return ShaderChainSelection(
            chain = ShaderChains.forProfile(tier),
            tier = tier,
            enabled = true,
            reason = reason,
        )
    }

    private const val QHD_HEIGHT_PX: Int = 1440
    private const val FOUR_K_HEIGHT_PX: Int = 2160
    private const val SIX_K_HEIGHT_PX: Int = 3240
}
