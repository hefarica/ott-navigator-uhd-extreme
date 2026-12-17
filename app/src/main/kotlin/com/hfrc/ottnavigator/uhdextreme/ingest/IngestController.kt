package com.hfrc.ottnavigator.uhdextreme.ingest

import android.os.Handler
import android.os.Looper
import cristal.entrega.KrystalDeliverySelector
import com.hfrc.ottnavigator.uhdextreme.net.EpgListing
import com.hfrc.ottnavigator.uhdextreme.net.ExternalPlaylistConfig
import com.hfrc.ottnavigator.uhdextreme.net.IngestException
import com.hfrc.ottnavigator.uhdextreme.AppGraph
import com.hfrc.ottnavigator.uhdextreme.epg.EpgRepository
import com.hfrc.ottnavigator.uhdextreme.net.MetadataDocument
import com.hfrc.ottnavigator.uhdextreme.net.XtreamCategory
import com.hfrc.ottnavigator.uhdextreme.net.XtreamClient
import com.hfrc.ottnavigator.uhdextreme.net.XtreamCredentials
import com.hfrc.ottnavigator.uhdextreme.net.XtreamLiveStream
import com.hfrc.ottnavigator.uhdextreme.player.StreamFormat

/**
 * The app ingestion controller: saved panel settings, login, live categories/streams, XMLTV and guide fallbacks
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
    private var outputs: List<String> = emptyList()

    private var fullCatalog: List<XtreamLiveStream> = emptyList()

    private fun resetDelivery(forget: Boolean = false) {
        epgRequest++
        fullCatalog = emptyList()
        EpgRepository.disconnect(AppGraph.context, forget)
        outputs = emptyList()
        KrystalDeliverySelector.clear()
    }
    private var categories: List<XtreamCategory> = emptyList()
    private var streams: List<XtreamLiveStream> = emptyList()
    private var selectedCategory: String? = null
    private var selectedStream: XtreamLiveStream? = null
    private var epgListings: List<EpgListing> = emptyList()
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

    /** The external link is an explicit offer. Keep the complete signed URL unchanged. */
    fun externalPlaylistRequest(): IngestPlaybackRequest? {
        val config = external ?: return null
        val validation = config.validationError()
        if (validation != null) {
            setState(state.copy(error = "external playlist: " + validation))
            return null
        }
        val address = KrystalDeliverySelector.external(config.playlistUrl) ?: run {
            setState(state.copy(error = "Enlace de reproducción no válido."))
            return null
        }
        return IngestPlaybackRequest(
            url = address,
            format = StreamFormat.valueOf(KrystalDeliverySelector.format(address)),
            label = "external playlist",
        )
    }

    /** Validate, log in, load categories and streams, then save the credentials securely. */
    fun connect(baseUrl: String, username: String, password: String) {
        generation++
        resetDelivery()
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
                val loginMs = android.os.SystemClock.elapsedRealtime() - startMs
                // Keep format names only. The cache never grants playback rights on its own.
                val formats = account.userInfo.allowedOutputFormats.toList()
                val label = account.serverInfo.url + ":" + account.serverInfo.port +
                    " · " + account.userInfo.status + " · auth " + account.userInfo.auth
                val panelConnections = account.userInfo.maxConnections.toIntOrNull()?.coerceAtLeast(1) ?: 1
                fun present(data: CatalogSnapshot, source: String) {
                    mainHandler.post {
                        if (connectGeneration != generation) return@post
                        outputs = formats
                        client = newClient
                        categories = data.categories
                        if (source != "preview") fullCatalog = data.streams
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
                // Enqueued after present(). The application, player and catalogue never await the guide.
                mainHandler.post {
                    if (connectGeneration != generation || client !== newClient) return@post
                    EpgRepository.connect(AppGraph.context, credentials, newClient, fullCatalog,
                        account.serverInfo.timezone,
                        publish = { document -> publishMetadata(document, connectGeneration) },
                        retrySelected = {
                            if (connectGeneration == generation && client === newClient) {
                                selectedStream?.let { requestGuide(it, newClient) }
                            }
                        })
                }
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
        epgRequest++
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
        val session = generation
        val all = fullCatalog
        Thread {
            val result = runCatching {
                // Preserve the authenticated provider order and membership, including multi-category rows.
                val local = if (categoryId == null) all else all.filter {
                    it.categoryId == categoryId || categoryId in it.categoryIds
                }
                local.ifEmpty { active.liveStreams(categoryId) }
            }
            mainHandler.post {
                // A late response must never offer a URL from a previous panel or category.
                if (session != generation || client !== active || selectedCategory != categoryId) return@post
                val error = result.exceptionOrNull()
                if (error != null) {
                    if (error is IngestException) fail(error) else failUnexpected(error)
                    return@post
                }
                val loaded = result.getOrThrow()
                streams = loaded
                setState(state.copy(loading = false, streams = loaded, status = loaded.size.toString() + " channel(s)"))
            }
        }.apply { name = "uhd-ingest-category" }.start()
    }

    /** A selection is independent of transport, decoder readiness and navigation. */
    fun loadEpg(stream: XtreamLiveStream) {
        val active = client ?: return
        if (streams.none { it.streamId == stream.streamId }) return
        if (selectedStream?.streamId != stream.streamId) {
            selectedStream = stream
            epgListings = emptyList()
            setState(state.copy(selectedStream = stream, epgListings = emptyList(), error = null))
        }
        requestGuide(stream, active)
    }

    @Volatile private var epgRequest = 0L

    private fun requestGuide(stream: XtreamLiveStream, active: XtreamClient) {
        val session = generation
        val request = ++epgRequest
        EpgRepository.select(stream, valid = { session == generation && request == epgRequest }) { page ->
            if (session == generation && request == epgRequest &&
                selectedStream?.streamId == stream.streamId && client === active) {
                epgListings = page.listings
                setState(state.copy(epgListings = epgListings,
                    status = page.message ?: ("EPG " + page.source + " · " + epgListings.size)))
            }
        }
    }

    fun disconnect() {
        generation++
        resetDelivery()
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
        resetDelivery(forget = true)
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
     * Only call the existing local URL builder for outputs this account actually advertises.
     */
    fun liveRequest(streamId: Int): IngestPlaybackRequest? {
        val active = client ?: return null
        val stream = streams.firstOrNull { it.streamId == streamId }
            ?: selectedStream?.takeIf { it.streamId == streamId }
            ?: return null
        // Neither call opens a transport. Preserve XtreamClient and its existing FPS hook.
        val ts = if (KrystalDeliverySelector.offered(outputs, "ts"))
            active.livePlaybackUrl(stream, "ts") else null
        val hls = if (KrystalDeliverySelector.offered(outputs, "m3u8"))
            active.livePlaybackUrl(stream, "m3u8") else null
        val address = KrystalDeliverySelector.select(
            state.baseUrl.trim(), outputs, stream.directSource, ts, hls,
        ) ?: run {
            setState(state.copy(error = "El canal no ofrece una ruta de reproducción compatible."))
            return null
        }
        return IngestPlaybackRequest(
            url = address,
            format = StreamFormat.valueOf(KrystalDeliverySelector.format(address)),
            label = "live · " + stream.name,
        )
    }

    /** Validate both the channel and the exact listing advertised by the active guide. */
    fun catchUpRequest(streamId: Int, listingId: String): IngestPlaybackRequest? {
        if (client == null) return null
        val stream = streams.firstOrNull { it.streamId == streamId }
            ?: selectedStream?.takeIf { it.streamId == streamId }
            ?: return null
        val replay = EpgRepository.replay(stream, listingId) ?: run {
            setState(state.copy(error = "Archivo no disponible. Actualiza la guía o abre el directo."))
            return null
        }
        return IngestPlaybackRequest(
            url = replay.first,
            format = StreamFormat.MPEG_TS,
            label = "catch-up · " + stream.name + " · " + replay.second,
        )
    }

    private fun fail(e: IngestException) {
        metadata = MetadataDocument.EMPTY
        setState(
            state.copy(
                loading = false,
                connected = false,
                metadata = MetadataDocument.EMPTY,
                error = e.code + " · Revisa el panel y vuelve a conectar.",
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
                error = "unexpected " + t.javaClass.simpleName,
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
