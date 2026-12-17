package com.hfrc.ottnavigator.uhdextreme.module.shaders

import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics
import com.hfrc.ottnavigator.uhdextreme.player.ShaderChain as PlayerShaderChain

/**
 * The device tier a chain belongs to. The four tiers and their chain texts are the mechanics
 * ladder contract ([Mechanics.Ladder]); this module never retypes those strings.
 *
 * @property wire the stable profile id (logs, settings, player chain id).
 */
enum class ShaderProfileId(val wire: String) {
    TIER_1080P("tier-1080p"),
    TIER_1440P("tier-1440p"),
    TIER_2160P("tier-2160p"),
    TIER_6K("tier-6k"),
    ;

    /**
     * The chain text this tier maps, straight from the mechanics contract.
     *
     * A getter, not a constructor argument, so the string can never drift from
     * [Mechanics.Ladder]: the generated contract stays the single source of truth.
     */
    val chainText: String
        get() = when (this) {
            TIER_1080P -> Mechanics.Ladder.chain_1080
            TIER_1440P -> Mechanics.Ladder.chain_1440
            TIER_2160P -> Mechanics.Ladder.chain_2160
            TIER_6K -> Mechanics.Ladder.chain_6k
        }

    /** Whether this tier needs the 6K chain (the 2 GB ceiling lives in :core:compat, not here). */
    val isSixK: Boolean
        get() = this == TIER_6K

    companion object {
        /** The tier for a stable wire id (e.g. a `:core:player` chain id), or null if unknown. */
        fun fromWire(wire: String): ShaderProfileId? = entries.firstOrNull { it.wire == wire }
    }
}

/**
 * One resolved ordered chain for one device tier.
 *
 * @property profile the tier the chain belongs to.
 * @property passes the ordered passes, one per token of [ShaderProfileId.chainText].
 */
data class ShaderChain(
    val profile: ShaderProfileId,
    val passes: List<ShaderPass>,
) {
    /** The mechanics chain text this chain was resolved from. */
    val text: String
        get() = profile.chainText

    /**
     * The identity the `:core:player` [PlayerShaderChain] contract carries, so a Media3 or mpv
     * engine can be driven through `PlayerEngine.setShaderChain` without the player module
     * depending on this one.
     */
    fun toPlayerChain(): PlayerShaderChain = PlayerShaderChain(
        id = profile.wire,
        passes = passes.map { it.id },
    )
}

/**
 * The result of resolving a chain text.
 *
 * [Unknown] is an explicit failure with a reason: the caller decides whether to fall back,
 * but this module never drops a pass silently.
 */
sealed class ShaderChainOutcome {
    /** A chain text that is one of the four mechanics ladder chains and parsed completely. */
    data class Known(val chain: ShaderChain) : ShaderChainOutcome()

    /** A chain text this module cannot implement; [reason] is the sentence a person reads. */
    data class Unknown(val text: String, val reason: String) : ShaderChainOutcome()
}
