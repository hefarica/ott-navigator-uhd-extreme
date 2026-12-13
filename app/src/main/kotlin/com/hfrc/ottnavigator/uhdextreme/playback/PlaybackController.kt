package com.hfrc.ottnavigator.uhdextreme.playback

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioFormat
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
    private val liveProgress = LiveProgress()
    private var playbackGeneration = 0L
    private var liveStream = false
    private var waitingForTracks = false
    private var startupLogged = false
    private var streamRate = Float.NaN
    private var startupAt = -1L
    private var unbindThermal: (() -> Unit)? = null
    private fun bindLiveThermal() {
        if (Build.VERSION.SDK_INT < 29) return
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        val listener = PowerManager.OnThermalStatusChangedListener { raw ->
            if (!released) shaderEffects.liveBudget.thermalStatus(raw)
        }
        try {
            pm.addThermalStatusListener(listener)
            unbindThermal = { pm.removeThermalStatusListener(listener) }
            shaderEffects.liveBudget.thermalStatus(pm.currentThermalStatus)
        } catch (t: RuntimeException) {
            Log.w(TAG_GLES,"Thermal listener unavailable: " + t.javaClass.simpleName)
        }
    }
    private var retryCount = 0
    private var liveReloads = 0
    private var endedRetries = 0
    private var playingSinceMs = 0L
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

    private fun newTrackSelector() = DefaultTrackSelector(
        context,
        AdaptiveTrackSelection.Factory(
            AbrCalibration.MIN_DURATION_FOR_QUALITY_INCREASE_MS,
            AbrCalibration.MAX_DURATION_FOR_QUALITY_DECREASE_MS,
            AdaptiveTrackSelection.DEFAULT_MIN_DURATION_TO_RETAIN_AFTER_DISCARD_MS,
            AbrCalibration.BANDWIDTH_FRACTION,
        ),
    ).apply {
        if (tunnelHookEnabled) {
            setParameters(buildUponParameters().setTunnelingEnabled(true).build())
        }
    }

    /**
     * Serializes source and quality switches on the main thread; rapid zaps coalesce to the latest
     * request, so two ExoPlayer mutations (and two connections) are never in flight together.
     */
    private val switchQueue = SerialSwitchQueue { runnable -> mainHandler.post(runnable) }

    private var trackSelector = newTrackSelector()
    private var loadPolicy = buildLoadControl()
    private var hintUhd = false
    @Volatile private var nativeOnly = false
    private var resetGraph = false
    private var previousMedia = false
    private var validatedRoute = false
    private var routePending = false

    /** Labels only seed the first decoder choice. The selected Format decides the route. */
    fun hintSource(title: String?) {
        hintUhd = NativeLiveRouting.hint(title)
    }
    val prioritiseVideo: Boolean
        get() = active && liveStream && (!renderedFirstFrame || bufferMs() < 15_000L)
    val cadenceFps: Float
        get() = if (renderedFirstFrame && liveStream) shaderEffects.liveBudget.measuredFps else 0f
    private var lastRule: LabRule? = null
    private var lastAdvice: Advice? = null
    private var lastStable = false
    private fun updateLab(height: Int) {
        if (!liveStream) return
        val rule = LabStore.policy?.select(height,LabStore.forcedProfile) ?: return
        val advice = PlaybackCoach.advice
        val stable = advice == Advice.STABLE || PlaybackCoach.risk > (if (lastStable) 0.10 else 0.22)
        if (lastRule == rule && lastAdvice == advice && lastStable == stable) return
        LabStore.current = rule.id
        lastRule = rule
        lastAdvice = advice
        lastStable = stable
        val start = if (stable) maxOf(2000,rule.startMs) else rule.startMs
        loadPolicy.reserve.configure(start,rule.resumeMs,rule.targetMs)
        shaderEffects.liveBudget.tune(if (stable) 0f else rule.denoise,
            when { stable -> 0.16f; advice == Advice.DETAIL -> 0.29f; else -> 0.23f })
        Log.i("UHDLAB","profile=" + rule.id + " startMs=" + start + " resumeMs=" + rule.resumeMs +
            " targetMs=" + minOf(rule.targetMs,loadPolicy.reserve.maxMs) + " stable=" + stable +
            " advice=" + advice.name + " requestedHeight=" + rule.requestedHeight)
    }
    private var lastFill = ""
    private var requestMs = 0L
    private var audioProbe = LiveAudioProbe()
    private var decoderLoss = -1
    private var lastCoachTick = -1000L
    private val sync = ChannelAudioSync()
    private var syncKey: String? = null
    private fun syncIdentity(url: String): String? {
        val uri = android.net.Uri.parse(url)
        val id = uri.lastPathSegment?.substringBefore('.')?.toLongOrNull() ?: return null
        val host = uri.host ?: return null
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest("$host/$id".toByteArray())
        return "av." + digest.take(12).joinToString("") { "%02x".format(it) }
    }
    val audioTrimMs: Int get() = sync.requestedMs
    val audioAdjustable: Boolean get() = active && liveStream && sync.pcmActive && exoPlayer.audioFormat != null
    fun adjustAudio(ms: Int, remember: Boolean) {
        val next = ms.coerceIn(-12000,12000)
        sync.requestedMs = next
        if (remember) {
            val key = syncKey ?: return
            LabStore.worker.execute {
                LabStore.prefs?.edit()?.let { if (next == 0) it.remove(key) else it.putInt(key,next) }?.apply()
            }
        }
        Log.i("UHDAUDIO","trimMs=$next pcm=" + sync.pcmActive + " commit=$remember")
    }
    private fun newPlayer(): ExoPlayer = ExoPlayer.Builder(context, ProbeRenderersFactory(context, announcedPassthrough,sync))
        .setBandwidthMeter(abrPlan.meter)
        .setTrackSelector(trackSelector)
        .setLoadControl(loadPolicy)
        .setWakeMode(WAKE_MODE)
        .setHandleAudioBecomingNoisy(true)
        .build()

    private val boundPlayer = androidx.compose.runtime.mutableStateOf(newPlayer())
    val exoPlayer: ExoPlayer get() = boundPlayer.value

    private fun switchOutput(native: Boolean) {
        // Media3 1.8.1 retains the video graph even after setVideoEffects(emptyList()).
        // Release the old codec and HTTP body before preparing the other output mode.
        if (previousMedia) {
            exoPlayer.release()
            trackSelector = newTrackSelector()
            loadPolicy = buildLoadControl()
            boundPlayer.value = newPlayer()
            bindPlayer()
            applyPreset(governor.rung)
        }
        nativeOnly = native
        resetGraph = false
        shaderEffects.beginSource(liveStream && Build.MODEL == "MiTV-AFMU1")
        Log.i("UHDOUTPUT","mode=" + if(native) "NATIVE_DIRECT" else "ADAPTIVE_GL")
    }

    /**
     * The GPU shader chain on the real player. `setVideoEffects` is fed only from the
     * main-thread callbacks below (profile/video-size); every refusal is a hold_native.
     */
    private val shaderEffects = PlaybackShaderController(
        sink = VideoEffectsSink { effects -> if (!nativeOnly) exoPlayer.setVideoEffects(effects) },
        supportProvider = { GlesSupportCheck.from(context) },
        log = { line -> Log.i(TAG_GLES, line) },
    )

    private val statsRunnable = object : Runnable {
        override fun run() {
            if (released) return
            monitorProgress()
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
                    maxTextureSize = measured
                    fbo4kSupported = report.fbo4kSupported
                    applyTunnelRoute()
                    publish()
                }
            } catch (t: Throwable) {
                Log.i("UHDCAP", "maxTextureSize=N_D probeFailure=" + t.javaClass.simpleName)
            }
        }.apply { name = "uhd-capability-probe" }.start()
        bindPlayer()
        bindLiveThermal()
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

    private fun bindPlayer() {
        exoPlayer.setVideoFrameMetadataListener { pts, _, _, _ ->
            if (nativeOnly) shaderEffects.liveBudget.frame(pts)
        }
        exoPlayer.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) handleLiveEnded()
                publish()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    playingSinceMs = SystemClock.elapsedRealtime()
                    syncSourceFromFormat()
                    applyTunnelRoute()
                }
                publish()
            }

            override fun onTracksChanged(tracks: Tracks) {
                if (tracks.isTypeSelected(androidx.media3.common.C.TRACK_TYPE_VIDEO)) waitingForTracks = false
                syncSourceFromFormat()
                applyTunnelRoute()
                publish()
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                // VideoSize can describe the processed output. Never feed it back as input.
                syncSourceFromFormat()
                applyTunnelRoute()
                publish()
            }

            override fun onSurfaceSizeChanged(width: Int, height: Int) {
                surfaceWidth = width
                surfaceHeight = height
                if (width <= 0 || height <= 0) return
                applyTunnelRoute()
                publish()
            }

            override fun onPlayerError(error: PlaybackException) {
                handlePlayerError(error)
            }
        })
        exoPlayer.addAnalyticsListener(object : AnalyticsListener {
            override fun onDroppedVideoFrames(
                eventTime: AnalyticsListener.EventTime,
                droppedFrames: Int,
                elapsedMs: Long,
            ) {
                droppedFrameCount += droppedFrames.toLong()
                if (liveStream && renderedFirstFrame && exoPlayer.currentPosition >= 3_000L)
                    shaderEffects.liveBudget.dropped(droppedFrames)
                publish()
            }

            override fun onRenderedFirstFrame(
                eventTime: AnalyticsListener.EventTime,
                output: Any,
                renderTimeMs: Long,
            ) {
                if (!renderedFirstFrame && liveStream && requestMs > 0) {
                    Log.i("UHDQOS","firstFrameMs=" + (SystemClock.elapsedRealtime()-requestMs) +
                        " reserveMs=" + bufferMs())
                }
                startupAt = -1L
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
    }

    fun isTestMode(): Boolean = testMode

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
    fun playUrl(url: String, format: StreamFormat?) {
        currentChannel = null
        liveReloads = 0
        val effective = format ?: TestHooks.formatFromUrl(url) ?: StreamFormat.UNKNOWN
        // The raw URL goes to the observer, which redacts credentials before emission; the QoE
        // event carries the asset name, never the URL.
        qoe?.onChannelSelected(url, true, effective.name, "none")
        startPlayback(url, effective, "url")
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
        playbackGeneration++
        liveProgress.reset()
        qoe?.onPlaybackStopped("stop")
        active = false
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
        runCatching { unbindThermal?.invoke() }
        unbindThermal = null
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

    private fun startPlayback(url: String, format: StreamFormat, reason: String) {
        playbackGeneration++
        val request = playbackGeneration
        if (!reason.startsWith("retry_") && !reason.startsWith("live_")) {
            validatedRoute = false
            routePending = false
            liveProgress.reset()
            audioProbe = LiveAudioProbe()
            syncKey = if (url.contains("/live/")) syncIdentity(url) else null
            sync.requestedMs = syncKey?.let { LabStore.prefs?.getInt(it,0) }?.coerceIn(-12000,12000) ?: 0
            retryCount = 0
        }
        currentUrl = url
        currentFormat = format
        active = true
        renderedFirstFrame = false
        errorMessage = null
        if (!reason.startsWith("live_ended_retry")) endedRetries = 0
        // The placeholder is published before the switch runs; the actual ExoPlayer mutation is
        // serialized so a rapid zap can never overlap two sources/connections.
        publish()
        switchQueue.submit("play:" + reason + "@" + SystemClock.elapsedRealtime()) {
            if (request == playbackGeneration && active && !released) applyPlayback(url, format, reason)
        }
    }

    private fun applyPlayback(url: String, format: StreamFormat, reason: String) {
        try {
            // Replace the playlist once. Repeated stop, clear and empty FX transitions
            // also flush the running video graph, even on a simple live-to-live switch.
            // The shared connection permit still serializes old and new HTTP bodies.
            val wasLive = liveStream
            liveStream = !testMode && url.contains("/live/")
            val wantDirect = liveStream && !tunnelHookEnabled && Build.MODEL == "MiTV-AFMU1" && hintUhd
            val switching = resetGraph || wantDirect != nativeOnly
            if (switching) switchOutput(wantDirect)
            val keepGraph = !switching && wasLive && liveStream && !tunnelHookEnabled &&
                Build.MODEL == "MiTV-AFMU1" && exoPlayer.playbackState != Player.STATE_IDLE
            startupAt = SystemClock.elapsedRealtime()
            requestMs = startupAt
            decoderLoss = -1
            lastFill = ""
            loadPolicy.select(liveStream && format == StreamFormat.MPEG_TS)
            lastRule = null
            updateLab(sourceHeight.takeIf { it > 0 } ?: 720)
            streamRate = Float.NaN
            sourceWidth = 0
            sourceHeight = 0
            if (!keepGraph) {
                shaderEffects.beginSource(liveStream && Build.MODEL == "MiTV-AFMU1")
                if (!nativeOnly && !tunnelHookEnabled) exoPlayer.setVideoEffects(emptyList())
            }
            // Avoid using the previous channel's videoFormat until the new tracks arrive.
            waitingForTracks = true
            startupLogged = false
            previousMedia = true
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
            StreamFormat.MPEG_TS -> (if (liveStream) {
                ProgressiveMediaSource.Factory(dataSourceFactory, LiveTsExtractors(audioProbe))
            } else ProgressiveMediaSource.Factory(dataSourceFactory))
                .setContinueLoadingCheckIntervalBytes(if (liveStream) 64 * 1024 else 1024 * 1024)
                .createMediaSource(item)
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

    private fun buildLoadControl(): LiveLoadControl {
        val plan = PlaybackBufferPlan.forProfile(
            profile.budget,
            TARGET_BITRATE_BPS,
            persistedBufferSeconds(),
        )
        return LiveLoadControl(plan)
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
        if (trackSelector.parameters.tunnelingEnabled == enabled) return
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
        if (waitingForTracks) return
        val format = exoPlayer.videoFormat ?: return
        if (format.width <= 0 || format.height <= 0) return
        if (liveStream && !tunnelHookEnabled && Build.MODEL == "MiTV-AFMU1" && !validatedRoute && !routePending) {
            val direct = NativeLiveRouting.direct(format.height, currentVideoIsHdr())
            validatedRoute = true
            if (direct != nativeOnly) {
                val generation = playbackGeneration
                routePending = true
                mainHandler.post {
                    if (generation == playbackGeneration && active && !released) {
                        hintUhd = direct
                        routePending = false
                        currentUrl?.let { startPlayback(it,currentFormat,"live_route") }
                    }
                }
                return
            }
        }
        if (routePending) return
        if (liveStream && streamRate != format.frameRate) {
            streamRate = format.frameRate
            shaderEffects.liveBudget.newStream(streamRate)
        }
        sourceWidth = format.width
        sourceHeight = format.height
        updateLab(format.height)
        shaderEffects.updateInput(format.width, format.height, format.pixelWidthHeightRatio)
    }

    /** Route decided only by UhdPresentationPolicy; GL and tunnel are exclusive over the video. */
    private fun applyTunnelRoute() {
        if (nativeOnly || routePending) return
        if (sourceWidth <= 0 || sourceHeight <= 0) {
            return
        }
        if (surfaceWidth <= 0 || surfaceHeight <= 0) {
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
        setTunnelingParameter(route.requestTunneling)
        if (route.disableGlChain) {
            shaderEffects.disableForTunnel(route.reason)
        } else {
            shaderEffects.onUhdRoute(decision, sourceWidth, sourceHeight, hdr)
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
                    val color = group.getTrackFormat(index).colorInfo ?: continue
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
        val expected = playbackGeneration
        mainHandler.postDelayed({
            if (active && !released && expected == playbackGeneration) {
                startPlayback(url, currentFormat, "live_ended_retry_" + endedRetries)
            }
        }, delay)
        publish()
    }

    private fun handlePlayerError(error: PlaybackException) {
        val expected = playbackGeneration
        val failedUrl = currentUrl
        if (failedUrl == null) {
            errorMessage = "player error " + error.errorCode
            publish()
            return
        }
        // A failed GL frame queue must not be re-used for subsequent live retries.
        if (liveStream && generateSequence<Throwable>(error) { it.cause }.take(10).any { it is NoSuchElementException }) {
            resetGraph = true
        }
        if (liveStream && audioProbe.aacRebuilt && error.errorCode == 1004 &&
            exoPlayer.currentPosition < 1000L) audioProbe.fallback()
        if (liveStream && currentFormat == StreamFormat.MPEG_TS &&
            audioProbe.isolate(error.errorCode in setOf(1004,4005) && exoPlayer.currentPosition < 1000L, true)) {
            Log.w("UHDTS","isolate during startup " + audioProbe.stats())
        }
        if (liveStream && !nativeOnly && Build.MODEL == "MiTV-AFMU1" && error.errorCode == 7001) {
            // Video frame processor failed. Recreate one native output before opening the retry.
            hintUhd = true
            validatedRoute = true
            routePending = false
            resetGraph = true
            Log.w("UHDTS","hardware fallback for video processing error")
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
                if (active && !released && expected == playbackGeneration) startPlayback(failedUrl, currentFormat, "live_reload_404")
            }, Mechanics.Buffering.quick_switch.toLong())
        } else if (retryCount < Mechanics.Buffering.retry_times) {
            retryCount++
            val delay = Mechanics.Buffering.quick_switch.toLong() * retryCount
            lastSwitch = "retry " + retryCount
            Log.w(TAG_SWITCH, "switch result=retry count=" + retryCount + " code=" + error.errorCode)
            mainHandler.postDelayed({
                if (active && !released && expected == playbackGeneration) startPlayback(failedUrl, currentFormat, "retry_" + retryCount)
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

    private fun monitorProgress() {
        val url = currentUrl ?: return
        if (!active || !liveStream || errorMessage != null) return
        if (currentFormat == StreamFormat.MPEG_TS && exoPlayer.playWhenReady &&
            exoPlayer.playbackState == Player.STATE_BUFFERING && SystemClock.elapsedRealtime()-requestMs > 6_000L &&
            exoPlayer.currentPosition < 1000L && bufferMs() < 500 && audioProbe.isolate(true,
                loadPolicy.reserve.phase == LiveReserve.Phase.CRUISE || renderedFirstFrame && exoPlayer.audioFormat != null)) {
            Log.w("UHDTS","isolate audio at startup " + audioProbe.stats())
            startPlayback(url,currentFormat,"live_audio")
            return
        }
        if (!startupLogged && startupAt >= 0 && !renderedFirstFrame &&
            SystemClock.elapsedRealtime() - startupAt > 8_000L) {
            startupLogged = true
            // Only code locations. Never collect URLs, exception payloads or user data.
            val worker = exoPlayer.playbackLooper.thread
            Log.i("UHDWAIT", "state=" + worker.state + " awaitingTracks=" + waitingForTracks +
                " bufferMs=" + bufferMs() + " frames=" + worker.stackTrace.take(12).joinToString("/") {
                    it.className.substringAfterLast('.') + "." + it.methodName
                })
        }
        if (exoPlayer.playWhenReady && exoPlayer.playbackState == Player.STATE_BUFFERING &&
            !renderedFirstFrame && startupAt >= 0 && SystemClock.elapsedRealtime() - startupAt > 25000L) {
            // A channel can fail before there is a decoder. Do not display old format data forever.
            if (retryCount < 1) {
                retryCount++
                startPlayback(url,currentFormat,"retry_start")
            } else {
                startupAt = -1
                playbackGeneration++
                errorMessage = "El canal no envió vídeo. Pulsa Aceptar para reintentar."
                exoPlayer.stop()
            }
            return
        }
        val counters = exoPlayer.videoDecoderCounters
        counters?.ensureUpdated()
        val frames = counters?.renderedOutputBufferCount ?: -1
        val pos = exoPlayer.currentPosition
        val format = exoPlayer.videoFormat
        val eligible = exoPlayer.isPlaying && surfaceWidth > 0 && surfaceHeight > 0 &&
            format != null && frames >= 0 && !exoPlayer.isPlayingAd
        val dropped = counters?.droppedBufferCount ?: -1
        if (eligible && !nativeOnly && decoderLoss >= 0 && pos >= 3000L && dropped > decoderLoss) {
            shaderEffects.liveBudget.dropped(dropped - decoderLoss)
        }
        decoderLoss = dropped
        if (eligible && !nativeOnly && Build.MODEL == "MiTV-AFMU1" && !tunnelHookEnabled &&
            !routePending && pos in 1000L..8000L && format != null && format.height == 1080 &&
            shaderEffects.liveBudget.measuredFps >= 47f && dropped >= 12) {
            // A struggling 50/60 Hz FHD graph is more costly than the hardware scaler.
            // Change once during startup. Always reassess at the next user selection.
            hintUhd = true
            validatedRoute = true
            Log.w("UHDTS","native fallback for 1080p sports after drops=" + dropped)
            startPlayback(url,currentFormat,"live_fps")
            return
        }
        val action = liveProgress.sample(SystemClock.elapsedRealtime(), eligible, pos, frames)
        Log.i("UHDPROGRESS", "positionMs=$pos frames=$frames decoderDrops=$dropped source=" +
            "${format?.width}x${format?.height} surface=${surfaceWidth}x$surfaceHeight " +
            "route=" + (if (nativeOnly) "NATIVE_DIRECT" else shaderEffects.status().mode.name) + " action=$action" +
            " audio=" + (exoPlayer.audioFormat?.sampleMimeType ?: "none") +
            " audioFrames=" + (exoPlayer.audioDecoderCounters?.renderedOutputBufferCount ?: -1) +
            " trimMs=" + sync.requestedMs + " pcm=" + sync.pcmActive)
        when (action) {
            LiveProgress.Action.OK -> Unit
            LiveProgress.Action.REOPEN -> startPlayback(url, currentFormat, "live_stall")
            LiveProgress.Action.STOP -> {
                errorMessage = "La imagen no avanza. Pulsa Aceptar para reintentar."
                exoPlayer.stop()
                publish()
            }
        }
    }

    private fun emitStats() {
        if (!active) return
        qoe?.onBufferLevel(bufferMs())
        if (liveStream) {
            val now = SystemClock.elapsedRealtime()
            if (exoPlayer.playWhenReady && now-lastCoachTick >= 950L) {
                lastCoachTick = now
                PlaybackCoach.sample(bufferMs(),droppedFrameCount,exoPlayer.isPlaying,thermal.name,
                    abrPlan.meter.bitrateEstimate,now-requestMs)
                if (sourceHeight > 0) updateLab(sourceHeight)
            }
            val fill = loadPolicy.reserve.phase.name
            if (lastFill != fill) {
                lastFill = fill
                if (fill == "CRUISE" && bufferMs() < 500L) Log.w("UHDTS","starved " + audioProbe.stats())
            Log.i("UHDQOS","phase=" + fill + " reserveMs=" + bufferMs() +
                    " estimateBps=" + abrPlan.meter.bitrateEstimate + " elapsedMs=" +
                    (SystemClock.elapsedRealtime() - requestMs))
            }
        }
        val json = StatsJson.line(
            droppedFrames = droppedFrameCount,
            thermalStatus = thermal,
            bufferMs = bufferMs(),
            playerState = playerState(),
            rssMb = AndroidStats.rssMb(context),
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
                channelName = currentChannel?.name ?: (currentUrl ?: ""),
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
                videoFormat = exoPlayer.videoFormat?.takeIf { renderedFirstFrame }?.let { "${it.width}×${it.height} · ${it.sampleMimeType}" +
                    if (audioProbe.excluded.isNotEmpty() && exoPlayer.audioFormat == null) " · Sin audio válido" else "" },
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
    private val sync: ChannelAudioSync,
) : DefaultRenderersFactory(context) {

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
            .setAudioProcessors(arrayOf<androidx.media3.common.audio.AudioProcessor>(sync))
            .setAudioCapabilities(capabilities)
            .setEnableFloatOutput(false)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .build()
    }
}
