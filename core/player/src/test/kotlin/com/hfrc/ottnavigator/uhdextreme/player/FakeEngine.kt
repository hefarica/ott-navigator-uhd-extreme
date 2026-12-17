package com.hfrc.ottnavigator.uhdextreme.player

import com.hfrc.ottnavigator.uhdextreme.compat.DeviceProfile
import com.hfrc.ottnavigator.uhdextreme.compat.ThermalStatus

/**
 * A [PlayerEngine] that records every call, so the contract can be exercised without a decoder.
 *
 * It is the template a real engine's test suite starts from: the engine contract has no Android
 * type, so this fake lives in plain Kotlin/JVM.
 */
class FakeEngine(
    override val id: EngineId,
    private val reportedStats: PlayerStats? = null,
) : PlayerEngine {

    val calls: MutableList<String> = mutableListOf()

    var lastSurface: VideoSurface? = null
        private set

    var lastMedia: MediaSpec? = null
        private set

    var lastProfile: DeviceProfile? = null
        private set

    var lastSeekPositionMs: Long? = null
        private set

    var lastRung: Int? = null
        private set

    var lastShaderChain: ShaderChain? = null
        private set

    var released: Boolean = false
        private set

    override fun attachTo(surface: VideoSurface) {
        calls += "attachTo"
        lastSurface = surface
    }

    override fun prepare(media: MediaSpec, profile: DeviceProfile) {
        calls += "prepare"
        lastMedia = media
        lastProfile = profile
    }

    override fun play() {
        calls += "play"
    }

    override fun pause() {
        calls += "pause"
    }

    override fun seekTo(positionMs: Long) {
        calls += "seekTo"
        lastSeekPositionMs = positionMs
    }

    override fun setRung(rung: Int) {
        calls += "setRung"
        lastRung = rung
    }

    override fun setShaderChain(chain: ShaderChain?) {
        calls += "setShaderChain"
        lastShaderChain = chain
    }

    override fun stats(): PlayerStats =
        reportedStats ?: PlayerStats(
            droppedFrames = 0L,
            bufferMs = 0L,
            rung = 0,
            codecMime = null,
            thermalStatus = ThermalStatus.NONE,
            playerState = PlayerState.IDLE,
        )

    override fun release() {
        calls += "release"
        released = true
    }
}
