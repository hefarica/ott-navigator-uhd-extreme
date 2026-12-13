package com.hfrc.ottnavigator.uhdextreme.ingest

import com.hfrc.ottnavigator.uhdextreme.net.*
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class GuideStatus { READY, EMPTY, INVALID, OFFLINE, DENIED }
data class GuidePage(
    val rows: List<EpgListing>, val status: GuideStatus, val checkedAt: Long,
    val full: Boolean = false
) {
    fun current(now: Long) = rows.firstOrNull {
        it.startTimestamp.toLong() <= now && now < it.stopTimestamp.toLong()
    }
    fun retainDuringFailure(prior: GuidePage?, now: Long): GuidePage {
        if (prior == null || prior.current(now) == null || current(now) != null) return this
        return if (status == GuideStatus.READY) this else prior.copy(checkedAt=now,status=status,full=full)
    }
    fun fresh(now: Long, focused: Boolean): Boolean {
        if (now < checkedAt) return false
        if (focused && !full && current(now) == null && status != GuideStatus.DENIED) return false
        val ttl = when (status) {
            GuideStatus.READY -> if (current(now) != null) GuideBatch.INTERVAL.toInt() else 60
            GuideStatus.EMPTY -> 120
            GuideStatus.DENIED -> 300
            else -> 30
        }
        return now - checkedAt < ttl
    }
}

/** Live compatibility adapter. Preserve the strict contract parser and the panel's
 * own catch-up clock. No changes to login, catalogue validation or playback URLs. */
internal class GuideFeed(
    private val auth: XtreamCredentials, zoneId: String,
    private val http: HttpTransport = UrlConnectionHttpTransport(),
    private val report: (String) -> Unit = {}
) {
    var bodyBytes = 0L
        private set
    private val zone = TimeZone.getTimeZone(zoneId)
    private val validZone = zone.id != "GMT" || zoneId == "GMT"
    private val clock = SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.US).apply {
        timeZone = zone
        isLenient = false
    }
    private fun stamp(epoch: String, display: String): Long? {
        val raw = epoch.toLongOrNull()
        if (raw != null && raw > 0) {
            val seconds = if (raw > 10000000000L) raw/1000 else raw
            if (seconds in 1..9999999999L) return seconds
        }
        if (!validZone || display.length != 19) return null
        val pos = ParsePosition(0)
        return clock.parse(display,pos)?.takeIf { pos.index == 19 }?.time?.div(1000L)
    }
    private fun text(value: String): String {
        if (value.isBlank()) return ""
        val raw = value.trim()
        if (raw.length < 4 || raw.length > 32768 || raw.any { it == ' ' || it == ':' }) return raw
        val decoded = try { String(Base64Codec.decode(raw),Charsets.UTF_8) }
            catch (_: IngestException) { return raw }
        if (decoded.isBlank() || decoded.any { it.code == 0xfffd || (it.isISOControl() && it !in "\r\n\t") })
            return raw
        return decoded.trim()
    }
    internal fun row(value: JsonValue): EpgListing? {
        val fields = (value as? JsonValue.Obj)?.fields ?: return null
        fun field(key: String) = when (val v = fields[key]) {
            is JsonValue.Str -> v.value.trim()
            is JsonValue.Num -> v.raw
            else -> ""
        }
        val start = stamp(field("start_timestamp"),field("start")) ?: return null
        val end = stamp(field("stop_timestamp").ifEmpty { field("end_timestamp") },
            field("end").ifEmpty { field("stop") }) ?: return null
        if (end <= start) return null
        val title = text(field("title")).take(384)
        if (title.isBlank()) return null
        fun local(t:Long) = clock.format(Date(t*1000))
        return EpgListing(field("id").ifEmpty { "time-$start" },field("epg_id"),title,field("lang"),
            field("start").takeIf { it.length == 19 && it[10] == ' ' } ?: local(start),
            local(end),text(field("description")).take(3072),field("channel_id"),start.toString(),end.toString())
    }
    private fun query(id: Int, table: Boolean, now: Long): GuidePage {
        val action = if (table) "get_simple_data_table" else "get_short_epg"
        val path = XtreamUrls.playerApiUrl(auth.baseUrl) + "?username=" + XtreamUrls.encode(auth.username) +
            "&password=" + XtreamUrls.encode(auth.password) + "&action=" + action + "&stream_id=" + id +
            if (table) "" else "&limit=12"
        fun empty(status: GuideStatus) = GuidePage(emptyList(),status,now,table)
        try {
            val response = http.get(path,emptyMap(),2500,3500,2*1024*1024)
            bodyBytes += response.body.toByteArray(Charsets.UTF_8).size
            if (response.status !in 200..299) {
                report("table=$table http=" + response.status)
                return empty(when (response.status) {
                    401,403,429 -> GuideStatus.DENIED
                    404 -> GuideStatus.EMPTY
                    else -> GuideStatus.OFFLINE
                })
            }
            val root = Json.parse(response.body.removePrefix("\uFEFF").trim())
            val strict = try { EpgList.parse(root); "ok" } catch (e: IngestException) { e.code }
            val elements = if (root is JsonValue.Obj) root.fields["epg_listings"] else root
            val rows = when (elements) {
                is JsonValue.Arr -> elements.items
                is JsonValue.Obj -> elements.fields.values.toList()
                JsonValue.Null -> emptyList()
                else -> { report("table=$table schema=unknown strict=$strict"); return empty(GuideStatus.INVALID) }
            }
            val all = rows.take(3000).mapNotNull(::row).distinctBy { it.startTimestamp to it.stopTimestamp }
                .sortedBy { it.startTimestamp.toLong() }
            val first = all.indexOfFirst { it.stopTimestamp.toLong() > now }
            val shown = if (first < 0) all.takeLast(12) else all.drop(maxOf(0,first-6)).take(30)
            val page = GuidePage(shown,when {
                shown.isNotEmpty() -> GuideStatus.READY
                rows.isEmpty() -> GuideStatus.EMPTY
                else -> GuideStatus.INVALID
            },now,table)
            report("table=$table http=" + response.status + " strict=$strict received=" + rows.size + " valid=" + all.size +
                " kept=" + shown.size + " now=" + (page.current(now) != null))
            return page
        } catch (e: Exception) {
            val kind = (e as? IngestException)?.code
            report("table=$table failure=" + (kind ?: "unknown"))
            return empty(if (kind == IngestException.TRANSPORT) GuideStatus.OFFLINE else GuideStatus.INVALID)
        }
    }
    fun fetch(id: Int, now: Long, focus: Boolean, valid: () -> Boolean = { true }): GuidePage {
        val short = query(id,false,now)
        if (!focus || short.current(now) != null || short.status in listOf(GuideStatus.OFFLINE,GuideStatus.DENIED)
            || !valid()) return short.copy(full=focus)
        val table = query(id,true,now)
        if (table.rows.isEmpty() && short.rows.isNotEmpty()) return short.copy(full=true)
        if (short.status == GuideStatus.INVALID && table.status == GuideStatus.EMPTY) return short.copy(full=true)
        return table
    }
}

/** Bounded, serial recovery. A focused metadata request gets one extra try.
 * An isolated unavailable row must not starve the rest of the viewport. */
internal class GuidePacing {
    private var failures = 0
    fun next(status: GuideStatus, focused: Boolean, retry: Boolean): Long? {
        if (status == GuideStatus.DENIED) return null
        if (status != GuideStatus.OFFLINE) {
            failures = 0
            return 360L
        }
        failures++
        if (failures >= 3) return null
        return if (focused && !retry) 1250L else 800L
    }
}
