package com.hfrc.ottnavigator.uhdextreme.module.shaders

import com.hfrc.ottnavigator.uhdextreme.player.ShaderChain as PlayerShaderChain

/**
 * Resolves the mechanics ladder chain texts into ordered [ShaderPass] lists.
 *
 * Mapping is one pass per token, in the mechanics order:
 * - `xN SR` -> [ShaderPassKind.SR_UPSCALE] with `scale = N` and the Anime4K upscale asset;
 * - `CAS` / `RCAS` -> the two sharpen passes, assets CAS header / the mpv RCAS adaptation;
 * - `deband`, `dither`, `detail synthesis`, `tone-map PQ to HLG`, `tone-map PQ to HDR10`;
 * - anything else -> [ShaderChainOutcome.Unknown] with a reason (never silent).
 */
object ShaderChains {

    /**
     * Resolve a `:core:player` chain identity back to this module's ordered chain.
     *
     * The player contract carries only the tier wire id and pass ids, so the id is resolved
     * against [ShaderProfileId]; an unknown id returns null and the caller must hold native
     * instead of guessing a chain.
     */
    fun fromPlayerChain(chain: PlayerShaderChain): ShaderChain? =
        ShaderProfileId.fromWire(chain.id)?.let { forProfile(it) }

    /** The regex that reads the scale out of an `xN SR` token. */
    private val UPSCALE_TOKEN = Regex("x([0-9]+(?:\\.[0-9]+)?) SR")

    /** The four chains, in [ShaderProfileId] order. */
    fun all(): List<ShaderChain> = ShaderProfileId.entries.map { forProfile(it) }

    /** The chain for one tier. Always known: the tier and the mechanics text are the contract. */
    fun forProfile(profile: ShaderProfileId): ShaderChain {
        val passes = requireNotNull(passesOf(profile.chainText)) {
            "the mechanics chain text for " + profile.wire + " is not parseable: " + profile.chainText
        }
        return ShaderChain(profile = profile, passes = passes)
    }

    /**
     * Resolve an arbitrary chain text.
     *
     * Only the four mechanics ladder chains are accepted. A text outside them is
     * [ShaderChainOutcome.Unknown] even when it is composed of known tokens: a chain the
     * mechanics contract does not describe must not be executed as if it did.
     */
    fun fromText(text: String): ShaderChainOutcome {
        val profile = ShaderProfileId.entries.firstOrNull { it.chainText == text }
            ?: return ShaderChainOutcome.Unknown(
                text = text,
                reason = "chain '" + text + "' is not one of the four mechanics ladder chains",
            )
        val passes = passesOf(text)
            ?: return ShaderChainOutcome.Unknown(
                text = text,
                reason = "chain '" + text + "' contains a token this module cannot map",
            )
        return ShaderChainOutcome.Known(ShaderChain(profile = profile, passes = passes))
    }

    /**
     * Resolve an arbitrary chain text or throw with the reason. Callers that show a user-facing
     * message should use [fromText] and display [ShaderChainOutcome.Unknown.reason].
     */
    fun requireKnown(text: String): ShaderChain = when (val outcome = fromText(text)) {
        is ShaderChainOutcome.Known -> outcome.chain
        is ShaderChainOutcome.Unknown -> throw IllegalArgumentException(outcome.reason)
    }

    private fun passesOf(text: String): List<ShaderPass>? {
        val passes = mutableListOf<ShaderPass>()
        for (token in text.split(" + ")) {
            val pass = passOf(token) ?: return null
            passes += pass
        }
        return passes
    }

    private fun passOf(token: String): ShaderPass? = when (token) {
        "CAS" -> ShaderPass(ShaderPassKind.SHARPEN_CAS, asset = ShaderAssets.CAS_HEADER)
        "RCAS" -> ShaderPass(ShaderPassKind.SHARPEN_RCAS, asset = ShaderAssets.MPV_RCAS)
        "deband" -> ShaderPass(ShaderPassKind.DEBAND)
        "dither" -> ShaderPass(ShaderPassKind.DITHER)
        "detail synthesis" -> ShaderPass(
            ShaderPassKind.DETAIL_SYNTHESIS,
            asset = ShaderAssets.ANIME4K_RESTORE,
        )
        "tone-map PQ to HLG" -> ShaderPass(ShaderPassKind.TONE_MAP_PQ_TO_HLG)
        "tone-map PQ to HDR10" -> ShaderPass(ShaderPassKind.TONE_MAP_PQ_TO_HDR10)
        else -> {
            val scale = UPSCALE_TOKEN.matchEntire(token)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            if (scale == null || scale <= 0.0) null
            else ShaderPass(ShaderPassKind.SR_UPSCALE, scale = scale, asset = ShaderAssets.ANIME4K_UPSCALE)
        }
    }
}
