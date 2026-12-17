package com.hfrc.ottnavigator.uhdextreme.uhd.fallback

import com.hfrc.ottnavigator.uhdextreme.uhd.capability.Fact
import com.hfrc.ottnavigator.uhdextreme.uhd.capability.UhdCapabilityReport
import com.hfrc.ottnavigator.uhdextreme.uhd.capability.VideoCodecFact
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.ActiveRegion
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.UhdScaleStep
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresentationPath
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresented

/**
 * Stages of the render chain that can be lowered without touching the upscale ladder. The
 * upscale passes themselves are deliberately not removable: a 720p ladder has exactly two passes
 * and removing one would either break the <=2x rule or lower the final resolution, both forbidden
 * by I-12. The controller therefore removes one optional filter/effect stage and keeps the final
 * target untouched.
 */
enum class UhdEffectStage {
    DNR,
    DEBLOCK,
    DEBAND,
    DEINTERLACE,
    SCALE,
    SHARPEN,
    DITHER,
}

enum class UhdFallbackCause(val label: String) {
    NONE("NONE"),
    DROPS("DROPS"),
    THERMAL("THERMAL"),
    DROPS_AND_THERMAL("DROPS_AND_THERMAL"),
}

/** The receipt fields t164 must supply; this is an adapter, not a second receipt model. */
interface UhdFallbackReceipt {
    val presented: UhdPresented
    val presentationPath: UhdPresentationPath
    val canvas: UhdPresented
    val activeRegion: ActiveRegion
    val ladder: List<UhdScaleStep>
    val drops: Long
    val thermal: Boolean
}

data class UhdFallbackInput(
    val probe: UhdCapabilityReport,
    val receipt: UhdFallbackReceipt,
    val effectStages: List<UhdEffectStage>,
)

data class UhdFallbackDecision(
    val applied: Boolean,
    val cause: UhdFallbackCause,
    val removedStage: UhdEffectStage?,
    val effectStagesBefore: List<UhdEffectStage>,
    val effectStagesAfter: List<UhdEffectStage>,
    val presented: UhdPresented,
    val presentationPath: UhdPresentationPath,
    val canvas: UhdPresented,
    val activeRegion: ActiveRegion,
    /** The upscale ladder is intentionally identical before/after (I-12). */
    val ladder: List<UhdScaleStep>,
    val ladderUnchanged: Boolean,
    val finalTargetWidth: Int,
    val finalTargetHeight: Int,
    val resolutionReduced: Boolean,
    val probeEncode4k: Fact<VideoCodecFact>,
    val probeDecode4k: Fact<VideoCodecFact>,
    val probeMaxTextureSize: Fact<Int>,
) {
    val stagesBefore: Int get() = effectStagesBefore.size
    val stagesAfter: Int get() = effectStagesAfter.size
    val reason: String get() = cause.label
}

/**
 * I-12 fallback: pressure lowers one optional effect stage, never the final target.
 *
 * The probe report is carried through unchanged so the decision cannot hide an N/D or UNKNOWN
 * capability. The receipt's [UhdFallbackReceipt.presented], path, canvas, active region and ladder
 * are copied verbatim; [UhdFallbackDecision.resolutionReduced] is always false.
 */
object UhdFallbackController {

    /** Optional stages in removal order: sharpen, deband, DNR, deblock. */
    val REMOVABLE_STAGES: List<UhdEffectStage> = listOf(
        UhdEffectStage.SHARPEN,
        UhdEffectStage.DEBAND,
        UhdEffectStage.DNR,
        UhdEffectStage.DEBLOCK,
    )

    fun decide(input: UhdFallbackInput): UhdFallbackDecision {
        val cause = causeOf(input.receipt)
        val before = input.effectStages
        val removed = if (cause == UhdFallbackCause.NONE) {
            null
        } else {
            REMOVABLE_STAGES.firstOrNull { it in before }
        }
        val after = if (removed == null) {
            before
        } else {
            before.toMutableList().also { list ->
                val index = list.indexOf(removed)
                if (index >= 0) list.removeAt(index)
            }
        }
        val finalWidth = input.receipt.activeRegion.width
        val finalHeight = input.receipt.activeRegion.height
        return UhdFallbackDecision(
            applied = removed != null,
            cause = cause,
            removedStage = removed,
            effectStagesBefore = before,
            effectStagesAfter = after,
            presented = input.receipt.presented,
            presentationPath = input.receipt.presentationPath,
            canvas = input.receipt.canvas,
            activeRegion = input.receipt.activeRegion,
            ladder = input.receipt.ladder,
            ladderUnchanged = true,
            finalTargetWidth = finalWidth,
            finalTargetHeight = finalHeight,
            resolutionReduced = false,
            probeEncode4k = input.probe.encode4k,
            probeDecode4k = input.probe.decode4k,
            probeMaxTextureSize = input.probe.maxTextureSize,
        )
    }

    private fun causeOf(receipt: UhdFallbackReceipt): UhdFallbackCause = when {
        receipt.drops > 0 && receipt.thermal -> UhdFallbackCause.DROPS_AND_THERMAL
        receipt.drops > 0 -> UhdFallbackCause.DROPS
        receipt.thermal -> UhdFallbackCause.THERMAL
        else -> UhdFallbackCause.NONE
    }
}
