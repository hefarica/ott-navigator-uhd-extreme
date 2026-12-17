package com.hfrc.ottnavigator.uhdextreme.playback

import android.content.Context
import android.os.SystemClock
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.ape.crystalagent.quality.PlaybackGuard
import com.ape.crystalagent.quality.QualityMaster
import com.ape.crystalagent.quality.QualitySpine
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

/** Monotonic time controls actions. The wall clock only labels local receipts. */
internal class ApePolicy(private val master: QualityMaster) {
    private val guard = PlaybackGuard()
    private var frameCount = -1
    private var frameSince = -1L
    private var last = -1L
    private var stream = Long.MIN_VALUE
    private var profile = ""
    private var allow = false
    data class Sample(val generation: Long, val profile: String, val at: Long, val state: String,
        val position: Long, val frames: Int, val buffer: Long, val target: Int, val error: String?)
    data class Output(val generation: Long, val profile: String, val at: Long, val state: String,
        val decision: String, val reason: String, val digest: String, val floor: Int,
        val videoStill: Boolean, val allowed: Boolean) {
        fun fresh(now: Long) = now-at in 0L..2500L
        fun refill(now: Long) = fresh(now) && decision == QualitySpine.RAISE_BUFFER
        fun frozen(now: Long) = fresh(now) && allowed &&
            (decision == QualitySpine.RECOVER_ZAP || videoStill)
    }
    fun evaluate(s: Sample, unix: Long): Output? {
        if (s.generation != stream || profile != s.profile || s.at-last !in 0L..3000L) {
            guard.reset()
            frameSince = -1L
            allow = false
            stream = s.generation
            profile = s.profile
        }
        last = s.at
        val event = guard.observe(PlaybackGuard.Observed(s.state,s.position,s.buffer,s.error,s.generation,s.at))
        if (event != null) allow = event.recoveryAllowed
        if (guard.verdict()!=PlaybackGuard.Verdict.FROZEN) allow = false
        // Audio can continue to advance while the video decoder is stuck.
        if (s.state != "PLAYING" || s.frames < 0) frameSince = -1L
        else if (frameSince < 0 || frameCount != s.frames) frameSince = s.at
        frameCount = s.frames
        val still = frameSince >= 0 && s.at-frameSince >= guard.config.freezeMs
        val floor = minOf(master.floorMs(s.profile) ?: return null,s.target)
        if (floor <= 0) return null
        val facts = guard.facts(s.state,s.buffer,s.buffer >= 0,floor,s.profile,unix)
        val advice = (QualitySpine.advise(facts,master,unix) as? QualitySpine.Result.Ok)?.advice ?: return null
        return Output(stream,profile,s.at,guard.verdict().name,advice.decision,advice.reasonCode,
            advice.digest,floor,still,if (guard.verdict()==PlaybackGuard.Verdict.FROZEN) allow else still)
    }
}

/** Never queues a backlog, opens a connection, changes Hz or touches credentials. */
internal object ApeLocal {
    private val busy = AtomicBoolean()
    @Volatile private var stamp = 0L
    @Volatile private var policy: ApePolicy? = null
    @Volatile private var result: ApePolicy.Output? = null
    @Volatile private var seal = ""
    @Volatile private var status = "Preparando motor local"
    fun load(context: Context) {
        LabStore.worker.execute {
            val master = runCatching {
                context.assets.open(QualityMaster.ASSET).use { QualityMaster.parse(it.readBytes()) }
            }.getOrNull()
            if (master == null) {
                status = "Catálogo rechazado · se conserva LAB"
                return@execute
            }
            seal = master.selfSha256
            policy = ApePolicy(master)
            status = "Catálogo validado · sin muestra reciente"
        }
    }
    @Synchronized fun reset() {
        stamp++
        result = null
    }
    fun submit(p: ExoPlayer, id: String, epoch: Long, buffer: Long, target: Int, now: Long) {
        val local = policy ?: return
        val error = p.playerError?.errorCodeName
        val state = when {
            error != null -> "ERROR"
            !p.playWhenReady || p.isPlayingAd || p.playbackSuppressionReason != 0 -> "PAUSED"
            p.playbackState == Player.STATE_BUFFERING -> "BUFFERING"
            p.isPlaying -> "PLAYING"
            else -> "IDLE"
        }
        val s = ApePolicy.Sample(epoch,id,now,state,p.currentPosition,
            p.videoDecoderCounters?.renderedOutputBufferCount ?: -1,buffer,target,error)
        if (!busy.compareAndSet(false,true)) return
        val revision = stamp
        LabStore.worker.execute {
            try {
                val receipt = runCatching { local.evaluate(s,System.currentTimeMillis()/1000L) }.getOrNull()
                synchronized(this) {
                    if (revision == stamp) result = receipt
                }
            } finally { busy.set(false) }
        }
    }
    fun replenish(now: Long) = result?.refill(now) == true
    fun frozen(now: Long) = result?.frozen(now) == true
    fun summary(): String {
        val r = result?.takeIf { it.fresh(SystemClock.elapsedRealtime()) } ?: return status
        val message = when {
            r.videoStill -> "Sin cuadros nuevos"
            r.state == "STALLED" -> "Espera prolongada"
            r.state == "PAUSED" -> "Pausa"
            r.decision == QualitySpine.RAISE_BUFFER -> "Prioridad a la reserva"
            r.decision == QualitySpine.RECOVER_ZAP -> "Recuperación solicitada"
            r.decision == QualitySpine.HOLD -> "Mantener reproducción"
            else -> "Observando señal"
        }
        return "APE local · " + r.profile + " · " + message + " · umbral " + r.floor + " ms"
    }
    fun report(o: JSONObject, generation: Long, id: String, now: Long) {
        o.put("ape_master",seal)
        val r = result?.takeIf { it.generation==generation && it.profile==id && it.fresh(now) }
        o.put("ape_local",r?.decision ?: "NO_FRESH_SAMPLE")
        if (r == null) return
        o.put("ape_state",r.state)
        o.put("ape_reason",r.reason)
        o.put("ape_floor_ms",r.floor)
        o.put("ape_video_frozen",r.videoStill)
        o.put("ape_age_ms",now-r.at)
        o.put("ape_advice_digest",r.digest)
    }
}
