package com.hfrc.ottnavigator.uhdextreme.playback

import com.hfrc.ottnavigator.uhdextreme.uhd.policy.ColorClass
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.SourceBand
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPolicyDecision
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPolicyInput
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresentationPath
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresented
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPressure

/**
 * Maps the one authoritative [com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresentationPolicy]
 * decision to player actions. This class never chooses a route itself and never builds a shader
 * chain: it only says whether the public `setTunnelingEnabled` request must be on and whether the
 * existing GL chain must be held (the two routes are exclusive over the video).
 *
 * The hidden `uhd_tunneling` hook is the only opt-in; when it is off the policy is evaluated with
 * `tunnelSupported=false`, so a >=1080 SDR source gets FALLBACK_GL with the recorded cause and the
 * existing GL chain stays untouched.
 */
object TunnelRouting {

    /** The concrete player actions for one policy decision. */
    data class Route(
        val requestTunneling: Boolean,
        val disableGlChain: Boolean,
        val reason: String,
    )

    /** SPEC-INAPP-4K §3 band from the presented height. */
    fun bandForHeight(height: Int): SourceBand = when {
        height <= 480 -> SourceBand.B480
        height <= 576 -> SourceBand.B576
        height <= 720 -> SourceBand.B720
        height <= 1080 -> SourceBand.B1080
        height <= 2159 -> SourceBand.B1440
        else -> SourceBand.GE2160
    }

    /**
     * The policy input for one decoded frame.
     *
     * `tunnelSupported` is the opt-in hook, not a claim that the renderer will engage: the public
     * API exists in Media3 1.8.1, and this value says "the verification is allowed to request it".
     * Actual engagement (or the audio/codec/condition cause) is measured separately.
     */
    fun inputFor(
        width: Int,
        height: Int,
        isHdr: Boolean,
        hookEnabled: Boolean,
        pressure: UhdPressure = UhdPressure.NONE,
        presentedWidth: Int = width,
        presentedHeight: Int = height,
        maxTextureSize: Int? = null,
        fbo4kSupported: Boolean? = null,
    ): UhdPolicyInput = UhdPolicyInput(
        presented = UhdPresented(presentedWidth, presentedHeight),
        band = bandForHeight(height),
        color = if (isHdr) ColorClass.HDR else ColorClass.SDR,
        tunnelSupported = hookEnabled,
        pressure = pressure,
        maxTextureSize = maxTextureSize,
        fbo4kSupported = fbo4kSupported,
    )

    /** Translate the policy decision; no route is invented here. */
    fun fromDecision(decision: UhdPolicyDecision): Route = when (decision.path) {
        UhdPresentationPath.TUNNEL -> Route(
            requestTunneling = true,
            disableGlChain = true,
            reason = "TUNNEL active: GL chain disabled by exclusivity " +
                "(presented=" + decision.canvasWidth + "x" + decision.canvasHeight + ")",
        )
        UhdPresentationPath.GL_CHAIN -> Route(
            requestTunneling = false,
            disableGlChain = false,
            reason = "GL_CHAIN: policy kept the tunnel off",
        )
        UhdPresentationPath.FALLBACK_GL -> Route(
            requestTunneling = false,
            disableGlChain = false,
            reason = "FALLBACK_GL: " +
                (decision.routeCause ?: "tunnel unavailable"),
        )
    }
}
