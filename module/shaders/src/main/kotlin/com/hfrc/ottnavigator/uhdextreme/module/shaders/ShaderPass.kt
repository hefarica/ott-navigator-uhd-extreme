package com.hfrc.ottnavigator.uhdextreme.module.shaders

/**
 * One step of a quality chain.
 *
 * The kinds are exactly the tokens the mechanics ladder chains use; the grader in
 * [ShaderChains] refuses anything that is not one of them, so an unrepresentable chain fails
 * closed instead of being silently dropped.
 */
enum class ShaderPassKind {
    /** Super-resolution upscale; [ShaderPass.scale] carries the requested factor. */
    SR_UPSCALE,

    /** Contrast adaptive sharpening, retained from the original chains. */
    SHARPEN_CAS,

    /** Robust contrast adaptive sharpening, retained from the original chains. */
    SHARPEN_RCAS,

    /** Gradient-aware debanding. */
    DEBAND,

    /** PQ to HLG tone mapping. */
    TONE_MAP_PQ_TO_HLG,

    /** PQ to HDR10 tone mapping. */
    TONE_MAP_PQ_TO_HDR10,

    /** Spatial dithering to hide banding in the output bit depth. */
    DITHER,

    /** Detail synthesis (restore pass on top of the upscale). */
    DETAIL_SYNTHESIS,
}

/**
 * One ordered shader pass.
 *
 * @property kind what the pass does.
 * @property scale the requested upscale factor for [ShaderPassKind.SR_UPSCALE], parsed from the
 *   mechanics chain text (x1.5, x2, x2.7, x4); null for every other kind. It is the *request*,
 *   not a guarantee: the GPU path maps it to its own sampler scale.
 * @property asset the relative asset path under `assets/shaders/` this pass binds, or null when
 *   the pass is expressed by a platform effect/option instead of a file.
 */
data class ShaderPass(
    val kind: ShaderPassKind,
    val scale: Double? = null,
    val asset: String? = null,
) {
    /** Stable id used in logs, the player chain and the mpv descriptor. */
    val id: String
        get() = if (scale == null) kind.name.lowercase() else kind.name.lowercase() + "@x" + scale
}
