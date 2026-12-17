package com.hfrc.ottnavigator.uhdextreme.net

import java.io.InputStream
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.InflaterInputStream
import java.util.zip.Inflater
import java.io.PushbackInputStream

enum class Resource(private val normalTimeout: Int, private val normalRetries: Int) {
    API(4000,3), MANIFEST(6000,4), MEDIA(20000,6);
    val timeout: Int get() = ReglasHttp.current[this]?.timeout ?: normalTimeout
    val retries: Int get() = ReglasHttp.current[this]?.retries ?: normalRetries
}

data class Step(val parallel: Int, val factor: Double, val margin: Double)
data class PressurePlan(
    val steps: List<Step>, val upMs: Long, val holdMs: Long, val upPct: Int,
    val cap: Int, val capPct: Int, val maxSockets: Int, val downMargin: Double,
    val samples: Int, val upLimit: Int
)

class PressureSession(val plan: PressurePlan) {
    var level = 0
        private set
    private var since = -1L
    private var hold = -1L
    private var burst = 0
    private var bad = false
    var cause = "N0"
        private set
    val step get() = plan.steps[level]
    fun sample(now: Long, reserve: Long, target: Int, losses: Int, denied: Boolean): Boolean {
        require(target > 0)
        burst = if (losses > 0) burst+1 else 0
        val low = reserve*100L < target*30L
        val pressure = low || burst>=3
        val down = denied || (pressure && !bad)
        bad = pressure
        if (down) {
            level = if (denied) 1 else maxOf(0,level-1)
            hold = now + plan.holdMs
            since = -1
            cause = if(denied) "PROVIDER" else if(low) "BUFFER" else "DROPS"
        } else if (pressure || losses!=0 || now<hold || reserve*100L<=target*plan.upPct) {
            since=-1
        } else if (since<0 || since>now) since=now
        else if (level<plan.steps.lastIndex && now-since>=plan.upMs) {
            level++
            since=now
            cause="STABLE"
        }
        return pressure || denied || now<hold
    }
    fun prefetch(base:Int,maxSec:Int,segmentMs:Int):Int {
        val want = kotlin.math.ceil(base*step.factor).toInt()
        return if(level<3) want else minOf(want,plan.cap,
            (maxSec.toLong()*10*plan.capPct/segmentMs).toInt())
    }
}

/** Only current-session numeric accounting. No host names, tokens, titles or URL keys. */
object TomaNet {
    @Volatile var enabled = false
    @Volatile var mapped: Map<Resource,Map<String,String>> = emptyMap()
    @Volatile var prefetchMs = 0L
    @Volatile var level = 0
    @Volatile var parallel = 1
    @Volatile var ahead = 0
    @Volatile var healthy = false
    @Volatile var denials = 0
        private set
    @Volatile var rejections = 0
        private set
    @Volatile var bytes = 0L
        private set
    @Volatile var peak = 0
        private set
    private var open = 0
    private val retries = IntArray(3)
    private var denied403 = 0
    private var denied429 = 0
    @Synchronized fun begin(){
        retries.fill(0)
        denied403=0; denied429=0; rejections=0; denials=0
        bytes=0; peak=open; prefetchMs=0L; level=0; parallel=1; ahead=0; healthy=false
    }
    @Synchronized fun status(code:Int){
        if(code==403)denied403++
        if(code==429)denied429++
        if(code==403 || code==429){ denials++; level=1; parallel=1 }
        if(code in listOf(401,403,407,429))rejections++
    }
    @Synchronized fun retry(r:Resource){retries[r.ordinal]++}
    @Synchronized fun received(n:Int){if(n>0)bytes+=n}
    @Synchronized fun opened(){open++; peak=maxOf(peak,open)}
    @Synchronized fun closed(){open=maxOf(0,open-1)}
    @Synchronized fun counts()=listOf(retries[0],retries[1],retries[2],denied403,denied429,peak)
    fun name(url:String)=url.substringBefore('?').substringBefore('#').substringAfterLast('/').lowercase(Locale.ROOT)
    fun classify(url:String, linear:Boolean=false):Resource {
        val n=name(url)
        if(n in setOf("player_api.php","get.php","panel_api.php","xmltv.php","epg.php","panel","epg"))return Resource.API
        if(linear)return Resource.MEDIA
        if(n.endsWith(".m3u8") || n.endsWith(".mpd") || n.endsWith(".m3u") ||
            n.endsWith(".vtt") || n.endsWith(".srt") || n.endsWith(".ttml") ||
            n.endsWith(".xml") || n.endsWith(".json") || n.endsWith(".init") ||
            n.startsWith("init") && (n.endsWith(".mp4")||n.endsWith(".m4s")))return Resource.MANIFEST
        return Resource.MEDIA
    }
    fun range(url:String,r:Resource,linear:Boolean):Boolean {
        val n=name(url)
        return r==Resource.MEDIA && !linear && listOf(".mp4",".m4s",".m4a",".m4v",".cmfv",".cmfa",".webm",".mkv",".mov").any(n::endsWith)
    }
    private val defaults = mapOf(
        Resource.API to mapOf("Accept" to "application/json, text/plain, */*", "Accept-Language" to "es-ES,es;q=0.9",
            "Cache-Control" to "no-cache, no-store","Pragma" to "no-cache","Keep-Alive" to "timeout=25, max=200","Priority" to "u=0"),
        Resource.MANIFEST to mapOf("Accept" to "application/vnd.apple.mpegurl, application/dash+xml, */*",
            "Cache-Control" to "no-cache","Keep-Alive" to "timeout=25, max=400","Priority" to "u=1"),
        Resource.MEDIA to mapOf("Accept" to "*/*","Keep-Alive" to "timeout=30, max=1000","Priority" to "u=3")
    )
    fun headers(r:Resource, input:Map<String,String>, range:String?=null):Map<String,String>{
        val out=defaults.getValue(r).toMutableMap()
        for((k,v) in mapped[r].orEmpty()){
            val canonical=out.keys.firstOrNull {it.equals(k,true)} ?: continue
            if(v.length in 1..384 && v.all {it.code in 32..126} &&
                (canonical=="Accept" || canonical=="Accept-Language" || out[canonical]==v)) out[canonical]=v
        }
        input.entries.firstOrNull{it.key.equals("User-Agent",true)}?.let{out["User-Agent"]=it.value}
        out["Accept-Encoding"]=if(r==Resource.MEDIA)"identity" else "gzip, deflate"
        out["Connection"]="keep-alive"
        if(r==Resource.MEDIA){
            if(range!=null)out["Range"]=range
            if(input.any{it.key.equals("Icy-MetaData",true)&&it.value=="1"})out["Icy-MetaData"]="1"
        }
        return out
    }
    fun decode(stream:InputStream,encoding:String?):InputStream=when(encoding?.lowercase(Locale.ROOT)?.trim()){
        "gzip","x-gzip"->GZIPInputStream(stream)
        "deflate"->{
            val s=PushbackInputStream(stream,2)
            val a=s.read();val b=s.read()
            if(b>=0)s.unread(b)
            if(a>=0)s.unread(a)
            val raw=!(a>=0 && b>=0 && (a and 15)==8 && ((a shl 8)+b)%31==0)
            if(!raw) InflaterInputStream(s) else object:InflaterInputStream(s,Inflater(true)){
                override fun close(){try{super.close()}finally{inf.end()}}
            }
        }
        else->stream
    }
}
