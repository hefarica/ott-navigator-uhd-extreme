package com.hfrc.ottnavigator.uhdextreme.ingest

import android.os.Handler
import android.os.Looper
import com.hfrc.ottnavigator.uhdextreme.net.EpgListing
import com.hfrc.ottnavigator.uhdextreme.net.ExternalPlaylistConfig
import com.hfrc.ottnavigator.uhdextreme.net.IngestException
import com.hfrc.ottnavigator.uhdextreme.net.MetadataClient
import com.hfrc.ottnavigator.uhdextreme.net.MetadataDocument
import com.hfrc.ottnavigator.uhdextreme.net.XtreamCategory
import com.hfrc.ottnavigator.uhdextreme.net.XtreamClient
import com.hfrc.ottnavigator.uhdextreme.net.XtreamCredentials
import com.hfrc.ottnavigator.uhdextreme.net.XtreamLiveStream
import com.hfrc.ottnavigator.uhdextreme.player.StreamFormat

/**
 * The app ingestion controller: saved panel settings, login, live categories/streams, short EPG
 * and catch-up requests.
 *
 * Blocking network work runs on a private worker thread; every result is published to the UI
 * thread as one new [IngestUiState]. Errors become an inline [IngestUiState.error] string — never
 * a dialog — and no exception message contains the panel URL with credentials (the client keeps
 * them out of its error text).
 */
class IngestController(
    private val store: IngestSettingsStore,
    private val onState: (IngestUiState) -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    private var state = IngestUiState(
        encryptionAvailable = store.encryptionAvailable,
        encryptionError = store.encryptionError,
    )

    private var client: XtreamClient? = null
    private var categories: List<XtreamCategory> = emptyList()
    private var streams: List<XtreamLiveStream> = emptyList()
    private var selectedCategory: String? = null
    private var selectedStream: XtreamLiveStream? = null
    private var epgListings: List<EpgListing> = emptyList()
    private val guideWorker = GuideRefresh.worker
    private var feed: GuideFeed? = null
    private var byGuideId = emptyMap<Int,String>()
    private var guideJob: java.util.concurrent.Future<*>? = null
    private var guideBackoff = 0L
    private var guideRest = 0L
    private val guideCache = LinkedHashMap<Int,GuidePage>()
    @Volatile private var guideRequest = 0L
    private var metadata: MetadataDocument = MetadataDocument.EMPTY
    private var external: ExternalPlaylistConfig? = null

    /** Discards metadata results from an older connection/session. */
    @Volatile
    private var generation: Int = 0

    fun current(): IngestUiState = state

    /** Load the saved (encrypted) panel settings and resume the session automatically. */
    fun loadSaved(): IngestUiState {
        external = store.loadExternal()
        val saved = store.load()
        if (saved != null) {
            setState(
                state.copy(
                    baseUrl = saved.baseUrl,
                    username = saved.username,
                    password = saved.password,
                    savedCredential = true,
                    externalPlaylist = external,
                    status = "saved credentials; reconnecting…",
                ),
            )
            // G3 persistence: after an explicit Connect the encrypted credentials are a
            // deliberate opt-in, so a fresh process resumes the panel session without asking
            // the user to type them again. Failures remain visible and retryable.
            connect(saved.baseUrl, saved.username, saved.password)
        } else {
            setState(state.copy(externalPlaylist = external))
        }
        return state
    }

    /** Persist an optional external JWT/HLS playlist; headers stay in the encrypted store. */
    fun saveExternal(config: ExternalPlaylistConfig) {
        val validation = config.validationError()
        if (validation != null) {
            setState(state.copy(error = "external playlist: " + validation))
            return
        }
        try {
            store.saveExternal(config)
            external = config
            setState(
                state.copy(
                    externalPlaylist = config,
                    error = null,
                    status = "external playlist saved (headers encrypted)",
                ),
            )
        } catch (t: Throwable) {
            setState(state.copy(error = "external playlist could not be saved: " + t.javaClass.simpleName))
        }
    }

    /** Playback request for the configured external HLS URL; no token/query appears in the label. */
    fun externalPlaylistRequest(): IngestPlaybackRequest? {
        val config = external ?: return null
        val validation = config.validationError()
        if (validation != null) {
            setState(state.copy(error = "external playlist: " + validation))
            return null
        }
        return IngestPlaybackRequest(
            url = config.playlistUrl,
            format = StreamFormat.HLS,
            label = "external playlist",
        )
    }

    /** Validate, log in, load categories and streams, then save the credentials securely. */
    fun connect(baseUrl: String, username: String, password: String) {
        generation++
        resetGuide()
        val connectGeneration = generation
        client = null
        selectedCategory = null
        selectedStream = null
        epgListings = emptyList()
        metadata = MetadataDocument.EMPTY
        setState(
            state.copy(
                baseUrl = baseUrl,
                username = username,
                password = password,
                loading = true,
                connected = false,
                error = null,
                status = "connecting…",
                categories = emptyList(),
                streams = emptyList(),
                metadata = MetadataDocument.EMPTY,
                selectedCategoryId = null,
                selectedStream = null,
                epgListings = emptyList(),
                panelLabel = "",
            ),
        )
        Thread {
            try {
                val credentials = XtreamCredentials(baseUrl.trim(), username.trim(), password)
                val newClient = XtreamClient(credentials)
                val startMs = android.os.SystemClock.elapsedRealtime()
                val saved = SavedIngest(credentials.baseUrl,credentials.username,credentials.password)
                val account = newClient.login()
                if (connectGeneration != generation) return@Thread
                val schedule = GuideFeed(credentials,account.serverInfo.timezone) { android.util.Log.i("UHDEPG",it) }
                val loginMs = android.os.SystemClock.elapsedRealtime() - startMs
                val label = account.serverInfo.url + ":" + account.serverInfo.port +
                    " · " + account.userInfo.status + " · auth " + account.userInfo.auth
                val panelConnections = account.userInfo.maxConnections.toIntOrNull()?.coerceAtLeast(1) ?: 1
                fun present(data: CatalogSnapshot, source: String) {
                    val mapping = data.streams.filter { it.epgChannelId.isNotBlank() }.associate { it.streamId to it.epgChannelId.trim() }
                    mainHandler.post {
                        if (connectGeneration != generation) return@post
                        client = newClient
                        feed = schedule
                        byGuideId = mapping
                        if (source != "preview") GuideRefresh.attach(this@IngestController,saved,account.serverInfo.timezone)
                        categories = data.categories
                        if (selectedCategory == null) streams = data.streams
                        setState(state.copy(
                            loading = source == "preview", connected = true, error = null,
                            panelLabel = label, categories = categories, streams = streams,
                            savedCredential = true, maxConnections = panelConnections,
                            status = if (source == "preview") "preview" else "connected: " + categories.size + " categories, " + streams.size + " channels",
                        ))
                        android.util.Log.i("UHDCATALOG", "source=" + source + " count=" + data.streams.size +
                            " loginMs=" + loginMs + " readyMs=" + (android.os.SystemClock.elapsedRealtime() - startMs))
                    }
                }
                val cache = store.cached(saved) { page ->
                    if (connectGeneration == generation) present(page,"preview")
                }
                if (cache != null) present(cache,"cache")
                if (cache == null || System.currentTimeMillis() - cache.savedAt >= CatalogSnapshot.FRESH_MS) {
                    try {
                        val fresh = CatalogSnapshot(newClient.liveCategories(),newClient.liveStreams(),System.currentTimeMillis())
                        if (connectGeneration != generation) return@Thread
                        if (fresh.streams.isNotEmpty() || cache == null) {
                            store.save(saved)
                            present(fresh,"network")
                            store.cache(saved,fresh)
                        }
                    } catch (e: Exception) {
                        if (cache == null) throw e
                        android.util.Log.w("UHDCATALOG","refresh unavailable, keeping authenticated cache")
                    }
                }
                if (connectGeneration != generation) return@Thread
                // Optional t53 sidecar: a separate worker, short timeout, silent fallback. It can
                // never fail the panel connection or the playback path.
                val metadataClient = MetadataClient(credentials)
                Thread {
                    val document = metadataClient.fetch()
                    if (document != null) publishMetadata(document, connectGeneration)
                }.apply {
                    name = "uhd-ingest-metadata"
                    isDaemon = true
                }.start()
            } catch (e: IngestException) {
                if (connectGeneration == generation) fail(e)
            } catch (t: Throwable) {
                if (connectGeneration == generation) failUnexpected(t)
            }
        }.apply { name = "uhd-ingest-connect" }.start()
    }

    /** Base-URL switch: the same flow reloads categories/streams from the new panel. */
    fun selectCategory(categoryId: String?) {
        val active = client
        if (active == null) {
            setState(state.copy(error = "not connected: choose a panel and press Connect", loading = false))
            return
        }
        cancelGuide()
        state = state.copy(guidePending = null)
        selectedCategory = categoryId
        selectedStream = null
        epgListings = emptyList()
        setState(
            state.copy(
                loading = true,
                error = null,
                selectedCategoryId = categoryId,
                selectedStream = null,
                epgListings = emptyList(),
                streams = emptyList(),
                status = if (categoryId == null) "loading all channels…" else "loading category " + categoryId + "…",
            ),
        )
        Thread {
            try {
                val loaded = active.liveStreams(categoryId)
                streams = loaded
                setState(
                    state.copy(
                        loading = false,
                        streams = loaded,
                        status = loaded.size.toString() + " channel(s)",
                    ),
                )
            } catch (e: IngestException) {
                fail(e)
            } catch (t: Throwable) {
                failUnexpected(t)
            }
        }.apply { name = "uhd-ingest-category" }.start()
    }

    fun loadEpg(stream: XtreamLiveStream) = guideWindow(stream,emptyList())

    private fun cancelGuide() {
        guideRequest++
        guideJob?.cancel(false)
        guideJob = null
    }
    internal fun guideIds(): Map<Int,String> = byGuideId
    internal fun changedChannel(channel: String) {
        val token = generation
        val ids = (GuideRefresh.focus + guideCache.keys).distinct().filter { byGuideId[it] == channel }
        if (ids.isEmpty()) return
        guideWorker.execute {
            val page = GuideRefresh.cached(channel,System.currentTimeMillis()/1000L)
            mainHandler.post {
                if (token != generation) return@post
                for (id in ids) {
                    if (page == null) guideCache.remove(id) else putPage(id,page)
                }
                epgListings = guideCache[selectedStream?.streamId]?.rows.orEmpty()
                setState(state.copy(guidePages=guideCache.toMap(),epgListings=epgListings))
                GuideRefresh.saveSoon(guideCache.toMap())
            }
        }
    }

    internal fun acceptPages(pages: Map<Int,GuidePage>) {
        if (feed == null || pages.isEmpty()) return
        val now = System.currentTimeMillis()/1000L
        for ((id,page) in pages) {
            val prior = guideCache[id]
            if (page.rows.isEmpty() || page.rows == prior?.rows ||
                (prior != null && prior.current(now) != null && prior.checkedAt >= page.checkedAt)) continue
            putPage(id,page)
        }
        epgListings = guideCache[selectedStream?.streamId]?.rows.orEmpty()
        setState(state.copy(guidePages=guideCache.toMap(),epgListings=epgListings))
    }

    private fun resetGuide(cancel: Boolean = false) {
        GuideRefresh.detach(cancel)
        cancelGuide()
        feed = null
        byGuideId = emptyMap()
        guideBackoff = 0L
        guideRest = 0L
        guideCache.clear()
        state = state.copy(guidePages = emptyMap(),guidePending = null)
    }

    /** Main-thread ownership. Only the focused channel may change the detail and
     * catch-up selection. A late result can populate its own row in the same account. */
    fun guideWindow(focus: XtreamLiveStream?, visible: List<XtreamLiveStream>) {
        cancelGuide()
        if (focus == null) {
            if (state.guidePending != null) setState(state.copy(guidePending = null))
            return
        }
        val provider = feed ?: return
        val session = generation
        val request = guideRequest
        val id = focus.streamId
        val now = System.currentTimeMillis()/1000
        val ids = (listOf(id) + visible.sortedBy { it.epgChannelId.isBlank() }.map { it.streamId })
            .distinct().take(10)
        GuideRefresh.focus = ids
        val missing = ids.filter { guideCache[it]?.fresh(now,it == id) != true }
        selectedStream = focus
        epgListings = guideCache[id]?.rows.orEmpty()
        guideBackoff = maxOf(guideBackoff,GuideRefresh.cooldownUntil)
        val denied = guideBackoff > now || guideRest > now
        if (missing.isNotEmpty()) GuideRefresh.priorityUntil = android.os.SystemClock.elapsedRealtime()+1600
        if (id !in missing) android.util.Log.i("UHDEPG","focusHit=true rows=" + epgListings.size)
        if (denied && id !in guideCache) putPage(id,GuidePage(emptyList(),
            if (guideBackoff > now) GuideStatus.DENIED else GuideStatus.OFFLINE,
            if (guideBackoff > now) guideBackoff - 300 else guideRest - 30,true))
        setState(state.copy(selectedStream = focus, epgListings = epgListings,
            guidePending = id.takeIf { !denied && it in missing }, guidePages = guideCache.toMap()))
        if (denied) return
        val pace = GuidePacing()
        fun valid() = session == generation && request == guideRequest
        fun schedule(index: Int, delay: Long = 0L, retry: Boolean = false) {
            if (index >= missing.size || !valid()) return
            val key = missing[index]
            val detail = key == id
            val guideId = byGuideId[key]
            guideJob = guideWorker.schedule(work@{
                if (!valid()) return@work
                val time = System.currentTimeMillis()/1000
                val local = guideId?.let { GuideRefresh.cached(it,time) }
                val t = android.os.SystemClock.elapsedRealtime()
                val page = local ?: provider.fetch(key,time,detail,::valid)
                val elapsed = android.os.SystemClock.elapsedRealtime()-t
                if (local == null && page.status == GuideStatus.READY)
                    android.util.Log.i("UHDEPG","requestMs=$elapsed programs=" + page.rows.size)
                mainHandler.post {
                    if (session != generation || provider !== feed) return@post
                    if (page.status == GuideStatus.DENIED) {
                        guideBackoff = time + 300
                        GuideRefresh.cooldownUntil = guideBackoff
                        if (!valid()) {
                            cancelGuide()
                            setState(state.copy(guidePending=null))
                            return@post
                        }
                    }
                    if (!valid()) return@post
                    val waitMs = pace.next(page.status,detail,retry)
                    if (waitMs != null && detail && !retry && page.status == GuideStatus.OFFLINE) {
                        schedule(index,waitMs,true)
                        return@post
                    }
                    if (waitMs == null && page.status == GuideStatus.OFFLINE) guideRest = time + 30
                    putPage(key,page.retainDuringFailure(guideCache[key],time))
                    if (detail) epgListings = guideCache[key]?.rows.orEmpty()
                    val pending = if (state.guidePending == key) null else state.guidePending
                    setState(state.copy(guidePages=guideCache.toMap(),guidePending=pending,epgListings=epgListings))
                    if (page.rows.isNotEmpty()) GuideRefresh.saveSoon(guideCache.toMap())
                    android.util.Log.i("UHDEPG","focus=$detail mapped=" +
                        (if (detail) focus.epgChannelId.isNotBlank() else visible.any { it.streamId == key && it.epgChannelId.isNotBlank() }) +
                        " visible=" + ids.count { guideCache[it]?.current(time) != null } + "/" + ids.size)
                    if (waitMs != null) schedule(index+1,waitMs)
                }
            },delay,java.util.concurrent.TimeUnit.MILLISECONDS)
        }
        schedule(0)
    }

    private fun putPage(id: Int, page: GuidePage) {
        guideCache.remove(id)
        guideCache[id] = page
        if (guideCache.size > 96) {
            val oldest = guideCache.keys.firstOrNull { it != selectedStream?.streamId }
            if (oldest != null) guideCache.remove(oldest)
        }
    }

    fun disconnect() {
        generation++
        resetGuide(true)
        metadata = MetadataDocument.EMPTY
        client = null
        categories = emptyList()
        streams = emptyList()
        selectedCategory = null
        selectedStream = null
        epgListings = emptyList()
        setState(
            state.copy(
                connected = false,
                loading = false,
                panelLabel = "",
                categories = emptyList(),
                streams = emptyList(),
                metadata = MetadataDocument.EMPTY,
                selectedCategoryId = null,
                selectedStream = null,
                epgListings = emptyList(),
                error = null,
                status = "disconnected",
            ),
        )
    }

    /** Forget the saved credentials (the encrypted store is cleared). */
    fun forget() {
        generation++
        resetGuide(true)
        metadata = MetadataDocument.EMPTY
        external = null
        try {
            store.clear()
        } catch (t: Throwable) {
            // Forget is best effort; the UI still reports the cleared session.
        }
        client = null
        categories = emptyList()
        streams = emptyList()
        selectedCategory = null
        selectedStream = null
        epgListings = emptyList()
        setState(
            IngestUiState(
                encryptionAvailable = store.encryptionAvailable,
                encryptionError = store.encryptionError,
                status = "credentials forgotten",
            ),
        )
    }

    /**
     * Play a live channel through the existing player path (no second player is created).
     * The Xtream client builds the documented `/live/user/pass/id.ts` URL.
     */
    fun liveRequest(streamId: Int): IngestPlaybackRequest? {
        val active = client ?: return null
        val stream = streams.firstOrNull { it.streamId == streamId }
            ?: selectedStream?.takeIf { it.streamId == streamId }
            ?: return null
        return IngestPlaybackRequest(
            url = active.livePlaybackUrl(stream, "ts"),
            format = StreamFormat.MPEG_TS,
            label = "live · " + stream.name,
        )
    }

    /**
     * Catch-up request for one EPG listing: the documented timeshift URL with the stream's own
     * archive duration. Only offered when the channel advertises catch-up.
     */
    fun catchUpRequest(streamId: Int, listingId: String): IngestPlaybackRequest? {
        val active = client ?: return null
        val stream = streams.firstOrNull { it.streamId == streamId }
            ?: selectedStream?.takeIf { it.streamId == streamId }
            ?: return null
        if (!stream.hasCatchUp) return null
        if (selectedStream?.streamId != streamId) return null
        val listing = epgListings.firstOrNull { it.id == listingId } ?: return null
        return IngestPlaybackRequest(
            url = active.catchUpUrl(stream, listing),
            format = StreamFormat.MPEG_TS,
            label = "catch-up · " + stream.name + " · " + listing.title,
        )
    }

    private fun fail(e: IngestException) {
        metadata = MetadataDocument.EMPTY
        setState(
            state.copy(
                loading = false,
                connected = false,
                metadata = MetadataDocument.EMPTY,
                error = e.code + ": " + (e.message ?: "panel request failed"),
                status = "not connected",
            ),
        )
    }

    private fun failUnexpected(t: Throwable) {
        metadata = MetadataDocument.EMPTY
        setState(
            state.copy(
                loading = false,
                connected = false,
                metadata = MetadataDocument.EMPTY,
                error = "unexpected " + t.javaClass.simpleName + ": " + (t.message ?: "no detail"),
                status = "not connected",
            ),
        )
    }

    /** Publish a sidecar document only if the session that requested it is still current. */
    private fun publishMetadata(document: MetadataDocument, expectedGeneration: Int) {
        mainHandler.post {
            if (generation != expectedGeneration) return@post
            metadata = document
            state = state.copy(metadata = document)
            onState(state)
        }
    }

    private fun setState(newState: IngestUiState) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            state = newState
            onState(newState)
        } else {
            mainHandler.post {
                state = newState
                onState(newState)
            }
        }
    }
}
