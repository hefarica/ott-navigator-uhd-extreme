package com.hfrc.ottnavigator.uhdextreme.uhd.hdr

import com.hfrc.ottnavigator.uhdextreme.uhd.effects.UhdEffectChain
import com.hfrc.ottnavigator.uhdextreme.uhd.effects.UhdEffectChainBuilder
import com.hfrc.ottnavigator.uhdextreme.uhd.effects.UhdEffectFacts
import com.hfrc.ottnavigator.uhdextreme.uhd.effects.UhdEffectKind
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.UhdGeometryResolver
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.UhdSource

/** Transfer function the HDR route accepts. Only PQ is implemented here. */
enum class UhdHdrTransfer {
    PQ,
    HLG,
    SDR,
}

/** Primaries the HDR route accepts. Only BT.2020 is implemented here. */
enum class UhdHdrPrimaries {
    BT2020,
    BT709,
    OTHER,
}

/** This route never tone-maps: PQ/BT.2020 is carried through the ladder. */
enum class UhdToneMapping {
    NONE,
}

/** CAS runs in the perceptual (PQ-encoded) domain, after the scale ladder. */
enum class UhdCasDomain {
    PERCEPTUAL,
}

/**
 * HDR colour contract for one presentation: transfer/primaries are preserved, no tone mapping is
 * inserted, CAS is perceptual, and dither is only requested for an 8-bit (or lower) output.
 */
data class UhdHdrColorPlan(
    val transfer: UhdHdrTransfer,
    val primaries: UhdHdrPrimaries,
    val toneMapping: UhdToneMapping = UhdToneMapping.NONE,
    val casDomain: UhdCasDomain = UhdCasDomain.PERCEPTUAL,
    val dither: Boolean,
)

/** The HDR source facts; geometry comes from the maintained resolver, not from this type. */
data class UhdHdrInput(
    val source: UhdSource,
    val transfer: UhdHdrTransfer,
    val primaries: UhdHdrPrimaries,
    val bitDepth: Int = 10,
    val effects: UhdEffectFacts = UhdEffectFacts(hdr = true),
) {
    init {
        require(bitDepth > 0) { "bit depth must be positive" }
    }
}

/**
 * The HDR route. It is **not** an identity path: the chain is the same resolver-derived ladder used
 * for SDR (with `hdr=true`), and a source below the canvas always has scale stages. The route only
 * adds the colour contract around that chain.
 *
 * @property chain the resolver-derived staged chain, or null when the transfer/primaries pair is
 *   not the supported PQ/BT.2020 HDR path.
 * @property supported false for HLG/BT.709/other; no chain is fabricated for those.
 */
data class UhdHdrRoute(
    val chain: UhdEffectChain?,
    val color: UhdHdrColorPlan,
    val supported: Boolean,
    val reason: String?,
) {
    /** True only when the route carries no staged effect at all; a supported route never is. */
    val isIdentity: Boolean
        get() = supported && chain != null && chain.stages.isEmpty()

    /** CAS is after the last scale stage in the derived chain. */
    val casAfterScale: Boolean
        get() {
            val current = chain ?: return false
            val lastScale = current.stages.indexOfLast { it.kind == UhdEffectKind.SCALE }
            val cas = current.stages.indexOfFirst { it.kind == UhdEffectKind.CAS }
            return cas >= 0 && (lastScale < 0 || cas > lastScale)
        }
}

/**
 * Builds the HDR route from the same `UhdGeometryResolver` ladder as SDR.
 *
 * Rules:
 * - only PQ + BT.2020 is accepted; anything else is an explicit unsupported result;
 * - the ladder is built with `hdr=true`, so a 720p/480p HDR source still scales (no identity
 *   shortcut);
 * - no tone-mapping stage is ever emitted (`UhdToneMapping.NONE`);
 * - CAS is after the final scale stage and is perceptual;
 * - dither is requested only when the output bit depth is <= 8 (HDR10 10-bit keeps it off).
 */
object UhdHdrRouteBuilder {

    fun build(input: UhdHdrInput): UhdHdrRoute {
        val color = UhdHdrColorPlan(
            transfer = input.transfer,
            primaries = input.primaries,
            toneMapping = UhdToneMapping.NONE,
            casDomain = UhdCasDomain.PERCEPTUAL,
            dither = input.bitDepth <= 8,
        )
        if (input.transfer != UhdHdrTransfer.PQ || input.primaries != UhdHdrPrimaries.BT2020) {
            return UhdHdrRoute(
                chain = null,
                color = color,
                supported = false,
                reason = "unsupported HDR path: transfer=" + input.transfer +
                    " primaries=" + input.primaries + " (only PQ/BT.2020 is implemented)",
            )
        }
        val plan = UhdGeometryResolver.resolve(input.source)
        val chain = UhdEffectChainBuilder.build(plan, input.effects.copy(hdr = true))
        return UhdHdrRoute(
            chain = chain,
            color = color,
            supported = true,
            reason = null,
        )
    }
}
