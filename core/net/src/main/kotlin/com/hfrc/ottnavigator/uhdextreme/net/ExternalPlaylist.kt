package com.hfrc.ottnavigator.uhdextreme.net

/** One token lease returned by the external token endpoint. The token is never logged. */
data class TokenLease(
    val token: String,
    val expiresAtEpochMs: Long?,
) {
    override fun toString(): String =
        "TokenLease(token=<redacted>, expiresAtEpochMs=" + expiresAtEpochMs + ")"
}

/**
 * Optional token generator/refresher for an external playlist (t55).
 *
 * The endpoint is caller-configured (no host/token is compiled in). It may contain the
 * `{user_id}` placeholder, or the user id is appended as a `user_id` query parameter. The response
 * is parsed tolerantly (`token`/`access_token`/`jwt`, `expiry`/`expires_at`/`expiresAt`/
 * `expires_in`); any failure returns null. Nothing is logged, and [TokenLease.token] never appears
 * in an exception, log line or [toString].
 */
class TokenProvider(
    endpoint: String,
    private val userId: String? = null,
    private val transport: HttpTransport = UrlConnectionHttpTransport(),
    private val connectTimeoutMs: Int = 2_000,
    private val readTimeoutMs: Int = 2_000,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val endpoint: String = endpoint.trim()

    @Volatile
    private var lease: TokenLease? = null

    /** Valid cached token or a fresh fetch; null when the provider cannot supply one. */
    @Synchronized
    fun token(): String? {
        val current = lease
        val now = clock()
        if (current != null) {
            val expiry = current.expiresAtEpochMs
            if (expiry == null || expiry > now + EXPIRY_MARGIN_MS) return current.token
        }
        return refreshLocked()
    }

    /** Drop the cached token and fetch a new one; true only when a token is available. */
    @Synchronized
    fun refresh(): Boolean {
        lease = null
        return refreshLocked() != null
    }

    private fun refreshLocked(): String? {
        val fetched = fetchLease() ?: return null
        lease = fetched
        return fetched.token
    }

    private fun fetchLease(): TokenLease? {
        return try {
            val url = tokenUrl()
            if (url == null) return null
            val response = transport.get(
                url = url,
                headers = emptyMap(),
                connectTimeoutMs = connectTimeoutMs,
                readTimeoutMs = readTimeoutMs,
                maxBodyBytes = MAX_BODY_BYTES,
            )
            if (response.status !in 200..299) return null
            parseLease(response.body, clock())
        } catch (t: Throwable) {
            if (t is InterruptedException) Thread.currentThread().interrupt()
            null
        }
    }

    private fun tokenUrl(): String? {
        if (endpoint.isBlank()) return null
        val encodedUser = userId?.takeIf { it.isNotBlank() }?.let { XtreamUrls.encode(it) }
        if (endpoint.contains(USER_PLACEHOLDER)) {
            if (encodedUser == null) return null
            return endpoint.replace(USER_PLACEHOLDER, encodedUser)
        }
        if (encodedUser == null) return endpoint
        // Do not duplicate user_id if the operator already put it in the endpoint.
        if (endpoint.contains("user_id=", ignoreCase = true)) return endpoint
        val separator = if (endpoint.contains('?')) '&' else '?'
        return endpoint + separator + "user_id=" + encodedUser
    }

    private fun parseLease(body: String, now: Long): TokenLease? {
        val root = try {
            Json.parse(body)
        } catch (t: Throwable) {
            return null
        }
        val obj = root as? JsonValue.Obj ?: return null
        val token = firstString(obj, "token", "access_token", "jwt", "accessToken") ?: return null
        if (token.isBlank()) return null
        val expiresAt = firstLong(obj, "expiry", "expires_at", "expiresAt")
            ?: firstLong(obj, "expires_in")?.let { seconds ->
                if (seconds > 1_000_000_000L) seconds else now + seconds * 1_000L
            }
        return TokenLease(token, expiresAt)
    }

    private fun firstString(obj: JsonValue.Obj, vararg keys: String): String? {
        for (key in keys) {
            val value = obj.fields[key]
            if (value is JsonValue.Str && value.value.isNotBlank()) return value.value
        }
        return null
    }

    private fun firstLong(obj: JsonValue.Obj, vararg keys: String): Long? {
        for (key in keys) {
            val raw = (obj.fields[key] as? JsonValue.Num)?.raw ?: continue
            raw.toLongOrNull()?.let { return it }
        }
        return null
    }

    override fun toString(): String = "TokenProvider(endpoint=<configured>, userId=$userId, hasLease=" + (lease != null) + ")"

    companion object {
        private const val USER_PLACEHOLDER = "{user_id}"
        private const val EXPIRY_MARGIN_MS = 30_000L
        private const val MAX_BODY_BYTES = 256 * 1024
    }
}

/**
 * External playlist configuration plus request headers and optional token refresh.
 *
 * The object is deliberately a plain runtime value: persistence is the app's encrypted store, and
 * `toString` redacts header values (Authorization/Cookie/etc.) and never includes a token.
 */
class ExternalPlaylistConfig(
    val playlistUrl: String,
    val headers: Map<String, String> = emptyMap(),
    val tokenEndpoint: String? = null,
    val tokenUserId: String? = null,
) {
    fun validationError(): String? {
        if (playlistUrl.isBlank()) return "playlist URL is empty"
        if (!playlistUrl.startsWith("http://") && !playlistUrl.startsWith("https://")) {
            return "playlist URL must start with http:// or https://"
        }
        val endpoint = tokenEndpoint.orEmpty()
        if (endpoint.isNotBlank()) {
            val probe = endpoint.replace("{user_id}", "user")
            if (!probe.startsWith("http://") && !probe.startsWith("https://")) {
                return "token endpoint must start with http:// or https://"
            }
        }
        for ((name, _) in headers) {
            if (name.isBlank() || name.contains(':') || name.any { it.isWhitespace() }) {
                return "invalid header name"
            }
        }
        return null
    }

    /** Header names/values safe to show or log; sensitive values are replaced. */
    fun redactedHeaders(): Map<String, String> = headers.mapValues { (name, value) ->
        if (isSensitiveHeader(name)) REDACTED else value
    }

    override fun toString(): String =
        "ExternalPlaylistConfig(playlistUrl=" + playlistUrl + ", headers=" + redactedHeaders() +
            ", tokenEndpoint=" + (tokenEndpoint?.takeIf { it.isNotBlank() }?.let { "<configured>" } ?: "<none>") +
            ", tokenUserId=" + (tokenUserId?.takeIf { it.isNotBlank() }?.let { "<configured>" } ?: "<none>") + ")"

    companion object {
        const val REDACTED: String = "<redacted>"

        /**
         * Parse the UI's `Name: value; Name2: value2` header field. Values may contain ':' (the
         * first colon splits); an invalid entry is ignored rather than failing the whole form.
         */
        fun parseHeaders(text: String): Map<String, String> {
            val result = LinkedHashMap<String, String>()
            for (part in text.split(';', '\n')) {
                val trimmed = part.trim()
                if (trimmed.isEmpty()) continue
                val separator = trimmed.indexOf(':')
                if (separator <= 0) continue
                val name = trimmed.substring(0, separator).trim()
                val value = trimmed.substring(separator + 1).trim()
                if (name.isNotEmpty()) result[name] = value
            }
            return result
        }

        fun isSensitiveHeader(name: String): Boolean {
            val normalized = name.lowercase()
            return normalized == "authorization" || normalized == "cookie" || normalized == "x-api-key" ||
                normalized.contains("token") || normalized.contains("secret") || normalized.contains("key")
        }
    }
}

/**
 * Runtime session for an external playlist: merges configured headers with the current bearer
 * token and exposes a 401/403 refresh hook for the resilient data source.
 */
class ExternalPlaylistSession(
    val config: ExternalPlaylistConfig,
    transport: HttpTransport = UrlConnectionHttpTransport(),
    clock: () -> Long = { System.currentTimeMillis() },
) {
    private val tokenProvider: TokenProvider? = config.tokenEndpoint
        ?.takeIf { it.isNotBlank() }
        ?.let { TokenProvider(it, config.tokenUserId, transport, clock = clock) }

    fun headers(): Map<String, String> {
        val merged = LinkedHashMap<String, String>(config.headers)
        val token = tokenProvider?.token()
        if (!token.isNullOrBlank()) merged["Authorization"] = "Bearer " + token
        return merged
    }

    fun refreshToken(): Boolean = tokenProvider?.refresh() == true

    fun hasTokenProvider(): Boolean = tokenProvider != null

    override fun toString(): String = "ExternalPlaylistSession(" + config.toString() + ")"
}
