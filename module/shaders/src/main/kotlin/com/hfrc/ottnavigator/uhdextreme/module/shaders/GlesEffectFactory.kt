package com.hfrc.ottnavigator.uhdextreme.module.shaders

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.media3.common.Effect
import androidx.media3.effect.ConvolutionFunction1D
import androidx.media3.effect.GaussianBlur
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import androidx.media3.effect.LanczosResample
import androidx.media3.effect.PassthroughShaderProgram
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.SeparableConvolution
import kotlin.math.roundToInt

/**
 * Whether the Media3 video-effects pipeline can run on this device.
 *
 * @property supported whether the effects path may be used at all.
 * @property reason the sentence explaining an unsupported result, or null when supported.
 */
data class GlesSupport(val supported: Boolean, val reason: String?)

/**
 * The Media3 effects pipeline needs GLES 2.0 and API 21 (also the module minSdk).
 *
 * [evaluate] is pure so the guard is unit-testable off-device; [from] reads the real device
 * configuration for the app call site.
 */
object GlesSupportCheck {
    /** The API level the effects pipeline requires (also the module minSdk). */
    private const val MIN_API: Int = Build.VERSION_CODES.LOLLIPOP

    /** GLES 2.0 encoded as `reqGlEsVersion` reports it. */
    private const val MIN_GLES: Int = 0x00020000

    /** The pure decision, used by tests and by [from]. */
    fun evaluate(apiLevel: Int, glesVersion: Int): GlesSupport = when {
        apiLevel < MIN_API -> GlesSupport(
            supported = false,
            reason = "API level " + apiLevel + " is below the effects minimum " + MIN_API,
        )
        glesVersion < MIN_GLES -> GlesSupport(
            supported = false,
            reason = "GLES 0x" + Integer.toHexString(glesVersion) +
                " is below the effects minimum 0x" + Integer.toHexString(MIN_GLES),
        )
        else -> GlesSupport(supported = true, reason = null)
    }

    /** The real device decision; a null context falls back to "not verified". */
    fun from(context: Context?): GlesSupport {
        if (context == null) {
            return GlesSupport(
                supported = false,
                reason = "the screen context is missing, so the GLES level cannot be verified",
            )
        }
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val gles = manager?.deviceConfigurationInfo?.reqGlEsVersion ?: 0
        return evaluate(Build.VERSION.SDK_INT, gles)
    }
}

/**
 * The ordered Media3 [Effect] list for one [ShaderChain], plus what could not be mapped.
 *
 * @property effects the ordered effects; one per pass, so the order always mirrors the chain.
 * @property supported whether the effects path is usable on this device.
 * @property reason why it is not usable, or null.
 * @property passthroughPasses passes represented by a passthrough marker because Media3 1.4.1
 *   has no effect for them (today: [ShaderPassKind.DITHER]). Explicit, never silent.
 */
data class GlesEffectPlan(
    val effects: List<Effect>,
    val supported: Boolean,
    val reason: String?,
    val passthroughPasses: List<ShaderPass>,
)

/**
 * A sharpening pass expressed as a separable 3-tap convolution (Media3 has no adaptive CAS
 * effect in 1.4.1, so the CAS/RCAS/detail passes are GPU convolutions with the same intent).
 *
 * @property strength the negative side-lobe weight; the kernel sums to one.
 */
class SharpenConvolution(private val strength: Float) : SeparableConvolution() {
    override fun getConvolution(presentationTimeUs: Long): ConvolutionFunction1D =
        object : ConvolutionFunction1D {
            override fun domainStart(): Float = -1f

            override fun domainEnd(): Float = 1f

            override fun value(x: Float): Float = if (x == 0f) 1f + strength * 2f else -strength
        }
}

/**
 * A colour-matrix tone-map approximation for the Media3 path.
 *
 * A matrix cannot perform the PQ EOTF/OETF curve, so this is the linear-light gain part only;
 * the platform colour pipeline handles the transfer function. The limitation is explicit in
 * docs/MODULES.md and no device claim is made: device frame-time measurement stays BLOCKED.
 *
 * @property gain the linear RGB gain applied to the frame.
 */
class ToneMapMatrix(private val gain: Float) : RgbMatrix {
    override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray = floatArrayOf(
        gain, 0f, 0f, 0f,
        0f, gain, 0f, 0f,
        0f, 0f, gain, 0f,
        0f, 0f, 0f, 1f,
    )

    override fun isNoOp(width: Int, height: Int): Boolean = false
}

/**
 * The explicit browser for passes Media3 1.4.1 cannot express: it applies no shader and never
 * throws, so playback continues while the gap stays visible in [GlesEffectPlan.passthroughPasses].
 */
object PassthroughGlEffect : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        PassthroughShaderProgram()
}

/**
 * Builds the ordered Media3 effect list for a chain and drives a hot switch into an
 * `ExoPlayer`.
 *
 * The player module is not a dependency here: the app hands in a [VideoEffectsSink], e.g.
 * `VideoEffectsSink { exoPlayer.setVideoEffects(it) }`. When the API/GLES guard fails the plan
 * contains an empty list and the sink receives exactly that, so the chain is a no-op and
 * playback is never broken.
 */
object GlesEffectFactory {

    /** The pure plan; [support] defaults to "not verified" so callers must pass the device check. */
    fun plan(
        chain: ShaderChain,
        inputWidth: Int,
        inputHeight: Int,
        support: GlesSupport,
    ): GlesEffectPlan {
        if (!support.supported) {
            return GlesEffectPlan(
                effects = emptyList(),
                supported = false,
                reason = support.reason ?: "the effects pipeline is not supported on this device",
                passthroughPasses = chain.passes,
            )
        }
        if (inputWidth <= 0 || inputHeight <= 0) {
            return GlesEffectPlan(
                effects = emptyList(),
                supported = false,
                reason = "the input frame size is unknown, so the upscale passes cannot be built",
                passthroughPasses = chain.passes,
            )
        }
        val effects = mutableListOf<Effect>()
        val passthrough = mutableListOf<ShaderPass>()
        for (pass in chain.passes) {
            val effect = effectFor(pass, inputWidth, inputHeight)
            if (effect == null) {
                passthrough += pass
                effects += PassthroughGlEffect
            } else {
                effects += effect
            }
        }
        return GlesEffectPlan(
            effects = effects,
            supported = true,
            reason = null,
            passthroughPasses = passthrough,
        )
    }

    /** One pass -> one effect, or null when the pass has no Media3 effect (see [plan]). */
    fun effectFor(pass: ShaderPass, inputWidth: Int, inputHeight: Int): Effect? = when (pass.kind) {
        ShaderPassKind.SR_UPSCALE -> pass.scale?.let { scale ->
            LanczosResample.scaleToFit(
                (inputWidth * scale).roundToInt(),
                (inputHeight * scale).roundToInt(),
            )
        }
        ShaderPassKind.SHARPEN_CAS -> SharpenConvolution(ShaderTuning.CAS_STRENGTH)
        ShaderPassKind.SHARPEN_RCAS -> SharpenConvolution(ShaderTuning.RCAS_STRENGTH)
        ShaderPassKind.DEBAND -> GaussianBlur(ShaderTuning.DEBAND_SIGMA)
        ShaderPassKind.TONE_MAP_PQ_TO_HLG -> ToneMapMatrix(ShaderTuning.TONE_MAP_HLG_GAIN)
        ShaderPassKind.TONE_MAP_PQ_TO_HDR10 -> ToneMapMatrix(ShaderTuning.TONE_MAP_HDR10_GAIN)
        ShaderPassKind.DETAIL_SYNTHESIS -> SharpenConvolution(ShaderTuning.DETAIL_STRENGTH)
        ShaderPassKind.DITHER -> null
    }
}

/** The app-provided hot-switch sink; for Media3 this is `exoPlayer::setVideoEffects`. */
fun interface VideoEffectsSink {
    fun apply(effects: List<Effect>)
}

/**
 * The hot switch: resolve the chain, guard the API/GLES level and push the ordered effect list
 * into [sink].
 *
 * `switchTo` never throws and always calls the sink (an empty list on an unsupported device), so
 * a revert or a missing GLES level cannot crash the player.
 *
 * @property sink where the effect list goes; the app wires it to `ExoPlayer.setVideoEffects`.
 * @property support the device support verdict.
 * @property inputWidth the current decoded frame width.
 * @property inputHeight the current decoded frame height.
 * @property log the diagnostics sink; the switch is reported with its reason.
 */
class Media3EffectSwitcher(
    private val sink: VideoEffectsSink,
    private val support: GlesSupport,
    private val inputWidth: Int,
    private val inputHeight: Int,
    private val log: (String) -> Unit = {},
) {
    /** Resolve [chain], apply it through the sink and report what happened. */
    fun switchTo(chain: ShaderChain): GlesEffectPlan {
        val plan = GlesEffectFactory.plan(chain, inputWidth, inputHeight, support)
        sink.apply(plan.effects)
        if (plan.supported) {
            log("video effects switched to " + chain.profile.wire + " (" + plan.effects.size + " effects)")
        } else {
            log("video effects unavailable, playing without a shader chain: " + plan.reason)
        }
        return plan
    }

    companion object {
        /** Build a switcher from the real device support check. */
        fun from(
            context: Context?,
            sink: VideoEffectsSink,
            inputWidth: Int,
            inputHeight: Int,
            log: (String) -> Unit = {},
        ): Media3EffectSwitcher = Media3EffectSwitcher(
            sink = sink,
            support = GlesSupportCheck.from(context),
            inputWidth = inputWidth,
            inputHeight = inputHeight,
            log = log,
        )
    }
}
