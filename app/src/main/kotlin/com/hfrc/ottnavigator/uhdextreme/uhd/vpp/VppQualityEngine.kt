package com.hfrc.ottnavigator.uhdextreme.uhd.vpp

import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresentationPath

internal enum class VppMode { AUTO, DIRECT, GL, MQF, CRYSTAL }
internal enum class Signal { SDR, HDR, DV, UNKNOWN }

internal data class TrialContext(
    val localMp4: Boolean,
    val oneClearVideoTrack: Boolean,
    val signal: Signal,
    val surfaceUhd: Boolean,
    val path: UhdPresentationPath?,
    val thermalSafe: Boolean,
    val playing: Boolean,
)

internal data class VppDecision(
    val mode: VppMode,
    val reason: String,
    val profile: MqfProfile? = null,
)

/** Orthogonal to UhdPresentationPolicy. Never promotes a lab profile or writes global PQ. */
internal object VppQualityEngine {
    fun signal(mime: String?, codecs: String?, transfer: Signal, hdrMetadata: Boolean): Signal {
        if (mime.equals("video/dolby-vision", true) ||
            codecs.orEmpty().split(',').any {
                it.trim().substringBefore('.').lowercase() in setOf("dvhe", "dvh1", "dva1", "dvav", "dav1")
            }
        ) return Signal.DV
        if (hdrMetadata || transfer == Signal.HDR) return Signal.HDR
        return if (mime?.startsWith("video/") == true) transfer else Signal.UNKNOWN
    }

    fun decide(
        mode: VppMode,
        context: TrialContext,
        mqf: MqfFacts,
        requested: String? = null,
    ): VppDecision {
        fun direct(reason: String) = VppDecision(VppMode.DIRECT, reason)
        if (mode == VppMode.AUTO) return if (context.localMp4) direct("LOCAL_REFERENCE")
            else VppDecision(mode, "UHD_POLICY")
        if (mode == VppMode.CRYSTAL) return if (context.localMp4) direct("LOCAL_REFERENCE")
            else VppDecision(mode, "CHANNEL_REFERENCE")
        if (mode == VppMode.DIRECT) return direct("SPORT_NATIVE")
        if (context.signal != Signal.SDR) return direct("PROTECTED_" + context.signal)
        if (!context.localMp4 || !context.oneClearVideoTrack) return direct("LOCAL_CLEAR_MP4_REQUIRED")
        if (context.path == null || context.path == UhdPresentationPath.TUNNEL) return direct("ROUTE_UNAVAILABLE")
        if (!context.surfaceUhd) return direct("UHD_SURFACE_REQUIRED")
        if (!context.thermalSafe) return direct("THERMAL_GUARD")
        if (!context.playing) return direct("PLAYING_REQUIRED")
        if (mode == VppMode.GL) return VppDecision(mode, "GL_CONTROL")
        if (mqf.status != "AVAILABLE") return direct(mqf.status)
        val profile = mqf.profiles.singleOrNull { it.id == requested && it.id.isNotBlank() }
            ?: return direct("NO_VISIBLE_PROFILE")
        return VppDecision(mode, "STREAM_TRIAL", profile)
    }
}

/** A trial has a finite lease. Missed deadlines, immutable-context changes or drops end it.
 * Framework activity is necessary for MQF but says nothing about HDMI or panel quality. */
internal class TrialGuard(private val mode: VppMode, private val startedMs: Long) {
    private var previouslyActive = false
    private var slowWindows = 0

    fun awaitingFormat(nowMs: Long, absent: Boolean) =
        mode in listOf(VppMode.MQF, VppMode.GL) && absent && nowMs - startedMs in 0L until 5_000L

    fun missingDraws(nowMs: Long, draws: Long?): Boolean =
        mode != VppMode.MQF && nowMs - startedMs >= 5_000L && (draws == null || draws <= 0)

    fun stopReason(
        nowMs: Long,
        eligible: Boolean,
        frameworkActive: Boolean?,
        sample: CadenceSample,
        sourceFps: Float?,
    ): String? {
        val elapsed = nowMs - startedMs
        if (mode != VppMode.CRYSTAL && elapsed !in 0L until 30_000L) return "TRIAL_TIMEOUT"
        if (!eligible) return "CONTEXT_CHANGED"
        if (mode == VppMode.MQF) {
            if (frameworkActive == true) previouslyActive = true
            else if (previouslyActive || elapsed >= 5_000L) return "PROFILE_UNCONFIRMED"
        }
        if ((sample.videoDropped ?: 0) > 0) return "DECODER_DROPS"
        if (elapsed >= 5_000L && (sample.videoFps == null || sample.videoDropped == null)) return "COUNTERS_N_D"
        val target = sourceFps?.takeIf { it.isFinite() && it > 0f }
        if (elapsed >= 5_000L && target == null) return "SOURCE_FPS_N_D"
        if (sample.videoFps != null && target != null && sample.durationMs >= 750L) {
            slowWindows = if (sample.videoFps < target * 0.96) slowWindows + 1 else 0
            if (slowWindows >= 2) return "SLOW_DECODER"
        }
        return null
    }
}
