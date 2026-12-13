package com.hfrc.ottnavigator.uhdextreme.ingest

import com.hfrc.ottnavigator.uhdextreme.net.*
import java.io.BufferedInputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.zip.GZIPInputStream

internal data class HomeProgramme(
    val streamId: Int, val title: String, val start: Long, val end: Long,
    val description: String = "", val category: String = "", val artwork: String? = null,
    val homeTeam: String? = null, val awayTeam: String? = null,
    val homeBadge: String? = null, val awayBadge: String? = null,
) {
    // Image links can carry private query parameters.
    override fun toString() = "HomeProgramme(start=$start,end=$end)"
}

internal object HomeGuide {
    private val sports = Regex("sport|deport|f[uú]tbol|football|soccer|premier|liga|espn|dazn|bein|champions|ucl\\b", RegexOption.IGNORE_CASE)

    private val fraction = Regex("""\.\d+(?=[Z+-])""")
    private val offset = Regex("""([+-]\d\d):(\d\d)$""")
    private val isoClock = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("yyyy-MM-dd HH:mm:ssZ",Locale.US).apply { isLenient = false }
    }

    // Xtream epoch seconds/milliseconds or a timestamp with an explicit zone.
    internal fun epoch(value: String?): Long? {
        val s = value?.trim() ?: return null
        s.toLongOrNull()?.let { return if (it > 10_000_000_000L) it / 1000 else it }
        if (s.length !in 20..36) return null
        val basic = s.replace('T',' ').replace(fraction, "")
        val iso = if (basic.endsWith('Z')) basic.dropLast(1)+"+0000" else basic.replace(offset, "$1$2")
        val pos = ParsePosition(0)
        return isoClock.get()?.parse(iso,pos)?.time?.takeIf { pos.index == iso.length }?.div(1000L)
    }

    internal fun valid(from: Long, end: Long, now: Long) =
        from > 0 && end > now && end > from && from < now + 8*3600

    private fun eligible(s: XtreamLiveStream) =
        s.streamId > 0 && s.isAdult == 0 && !s.streamType.equals("radio", true)

    /** No I/O. The caller owns invalidation on a change of account or catalogue. */
    fun cached(input: IngestUiState, now: Long): List<HomeProgramme> {
        if (!input.connected || (!input.metadata.hasChannels && input.epgListings.isEmpty())) return emptyList()
        val result = ArrayList<HomeProgramme>()
        for (s in input.streams) {
            if (!eligible(s)) continue
            val channel = input.metadata.channel(s.streamId)
            if (channel != null) for (entry in listOfNotNull(channel.current, channel.next)) {
                val from = epoch(entry.start) ?: continue
                val end = epoch(entry.end) ?: continue
                val title = entry.title?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                if (valid(from,end,now)) result.add(HomeProgramme(s.streamId,title.take(256),from,end,
                    entry.description.orEmpty().take(768),channel.category.orEmpty().take(128),entry.artwork,
                    entry.homeTeam,entry.awayTeam,entry.homeBadge,entry.awayBadge))
            }
            if (input.selectedStream?.streamId == s.streamId) for (entry in input.epgListings) {
                val from = epoch(entry.startTimestamp) ?: continue
                val end = epoch(entry.stopTimestamp) ?: continue
                if (valid(from,end,now) && entry.title.isNotBlank()) result.add(HomeProgramme(s.streamId,
                    entry.title.take(256),from,end,entry.description.take(768),channel?.category.orEmpty()))
            }
        }
        return result.distinctBy { it.streamId to it.start }
    }

    /** Worker only. Fetch programme metadata, never a playlist, media URL or artwork. */
    fun refresh(input: IngestUiState, now: Long, allowed: () -> Boolean, channelHint: Regex? = null): List<HomeProgramme> {
        val hint = channelHint ?: sports
        if (!input.connected || input.streams.isEmpty() || !allowed()) return emptyList()
        val deadline = System.nanoTime() + 8_000_000_000L
        fun check() {
            if (Thread.currentThread().isInterrupted || !allowed() || System.nanoTime() - deadline >= 0)
                throw InterruptedIOException("home inactive")
        }
        val result = ArrayList<HomeProgramme>()
        try {
            val groups = input.categories.filter { hint.containsMatchIn(it.categoryName) }.map { it.categoryId }.toSet()
            val picks = ArrayList<Int>()
            val ids = HashMap<String,MutableList<Int>>()
            input.streams.forEachIndexed { index, s ->
                if (index % 128 == 0) check()
                if (!eligible(s)) return@forEachIndexed
                val key = s.epgChannelId.trim().ifEmpty { input.metadata.channel(s.streamId)?.epgId.orEmpty().trim() }
                if (key.length in 1..256 && key != "0" && !key.equals("null",true)) {
                    ids.getOrPut(key) { ArrayList() }.add(s.streamId)
                }
                if (picks.size < 3 && s.streamId !in picks && (groups.contains(s.categoryId) ||
                        s.categoryIds.any { it in groups } || hint.containsMatchIn(s.name))) picks.add(s.streamId)
            }
            if (ids.isNotEmpty()) {
                val url = XtreamUrls.xmltvUrl(input.baseUrl,input.username,input.password)
                val status = request(url,true,::check) { stream ->
                    result.addAll(HomeGuideXml.read(stream,ids,now,::check))
                }
                // No extra pressure after denial, throttling, transport failure or 5xx.
                if (status !in listOf(200,204,404,410)) return emptyList()
            }
            if (result.isEmpty()) for (id in picks) {
                check()
                val url = XtreamUrls.playerApiUrl(input.baseUrl) + "?username=" + XtreamUrls.encode(input.username) +
                    "&password=" + XtreamUrls.encode(input.password) + "&action=get_short_epg&stream_id=$id&limit=4"
                val status = request(url,false,::check) { stream ->
                    result.addAll(short(stream.bufferedReader(Charsets.UTF_8).readText(),id,now))
                }
                if (status != 200) break
            }
        } catch (_: Exception) {
            // Keep any completed short responses. Never publish raw provider errors.
        }
        return if (allowed() && !Thread.currentThread().isInterrupted) result.distinctBy { it.streamId to it.start }
            else emptyList()
    }

    internal fun short(json: String, id: Int, now: Long): List<HomeProgramme> {
        val root = Json.parse(json) as? JsonValue.Obj ?: return emptyList()
        val rows = root.fields["epg_listings"] as? JsonValue.Arr ?: return emptyList()
        return rows.items.take(8).mapNotNull { item ->
            val row = item as? JsonValue.Obj ?: return@mapNotNull null
            fun value(key: String) = when (val x = row.fields[key]) {
                is JsonValue.Str -> x.value
                is JsonValue.Num -> x.raw
                else -> ""
            }
            fun decoded(key: String): String {
                val raw = value(key).take(4096)
                return runCatching { String(Base64Codec.decode(raw),Charsets.UTF_8) }.getOrNull()
                    ?.takeIf { text -> text.isNotBlank() && text.none { it == '\uFFFD' || it < ' ' && !it.isWhitespace() } }
                    ?: raw
            }
            val from = epoch(value("start_timestamp")) ?: return@mapNotNull null
            val end = epoch(value("stop_timestamp")) ?: return@mapNotNull null
            if (!valid(from,end,now)) return@mapNotNull null
            val title = decoded("title").trim().takeIf { it.isNotBlank() } ?: return@mapNotNull null
            HomeProgramme(id,title.take(256),from,end,decoded("description").take(768),value("category").take(128),
                value("icon").takeIf { it.isNotBlank() },value("home_team").takeIf { it.isNotBlank() },
                value("away_team").takeIf { it.isNotBlank() },value("home_badge").takeIf { it.isNotBlank() },
                value("away_badge").takeIf { it.isNotBlank() })
        }
    }

    private fun request(url: String, xml: Boolean, check: () -> Unit, body: (InputStream) -> Unit): Int {
        check()
        val con = URL(url).openConnection() as HttpURLConnection
        try {
            con.instanceFollowRedirects = false
            con.useCaches = false
            con.connectTimeout = 1800
            con.readTimeout = if (xml) 3000 else 1500
            con.setRequestProperty("Accept-Encoding","gzip")
            val status = con.responseCode
            check()
            if (status != 200) return status
            val max = if (xml) 8*1024*1024 else 96*1024
            if (con.contentLength > max) throw IOException("guide size")
            con.inputStream.use { source -> readBounded(source,max,if (xml) 48*1024*1024 else max,check,body) }
            return status
        } finally { con.disconnect() }
    }

    internal fun readBounded(source: InputStream, wire: Int, expanded: Int, check: () -> Unit, body: (InputStream) -> Unit) {
        fun bounded(input: InputStream, limit: Int) = object : FilterInputStream(input) {
            private var used = 0
            private fun count(n: Int) {
                if (n > 0) used += n
                if (used > limit) throw IOException("guide size")
            }
            override fun read(): Int {
                check()
                return input.read().also { if (it >= 0) count(1) }
            }
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                check()
                return input.read(b,off,len).also { count(it) }
            }
        }
        val raw = BufferedInputStream(bounded(source,wire),16384)
        raw.mark(2)
        val gzip = raw.read() == 0x1f && raw.read() == 0x8b
        raw.reset()
        val stream = if (gzip) GZIPInputStream(raw,16384) else raw
        bounded(stream,expanded).use { body(it) }
    }
}
