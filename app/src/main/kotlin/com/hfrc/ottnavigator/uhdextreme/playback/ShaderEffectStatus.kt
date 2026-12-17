package com.hfrc.ottnavigator.uhdextreme.playback

/** What the playback shader integration is doing right now. */
enum class ShaderMode {
    /** No effects are set on the player (released/cleared). */
    CLEARED,

    /** The player is deliberately running without effects (unsupported GPU, no size yet, ...). */
    HOLD_NATIVE,

    /** The ordered effect chain is installed on the real player. */
    ACTIVE,
}

/**
 * The observable state of the shader integration, logged as `UHDGLES` and exposed by
 * [PlaybackController.shaderStatus].
 *
 * @property mode current mode.
 * @property chainId stable chain/tier id when one was selected (e.g. `tier-1080p`).
 * @property effects how many Media3 effects are installed (0 unless [ShaderMode.ACTIVE]).
 * @property passthroughPasses passes represented by a marker instead of a GL effect.
 * @property reason the sentence a person reads: why it is held, or the selection reason.
 */
data class ShaderEffectStatus(
    val mode: ShaderMode,
    val chainId: String? = null,
    val effects: Int = 0,
    val passthroughPasses: List<String> = emptyList(),
    val reason: String? = null,
    val canvasWidth: Int = 0,
    val canvasHeight: Int = 0,
    val activeWidth: Int = 0,
    val activeHeight: Int = 0,
    val pillarboxPx: Int = 0,
)
