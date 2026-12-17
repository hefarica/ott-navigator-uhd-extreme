package com.hfrc.ottnavigator.uhdextreme.player

import com.hfrc.ottnavigator.uhdextreme.compat.DeviceProfile

/**
 * The SurfaceView-compatible handle an engine renders into.
 *
 * It is an interface on purpose: this module is plain Kotlin/JVM and `:app` implements it over
 * the real `SurfaceView` / `SurfaceHolder`. The dimensions are the current surface measurements,
 * not policy ceilings.
 */
interface VideoSurface {
    /** Stable identity for logs and tests. */
    val id: String

    /** Current surface width in pixels. */
    val widthPx: Int

    /** Current surface height in pixels. */
    val heightPx: Int
}

/**
 * One ordered chain of GPU passes applied before a frame is presented.
 *
 * This is only the identity the [PlayerEngine] API carries: the passes themselves, their GLSL
 * sources and the Media3 effect wiring land with the shaders module. [passes] are stable pass ids
 * in execution order.
 *
 * @property id the stable chain id, e.g. [NONE].
 * @property passes the pass ids in execution order.
 */
data class ShaderChain(
    val id: String,
    val passes: List<String> = emptyList(),
) {
    init {
        require(id.isNotBlank()) { "a shader chain needs an id" }
    }

    companion object {
        /** The empty chain: presentation with no shader pass. */
        val NONE: ShaderChain = ShaderChain("none")
    }
}

/**
 * One engine that can decode and present a [MediaSpec].
 *
 * Implementations arrive with the player tasks (Media3 first, libmpv behind the full flavor).
 * This module only fixes the contract: it contains no decoder, no Android type and no player SDK
 * dependency.
 *
 * Errors are reported by throwing from the call. The selector owns the fallback decision, so an
 * engine must never silently switch itself.
 */
interface PlayerEngine {
    /** The stable identity of this engine. */
    val id: EngineId

    /** Attach the render surface. Called before [prepare] and again when the surface is replaced. */
    fun attachTo(surface: VideoSurface)

    /** Prepare [media] against the resolved [profile]. */
    fun prepare(media: MediaSpec, profile: DeviceProfile)

    /** Start or resume playback. */
    fun play()

    /** Pause playback, keeping the prepared media and buffer. */
    fun pause()

    /** Seek to [positionMs] in the source timeline. */
    fun seekTo(positionMs: Long)

    /** Pin the ladder rung; see [PlayerStats.rung]. */
    fun setRung(rung: Int)

    /** Apply [chain], or clear the chain with null. */
    fun setShaderChain(chain: ShaderChain?)

    /** The current counters. Never null; an idle engine reports its initial values. */
    fun stats(): PlayerStats

    /** Release every resource; the engine is unusable afterwards. */
    fun release()
}
