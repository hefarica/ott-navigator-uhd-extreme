package com.hfrc.ottnavigator.uhdextreme.playback

import com.hfrc.ottnavigator.uhdextreme.compat.DeviceProfile
import com.hfrc.ottnavigator.uhdextreme.module.shaders.GlesEffectFactory
import com.hfrc.ottnavigator.uhdextreme.module.shaders.GlesEffectPlan
import com.hfrc.ottnavigator.uhdextreme.module.shaders.GlesSupport
import com.hfrc.ottnavigator.uhdextreme.module.shaders.ShaderChain
import com.hfrc.ottnavigator.uhdextreme.module.shaders.ShaderChainSelection
import com.hfrc.ottnavigator.uhdextreme.module.shaders.ShaderChainSelector
import com.hfrc.ottnavigator.uhdextreme.module.shaders.ShaderChains
import com.hfrc.ottnavigator.uhdextreme.module.shaders.ShaderPassKind
import com.hfrc.ottnavigator.uhdextreme.module.shaders.VideoEffectsSink
import com.hfrc.ottnavigator.uhdextreme.player.ShaderChain as PlayerShaderChain
import kotlin.math.roundToInt

/**
 * Applies the GPU shader chain to the *real* Media3 player.
 *
 * Flow on every (re)apply:
 * 1. pick a chain: an explicit `PlayerEngine.setShaderChain` chain when present, otherwise
 *    [ShaderChainSelector] from the resolved [DeviceProfile] (2 GB -> 1080p CAS/RCAS; 6K never);
 * 2. ask [supportProvider] for the GLES verdict ([GlesSupport]); unsupported -> hold native;
 * 3. wait for the decoded video size (`onVideoSizeChanged`), because the SR passes need the
 *    real input dimensions; without it -> hold native;
 * 4. build the ordered Media3 effect list with [GlesEffectFactory.plan] and push it through
 *    [VideoEffectsSink] (the production sink is `ExoPlayer::setVideoEffects`).
 *
 * Every refusal is a **hold_native**: the player keeps playing without effects and [status]
 * explains why. The controller never throws into the player: a failing support check, plan or
 * sink is turned into a hold with a reason. All calls are expected on the player's thread
 * (`PlaybackController` applies them from `mainHandler`/`Player.Listener`).
 *
 * @property sink where the effect list goes; production wires `ExoPlayer::setVideoEffects`.
 * @property supportProvider the GLES/API guard; production wires `GlesSupportCheck.from(context)`.
 * @property planProvider the effect-list builder; default is [GlesEffectFactory.plan].
 * @property log the diagnostics sink (production logs the `UHDGLES` line).
 */
class PlaybackShaderController(
    private val sink: VideoEffectsSink,
    private val supportProvider: () -> GlesSupport,
    private val planProvider: (ShaderChain, Int, Int, GlesSupport) -> GlesEffectPlan =
        { chain, width, height, support -> GlesEffectFactory.plan(chain, width, height, support) },
    private val log: (String) -> Unit = {},
) {

    private var profile: DeviceProfile? = null
    private var explicitChain: ShaderChain? = null
    private var videoWidth: Int = 0
    private var videoHeight: Int = 0
    private var applied: Boolean = false
    private var current: ShaderEffectStatus = ShaderEffectStatus(ShaderMode.CLEARED)

    init {
        // No profile yet: publish the truthful hold_native state immediately.
        apply()
    }

    /** The current state (logged as UHDGLES when it changes). */
    fun status(): ShaderEffectStatus = current

    /** New resolved profile: reselect the chain and apply (or hold) immediately. */
    fun setProfile(profile: DeviceProfile) {
        this.profile = profile
        apply()
    }

    /** Explicit chain from the `:core:player` contract; null clears it and falls back to the profile. */
    fun setChain(chain: PlayerShaderChain?) {
        if (chain == null) {
            explicitChain = null
            apply()
            return
        }
        val resolved = ShaderChains.fromPlayerChain(chain)
        if (resolved == null) {
            hold("explicit chain '" + chain.id + "' is not a known tier; hold_native")
            return
        }
        explicitChain = resolved
        apply()
    }

    /** Explicit chain already resolved by this module (tests/diagnostics). */
    fun setExplicitChain(chain: ShaderChain?) {
        explicitChain = chain
        apply()
    }

    /** The decoded video size became known (or changed): re-plan the SR target and apply. */
    fun onVideoSizeChanged(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        if (width == videoWidth && height == videoHeight) return
        videoWidth = width
        videoHeight = height
        apply()
    }

    /** Force a re-evaluation (e.g. after a settings change). */
    fun refresh() {
        apply()
    }

    /** Remove all effects and report CLEARED. */
    fun clear() {
        applyEffects(emptyList())
        applied = false
        update(ShaderEffectStatus(ShaderMode.CLEARED, reason = "effects cleared"))
    }

    /**
     * The tunnel owns the video plane, so the GL chain must not run. Keep the visible HOLD status
     * with the exclusivity reason instead of silently dropping the effects.
     */
    fun disableForTunnel(reason: String) {
        applyEffects(emptyList())
        applied = false
        update(ShaderEffectStatus(ShaderMode.HOLD_NATIVE, reason = reason))
    }

    private fun apply() {
        val resolvedProfile = profile
        if (resolvedProfile == null) {
            hold("no device profile yet")
            return
        }
        val explicit = explicitChain
        val selection: ShaderChainSelection = when {
            explicit != null -> ShaderChainSelection(
                chain = explicit,
                tier = explicit.profile,
                enabled = true,
                reason = "explicit chain " + explicit.profile.wire,
            )
            else -> ShaderChainSelector.select(resolvedProfile)
        }
        val chain = selection.chain
        if (!selection.enabled || chain == null) {
            hold(selection.reason)
            return
        }
        val support = try {
            supportProvider()
        } catch (t: RuntimeException) {
            hold("GLES support check failed: " + t.javaClass.simpleName)
            return
        }
        if (!support.supported) {
            hold("GLES refused: " + (support.reason ?: "unsupported"))
            return
        }
        if (videoWidth <= 0 || videoHeight <= 0) {
            hold("decoded video size not known yet; hold_native until onVideoSizeChanged")
            return
        }
        // Budget guard: an SR pass may only upscale if its target stays inside the resolved
        // profile ceiling. A 1080p source with an x2 pass would target 2160 px on a 1080-cap
        // profile, so that pass is dropped and the remaining passes still run.
        val ceiling = resolvedProfile.budget.maxHeight
        var droppedSr = false
        val keptPasses = chain.passes.filter { pass ->
            if (pass.kind != ShaderPassKind.SR_UPSCALE || ceiling <= 0) {
                true
            } else {
                val targetHeight = (videoHeight * (pass.scale ?: 1.0)).roundToInt()
                if (targetHeight > ceiling) {
                    droppedSr = true
                    false
                } else {
                    true
                }
            }
        }
        if (keptPasses.isEmpty()) {
            hold("no chain pass fits the budget ceiling " + ceiling + " px; hold_native")
            return
        }
        val effectiveChain = if (keptPasses.size == chain.passes.size) {
            chain
        } else {
            ShaderChain(profile = chain.profile, passes = keptPasses)
        }
        val plan = try {
            planProvider(effectiveChain, videoWidth, videoHeight, support)
        } catch (t: RuntimeException) {
            hold("GlesEffectFactory.plan failed: " + t.javaClass.simpleName)
            return
        }
        if (!plan.supported) {
            hold("effect plan refused: " + (plan.reason ?: "unsupported"))
            return
        }
        if (!applyEffects(plan.effects)) {
            hold("the player refused setVideoEffects; hold_native")
            return
        }
        applied = true
        val appliedReason = selection.reason + if (droppedSr) {
            " (SR dropped: its target exceeds the budget ceiling " + ceiling + " px)"
        } else {
            ""
        }
        update(
            ShaderEffectStatus(
                mode = ShaderMode.ACTIVE,
                chainId = chain.profile.wire,
                effects = plan.effects.size,
                passthroughPasses = plan.passthroughPasses.map { it.id },
                reason = appliedReason,
            ),
        )
    }

    /** Hold native: remove any installed effects and publish the reason. */
    private fun hold(reason: String) {
        if (applied) {
            applyEffects(emptyList())
            applied = false
        }
        update(ShaderEffectStatus(ShaderMode.HOLD_NATIVE, reason = reason))
    }

    private fun applyEffects(effects: List<androidx.media3.common.Effect>): Boolean =
        try {
            sink.apply(effects)
            true
        } catch (t: RuntimeException) {
            log("sink failure=" + t.javaClass.simpleName + " message=" + (t.message ?: "-"))
            false
        }

    private fun update(next: ShaderEffectStatus) {
        if (next == current) return
        current = next
        log(
            "status=" + next.mode.name +
                " chain=" + (next.chainId ?: "-") +
                " effects=" + next.effects +
                " passthrough=" + next.passthroughPasses.joinToString(",") +
                " reason=" + (next.reason ?: "-"),
        )
    }
}
