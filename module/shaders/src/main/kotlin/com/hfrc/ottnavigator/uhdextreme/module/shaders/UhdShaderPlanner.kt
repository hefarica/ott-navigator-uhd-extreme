package com.hfrc.ottnavigator.uhdextreme.module.shaders

import androidx.media3.common.Effect
import androidx.media3.effect.GaussianBlur
import androidx.media3.effect.LanczosResample

/** One stage requested by the UHD chain, in exact order. */
enum class UhdShaderStageKind {
    DNR,
    DEBLOCK,
    DEBAND,
    DEINTERLACE,
    SCALE,
    SHARPEN,
    CAS,
    RCAS,
}

data class UhdShaderStageSpec(
    val kind: UhdShaderStageKind,
    val toWidth: Int = 0,
    val toHeight: Int = 0,
) {
    init {
        if (kind == UhdShaderStageKind.SCALE) {
            require(toWidth > 0 && toHeight > 0) { "a scale stage needs positive target dimensions" }
        }
    }
}

/**
 * The Media3 effects for the resolver-derived UHD chain. Stage order is preserved exactly:
 * every SCALE precedes SHARPEN/CAS/RCAS. Stages Media3 1.4.1 cannot express (DNR, DEBLOCK,
 * DEINTERLACE) become explicit passthrough markers, never silent drops.
 */
data class UhdGlesPlan(
    val effects: List<Effect>,
    val supported: Boolean,
    val reason: String?,
    val passthroughKinds: List<UhdShaderStageKind>,
    val finalWidth: Int,
    val finalHeight: Int,
)

object UhdShaderPlanner {

    fun plan(
        stages: List<UhdShaderStageSpec>,
        support: GlesSupport,
        finalWidth: Int,
        finalHeight: Int,
    ): UhdGlesPlan {
        if (!support.supported) {
            return UhdGlesPlan(
                effects = emptyList(),
                supported = false,
                reason = support.reason ?: "the effects pipeline is not supported on this device",
                passthroughKinds = stages.map { it.kind },
                finalWidth = finalWidth,
                finalHeight = finalHeight,
            )
        }
        val effects = ArrayList<Effect>(stages.size)
        val passthrough = ArrayList<UhdShaderStageKind>()
        for (stage in stages) {
            when (stage.kind) {
                UhdShaderStageKind.SCALE -> effects += LanczosResample.scaleToFit(stage.toWidth, stage.toHeight)
                UhdShaderStageKind.SHARPEN -> effects += SharpenConvolution(ShaderTuning.DETAIL_STRENGTH)
                UhdShaderStageKind.CAS -> effects += SharpenConvolution(ShaderTuning.CAS_STRENGTH)
                UhdShaderStageKind.RCAS -> effects += SharpenConvolution(ShaderTuning.RCAS_STRENGTH)
                UhdShaderStageKind.DEBAND -> effects += GaussianBlur(ShaderTuning.DEBAND_SIGMA)
                UhdShaderStageKind.DNR,
                UhdShaderStageKind.DEBLOCK,
                UhdShaderStageKind.DEINTERLACE,
                -> {
                    passthrough += stage.kind
                    effects += PassthroughGlEffect
                }
            }
        }
        return UhdGlesPlan(
            effects = effects,
            supported = true,
            reason = null,
            passthroughKinds = passthrough,
            finalWidth = finalWidth,
            finalHeight = finalHeight,
        )
    }
}
