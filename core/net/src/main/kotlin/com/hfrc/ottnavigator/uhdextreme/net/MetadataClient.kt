package com.hfrc.ottnavigator.uhdextreme.net

/**
 * Optional `metadata.php` client. It is intentionally independent from [XtreamClient]: the
 * sidecar must never affect login, lists, EPG strictness or playback. Any HTTP/parse failure
 * returns null (silent fallback); the short timeout keeps a missing/disabled endpoint from
 * delaying the UI. Credentials travel in the GET query, so nothing is logged and errors never
 * carry the URL.
 */
class MetadataClient(
    private val credentials: XtreamCredentials,
    private val transport: HttpTransport = UrlConnectionHttpTransport(),
    private val connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS,
    private val maxBodyBytes: Int = MAX_BODY_BYTES,
) {

    /** Returns the tolerant document, or null when the sidecar is unavailable in any way. */
    fun fetch(): MetadataDocument? {
        return try {
            val response = transport.get(
                url = XtreamUrls.metadataUrl(
                    credentials.baseUrl,
                    credentials.username,
                    credentials.password,
                ),
                headers = emptyMap(),
                connectTimeoutMs = connectTimeoutMs,
                readTimeoutMs = readTimeoutMs,
                maxBodyBytes = maxBodyBytes,
            )
            if (response.status !in 200..299) null else MetadataParser.parse(response.body)
        } catch (t: Throwable) {
            if (t is InterruptedException) Thread.currentThread().interrupt()
            null
        }
    }

    companion object {
        /** Short, sidecar-only timeouts: unlike the panel login, this call is optional. */
        const val DEFAULT_CONNECT_TIMEOUT_MS: Int = 2_000
        const val DEFAULT_READ_TIMEOUT_MS: Int = 2_000
        const val MAX_BODY_BYTES: Int = 8 * 1024 * 1024
    }
}
