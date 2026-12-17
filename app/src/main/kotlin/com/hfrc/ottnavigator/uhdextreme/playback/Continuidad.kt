package com.hfrc.ottnavigator.uhdextreme.playback

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * One instance per player, sampled on its application thread (normally once a second).
 * Caller excludes startup, pause, ads, detached surfaces and handoff. Call reset() on
 * seeks, decoder replacement and pauses that might start and end between two samples.
 *
 * Counters belong to the decoders. Neither the physical display nor the loudspeaker
 * can be observed here. This monitor never writes to the player or its transport.
 */
internal class Continuidad {
    enum class State {
        EXCLUDED, NO_DATA, BASELINE, DISCONTINUITY, PROGRESS, OBSERVING,
        POSITION_HELD, VIDEO_HELD, AUDIO_HELD, STALL
    }

    enum class Cadence { UNKNOWN, INTEGER, FRACTIONAL, PANEL_SLOWER }

    class Reading(
        val state: State,
        val elapsedMs: Long = 0L,
        val positionDeltaMs: Long? = null,
        val videoDelta: Int? = null,
        val audioDelta: Int? = null,
        val dropsDelta: Int? = null,
        val stallMs: Long = 0L,
        val sourceFps: Float? = null,
        val panelHz: Float? = null,
        val speed: Float? = null,
        val cadence: Cadence = Cadence.UNKNOWN,
        val idealOver30Permille: Int? = null,
        val idealP95Us: Int? = null
    ) {
        /** Confirmed lack of progress, not a diagnosis of the underlying cause. */
        val confirmedStall: Boolean get() = state == State.STALL

        fun logLine(): String =
            "state=$state dtMs=$elapsedMs posDeltaMs=${positionDeltaMs ?: "N_D"}" +
            " videoDelta=${videoDelta ?: "N_D"} audioDelta=${audioDelta ?: "N_D"}" +
            " dropsDelta=${dropsDelta ?: "N_D"} stallMs=$stallMs" +
            " fps=${sourceFps ?: "N_D"} hz=${panelHz ?: "N_D"} speed=${speed ?: "N_D"}" +
            " cadence=$cadence idealOver30Permille=${idealOver30Permille ?: "N_D"}" +
            " idealP95Us=${idealP95Us ?: "N_D"} avSyncMs=N_D"
    }

    private var epoch = -1L
    private var lastMs = -1L
    private var lastPos = 0L
    private var lastVideo = 0
    private var lastAudio = -1
    private var lastDrops = -1
    private var lastSpeed = 1f

    // At least two consecutive intervals are needed, including on a delayed callback.
    private class Still {
        var ms = 0L
            private set
        private var intervals = 0

        fun update(held: Boolean, dt: Long): Boolean {
            if (!held) {
                ms = 0L
                intervals = 0
                return false
            }
            ms += dt
            if (intervals < 2) intervals++
            return intervals >= 2 && ms >= 1_600L
        }
    }

    private val position = Still()
    private val video = Still()
    private val audio = Still()
    private val stopped = Still()

    fun reset() {
        lastMs = -1L
        position.update(false, 0L)
        video.update(false, 0L)
        audio.update(false, 0L)
        stopped.update(false, 0L)
    }

    fun sample(
        nowMs: Long, generation: Long, eligible: Boolean, positionMs: Long,
        videoFrames: Int, audioFrames: Int, droppedFrames: Int,
        sourceFps: Float, panelHz: Float, speed: Float = 1f
    ): Reading {
        if (!eligible || nowMs < 0 || generation < 0 || positionMs < 0 ||
            videoFrames <= 0 || !speed.isFinite() || speed <= 0f
        ) {
            reset()
            return Reading(if (!eligible) State.EXCLUDED else State.NO_DATA)
        }

        val first = lastMs < 0 || generation != epoch
        val dt = nowMs - lastMs
        val dp = positionMs - lastPos
        val dv = videoFrames - lastVideo
        val hasAudio = audioFrames >= 0 && lastAudio >= 0
        val hasDrops = droppedFrames >= 0 && lastDrops >= 0
        val da = if (hasAudio) audioFrames - lastAudio else null
        val dd = if (hasDrops) droppedFrames - lastDrops else null
        // Short seeks must be signalled by the listener. This also rejects unannounced
        // jumps and scheduler gaps instead of assigning their elapsed time to a freeze.
        val boundary = first || dt !in 1L..2_500L || speed != lastSpeed ||
            dp < 0 || dp > dt * speed.toDouble() + 500.0 ||
            dv < 0 || (da != null && da < 0) || (dd != null && dd < 0)
        epoch = generation
        lastPos = positionMs
        lastVideo = videoFrames
        lastAudio = audioFrames
        lastDrops = droppedFrames
        lastSpeed = speed
        if (boundary) {
            reset()
            lastMs = nowMs
            return Reading(if (first) State.BASELINE else State.DISCONTINUITY)
        }
        lastMs = nowMs

        val posStill = position.update(dp == 0L, dt)
        val videoStill = video.update(dv == 0, dt)
        val audioStill = audio.update(da == 0 && audioFrames > 0, dt)
        // Advancing audio or freshly dropped buffers indicate ongoing decoding.
        // Do not turn a renderer-only symptom into a transport recovery signal.
        val stall = stopped.update(dp == 0L && dv == 0 && (da ?: 0) == 0 && (dd ?: 0) == 0, dt)
        val state = when {
            stall -> State.STALL
            videoStill -> State.VIDEO_HELD
            posStill -> State.POSITION_HELD
            audioStill -> State.AUDIO_HELD
            dp > 0L && dv > 0 -> State.PROGRESS
            else -> State.OBSERVING
        }

        // Ideal VSync quantisation only. Never derive losses from frame rate, decoder
        // throughput, late intervals or a requested display mode.
        val fps = sourceFps.takeIf { it in 1f..240f }
        val hz = panelHz.takeIf { it in 1f..480f }
        var cadence = Cadence.UNKNOWN
        var over30: Int? = null
        var p95: Int? = null
        if (fps != null && hz != null) {
            val ratio = hz.toDouble() / (fps.toDouble() * speed)
            if (ratio < 0.9999) {
                cadence = Cadence.PANEL_SLOWER
            } else if (ratio <= 1_000.0) {
                val nearest = ratio.roundToInt()
                val integral = abs(ratio - nearest) <= 0.0001
                val low = if (integral) nearest else ratio.toInt()
                val fraction = if (integral) 0.0 else ratio - low
                cadence = if (integral) Cadence.INTEGER else Cadence.FRACTIONAL
                val tickUs = 1_000_000.0 / hz
                over30 = when {
                    low * tickUs > 30_000 -> 1000
                    (low + 1) * tickUs > 30_000 -> (fraction * 1000).roundToInt()
                    else -> 0
                }
                p95 = ((if (fraction > 0.05) low + 1 else low) * tickUs).roundToInt()
            }
        }
        return Reading(state, dt, dp, dv, da, dd, stopped.ms, fps, hz, speed, cadence, over30, p95)
    }
}
