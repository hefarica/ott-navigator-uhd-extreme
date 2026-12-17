package com.hfrc.ottnavigator.uhdextreme.uhd.effects

import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.UhdBand
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.UhdGeometryPlan
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.UhdScaleStep

/** One GL stage kind, in the fixed SPEC-INAPP-4K §5 order. */
enum class UhdEffectKind {
    /** hqdn3d-equivalent spatial denoise (4-tap bilateral; temporal history belongs to tDN). */
    DNR,

    /** Deblocking before any scaling. */
    DEBLOCK,

    /** Debanding; also inserted between sub-480p ladder stages per the spec. */
    DEBAND,

    /** Deinterlace only when the track is actually interlaced. */
    DEINTERLACE,

    /** One ladder step, never more than 2x per axis. */
    SCALE,

    /** Final unsharp 3x3 after the last scale stage. */
    SHARPEN,

    /** Contrast adaptive sharpening after scaling, never before. */
    CAS,

    /** Robust contrast adaptive sharpening after CAS. */
    RCAS,
}

/** The kernel for one scale stage; the final stage always uses Lanczos-3. */
enum class UhdScaleFilter {
    BICUBIC_BSPLINE,
    LANCZOS3,
}

/**
 * One ordered stage. Non-scale stages carry the zero geometry (they are filters over the current
 * frame); scale stages carry the resolver's exact from/to sizes and kernel.
 */
data class UhdEffectStage(
    val kind: UhdEffectKind,
    val fromWidth: Int = 0,
    val fromHeight: Int = 0,
    val toWidth: Int = 0,
    val toHeight: Int = 0,
    val filter: UhdScaleFilter? = null,
    val note: String = "",
) {
    init {
        if (kind == UhdEffectKind.SCALE) {
            require(fromWidth > 0 && fromHeight > 0 && toWidth > 0 && toHeight > 0) {
                "a scale stage needs positive from/to dimensions"
            }
            require(filter != null) { "a scale stage needs a kernel" }
            require(toWidth >= fromWidth && toHeight >= fromHeight) {
                "the ladder must not downscale"
            }
            require(toWidth.toLong() <= fromWidth.toLong() * 2L) {
                "x factor exceeds the 2x per-stage limit"
            }
            require(toHeight.toLong() <= fromHeight.toLong() * 2L) {
                "y factor exceeds the 2x per-stage limit"
            }
        } else {
            require(filter == null) { "only a scale stage carries a kernel" }
        }
    }
}

/** Facts the caller takes from the actual track (not from a model name). */
data class UhdEffectFacts(
    val interlaced: Boolean = false,
    val denoise: Boolean = false,
    val deblock: Boolean = false,
    val deband: Boolean = false,
    val hdr: Boolean = false,
)

/**
 * The staged chain derived from one [UhdGeometryPlan]. The resolver owns geometry; this type only
 * turns its ladder into stages and adds the fixed filter order. It never hardcodes a two-stage
 * chain: [scaleStageCount] is exactly `geometry.stages`.
 *
 * @property finalWidth/finalHeight the canvas the chain must fill (4K by default); a fallback
 *   keeps these values, because I-12 lowers stage cost, never the final target.
 * @property fallbackCause non-null when [fallback] removed a stage.
 */
data class UhdEffectChain(
    val geometry: UhdGeometryPlan,
    val stages: List<UhdEffectStage>,
    val finalWidth: Int,
    val finalHeight: Int,
    val hdr: Boolean,
    val fallback: Boolean = false,
    val fallbackCause: String? = null,
) {
    /** Number of ladder stages, exactly geometry.stages. */
    val scaleStageCount: Int
        get() = stages.count { it.kind == UhdEffectKind.SCALE }

    /** Index of the first scale stage, or -1 when the source is already at the canvas size. */
    val firstScaleIndex: Int
        get() = stages.indexOfFirst { it.kind == UhdEffectKind.SCALE }

    /** Index of CAS, or -1 when no CAS stage exists. */
    val casIndex: Int
        get() = stages.indexOfFirst { it.kind == UhdEffectKind.CAS }

    /**
     * Lower cost by removing one optional stage while keeping every scale step, SHARPEN, CAS and
     * [finalWidth]/[finalHeight] unchanged. Priority: DNR, DEBLOCK, DEBAND, RCAS. A chain with
     * no optional stage is returned unchanged with an explicit cause (no fabricated success).
     */
    fun fallback(cause: String): UhdEffectChain {
        val priority = listOf(
            UhdEffectKind.DNR,
            UhdEffectKind.DEBLOCK,
            UhdEffectKind.DEBAND,
            UhdEffectKind.RCAS,
        )
        val removeIndex = priority
            .mapNotNull { kind -> stages.indexOfFirst { it.kind == kind }.takeIf { it >= 0 } }
            .minOrNull()
        if (removeIndex == null) {
            return copy(fallback = true, fallbackCause = cause + ": no optional stage to drop")
        }
        val reduced = stages.filterIndexed { index, _ -> index != removeIndex }
        return copy(
            stages = reduced,
            fallback = true,
            fallbackCause = cause + ": dropped " + stages[removeIndex].kind,
        )
    }
}

/**
 * Pure builder: geometry in, ordered GL stages out. No Android API, no UI, no ambient state.
 *
 * The fixed order is DNR → DEBLOCK → DEBAND → DEINTERLACE → SCALE steps → SHARPEN → CAS → RCAS.
 * The final scale stage always uses Lanczos-3; intermediate stages use bicubic B-spline. CAS/RCAS
 * are only appended after the last scale step, never before it.
 */
object UhdEffectChainBuilder {

    fun build(plan: UhdGeometryPlan, facts: UhdEffectFacts): UhdEffectChain {
        val stages = mutableListOf<UhdEffectStage>()
        if (facts.denoise) {
            stages += UhdEffectStage(
                kind = UhdEffectKind.DNR,
                note = "hqdn3d-equivalent spatial bilateral; strength by band",
            )
        }
        if (facts.deblock) {
            stages += UhdEffectStage(
                kind = UhdEffectKind.DEBLOCK,
                note = "deblock before any scaling",
            )
        }
        if (facts.deband) {
            stages += UhdEffectStage(
                kind = UhdEffectKind.DEBAND,
                note = "pre-scale deband",
            )
        }
        if (facts.interlaced) {
            stages += UhdEffectStage(
                kind = UhdEffectKind.DEINTERLACE,
                note = "only because the track reports interlaced",
            )
        }

        for ((index, step) in plan.ladder.withIndex()) {
            if (plan.band == UhdBand.P5_5 && index > 0) {
                stages += UhdEffectStage(
                    kind = UhdEffectKind.DEBAND,
                    note = "deband between sub-480p ladder stages (SPEC §3)",
                )
            }
            val isFinal = index == plan.ladder.lastIndex
            stages += scaleStage(step, if (isFinal) UhdScaleFilter.LANCZOS3 else UhdScaleFilter.BICUBIC_BSPLINE)
        }

        stages += UhdEffectStage(
            kind = UhdEffectKind.SHARPEN,
            note = "final unsharp 3x3 after the last scale stage",
        )
        stages += UhdEffectStage(
            kind = UhdEffectKind.CAS,
            note = "CAS after scaling",
        )
        stages += UhdEffectStage(
            kind = UhdEffectKind.RCAS,
            note = "RCAS after CAS",
        )

        return UhdEffectChain(
            geometry = plan,
            stages = stages,
            finalWidth = plan.canvasWidth,
            finalHeight = plan.canvasHeight,
            hdr = facts.hdr,
        )
    }

    private fun scaleStage(step: UhdScaleStep, filter: UhdScaleFilter): UhdEffectStage =
        UhdEffectStage(
            kind = UhdEffectKind.SCALE,
            fromWidth = step.fromWidth,
            fromHeight = step.fromHeight,
            toWidth = step.toWidth,
            toHeight = step.toHeight,
            filter = filter,
            note = if (filter == UhdScaleFilter.LANCZOS3) {
                "final ladder step (Lanczos-3)"
            } else {
                "intermediate ladder step (bicubic B-spline)"
            },
        )
}
