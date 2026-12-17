package com.hfrc.ottnavigator.uhdextreme.playback

import android.os.SystemClock
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.exoplayer.ExoPlayer
import com.hfrc.ottnavigator.uhdextreme.net.*
import org.json.JSONObject
import kotlin.math.min

/** Counters and the ABR override belong to one foreground player generation. */
object TomaRuntime {
    @JvmStatic fun revision()=TomaDna.revision
    private var epoch = Long.MIN_VALUE
    private var pressure:PressureSession?=null
    private var owner:ExoPlayer?=null
    private var start=0L
    private var previousTime=0L
    private var previousBytes=0L
    private var peakMbps=0.0
    private var low=Long.MAX_VALUE
    private var ticks=0
    private var totalLevel=0
    private var peakLevel=0
    private var totalPrefetch=0
    private var lastDenied=0
    private var forced=0
    private var weak=0
    private var dropSum=0
    private var applied:TrackSelectionOverride?=null
    private val tried=mutableSetOf<Int>()
    private var window=0L
    private var windowNumber=0
    private var windowLost=0
    private val intervals=ArrayList<Long>(650)
    private var lastFrame=0L
    private var latest=""
    private var currentKey=""
    @JvmStatic fun direct()=TomaDna.preferNative()
    @JvmStatic fun reset(){
        ApeLocal.reset()
        ContourLab.reset()
        val p=owner
        if(p!=null && applied!=null) runCatching {
            p.trackSelectionParameters=p.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO).build()
        }
        owner=null
        pressure=null
        applied=null
        epoch=Long.MIN_VALUE
        TomaNet.begin()
        synchronized(intervals){intervals.clear();lastFrame=0}
    }
    @JvmStatic fun frame(timeNs:Long) {
        if(!TomaNet.enabled || timeNs<=0)return
        synchronized(intervals){
            val dt=timeNs-lastFrame
            if(lastFrame>0 && dt>0 && intervals.size<2400)intervals.add(dt)
            lastFrame=timeNs
        }
    }
    private fun choose(p:ExoPlayer, rule:DnaRule, pressure:PressureSession, danger:Boolean, mbps:Double):Int {
        val group=p.currentTracks.groups.firstOrNull{it.type==C.TRACK_TYPE_VIDEO && it.isSelected} ?: return -1
        val sorted=(0 until group.length).filter{group.isTrackSupported(it)}.sortedWith(
            compareBy<Int>({group.getTrackFormat(it).height},{group.getTrackFormat(it).bitrate}))
        val rank=sorted.indexOfFirst{group.isTrackSelected(it)}
        if(rank<0)return -1
        tried+=rank
        if(sorted.size<2)return rank
        val top=sorted.lastIndex
        val bitrate=group.getTrackFormat(sorted[rank]).bitrate
        val plan=pressure.plan
        val rate=mbps*1000000
        weak=if(danger && (bitrate<=0 || rate<bitrate*plan.downMargin || pressure.cause!="BUFFER"))weak+1 else 0
        val n=pressure.level
        val canvasFloor=if(rule.route=="playback_native")0 else sorted.indexOfFirst {
            val f=group.getTrackFormat(it)
            f.height>=rule.height && f.width>=rule.width
        }.let{if(it<0)top else it}
        val floor=maxOf(top-1,canvasFloor)
        val want=when{
            danger && weak>=plan.samples -> -1
            danger -> return rank
            n==0 -> -1
            n>=3 -> top
            rate>=group.getTrackFormat(sorted[top]).bitrate*pressure.step.margin -> top
            else -> maxOf(rank,floor)
        }
        if(want<0) {
            if(applied!=null) {
                p.trackSelectionParameters=p.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO).build()
                applied=null
            }
            return rank
        }
        val change=TrackSelectionOverride(group.mediaTrackGroup,sorted[want])
        val force=n>=4 && rank<top && forced<plan.upLimit
        if(change!=applied || force){
            if(force){forced++;Log.i("UHDTOMA","FORCED_UPGRADE index="+top)}
            p.trackSelectionParameters=p.trackSelectionParameters.buildUpon().setOverrideForType(change).build()
            applied=change
        }
        return rank
    }
    @JvmStatic fun tick(p:ExoPlayer,generation:Long,ts:Boolean,buffer:Long,delta:Int,direct:Boolean,hint:Float,observed:Double){
        val dna=TomaDna.active ?: return
        val policy=dna.plan
        val key=LabStore.current.takeIf{it in dna.rules} ?: "P4"
        val rule=dna.rules.getValue(key)
        if(currentKey!=key){
            ApeLocal.reset()
            TomaNet.mapped=rule.headers
            currentKey=key
        }
        if(policy==null){
            TomaNet.level=0
            TomaNet.parallel=1
            TomaNet.ahead=0
            TomaNet.prefetchMs=0
            Log.i("UHDTOMA","dna_estado=ADN_PASIVO dna_sha256="+dna.sha+" profile="+key+" target_ms="+rule.targetMs)
            return
        }
        val now=SystemClock.elapsedRealtime()
        if(owner!==p || epoch!=generation || pressure?.plan!==policy){
            ContourLab.reset()
            ApeLocal.reset()
            owner=p;epoch=generation;pressure=PressureSession(policy)
            start=now;previousTime=now;window=now;windowNumber=0;windowLost=0
            low=Long.MAX_VALUE;previousBytes=TomaNet.bytes;peakMbps=0.0
            lastDenied=0;forced=0;weak=0;dropSum=0;ticks=0;totalLevel=0;peakLevel=0;totalPrefetch=0
            tried.clear();applied=null
            synchronized(intervals){intervals.clear();lastFrame=0L}
        }
        ApeLocal.submit(p,key,generation,buffer,rule.targetMs,now)
        ContourLab.sample(p,key,rule,now,delta,buffer,direct,observed)
        val state=checkNotNull(pressure)
        val measured=(TomaNet.bytes-previousBytes).coerceAtLeast(0L)*.008/(now-previousTime).coerceAtLeast(1L)
        previousTime=now;previousBytes=TomaNet.bytes
        peakMbps=maxOf(peakMbps,measured)
        val denied=TomaNet.denials
        val danger=state.sample(now,buffer,rule.targetMs,delta,denied!=lastDenied)
        lastDenied=denied
        TomaNet.mapped=rule.headers
        TomaNet.level=state.level
        TomaNet.parallel=if(ts)1 else min(state.step.parallel,policy.maxSockets)
        TomaNet.healthy=buffer*100>rule.targetMs*30
        TomaNet.ahead=if(state.level>=2)2 else 0
        val prefetch=if(ts)0 else state.prefetch(rule.segments,rule.maxSec,rule.segmentMs)
        TomaNet.prefetchMs=prefetch.toLong()*rule.segmentMs
        val index=choose(p,rule,state,danger,measured)
        ticks++;totalLevel+=state.level;peakLevel=maxOf(peakLevel,state.level);totalPrefetch+=prefetch
        low=minOf(low,buffer);dropSum+=delta.coerceAtLeast(0);windowLost+=delta.coerceAtLeast(0)
        val counts=TomaNet.counts()
        val close=now-window>=10000
        val periods=if(close) synchronized(intervals){val copy=intervals.sorted();intervals.clear();copy} else emptyList()
        val receipt=JSONObject().apply {
            ContourLab.report(this)
            ApeLocal.report(this,generation,key,now)
            put("generation",epoch);put("dna_sha256",dna.sha);put("dna_estado",dna.status);put("profile",key)
            put("mbps_utiles",if(TomaNet.bytes==0L)JSONObject.NULL else TomaNet.bytes*.008/maxOf(1L,now-start))
            put("mbps_pico",if(TomaNet.bytes==0L)JSONObject.NULL else peakMbps)
            put("catalog_revision",revision());put("profiles",dna.records.size);put("values_read",dna.fields)
            put("target_ms",rule.targetMs);put("canvas_requested",rule.width.toString()+"x"+rule.height)
            put("stages_requested",rule.stages.size);put("nominal_fps",rule.nominal)
            put("prefetch_ms",TomaNet.prefetchMs);put("read_ahead_extra",TomaNet.ahead)
            put("variantes_probadas",tried.size);put("indice_final",index);put("forced_upgrades",forced)
            put("pressure_level",state.level);put("pressure_level_medio",totalLevel.toDouble()/ticks)
            put("pressure_level_max",peakLevel);put("cause",state.cause)
            put("sockets_picos",JSONObject.NULL);put("http_bodies_peak",counts[5])
            put("parallel_limit",TomaNet.parallel);put("prefetch_goal_avg",totalPrefetch.toDouble()/ticks)
            put("prefetch_medio",JSONObject.NULL);put("ts_serial",ts)
            put("retries_h1",counts[0]);put("retries_h2",counts[1]);put("retries_h3",counts[2])
            put("403",counts[3]);put("429",counts[4]);put("reserva_min",low)
            put("descartes_por_intervalo",if(delta<0)JSONObject.NULL else delta);put("drops_session",dropSum)
            put("intervalos_gt30ms",JSONObject.NULL);put("p95_intervalo",JSONObject.NULL)
            put("provider_fps",if(hint>0)hint else JSONObject.NULL)
            put("pts_fps",if(observed>0)observed else JSONObject.NULL)
            put("presentation_path",if(direct)"playback_native" else "player_surface")
            put("presented_size",JSONObject.NULL)
            if(direct && TomaDna.preferNative())put("fallback","low_ram_unconfirmed_gpu")
            if(close){
                put("window",++windowNumber);put("window_ms",now-window);put("window_drops",windowLost)
                put("scheduled_intervals",periods.size)
                if(periods.isNotEmpty()){
                    put("scheduled_gt30ms",periods.count{it>30000000L})
                    put("scheduled_p95_ms",periods[(periods.size*95-1)/100]/1e6)
                }
            }
        }
        if(close){window=now;windowLost=0}
        latest=receipt.toString()
        TomaDna.last="TOMA 3.0 · "+key+" · N"+state.level+(if(ts)" · TS_SERIAL" else " · segmentos")+" · reserva "+buffer/1000+" s"
        Log.i("UHDTOMA",latest)
    }
}
