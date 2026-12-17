package com.hfrc.ottnavigator.uhdextreme.playback

import com.hfrc.ottnavigator.uhdextreme.compat.DeviceProfile
import com.hfrc.ottnavigator.uhdextreme.module.shaders.GlesEffectFactory
import com.hfrc.ottnavigator.uhdextreme.module.shaders.NlmEffect
import com.hfrc.ottnavigator.uhdextreme.module.shaders.NlmTuning
import com.hfrc.ottnavigator.uhdextreme.module.shaders.GlesEffectPlan
import com.hfrc.ottnavigator.uhdextreme.module.shaders.GlesSupport
import com.hfrc.ottnavigator.uhdextreme.module.shaders.ShaderChain
import com.hfrc.ottnavigator.uhdextreme.module.shaders.ShaderChainSelection
import com.hfrc.ottnavigator.uhdextreme.module.shaders.ShaderChainSelector
import com.hfrc.ottnavigator.uhdextreme.module.shaders.ShaderChains
import com.hfrc.ottnavigator.uhdextreme.module.shaders.ShaderPassKind
import com.hfrc.ottnavigator.uhdextreme.module.shaders.UhdShaderPlanner
import com.hfrc.ottnavigator.uhdextreme.module.shaders.UhdShaderStageKind
import com.hfrc.ottnavigator.uhdextreme.module.shaders.UhdShaderStageSpec
import com.hfrc.ottnavigator.uhdextreme.module.shaders.VideoEffectsSink
import com.hfrc.ottnavigator.uhdextreme.player.ShaderChain as PlayerShaderChain
import com.hfrc.ottnavigator.uhdextreme.uhd.effects.UhdEffectChainBuilder
import com.hfrc.ottnavigator.uhdextreme.uhd.effects.UhdEffectFacts
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.AspectRatio
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.UhdGeometryResolver
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.UhdSource
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPolicyDecision
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresentationPath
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
private const val HOLD_COOLDOWN_NS = 30_000_000_000L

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
    private var sourceSar: AspectRatio = AspectRatio(1, 1)
    private var uhdRoute: UhdPolicyDecision? = null
    private var uhdHdr: Boolean = false
    private var inputRevision = 0
    private var installedRevision = -1
    val liveBudget = com.hfrc.ottnavigator.uhdextreme.module.shaders.LiveFrameBudget { level, cause ->
        log("live level=" + level.name + " cause=" + cause)
    }
    private var realtime = false
    @Volatile private var stallRequest = false
    @Volatile private var stallReason: String? = null
    private var holdUntilNs = 0L
    // Presented-cadence fail-safe (works without GPU timer queries and without EGL frame timestamps).
    private var lowTicks = 0
    private val lowTicksLimit = 4
    fun beginSource(realtime: Boolean) {
        runCatching { com.hfrc.ottnavigator.uhdextreme.uhd.cadence.CadenceGovernor.reset() }
        this.realtime = realtime
        holdUntilNs = 0L
        stallRequest = false
        lowTicks = 0
        applied = false
        uhdRoute = null
        installedRevision = -1
        videoWidth = 0
        videoHeight = 0
        hold("waiting for input track")
    }
    fun updateInput(width: Int, height: Int, sar: Float) {
        val ratio = sarFor(sar)
        if (width != videoWidth || height != videoHeight || sourceSar != ratio) inputRevision++
        videoWidth = width
        videoHeight = height
        sourceSar = ratio
    }
    private var applied: Boolean = false
    private var current: ShaderEffectStatus = ShaderEffectStatus(ShaderMode.CLEARED)

    init {
        live = this
        // No profile yet: publish the truthful hold_native state immediately.
        apply()
    }

    /** Called from the player's thread on its regular tick (~10 Hz). Removes the chain after a
     * sustained low presented cadence, keeps it native for a cooldown and re-arms it after it. */
    fun pollBudget() {
        val now = System.nanoTime()
        if (stallRequest) {
            stallRequest = false
            stallReason?.let { hold(it) }
            stallReason = null
            holdUntilNs = now + HOLD_COOLDOWN_NS
            lowTicks = 0
        } else if (holdUntilNs != 0L && now >= holdUntilNs) {
            holdUntilNs = 0L
            lowTicks = 0
            apply()
        }
    }

    /** Presented cadence from the final swap hook (OutputClocks.presentedFps, measured over the
     * last ~1 s). The stream rate comes from the pts cadence; 25 fps is used until it is known. */
    fun onPresented(fps: Float) {
        if (!realtime || fps <= 0f || holdUntilNs != 0L || stallRequest) return
        val expected = liveBudget.measuredFps.takeIf { it > 1f && it < 121f } ?: 25f
        if (fps < expected * 0.45f) {
            if (++lowTicks >= lowTicksLimit && current.mode != ShaderMode.HOLD_NATIVE &&
                current.mode != ShaderMode.CLEARED) {
                stallRequest = true
                stallReason = "presented cadence " + String.format(java.util.Locale.ROOT, "%.1f", fps) +
                    " fps < 45% of " + String.format(java.util.Locale.ROOT, "%.0f", expected) +
                    " fps (level=" + liveBudget.level.name + "); native path, hardware scaler"
            }
        } else lowTicks = 0
    }

    /** The current state (logged as UHDGLES when it changes). */
    fun status(): ShaderEffectStatus = current

    /** New resolved profile: reselect the chain and apply (or hold) immediately. */
    fun setProfile(profile: DeviceProfile) {
        // IngestionPlayerEngine.prepare delivers the same settings on every zap.
        // Re-registering a running graph twice can block the Media3 playback looper.
        val sameProfile = this.profile == profile
        this.profile = profile
        if (applied && (sameProfile || (realtime && uhdRoute != null && explicitChain == null))) return
        apply()
    }

    /** Explicit chain from the `:core:player` contract; null clears it and falls back to the profile. */
    fun setChain(chain: PlayerShaderChain?) {
        if (chain == null) {
            if (applied && explicitChain == null) return
            explicitChain = null
            apply()
            return
        }
        val resolved = ShaderChains.fromPlayerChain(chain)
        if (resolved == null) {
            hold("explicit chain '" + chain.id + "' is not a known tier; hold_native")
            return
        }
        if (applied && explicitChain == resolved) return
        explicitChain = resolved
        apply()
    }

    /** Explicit chain already resolved by this module (tests/diagnostics). */
    fun setExplicitChain(chain: ShaderChain?) {
        explicitChain = chain
        apply()
    }

    /** The decoded video size became known (or changed): re-plan the SR target and apply. */
    fun onVideoSizeChanged(width: Int, height: Int, pixelWidthHeightRatio: Float = 1f) {
        if (width <= 0 || height <= 0) return
        val nextSar = sarFor(pixelWidthHeightRatio)
        if (width == videoWidth && height == videoHeight && nextSar == sourceSar) return
        videoWidth = width
        videoHeight = height
        sourceSar = nextSar
        apply()
    }

    /**
     * Apply the route chosen by [com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresentationPolicy].
     * TUNNEL keeps the video plane and forces HOLD_NATIVE; GL_CHAIN/FALLBACK_GL rebuild the effect
     * list from [UhdGeometryResolver] and [UhdEffectChainBuilder] for the real source size.
     */
    fun onUhdRoute(
        decision: UhdPolicyDecision,
        width: Int,
        height: Int,
        hdr: Boolean,
    ) {
        if (width > 0 && height > 0) {
            videoWidth = width
            videoHeight = height
        }
        if (applied && installedRevision == inputRevision && uhdHdr == hdr &&
            decision == uhdRoute && current.chainId?.startsWith("uhd-") == true) return
        uhdHdr = hdr
        if (decision.path == UhdPresentationPath.TUNNEL) {
            uhdRoute = null
            disableForTunnel("TUNNEL: GL chain disabled by route exclusivity")
            return
        }
        uhdRoute = decision
        apply()
        installedRevision = inputRevision
    }

    /** Force a re-evaluation (e.g. after a settings change). */
    fun refresh() {
        apply()
    }

    /** Remove all effects and report CLEARED. */
    fun clear() {
        runCatching { com.hfrc.ottnavigator.uhdextreme.uhd.cadence.CadenceGovernor.reset() }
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

    /**
     * No real surface size is available yet. The policy must not use the decoded source or
     * DisplayMetrics as a substitute, so this is an explicit N_D hold.
     */
    fun onSurfaceUnavailable(reason: String) {
        applyEffects(emptyList())
        applied = false
        update(ShaderEffectStatus(ShaderMode.HOLD_NATIVE, reason = reason))
    }

    /**
     * Build the GL chain from the resolver, not from a fixed tier. The policy already chose
     * GL_CHAIN/FALLBACK_GL; this method only turns that decision into Media3 effects.
     */
    /**
     * Media3 reports the container pixel ratio as a Float. Keep the common anamorphic ratios
     * exact (the 720x480 SAR8:9 fixture must resolve to 2880x2160 active, not 3240x2160);
     * fall back to a 1/1000 rational only when no common ratio matches.
     */
    private fun sarFor(pixelWidthHeightRatio: Float): AspectRatio {
        val value = pixelWidthHeightRatio.toDouble()
        if (!value.isFinite() || value <= 0.0) return AspectRatio(1, 1)
        val common = listOf(
            AspectRatio(1, 1),
            AspectRatio(8, 9),
            AspectRatio(10, 11),
            AspectRatio(12, 11),
            AspectRatio(16, 15),
            AspectRatio(32, 27),
            AspectRatio(4, 3),
            AspectRatio(3, 2),
            AspectRatio(5, 4),
            AspectRatio(2, 1),
        )
        val best = common.minByOrNull { kotlin.math.abs(it.ratio - value) } ?: AspectRatio(1, 1)
        if (kotlin.math.abs(best.ratio - value) <= 0.01) return best
        return AspectRatio(
            kotlin.math.round(value * 1000.0).toInt().coerceAtLeast(1),
            1000,
        )
    }

    private fun applyUhd(decision: UhdPolicyDecision, resolvedProfile: DeviceProfile) {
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
        val geometry = try {
            UhdGeometryResolver.resolve(UhdSource(videoWidth, videoHeight, sar = sourceSar))
        } catch (t: RuntimeException) {
            hold("UhdGeometryResolver failed: " + t.javaClass.simpleName)
            return
        }
        if (realtime && ContourLab.enabled(videoHeight) && videoWidth in 1..3840) {
            val single = !uhdHdr && cristal.krystal.Lab.single(geometry)
            val cw = if (single) geometry.canvasWidth else geometry.squareWidth
            val ch = if (single) geometry.canvasHeight else geometry.squareHeight
            // Live: the reconstruction runs at source size (1080p) and Media3's final
            // presentation pass scales to the 4K surface. Same 4K output, ~4x fewer
            // reconstruction pixels. Non-live keeps the full-canvas chain.
            val w = if (realtime) minOf(videoWidth, cw) else cw
            val h = if (realtime) minOf(videoHeight, ch) else ch
            val fits = if (uhdHdr) ContourLab.permitsHdr(videoWidth,videoHeight)
                else ContourLab.permits(videoWidth,videoHeight,w,h)
            if (!fits) {
                hold("Insufficient texture memory for the selected working format")
                return
            }
            val effects = buildList<androidx.media3.common.Effect> {
                add(cristal.krystal.CrystalEffect(w,h,liveBudget))
                add(NlmEffect(w,h,liveBudget))  // siempre presente: nivel 0 = passthrough interno (prop en vivo)
                if (realtime) {
                    add(com.hfrc.ottnavigator.uhdextreme.module.shaders.UhdRealtime.fit(cw,ch))
                } else if (!single) {
                    if (uhdHdr && (videoWidth != w || videoHeight != h))
                        add(com.hfrc.ottnavigator.uhdextreme.module.shaders.UhdRealtime.fit(w,h))
                    add(com.hfrc.ottnavigator.uhdextreme.module.shaders.UhdRealtime.fit(
                        geometry.canvasWidth,geometry.canvasHeight))
                }
            }
            if (!applyEffects(effects)) { hold("Media3 rejected the selected video effects"); return }
            applied = true
            update(ShaderEffectStatus(mode=ShaderMode.ACTIVE,chainId="uhd-contour",
                effects=effects.size, reason=if (uhdHdr) "HDR requested, check FP16 draw" else "SDR requested, check draw",
                canvasWidth=geometry.canvasWidth,canvasHeight=geometry.canvasHeight,
                activeWidth=geometry.activeRegion.width,activeHeight=geometry.activeRegion.height,
                pillarboxPx=geometry.pillarboxPx))
            return
        }
        val chain = try {
            UhdEffectChainBuilder.build(geometry, UhdEffectFacts(hdr = uhdHdr))
        } catch (t: RuntimeException) {
            hold("UhdEffectChain failed: " + t.javaClass.simpleName)
            return
        }
        val plan = try {
            UhdShaderPlanner.plan(
                stages = chain.stages.map { stage ->
                    UhdShaderStageSpec(
                        kind = UhdShaderStageKind.valueOf(stage.kind.name),
                        toWidth = stage.toWidth,
                        toHeight = stage.toHeight,
                    )
                },
                support = support,
                finalWidth = chain.finalWidth,
                finalHeight = chain.finalHeight,
            )
        } catch (t: RuntimeException) {
            hold("UhdShaderPlanner failed: " + t.javaClass.simpleName)
            return
        }
        if (!plan.supported) {
            hold("UHD effect plan refused: " + (plan.reason ?: "unsupported"))
            return
        }
        // Preserve full quality for non-live sources. The measured cost of 5 separable
        // convolutions on twilight was 2,000 drops in 49 seconds at 720p50.
        val light = realtime && !uhdHdr
        // The costly edge-aware reconstruction is bounded by the intermediate raster.
        // Media3 then performs the final fit directly in its surface output pass.
        val first = geometry.ladder.firstOrNull()?.takeIf { it.toHeight <= 1080 }
        val adaptive = light && if (ContourLab.enabled()) {
            geometry.squareWidth <= 3840 && ContourLab.permits(geometry.squareWidth,geometry.squareHeight,
                first?.toWidth ?: geometry.squareWidth,first?.toHeight ?: geometry.squareHeight)
        } else geometry.squareHeight <= 1080
        val effective = if (light) buildList<androidx.media3.common.Effect> {
            add(NlmEffect(geometry.squareWidth, geometry.squareHeight, liveBudget))  // nivel 0 = passthrough interno
            if (adaptive) {
                add(com.hfrc.ottnavigator.uhdextreme.module.shaders.UhdRealtime.edge(
                    first?.toWidth ?: geometry.squareWidth,
                    first?.toHeight ?: geometry.squareHeight, liveBudget))
                for (step in geometry.ladder.drop(if (first != null) 1 else 0)) {
                    add(com.hfrc.ottnavigator.uhdextreme.module.shaders.UhdRealtime.fit(step.toWidth,step.toHeight))
                }
            } else for (step in geometry.ladder) {
                add(com.hfrc.ottnavigator.uhdextreme.module.shaders.UhdRealtime.fit(step.toWidth,step.toHeight))
            }
            add(com.hfrc.ottnavigator.uhdextreme.module.shaders.UhdRealtime.fit(geometry.canvasWidth,geometry.canvasHeight))
        } else plan.effects
        if (!applyEffects(effective)) {
            hold("the player refused setVideoEffects; hold_native")
            return
        }
        applied = true
        update(
            ShaderEffectStatus(
                mode = ShaderMode.ACTIVE,
                chainId = "uhd-" + geometry.band.label + "-" + chain.scaleStageCount + "s",
                effects = effective.size,
                passthroughPasses = if (light) chain.stages.map { it.kind.name }.filter { it != "SCALE" } else plan.passthroughKinds.map { it.name },
                reason = decision.path.name + ": resolver " + geometry.band.label +
                    " (" + chain.scaleStageCount + " scale stages), " + when { adaptive -> "adaptive edge reconstruction + Media3 presentation"; light -> "live GPU budget, fit to UHD"; else -> "CAS after scale" },
                canvasWidth = geometry.canvasWidth,
                canvasHeight = geometry.canvasHeight,
                activeWidth = geometry.activeRegion.width,
                activeHeight = geometry.activeRegion.height,
                pillarboxPx = geometry.pillarboxPx,
            ),
        )
    }

    private fun apply() {
        if (uhdRoute != null && holdUntilNs != 0L && System.nanoTime() < holdUntilNs) {
            hold("live budget cooldown: native path until " + (holdUntilNs / 1_000_000_000L))
            return
        }
        val resolvedProfile = profile
        if (resolvedProfile == null) {
            hold("no device profile yet")
            return
        }
        if (explicitChain == null) {
            val route = uhdRoute
            if (route != null) {
                applyUhd(route, resolvedProfile)
                return
            }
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
                " canvas=" + next.canvasWidth + "x" + next.canvasHeight +
                " active=" + next.activeWidth + "x" + next.activeHeight +
                " pillarbox=" + next.pillarboxPx +
                " reason=" + (next.reason ?: "-"),
        )
    }
    companion object {
        /** Last constructed controller; Flujo reports the measured presented cadence here. */
        @Volatile private var live: PlaybackShaderController? = null
        fun notePresented(fps: Float) { live?.onPresented(fps); runCatching { com.hfrc.ottnavigator.uhdextreme.uhd.cadence.CadenceGovernor.setPresented(fps.toDouble()); com.hfrc.ottnavigator.uhdextreme.uhd.cadence.CadenceGovernor.onPresentedNs(System.nanoTime()) } }
        /** Route LUT asks for the native path; consumed by pollBudget on the player thread. */
        fun requestNative(reason: String) { live?.let { it.stallRequest = true; it.stallReason = reason } }
        fun liveStatusMode(): ShaderMode = live?.status()?.mode ?: ShaderMode.CLEARED
    }

}
