package com.hfrc.ottnavigator.uhdextreme.playback

import android.content.SharedPreferences
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.HttpsURLConnection

internal data class CoachOptions(
    val url: String = "", val model: String = "", val key: String = "",
    val bot: String = "", val chat: String = "",
    val inference: Boolean = false, val telegram: Boolean = false, val receive: Boolean = false,
) {
    fun validate() {
        if (inference) {
            val endpoint = URL(url)
            require(endpoint.protocol == "https" && endpoint.host.isNotBlank() &&
                endpoint.userInfo == null && endpoint.query == null && endpoint.ref == null)
            require(model.isNotBlank() && key.isNotBlank() && key.none { it.isISOControl() })
        }
        if (telegram || receive) {
            require(bot.matches(Regex("[0-9]{5,16}:[A-Za-z0-9_-]{25,100}")))
            require(chat.matches(Regex("[1-9][0-9]{3,16}")))
        }
    }
    override fun toString() = "CoachOptions(redacted)"
}

internal enum class Advice { AUTO, STABLE, DETAIL }
internal object CoachCommands {
    fun parse(value: String): Advice? = when (value.trim().lowercase()) {
        "auto","/auto" -> Advice.AUTO
        "estable","/estable","stable" -> Advice.STABLE
        "detalle","/detalle","detail" -> Advice.DETAIL
        else -> null
    }
    fun accepts(chat: String, from: String, type: String, allowed: String): Boolean =
        type == "private" && allowed.isNotEmpty() && chat == allowed && from == allowed
}

/** Local online estimates. The remote path only receives a fixed collection of aggregate counters.
 * No URL, credential, channel, frame, log, prompt or imported JSON is in that payload.
 */
internal object PlaybackCoach {
    @Volatile var options = CoachOptions()
        private set
    @Volatile var advice = Advice.AUTO
        private set
    @Volatile var summary = "Sin muestras de reproducción"
        private set
    @Volatile var lastAction = "Control local"
        private set
    @Volatile var risk = 0.0
        private set
    private var ticks = 0L
    private var prevDrops = 0L
    private var prevReserve = 0L
    private var lastPoll = -100_000L
    private var lastLlm = -600_000L
    private var lastNote = -600_000L
    private var lastTick = -1000L
    @Volatile private var offset = 0L
    @Volatile private var enabledAt = Long.MAX_VALUE
    private val busy = AtomicBoolean()
    private val net = Executors.newSingleThreadExecutor { Thread(it,"lab-feedback") }

    @Synchronized fun restore(p: SharedPreferences) {
        fun field(k: String) = p.getString(k,"").orEmpty()
        ticks = p.getLong("ticks",0)
        risk = p.getFloat("risk",0f).toDouble()
        val opt = CoachOptions(field("endpoint"),field("model"),field("key"),field("bot"),field("chat"),
            p.getBoolean("llm",false),p.getBoolean("tg",false),p.getBoolean("receive",false))
        opt.validate()
        options = opt
        enabledAt = System.currentTimeMillis()/1000
    }

    @Synchronized fun save(opt: CoachOptions) {
        opt.validate()
        val p = checkNotNull(LabStore.prefs)
        // A changed destination always needs a newly supplied credential.
        if (opt.inference && options.url != opt.url && options.key.isNotBlank()) require(options.key != opt.key)
        check(p.edit().putString("endpoint",opt.url).putString("model",opt.model).putString("key",opt.key)
            .putString("bot",opt.bot).putString("chat",opt.chat).putBoolean("llm",opt.inference)
            .putBoolean("tg",opt.telegram).putBoolean("receive",opt.receive).commit())
        options = opt
        enabledAt = System.currentTimeMillis()/1000
        offset = 0
        advice = Advice.AUTO
        lastAction = "Preferencias guardadas"
        lastNote = -600_000
    }

    @Synchronized fun command(value: String): Boolean {
        val next = CoachCommands.parse(value) ?: return false
        advice = next
        lastAction = "Modo " + next.name
        return true
    }

    @Synchronized fun sample(ms: Long, drops: Long, playing: Boolean, thermal: String, rate: Long, elapsed: Long) {
        val now = SystemClock.elapsedRealtime()
        if (now-lastTick < 950L) return
        lastTick = now
        val lost = (drops-prevDrops).coerceAtLeast(0)
        val fall = prevReserve-ms
        prevReserve = ms
        prevDrops = drops
        val alarm = elapsed > 4500L && (!playing || ms < 2200 || lost > 0 || fall > 1600)
        risk = 0.95*risk + if (alarm) 0.05 else 0.0
        ticks++
        summary = "LAB " + LabStore.current + " · reserva " + ms/1000 + " s · pérdidas " + drops +
            " · riesgo " + (risk*100).toInt() + "% · " + ticks + " muestras"
        if (ticks%60L == 0L) {
            val count = ticks
            val estimate = risk.toFloat()
            LabStore.worker.execute {
                LabStore.prefs?.edit()?.putLong("ticks",count)?.putFloat("risk",estimate)?.apply()
            }
        }
        val o = options
        val poll = o.receive && now-lastPoll >= 15_000
        val ask = o.inference && now-lastLlm >= (if (alarm) 90_000 else 300_000)
        val tell = o.telegram && now-lastNote >= (if (alarm) 60_000 else 600_000)
        if (!(poll || ask || tell) || !busy.compareAndSet(false,true)) return
        if (poll) lastPoll = now
        if (ask) lastLlm = now
        if (tell) lastNote = now
        val profile = LabStore.current
        val score = risk
        net.execute {
            try {
                if (o !== options) return@execute
                var manual = false
                var status = false
                if (poll) runCatching {
                    val arr = telegram(o,"getUpdates",JSONObject().put("offset",offset)
                        .put("limit",20).put("timeout",0).put("allowed_updates",JSONArray().put("message"))).getJSONArray("result")
                    for (i in 0 until arr.length()) {
                        if (o !== options) break
                        val item = arr.getJSONObject(i)
                        offset = item.getLong("update_id")+1
                        val msg = item.optJSONObject("message") ?: continue
                        val chat = msg.optJSONObject("chat") ?: continue
                        val from = msg.optJSONObject("from") ?: continue
                        val date = msg.optLong("date")
                        if (date < enabledAt || System.currentTimeMillis()/1000-date !in 0..90 ||
                            from.optBoolean("is_bot") || msg.has("forward_origin") ||
                            !CoachCommands.accepts(chat.optString("id"),from.optString("id"),chat.optString("type"),o.chat)) continue
                        val text = msg.optString("text")
                        if (text == "/estado") status = true
                        if (command(text)) manual = true
                    }
                }.onFailure { lastAction="Telegram sin conexión o bot ocupado" }
                if (ask && !manual && o === options) runCatching {
                    val facts = JSONObject().put("profile",profile).put("reserveMs",ms).put("drops",lost)
                        .put("playing",playing).put("thermal",thermal).put("bps",rate).put("risk",score)
                    val messages = JSONArray()
                        .put(JSONObject().put("role","system").put("content",
                            "Only tune playback. Reply exactly AUTO, STABLE or DETAIL. Prioritize continuity."))
                        .put(JSONObject().put("role","user").put("content",facts.toString()))
                    val answer = post(o.url,JSONObject().put("model",o.model).put("messages",messages)
                        .put("max_tokens",16),o.key).getJSONArray("choices")
                        .getJSONObject(0).getJSONObject("message").getString("content")
                    if (o === options && !command(answer)) lastAction="Respuesta fuera del control de vídeo"
                }.onFailure { lastAction="LLM no disponible. Continúa el control local" }
                if (o.telegram && (tell || manual || status || ask) && o === options) runCatching {
                    telegram(o,"sendMessage",JSONObject().put("chat_id",o.chat).put("text",summary+" · "+lastAction))
                }.onFailure { lastAction="No se entregó el aviso de Telegram" }
            } finally { busy.set(false) }
        }
    }

    private fun telegram(o: CoachOptions, method: String, body: JSONObject) =
        post("https://api.telegram.org/bot"+o.bot+"/"+method,body,"")

    private fun post(url: String, body: JSONObject, token: String): JSONObject {
        val c = URL(url).openConnection() as HttpsURLConnection
        return try {
            c.instanceFollowRedirects = false
            c.requestMethod = "POST"
            c.connectTimeout = 3500
            c.readTimeout = 5000
            c.doOutput = true
            c.useCaches = false
            c.setRequestProperty("Content-Type","application/json")
            if (token.isNotEmpty()) c.setRequestProperty("Authorization","Bearer "+token)
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            check(c.responseCode in 200..299)
            val bytes = java.io.ByteArrayOutputStream()
            c.inputStream.use {
                val block = ByteArray(4096)
                while (true) {
                    val n = it.read(block)
                    if (n < 0) break
                    require(bytes.size()+n <= 131072)
                    bytes.write(block,0,n)
                }
            }
            JSONObject(bytes.toString("UTF-8"))
        } finally { c.disconnect() }
    }
}
