package com.hfrc.ottnavigator.uhdextreme.net

/**
 * The minimal Xtream Codes client the app needs, plus the M3U and XMLTV readers.
 *
 * Endpoints (`app/port/server` is the reference panel):
 * - `player_api.php` (login, `get_live_categories`, `get_live_streams`, `get_short_epg`,
 *   `get_simple_data_table`)
 * - `panel_api.php` (V2 dump; parsed as a generic JSON value because the real shape varies)
 * - `get.php` (M3U/M3U8 playlists)
 * - `xmltv.php` (XMLTV EPG)
 *
 * The panel is always expected to answer HTTP 200 (Xtream style, see the server contract); a
 * failed login is `{"user_info":{"auth":0}}` and becomes [IngestException.AUTH_FAILED].
 *
 * Credentials appear in the Xtream GET query, so this class deliberately logs nothing. HTTP
 * failures are reduced to a status code, a short reason and the request path kind, never to the
 * credential-bearing URL.
 */
class XtreamClient(
    private val credentials: XtreamCredentials,
    private val transport: HttpTransport = UrlConnectionHttpTransport(),
    private val connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS,
    private val retries: Int = DEFAULT_RETRIES,
    private val retryBackoffMs: Long = DEFAULT_RETRY_BACKOFF_MS,
) {
    private val baseUrl: String = XtreamUrls.normaliseBase(credentials.baseUrl)

    // ------------------------------------------------------------------ player_api.php

    /** Login: user_info + server_info, exact field sets and wire types. */
    fun login(): XtreamAccount {
        val root = requestJson(XtreamUrls.playerApiUrl(baseUrl) + credentialsQuery())
        val rootObject = root as? JsonValue.Obj ?: throw IngestException.wrongType("root", "an object")
        val userValue = rootObject.fields["user_info"] ?: throw IngestException.missing("user_info")
        val userObject = userValue as? JsonValue.Obj ?: throw IngestException.wrongType("user_info", "an object")
        val auth = userObject.int("user_info", "auth")
        if (auth == 0) throw IngestException.auth()
        rootObject.requireExactKeys("", setOf("user_info", "server_info"))
        return XtreamAccount(
            userInfo = XtreamUserInfo.parse(userObject, "user_info"),
            serverInfo = XtreamServerInfo.parse(rootObject.obj("", "server_info"), "server_info"),
        )
    }

    fun liveCategories(): List<XtreamCategory> {
        val url = XtreamUrls.playerApiUrl(baseUrl) + credentialsQuery("get_live_categories")
        return parseCategoryArray(requestJson(url), "categories")
    }

    fun liveStreams(categoryId: String? = null): List<XtreamLiveStream> {
        val extras = if (categoryId.isNullOrBlank()) emptyMap() else mapOf("category_id" to categoryId)
        val url = XtreamUrls.playerApiUrl(baseUrl) + credentialsQuery("get_live_streams", extras)
        return parseLiveStreamArray(requestJson(url), "streams")
    }

    fun shortEpg(streamId: Int, limit: Int = DEFAULT_SHORT_EPG_LIMIT): EpgList {
        val url = XtreamUrls.playerApiUrl(baseUrl) + credentialsQuery(
            "get_short_epg",
            mapOf("stream_id" to streamId.toString(), "limit" to limit.toString()),
        )
        return EpgList.parse(requestJson(url), "short_epg")
    }

    fun simpleDataTable(streamId: Int, limit: Int = DEFAULT_SIMPLE_TABLE_LIMIT): EpgList {
        val url = XtreamUrls.playerApiUrl(baseUrl) + credentialsQuery(
            "get_simple_data_table",
            mapOf("stream_id" to streamId.toString(), "limit" to limit.toString()),
        )
        return EpgList.parse(requestJson(url), "simple_data_table")
    }

    /** V2 dump. The committed synthetic fixture serves `[]`; a real panel may serve an object. */
    fun panelApi(): JsonValue = requestJson(XtreamUrls.panelApiUrl(baseUrl) + credentialsQuery())

    // ------------------------------------------------------------------ get.php / xmltv.php

    fun playlist(type: String = "m3u_plus", output: String = "ts"): M3uPlaylist =
        M3uParser.parse(requestText(XtreamUrls.playlistUrl(baseUrl, credentials.username, credentials.password, type, output)))

    fun xmltv(): XmltvDocument =
        XmltvParser.parse(requestText(XtreamUrls.xmltvUrl(baseUrl, credentials.username, credentials.password)))

    // ------------------------------------------------------------------ playback URLs

    fun livePlaybackUrl(stream: XtreamLiveStream, output: String = "ts"): String =
        XtreamUrls.liveUrl(baseUrl, credentials.username, credentials.password, stream.streamId, output)

    /**
     * Catch-up playback URL for one listing: the documented `/streaming/timeshift.php` form with
     * the stream's own archive duration. The listing start is converted to the panel form
     * (`2026-12-10:06-00`) by [XtreamUrls.timeshiftStart]; an unparseable value is passed through
     * unchanged rather than invented.
     */
    fun catchUpUrl(stream: XtreamLiveStream, listing: EpgListing): String =
        XtreamUrls.timeshiftUrl(
            base = baseUrl,
            user = credentials.username,
            pass = credentials.password,
            streamId = stream.streamId,
            start = XtreamUrls.timeshiftStart(listing.start),
            durationMinutes = stream.tvArchiveDuration,
        )

    fun xmltvUrl(): String =
        XtreamUrls.xmltvUrl(baseUrl, credentials.username, credentials.password)

    fun playlistUrl(type: String = "m3u_plus", output: String = "ts"): String =
        XtreamUrls.playlistUrl(baseUrl, credentials.username, credentials.password, type, output)

    // ------------------------------------------------------------------ HTTP

    private fun credentialsQuery(action: String? = null, extras: Map<String, String> = emptyMap()): String {
        val query = StringBuilder()
        query.append("?username=").append(XtreamUrls.encode(credentials.username))
        query.append("&password=").append(XtreamUrls.encode(credentials.password))
        if (action != null) query.append("&action=").append(XtreamUrls.encode(action))
        for ((key, value) in extras) {
            query.append('&').append(XtreamUrls.encode(key)).append('=').append(XtreamUrls.encode(value))
        }
        return query.toString()
    }

    private fun requestJson(url: String): JsonValue = Json.parse(requestText(url))

    private fun requestText(url: String): String {
        val retries = if (TomaNet.enabled) Resource.API.retries else this.retries
        var attempt = 0
        while (true) {
            val response = try {
                transport.get(
                    url = url,
                    headers = emptyMap(),
                    connectTimeoutMs = connectTimeoutMs,
                    readTimeoutMs = readTimeoutMs,
                    maxBodyBytes = MAX_BODY_BYTES,
                )
            } catch (e: IngestException) {
                if (e.code == IngestException.TRANSPORT && attempt < retries) {
                    attempt++
                    sleepBackoff(attempt)
                    continue
                }
                throw e
            }
            if (response.status in 200..299) {
                return response.body
            }
            if (response.status >= 500 && attempt < retries) {
                attempt++
                sleepBackoff(attempt)
                continue
            }
            throw IngestException.http(response.status)
        }
    }

    private fun sleepBackoff(attempt: Int) {
        if (retryBackoffMs <= 0L) return
        try {
            if (TomaNet.enabled) {
                TomaNet.retry(Resource.API)
                Thread.sleep(longArrayOf(250,750,1500)[attempt-1])
            } else Thread.sleep(retryBackoffMs * attempt)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw IngestException.transport("interrupted while retrying", e)
        }
    }

    private fun parseCategoryArray(value: JsonValue, path: String): List<XtreamCategory> {
        val array = value as? JsonValue.Arr ?: throw IngestException.wrongType(path, "an array")
        return array.objects(path).mapIndexed { index, item ->
            XtreamCategory.parse(item, path + "[" + index + "]")
        }
    }

    private fun parseLiveStreamArray(value: JsonValue, path: String): List<XtreamLiveStream> {
        val array = value as? JsonValue.Arr ?: throw IngestException.wrongType(path, "an array")
        return array.objects(path).mapIndexed { index, item ->
            XtreamLiveStream.parse(item, path + "[" + index + "]")
        }
    }

    companion object {
        /** Network protocol defaults, not product policy: they only bound one HTTP request. */
        const val DEFAULT_CONNECT_TIMEOUT_MS: Int = 8_000
        const val DEFAULT_READ_TIMEOUT_MS: Int = 15_000
        const val DEFAULT_RETRIES: Int = 2
        const val DEFAULT_RETRY_BACKOFF_MS: Long = 250L
        /**
         * One HTTP response can be large on a real panel: the reference provider returns
         * 26,525 live channels = 9,307,849 bytes for `get_live_streams`. The former 8 MiB
         * ceiling rejected that valid body. 32 MiB bounds one response without hiding the
         * real catalog; the response is still read into memory once and parsed.
         */
        const val MAX_BODY_BYTES: Int = 32 * 1024 * 1024
        const val DEFAULT_SHORT_EPG_LIMIT: Int = 10
        const val DEFAULT_SIMPLE_TABLE_LIMIT: Int = 24

        fun create(credentials: XtreamCredentials, transport: HttpTransport = UrlConnectionHttpTransport()): XtreamClient =
            XtreamClient(credentials, transport)
    }
}
