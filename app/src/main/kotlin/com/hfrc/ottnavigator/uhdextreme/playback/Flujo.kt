package com.hfrc.ottnavigator.uhdextreme.playback

import android.content.Context
import android.os.SystemClock
import android.os.Handler
import com.hfrc.ottnavigator.lab.AudioSync
import com.hfrc.ottnavigator.lab.AvTrace
import com.hfrc.ottnavigator.lab.OutputClocks
import com.hfrc.ottnavigator.uhdextreme.AppGraph
import android.view.WindowManager
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsManifest
import com.hfrc.ottnavigator.uhdextreme.module.ll.LiveConfigFactory
import com.hfrc.ottnavigator.uhdextreme.module.ll.LlProfile
import com.hfrc.ottnavigator.uhdextreme.net.ReglasHttp
import com.hfrc.ottnavigator.uhdextreme.net.Resource
import cristal.entrega.KrystalDeliverySelector as Selector
import cristal.metadata.CristalMetadata as Meta
import cristal.metadata.MetadataBridge as Bridge
import cristal.flujo.MarcaVps
import cristal.flujo.ReservaLab
import com.hfrc.ottnavigator.lab.Arranque
import cristal.voraz.Wire
import cristal.krystal.Lab
import org.json.JSONArray
import org.json.JSONObject
import java.util.ArrayDeque
import java.util.Locale

/** Joins the existing stats pulse, never owns a player, transport, or retry thread.
 * Player callbacks run on its application looper. No URLs or media are exported.
 */
object Flujo {
    // Publish only a finished telemetry row. The panel never touches a player thread.
    @Volatile var motor924: JSONObject? = null
        private set
    private var owner: ExoPlayer? = null
    private var epoch = -1L
    private var listener: EventosFlujo? = null
    @Volatile private var pulse: PulsoVideo? = null
    @JvmStatic fun beforeFrame(ptsUs: Long, scheduledNs: Long) {
        // This is a scheduled presentation, never a measured output clock.
        // OutputClocks pairs codec/EGL timestamps with the sink playhead.
        pulse?.accept(ptsUs,scheduledNs,SystemClock.elapsedRealtimeNanos())
    }
    private const val AV_PERIOD_MS = 125L
    @Volatile var lastAv: JSONObject? = null
        private set
    @Volatile private var avTrace: AvTrace? = null
    private var avHandler: Handler? = null
    private var avPulse: Runnable? = null
    private fun startAv(ctx: Context, player: ExoPlayer, gen: Long, pair: OutputClocks) {
        val app = ctx.applicationContext
        val trace = avTrace ?: AvTrace(LabStore.worker, { app.noBackupFilesDir },
            { row -> android.util.Log.i("av_sync",row) }).also { avTrace = it }
        val handler = Handler(player.applicationLooper)
        val adapter = AudioSync.Pcm { id, targetMs ->
            val c = AppGraph.controller
            if (c == null || owner !== player || clocks !== pair || gen != epoch || id != gen ||
                c.exoPlayer !== player || !c.audioAdjustable || c.audioTrimMs != 0 ||
                targetMs !in -12000..12000) false
            else {
                // Synchronous call. ChannelAudioSync routes only this command
                // to the bounded PCM actuator, preserving channel preferences.
                c.adjustAudio(targetMs,false)
                true
            }
        }
        val task = object : Runnable {
            override fun run() {
                if (this !== avPulse || owner !== player || gen != epoch || clocks !== pair) return
                val events = listener ?: return
                val start = SystemClock.uptimeMillis()
                val av = try {
                    val eligible = player.isPlaying && player.playWhenReady && !player.isPlayingAd &&
                        player.playerError == null && player.videoFormat != null && player.audioFormat != null
                    val buffered = minOf(player.totalBufferedDuration,
                        (player.bufferedPosition-player.currentPosition).coerceAtLeast(0L))
                    val reset = events.audioBoundary
                    events.audioBoundary = false
                    pair.state(gen,eligible,buffered,player.playbackParameters.speed,reset,adapter)
                } catch (_: Exception) {
                    pair.reset("sample_error")
                    JSONObject().put("generation",gen).put("status","sample_error")
                        .put("drift_us",JSONObject.NULL).put("applied",false)
                }
                PlaybackShaderController.notePresented(pair.presentedFps())
                try { com.hfrc.ottnavigator.uhdextreme.uhd.route.RouteAdvisor.tick(player, pair, gen) } catch (_: Throwable) {}
                av.put("tipo","av_sync").put("build",90524).put("elapsed_ms",SystemClock.elapsedRealtime())
                lastAv = av
                trace.offer(av)
                // Never replay missed intervals in a burst after looper congestion.
                if (this === avPulse) handler.postAtTime(this,
                    maxOf(start+AV_PERIOD_MS,SystemClock.uptimeMillis()+100L))
            }
        }
        avHandler = handler
        avPulse = task
        handler.post(task)
    }
    private val continuity = Continuidad()
    private var clocks: com.hfrc.ottnavigator.lab.OutputClocks? = null
    private var previousCost: LongArray? = null
    private var ownerReserve: LiveReserve? = null
    private var profile: Meta.Profile? = null
    private var config: Meta? = null
    private var latestTarget = 0
    private var lastLevel = -1L
    private var jitter = 0L
    private var lowDelay = false
    private var first = -1L
    private var samples = JSONArray()
    private val history = ArrayDeque<String>()
    private var chars = 0
    private var evictions = 0
    @Volatile var summary = "Aún no hay muestras de directo"
        private set
    private var ruleKey: String? = null
    private var labReserve: ReservaLab? = null
    private var automaticCodecs: List<String> = emptyList()
    private var automaticOwner: java.lang.ref.WeakReference<ExoPlayer>? = null
    private var prepared = false
    // Start once at Application initialization, with the legacy Lab entry as a fallback.
    @JvmStatic @Synchronized fun prepare(context: Context) {
        if (prepared) return
        val app = context.applicationContext
        Arranque.onReady = Runnable {
            val boot = Arranque.current()
            Selector.policy(boot?.containers ?: emptyList(), boot?.labActive == true)
            LabStore.refresh4()
            // Both workers are asynchronous. Publish again once the signed LAB is resolved.
            Bridge.current(app)?.let { publish(it) }
        }
        Arranque.init(app)
        Bridge.onChange = Runnable { publish(Bridge.current(app)) }
        Bridge.prepare(app)
        Bridge.current(app)?.let { publish(it) }
        prepared = true
    }
    private fun publish(m: Meta?) {
        val snapshot = mutableMapOf<Resource,ReglasHttp.Preferencia>()
        if (m != null) {
            fun add(r: Resource, id: String, accept: String?, lang: String? = null) {
                val h = m.headers[id] ?: return
                snapshot[r] = ReglasHttp.Preferencia(h.timeoutMs,h.retries,
                    h.encoding == Meta.Encoding.IDENTITY,accept,lang)
            }
            add(Resource.API,"h1",m.http?.h1Accept,m.http?.h1AcceptLanguage)
            add(Resource.MANIFEST,"h2",m.http?.h2Accept)
            add(Resource.MEDIA,"h3",m.http?.h3Accept)
        }
        ReglasHttp.current = snapshot
        Selector.prefer(m?.viewer?.transport?.name?.lowercase(Locale.ROOT)?.replace('_','-') ?: "auto")
    }

    // Static hooks keep the existing live TS clock, HLS parser and DASH factory.
    @JvmStatic fun direct(url: CharSequence, needle: CharSequence, ignoreCase: Boolean,
                          flags: Int, marker: Any?): Boolean =
        url.contains(needle,if ((flags and 2) != 0) false else ignoreCase) ||
            (needle == "/live/" && Selector.isLive(url.toString()))

    @JvmStatic fun dash(url: String): Boolean = Selector.isDash(url)
    // Bind the reader at factory creation, not when a possibly obsolete loader opens it.
    @JvmStatic fun zapLinear(source: androidx.media3.datasource.DataSource.Factory): androidx.media3.datasource.DataSource.Factory {
        val serial = com.hfrc.ottnavigator.lab.ZapSession.ticket()
        val owner = Wire.zapOwner()
        return androidx.media3.datasource.DataSource.Factory {
            val body = source.createDataSource()
            if (body is LiveBody) body.zapLease(serial, owner)
            body
        }
    }

    @JvmStatic fun media(url: String): MediaItem =
        com.hfrc.ottnavigator.lab.ZapSession.tag(
        if (Selector.isLowLatency(url) && config?.viewer?.reserve != Meta.Reserve.CONTINUITY)
            LiveConfigFactory.liveMediaItem(url,LlProfile.LL)
        else MediaItem.fromUri(url))

    @JvmStatic fun finish() {
        runCatching { com.hfrc.ottnavigator.uhdextreme.uhd.engine.EngineHost.onFinish() }
        runCatching { com.hfrc.ottnavigator.uhdextreme.uhd.sync.CatalogSync.reset() }; runCatching { com.hfrc.ottnavigator.uhdextreme.playback.ShaderLiveGate.reset() }
        motor924 = null
        avPulse?.let { avHandler?.removeCallbacks(it) }
        avPulse = null
        avHandler = null
        lastAv = null
        val l = listener
        if (l != null) {
            runCatching { owner?.removeAnalyticsListener(l) }
            Wire.takeClosed(epoch)?.let { samples.put(it) }
            seal(SystemClock.elapsedRealtime())
        }
        listener = null
        pulse = null
        owner = null
        epoch = -1L
        continuity.reset()
        clocks?.end()
        clocks=null
        previousCost = null
        ownerReserve?.visualLead(0)
        ownerReserve = null
        MarcaVps.reset(SystemClock.elapsedRealtime())
        Bridge.playing(null)
        if (profile != null) Lab.overlay(-1,null)
        config = null
        profile = null
        latestTarget = 0
        ruleKey = null
        labReserve = null
        lastLevel = -1
        jitter = 0
        lowDelay = false
    }

    // Only before preparing a source. Leave user preferences and track overrides in place.
    private fun preferCodecs(player: ExoPlayer, live: Boolean) {
        val previous = player.trackSelectionParameters
        val ours = automaticOwner?.get() === player && previous.preferredVideoMimeTypes == automaticCodecs
        if (previous.preferredVideoMimeTypes.isNotEmpty() && !ours) return
        val order = Arranque.current()?.takeIf { live && it.labActive }?.codecs?.mapNotNull {
            when (it) {
                "hvc1", "hev1" -> "video/hevc"
                "av01" -> "video/av01"
                "avc1" -> "video/avc"
                else -> null
            }
        }?.distinct() ?: emptyList()
        if (previous.preferredVideoMimeTypes != order) {
            player.trackSelectionParameters = previous.buildUpon()
                .setPreferredVideoMimeTypes(*order.toTypedArray()).build()
        }
        automaticCodecs = order
        automaticOwner = java.lang.ref.WeakReference(player)
    }
    internal fun begin(ctx: Context, player: ExoPlayer, gen: Long, url: String, live: Boolean,
                       rule: LabRule?, control: LiveLoadControl,
                       pair: com.hfrc.ottnavigator.lab.OutputClocks, native: Boolean) {
        finish()
        runCatching { preferCodecs(player,live) }
        if (!live) return
        owner = player
        ownerReserve = control.reserve
        epoch = gen
        clocks = pair
        pair.begin(gen,native)
        Wire.bind(gen)
        first = SystemClock.elapsedRealtime()
        listener = EventosFlujo(gen).also { player.addAnalyticsListener(it) }
        runCatching { com.hfrc.ottnavigator.uhdextreme.uhd.route.RouteAdvisor.init(ctx); com.hfrc.ottnavigator.uhdextreme.uhd.route.RouteAdvisor.reset(gen, url) }
        startAv(ctx,player,gen,pair)
        if (Selector.isLive(url) && (Selector.isDash(url) || Selector.format(url) == "HLS")) control.confirmHls()
        // A real reading from this generation will populate Wire on the existing Toma tick.
        lowDelay = Selector.isLowLatency(url)
        apply(ctx,gen,rule,control.reserve,rule?.height ?: 0,0f,0L)
    }

    private fun apply(ctx: Context, gen: Long, rule: LabRule?, reserve: LiveReserve, height: Int,
                      fps: Float, part: Long) {
        val meta = Bridge.current(ctx)
        val selected = if (meta != null && rule != null)
            Bridge.select(meta,rule.id,height,fps.toDouble()) else null
        val changed = config !== meta || selected !== profile
        if (changed) {
            if (profile != null || selected != null) Lab.overlay(if (selected != null) meta!!.viewer.effectiveMode else -1,selected)
            config = meta
            profile = selected
            Bridge.playing(selected?.id)
        }
        if (rule == null) return
        val boot = Arranque.current()?.takeIf { Lectura4.active() }
        val key = if (selected == null && boot != null) rule.id else null
        val ruleChanged = key != ruleKey
        if (ruleChanged) {
            labReserve = if (key == null) null else ReservaLab.read(boot?.loaded?.manifest,key)
            ruleKey = key
        }
        val lab = labReserve
        val ll = lowDelay && meta?.viewer?.reserve != Meta.Reserve.CONTINUITY
        if (selected == null && lab == null && !ll) {
            if (latestTarget > 0) {
                reserve.profile(0,0,0)
                reserve.configure(rule.startMs,rule.resumeMs,rule.targetMs)
                Wire.restore(gen)
            }
            latestTarget = 0
            return
        }
        val regular = selected?.targetS ?: lab?.targetS ?: (rule.targetMs/1000)
        val ceiling = minOf(selected?.maxS ?: lab?.maxS ?: (regular*2),reserve.maxMs/1000)
        val goal = DecisionFlujo.target(regular,ll,ceiling,part,jitter)
        val startup = selected?.startupMs ?: lab?.startMs ?: rule.startMs
        val resume = selected?.resumeMs ?: lab?.resumeMs ?: rule.resumeMs
        if (changed || ruleChanged || latestTarget != goal) {
            reserve.profile(goal*1000,if (ll) minOf(600,startup) else startup,
                if (ll) minOf(1200,resume) else resume)
            latestTarget = goal
        }
        Wire.configure(gen,goal,if(ll) goal*2 else maxOf(goal,selected?.maxS ?: lab?.maxS ?: regular*2),
            if (ll) 1 else selected?.prefetchSegments ?: lab?.prefetch ?: rule.buffer.prefetchSegments)
        val n = selected?.network
        val b = meta?.buffer
        if (b != null || n != null || ll || lab != null)
            Wire.tune(gen,n?.refillS ?: b?.refillS ?: lab?.refillS ?: 6,n?.margin ?: b?.margin ?: lab?.margin ?: .25,
                if(ll) 1.0 else b?.prefetchFactorN5 ?: lab?.factor ?: 6.0,b?.abrMarginN5 ?: lab?.abr ?: 0.0)
    }

    @Suppress("DEPRECATION")
    internal fun tick(ctx: Context, ex: ExoPlayer, gen: Long, url: String, rule: LabRule?,
                      reserve: LiveReserve, eligible: Boolean, canRecover: Boolean,
                      original: Boolean, attempts: Int, surface: Boolean, fpsHint: Float): Boolean {
        val events = listener ?: return original
        if (gen != epoch || ex !== owner) return original
        val now = SystemClock.elapsedRealtime()
        val ready = ex.playWhenReady && !ex.isPlayingAd && ex.playerError == null
        val v = ex.videoDecoderCounters
        val a = ex.audioDecoderCounters
        v?.ensureUpdated()
        a?.ensureUpdated()
        val frames = v?.renderedOutputBufferCount ?: -1
        val audio = a?.renderedOutputBufferCount ?: -1
        val lost = v?.droppedBufferCount ?: -1
        val pos = ex.currentPosition
        val level = minOf(ex.totalBufferedDuration,(ex.bufferedPosition-pos).coerceAtLeast(0L)).coerceAtLeast(0L)
        val f = ex.videoFormat
        val fps = f?.frameRate?.takeIf { it > 0 } ?: fpsHint
        val hz = runCatching { (ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.refreshRate }.getOrDefault(0f)
        if (events.discontinuity) {
            continuity.reset()
            previousCost = null
            reserve.visualLead(0)
            lastLevel = -1L
            pulse = null
            events.discontinuity = false
        }
        if (eligible && ready && pulse==null) pulse=PulsoVideo()
        if (!eligible || !ready) pulse=null
        val running = eligible && ready && ex.isPlaying && surface && frames>=0 && f != null
        val read = continuity.sample(now,gen,running,pos,frames,audio,lost,fps,hz,ex.playbackParameters.speed)
        val part = (ex.currentManifest as? HlsManifest)?.mediaPlaylist?.partTargetDurationUs?.takeIf { it>0 }?.div(1000) ?: 0L
        lowDelay = Selector.isLowLatency(url)
        if (running && lastLevel>=0) jitter = (jitter*7 + kotlin.math.abs(level-lastLevel).coerceAtMost(3000))/8
        lastLevel = if (running) level else -1
        apply(ctx,gen,rule,reserve,f?.height ?: rule?.height ?: 0,fps,part)
        // Snapshot only. Sampling here would feed the same pair twice.
        val av = lastAv ?: JSONObject().put("status","no_paired_output_clocks").put("applied",false)
        val row = JSONObject()
        val cost = Lab.visualCost()
        val prior = previousCost
        previousCost = if (running) cost else null
        val delta = DecisionFlujo.work(prior,cost,running)
        val bytes = if (delta != null && delta[0] > 0) cost[5] else 0L
        val declared = f?.averageBitrate?.takeIf { it > 0 }?.toLong() ?: -1L
        val lead = Wire.visual(gen,cost[2].toInt(),delta?.get(0) ?: 0L,delta?.get(1) ?: 0L,
            bytes,level,declared,fps)
        val advance = reserve.visualLead(if (running) lead else 0)
        if (Wire.timeline(gen) >= 0) Wire.report(row)
        ContourLab.cost(row)
        com.hfrc.ottnavigator.lab.ZapSession.report(gen,row)
        row.put("visual_mode",cost[2]).put("visual_mask",if (cost[3]<0 || bytes<=0) JSONObject.NULL else cost[3])
            .put("visual_frames_delta",delta?.get(0) ?: JSONObject.NULL)
            .put("visual_cpu_ns_delta",delta?.get(1) ?: JSONObject.NULL)
            .put("visual_texture_bytes",bytes.takeIf { it>0 } ?: JSONObject.NULL)
            .put("visual_passes",if (bytes>0) cost[4] else JSONObject.NULL)
            .put("declared_video_bps",declared.takeIf { it>0 } ?: JSONObject.NULL)
            .put("buffer_allocated_bytes",reserve.usedBytes).put("visual_lead_ms",advance)
            .put("dna_sha256",TomaDna.active?.sha ?: JSONObject.NULL)
            .put("av_sync",av)
        val status = row.optInt("v6_rejection",0)
        val flow = Wire.delivery(gen)
        val signal = DecisionFlujo.allow(original,flow>=2,ready && eligible,!canRecover,
            status != 0,attempts,level,ex.isPlaying)
        val recover = signal && (original || Wire.takeRecovery(gen))
        val state = when {
            !ex.playWhenReady -> "PAUSED"
            ex.isPlaying -> "PLAYING"
            ex.playbackState == Player.STATE_BUFFERING -> "BUFFERING"
            ex.playbackState == Player.STATE_ENDED -> "ENDED"
            ex.playbackState == Player.STATE_IDLE -> "IDLE"
            else -> "READY"
        }
        val reason = DecisionFlujo.reason(status,if (row.has("v6_balance_bytes")) row.optLong("v6_balance_bytes") else null,
            row.optBoolean("v6_low_disk"),row.optBoolean("v6_demand"),row.optString("v6_flow_state"),
            read.state.name,state=="BUFFERING")
        row.put("elapsed_ms",now).put("generation",gen).put("state",state)
            .put("continuidad",read.state.name).put("cadence",read.cadence.name)
            .put("position_ms",pos).put("video_frames",frames).put("audio_frames",audio)
            .put("dropped_frames",lost).put("speed",ex.playbackParameters.speed.toDouble())
            .put("fps",read.sourceFps ?: JSONObject.NULL).put("hz",read.panelHz ?: JSONObject.NULL)
            .put("width",f?.width ?: JSONObject.NULL).put("height",f?.height ?: JSONObject.NULL)
            .put("estimated_p95_us",read.idealP95Us ?: JSONObject.NULL)
            .put("playable_ms",level).put("target_ms",reserve.target)
            .put("json_profile",profile?.id ?: JSONObject.NULL).put("low_latency_detected",lowDelay)
            .put("delivery_policy",Selector.policyStatus(url))
            .put("lab4_profile",if (labReserve != null) ruleKey else JSONObject.NULL)
            .put("lab4_reference_s",labReserve?.targetS ?: JSONObject.NULL)
            .put("original_target_s",labReserve?.nativeTargetS ?: JSONObject.NULL)
            .put("video_mime",f?.sampleMimeType ?: JSONObject.NULL)
            .put("delivery",Selector.describe(url)).put("diagnosis",reason)
            .put("recovery",recover).put("recovery_origin",if (recover) if (original) "watch" else "flow" else JSONObject.NULL)
        val clock = pulse?.read()
        if (clock != null) {
            row.put("pts_basis","before_render").put("pts_count",clock[0])
                .put("pts_first_us",clock[1]).put("pts_last_us",clock[2])
                .put("before_render_elapsed_ns",clock[3]).put("scheduled_release_ns",clock[4])
                .put("pts_backwards",clock[5]).put("pts_equal",clock[6])
                .put("largest_pts_gap_us",clock[7]).put("largest_callback_gap_ns",clock[8])
        }
        motor924 = row
        samples.put(row)
        // Export counters only. The full row can carry provider-specific data.
        val boundaries924 = events.boundaries924
        LabStore.worker.execute {
            android.util.Log.i("CRISTALPLAY", JSONObject().put("tipo","play_stats")
                .put("build",90524).put("generation",gen).put("elapsed_ms",now)
                .put("discontinuities",boundaries924).put("state",state).put("video_frames",frames).put("dropped_frames",lost)
                .put("playable_ms",level)
                .put("fps",fps.takeIf { it.isFinite() && it>0 } ?: JSONObject.NULL)
                .put("hz",hz.takeIf { it.isFinite() && it>0 } ?: JSONObject.NULL).toString())
        }
        summary = "Reserva " + level + " ms  ·  " + row.optString("delivery") + "\n" +
            "Vídeo " + frames + "  ·  audio " + audio + "  ·  descartes " + lost + "\n" +
            reason + "  ·  " + read.state.name + "\n" +
            "Red " + metric(row,"v6_input_mbps") + " / objetivo " + metric(row,"v6_required_mbps") +
            " Mbps  ·  anticipo GL " + advance + " ms  ·  texturas " +
            (if (bytes>0) String.format(Locale.ROOT,"%.1f MiB",bytes/1048576.0) else "s/d")
        summary += "\nA/V " + (if (av.isNull("drift_us")) "s/d" else
            String.format(Locale.ROOT,"%+.1f ms",av.optLong("drift_us")/1000.0)) + " · " + av.optString("status")
        if (now-first >= 10000 || samples.length() >= 12) seal(now)
        return recover
    }

    private fun metric(row: JSONObject,key: String): String =
        row.optDouble(key).takeIf { it.isFinite() && it>=0 }?.let { String.format(Locale.ROOT,"%.2f",it) } ?: "s/d"

    // Ring capped by both time and size. Serialize on the lab worker. All export is local and explicit.
    private fun seal(now: Long) {
        val events = listener?.drain() ?: JSONArray()
        val traces = MarcaVps.drain()
        if (samples.length() == 0 && events.length() == 0 && traces == "[]") return
        val record = JSONObject().put("tipo","ventana").put("build",90524).put("generation",epoch)
            .put("start_ms",first).put("end_ms",now).put("muestras",samples).put("eventos",events)
        Arranque.current()?.let { b ->
            record.put("lab4_active",b.labActive).put("lab4_reason",b.reason)
                .put("apk_sha256",b.anatomy.apkSha256).put("payload_sha256",b.anatomy.payloadSha256)
                .put("lut_combo",b.lutCombo).put("allowed_routes",JSONArray(b.containers))
                .put("codec_order",JSONArray(b.codecs)).put("boot_scan_ms",b.anatomy.scanMs)
                .put("scan_hz",b.anatomy.displayHz).put("memory_mb",b.anatomy.memoryMb)
                .put("hevc",b.anatomy.hevcDecoder).put("hdr_display",b.anatomy.hdrPassthrough)
                .put("hevc10",b.anatomy.hevc10bit).put("av1",b.anatomy.av1Decoder)
        }
        samples = JSONArray()
        first = now
        LabStore.worker.execute {
            val line = record.put("servidor",JSONArray(traces)).toString()
            synchronized(history) {
                history.addLast(line)
                chars += line.length
                while (history.size > 180 || chars > 4*1024*1024) {
                    chars -= history.removeFirst().length
                    evictions++
                }
            }
        }
    }
    fun flush() { if (listener != null) seal(SystemClock.elapsedRealtime()) }
    fun export(out: java.io.OutputStream): Int {
        val (skipped,lines) = synchronized(history) { evictions to history.toList() }
        out.bufferedWriter(Charsets.UTF_8).use { w ->
            val trace = avTrace
            w.appendLine(JSONObject().put("tipo","control").put("build",90524).put("ventanas_descartadas",skipped)
                .put("av_queue_dropped",trace?.dropped() ?: 0L).put("av_io_errors",trace?.errors() ?: 0L)
                .put("av_rotations",trace?.rotations() ?: 0L).toString())
            for (line in lines) w.appendLine(line)
            trace?.export(w)
        }
        return lines.size
    }
}
