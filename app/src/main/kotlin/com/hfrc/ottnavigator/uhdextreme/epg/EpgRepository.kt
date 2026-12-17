package com.hfrc.ottnavigator.uhdextreme.epg

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.hfrc.ottnavigator.uhdextreme.net.*
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

data class EpgStats(
    val bytes: Long = 0, val channels: Int = 0, val programmes: Int = 0, val badTimes: Int = 0,
    val mapped: Int = 0, val unmapped: Int = 0, val covered: Int = 0, val fetchMs: Long = 0,
    val source: String = "", val error: String? = null, val refreshing: Boolean = false,
    val savedUtc: Long = 0, val nextUtc: Long = 0,
    val stale: Boolean = false, val revision: Long = 0, val session: Long = 0,
)

data class GuidePage(val listings: List<EpgListing>, val source: String, val message: String? = null)

/** Playback never waits for guide I/O. One writer, independent paged WAL readers, one live account. */
object EpgRepository {
    private val main = Handler(Looper.getMainLooper())
    private val network = Executors.newSingleThreadExecutor { Thread(it, "cristal-guide").apply { isDaemon = true } }
    private val sequence = AtomicLong()
    private val state = mutableStateOf(EpgStats())
    val stats: State<EpgStats> get() = state
    @Volatile private var active: Session? = null
    @Volatile private var database: GuideDb? = null

    private class Session(
        val epoch: Long, val db: GuideDb, val credentials: XtreamCredentials,
        val client: XtreamClient, val catalog: List<XtreamLiveStream>, val panelZone: String,
        val publish: (MetadataDocument) -> Unit, val retrySelected: () -> Unit,
    ) {
        var owner = ""
        var fingerprint = ""
        var streams = emptyList<XtreamLiveStream>()
        var zone = TimeZone.getDefault()
        @Volatile var ready = false
        @Volatile var metadata = MetadataDocument.EMPTY
        val fetching = AtomicBoolean(false)
        val transport = PanelTransport(credentials.baseUrl)
        val shorts = LinkedHashMap<Int,ShortPage>()
        val history = LinkedHashMap<Int,Map<String,Replay>>()
        val refreshTask = Runnable { if (current()) schedule(this, true) }
        fun current() = active === this
    }
    private class ShortPage(val at: Long, val listings: List<EpgListing>, val failed: Boolean)
    private class Replay(val start: Long, val stop: Long, val title: String)

    @Synchronized private fun db(context: Context): GuideDb =
        database ?: GuideDb(context).also { database = it }

    /** Called only after successful panel authentication and a complete catalogue. */
    fun connect(context: Context, credentials: XtreamCredentials, client: XtreamClient,
                streams: List<XtreamLiveStream>, zone: String, publish: (MetadataDocument) -> Unit,
                retrySelected: () -> Unit) {
        active?.let { main.removeCallbacks(it.refreshTask) }
        val s = Session(sequence.incrementAndGet(), db(context), credentials, client, streams, zone, publish, retrySelected)
        active = s
        state.value = EpgStats(session = s.epoch, refreshing = true)
        schedule(s, false)
    }

    fun disconnect(context: Context, forget: Boolean = false) {
        val old = active
        active = null
        old?.let { main.removeCallbacks(it.refreshTask) }
        val epoch = sequence.incrementAndGet()
        main.post { if (sequence.get() == epoch) state.value = EpgStats(session = epoch) }
        if (forget) network.execute { runCatching { db(context).forget() } }
    }

    fun refresh() { active?.let { schedule(it, true) } }

    // Scheduled handlers pause in deep sleep. On returning to a visible guide,
    // check the wall clock and let the same single-flight worker catch up.
    fun checkDue() {
        val s = active ?: return
        val data = state.value
        if (data.session == s.epoch && GuidePolicy.due(now(), data.nextUtc, data.refreshing)) schedule(s, true)
    }

    private fun digest(feed: (MessageDigest) -> Unit): String {
        val md = MessageDigest.getInstance("SHA-256")
        feed(md)
        return md.digest().joinToString("") { "%02x".format(Locale.US, it) }
    }

    private fun initSession(s: Session) {
        s.owner = digest {
            it.update(s.credentials.baseUrl.trimEnd('/').toByteArray())
            it.update(0.toByte())
            it.update(s.credentials.username.toByteArray())
        }
        s.streams = s.catalog.distinctBy { it.streamId }
        s.fingerprint = digest { md ->
            for (item in s.streams) {
                md.update(item.streamId.toString().toByteArray())
                md.update(0.toByte())
                md.update(item.epgChannelId.toByteArray())
                md.update(0.toByte())
                md.update(item.name.toByteArray())
                md.update(0.toByte())
            }
        }
        if (s.panelZone in TimeZone.getAvailableIDs()) s.zone = TimeZone.getTimeZone(s.panelZone)
        s.ready = true
    }

    private fun schedule(s: Session, force: Boolean) {
        if (!s.current() || !s.fetching.compareAndSet(false, true)) return
        main.removeCallbacks(s.refreshTask)
        main.post { if (s.current()) state.value = state.value.copy(refreshing = true) }
        network.execute {
            if (!s.current()) return@execute
            val started = SystemClock.elapsedRealtime()
            var wait = GuidePolicy.NO_DATA_TTL
            var cache: GuideDb.Cache? = null
            var error: String? = null
            var elapsed: Long? = null
            var updated = false
            try {
                if (!s.ready) initSession(s)
                if (!s.current()) return@execute
                s.db.prepare(s.owner, s.fingerprint, s.streams, now())
                cache = s.db.read(s.owner, s.streams.size, now())
                var remaining = GuidePolicy.next(now(), cache?.saved ?: 0L, (cache?.stats?.covered ?: 0) > 0)
                if (cache != null) report(s, cache.stats, null, remaining == 0L, true)
                if (force || remaining == 0L) {
                    if (!s.current()) return@execute
                    download(s, (cache?.stats?.programmes ?: 0) > 0)
                    elapsed = SystemClock.elapsedRealtime() - started
                    s.db.recordTiming(s.owner, elapsed)
                    updated = true
                    cache = s.db.read(s.owner, s.streams.size, now())
                    remaining = GuidePolicy.next(now(), cache?.saved ?: 0L, (cache?.stats?.covered ?: 0) > 0)
                    synchronized(s.shorts) { s.shorts.clear() }
                }
                wait = remaining.coerceAtLeast(1L)
                if (cache?.stats?.programmes == 0) error = "no_programmes"
            } catch (failure: EpgParser.Failure) {
                error = failure.code
            } catch (_: Exception) {
                error = "cache_error"
            }
            if (!s.current()) return@execute
            // The sidecar also provides logos and tags for other screens. Resolve it only
            // after the XMLTV attempt, on this serial queue, outside the SQLite transaction.
            val doc = runCatching { MetadataClient(s.credentials, s.transport).fetch() }.getOrNull()
            if (!s.current()) return@execute
            if (doc != null) {
                s.metadata = doc
                s.publish(doc)
            }
            val saved = cache?.stats ?: EpgStats(unmapped = s.streams.size)
            val measured = elapsed ?: if (error != null && !updated) SystemClock.elapsedRealtime() - started else saved.fetchMs
            val stale = error != null && saved.programmes > 0
            val retryIn = if (error != null) GuidePolicy.NO_DATA_TTL else wait
            report(s, saved.copy(fetchMs = measured, nextUtc = now() + retryIn), error, stale, false)
            // Aggregate counters only. A cached read never counts as a new network measurement.
            android.util.Log.i("CRISTALEPG",
                "bytes=" + saved.bytes + " channels=" + saved.channels + " programmes=" + saved.programmes +
                " bad_times=" + saved.badTimes + " mapped=" + saved.mapped + " unmapped=" + saved.unmapped +
                " covered=" + saved.covered + " fetch_ms=" + measured + " downloaded=" + (if (updated) 1 else 0) +
                " stale=" + (if (stale) 1 else 0) + " error=" + (if (error != null) 1 else 0))
            main.post {
                if (!s.current()) return@post
                s.fetching.set(false)
                main.postDelayed(s.refreshTask, retryIn * 1000L)
                s.retrySelected()
            }
        }
    }

    private fun report(s: Session, value: EpgStats, error: String?, stale: Boolean, busy: Boolean) {
        main.post {
            if (!s.current()) return@post
            state.value = value.copy(session = s.epoch, revision = state.value.revision + 1,
                refreshing = busy, stale = stale, error = error,
                source = GuidePolicy.source(value.covered > 0, s.metadata.hasChannels, false))
        }
    }

    /** Consider the Xtream M3U+ only for a missing guide route or insufficient ID coverage. */
    private fun download(s: Session, retain: Boolean) {
        val base = s.credentials.baseUrl
        val endpoint = s.client.xmltvUrl()
        if (!EpgDownload.samePanel(base, endpoint)) throw EpgParser.Failure("invalid_url")
        fun fetch(target: String, ids: GuidePolicy.Playlist?) {
            if (!s.current()) throw EpgParser.Failure("cancelled")
            EpgDownload.fetch(target) { input ->
                s.db.replace(input, s.owner, s.fingerprint, s.streams, ids, retain) { s.current() }
            }
        }
        var primary: EpgParser.Failure? = null
        try {
            fetch(endpoint, null)
        } catch (failure: EpgParser.Failure) {
            if (failure.code !in setOf("http_404", "root_not_tv", "not_xml", "no_channels", "no_programmes")) throw failure
            primary = failure
        }
        if (!s.current()) return
        if (primary == null) {
            val summary = s.db.read(s.owner, s.streams.size, now())?.stats ?: return
            if (summary.unmapped == 0 || summary.covered * 5L >= s.streams.size * 4L) return
        }
        val locator = s.client.playlistUrl()
        if (!EpgDownload.samePanel(base, locator)) {
            if (primary != null) throw primary
            return
        }
        val ids = GuidePolicy.Playlist()
        val alternatives = try {
            EpgDownload.playlist(locator) { name, id, uri ->
                if (!s.current()) throw EpgParser.Failure("cancelled")
                ids.add(name, id, uri)
            }
        } catch (_: EpgParser.Failure) {
            if (primary != null) throw primary
            return
        }
        if (!s.current()) return
        if (primary == null) {
            s.db.remap(s.owner, s.streams, ids)
            return
        }
        // Never add the panel query to a provider-supplied URL. Never cross origins.
        val candidate = alternatives.asSequence().mapNotNull {
            runCatching { URL(URL(locator), it).toString() }.getOrNull()
        }.firstOrNull { it != endpoint && EpgDownload.samePanel(base, it) } ?: throw primary
        fetch(candidate, ids)
    }

    /** Called on Dispatchers.IO. Resolves cached alternatives only, never 30 network requests. */
    fun guideFor(streams: List<XtreamLiveStream>, from: Long, to: Long,
                 metadata: MetadataDocument): Map<Int, GuidePage> {
        val s = active ?: return emptyMap()
        if (!s.ready || streams.isEmpty() || from >= to) return emptyMap()
        val ids = streams.asSequence().map { it.streamId }.distinct().take(200).toList()
        val xml = runCatching { s.db.page(s.owner, ids, from, to, s.zone) }.getOrDefault(emptyMap())
        if (!s.current()) return emptyMap()
        val doc = if (metadata === s.metadata) metadata else s.metadata
        val result = linkedMapOf<Int,GuidePage>()
        val dates = Dates(s.zone)
        for (id in ids) {
            val xmlRows = xml[id].orEmpty()
            val sidecar = if (xmlRows.isEmpty()) dates.sidecar(id, doc, from, to) else emptyList()
            val short = synchronized(s.shorts) { s.shorts[id] }
            val shortRows = if (xmlRows.isEmpty() && sidecar.isEmpty()) short?.listings.orEmpty()
                .filter { overlaps(it, from, to) } else emptyList()
            val source = GuidePolicy.source(xmlRows.isNotEmpty(), sidecar.isNotEmpty(), shortRows.isNotEmpty())
            val rows = when (source) {
                "XMLTV" -> xmlRows
                "metadata.php" -> sidecar
                else -> shortRows
            }
            val message = when {
                rows.isNotEmpty() -> null
                s.fetching.get() -> "Actualizando la guía…"
                short?.failed == true -> "Canal sin datos en el XMLTV. Falló la guía corta. Reintenta."
                else -> "Canal sin datos en el XMLTV. Prueba la guía o revisa el proveedor."
            }
            if (rows.isNotEmpty()) synchronized(s.history) {
                val saved = rows.mapNotNull {
                    val start = it.startTimestamp.toLongOrNull() ?: return@mapNotNull null
                    val stop = it.stopTimestamp.toLongOrNull() ?: return@mapNotNull null
                    it.id to Replay(start, stop, it.title)
                }.toMap()
                s.history.remove(id)
                s.history[id] = saved
                if (s.history.size > 200) s.history.remove(s.history.keys.first())
            }
            result[id] = GuidePage(rows, source, message)
        }
        return if (s.current()) result else emptyMap()
    }

    /** get_short_epg is demand-driven, deduplicated and only used for the selected stream. */
    fun select(stream: XtreamLiveStream, valid: () -> Boolean, deliver: (GuidePage) -> Unit) {
        val s = active ?: return
        if (!s.ready || s.fetching.get()) return // retrySelected is invoked after publication.
        network.execute {
            if (!s.current() || !valid() || s.fetching.get()) return@execute
            val id = stream.streamId
            val at = now()
            fun page(): GuidePage = guideFor(listOf(stream), at - GuidePolicy.LOOKAHEAD,
                at + GuidePolicy.LOOKAHEAD, s.metadata)[id] ?: GuidePage(emptyList(), "")
            var answer = page()
            val old = synchronized(s.shorts) { s.shorts[id] }
            val expired = GuidePolicy.next(at, old?.at ?: 0L, false) == 0L
            var changed = false
            if ((answer.source.isEmpty() || answer.source == "get_short_epg") && expired && valid() && s.current()) {
                val result = runCatching {
                    val client = XtreamClient(s.credentials, s.transport, 3000, 5000, 0)
                    val times = Dates(s.zone)
                    client.shortEpg(id).listings.mapNotNull { event ->
                        val a = times.read(event.startTimestamp) ?: times.read(event.start) ?: return@mapNotNull null
                        val b = times.read(event.stopTimestamp) ?: times.read(event.end) ?: return@mapNotNull null
                        if (a >= b) return@mapNotNull null
                        event.copy(id = "s:$id:$a", startTimestamp = a.toString(), stopTimestamp = b.toString())
                    }.sortedBy { it.startTimestamp.toLong() }
                }
                if (!s.current()) return@execute
                synchronized(s.shorts) {
                    s.shorts.remove(id)
                    s.shorts[id] = ShortPage(at, result.getOrDefault(old?.listings.orEmpty()), result.isFailure)
                    if (s.shorts.size > 100) s.shorts.remove(s.shorts.keys.first())
                }
                answer = page()
                changed = true
            }
            main.post {
                if (!s.current() || !valid()) return@post
                val oldStats = state.value
                state.value = oldStats.copy(
                    revision = oldStats.revision + if (changed) 1L else 0L,
                    source = answer.source,
                )
                deliver(answer)
            }
        }
    }

    /** Only accept a completed event returned by the current session for this stream. */
    fun replay(stream: XtreamLiveStream, listingId: String): Pair<String, String>? {
        val s = active ?: return null
        if (!s.ready || !stream.hasCatchUp) return null
        val event = synchronized(s.history) { s.history[stream.streamId]?.get(listingId) } ?: return null
        val at = now()
        if (event.start < at - stream.tvArchiveDuration * 86400L || event.stop > at ||
            event.stop <= event.start || !s.current()) return null
        val duration = (event.stop - event.start + 59L) / 60L
        if (duration !in 1L..Int.MAX_VALUE.toLong()) return null
        val start = Dates(s.zone).display(event.start)
        val key = s.credentials
        val address = XtreamUrls.timeshiftUrl(key.baseUrl, key.username, key.password,
            stream.streamId, XtreamUrls.timeshiftStart(start), duration.toInt())
        return if (EpgDownload.samePanel(key.baseUrl, address)) address to event.title else null
    }

    private fun overlaps(row: EpgListing, from: Long, to: Long): Boolean {
        val a = row.startTimestamp.toLongOrNull() ?: return false
        val b = row.stopTimestamp.toLongOrNull() ?: return false
        return b > a && a < to && b > from
    }
    private fun now() = System.currentTimeMillis() / 1000L
    private fun epoch(text: String): Long? {
        val value = text.toLongOrNull() ?: return null
        return if (value >= 100_000_000_000L) value / 1000L else value
    }

    private class Dates(zone: TimeZone) {
        private val local = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
            timeZone = zone
            isLenient = false
        }
        private val offset = SimpleDateFormat("yyyy-MM-dd HH:mm:ssZ", Locale.US).apply {
            isLenient = false
        }
        fun display(value: Long): String = local.format(Date(value * 1000L))

        fun read(value: String?): Long? {
            val raw = value?.trim() ?: return null
            epoch(raw)?.let { return it }
            val canonical = raw.replace('T', ' ').replace("Z", "+0000")
                .replace(Regex("([+-]\\d\\d):(\\d\\d)$"), "$1$2")
            val pos = ParsePosition(0)
            val parser = if (canonical.length > 19) offset else local
            val d = parser.parse(canonical, pos) ?: return null
            return if (pos.index == canonical.length) d.time / 1000L else null
        }

        fun sidecar(id: Int, doc: MetadataDocument, from: Long, to: Long): List<EpgListing> {
            val ch = doc.channel(id) ?: return emptyList()
            return listOfNotNull(ch.current, ch.next).mapNotNull {
                val start = read(it.start) ?: return@mapNotNull null
                val stop = read(it.end) ?: return@mapNotNull null
                val title = it.title?.takeIf { title -> title.isNotBlank() } ?: return@mapNotNull null
                if (stop <= start || start >= to || stop <= from) return@mapNotNull null
                EpgListing("m:$id:$start", ch.epgId.orEmpty(), title, "", display(start), display(stop),
                    it.description.orEmpty(), id.toString(), start.toString(), stop.toString())
            }.sortedBy { it.startTimestamp.toLong() }
        }
    }

    /** These two authenticated JSON readers must obey the same no-redirect rule as XMLTV. */
    private class PanelTransport(private val base: String) : HttpTransport {
        override fun get(url: String, headers: Map<String,String>, connectTimeoutMs: Int,
                         readTimeoutMs: Int, maxBodyBytes: Int): HttpResponse {
            if (!EpgDownload.samePanel(base, url)) throw IngestException.invalidBaseUrl("invalid_origin")
            val conn = URL(url).openConnection() as HttpURLConnection
            try {
                conn.instanceFollowRedirects = false
                conn.useCaches = false
                conn.connectTimeout = connectTimeoutMs
                conn.readTimeout = readTimeoutMs
                conn.setRequestProperty("Accept", "application/json")
                conn.setRequestProperty("User-Agent", "Cristal-EPG/924")
                val code = conn.responseCode
                if (code !in 200..299) return HttpResponse(code, "", null)
                val limit = minOf(maxBodyBytes, 8 * 1024 * 1024)
                val buffer = ByteArrayOutputStream()
                conn.inputStream.use { input ->
                    val chunk = ByteArray(8192)
                    while (true) {
                        val n = input.read(chunk)
                        if (n < 0) break
                        if (buffer.size() + n > limit) throw IngestException.transport("too_large")
                        buffer.write(chunk, 0, n)
                    }
                }
                return HttpResponse(code, buffer.toString("UTF-8"), conn.contentType)
            } finally {
                conn.disconnect()
            }
        }
    }
}
