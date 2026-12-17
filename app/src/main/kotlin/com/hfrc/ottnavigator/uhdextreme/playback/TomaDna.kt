package com.hfrc.ottnavigator.uhdextreme.playback

import android.content.Context
import android.util.Log
import com.hfrc.ottnavigator.uhdextreme.net.*
import org.json.JSONObject
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

internal data class DnaRule(val route:String,val width:Int,val height:Int,val nominal:Double,
    val targetMs:Int,val segmentMs:Int,val segments:Int,val maxSec:Int,val stableFrames:Int,
    val stages:List<String>,val headers:Map<Resource,Map<String,String>>)
internal data class UhdReceiptProfile(val sha:String,val status:String,val plan:PressurePlan?,
    val rules:Map<String,DnaRule>,val unknown:Int,val version:String,val metadata:JSONObject,
    val records:List<JSONObject>,val fields:Int)

internal object TomaDna {
    const val NAME="lab-3.json"
    const val PIN="488fef17f3030a8898ac0fe4c0d6897afce46c5ed34e9a47c3ed122f4efe6493"
    @Volatile var active:UhdReceiptProfile?=null
        private set
    @Volatile var last="Preparando TOMA"
    @Volatile var revision=0L
        private set
    private lateinit var backup:ByteArray
    private var embedded:Pair<LabPolicy,UhdReceiptProfile>?=null
    private fun hash(data:ByteArray)=MessageDigest.getInstance("SHA-256").digest(data).joinToString(""){"%02x".format(it)}
    fun changed(profile:String) {
        val d=active ?: return
        val id=profile.takeIf{it in d.rules} ?: LabStore.current.takeIf{it in d.rules} ?: "P4"
        ContourLab.reset()
        TomaNet.mapped=d.rules.getValue(id).headers
        TomaNet.begin()
        revision++
        last=d.status+" · "+d.sha.take(12)+" · "+profile
        Log.i("UHDDNA","change="+revision+" dna_sha256="+d.sha+" profile="+profile+" fields="+d.fields)
    }
    fun classic(data:ByteArray):LabPolicy {
        val doc=JSONObject(data.toString(Charsets.UTF_8).removePrefix("\uFEFF"))
        val policy=LabPolicy.parse(data)
        val objects=LabPolicy.ids.map{doc.getJSONObject("profiles").getJSONObject(it)}
        val rules=objects.associate { p->
            val id=p.getString("id")
            val rule=policy.rules.getValue(id)
            val o=p.getJSONObject("output_scale")
            val canvas=o.getJSONArray("canvas_px")
            val stages=p.getJSONObject("image_engine").optJSONArray("requested_stages")
            val values=List(stages?.length()?:0){stages!!.getString(it)}
            val settings=p.getJSONObject("settings")
            id to DnaRule(o.getString("route"),canvas.getInt(0),canvas.getInt(1),
                p.optJSONObject("source_truth")?.optDouble("declared_fps",0.0)?:0.0,rule.targetMs,
                rule.buffer.segmentMs,rule.buffer.prefetchSegments,settings.optInt("bufferMaxSec",rule.buffer.maxMs/1000),
                p.optJSONObject("crystal")?.optInt("stableFrames",0)?:0,values,emptyMap())
        }
        val checked=UhdReceiptProfile(hash(data),"ADN_PASIVO",null,rules,0,policy.version,
            doc.getJSONObject("_meta"),objects,policy.values)
        return apply(policy to checked)
    }
    private var loaded=false
    private var small=false
    fun preferNative():Boolean {
        val a=active?:return false
        return small && a.plan!=null && a.rules.values.all{it.stages.isEmpty()} && !ContourLab.enabled()
    }
    private fun validateJson(bytes:ByteArray,fallback:Boolean):Pair<LabPolicy,UhdReceiptProfile> {
        require(bytes.size in 32..4194304){"size"}
        val digest=hash(bytes)
        val root=JSONObject(bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF"))
        val meta=root.getJSONObject("_meta")
        val version=meta.getString("version")
        val rev=version.substringAfterLast(' ').split('.')
        require(rev.size>=2 && rev.all {it.toIntOrNull()!=null} && rev.first().toInt()>=3){"version"}
        val profiles=root.getJSONObject("profiles")
        require(profiles.keys().asSequence().toSet()==LabPolicy.ids.toSet()){"profiles"}
        var unknown=0
        fun scan(o:JSONObject, allowed:String){
            val set=allowed.split(" ").toSet()
            unknown+=o.keys().asSequence().count{it !in set}
        }
        scan(root,"_meta profiles _referencia_lab")
        scan(meta,"version fecha tipo _fuentes _assets _contrato _alcance_apk network_pressure quality_ceiling")
        val network=meta.optJSONObject("network_pressure")
        val plan=if(network==null || !network.optBoolean("enabled",true))null else {
            require(network.getString("schema")=="ape.net.pressure/1"&&network.getBoolean("ts_force_serial")){"network_pressure"}
            val q=meta.getJSONObject("quality_ceiling")
            require(q.getString("schema")=="ape.quality.ceiling/1"&&q.getString("abr_min_index")=="penultimate"
                &&q.getString("abr_max_index")=="last"&&q.getBoolean("never_below_canvas")){"quality_ceiling"}
            val ladder=network.getJSONArray("ladder")
            require(ladder.length()==6){"ladder length"}
            val steps=List(6){i->
                val e=ladder.getJSONObject(i)
                require(e.getInt("n")==i && e.getInt("parallel") in 1..4 &&
                    e.getDouble("prefetch_mul") in 1.0..3.5 && e.getDouble("abr_up_margin") in 0.35..1.0){"ladder step"}
                Step(e.getInt("parallel"),e.getDouble("prefetch_mul"),e.getDouble("abr_up_margin"))
            }
            val up=network.getJSONObject("up_requires")
            require(up.getInt("drops_window")==0){"drops"}
            PressurePlan(steps,network.getLong("up_after_s")*1000,network.getLong("down_hold_s")*1000,
                up.getInt("reserve_pct_min"),network.getInt("prefetch_cap_segments"),network.getInt("prefetch_cap_pct_of_buffer"),
                network.getInt("max_sockets_per_host"),q.getDouble("down_switch_margin"),q.getInt("down_switch_samples"),
                q.getInt("forced_upgrade_per_session")).also{
                    require(it.upMs==20000L && it.holdMs==12000L && it.upPct==60 && it.cap in 1..12 &&
                        it.capPct in 1..60 && it.maxSockets in 1..4 && it.samples==3 && it.upLimit in 0..1 &&
                        it.downMargin==1.15){"pressure bounds"}
                }
        }
        val rules=LabPolicy.ids.associateWith {id->
            val p=profiles.getJSONObject(id)
            scan(p,"id buffer_policy source_truth output_scale image_engine settings prefetch_config hlsjs headers crystal _comparacion _referencia_multiescalon")
            val b=p.getJSONObject("buffer_policy")
            val e=b.getJSONObject("effective")
            val s=p.getJSONObject("settings")
            val goal=e.getLong("target_s")*1000L
            require(goal in e.getLong("min_ms")..e.getLong("max_ms") && goal==e.getLong("target_ms") &&
                e.getLong("exo_min_ms") in 0..e.getLong("exo_max_ms")){"buffer "+id}
            require(s.getLong("bandwidth_floor")>0 && s.getLong("bandwidth_floor")<s.getLong("bandwidth_target") &&
                s.getLong("bandwidth_target")<s.getLong("bandwidth_max")){"bandwidth "+id}
            val o=p.getJSONObject("output_scale")
            val route=o.getString("route")
            val c=o.getJSONArray("canvas_px")
            val pair=when(route){
                "prefer_6k"->5760 to 3240
                "prefer_4k"->3840 to 2160
                "playback_native"->o.getJSONArray("real_source_px").let{it.getInt(0) to it.getInt(1)}
                else->error("route "+id)
            }
            require(c.length()==2 && c.getInt(0)==pair.first && c.getInt(1)==pair.second){"canvas "+id}
            val stages=p.getJSONObject("image_engine").getJSONArray("requested_stages").let{a->List(a.length()){a.getString(it)}}
            require(stages.toSet().size==stages.size){"duplicate stage "+id}
            val frames=p.getJSONObject("crystal").getInt("stableFrames")
            require(frames>0){"stableFrames "+id}
            val h=p.optJSONObject("headers") ?: JSONObject()
            scan(h,"h1 h2 h3")
            val sets=Resource.values().associateWith {kind->
                val group=h.optJSONObject("h"+(kind.ordinal+1))?:JSONObject()
                group.keys().asSequence().associateWith{group.getString(it)}
            }
            val seg=(b.getJSONObject("policy").getDouble("segment_duration_s")*1000).toInt()
            require(seg in 250..30000 && e.getInt("prefetch_segments") in 1..64 && s.getInt("bufferMaxSec")>0){"prefetch "+id}
            DnaRule(route,pair.first,pair.second,p.getJSONObject("source_truth").optDouble("declared_fps",0.0),
                goal.toInt(),seg,e.getInt("prefetch_segments"),s.getInt("bufferMaxSec"),frames,stages,sets)
        }
        val parsed=LabPolicy.parse(bytes)
        require(parsed.rules.all{(id,r)->r.targetMs==rules.getValue(id).targetMs}){"effective target"}
        val state=if(fallback)"DNA_FALLBACK" else if(plan==null)"ADN_PASIVO" else "DNA_OK"
        return parsed to UhdReceiptProfile(digest,state,plan,rules,unknown,version,meta,LabPolicy.ids.map{profiles.getJSONObject(it)},parsed.values)
    }
    @Synchronized fun bundled(context:Context):LabPolicy{
        if(!loaded){
            val am=context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
            val ram=android.app.ActivityManager.MemoryInfo().also{am.getMemoryInfo(it)}
            small=am.isLowRamDevice || ram.totalMem in 1L..2147483648L
            val primary=runCatching {
                validateJson(context.assets.open(NAME).use{it.readBytes()},false).also{require(it.second.sha==PIN){"seal"}}
            }.onFailure{Log.w("UHDDNA","primary rejected "+it.javaClass.simpleName)}
            backup=context.assets.open("toma-backup.gz").use{GZIPInputStream(it).readBytes()}
            require(hash(backup)==PIN){"backup seal"}
            embedded=primary.getOrNull() ?: validateJson(backup,true)
            loaded=true
        }
        return apply(checkNotNull(embedded))
    }
    fun imported(data:ByteArray)=validateJson(data,false)
    fun fallback():LabPolicy=apply(validateJson(backup,true))
    fun apply(checked:Pair<LabPolicy,UhdReceiptProfile>):LabPolicy{
        val d=checked.second
        TomaNet.begin()
        TomaNet.mapped=d.rules.getValue("P4").headers
        TomaNet.enabled=true
        active=d
        ContourLab.reset()
        last=d.status+" · "+d.sha.take(12)+" · 12 perfiles"
        Log.i("UHDDNA","dna_sha256="+d.sha+" dna_estado="+d.status+" profiles="+d.rules.size+" unknown="+d.unknown)
        return checked.first
    }
}
