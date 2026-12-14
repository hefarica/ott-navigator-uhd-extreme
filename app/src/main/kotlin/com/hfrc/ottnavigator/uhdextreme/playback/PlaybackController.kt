package com.hfrc.ottnavigator.uhdextreme.playback

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.media.AudioFormat
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import com.hfrc.ottnavigator.uhdextreme.uhd.vpp.MqfProfile
import com.hfrc.ottnavigator.uhdextreme.uhd.vpp.Signal
import com.hfrc.ottnavigator.uhdextreme.uhd.vpp.VppCodecBridge
import com.hfrc.ottnavigator.uhdextreme.uhd.vpp.VppMode
import com.hfrc.ottnavigator.uhdextreme.uhd.vpp.VppSession
import com.hfrc.ottnavigator.uhdextreme.uhd.vpp.VppVideoRenderer
import com.hfrc.ottnavigator.uhdextreme.uhd.vpp.VppVideoRoute
import com.hfrc.ottnavigator.uhdextreme.uhd.vpp.VideoSlot
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.video.VideoRendererEventListener
import com.hfrc.ottnavigator.uhdextreme.uhd.vpp.vppSignal
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.C
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioCapabilities
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.hfrc.ottnavigator.uhdextreme.compat.AudioEncoding
import com.hfrc.ottnavigator.uhdextreme.AppGraph
import com.hfrc.ottnavigator.uhdextreme.compat.DeviceProfile
import com.hfrc.ottnavigator.uhdextreme.compat.ThermalStatus
import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics
import com.hfrc.ottnavigator.uhdextreme.module.shaders.GlesSupportCheck
import com.hfrc.ottnavigator.uhdextreme.module.shaders.VideoEffectsSink
import com.hfrc.ottnavigator.uhdextreme.player.ShaderChain as PlayerShaderChain
import com.hfrc.ottnavigator.uhdextreme.playback.net.ForbiddenUrlResolver
import com.hfrc.ottnavigator.uhdextreme.playback.net.HttpRetryPolicy
import com.hfrc.ottnavigator.uhdextreme.playback.net.NotFoundUrlResolver
import com.hfrc.ottnavigator.uhdextreme.playback.net.ResilientDataSource
import com.hfrc.ottnavigator.uhdextreme.playback.net.ResilientHttpEngine
import com.hfrc.ottnavigator.uhdextreme.playback.net.SingleConnectionLimiter
import com.hfrc.ottnavigator.uhdextreme.playback.net.UrlResilienceHooks
import com.hfrc.ottnavigator.uhdextreme.player.PlayerState
import com.hfrc.ottnavigator.uhdextreme.player.StreamFormat
import com.hfrc.ottnavigator.uhdextreme.qoe.Media3PlayerQoeListener
import com.hfrc.ottnavigator.uhdextreme.qoe.QoeErrorTaxonomy
import com.hfrc.ottnavigator.uhdextreme.qoe.QoePlayerObserver
import com.hfrc.ottnavigator.uhdextreme.uhd.capability.RelevantGlExtensions
import com.hfrc.ottnavigator.uhdextreme.uhd.capability.UhdCapabilityProbe
import com.hfrc.ottnavigator.uhdextreme.uhd.capability.valueOrNull
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPolicyInput
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresentationPolicy
import com.hfrc.ottnavigator.uhdextreme.util.AndroidStats

/**
 * The Media3 playback controller for the compatibility slice.
 *
 * It owns exactly one [ExoPlayer] instance: one video decoder, one audio renderer, one surface.
 * That construction is the `maxDecoderInstances = 1` correction on the quirk boxes; there is no
 * multiview player pool in this slice.
 *
 * LAW points encoded here (each is grep-provable):
 * - no `KEY_OPERATING_RATE` is ever set: the controller does not touch MediaCodec/MediaFormat;
 * - tunneled playback is off by default; only the opt-in hidden verification setting
 *   `uhd_tunneling` requests it through the public
 *   `DefaultTrackSelector.Parameters.Builder.setTunnelingEnabled(true)` (no renderer reflection);
 * - audio passthrough is built only from the probe-announced encodings; PCM decoding and a
 *   `DefaultAudioSink` are always configured, but bitstream encodings are added only when the
 *   profile announced them;
 * - the buffer plan is an explicit positive byte count from [BudgetPolicy], never `-1`;
 * - `UHDSTATS {json}` is emitted once per second while a session is active.
 */
class PlaybackController(
    private val context: Context,
    private val profile: DeviceProfile,
    private val announcedPassthrough: Set<AudioEncoding>,
    private val onSnapshot: (PlaybackSnapshot) -> Unit,
    /**
     * Optional QoE observer (null = QoE fully disabled). It only enqueues into the non-blocking
     * dispatcher; no QoE failure can surface as a player error.
     */
    private val qoe: QoePlayerObserver? = null,
    /** Panel `max_connections` (G3 observed 1): playback HTTP is serialized through one slot. */
    private val maxConnections: Int = 1,
    /** Optional 403 URL/token rotation hook. Null = fail explicitly, never guess a URL. */
    private val forbiddenUrlResolver: ForbiddenUrlResolver? = null,
    /** Optional 404 re-resolve hook. Null = fail explicitly. */
    private val notFoundUrlResolver: NotFoundUrlResolver? = null,
    /** Configured external-playlist headers (Authorization/Referer/...). Read per attempt. */
    private val externalHeaders: () -> Map<String, String> = { emptyMap() },
    /** Optional token refresher; invoked on 401/403 before one retry with the same URL. */
    private val externalTokenRefresh: (() -> Boolean)? = null,
    /**
     * Persisted `buffer_seconds` (30/60/90). Only a persisted value is read: a missing/invalid
     * setting keeps the pre-setting plan. Null is the default test/injection path.
     */
    private val persistedBufferSeconds: () -> Int? = {
        runCatching {
            PlaybackBufferPlan.parsePersistedSeconds(AppGraph.settingsStore.readAll()["buffer_seconds"])
        }.getOrNull()
    },
) {

    private val mainHandler = Handler(Looper.getMainLooper())

    private val presets: List<QualityPreset> = QualityPresets.forProfile(profile)

    private var channels: List<TestChannel> = FixtureChannels.fixture30()
    private var zap = ZapModel(channels, presets)
    private var directEntry = DirectEntry(zap.directEntryDigits)

    private val governor = ThermalGovernor(profile.thermal, presets.size)
    private var thermal: ThermalStatus = ThermalStatus.NONE

    private var active = false
    private var testMode = false
    private var released = false
    private var renderedFirstFrame = false
    private var droppedFrameCount = 0L
    private var lastStatsLine = ""
    private var lastSwitch = ""
    private var errorMessage: String? = null
    private var retryCount = 0
    private var liveReloads = 0
    private var endedRetries = 0
    private var playingSinceMs = 0L
    private var sourceEpoch = 0L
    private val cadence = AdaptiveCadence()
    private var providerFps: Double? = null
    private var cadenceDrops = -1L
    private var currentUrl: String? = null
    private var currentFormat: StreamFormat = StreamFormat.UNKNOWN
    private var currentChannel: TestChannel? = null
    private var sourceWidth = 0
    private var sourceHeight = 0
    private var surfaceWidth = 0
    private var surfaceHeight = 0
    private var maxTextureSize: Int? = null
    private var fbo4kSupported: Boolean? = null

    private val connectionLimiter = SingleConnectionLimiter(maxConnections)
    private val resilienceHooks = UrlResilienceHooks(
        onForbidden = forbiddenUrlResolver ?: externalTokenRefresh?.let { refresh ->
            ForbiddenUrlResolver { currentUrl, _ ->
                if (refresh()) currentUrl else null
            }
        },
        onNotFound = notFoundUrlResolver,
    )

    /**
     * Playback HTTP goes through the resilient engine: classification of 403/404/4xx/5xx/timeout,
     * backoff+jitter from Mechanics, URL hooks and the shared single-connection permit.
     */
    private val resilientDataSourceFactory: DataSource.Factory = ResilientDataSource.Factory {
        ResilientHttpEngine(
            policy = HttpRetryPolicy(),
            hooks = resilienceHooks,
            limiter = connectionLimiter,
            headersProvider = externalHeaders,
        )
    }

    private val dataSourceFactory: DataSource.Factory =
        DefaultDataSource.Factory(context, resilientDataSourceFactory)

    /**
     * ABR: the hls.js dual-EWMA meter is passed to ExoPlayer, and the Media3
     * `AdaptiveTrackSelection` factory receives the conservative thresholds (95% bandwidth
     * fraction, 10 s upgrade delay, 25 s downgrade delay). The exact hls.js
     * `abrBandWidthUpFactor=0.7` has no 1:1 Media3 switch; see docs/ABR_CALIBRATION.md.
     */
    private val abrPlan: AbrPlan = AbrCalibration.plan()

    /**
     * Tunnelling is opt-in through a hidden verification global only. It is applied with the
     * public `setTunnelingEnabled` parameter; the renderer is never touched by reflection.
     */
    private val tunnelHookEnabled: Boolean = try {
        TunnelPolicy.isRequested(
            Settings.Global.getString(context.contentResolver, TunnelPolicy.SETTING),
        )
    } catch (t: Throwable) {
        false
    }

    private val trackSelector = object : DefaultTrackSelector(
        context,
        AdaptiveTrackSelection.Factory(
            AbrCalibration.MIN_DURATION_FOR_QUALITY_INCREASE_MS,
            AbrCalibration.MAX_DURATION_FOR_QUALITY_DECREASE_MS,
            AdaptiveTrackSelection.DEFAULT_MIN_DURATION_TO_RETAIN_AFTER_DISCARD_MS,
            AbrCalibration.BANDWIDTH_FRACTION,
        ),
    ) {
        fun remapVideo() = invalidate()
        init {
            if (tunnelHookEnabled) setParameters(buildUponParameters().setTunnelingEnabled(true).build())
        }
    }

    /**
     * Serializes source and quality switches on the main thread; rapid zaps coalesce to the latest
     * request, so two ExoPlayer mutations (and two connections) are never in flight together.
     */
    private val switchQueue = SerialSwitchQueue { runnable -> mainHandler.post(runnable) }

    private val profileBridge = VppCodecBridge()
    private val videoRoute = VppVideoRoute { trackSelector.remapVideo() }
    val exoPlayer: ExoPlayer = ExoPlayer.Builder(context,
        ProbeRenderersFactory(context, announcedPassthrough, profileBridge, videoRoute))
        .setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS)
        .setBandwidthMeter(abrPlan.meter)
        .setTrackSelector(trackSelector)
        .setLoadControl(buildLoadControl())
        .setWakeMode(WAKE_MODE)
        .setHandleAudioBecomingNoisy(true)
        .build()

    /**
     * The GPU shader chain on the real player. `setVideoEffects` is fed only from the
     * main-thread callbacks below (profile/video-size); every refusal is a hold_native.
     */
    private val shaderEffects = PlaybackShaderController(
        sink = VideoEffectsSink { effects -> exoPlayer.setVideoEffects(effects) },
        supportProvider = { GlesSupportCheck.from(context) },
        log = { line -> Log.i(TAG_GLES, line) },
    )

    private val vpp = VppSession(context.applicationContext, exoPlayer, profileBridge)

    private val statsRunnable = object : Runnable {
        override fun run() {
            if (released) return
            emitStats()
            publish()
            mainHandler.postDelayed(this, STATS_INTERVAL_MS)
        }
    }

    private val thermalRunnable = object : Runnable {
        override fun run() {
            if (released) return
            thermal = sampleThermal()
            val tick = governor.onTick(SystemClock.elapsedRealtime(), thermal)
            if (tick.changed) {
                applyPreset(tick.rung)
                lastSwitch = "thermal " + (tick.reason ?: "step") + " rung=" + tick.rung
                Log.i(TAG_SWITCH, "switch result=thermal rung=" + tick.rung + " reason=" + (tick.reason ?: "step"))
            }
            publish()
            mainHandler.postDelayed(this, THERMAL_INTERVAL_MS)
        }
    }

    init {
        // Device-visible ABR evidence: no URL/credential, only the calibration in force.
        Log.i(
            "UHDABR",
            "meter=dual-ewma fast=3s slow=9s default=500000 bandwidthFraction=0.95 " +
                "minIncreaseMs=10000 maxDecreaseMs=25000",
        )
        Thread {
            try {
                val report = UhdCapabilityProbe.android(context).probe()
                val measured = report.maxTextureSize.valueOrNull()
                Log.i(
                    "UHDCAP",
                    "maxTextureSize=" + (measured?.toString() ?: "N_D") +
                        " fact=" + report.maxTextureSize +
                        " fbo4kSupported=" + report.fbo4kSupported +
                        " fbo4kPreferred=" + (report.fbo4kPreferred ?: "N_D") +
                        " viewport=" + (report.maxViewportDims.valueOrNull()?.joinToString("x") ?: "N_D") +
                        " glVersion=" + (report.glVersion ?: "N_D") +
                        " colorBufferFloat=" + (
                            report.relevantExtensions.valueOrNull()
                                ?.get(RelevantGlExtensions.FLOAT_COLOR_BUFFER)
                                ?: "N_D"
                            ) +
                        " glExtensions=" + (report.glExtensions.valueOrNull()?.size ?: "N_D"),
                )
                report.fbo4k.valueOrNull()?.forEach { check ->
                    Log.i(
                        "UHDCAP",
                        "fbo4k " + check.label +
                            " internal=0x" + Integer.toHexString(check.internalFormat) +
                            " format=0x" + Integer.toHexString(check.format) +
                            " type=0x" + Integer.toHexString(check.type) +
                            " status=0x" + Integer.toHexString(check.status) +
                            " complete=" + check.complete,
                    )
                }
                mainHandler.post {
                    if (released) return@post
                    maxTextureSize = measured
                    fbo4kSupported = report.fbo4kSupported
                    applyTunnelRoute()
                    publish()
                }
            } catch (t: Throwable) {
                Log.i("UHDCAP", "maxTextureSize=N_D probeFailure=" + t.javaClass.simpleName)
            }
        }.apply { name = "uhd-capability-probe" }.start()
        exoPlayer.setVideoFrameMetadataListener { ptsUs, _, format, _ ->
            cadence.onFrame(ptsUs, SystemClock.elapsedRealtime(), format)
        }
        exoPlayer.addListener(object : Player.Listener {
            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                cadence.reset()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_BUFFERING && renderedFirstFrame &&
                    vpp.crystal && shaderEffects.filterStarted
                ) {
                    vpp.holdCurrentChannel("REBUFFER")
                    shaderEffects.useNative("REBUFFER")
                }
                if (playbackState == Player.STATE_ENDED) handleLiveEnded()
                publish()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) cadence.reset()
                vpp.playing(isPlaying)
                if (isPlaying) {
                    playingSinceMs = SystemClock.elapsedRealtime()
                    syncSourceFromFormat()
                    applyTunnelRoute()
                }
                publish()
            }

            override fun onTracksChanged(tracks: Tracks) {
                if (videoRoute.edgeRequested && exoPlayer.videoFormat == null) return
                syncSourceFromFormat()
                applyTunnelRoute()
                publish()
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                // The departing renderer posts UNKNOWN while the new one starts.
                if (videoRoute.edgeRequested && (videoSize.width <= 0 || videoSize.height <= 0)) return
                if (videoRoute.edgeRequested) {
                    // GL output can already be UHD. Plan from the decoder input only.
                    syncSourceFromFormat()
                    applyTunnelRoute()
                    publish()
                    return
                }
                sourceWidth = videoSize.width
                sourceHeight = videoSize.height
                // The SR passes need the decoded video size; the policy also needs the real
                // surface size, which arrives through onSurfaceSizeChanged.
                shaderEffects.rememberGeometry(
                    videoSize.width,
                    videoSize.height,
                    videoSize.pixelWidthHeightRatio,
                )
                applyTunnelRoute()
                publish()
            }

            override fun onSurfaceSizeChanged(width: Int, height: Int) {
                surfaceWidth = width
                surfaceHeight = height
                applyTunnelRoute()
                publish()
            }

            override fun onPlayerError(error: PlaybackException) {
                if (vpp.trial) {
                    endVppTrial("PLAYER_ERROR", restart = true)
                } else if (vpp.lab) {
                    // A local test clip must not trigger network recovery or an endless retry.
                    errorMessage = "Clip local · error " + error.errorCode
                    publish()
                } else {
                    if (vpp.crystal) {
                        vpp.holdCurrentChannel("PLAYER_ERROR")
                        shaderEffects.useNative("PLAYER_ERROR")
                    }
                    handlePlayerError(error)
                }
            }
        })
        exoPlayer.addAnalyticsListener(object : AnalyticsListener {
            override fun onDroppedVideoFrames(
                eventTime: AnalyticsListener.EventTime,
                droppedFrames: Int,
                elapsedMs: Long,
            ) {
                droppedFrameCount += droppedFrames.toLong()
                publish()
            }

            override fun onRenderedFirstFrame(
                eventTime: AnalyticsListener.EventTime,
                output: Any,
                renderTimeMs: Long,
            ) {
                renderedFirstFrame = true
                publish()
            }
        })
        val qoeObserver = qoe
        if (qoeObserver != null) {
            // The bridge is both the Player.Listener and the AnalyticsListener: real Media3
            // transitions (first frame, buffering, track changes, dropped frames, seek) feed the
            // pure observer, which only enqueues QoE events.
            val qoeListener = Media3PlayerQoeListener(exoPlayer, qoeObserver)
            exoPlayer.addListener(qoeListener)
            exoPlayer.addAnalyticsListener(qoeListener)
        }
        applyPreset(governor.rung)
        logTunnelFacts()
        val gles = GlesSupportCheck.from(context)
        Log.i(
            TAG_GLES,
            "support supported=" + gles.supported +
                " reason=" + (gles.reason ?: "ok") +
                " coherent=" + profile.coherent +
                " degradations=" + profile.degradationCodes.joinToString(",") +
                " ramClass=" + profile.ramClass +
                " budgetHeightPx=" + profile.budget.maxHeight,
        )
        shaderEffects.setProfile(profile)
        publish()
    }

    // ------------------------------------------------------------------ public controls

    val isActive: Boolean
        get() = active

    fun isTestMode(): Boolean = testMode

    internal fun vppInfo(): String = vpp.info()
    internal fun vppProfiles(): List<MqfProfile> = vpp.profiles
    internal fun exportVpp(uri: Uri) = vpp.evidence.export(context.applicationContext, uri)

    internal fun setVppOverlay(enabled: Boolean) {
        vpp.setMeter(enabled)
        publish()
    }

    internal fun playLabClip(uri: Uri) {
        if (released || uri.scheme != "content") return
        currentChannel = null
        startPlayback(uri.toString(), StreamFormat.PROGRESSIVE_MP4, "vpp_local")
    }

    internal fun setVppMode(mode: VppMode, id: String? = null) {
        if (!active || released) return
        val restart = vpp.select(mode, id, shaderEffects.submittedEffects)
        applyTunnelRoute()
        selectBaseRenderer()
        if (restart) restartLocalCodec()
        publish()
    }

    private fun endVppTrial(cause: String, restart: Boolean = false) {
        if (!vpp.trial) return
        val changedCodec = vpp.restore(cause)
        applyTunnelRoute()
        selectBaseRenderer()
        if (restart || changedCodec) restartLocalCodec()
        publish()
    }

    /** Serialize the base selection with video effects on the playback looper. */
    private fun selectBaseRenderer() {
        if (vpp.edgeFilter && (shaderEffects.submittedEffects ?: 0) > 0) return
        val slot = if (vpp.direct || vpp.crystal || vpp.lab) VideoSlot.DIRECT else VideoSlot.AUTO
        exoPlayer.createMessage { _, _ -> videoRoute.switch(slot) }.send()
    }

    /** stop/prepare the SAME local item. No second player, provider request or persistent profile. */
    private fun restartLocalCodec() {
        if (!vpp.lab || !active || released) return
        val position = exoPlayer.currentPosition.coerceAtLeast(0L)
        exoPlayer.stop()
        exoPlayer.seekTo(position)
        exoPlayer.prepare()
    }

    /** Seed the deterministic `fixture-30` list; the harness cold-starts with this extra. */
    fun seedChannels(directory: String?) {
        channels = FixtureChannels.forDirectory(directory)
        zap = ZapModel(channels, presets)
        directEntry = DirectEntry(zap.directEntryDigits)
        testMode = true
        lastSwitch = "channels seeded=" + channels.size
        Log.i(TAG_SWITCH, "list result=seeded directory=" + (directory ?: "<none>") + " count=" + channels.size)
        publish()
    }

    /** Start the first fixture channel; used when the launch extras seed the list only. */
    fun playFirstChannel() {
        if (channels.isEmpty()) return
        zap.select(channels.first().number)
        playChannel(zap.currentChannel, "start")
    }

    /** Play one URL (launch extra or DEBUG_COMMAND). The format is inferred when not supplied. */
    fun playUrl(url: String, format: StreamFormat?) = playUrl(url, format, null)

    fun playUrl(url: String, format: StreamFormat?, advertisedFps: Double?) {
        currentChannel = null
        liveReloads = 0
        val effective = format ?: TestHooks.formatFromUrl(url) ?: StreamFormat.UNKNOWN
        // The raw URL goes to the observer, which redacts credentials before emission; the QoE
        // event carries the asset name, never the URL.
        qoe?.onChannelSelected(url, true, effective.name, "none")
        startPlayback(url, effective, "url", advertisedFps)
    }

    fun togglePlayPause() {
        if (!active) return
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            exoPlayer.play()
        }
        publish()
    }

    fun pausePlayback() {
        if (active) exoPlayer.pause()
        publish()
    }

    fun resumePlayback() {
        if (active) exoPlayer.play()
        publish()
    }

    /** CHANNEL_UP. */
    fun zapNext() {
        if (channels.isEmpty()) return
        playChannel(zap.next(), "channel_up")
    }

    /** CHANNEL_DOWN. */
    fun zapPrevious() {
        if (channels.isEmpty()) return
        playChannel(zap.previous(), "channel_down")
    }

    /** PROG_BLUE: cycle the fixed quality presets and re-constrain the video track. */
    fun cycleQuality() {
        switchQueue.submit("quality@" + SystemClock.elapsedRealtime()) {
            val rung = governor.cycleManual()
            applyPreset(rung)
            qoe?.onVariantChanged(presets[rung].label, 0, "manual")
            lastSwitch = "quality " + presets[rung].label
            Log.i(TAG_SWITCH, "switch result=quality rung=" + rung + " preset=" + presets[rung].label)
            publish()
        }
    }

    /** One digit of direct channel entry. */
    fun takeDigit(value: Int) {
        if (directEntry.append(value)) publish()
    }

    /**
     * Re-resolve the shader chain for [newProfile] (profile refresh / new probe).
     * The chain is applied only when the GPU support and the decoded video size allow it;
     * otherwise the controller holds native and logs the reason.
     */
    fun updateShaderProfile(newProfile: DeviceProfile) {
        shaderEffects.setProfile(newProfile)
    }

    /** Apply an explicit `:core:player` shader chain; null clears it and returns to the profile chain. */
    fun setShaderChain(chain: PlayerShaderChain?) {
        shaderEffects.setChain(chain)
    }

    /** The current on-device shader state, also emitted as `UHDGLES` log lines on change. */
    fun shaderStatus(): ShaderEffectStatus = shaderEffects.status()

    /** DPAD_CENTER: commit the direct-entry buffer against the deterministic list. */
    fun commitDirectEntry() {
        val number = directEntry.commit()
        if (number == null) {
            publish()
            return
        }
        val selected = zap.select(number)
        if (selected == null) {
            lastSwitch = "direct " + number + " ignored"
            Log.i(TAG_SWITCH, "switch result=ignored direct_channel=" + number)
            publish()
            return
        }
        playChannel(selected, "direct_" + number)
    }

    fun stop() {
        providerFps = null
        cadence.reset()
        qoe?.onPlaybackStopped("stop")
        active = false
        sourceEpoch++
        vpp.begin(false)
        retryCount = 0
        liveReloads = 0
        renderedFirstFrame = false
        mainHandler.removeCallbacks(statsRunnable)
        mainHandler.removeCallbacks(thermalRunnable)
        try {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
        } catch (t: Throwable) {
            // A stop on an already-released player is not an app error.
        }
        lastSwitch = "stopped"
        Log.i(TAG_SWITCH, "switch result=stopped")
        publish()
    }

    fun release() {
        qoe?.onPlaybackStopped("release")
        released = true
        vpp.close()
        shaderEffects.clear()
        mainHandler.removeCallbacks(statsRunnable)
        mainHandler.removeCallbacks(thermalRunnable)
        try {
            exoPlayer.release()
        } catch (t: Throwable) {
            // Release is best effort during service teardown.
        }
    }

    // ------------------------------------------------------------------ internals

    private fun playChannel(channel: TestChannel, reason: String) {
        // A channel change ends the previous QoE session with reason "zap" and starts the new one.
        qoe?.onChannelSelected(channel.name, true, channel.format.name, "none")
        currentChannel = channel
        liveReloads = 0
        startPlayback(channel.url, channel.format, reason + " channel=" + channel.number)
    }

    private fun startPlayback(url: String, format: StreamFormat, reason: String, hint: Double? = null) {
        val retry = reason.startsWith("retry_") || reason.startsWith("live_ended_retry_") || reason == "live_reload_404"
        if (!retry || url != currentUrl) providerFps = hint?.takeIf { it.isFinite() && it in 10.0..240.0 }
        cadenceDrops = -1L
        cadence.reset()
        val epoch = ++sourceEpoch
        currentUrl = url
        currentFormat = format
        active = true
        renderedFirstFrame = false
        errorMessage = null
        if (!reason.startsWith("retry_")) retryCount = 0
        if (!reason.startsWith("live_ended_retry")) endedRetries = 0
        // The placeholder is published before the switch runs; the actual ExoPlayer mutation is
        // serialized so a rapid zap can never overlap two sources/connections.
        publish()
        switchQueue.submit("play:" + reason + "@" + SystemClock.elapsedRealtime()) {
            if (epoch == sourceEpoch && active && !released) applyPlayback(url, format, reason)
        }
    }

    private fun applyPlayback(url: String, format: StreamFormat, reason: String) {
        try {
            // Release the previous source and its HTTP connection before opening the next one.
            // With max_connections = 1 the resilient limiter would otherwise wait on the old slot.
            try {
                exoPlayer.stop()
            } catch (ignored: Throwable) {
                // Stopping an idle player is not an error.
            }
            sourceWidth = 0
            sourceHeight = 0
            vpp.begin(reason == "vpp_local", reconnect = reason.startsWith("retry_") ||
                reason.startsWith("live_ended_retry_") || reason == "live_reload_404")
            shaderEffects.onSurfaceUnavailable("source changed; awaiting format")
            selectBaseRenderer()
            exoPlayer.setMediaSource(buildMediaSource(url, format))
            exoPlayer.prepare()
            exoPlayer.play()
            lastSwitch = "requested " + reason
            Log.i(
                TAG_SWITCH,
                "switch result=requested reason=" + reason + " format=" + format.name,
            )
        } catch (t: Throwable) {
            errorMessage = "start failed: " + t.javaClass.simpleName
            lastSwitch = "failed " + reason
            Log.w(TAG_SWITCH, "switch result=failed reason=" + reason + " detail=" + t.javaClass.simpleName)
        }
        startLoops()
        publish()
    }

    private fun buildMediaSource(url: String, format: StreamFormat): MediaSource {
        val item = MediaItem.fromUri(url)
        return when (format) {
            StreamFormat.HLS -> HlsMediaSource.Factory(dataSourceFactory)
                .setAllowChunklessPreparation(true)
                .createMediaSource(item)
            StreamFormat.MPEG_TS,
            StreamFormat.CMAF_FMP4,
            StreamFormat.PROGRESSIVE_MP4,
            StreamFormat.UNKNOWN,
            -> ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(item)
        }
    }

    private fun startLoops() {
        mainHandler.removeCallbacks(statsRunnable)
        mainHandler.removeCallbacks(thermalRunnable)
        mainHandler.post(statsRunnable)
        mainHandler.postDelayed(thermalRunnable, THERMAL_INTERVAL_MS)
    }

    private fun buildLoadControl(): DefaultLoadControl {
        val plan = PlaybackBufferPlan.forProfile(
            profile.budget,
            TARGET_BITRATE_BPS,
            persistedBufferSeconds(),
        )
        return DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                plan.minBufferMs,
                plan.maxBufferMs,
                plan.bufferForPlaybackMs,
                plan.bufferForPlaybackAfterRebufferMs,
            )
            // Explicit positive byte count from BudgetPolicy: never -1 on a 2 GB box.
            .setTargetBufferBytes(plan.targetBufferBytes)
            .build()
    }

    private fun applyPreset(rung: Int) {
        val preset = presets.getOrNull(rung) ?: return
        try {
            if (tunnelHookEnabled) {
                // Preserve the route the policy set (TUNNEL true / GL_CHAIN false) while the
                // thermal/quality rung changes only the size constraint.
                trackSelector.setParameters(
                    trackSelector.buildUponParameters()
                        .setMaxVideoSize(preset.maxWidth, preset.maxHeight)
                        .setTunnelingEnabled(trackSelector.parameters.tunnelingEnabled)
                        .build(),
                )
            } else {
                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                    .buildUpon()
                    .setMaxVideoSize(preset.maxWidth, preset.maxHeight)
                    .build()
            }
        } catch (t: Throwable) {
            Log.w(TAG_SWITCH, "switch result=preset_failed preset=" + preset.label)
        }
    }

    /** Ask the public Media3 API for the tunnel; never touches the renderer. */
    private fun setTunnelingParameter(enabled: Boolean) {
        try {
            trackSelector.setParameters(
                trackSelector.buildUponParameters()
                    .setTunnelingEnabled(enabled)
                    .build(),
            )
        } catch (t: Throwable) {
            Log.w(TAG_TUNNEL, "setTunnelingEnabled(" + enabled + ") failed: " + t.javaClass.simpleName)
        }
    }

    /** Fallback for players whose VideoSize listener arrives before the service listener is bound. */
    private fun syncSourceFromFormat() {
        val format = exoPlayer.videoFormat ?: return
        if (format.width <= 0 || format.height <= 0) return
        sourceWidth = format.width
        sourceHeight = format.height
        shaderEffects.rememberGeometry(
            format.width,
            format.height,
            format.pixelWidthHeightRatio,
        )
    }

    /** Route decided only by UhdPresentationPolicy; GL and tunnel are exclusive over the video. */
    private fun applyTunnelRoute() {
        if (released) return
        if (sourceWidth <= 0 || sourceHeight <= 0) {
            vpp.route(null)
            shaderEffects.onSurfaceUnavailable("decoded source size not known; N_D")
            return
        }
        if (surfaceWidth <= 0 || surfaceHeight <= 0) {
            vpp.route(null)
            shaderEffects.onSurfaceUnavailable("surface size not known (waits for surfaceChanged); N_D")
            Log.i(TAG_TUNNEL, "policy deferred: surface size not known; presented=N_D")
            return
        }
        val hdr = currentVideoIsHdr()
        val input: UhdPolicyInput = TunnelRouting.inputFor(
            width = sourceWidth,
            height = sourceHeight,
            isHdr = hdr,
            hookEnabled = tunnelHookEnabled,
            presentedWidth = surfaceWidth,
            presentedHeight = surfaceHeight,
            maxTextureSize = maxTextureSize,
            fbo4kSupported = fbo4kSupported,
        )
        val decision = UhdPresentationPolicy.decide(input)
        val route = TunnelRouting.fromDecision(decision)
        vpp.route(decision.path, surfaceWidth, surfaceHeight)
        setTunnelingParameter(route.requestTunneling)
        val bypass = vpp.channelBypass(decision.path)
        if (bypass != null) {
            shaderEffects.useNative(bypass)
        } else if (vpp.direct) {
            shaderEffects.useNative(vpp.reason)
        } else if (route.disableGlChain) {
            shaderEffects.disableForTunnel(route.reason)
        } else {
            shaderEffects.onUhdRoute(decision, sourceWidth, sourceHeight, hdr, vpp.edgeFilter)
        }
        Log.i(
            TAG_TUNNEL,
            "policy path=" + decision.path +
                " hook=" + tunnelHookEnabled +
                " presented=" + surfaceWidth + "x" + surfaceHeight +
                " source=" + sourceWidth + "x" + sourceHeight +
                " hdr=" + hdr +
                " requestTunneling=" + route.requestTunneling +
                " glDisabled=" + route.disableGlChain +
                " routeCause=" + (decision.routeCause ?: "-") +
                " canvas=" + decision.canvasWidth + "x" + decision.canvasHeight +
                " canvasLimited=" + decision.canvasLimited,
        )
    }

    /** HDR class from the selected video format's ColorInfo, SDR when no format is known yet. */
    private fun currentVideoIsHdr(): Boolean {
        return try {
            for (group in exoPlayer.currentTracks.groups) {
                if (group.type != C.TRACK_TYPE_VIDEO) continue
                for (index in 0 until group.length) {
                    if (!group.isTrackSelected(index)) continue
                    val track = group.getTrackFormat(index)
                    if (track.vppSignal() == Signal.DV) return true
                    val color = track.colorInfo ?: continue
                    if (color.colorTransfer == C.COLOR_TRANSFER_ST2084 ||
                        color.colorTransfer == C.COLOR_TRANSFER_HLG
                    ) {
                        return true
                    }
                }
            }
            false
        } catch (t: Throwable) {
            false
        }
    }

    /** Audio/codec conditions relevant to tunnel engagement, measured with public APIs. */
    private fun logTunnelFacts() {
        Log.i(
            TAG_TUNNEL,
            "hook=" + tunnelHookEnabled +
                " selectorTunneling=" + trackSelector.parameters.tunnelingEnabled +
                " announcedPassthrough=" + announcedPassthrough.joinToString(","),
        )
        try {
            val list = MediaCodecList(MediaCodecList.ALL_CODECS)
            for (mime in listOf("video/avc", "video/hevc")) {
                val decoder = list.codecInfos.firstOrNull { info ->
                    !info.isEncoder && info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
                }
                if (decoder == null) {
                    Log.i(TAG_TUNNEL, "codec mime=" + mime + " tunneled=no-decoder")
                    continue
                }
                val capabilities = decoder.getCapabilitiesForType(mime)
                val tunneled = capabilities.isFeatureSupported(
                    MediaCodecInfo.CodecCapabilities.FEATURE_TunneledPlayback,
                )
                Log.i(
                    TAG_TUNNEL,
                    "codec mime=" + mime + " name=" + decoder.name + " tunneled=" + tunneled,
                )
            }
        } catch (t: Throwable) {
            Log.w(TAG_TUNNEL, "codec tunnel probe failed: " + t.javaClass.simpleName)
        }
    }

    /**
     * A live Xtream stream can reach ENDED when the provider closes the socket (observed after
     * ~12 min on the reference panel). Restart only live URLs, with a bounded retry budget and
     * backoff; VOD and catch-up stay ENDED. The long-playback guard resets the budget after a
     * genuinely long session so a later provider reset gets a fresh retry.
     */
    private fun handleLiveEnded() {
        if (!active || released) return
        if (vpp.lab) {
            if (vpp.trial) endVppTrial("CLIP_ENDED")
            return
        }
        val epoch = sourceEpoch
        val url = currentUrl ?: return
        val now = SystemClock.elapsedRealtime()
        if (playingSinceMs > 0 && now - playingSinceMs > LONG_PLAY_MS) endedRetries = 0
        if (!LiveRecoveryPolicy.shouldRestartAfterEnded(url, endedRetries, Mechanics.Buffering.retry_times)) {
            if (url.contains("/live/")) {
                errorMessage = "live stream ended"
                lastSwitch = "ended final"
                Log.w(TAG_SWITCH, "switch result=ended final retries=" + endedRetries)
            }
            return
        }
        endedRetries++
        val delay = Mechanics.Buffering.quick_switch.toLong() * endedRetries
        lastSwitch = "live ended retry " + endedRetries
        Log.i(TAG_SWITCH, "switch result=live_ended_retry count=" + endedRetries)
        mainHandler.postDelayed({
            if (active && !released && epoch == sourceEpoch && !vpp.lab) {
                startPlayback(url, currentFormat, "live_ended_retry_" + endedRetries)
            }
        }, delay)
        publish()
    }

    private fun handlePlayerError(error: PlaybackException) {
        val epoch = sourceEpoch
        val failedUrl = currentUrl
        if (failedUrl == null) {
            errorMessage = "player error " + error.errorCode
            publish()
            return
        }
        val httpStatus = httpStatusOf(error)
        if (LiveRecoveryPolicy.shouldReloadLive(
                format = currentFormat,
                httpStatus = httpStatus,
                retryCount = retryCount,
                maxRetries = Mechanics.Buffering.retry_times,
                liveReloads = liveReloads,
            )
        ) {
            // Live 404 after the retry budget: reload the manifest once. Media3 starts at the
            // refreshed playlist's live edge; this is the closest public approximation to a gap
            // jump and never creates a second player or connection.
            liveReloads++
            retryCount = 0
            lastSwitch = "live_reload_404"
            Log.w(TAG_SWITCH, "switch result=live_reload_404")
            mainHandler.postDelayed({
                if (active && !released && epoch == sourceEpoch && !vpp.lab) startPlayback(failedUrl, currentFormat, "live_reload_404")
            }, Mechanics.Buffering.quick_switch.toLong())
        } else if (retryCount < Mechanics.Buffering.retry_times) {
            retryCount++
            val delay = Mechanics.Buffering.quick_switch.toLong() * retryCount
            lastSwitch = "retry " + retryCount
            Log.w(TAG_SWITCH, "switch result=retry count=" + retryCount + " code=" + error.errorCode)
            mainHandler.postDelayed({
                if (active && !released && epoch == sourceEpoch && !vpp.lab) startPlayback(failedUrl, currentFormat, "retry_" + retryCount)
            }, delay)
        } else {
            errorMessage = "playback error code " + error.errorCode
            lastSwitch = "error " + error.errorCode
            Log.e(TAG_SWITCH, "switch result=error final code=" + error.errorCode)
        }
        // One QoE error event per real error transition: the retry budget decides fatal.
        qoe?.onError(
            error.errorCodeName,
            QoeErrorTaxonomy.category(error.errorCode),
            fatal = retryCount >= Mechanics.Buffering.retry_times,
        )
        publish()
    }

    /** Walks the Media3 exception chain for the HTTP status; null when the error is not HTTP. */
    private fun httpStatusOf(error: PlaybackException): Int? {
        var cause: Throwable? = error.cause
        while (cause != null) {
            if (cause is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) {
                return cause.responseCode
            }
            cause = cause.cause
        }
        return null
    }

    private fun emitStats() {
        if (!active) return
        if (renderedFirstFrame && exoPlayer.isPlaying) {
            val track = exoPlayer.videoFormat?.frameRate?.toDouble()?.takeIf { it in 10.0..240.0 }
            val stable = cadenceDrops == droppedFrameCount
            cadenceDrops = droppedFrameCount
            if (!stable) cadence.reset()
            val observed = cadence.observed(SystemClock.elapsedRealtime())
            val manager = context.getSystemService(Context.DISPLAY_SERVICE) as? android.hardware.display.DisplayManager
            val panel = manager?.getDisplay(android.view.Display.DEFAULT_DISPLAY)
            val hz = if (android.os.Build.VERSION.SDK_INT >= 23) panel?.mode?.refreshRate else panel?.refreshRate
            val multiple = AdaptiveCadence.nearMultiple(track, hz?.toDouble())
            Log.i("UHDCADENCE", "provider_fps=${providerFps ?: "N_D"} track_fps=${track ?: "N_D"} " +
                "pts_observed_fps=${observed ?: "N_D"} panel_hz=${hz ?: "N_D"} " +
                "panel_multiple_of_track=${multiple ?: "N_D"}")
        }
        val rss = AndroidStats.rssMb(context)
        val stopReason = vpp.tick(shaderEffects.submittedEffects, abrPlan.meter.bitrateEstimate, rss,
            governor.rung, shaderEffects.filterFrames(), videoRoute.enabled)
        if (stopReason != null) {
            if (vpp.crystal) {
                vpp.holdCurrentChannel(stopReason)
                shaderEffects.useNative(stopReason)
            } else endVppTrial(stopReason)
        }
        qoe?.onBufferLevel(bufferMs())
        val json = StatsJson.line(
            droppedFrames = droppedFrameCount,
            thermalStatus = thermal,
            bufferMs = bufferMs(),
            playerState = playerState(),
            rssMb = rss,
            rung = governor.rung,
            codecMime = codecMime(),
        )
        lastStatsLine = json
        Log.i(TAG_STATS, json)
        // Separate line so a device validation can compare the hls.js-style EWMA estimate with
        // the selected video format without changing the UHDSTATS JSON contract.
        Log.i("UHDABR", "estimate_bps=" + abrPlan.meter.bitrateEstimate + " rung=" + governor.rung)
    }

    private fun bufferMs(): Long = try {
        (exoPlayer.bufferedPosition - exoPlayer.currentPosition).coerceAtLeast(0L)
    } catch (t: Throwable) {
        0L
    }

    private fun codecMime(): String? = try {
        exoPlayer.videoFormat?.sampleMimeType
    } catch (t: Throwable) {
        null
    }

    private fun playerState(): PlayerState {
        if (errorMessage != null) return PlayerState.ERROR
        if (!active) return PlayerState.IDLE
        return when (exoPlayer.playbackState) {
            Player.STATE_IDLE -> PlayerState.IDLE
            Player.STATE_BUFFERING -> PlayerState.BUFFERING
            Player.STATE_READY -> if (exoPlayer.playWhenReady) PlayerState.PLAYING else PlayerState.PAUSED
            Player.STATE_ENDED -> PlayerState.ENDED
            else -> PlayerState.IDLE
        }
    }

    private fun sampleThermal(): ThermalStatus {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                val raw = power?.currentThermalStatus
                if (raw != null && raw >= 0) {
                    return when (raw) {
                        PowerManager.THERMAL_STATUS_NONE -> ThermalStatus.NONE
                        PowerManager.THERMAL_STATUS_LIGHT -> ThermalStatus.LIGHT
                        PowerManager.THERMAL_STATUS_MODERATE -> ThermalStatus.MODERATE
                        PowerManager.THERMAL_STATUS_SEVERE -> ThermalStatus.SEVERE
                        PowerManager.THERMAL_STATUS_CRITICAL -> ThermalStatus.CRITICAL
                        PowerManager.THERMAL_STATUS_EMERGENCY -> ThermalStatus.EMERGENCY
                        PowerManager.THERMAL_STATUS_SHUTDOWN -> ThermalStatus.SHUTDOWN
                        else -> ThermalStatus.NONE
                    }
                }
            } catch (t: Throwable) {
                // Fall through to the proxy window below.
            }
        }
        if (Build.VERSION.SDK_INT in Mechanics.Thermal.proxy_api_min..Mechanics.Thermal.proxy_api_max) {
            val tenths = batteryTemperatureTenths()
            if (tenths != null) {
                val celsius = tenths / TENTHS_PER_DEGREE
                val start = Mechanics.Director.thermal_curve_start
                val margin = Mechanics.Director.thermal_margin
                return when {
                    celsius >= start -> ThermalStatus.SEVERE
                    celsius >= start - margin -> ThermalStatus.MODERATE
                    else -> ThermalStatus.NONE
                }
            }
        }
        return ThermalStatus.NONE
    }

    private fun batteryTemperatureTenths(): Int? {
        return try {
            val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val raw = sticky?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: return null
            if (raw == Int.MIN_VALUE) null else raw
        } catch (t: Throwable) {
            null
        }
    }

    private fun publish() {
        val preset = presets.getOrNull(governor.rung) ?: presets[0]
        onSnapshot(
            PlaybackSnapshot(
                active = active,
                testMode = testMode,
                channelNumber = currentChannel?.number ?: 0,
                channelName = if (vpp.lab || currentUrl?.startsWith("content:") == true) "MP4 local" else currentChannel?.name ?: (currentUrl ?: ""),
                vppLab = vpp.lab,
                vppCrystal = vpp.crystal,
                vppReady = vpp.ready,
                vppTrial = vpp.trial,
                vppOverlay = vpp.overlay,
                vppMeter = vpp.meter,
                channelCount = channels.size,
                quality = preset.label,
                rung = governor.rung,
                playerState = playerState(),
                renderedFirstFrame = renderedFirstFrame,
                droppedFrames = droppedFrameCount,
                bufferMs = bufferMs(),
                thermal = thermal,
                statsLine = lastStatsLine,
                lastSwitch = lastSwitch,
                digits = directEntry.text,
                error = errorMessage,
            ),
        )
    }

    private companion object {
        const val TAG_STATS: String = "UHDSTATS"
        const val TAG_SWITCH: String = "UHDSWITCH"
        const val TAG_GLES: String = "UHDGLES"
        const val TAG_TUNNEL: String = "UHDTUNNEL"
        const val USER_AGENT: String = "OTTNavigatorUHD/0.1 (Android)"

        /** The contract cadence: at least one UHDSTATS line per second while playing. */
        const val STATS_INTERVAL_MS: Long = 1000L

        /** A live session longer than this resets the ENDED retry budget (provider reset). */
        const val LONG_PLAY_MS: Long = 60_000L

        /** The mechanics watchdog interval is the thermal sampling cadence. */
        val THERMAL_INTERVAL_MS: Long = Mechanics.Thermal.watchdog_interval_ms.toLong()

        const val MILLIS_PER_SECOND: Int = 1000
        const val TENTHS_PER_DEGREE: Int = 10

        /** The contract's ladder ceiling bitrate, converted from kbps to bps for the buffer plan. */
        val TARGET_BITRATE_BPS: Long = Mechanics.Ladder.bitrate_max.toLong() * 1000L

        /**
         * ExoPlayer wake mode: the network wake lock keeps a live HTTP stream alive while the TV
         * surface is backgrounded in Picture-in-Picture.
         */
        const val WAKE_MODE: Int = androidx.media3.common.C.WAKE_MODE_NETWORK
    }
}

/**
 * Renderers factory whose audio sink is built from the probe-announced encodings only.
 *
 * PCM decoding is always available (it is not passthrough), but AC3/E-AC3/Atmos are added to
 * `AudioCapabilities` only when the sink advertised them: Media3 will therefore never choose a
 * bitstream passthrough the probe did not confirm.
 */
private class ProbeRenderersFactory(
    context: Context,
    private val announcedPassthrough: Set<AudioEncoding>,
    private val bridge: VppCodecBridge,
    private val route: VppVideoRoute,
) : DefaultRenderersFactory(context) {

    override fun buildVideoRenderers(
        context: Context, extensionRendererMode: Int, mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean, eventHandler: Handler, eventListener: VideoRendererEventListener,
        allowedVideoJoiningTimeMs: Long, out: ArrayList<Renderer>,
    ) {
        // Stock Media3 renderer configuration, including the same codec factory and audio policy.
        for (role in VideoSlot.values()) {
            val slot = ArrayList<Renderer>()
            super.buildVideoRenderers(context, extensionRendererMode, mediaCodecSelector, enableDecoderFallback,
                eventHandler, eventListener, allowedVideoJoiningTimeMs, slot)
            slot.forEach { out.add(VppVideoRenderer(it, role, route)) }
        }
    }

    override fun getCodecAdapterFactory(): MediaCodecAdapter.Factory =
        bridge.wrap(super.getCodecAdapterFactory())

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean,
    ): AudioSink {
        val encodings = mutableListOf<Int>()
        encodings += AudioFormat.ENCODING_PCM_16BIT
        encodings += AudioFormat.ENCODING_PCM_FLOAT
        if (AudioEncoding.AC3 in announcedPassthrough) {
            encodings += AudioFormat.ENCODING_AC3
        }
        if (AudioEncoding.E_AC3 in announcedPassthrough) {
            encodings += AudioFormat.ENCODING_E_AC3
        }
        if (AudioEncoding.ATMOS in announcedPassthrough && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            encodings += AudioFormat.ENCODING_E_AC3_JOC
        }
        val capabilities = AudioCapabilities(
            encodings.toIntArray(),
            Mechanics.Player.surround_7_1_channels,
        )
        return DefaultAudioSink.Builder(context)
            .setAudioCapabilities(capabilities)
            .setEnableFloatOutput(false)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .build()
    }
}
