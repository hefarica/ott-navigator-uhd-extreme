package com.hfrc.ottnavigator.uhdextreme.uhd.vpp

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.exoplayer.ExoPlayer
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresentationPath
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresented
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

/** Player looper owns state. Only the codec ticket and probe results cross threads. */
internal class VppSession(
    private val context: Context,
    private val player: ExoPlayer,
    private val bridge: VppCodecBridge,
) {
    val evidence = VppEvidence()
    private val cadence = PlaybackCadence(context)
    private val comparison = ChannelReference()
    private var preference = VppMode.AUTO
    private var hold: String? = null
    private var channelGuard: TrialGuard? = null
    val crystal get() = decision.mode == VppMode.CRYSTAL
    val edgeFilter get() = crystal || decision.mode == VppMode.GL
    private val debug = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    private var facts = MqfFacts("PENDING")
    private var nodes = emptyMap<String, String>()
    private var releaseListener: (() -> Unit)? = null
    private var frameworkActive: Boolean? = null
    private var expected: Format? = null
    private var guard: TrialGuard? = null
    private var baselineRequired = false
    private var measuredBaseline: Format? = null
    private var profileHash: String? = null
    val ready get() = lab && !trial && !baselineRequired && measuredBaseline != null
    private var run = ""
    private var index = 0
    private var decoder: Any? = null
    private var decision = VppDecision(VppMode.AUTO, "UHD_POLICY")
    private var path: UhdPresentationPath? = null
    private var surface: UhdPresented? = null
    private var closed = false
    private var lastReason = ""
    var lab = false
        private set
    var overlay = false
        private set
    var meter = ""
        private set
    val trial get() = guard != null
    val direct get() = decision.mode == VppMode.DIRECT || decision.mode == VppMode.MQF
    val profiles get() = facts.profiles
    val reason get() = decision.reason
    private val measuring get() = !closed && (lab || overlay || crystal)

    fun channelBypass(path: UhdPresentationPath): String? {
        if (!crystal) return null
        val format = player.videoFormat
        val cause = hold ?: CrystalPolicy.bypass(
            format.vppSignal(), format?.width ?: 0, format?.height ?: 0,
            format?.drmInitData != null, path, thermal(), surface == UhdPresented(3840, 2160),
        )
        if (cause == null) {
            if (channelGuard == null) channelGuard = TrialGuard(VppMode.CRYSTAL, SystemClock.elapsedRealtime())
        } else channelGuard = null
        decision = decision.copy(reason = cause ?: EdgeAwareDenoise.MODEL)
        return cause
    }

    fun holdCurrentChannel(cause: String) {
        hold = cause
        decision = decision.copy(reason = cause)
        channelGuard = null
        lastReason = cause
        resetWindow()
    }

    init {
        Thread({
            val mqf = MqfProbe.read(context)
            val vendor = AmvecmProbe.read()
            Handler(Looper.getMainLooper()).post {
                if (!closed) {
                    facts = mqf
                    nodes = vendor
                }
            }
        }, "vpp-read-only").start()
    }

    fun info(): String = buildString {
        append("Modo ").append(decision.mode).append(" · ").append(decision.reason)
        if (lastReason.isNotBlank()) append("\nÚltimo ensayo · ").append(lastReason)
        append("\nAndroid API ").append(Build.VERSION.SDK_INT).append(" · MQF ").append(facts.status)
        append(" · Perfiles ").append(profiles.size)
        append("\namvecm · Solo lectura · ").append(nodes.values.count { it.toIntOrNull() != null })
            .append("/4 legibles")
        append("\nComposición y calidad final pendientes de medición externa")
        if (facts.keys.isNotEmpty()) append("\n").append(facts.keys.entries.joinToString("\n") { it.key + " · " + it.value })
    }

    fun setMeter(enabled: Boolean) {
        if (overlay == enabled) return
        overlay = enabled
        if (!enabled) comparison.reset(clearReference = true)
        resetWindow()
        playing(player.isPlaying)
    }

    fun playing(playing: Boolean) {
        if (playing && measuring) cadence.start() else {
            cadence.stop()
            comparison.reset()
            channelGuard = null
            measuredBaseline = null
        }
    }

    fun route(newPath: UhdPresentationPath?, width: Int = 0, height: Int = 0) {
        val size = if (width > 0 && height > 0) UhdPresented(width, height) else null
        if (path != newPath || surface != size) {
            path = newPath
            surface = size
            resetWindow()
        }
    }

    fun begin(local: Boolean, reconnect: Boolean = false) {
        clearTrial()
        lab = local
        channelGuard = null
        if (!reconnect) hold = null
        baselineRequired = false
        lastReason = ""
        decision = if (local) VppDecision(VppMode.DIRECT, "LOCAL_REFERENCE")
            else when (preference) {
                VppMode.CRYSTAL -> VppDecision(preference, "CHANNEL_REFERENCE")
                VppMode.DIRECT -> VppDecision(preference, "SPORT_NATIVE")
                else -> VppDecision(VppMode.AUTO, "UHD_POLICY")
            }
        path = null
        surface = null
        cadence.stop()
        resetWindow()
    }

    fun close() {
        closed = true
        begin(false)
    }

    private fun resetWindow() {
        run = UUID.randomUUID().toString()
        index = 0
        cadence.reset()
        decoder = null
        measuredBaseline = null
        comparison.reset()
        meter = ""
    }

    private fun clearTrial() {
        releaseListener?.invoke()
        releaseListener = null
        bridge.cancel()
        guard = null
        expected = null
        profileHash = null
        frameworkActive = null
    }

    private fun thermal(): Int? = if (Build.VERSION.SDK_INT < 29) null else try {
        context.getSystemService(PowerManager::class.java)?.currentThermalStatus?.takeIf { it in 0..6 }
    } catch (_: RuntimeException) {
        null
    }

    private fun environment(format: Format?, heat: Int?): TrialContext {
        val tracks = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
        val single = tracks.singleOrNull()
        return TrialContext(
            lab, single != null && single.length == 1 && single.isTrackSelected(0) &&
                single.getTrackFormat(0).drmInitData == null && format?.drmInitData == null &&
                format?.containerMimeType == "video/mp4" && player.isCurrentMediaItemSeekable &&
                !player.isCurrentMediaItemLive && player.playbackParameters.speed == 1f,
            format.vppSignal(), surface == UhdPresented(3840, 2160), path,
            heat != null && heat <= PowerManager.THERMAL_STATUS_LIGHT, player.isPlaying,
        )
    }

    /** Enter trials only from the measured native baseline. Returns true to recreate the codec. */
    fun select(mode: VppMode, profileId: String?, effects: Int?): Boolean {
        if (trial) return restore("USER_STOP")
        val format = player.videoFormat
        val next = VppQualityEngine.decide(mode, environment(format, thermal()), facts, profileId)
        if (next.mode == VppMode.GL || next.mode == VppMode.MQF) {
            if (!direct || effects != 0 || !ready || format == null || measuredBaseline != format) {
                lastReason = "DIRECT_BASELINE_REQUIRED"
                return false
            }
            if (next.profile != null) {
                frameworkActive = null
                releaseListener = MqfProbe.observe(context, next.profile.id) {
                    if (!baselineRequired || bridge.state == "DEFAULT_CODEC") frameworkActive = it
                }
                if (releaseListener == null) {
                    lastReason = "OBSERVER_UNAVAILABLE"
                    return false
                }
                profileHash = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(next.profile.id.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
                bridge.arm(format, next.profile.id)
            }
            expected = format
            guard = TrialGuard(next.mode, SystemClock.elapsedRealtime())
        }
        if (!lab) preference = next.mode
        channelGuard = null
        hold = null
        decision = next
        playing(player.isPlaying)
        lastReason = ""
        resetWindow()
        return decision.mode == VppMode.MQF
    }

    fun restore(cause: String): Boolean {
        val mqf = decision.mode == VppMode.MQF
        lastReason = cause
        Log.i("UHDVPP", "end=" + cause + " runId=" + run)
        decision = VppDecision(VppMode.DIRECT, "RETURN_NATIVE")
        guard = null
        expected = null
        bridge.cancel()
        frameworkActive = null
        baselineRequired = mqf
        profileHash = null
        resetWindow()
        return mqf
    }

    /** Returns a reason to abort a trial. Never calls back into player mutation from a listener. */
    fun tick(effects: Int?, estimateBps: Long, rssMb: Number?, rung: Int, filterFrames: Long?, slot: VideoSlot?): String? {
        if (!measuring) return null
        val counters = player.videoDecoderCounters
        if (decoder !== counters) {
            cadence.reset()
            measuredBaseline = null
            decoder = counters
        }
        counters?.ensureUpdated()
        val sample = cadence.sample(counters?.renderedOutputBufferCount, counters?.droppedBufferCount)
        val format = player.videoFormat
        val signal = format.vppSignal()
        val heat = thermal()
        val now = SystemClock.elapsedRealtime()
        val codec = bridge.state
        val active = frameworkActive
        if (baselineRequired && slot == VideoSlot.DIRECT && codec == "DEFAULT_CODEC" && active == false && player.isPlaying &&
            effects == 0 && sample.videoFps != null && sample.videoFps > 0
        ) {
            baselineRequired = false
            releaseListener?.invoke()
            releaseListener = null
            frameworkActive = null
            lastReason += " · DEFAULT_CODEC_OBSERVED"
        }
        if (lab && decision.mode == VppMode.DIRECT) {
            val target = format?.frameRate?.takeIf { it.isFinite() && it > 0f }
            measuredBaseline = format?.takeIf {
                !baselineRequired && slot == VideoSlot.DIRECT && player.isPlaying && effects == 0 && signal == Signal.SDR &&
                    sample.durationMs >= 750 && sample.videoDropped == 0 && target != null &&
                    (sample.videoFps ?: 0.0) >= target * 0.96 && surface == UhdPresented(3840, 2160) &&
                    heat != null && heat <= PowerManager.THERMAL_STATUS_LIGHT
            }
        }
        val size = surface
        val route = path
        val source = format?.takeIf { it.width > 0 && it.height > 0 }?.let { "${it.width}x${it.height}" }
        val shown = size?.let { "${it.width}x${it.height}" }
        comparison.add(source, format?.frameRate, sample, !lab && shown == "3840x2160" &&
            player.isPlaying && effects == 0 && route != null && format?.colorInfo?.colorTransfer == C.COLOR_TRANSFER_HLG)
        val reference = comparison.reference
        val current = comparison.latest
        val channelStop = channelGuard?.takeIf { player.isPlaying }?.let { monitor ->
            val bypass = CrystalPolicy.bypass(signal, format?.width ?: 0, format?.height ?: 0,
                format?.drmInitData != null, route, heat, shown == "3840x2160")
            when {
                bypass != null -> bypass
                effects == null || effects == 0 -> "GL_UNAVAILABLE"
                monitor.missingDraws(now, filterFrames) -> "GL_UNCONFIRMED"
                current != null && current.frameDeficit > 2.0 -> "CHANNEL_CADENCE"
                else -> monitor.stopReason(now, true, null, sample, format?.frameRate)
            }
        }
        val stop = channelStop ?: guard?.let {
            val inputs = environment(format, heat)
            when {
                decision.mode == VppMode.GL && (effects == null || effects == 0) -> "GL_NOT_SUBMITTED"
                it.missingDraws(now, filterFrames) -> "GL_UNCONFIRMED"
                decision.mode == VppMode.MQF && codec !in listOf("ARMED", "CONFIGURED") -> "CODEC_REFUSED"
                decision.mode == VppMode.MQF && effects != 0 -> "GL_CONFLICT"
                it.awaitingFormat(now, format == null) -> null
                else -> it.stopReason(
                    now, format == expected && inputs.surfaceUhd && inputs.thermalSafe &&
                        inputs.oneClearVideoTrack && inputs.signal == Signal.SDR &&
                        path != UhdPresentationPath.TUNNEL && path != null,
                    if (codec == "CONFIGURED") active else null, sample, format?.frameRate,
                )
            }
        }
        val marks = ++index
        val json = JSONObject()
            .fact("runId", run).fact("sample", marks).fact("elapsedMs", now)
            .fact("lab", lab).fact("profileIdSha256", profileHash)
            .fact("mode", decision.mode.name).fact("reason", decision.reason)
            .fact("stopReason", stop).fact("lastTrial", lastReason).fact("playing", player.isPlaying)
            .fact("source_size", source).fact("presented_size", shown).fact("presentation_path", route?.name)
            .fact("mime", format?.sampleMimeType).fact("color", signal.name).fact("thermal", heat?.toString())
            .fact("transfer", format?.colorInfo?.colorTransfer?.takeIf { it > 0 })
            .fact("colorSpace", format?.colorInfo?.colorSpace?.takeIf { it > 0 })
            .fact("colorRange", format?.colorInfo?.colorRange?.takeIf { it > 0 })
            .fact("audioMime", player.audioFormat?.sampleMimeType).fact("rssMb", rssMb)
            .fact("bufferMs", player.totalBufferedDuration.takeIf { it >= 0 }).fact("rung", rung)
            .fact("networkEstimateBps", estimateBps.takeIf { it > 0 })
            .fact("averageVideoBps", format?.averageBitrate?.takeIf { it > 0 })
            .fact("peakVideoBps", format?.peakBitrate?.takeIf { it > 0 })
            .fact("modelId", ChannelReference.MODEL_ID).fact("modelLayerHz", ChannelReference.MODEL_HZ)
            .fact("modelDecoderDrops", ChannelReference.MODEL_DROPS).fact("windowOnPace", current?.onPace)
            .fact("sourceFps", format?.frameRate?.takeIf { it.isFinite() && it > 0 })
            .fact("referenceUhdDecoderFps", reference?.fps).fact("windowDecoderFps", current?.fps)
            .fact("windowDrops", current?.drops).fact("windowSourceRateRatio", current?.rate)
            .fact("filterRequested", if (edgeFilter && effects != null && effects > 0) EdgeAwareDenoise.MODEL else null)
            .fact("filterDraws", filterFrames)
            .fact("videoSlot", slot?.name)
            .fact("effects", effects).fact("overlay", overlay)
            .fact("durationMs", sample.durationMs).fact("uiFrames", sample.uiFrames)
            .fact("uiP95Ms", sample.uiP95Ms).fact("uiMissed", sample.uiMissed)
            .fact("refreshHz", sample.refreshHz).fact("videoRendered", sample.videoRendered)
            .fact("videoDropped", sample.videoDropped).fact("videoFps", sample.videoFps)
            .fact("gpuNs", null).fact("hwc", null).fact("visualVerified", null)
            .fact("mqf", facts.status).fact("codecState", codec).fact("frameworkActive", active)
            .fact("returnUnconfirmed", baselineRequired).fact("amvecm", JSONObject(nodes))
        if (marks == 1 || marks == 5) evidence.append(JSONObject().fact("runId", run).fact("keys", JSONObject(facts.keys)).toString())
        val line = json.toString()
        Log.i("UHDVPP", line)
        evidence.append(line)
        if (size != null && route != null && (marks == 1 || stop != null || marks % 10 == 0)) {
            evidence.append(evidence.receipt(debug, run, marks, route, size, decision, sample.videoDropped))
        }
        fun metric(value: Double?) = value?.let { String.format(Locale.ROOT, "%.1f", it) } ?: "N/D"
        meter = "${decision.mode}  ·  ${source ?: "N/D"} → ${shown ?: "N/D"}  ·  $signal\n" +
            "Vídeo ${metric(sample.videoFps)} fps  ·  Descartes ${sample.videoDropped ?: "N/D"}  ·  " +
            "UI P95 ${metric(sample.uiP95Ms)} ms\n" +
            "MQF ${facts.status}  ·  " + (if (baselineRequired) "Retorno pendiente" else stop ?: lastReason.ifBlank { reason })
        if (!lab) meter += "\nModelo 4K HLG ${ChannelReference.MODEL_HZ} Hz  ·  " +
            "Ritmo 10 s ${metric(current?.rate?.times(100))}%  ·  Descartes ${current?.drops ?: "N/D"}"
        return stop
    }
}
